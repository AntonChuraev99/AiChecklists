package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai

import androidx.compose.runtime.Immutable
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskListData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTask
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileSize
import kotlinx.datetime.TimeZone

// What an AI widget shows, counted on the device (FEATURE_SPEC §5.1). The desk tile, the draft and the phone
// widget all draw a DeskAiContent; none of them counts anything itself.

/** Numbers and items only, never finished text: every surface words them from the same resources. */
@Immutable
sealed interface DeskAiContent {

    /**
     * @property number the number of the phrase. Countdown: whole days, 0 = today, negative = days ago. Never capped.
     * @property total Progress: all leaf items. Left without a period: open + done leaf items. Else null.
     * @property goal Done: the goal the user named, else null.
     * @property targetEpochDay Countdown: the day on the calendar sheet.
     * @property sourceTitle the list's display name; null = all lists.
     * @property checklistId the list a tap opens; null = all lists, or a list that does not exist yet.
     * @property sourceIsEmpty the source has no items at all: "None yet", not "All done".
     * @property isComplete everything is ticked, the goal is reached, or nothing is left to do in the period. A
     *   countdown: its task is ticked. False for an empty source.
     */
    @Immutable
    data class Ready(
        val number: Int,
        val drawing: DeskAiDrawing,
        val sheet: DeskAiSheetData,
        val total: Int? = null,
        val goal: Int? = null,
        val targetEpochDay: Long? = null,
        val sourceTitle: String? = null,
        val checklistId: Long? = null,
        val sourceIsEmpty: Boolean = false,
        val isComplete: Boolean = false,
    ) : DeskAiContent

    /** The bound list was deleted: "Choose list". On the desk this is `DeskTileContent.SourceGone`. */
    data class SourceGone(val lastKnownTitle: String?) : DeskAiContent

    /** The countdown has no day: the task was deleted or lost its date, or no task has one. "Choose date". */
    data object TargetGone : DeskAiContent

    /** The recipe is newer than this build: "Update Gisti". */
    data object Unsupported : DeskAiContent
}

/**
 * What the drawn object needs. Limits such as "a shelf holds 20" belong to the drawing, not here.
 *
 * @property done books, plates, leaves, balls that are there; for `left` the things still to buy.
 * @property ahead places still to be filled (dashed); 0 when there is no goal or total.
 * @property share 0..1 of the whole, for the roller.
 */
@Immutable
data class DeskAiDrawing(val done: Int, val ahead: Int = 0, val share: Float = 0f)

/** The cream sheet of the Large size. */
@Immutable
sealed interface DeskAiSheetData {
    /** Open items, overdue first; not cut to what fits. [openCount] is the full number for "N more". */
    @Immutable
    data class Rows(val rows: List<DeskTask>, val openCount: Int = rows.size) : DeskAiSheetData

    /** Monday to Sunday of the current week, and one open task of today. */
    @Immutable
    data class Week(val days: List<DeskAiDay>, val today: DeskTask?) : DeskAiSheetData

    /** Every day of the current month, and one open task of today. */
    @Immutable
    data class Month(val days: List<DeskAiDay>, val today: DeskTask?) : DeskAiSheetData
}

/** @property isDone at least one item was ticked on that day. */
@Immutable
data class DeskAiDay(val epochDay: Long, val isDone: Boolean, val isToday: Boolean, val isAhead: Boolean)

/** The data a recipe is counted over. The desk and the phone widget build it from their own streams. */
sealed interface DeskAiSourceData {
    /** Every live list; only default fills count as open, every fill counts as done. */
    data class AllLists(val lists: List<DeskListData>) : DeskAiSourceData

    /** @property fill the bound fill, or the list's default one. */
    data class OneList(val list: DeskListData, val fill: ChecklistFill) : DeskAiSourceData

    /** A draft over a list that Keep will create: the zero state of the measure. */
    data class NewList(val name: String) : DeskAiSourceData

    data class Gone(val lastKnownTitle: String?) : DeskAiSourceData
}

/**
 * @property completed ticked items with a `completedAt`, in every fill of the source, since the start of the
 *   recipe's period at least. `completedTasks` of the desk derivation builds them.
 * @property inboxTitle the Inbox's localized name.
 * @property lists every live list: a countdown may name a task of another list than the one the widget shows.
 */
data class DeskAiInput(
    val source: DeskAiSourceData,
    val completed: List<DeskTask>,
    val nowMillis: Long,
    val timeZone: TimeZone,
    val inboxTitle: String,
    val lists: List<DeskListData> = emptyList(),
)

/** The only place that counts for an AI widget. Pure: no clock, no storage, no text. */
fun interface DeskAiEvaluator {
    fun evaluate(recipe: DeskAiRecipe, input: DeskAiInput): DeskAiContent
}

/** How much of the tile a surface has room for. One geometry: a bigger frame only adds, it never moves a part. */
enum class DeskAiFrame {
    /** One row of a resized phone widget: title and phrase. */
    Line,

    /** Title, phrase, object. */
    Square,

    /** Square plus the sheet. */
    Large,
    ;

    companion object {
        /** For grid cells, on the desk and on a launcher alike. */
        fun of(cols: Int, rows: Int): DeskAiFrame = when {
            rows <= 1 -> Line
            cols >= DeskTileSize.Large.cols -> Large
            else -> Square
        }
    }
}
