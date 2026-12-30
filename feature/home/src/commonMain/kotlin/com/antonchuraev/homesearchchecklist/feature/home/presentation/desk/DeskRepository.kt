package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk

import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.currentTimeMillis
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistTransactionRunner
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.DESK_BINDING_CHECKLIST
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.DESK_BINDING_EXAMPLE
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.DESK_BINDING_NONE
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.DeskDao
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.DeskStateEntity
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.DeskTileEntity
import com.antonchuraev.homesearchchecklist.feature.checklist.data.sync.isBindingUnresolved
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.SyncStatus
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiRecipe
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiRecipeCodec
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * The stored desk as the ViewModel reads it.
 *
 * @property placements the tiles this build can render, by stored position. Rows of an unknown kind
 *   are not here — they stay in the table untouched and are re-pushed verbatim (FEATURE_SPEC §5.3).
 * @property seeded a `desk_state` row exists (the desk was seeded or synced on this device).
 * @property pullSettled a complete checklist pull ran since the last binding resolution: a still
 *   pending binding is then `SourceGone`, not `Loading`.
 */
data class DeskLayout(
    val placements: List<DeskPlacement>,
    val briefEnabled: Boolean,
    val seeded: Boolean,
    val pullSettled: Boolean,
    /** The layout was changed by hand on this device (`edited_since_seed`). */
    val editedSinceSeed: Boolean = false,
)

/**
 * The desk's own layout store over `desk_tile` / `desk_state` (FEATURE_SPEC §5.1). Every write is one
 * transaction, so observers (the sync push included) never see half an op.
 *
 * Writes keep each row's `tile_key` and `raw_json`: a known tile edited here is pushed as its raw JSON
 * with the modelled keys overlaid by `DeskSyncRepository`, and an unknown-kind row is never touched. The one
 * part of `raw_json` written here is the recipe of an AI widget (key `ai`), and only when it was changed.
 */
