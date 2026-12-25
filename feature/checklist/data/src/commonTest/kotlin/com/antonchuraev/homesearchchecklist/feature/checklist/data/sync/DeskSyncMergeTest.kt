package com.antonchuraev.homesearchchecklist.feature.checklist.data.sync

import com.antonchuraev.homesearchchecklist.core.auth.api.GoogleAuthRepository
import com.antonchuraev.homesearchchecklist.core.auth.api.GoogleAuthState
import com.antonchuraev.homesearchchecklist.core.auth.api.GoogleUser
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.AppResult
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistFillEntity
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.DESK_BINDING_CHECKLIST
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.DeskDao
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.DeskStateEntity
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.DeskTileEntity
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.SyncStatus
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.SyncState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Desk layout sync rules (FEATURE_SPEC §5.4, §13 `DeskSyncMergeTest`): last write wins on the whole
 * document, the PENDING_UPLOAD guard, the three first-sign-in reconcile cases, the seed guard,
 * unknown-kind survival and binding resolution by cloud id.
 */
class DeskSyncMergeTest {

    private val uid = "uid-1"

    // ─── LWW rule ───

    @Test
    fun lww_newerApplies_olderAndEqualSkip() {
        val synced = DeskStateEntity(updatedAt = 100L, syncStatus = SyncStatus.SYNCED.value)
        assertEquals(DeskRemoteDecision.Apply, decideRemoteApply(synced, doc(updatedAt = 101L)))
        assertEquals(DeskRemoteDecision.SkipNotNewer, decideRemoteApply(synced, doc(updatedAt = 99L)))
        assertEquals(DeskRemoteDecision.SkipNotNewer, decideRemoteApply(synced, doc(updatedAt = 100L)))
        assertEquals(DeskRemoteDecision.Apply, decideRemoteApply(null, doc(updatedAt = 1L)))
    }

    @Test
    fun pendingUpload_skipsEvenANewerRemote() {
        val pending = DeskStateEntity(updatedAt = 100L, syncStatus = SyncStatus.PENDING_UPLOAD.value)
        assertEquals(DeskRemoteDecision.SkipLocalPending, decideRemoteApply(pending, doc(updatedAt = 500L)))
    }

    @Test
    fun applyRemote_newer_replacesLayout_keepsLocalIdsByKey_andSignalsTheDesk() = runTest {
        val h = harness()
        h.dao.seed(listOf(tile(1, "a", "Today", "Large"), tile(2, "b", "Projects", "Small")), synced(100L))
        val events = mutableListOf<DeskSyncEvent>()
        backgroundScope.launch { h.repo.events.collect { events += it } }
        runCurrent()

        h.repo.applyRemote(uid, doc(updatedAt = 200L, tiles = """[{"id":"b","kind":"Projects","size":"Square"},{"id":"c","kind":"WeekAhead","size":"Wide"}]"""))
        runCurrent()

        assertEquals(listOf("b", "c"), h.dao.tiles.map { it.tileKey })
        assertEquals(2L, h.dao.tiles.first().id, "a tile known by key keeps its local id")
        assertEquals("Square", h.dao.tiles.first().size)
        assertEquals(200L, h.dao.state?.updatedAt)
        assertEquals(SyncStatus.SYNCED.value, h.dao.state?.syncStatus)
        assertEquals(listOf<DeskSyncEvent>(DeskSyncEvent.RemoteApplied), events)
        assertEquals(listOf(AnalyticsEvents.Desk.SYNC_OUTCOME_REMOTE_APPLIED), h.analytics.outcomes)
    }

    @Test
    fun applyRemote_whileLocalPending_keepsLocal() = runTest {
        val h = harness()
        h.dao.seed(listOf(tile(1, "a", "Today", "Large")), pending(100L))
        h.repo.applyRemote(uid, doc(updatedAt = 300L, tiles = """[{"id":"z","kind":"Today","size":"Wide"}]"""))
        assertEquals(listOf("a"), h.dao.tiles.map { it.tileKey })
        assertEquals(listOf(AnalyticsEvents.Desk.SYNC_OUTCOME_LOCAL_KEPT), h.analytics.outcomes)
    }

