package com.antonchuraev.homesearchchecklist.feature.checklist.data.sync

import com.antonchuraev.homesearchchecklist.core.auth.api.GoogleAuthRepository
import com.antonchuraev.homesearchchecklist.core.auth.api.GoogleAuthState
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.AppResult
import com.antonchuraev.homesearchchecklist.core.common.api.currentTimeMillis
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistDao
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistFillDao
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistTransactionRunner
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.DESK_BINDING_CHECKLIST
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.DESK_BINDING_NONE
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.DeskDao
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.DeskStateEntity
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.DeskTileEntity
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.SyncStatus
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.SyncState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * Per-uid gate of the first-sign-in desk reconcile (FEATURE_SPEC §5.4) — the desk twin of
 * [InitialUploadGate]. Persisted per device (DataStore `desk_initial_sync_done:<uid>`); the binding
 * lives in `:composeApp` so this module stays free of DataStore, like [InitialUploadGate].
 */
interface DeskInitialSyncGate {
    suspend fun isDone(uid: String): Boolean
    suspend fun markDone(uid: String)
}

/**
 * Translates bindings between this device's Room ids and the cloud ids a synced tile carries
 * (FEATURE_SPEC §5.4 "Bindings across devices"). An interface so the merge rules are testable without
 * the full checklist DAOs.
 */
interface DeskBindingResolver {

    /**
     * Cloud ids for a bound local list, generating and PERSISTING one for a legacy row that has none
     * (the `ensureCloudId` rule of checklist sync) — a binding is never uploaded without a cloud id.
     * Null when the list no longer exists locally; the tile is then pushed with its last known ids.
     */
    suspend fun cloudIdsFor(checklistId: Long, fillId: Long?): Pair<String, String?>?

    /** Local ids for synced cloud ids; null when this device has not pulled that list (yet). */
    suspend fun localIdsFor(checklistCloudId: String, fillCloudId: String?): Pair<Long, Long?>?
}

/** The layout as it was before a replace — what `RestoredFromAccount`'s Undo puts back. */
data class DeskLayoutSnapshot(val tiles: List<DeskTileEntity>, val state: DeskStateEntity?)

/** What the desk ViewModel must surface after sync changed the layout under it. */
sealed interface DeskSyncEvent {
    /** A newer layout from another device replaced the visible one → `UpdatedFromAnotherDevice`, undo retired. */
    data object RemoteApplied : DeskSyncEvent

    /**
     * First sign-in replaced a HAND-EDITED local layout with the account's one → snackbar
     * `RestoredFromAccount` with Undo; Undo = [DeskSyncRepository.restoreSnapshot] ([previous]).
     */
    data class RestoredFromAccount(val previous: DeskLayoutSnapshot) : DeskSyncEvent
}

/** The last-write-wins rule of FEATURE_SPEC §5.4 for one incoming document. */
internal enum class DeskRemoteDecision { Apply, SkipLocalPending, SkipNotNewer }

internal fun decideRemoteApply(local: DeskStateEntity?, remote: DeskSyncData): DeskRemoteDecision = when {
    local == null -> DeskRemoteDecision.Apply
    // Same guard as mergeRemoteChecklist: an unpushed local edit wins; the next push overwrites remote.
    local.syncStatus == SyncStatus.PENDING_UPLOAD.value -> DeskRemoteDecision.SkipLocalPending
    remote.updatedAt > local.updatedAt -> DeskRemoteDecision.Apply
    else -> DeskRemoteDecision.SkipNotNewer
}

/**
 * Desk layout sync (FEATURE_SPEC §5.4): one Firestore document `users/{uid}/desk/main`, whole-document
 * last write wins on `updatedAt`, PENDING_UPLOAD guard, first-sign-in reconcile, bindings by cloud id.
 *
 * Pipeline per authenticated uid, serialized by one mutex: reconcile (once per uid) → push pending →
 * listener. Local edits are written to Room by the desk (`desk_state.sync_status = PENDING_UPLOAD`,
 * `updated_at = now`) and pushed from here, debounced by [pushDebounce] — the push outlives the screen.
 * Not authenticated → nothing leaves the device (guest).
 *
 * @param checklistSyncState the checklist sync state; a `Syncing → Idle` transition is a completed
 *   checklist pull, after which still-unresolved bindings are final ([checklistPullSettled]).
 * @param platformName `updatedByPlatform` of pushed documents — diagnostics only, may be null.
 */
