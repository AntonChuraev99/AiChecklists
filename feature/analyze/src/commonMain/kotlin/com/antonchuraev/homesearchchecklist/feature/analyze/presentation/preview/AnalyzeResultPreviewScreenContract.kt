package com.antonchuraev.homesearchchecklist.feature.analyze.presentation.preview

import androidx.compose.ui.graphics.ImageBitmap
import com.antonchuraev.homesearchchecklist.core.common.api.Intent
import com.antonchuraev.homesearchchecklist.core.common.api.State
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.dates.DatesLeftInText
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.dates.FoundItemDate
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.dates.ReminderRoom
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.model.ReviewSource
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistItem

/**
 * Soft recommendation for how many items a freshly generated checklist should start with. NOT a
 * hard cap: when the AI returns more than this, the preview includes the first
 * [MAX_RECOMMENDED_ITEMS] by default and surfaces the remainder in an expandable "show more"
 * section so nothing is lost and the user can add any back. Defined once here and reused by the VM,
 * the UI and the tests. Applies only to the FLAT (folders-off) path.
 */
const val MAX_RECOMMENDED_ITEMS = 10

data class AnalyzeResultPreviewScreenState(
    val isLoading: Boolean = true,
    val checklistName: String = "",
    /**
     * Items that WILL be created (the included set), in display order. For the flat path this
     * starts at the first [MAX_RECOMMENDED_ITEMS] of the generated list (soft cap); the rest live
     * in [overflowItems] until the user adds them. In folder mode this mirrors the structured
     * leaves but creation uses [structuredItems] instead.
     */
    val editableItems: List<String> = emptyList(),
    /**
     * Generated items held back by the soft cap (everything beyond [MAX_RECOMMENDED_ITEMS]), in
     * order. Shown in a collapsed "show N more" section; adding moves an item into [editableItems].
     * Always empty in folder mode and whenever the AI returned ≤ [MAX_RECOMMENDED_ITEMS] items.
     */
    val overflowItems: List<String> = emptyList(),
    /** Whether the collapsed "show N more" overflow section is expanded. */
    val isOverflowExpanded: Boolean = false,
    val newItemText: String = "",
    val summary: String? = null,
    val isFillMode: Boolean = false,
    val fillDefault: Boolean = false,
    val fillDefaultItems: List<ChecklistFillItem> = emptyList(),
    val targetChecklistName: String? = null,
    val isCreating: Boolean = false,
    val error: String? = null,
    /**
     * True when the AI returned a folder structure, i.e. there is something to fold. Drives ONLY
     * the visibility of the "Use folders" toggle — when the AI returned a flat list there is
     * nothing to organize, so the toggle is hidden. Whether folders are actually used is
     * [useFolders]. Always false in fill mode.
     */
    val aiReturnedFolders: Boolean = false,
    /**
     * User's choice for the "Use folders" toggle. DEFAULT OFF: a generated checklist is created
     * flat unless the user opts in. When true the preview renders the read-only tree
     * ([structuredItems]) and creates with `foldersEnabled = true` (the soft cap is skipped — the
     * structure already organizes many items). When false the preview renders the editable flat
     * list ([editableItems] + [overflowItems]) and creates a flat checklist. Always false in fill
     * mode and when [aiReturnedFolders] is false.
     */
    val useFolders: Boolean = false,
    /**
     * Flat list of items WITH their tree links (parentId/type), preserved verbatim from the AI
     * result. Used for the indented read-only preview and for creating the checklist when
     * [useFolders] is true. Empty for a flat (legacy) AI response.
     */
    val structuredItems: List<ChecklistItem> = emptyList(),
    /** Set while a new, not yet saved list is looked through; null in fill mode. */
    val reviewSource: ReviewSource? = null,
    /** The analysed photo; null for other sources and while it loads. */
    val photo: ImageBitmap? = null,
    /** Every project the list can be added to (never the system Inbox). */
    val projects: List<Checklist> = emptyList(),
    /** Where the items go; null = a new list named [checklistName]. */
    val targetProject: Checklist? = null,
    /** `matchKey`s of what is still to do in [targetProject]. */
    val targetOpenKeys: Set<String> = emptySet(),
    /** Remote Config `max_checklist_items`. */
    val maxItems: Int = Int.MAX_VALUE,
    /** The user's taps, aligned with [editableItems]; null = not touched. */
    val choices: List<Boolean?> = emptyList(),
    /** Dates found in the item texts, by text. */
    val foundDates: Map<String, FoundItemDate> = emptyMap(),
    /** Texts whose date the person took off: they are saved as they are. */
    val datesTakenOff: Set<String> = emptySet(),
    /** How many reminders the free plan still has room for; null = no limit. */
    val reminderRoom: ReminderRoom? = null,
    val isProjectPickerOpen: Boolean = false,
    /** "Save this list first?" on the way out of a review. */
    val isLeaveDialogOpen: Boolean = false,
) : State {
    val isReview: Boolean get() = reviewSource != null

    /** [editableItems] as the review shows them. */
    val rows: List<ReviewRow> = rowsWithDates(
        rows = reviewRows(editableItems, choices, targetOpenKeys),
        dates = foundDates - datesTakenOff,
        left = reminderRoom?.left,
    )

    /** [structuredItems] with their dates, by item id: what the folder view shows. */
    val folderDates: Map<String, FoundItemDate>
        get() = structuredItems.filterNot { it.isFolder }.let { items ->
            val rows = items.map { ReviewRow(it.text, included = true, alreadyThere = false) }
            rowsWithDates(rows, foundDates - datesTakenOff, reminderRoom?.left)
                .mapIndexedNotNull { index, row -> row.date?.let { items[index].id to it } }
                .toMap()
        }

    /** The dates that stay in the text because the free plan has no room for them; null = all are set. */
    val datesLeftInText: DatesLeftInText?
        get() {
            val room = reminderRoom ?: return null
            val saved = if (showsFolders) structuredItems.map { it.text } else rows.filter { it.included }.map { it.text }
            val over = saved.count { it in foundDates && it !in datesTakenOff } - room.left
            return if (over > 0) DatesLeftInText(over, room.limit) else null
        }

    /** Folders are kept only by a new list; a project gets the plain items. */
    val showsFolders: Boolean get() = useFolders && targetProject == null

    /** How many items the main button saves. */
    val selectedCount: Int
        get() = if (showsFolders) structuredItems.count { !it.isFolder } else rows.count { it.included }

    val roomLeft: Int get() = roomFor(targetProject, maxItems)
    val isOverLimit: Boolean get() = isReview && selectedCount > roomLeft

    /**
     * True when the soft cap actually held something back, so the UI shows the recommendation
     * line + the "show N more" section. Only meaningful on the flat path.
     */
    val hasOverflow: Boolean get() = overflowItems.isNotEmpty()
}