    @Test
    fun remoteHeldDuringDrag_appliesWhenReleased() = runTest {
        val h = harness()
        h.dao.seed(listOf(tile(1, "a", "Today", "Large")), synced(100L))
        h.repo.setRemoteHeld(true)
        h.repo.applyRemote(uid, doc(updatedAt = 200L, tiles = """[{"id":"q","kind":"Today","size":"Wide"}]"""))
        assertEquals(listOf("a"), h.dao.tiles.map { it.tileKey }, "nothing lands under a finger")
        h.repo.setRemoteHeld(false)
        runCurrent()
        assertEquals(listOf("q"), h.dao.tiles.map { it.tileKey })
    }

    // ─── First sign-in reconcile ───

    @Test
    fun reconcile_noRemote_uploadsTheLocalLayout() = runTest {
        val h = harness()
        h.dao.seed(listOf(tile(1, "a", "Today", "Large")), synced(100L).copy(editedSinceSeed = false))
        h.firestore.remote = null

        assertTrue(h.repo.reconcileFirstSignIn(uid))
        h.repo.pushPending(uid)

        assertTrue(h.gate.done.contains(uid))
        val uploaded = h.firestore.uploads.single()
        assertEquals("a", Json.parseToJsonElement(uploaded.tilesJson).jsonArray.single().jsonObject["id"]?.jsonPrimitive?.content)
        assertEquals(SyncStatus.SYNCED.value, h.dao.state?.syncStatus)
    }

    @Test
    fun reconcile_untouchedSeed_adoptsRemoteSilently() = runTest {
        val h = harness()
        h.dao.seed(listOf(tile(1, "seed", "Today", "Large")), pending(100L).copy(editedSinceSeed = false))
        h.firestore.remote = doc(updatedAt = 50L, tiles = """[{"id":"acct","kind":"Projects","size":"Small"}]""")
        val events = mutableListOf<DeskSyncEvent>()
        backgroundScope.launch { h.repo.events.collect { events += it } }
        runCurrent()

        assertTrue(h.repo.reconcileFirstSignIn(uid))
        runCurrent()

        assertEquals(listOf("acct"), h.dao.tiles.map { it.tileKey })
        assertEquals(emptyList(), events, "an untouched seed is replaced without a snackbar")
        assertEquals(emptyList(), h.analytics.outcomes)
        assertTrue(h.gate.done.contains(uid))
    }

    @Test
    fun reconcile_handEdited_adoptsRemote_andUndoRestoresLocalAsPending() = runTest {
        val h = harness(clock = { 9_000L })
        val localTiles = listOf(tile(1, "mine", "Today", "Square"))
        h.dao.seed(localTiles, pending(100L).copy(editedSinceSeed = true))
        h.firestore.remote = doc(updatedAt = 5_000L, tiles = """[{"id":"acct","kind":"Projects","size":"Small"}]""")
        val events = mutableListOf<DeskSyncEvent>()
        backgroundScope.launch { h.repo.events.collect { events += it } }
        runCurrent()

        assertTrue(h.repo.reconcileFirstSignIn(uid))
        runCurrent()
        assertEquals(listOf("acct"), h.dao.tiles.map { it.tileKey })
        val restored = assertIs<DeskSyncEvent.RestoredFromAccount>(events.single())
        assertEquals(listOf(AnalyticsEvents.Desk.SYNC_OUTCOME_RESTORED_FROM_ACCOUNT), h.analytics.outcomes)

        h.repo.restoreSnapshot(restored.previous)

        assertEquals(listOf("mine"), h.dao.tiles.map { it.tileKey })
        val state = h.dao.state!!
        assertEquals(SyncStatus.PENDING_UPLOAD.value, state.syncStatus)
        assertTrue(state.updatedAt > 5_000L, "the restore is a NEW edit, newer than the account layout")
        assertTrue(state.editedSinceSeed)
        assertEquals(AnalyticsEvents.Desk.SYNC_OUTCOME_RESTORE_UNDONE, h.analytics.outcomes.last())
    }

    @Test
    fun seedIsNeverUploadedBeforeTheReconcile() = runTest {
        val h = harness()
        h.dao.seed(listOf(tile(1, "seed", "Today", "Large")), pending(100L).copy(editedSinceSeed = false))
        h.firestore.fetchFails = true

        assertFalse(h.repo.reconcileFirstSignIn(uid))
        h.repo.pushPending(uid)

        assertEquals(emptyList(), h.firestore.uploads)
        assertFalse(h.gate.done.contains(uid))
        assertEquals(1, h.logger.errors, "the failed fetch is logged")
    }

    // ─── Push ───