@OptIn(FlowPreview::class)
class DeskSyncRepository(
    private val deskDao: DeskDao,
    private val bindingResolver: DeskBindingResolver,
    private val firestore: FirestoreSyncDataSource,
    private val authRepository: GoogleAuthRepository,
    private val initialSyncGate: DeskInitialSyncGate,
    private val transactionRunner: ChecklistTransactionRunner,
    private val checklistSyncState: StateFlow<SyncState>,
    private val analytics: AnalyticsTracker,
    private val scope: CoroutineScope,
    private val logger: AppLogger,
    private val platformName: String? = null,
    private val pushDebounce: Duration = 1.seconds,
    private val clock: () -> Long = ::currentTimeMillis,
) {
    private val syncLock = Mutex()
    private var listenerJob: Job? = null

    /**
     * Failures already sent as errors this process — see [reportFailure]. Declared above `init`, whose
     * collectors may report before the constructor returns. A StateFlow for its atomic `update`: the
     * listener reports outside [syncLock]. Insertion-ordered for the cap.
     */
    private val reportedFailures = MutableStateFlow<Set<String>>(emptySet())

    /** Set once a platform reported [DeskSyncUnsupported]: sync stays off for the process, logged once. */
    private var unsupported = false

    /** A remote document that arrived during a drag; applied when the drag ends. */
    private var heldRemote: Pair<String, DeskSyncData>? = null
    private var remoteHeld = false

    private val _events = MutableSharedFlow<DeskSyncEvent>(extraBufferCapacity = 8)

    /** Layout replacements the visible desk must react to. Not replayed: a desk that is not visible reloads from Room. */
    val events: SharedFlow<DeskSyncEvent> = _events.asSharedFlow()

    private val _checklistPullSettled = MutableStateFlow(false)

    /**
     * True once a checklist pull completed in this process after the last binding resolution. A tile
     * still carrying an unresolved cloud binding then renders `SourceGone` instead of `Loading`.
     */
    val checklistPullSettled: StateFlow<Boolean> = _checklistPullSettled.asStateFlow()

    private val currentUid: String?
        get() = authRepository.currentUser?.firebaseUid

    init {
        authRepository.authState
            .onEach { state ->
                when (state) {
                    is GoogleAuthState.Authenticated -> {
                        val uid = state.user.firebaseUid
                        scope.launch { onUserAuthenticated(uid) }
                    }
                    is GoogleAuthState.NotAuthenticated, is GoogleAuthState.Error -> stopListening()
                    is GoogleAuthState.Loading -> Unit
                }
            }
            .launchIn(scope)

        deskDao.observeState()
            .filter { it?.syncStatus == SyncStatus.PENDING_UPLOAD.value }
            .debounce(pushDebounce)
            .onEach { currentUid?.let { uid -> pushPending(uid) } }
            .launchIn(scope)

        var previous: SyncState = checklistSyncState.value
        checklistSyncState
            .onEach { state ->
                if (previous is SyncState.Syncing && state is SyncState.Idle) {
                    resolvePendingBindings()
                    _checklistPullSettled.value = true
                }
                previous = state
            }
            .launchIn(scope)
    }

    /**
     * Holds remote documents while a drag is in progress ("a replace never lands under a finger");
     * releasing applies the newest held one through the normal rule.
     */
    fun setRemoteHeld(held: Boolean) {
        remoteHeld = held
        if (!held) {
            val pending = heldRemote ?: return
            heldRemote = null
            scope.launch { applyRemote(pending.first, pending.second) }
        }
    }

    /**
     * Undo of [DeskSyncEvent.RestoredFromAccount]: puts the pre-reconcile layout back as a NEW edit
     * (PENDING_UPLOAD, fresh `updated_at`), so it is pushed and wins over the account's layout.
     */
    suspend fun restoreSnapshot(snapshot: DeskLayoutSnapshot) {
        syncLock.withLock {
            val now = clock()
            val base = snapshot.state ?: DeskStateEntity(updatedAt = now, syncStatus = SyncStatus.PENDING_UPLOAD.value)
            transactionRunner.withTransaction {
                deskDao.deleteAllTiles()
                if (snapshot.tiles.isNotEmpty()) deskDao.insertTiles(snapshot.tiles)
                deskDao.upsertState(
                    base.copy(
                        updatedAt = maxOf(now, base.updatedAt + 1),
                        syncStatus = SyncStatus.PENDING_UPLOAD.value,
                        editedSinceSeed = true,
                    ),
                )
            }
        }
        trackConflict(AnalyticsEvents.Desk.SYNC_OUTCOME_RESTORE_UNDONE)
    }

    // ─── Pipeline ───────────────────────────────────────────────────────────

    internal suspend fun onUserAuthenticated(uid: String) {
        if (!reconcileFirstSignIn(uid)) return
        pushPending(uid)
        startListening(uid)
    }

    /**
     * The guest who signs in (FEATURE_SPEC §5.4), once per uid. Returns true when the reconcile has run
     * (now or earlier); false when it could not (fetch failed / unsupported) — the gate stays unmarked
     * and NOTHING is pushed, so a fresh device never overwrites the account's layout with a seed.
     */
    internal suspend fun reconcileFirstSignIn(uid: String): Boolean = syncLock.withLock {
        if (unsupported) return@withLock false
        if (initialSyncGate.isDone(uid)) return@withLock true
        val remote = when (val result = firestore.fetchDesk(uid)) {
            is AppResult.Success -> result.data
            is AppResult.Error -> {
                reportFailure("reconcile: fetch failed for uid=$uid — gate not marked", result.exception)
                return@withLock false
            }
            AppResult.Loading -> return@withLock false
        }
        val local = deskDao.getState()
        when {
            remote == null -> if (local == null) {
                logger.info(TAG, "reconcile: no layout anywhere yet")
            } else {
                // No account layout: upload this device's one (seed or edited) — mark it pending.
                deskDao.upsertState(local.copy(syncStatus = SyncStatus.PENDING_UPLOAD.value, userId = uid))
                logger.info(TAG, "reconcile: no remote layout — uploading the local one")
            }
            local == null || !local.editedSinceSeed -> {
                if (!writeRemoteLayout(uid, remote, local)) return@withLock false
                logger.info(TAG, "reconcile: adopted the account layout (local was ${if (local == null) "empty" else "an untouched seed"})")
            }
            else -> {
                val snapshot = DeskLayoutSnapshot(deskDao.getTiles(), local)
                if (!writeRemoteLayout(uid, remote, local)) return@withLock false
                _events.tryEmit(DeskSyncEvent.RestoredFromAccount(snapshot))
                trackConflict(AnalyticsEvents.Desk.SYNC_OUTCOME_RESTORED_FROM_ACCOUNT)
                logger.info(TAG, "reconcile: hand-edited local layout replaced by the account's — Undo offered")
            }
        }
        initialSyncGate.markDone(uid)
        true
    }

    /**
     * Pushes the desk when it is PENDING_UPLOAD. Each tile is its stored raw object with the modelled
     * keys overlaid ([DeskTileSyncCodec.overlay]); `updatedAt` is the push time (never older than the
     * last edit), so other devices' last-write-wins takes it even if they edited after our last edit
     * but before we came online — the SPEC's "the later push wins entirely".
     */
    internal suspend fun pushPending(uid: String) = syncLock.withLock {
        if (unsupported) return@withLock
        if (!initialSyncGate.isDone(uid)) {
            logger.debug(TAG, "push: reconcile not done for uid=$uid — not pushing (seed guard)")
            return@withLock
        }
        val state = deskDao.getState() ?: return@withLock
        if (state.syncStatus != SyncStatus.PENDING_UPLOAD.value) return@withLock
        val tiles = deskDao.getTiles()
        val pushed = tiles.map { tile -> tile to encodeForPush(tile) }
        val pushedAt = maxOf(clock(), state.updatedAt)
        val data = DeskSyncData(
            tilesJson = DeskTileSyncCodec.joinTiles(pushed.map { it.second.rawJson }),
            briefEnabled = state.briefEnabled,
            updatedAt = pushedAt,
            updatedByPlatform = platformName,
        )
        when (val result = firestore.uploadDesk(uid, data)) {
            is AppResult.Success -> {
                transactionRunner.withTransaction {
                    // An AI widget's recipe lives only in `raw_json`. If it was edited while the push was in
                    // flight, writing the pushed object back would lose that edit; the next push sends it.
                    val current = deskDao.getTiles().associate { it.tileKey to it.rawJson }
                    pushed.forEach { (tile, out) ->
                        val rawJson = current[tile.tileKey]?.takeIf { it != tile.rawJson } ?: out.rawJson
                        deskDao.updatePushedTile(tile.tileKey, rawJson, out.checklistCloudId, out.fillCloudId)
                    }
                    val marked = deskDao.markSyncedIfUnchanged(state.updatedAt, pushedAt, uid)
                    if (marked == 0) logger.info(TAG, "push: an edit landed during the push — stays pending")
                }
                logger.debug(TAG, "push: ${tiles.size} tiles synced at $pushedAt")
            }
            is AppResult.Error -> reportFailure("push: FAILED, stays PENDING_UPLOAD", result.exception)
            AppResult.Loading -> Unit
        }
    }

    /** One incoming document (listener or held). LWW + PENDING_UPLOAD guard, then replace. */
    internal suspend fun applyRemote(uid: String, remote: DeskSyncData) {
        if (remoteHeld) {
            heldRemote = uid to remote
            return
        }
        val outcome = syncLock.withLock {
            val local = deskDao.getState()
            when (decideRemoteApply(local, remote)) {
                DeskRemoteDecision.Apply -> if (writeRemoteLayout(uid, remote, local)) local != null else null
                DeskRemoteDecision.SkipLocalPending -> {
                    if (local != null && remote.updatedAt > local.updatedAt) {
                        trackConflict(AnalyticsEvents.Desk.SYNC_OUTCOME_LOCAL_KEPT)
                    }
                    null
                }
                DeskRemoteDecision.SkipNotNewer -> null
            }
        }
        if (outcome == true) {
            _events.tryEmit(DeskSyncEvent.RemoteApplied)
            trackConflict(AnalyticsEvents.Desk.SYNC_OUTCOME_REMOTE_APPLIED)
        }
    }

    /**
     * Re-resolves tiles that arrived bound to a list this device had not pulled: a cloud id that now
     * has a local row gets its local ids. Runs after every layout write and every completed checklist
     * pull.
     */
    internal suspend fun resolvePendingBindings() = syncLock.withLock {
        deskDao.getTiles()
            .filter { it.bindingType == DESK_BINDING_CHECKLIST && it.isBindingUnresolved() }
            .forEach { tile ->
                val cloudId = tile.checklistCloudId ?: return@forEach
                val local = bindingResolver.localIdsFor(cloudId, tile.fillCloudId) ?: return@forEach
                deskDao.updateResolvedBinding(tile.id, local.first, local.second)
            }
    }

    private fun startListening(uid: String) {
        if (unsupported) return
        listenerJob?.cancel()
        listenerJob = firestore.observeDesk(uid)
            .onEach { result ->
                when (result) {
                    is AppResult.Success -> result.data?.let { applyRemote(uid, it) }
                    is AppResult.Error -> reportFailure("listener: error", result.exception)
                    AppResult.Loading -> Unit
                }
            }
            .launchIn(scope)
    }

    private fun stopListening() {
        listenerJob?.cancel()
        listenerJob = null
    }

    // ─── Writes ─────────────────────────────────────────────────────────────

    private data class PushedTile(val rawJson: String, val checklistCloudId: String?, val fillCloudId: String?)

    private suspend fun encodeForPush(tile: DeskTileEntity): PushedTile {
        val cloud = if (tile.bindingType == DESK_BINDING_CHECKLIST && tile.checklistId != null) {
            bindingResolver.cloudIdsFor(tile.checklistId, tile.fillId)
        } else {
            null
        }
        val checklistCloudId = cloud?.first ?: tile.checklistCloudId
        // A fill not resolved on this device (fillId null) keeps its last known cloud id: dropping it
        // would rebind every other device's tile to the default fill — sync never rebinds on its own.
        val fillCloudId = cloud?.second ?: tile.fillCloudId
        // A tile without a usable id/kind/size (decoded view was null) is carried verbatim.
        if (tile.kind.isEmpty() || tile.size.isEmpty()) return PushedTile(tile.rawJson, checklistCloudId, fillCloudId)
        val known = DeskTileSyncData(
            id = tile.tileKey,
            kind = tile.kind,
            size = tile.size,
            briefSlot = tile.briefSlot,
            bindingType = tile.bindingType,
            checklistCloudId = checklistCloudId,
            fillCloudId = fillCloudId,
            templateId = tile.templateId,
        )
        return PushedTile(DeskTileSyncCodec.overlay(tile.rawJson, known), checklistCloudId, fillCloudId)
    }

    /**
     * Rewrites `desk_tile` from an accepted document: each tile object goes VERBATIM into `raw_json`,
     * typed columns are decoded from it, a tile already known by `tile_key` keeps its local id (the
     * desk's selection, undo and tags key on it). Returns false when the document is unreadable — then
     * nothing is written.
     */
    private suspend fun writeRemoteLayout(uid: String, remote: DeskSyncData, local: DeskStateEntity?): Boolean {
        val rawTiles = try {
            DeskTileSyncCodec.splitTiles(remote.tilesJson)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.error(TAG, "remote tilesJson unreadable (${remote.tilesJson.length} chars) — layout not replaced", e)
            return false
        }
        val dropped = DeskTileSyncCodec.nonObjectCount(remote.tilesJson)
        if (dropped > 0) logger.warning(TAG, "remote tilesJson: $dropped non-object elements skipped")
        val existingByKey = deskDao.getTiles().associateBy { it.tileKey }
        val now = clock()
        val usedKeys = HashSet<String>()
        val entities = rawTiles.mapIndexed { index, raw ->
            val view = DeskTileSyncCodec.view(raw)
            var key = view?.id ?: newTileKey()
            if (!usedKeys.add(key)) {
                logger.warning(TAG, "remote tile id '$key' repeated — the copy gets a local key")
                key = newTileKey().also { usedKeys.add(it) }
            }
            if (view == null) logger.warning(TAG, "remote tile #$index has no id/kind/size — kept, not rendered")
            val existing = existingByKey[key]
            val bindingType = view?.bindingType ?: DESK_BINDING_NONE
            val resolved = if (bindingType == DESK_BINDING_CHECKLIST && view?.checklistCloudId != null) {
                bindingResolver.localIdsFor(view.checklistCloudId, view.fillCloudId)
            } else {
                null
            }
            DeskTileEntity(
                id = existing?.id ?: 0L,
                tileKey = key,
                kind = view?.kind.orEmpty(),
                size = view?.size.orEmpty(),
                rawJson = raw,
                position = index,
                briefSlot = view?.briefSlot,
                bindingType = bindingType,
                checklistId = resolved?.first,
                fillId = resolved?.second,
                checklistCloudId = view?.checklistCloudId,
                fillCloudId = view?.fillCloudId,
                templateId = view?.templateId,
                createdAt = existing?.createdAt ?: now,
            )
        }
        transactionRunner.withTransaction {
            deskDao.deleteAllTiles()
            if (entities.isNotEmpty()) deskDao.insertTiles(entities)
            deskDao.upsertState(
                DeskStateEntity(
                    userId = uid,
                    updatedAt = remote.updatedAt,
                    syncStatus = SyncStatus.SYNCED.value,
                    briefEnabled = remote.briefEnabled,
                    // "Edited by hand on this device" is a local fact; adopting a layout does not change it.
                    editedSinceSeed = local?.editedSinceSeed ?: false,
                    lastRemoteUpdatedAt = remote.updatedAt,
                ),
            )
        }
        _checklistPullSettled.value = false
        return true
    }

    private fun reportFailure(message: String, e: Exception) {
        if (e is DeskSyncUnsupported) {
            if (!unsupported) logger.warning(TAG, "desk sync is not supported on this platform — staying local")
            unsupported = true
            stopListening()
            return
        }
        // A malformed cloud document fails the same way on every fetch and every snapshot until it is
        // rewritten; one Crashlytics error per distinct failure is the signal, the repeats are noise.
        val key = "$message|${e::class.simpleName}|${e.message}"
        var isNew = false
        reportedFailures.update { seen ->
            isNew = key !in seen
            if (isNew) (seen + key).toList().takeLast(MAX_REPORTED_FAILURES).toSet() else seen
        }
        if (isNew) {
            logger.error(TAG, "$message: ${e.message}", e)
        } else {
            logger.debug(TAG, "$message (repeat, already reported): ${e.message}")
        }
    }

    private fun trackConflict(outcome: String) {
        analytics.eventOutOfSession(
            AnalyticsEvents.Desk.SYNC_CONFLICT,
            mapOf(AnalyticsEvents.Desk.PARAM_OUTCOME to outcome),
        )
    }

    @OptIn(ExperimentalUuidApi::class)
    private fun newTileKey(): String = "t_" + Uuid.random().toString()

    private companion object {
        const val TAG = "DeskSync"
        const val MAX_REPORTED_FAILURES = 32
    }
}

