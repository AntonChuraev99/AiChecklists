package com.antonchuraev.homesearchchecklist.widget.desk

import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskExportSpec
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileBinding
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind

/** Kinds that show ONE list and so need a binding (DESIGN_SPEC §3.3–3.4). The rest read global data. */
val DeskTileKind.isPerList: Boolean
    get() = this == DeskTileKind.Checklist || this == DeskTileKind.Progress

/** What a launcher widget actually draws from, after its recipe met the current database. */
sealed interface DeskWidgetTarget {
    /** Today, Next reminder, Week ahead, Quick capture, Projects — every list, no binding. */
    data object Global : DeskWidgetTarget

    /** One list; [fillId] `null` = its default fill. */
    data class List(val checklistId: Long, val fillId: Long?) : DeskWidgetTarget

    /**
     * The bound list is gone → "Removed from Gisti · Choose another" (FEATURE_SPEC §10), and the caller
     * logs [reason] with `AppLogger.warning`.
     */
    data class Removed(val reason: String) : DeskWidgetTarget

    /**
     * A per-list widget with nothing to show yet: added from the launcher picker before a list was
     * chosen, or exported from a virtual Example tile (FEATURE_SPEC §9.1 — not a real list until the
     * user touches it). Renders "Choose a list".
     */
    data object NeedsChoice : DeskWidgetTarget
}

/** The database questions [resolveDeskWidgetTarget] asks. `WidgetRepository` answers them from Room. */
interface DeskWidgetBindingLookup {
    suspend fun checklistExists(checklistId: Long): Boolean
    suspend fun fillBelongsTo(fillId: Long, checklistId: Long): Boolean
    suspend fun checklistIdByCloudId(cloudId: String): Long?
    suspend fun fillIdByCloudId(cloudId: String): Long?
}

/**
 * The recipe a widget runs on: the one stored in its Glance state, else — for a widget the launcher
 * picker placed without one — the provider's own kind at its default size. A per-list kind without a
 * stored recipe has nothing to default to, so it stays `null` (→ [DeskWidgetTarget.NeedsChoice]).
 *
 * A stored recipe whose kind disagrees with the provider (a provider re-pointed between releases) is
 * ignored: the provider decides what the launcher reserved space for.
 */
fun effectiveDeskSpec(stored: DeskExportSpec?, providerKind: DeskTileKind?): DeskExportSpec? {
    if (stored != null && (providerKind == null || stored.kind == providerKind)) return stored
    val kind = providerKind ?: return null
    if (kind.isPerList) return null
    return DeskExportSpec(kind = kind, size = kind.defaultSize, binding = DeskTileBinding.None, sourceTileId = null)
}

/**
 * Meets [spec] with the database. Global kinds ignore the binding. Per-list kinds:
 * - a real list that still exists → [DeskWidgetTarget.List]; a deleted fill falls back to the list's
 *   default fill (the list is still there, only "Shopping Saturday" is gone);
 * - a list that was deleted → [DeskWidgetTarget.Removed];
 * - a synced binding resolves through its cloud id, and a cloud id with no local list is Removed too;
 * - no binding / an Example binding → [DeskWidgetTarget.NeedsChoice].
 */
suspend fun resolveDeskWidgetTarget(spec: DeskExportSpec?, lookup: DeskWidgetBindingLookup): DeskWidgetTarget {
    if (spec == null) return DeskWidgetTarget.NeedsChoice
    if (!spec.kind.isPerList) return DeskWidgetTarget.Global
    return when (val binding = spec.binding) {
        DeskTileBinding.None, is DeskTileBinding.Example -> DeskWidgetTarget.NeedsChoice
        is DeskTileBinding.Checklist -> resolveLocal(binding.checklistId, binding.fillId, lookup)
        is DeskTileBinding.PendingChecklist -> {
            val checklistId = lookup.checklistIdByCloudId(binding.checklistCloudId)
                ?: return DeskWidgetTarget.Removed("no local list for cloudId ${binding.checklistCloudId}")
            val fillId = binding.fillCloudId?.let { lookup.fillIdByCloudId(it) }
            resolveLocal(checklistId, fillId, lookup)
        }
    }
}

private suspend fun resolveLocal(checklistId: Long, fillId: Long?, lookup: DeskWidgetBindingLookup): DeskWidgetTarget {
    if (!lookup.checklistExists(checklistId)) return DeskWidgetTarget.Removed("checklist $checklistId deleted")
    val liveFill = fillId?.takeIf { lookup.fillBelongsTo(it, checklistId) }
    return DeskWidgetTarget.List(checklistId, liveFill)
}