    @Test
    fun push_editDuringPush_staysPending() = runTest {
        val h = harness()
        h.gate.done += uid
        h.dao.seed(listOf(tile(1, "a", "Today", "Large")), pending(100L))
        h.firestore.onUpload = { h.dao.state = h.dao.state!!.copy(updatedAt = 150L) } // an edit lands mid-push

        h.repo.pushPending(uid)

        assertEquals(SyncStatus.PENDING_UPLOAD.value, h.dao.state?.syncStatus)
    }

    /** An AI widget's recipe has no column of its own: the pushed copy must not land over a newer one. */
    @Test
    fun push_recipeEditedDuringPush_isNotOverwritten_andGoesOutNext() = runTest {
        val h = harness()
        h.gate.done += uid
        fun raw(title: String) = """{"id":"w","kind":"AiWidget","size":"Square","ai":{"v":1,"title":"$title"}}"""
        h.dao.seed(listOf(tile(1, "w", "AiWidget", "Square").copy(rawJson = raw("Old"))), pending(100L))
        h.firestore.onUpload = {
            h.firestore.onUpload = {}
            h.dao.tiles = h.dao.tiles.map { it.copy(rawJson = raw("New")) }
            h.dao.state = h.dao.state!!.copy(updatedAt = 150L)
        }

        h.repo.pushPending(uid)
        assertEquals(raw("New"), h.dao.tiles.single().rawJson)

        h.repo.pushPending(uid)
        assertEquals(listOf("[${raw("Old")}]", "[${raw("New")}]"), h.firestore.uploads.map { it.tilesJson })
        assertEquals(SyncStatus.SYNCED.value, h.dao.state?.syncStatus)
    }

    @Test
    fun push_failure_isLogged_andStaysPending() = runTest {
        val h = harness()
        h.gate.done += uid
        h.dao.seed(listOf(tile(1, "a", "Today", "Large")), pending(100L))
        h.firestore.uploadFails = true

        h.repo.pushPending(uid)

        assertEquals(SyncStatus.PENDING_UPLOAD.value, h.dao.state?.syncStatus)
        assertEquals(1, h.logger.errors)
    }

    @Test
    fun push_usesPushTime_neverOlderThanTheLastEdit() = runTest {
        val h = harness(clock = { 7_000L })
        h.gate.done += uid
        h.dao.seed(listOf(tile(1, "a", "Today", "Large")), pending(100L))
        h.repo.pushPending(uid)
        assertEquals(7_000L, h.firestore.uploads.single().updatedAt)
        assertEquals(7_000L, h.dao.state?.updatedAt, "the local LWW key matches the pushed document")
    }

    /** Iteration 9 carry: a failure that repeats on every fetch/snapshot is one error, not one per retry. */
    @Test
    fun sameFailureRepeated_isLoggedAsErrorOnce_aDifferentOneAgain() = runTest {
        val h = harness()
        h.dao.seed(listOf(tile(1, "a", "Today", "Large")), pending(100L))
        h.firestore.fetchFails = true

        repeat(3) { h.repo.reconcileFirstSignIn(uid) }
        assertEquals(1, h.logger.errors)

        h.firestore.fetchFails = false
        h.gate.done += uid
        h.firestore.uploadFails = true
        h.repo.pushPending(uid)
        assertEquals(2, h.logger.errors, "a different failure is still reported")
    }

    @Test
    fun unsupportedPlatform_staysLocal_withOneWarning() = runTest {
        val h = harness()
        h.dao.seed(listOf(tile(1, "a", "Today", "Large")), pending(100L))
        h.firestore.unsupported = true
        assertFalse(h.repo.reconcileFirstSignIn(uid))
        assertFalse(h.repo.reconcileFirstSignIn(uid))
        assertEquals(1, h.logger.warnings)
        assertEquals(0, h.logger.errors)
    }

    // ─── Forward compatibility ───

    @Test
    fun unknownKind_survivesPullEditPush() = runTest {
        val h = harness()
        h.gate.done += uid
        val unknown = """{"id":"x","kind":"AiDigest","size":"Wide","model":{"v":2}}"""
        h.repo.applyRemote(uid, doc(updatedAt = 100L, tiles = """[$unknown,{"id":"t","kind":"Today","size":"Large","accent":"blue"}]"""))

        // An unrelated local edit (resize of the Today tile), as the desk writes it.
        h.dao.tiles = h.dao.tiles.map { if (it.tileKey == "t") it.copy(size = "Wide") else it }
        h.dao.state = h.dao.state!!.copy(updatedAt = 200L, syncStatus = SyncStatus.PENDING_UPLOAD.value)
        h.repo.pushPending(uid)

        val pushed = Json.parseToJsonElement(h.firestore.uploads.single().tilesJson).jsonArray
        assertEquals(unknown, pushed[0].toString())
        assertEquals("""{"id":"t","kind":"Today","size":"Wide","accent":"blue"}""", pushed[1].toString())
    }