sealed interface AnalyzeResultPreviewScreenIntent : Intent {
    data object OnBackClick : AnalyzeResultPreviewScreenIntent
    data class OnChecklistNameChanged(val name: String) : AnalyzeResultPreviewScreenIntent
    data class OnRemoveItem(val index: Int) : AnalyzeResultPreviewScreenIntent
    data class OnNewItemTextChange(val text: String) : AnalyzeResultPreviewScreenIntent
    data object OnAddItem : AnalyzeResultPreviewScreenIntent
    data object OnCreateChecklist : AnalyzeResultPreviewScreenIntent
    data object OnDismissError : AnalyzeResultPreviewScreenIntent

    /** Toggle "Use folders" (only available when [AnalyzeResultPreviewScreenState.aiReturnedFolders]). */
    data class OnUseFoldersChanged(val enabled: Boolean) : AnalyzeResultPreviewScreenIntent

    /** Expand/collapse the soft-cap "show N more" overflow section. */
    data object OnToggleOverflowExpanded : AnalyzeResultPreviewScreenIntent

    /** Add a single held-back overflow item (by its index in [overflowItems]) into the included set. */
    data class OnAddOverflowItem(val index: Int) : AnalyzeResultPreviewScreenIntent

    /** Add every held-back overflow item into the included set (include all). */
    data object OnAddAllOverflowItems : AnalyzeResultPreviewScreenIntent

    /** Leave a reviewed row out, or take it back. */
    data class OnToggleItem(val index: Int) : AnalyzeResultPreviewScreenIntent

    /** Take the date off the item with [text]; the words stay in it. */
    data class OnTakeDateOff(val text: String) : AnalyzeResultPreviewScreenIntent

    data object OnOpenProjectPicker : AnalyzeResultPreviewScreenIntent
    data object OnDismissProjectPicker : AnalyzeResultPreviewScreenIntent

    /** Null = "make a new list". */
    data class OnProjectSelected(val checklistId: Long?) : AnalyzeResultPreviewScreenIntent

    /** "Save this list first?": stay on the screen. */
    data object OnDismissLeaveDialog : AnalyzeResultPreviewScreenIntent

    /** "Save this list first?": save as a new list. */
    data object OnSaveBeforeLeave : AnalyzeResultPreviewScreenIntent

    /** "Save this list first?": throw the list away. */
    data object OnLeaveWithoutSaving : AnalyzeResultPreviewScreenIntent
}