class DeskRepository(
    private val deskDao: DeskDao,
    private val transactionRunner: ChecklistTransactionRunner,
    private val pullSettled: Flow<Boolean>,
    private val logger: AppLogger,
    private val clock: () -> Long = ::currentTimeMillis,
) {
    private val warnedRows = HashSet<String>()

    fun observeLayout(): Flow<DeskLayout> = combine(
        deskDao.observeTiles(),
        deskDao.observeState(),
        pullSettled,
    ) { tiles, state, settled ->
        DeskLayout(
            placements = tiles.mapNotNull { it.toPlacement() },
            briefEnabled = state?.briefEnabled ?: true,
            seeded = state != null,
            pullSettled = settled,
            editedSinceSeed = state?.editedSinceSeed ?: false,
        )
    }

    /** The raw rows + state before an op — what its Undo restores byte for byte. */
    suspend fun snapshot(): DeskRawSnapshot = DeskRawSnapshot(deskDao.getTiles(), deskDao.getState())

    /**
     * Writes the first layout of this device when it has none (FEATURE_SPEC §9): the tiles and the
     * `desk_state` row in one transaction, `edited_since_seed = false`. PENDING_UPLOAD so a signed-in
     * device uploads it once its first-sign-in reconcile found no account layout; the reconcile adopts
     * an existing account layout over an untouched seed. Returns false when a row already existed.
     */
    suspend fun seedIfEmpty(placements: List<DeskPlacement>): Boolean {
        var seeded = false
        transactionRunner.withTransaction {
            if (deskDao.getState() != null) return@withTransaction
            val now = clock()
            deskDao.deleteAllTiles()
            val rows = placements.mapIndexed { index, p -> p.toNewEntity(index, now) }
            if (rows.isNotEmpty()) deskDao.insertTiles(rows)
            deskDao.upsertState(
                DeskStateEntity(
                    updatedAt = now,
                    syncStatus = SyncStatus.PENDING_UPLOAD.value,
                    briefEnabled = true,
                    editedSinceSeed = false,
                ),
            )
            seeded = true
        }
        return seeded
    }

    /**
     * Applies an edited placement list as ONE op: positions follow [placements] order, a placement
     * with `id <= 0` is inserted (new `tile_key`, `raw_json` empty but for a recipe), a known placement missing from the
     * list is deleted, unknown-kind rows are kept after the known ones.
     *
     * @param userEdit true for a hand edit: bumps `updated_at`, marks PENDING_UPLOAD and
     *   `edited_since_seed`. False for the Morning brief recomposition, which is derived on each device
     *   (FEATURE_SPEC §4.3) and must not dirty the synced layout by itself.
     * @return the row ids of the placements that were inserted, in list order (the tile an Add made).
     */
    suspend fun applyPlacements(placements: List<DeskPlacement>, userEdit: Boolean = true): List<Long> {
        var newIds: List<Long> = emptyList()
        transactionRunner.withTransaction {
            val existing = deskDao.getTiles()
            val byId = existing.associateBy { it.id }
            val now = clock()
            val newIndices = ArrayList<Int>()
            val known = placements.mapIndexed { index, p ->
                val row = byId[p.id]
                if (row == null || p.id <= 0L) {
                    newIndices += index
                    p.toNewEntity(index, now)
                } else {
                    row.withPlacement(p, index)
                }
            }
            val unknown = existing.filter { it.toPlacement(warn = false) == null }
                .mapIndexed { i, row -> row.copy(position = known.size + i) }
            deskDao.deleteAllTiles()
            val all = known + unknown
            val ids = if (all.isNotEmpty()) deskDao.insertTiles(all) else emptyList()
            newIds = newIndices.mapNotNull { ids.getOrNull(it) }
            val state = deskDao.getState()
            if (userEdit) {
                deskDao.upsertState(state.bumped(now, editedSinceSeed = true))
            } else if (state == null) {
                deskDao.upsertState(DeskStateEntity(updatedAt = now, syncStatus = SyncStatus.PENDING_UPLOAD.value))
            }
        }
        return newIds
    }

    /** The Morning brief switch — synced with the layout (FEATURE_SPEC §4.3, §5.1). */
    suspend fun setBriefEnabled(enabled: Boolean) {
        transactionRunner.withTransaction {
            val state = deskDao.getState()
            deskDao.upsertState(state.bumped(clock(), editedSinceSeed = true).copy(briefEnabled = enabled))
        }
    }

    /** Undo of an op: the pre-op rows come back as a NEW edit, so they sync like any other (§7). */
    suspend fun restore(snapshot: DeskRawSnapshot) {
        transactionRunner.withTransaction {
            val now = clock()
            deskDao.deleteAllTiles()
            if (snapshot.tiles.isNotEmpty()) deskDao.insertTiles(snapshot.tiles)
            val current = deskDao.getState()
            val base = (current ?: snapshot.state)
            deskDao.upsertState(
                base.bumped(now, editedSinceSeed = true).copy(
                    briefEnabled = snapshot.state?.briefEnabled ?: base?.briefEnabled ?: true,
                ),
            )
        }
    }

    private fun DeskStateEntity?.bumped(now: Long, editedSinceSeed: Boolean): DeskStateEntity {
        val base = this ?: DeskStateEntity(updatedAt = now, syncStatus = SyncStatus.PENDING_UPLOAD.value)
        return base.copy(
            updatedAt = maxOf(now, base.updatedAt + 1),
            syncStatus = SyncStatus.PENDING_UPLOAD.value,
            editedSinceSeed = editedSinceSeed || base.editedSinceSeed,
        )
    }

    private fun DeskTileEntity.toPlacement(warn: Boolean = true): DeskPlacement? {
        val kind = DeskTileKind.entries.firstOrNull { it.name == kind }
        if (kind == null) {
            if (warn && warnedRows.add("kind:$tileKey")) {
                logger.warning(TAG, "desk_tile $tileKey has unknown kind '${this.kind}' — kept, not rendered")
            }
            return null
        }
        val stored = DeskTileSize.entries.firstOrNull { it.name == size }
        // Map on read (a retired size → its successor, see legalSize); the next save writes it back.
        val size = if (stored != null && stored in kind.sizes) {
            stored
        } else {
            val mapped = stored?.let { kind.legalSize(it) } ?: kind.defaultSize
            if (warn && warnedRows.add("size:$tileKey:$size")) {
                logger.warning(TAG, "desk_tile $tileKey: size '$size' not legal for $kind — shown as $mapped")
            }
            mapped
        }
        val binding = when (bindingType) {
            DESK_BINDING_CHECKLIST -> when {
                isBindingUnresolved() -> DeskTileBinding.PendingChecklist(checklistCloudId.orEmpty(), fillCloudId)
                checklistId != null -> DeskTileBinding.Checklist(checklistId!!, fillId)
                // Neither a local nor a cloud id: nothing can resolve it — the VM renders SourceGone.
                else -> DeskTileBinding.Checklist(MISSING_CHECKLIST_ID)
            }
            DESK_BINDING_EXAMPLE -> templateId?.let { DeskTileBinding.Example(it) } ?: DeskTileBinding.None
            else -> DeskTileBinding.None
        }
        return DeskPlacement(
            id = id,
            kind = kind,
            size = size,
            order = position,
            binding = binding,
            briefSlot = briefSlot,
            recipe = if (kind == DeskTileKind.AiWidget) storedRecipe(warn) else null,
        )
    }

    private fun DeskTileEntity.storedRecipe(warn: Boolean): DeskAiRecipe? {
        val stored = DeskAiRecipeCodec.read(rawJson)
        if (stored.problem != null && warn && warnedRows.add("ai:$tileKey:${stored.problem}")) {
            logger.warning(TAG, "desk_tile $tileKey: AI recipe ${if (stored.recipe == null) "not shown" else "adjusted"} — ${stored.problem}")
        }
        return stored.recipe
    }

    /**
     * A move, a resize or a rebind must not rewrite the recipe: this build may have read it with stand-ins, or not
     * at all, and `raw_json` is its only copy.
     */
    private fun DeskTileEntity.rawJsonWith(recipe: DeskAiRecipe?): String =
        if (recipe == null || recipe == DeskAiRecipeCodec.read(rawJson).recipe) rawJson else DeskAiRecipeCodec.write(rawJson, recipe)

    private fun DeskTileEntity.withPlacement(p: DeskPlacement, position: Int): DeskTileEntity {
        val b = p.binding.columns()
        return copy(
            kind = p.kind.name,
            size = p.size.name,
            rawJson = rawJsonWith(p.recipe),
            position = position,
            briefSlot = p.briefSlot,
            bindingType = b.type,
            // A pending binding keeps the ids it has (cloud ids resolve later); others take the new ones.
            checklistId = if (p.binding is DeskTileBinding.PendingChecklist) checklistId else b.checklistId,
            fillId = if (p.binding is DeskTileBinding.PendingChecklist) fillId else b.fillId,
            checklistCloudId = if (bindingChanged(p.binding)) b.checklistCloudId else checklistCloudId,
            fillCloudId = if (bindingChanged(p.binding)) b.fillCloudId else fillCloudId,
            templateId = b.templateId,
        )
    }

    private fun DeskTileEntity.bindingChanged(binding: DeskTileBinding): Boolean = when (binding) {
        is DeskTileBinding.Checklist -> bindingType != DESK_BINDING_CHECKLIST || checklistId != binding.checklistId || fillId != binding.fillId
        is DeskTileBinding.PendingChecklist -> false
        else -> bindingType == DESK_BINDING_CHECKLIST
    }

    @OptIn(ExperimentalUuidApi::class)
    private fun DeskPlacement.toNewEntity(position: Int, now: Long): DeskTileEntity {
        val b = binding.columns()
        return DeskTileEntity(
            tileKey = "t_" + Uuid.random().toString(),
            kind = kind.name,
            size = size.name,
            rawJson = recipe?.let { DeskAiRecipeCodec.write("{}", it) } ?: "{}",
            position = position,
            briefSlot = briefSlot,
            bindingType = b.type,
            checklistId = b.checklistId,
            fillId = b.fillId,
            checklistCloudId = b.checklistCloudId,
            fillCloudId = b.fillCloudId,
            templateId = b.templateId,
            createdAt = now,
        )
    }

    private data class BindingColumns(
        val type: String,
        val checklistId: Long? = null,
        val fillId: Long? = null,
        val checklistCloudId: String? = null,
        val fillCloudId: String? = null,
        val templateId: String? = null,
    )

    private fun DeskTileBinding.columns(): BindingColumns = when (this) {
        DeskTileBinding.None -> BindingColumns(DESK_BINDING_NONE)
        is DeskTileBinding.Checklist -> BindingColumns(DESK_BINDING_CHECKLIST, checklistId = checklistId, fillId = fillId)
        is DeskTileBinding.PendingChecklist -> BindingColumns(DESK_BINDING_CHECKLIST, checklistCloudId = checklistCloudId, fillCloudId = fillCloudId)
        is DeskTileBinding.Example -> BindingColumns(DESK_BINDING_EXAMPLE, templateId = templateId)
    }

    companion object {
        /** A checklist binding with no id at all — never a real row, so it renders `SourceGone`. */
        const val MISSING_CHECKLIST_ID: Long = -1L
        private const val TAG = "DeskRepository"
    }
}

/** The raw desk before an op (rows verbatim, `raw_json` and `tile_key` included). */
data class DeskRawSnapshot(val tiles: List<DeskTileEntity>, val state: DeskStateEntity?)