    // ─── Bindings ───

    @Test
    fun bindings_resolveByCloudId_unresolvedStayPending_thenResolveAfterPull() = runTest {
        val syncState = MutableStateFlow<SyncState>(SyncState.Idle)
        val h = harness(syncState = syncState)
        h.resolver.local["c-known"] = 42L to null
        h.repo.applyRemote(
            uid,
            doc(
                updatedAt = 100L,
                tiles = """[{"id":"k","kind":"Checklist","size":"Square","bindingType":"checklist","checklistCloudId":"c-known"},""" +
                    """{"id":"u","kind":"Progress","size":"Small","bindingType":"checklist","checklistCloudId":"c-later"}]""",
            ),
        )
        assertEquals(42L, h.dao.tiles[0].checklistId)
        assertNull(h.dao.tiles[1].checklistId, "not pulled yet → PendingChecklist")
        assertEquals("c-later", h.dao.tiles[1].checklistCloudId)
        assertFalse(h.repo.checklistPullSettled.value)

        // The checklist pull brings the list, then completes.
        h.resolver.local["c-later"] = 77L to null
        syncState.value = SyncState.Syncing
        runCurrent()
        syncState.value = SyncState.Idle
        runCurrent()

        assertEquals(77L, h.dao.tiles[1].checklistId)
        assertTrue(h.repo.checklistPullSettled.value, "after a full pull, an unresolved binding is final → SourceGone")
    }

    @Test
    fun push_bindingUploadsCloudIds_neverLocalIds() = runTest {
        val h = harness()
        h.gate.done += uid
        h.resolver.cloud[5L] = "c-5" to "f-5"
        h.dao.seed(
            listOf(tile(1, "p", "Progress", "Small").copy(bindingType = DESK_BINDING_CHECKLIST, checklistId = 5L, fillId = 9L)),
            pending(100L),
        )
        h.repo.pushPending(uid)
        val obj = Json.parseToJsonElement(h.firestore.uploads.single().tilesJson).jsonArray.single().jsonObject
        assertEquals("c-5", obj["checklistCloudId"]?.jsonPrimitive?.content)
        assertEquals("f-5", obj["fillCloudId"]?.jsonPrimitive?.content)
        assertFalse(obj.toString().contains("\"checklistId\""))
    }

    @Test
    fun push_halfResolvedBinding_keepsTheKnownFillCloudId() = runTest {
        // Device B got the desk document before the additional fill F: the list resolved, F did not.
        val h = harness()
        h.gate.done += uid
        h.resolver.cloud[5L] = "c-5" to null // cloudIdsFor(C, fillId = null)
        h.dao.seed(
            listOf(
                tile(1, "p", "Progress", "Small").copy(
                    bindingType = DESK_BINDING_CHECKLIST,
                    checklistId = 5L,
                    fillId = null,
                    checklistCloudId = "c-5",
                    fillCloudId = "f-9",
                ),
            ),
            pending(100L),
        )

        h.repo.pushPending(uid)

        val obj = Json.parseToJsonElement(h.firestore.uploads.single().tilesJson).jsonArray.single().jsonObject
        assertEquals("f-9", obj["fillCloudId"]?.jsonPrimitive?.content, "an unresolved fill must not be dropped (rebinding device A to the default fill)")
        assertEquals("f-9", h.dao.tiles.single().fillCloudId)
    }

    @Test
    fun halfResolvedBinding_resolvesTheFillAfterAPull() = runTest {
        val syncState = MutableStateFlow<SyncState>(SyncState.Idle)
        val h = harness(syncState = syncState)
        h.resolver.local["c-1"] = 42L to null // the list is here, fill f-1 is not yet
        h.repo.applyRemote(
            uid,
            doc(
                updatedAt = 100L,
                tiles = """[{"id":"p","kind":"Progress","size":"Small","bindingType":"checklist","checklistCloudId":"c-1","fillCloudId":"f-1"}]""",
            ),
        )
        assertEquals(42L, h.dao.tiles.single().checklistId)
        assertNull(h.dao.tiles.single().fillId)

        h.resolver.local["c-1"] = 42L to 7L // the checklist pull brought the fill
        syncState.value = SyncState.Syncing
        runCurrent()
        syncState.value = SyncState.Idle
        runCurrent()

        assertEquals(7L, h.dao.tiles.single().fillId, "the fill half resolves by the same mechanism as the list")
    }