/**
 * A synced binding this device has not fully resolved yet: the list is not pulled
 * ([DeskTileEntity.checklistId] null), OR the list is here but the bound additional fill is not
 * ([DeskTileEntity.fillCloudId] set, [DeskTileEntity.fillId] null). Both halves render as
 * `PendingChecklist` (Loading), never silently as the list's default fill, and become `SourceGone`
 * only once [DeskSyncRepository.checklistPullSettled] is true and the tile is still unresolved.
 */
fun DeskTileEntity.isBindingUnresolved(): Boolean =
    bindingType == DESK_BINDING_CHECKLIST &&
        (checklistId == null && checklistCloudId != null || fillId == null && fillCloudId != null)

/** Room-backed [DeskBindingResolver] over the checklist DAOs. */
internal class RoomDeskBindingResolver(
    private val checklistDao: ChecklistDao,
    private val fillDao: ChecklistFillDao,
    private val logger: AppLogger,
) : DeskBindingResolver {

    override suspend fun cloudIdsFor(checklistId: Long, fillId: Long?): Pair<String, String?>? {
        val checklist = checklistDao.getById(checklistId) ?: return null
        val checklistCloudId = checklist.cloudId ?: newCloudId().also {
            logger.info(TAG, "backfilling cloudId for checklist id=$checklistId (desk binding)")
            checklistDao.assignCloudId(checklistId, it)
        }
        val fillCloudId = fillId?.let { id ->
            val fill = fillDao.getById(id) ?: return@let null
            fill.cloudId ?: newCloudId().also { fillDao.assignCloudId(id, it) }
        }
        return checklistCloudId to fillCloudId
    }

    override suspend fun localIdsFor(checklistCloudId: String, fillCloudId: String?): Pair<Long, Long?>? {
        val checklist = checklistDao.getByCloudId(checklistCloudId) ?: return null
        val fillId = fillCloudId?.let { fillDao.getByCloudId(it)?.id }
        return checklist.id to fillId
    }

    @OptIn(ExperimentalUuidApi::class)
    private fun newCloudId(): String = Uuid.random().toString()

    private companion object {
        const val TAG = "DeskSync"
    }
}