    // ─── Harness ───

    private fun doc(updatedAt: Long, tiles: String = "[]", briefEnabled: Boolean = true) =
        DeskSyncData(tilesJson = tiles, briefEnabled = briefEnabled, updatedAt = updatedAt)

    private fun tile(id: Long, key: String, kind: String, size: String) =
        DeskTileEntity(id = id, tileKey = key, kind = kind, size = size, position = id.toInt(), createdAt = 1L)

    private fun synced(at: Long) = DeskStateEntity(updatedAt = at, syncStatus = SyncStatus.SYNCED.value)
    private fun pending(at: Long) = DeskStateEntity(updatedAt = at, syncStatus = SyncStatus.PENDING_UPLOAD.value)

    private class Harness(
        val repo: DeskSyncRepository,
        val dao: FakeDeskDao,
        val firestore: FakeDeskFirestore,
        val gate: FakeGate,
        val resolver: FakeResolver,
        val analytics: FakeAnalytics,
        val logger: CountingLogger,
    )

    private fun TestScope.harness(
        clock: () -> Long = { 1_000L },
        syncState: StateFlow<SyncState> = MutableStateFlow(SyncState.Disabled),
    ): Harness {
        val dao = FakeDeskDao()
        val firestore = FakeDeskFirestore()
        val gate = FakeGate()
        val resolver = FakeResolver()
        val analytics = FakeAnalytics()
        val logger = CountingLogger()
        val repo = DeskSyncRepository(
            deskDao = dao,
            bindingResolver = resolver,
            firestore = firestore,
            authRepository = SignedOutAuth,
            initialSyncGate = gate,
            transactionRunner = { block -> block() },
            checklistSyncState = syncState,
            analytics = analytics,
            scope = CoroutineScope(backgroundScope.coroutineContext),
            logger = logger,
            platformName = "test",
            clock = clock,
        )
        runCurrent()
        return Harness(repo, dao, firestore, gate, resolver, analytics, logger)
    }

    private class FakeDeskDao : DeskDao {
        var tiles: List<DeskTileEntity> = emptyList()
        private val stateFlow = MutableStateFlow<DeskStateEntity?>(null)
        var state: DeskStateEntity?
            get() = stateFlow.value
            set(value) { stateFlow.value = value }
        private var nextId = 100L

        fun seed(tiles: List<DeskTileEntity>, state: DeskStateEntity) {
            this.tiles = tiles
            this.state = state
        }

        override fun observeTiles(): Flow<List<DeskTileEntity>> = MutableStateFlow(tiles)
        override suspend fun getTiles(): List<DeskTileEntity> = tiles.sortedWith(compareBy({ it.position }, { it.id }))
        override suspend fun insertTiles(tiles: List<DeskTileEntity>): List<Long> {
            val withIds = tiles.map { if (it.id == 0L) it.copy(id = nextId++) else it }
            this.tiles = this.tiles.filterNot { old -> withIds.any { it.id == old.id || it.tileKey == old.tileKey } } + withIds
            return withIds.map { it.id }
        }
        override suspend fun deleteAllTiles() { tiles = emptyList() }
        override suspend fun updateResolvedBinding(id: Long, checklistId: Long?, fillId: Long?) {
            tiles = tiles.map { if (it.id == id) it.copy(checklistId = checklistId, fillId = fillId) else it }
        }
        override fun observeState(): Flow<DeskStateEntity?> = stateFlow
        override suspend fun getState(): DeskStateEntity? = state
        override suspend fun upsertState(state: DeskStateEntity) { this.state = state }
        override suspend fun markSyncedIfUnchanged(readUpdatedAt: Long, pushedAt: Long, userId: String): Int {
            val s = state ?: return 0
            if (s.updatedAt != readUpdatedAt || s.syncStatus != SyncStatus.PENDING_UPLOAD.value) return 0
            state = s.copy(syncStatus = SyncStatus.SYNCED.value, userId = userId, updatedAt = pushedAt, lastRemoteUpdatedAt = pushedAt)
            return 1
        }
        override suspend fun updatePushedTile(tileKey: String, rawJson: String, checklistCloudId: String?, fillCloudId: String?) {
            tiles = tiles.map {
                if (it.tileKey == tileKey) it.copy(rawJson = rawJson, checklistCloudId = checklistCloudId, fillCloudId = fillCloudId) else it
            }
        }
        override fun observeFillsWithCompletions(): Flow<List<ChecklistFillEntity>> = emptyFlow()
    }

    private class FakeDeskFirestore : FirestoreSyncDataSource {
        var remote: DeskSyncData? = null
        var fetchFails = false
        var uploadFails = false
        var unsupported = false
        var onUpload: () -> Unit = {}
        val uploads = mutableListOf<DeskSyncData>()

        override suspend fun fetchDesk(userId: String): AppResult<DeskSyncData?> = when {
            unsupported -> AppResult.Error(DeskSyncUnsupported())
            fetchFails -> AppResult.Error(Exception("offline"))
            else -> AppResult.Success(remote)
        }
        override suspend fun uploadDesk(userId: String, data: DeskSyncData): AppResult<Unit> {
            if (unsupported) return AppResult.Error(DeskSyncUnsupported())
            if (uploadFails) return AppResult.Error(Exception("permission-denied"))
            onUpload()
            uploads += data
            return AppResult.Success(Unit)
        }
        override fun observeDesk(userId: String): Flow<AppResult<DeskSyncData?>> = emptyFlow()

        override fun observeChecklistIds(userId: String): Flow<AppResult<List<String>>> = emptyFlow()
        override fun observeChecklist(userId: String, cloudId: String): Flow<AppResult<ChecklistSyncData>> = emptyFlow()
        override suspend fun uploadChecklist(userId: String, data: ChecklistSyncData): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun deleteChecklist(userId: String, cloudId: String): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun uploadBatch(userId: String, checklists: List<ChecklistSyncData>): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun fetchAllChecklists(userId: String): AppResult<List<ChecklistSyncData>> = AppResult.Success(emptyList())
        override fun observeUserDoc(userId: String): Flow<AppResult<UserDocSyncData?>> = emptyFlow()
        override suspend fun findUserIdByGoogleUid(googleUid: String): AppResult<String?> = AppResult.Success(null)
        override suspend fun fetchGalleryTemplate(slug: String): AppResult<GalleryTemplateSyncData?> = AppResult.Success(null)
    }

    private class FakeGate : DeskInitialSyncGate {
        val done = mutableSetOf<String>()
        override suspend fun isDone(uid: String) = uid in done
        override suspend fun markDone(uid: String) { done += uid }
    }

    private class FakeResolver : DeskBindingResolver {
        val local = mutableMapOf<String, Pair<Long, Long?>>()
        val cloud = mutableMapOf<Long, Pair<String, String?>>()
        override suspend fun cloudIdsFor(checklistId: Long, fillId: Long?) = cloud[checklistId]
        override suspend fun localIdsFor(checklistCloudId: String, fillCloudId: String?) = local[checklistCloudId]
    }

    private class FakeAnalytics : AnalyticsTracker {
        val outcomes = mutableListOf<String>()
        override fun setUserId(userId: String) {}
        override fun setUserProperties(properties: Map<String, Any>) {}
        override fun screenView(name: String) {}
        override fun event(name: String, params: Map<String, Any>) {
            if (name == AnalyticsEvents.Desk.SYNC_CONFLICT) outcomes += params[AnalyticsEvents.Desk.PARAM_OUTCOME] as String
        }
    }

    private class CountingLogger : AppLogger {
        var errors = 0
        var warnings = 0
        override fun debug(tag: String, message: String) {}
        override fun info(tag: String, message: String) {}
        override fun warning(tag: String, message: String) { warnings++ }
        override fun error(tag: String, message: String, throwable: Throwable?) { errors++ }
    }

    private object SignedOutAuth : GoogleAuthRepository {
        override val authState: StateFlow<GoogleAuthState> = MutableStateFlow(GoogleAuthState.NotAuthenticated)
        override suspend fun signInWithGoogle(): Result<GoogleUser> = Result.failure(UnsupportedOperationException())
        override suspend fun signOut() {}
        override suspend fun getIdToken(): String? = null
        override suspend fun restoreSession() {}
    }
}
