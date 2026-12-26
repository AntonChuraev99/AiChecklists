package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk

import androidx.compose.runtime.Immutable
import com.antonchuraev.homesearchchecklist.core.common.api.Intent
import com.antonchuraev.homesearchchecklist.core.common.api.SideEffect
import com.antonchuraev.homesearchchecklist.core.common.api.State
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiAction
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiRecipe
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiStudioUi
import com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet.ItemSheetAction
import com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet.ItemSheetProject
import com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet.ItemSheetUi
import org.jetbrains.compose.resources.StringResource

// Home Deck screen contract (MVI) — FEATURE_SPEC §4 (docs/designs/home-desk-2026-11-27/FEATURE_SPEC.md).
// UI-local state (open tile menu, gallery/export sheet visibility and selection, drag offset, scroll)
// belongs to the Screen, not here.

// ─── Home view (list ⇄ Home) ─────────────────────────────────────────────────

/**
 * Which view the first tab of the v2 shell shows. Persisted in DataStore as a string
 * ([storageKey]) so `core/datastore` does not need this enum (FEATURE_SPEC §6).
 */
enum class HomeView(val storageKey: String) {
    /** The existing v2 Inbox list — what every existing user keeps. */
    Inbox("inbox"),

    /** The widget desk — a choice in the switch; every install starts on the list. */
    Desk("desk"),
}

// ─── State ───────────────────────────────────────────────────────────────────

sealed interface DeskScreenState : State {

    /**
     * Placements not read yet. [showSkeleton] flips to true only after 150 ms
     * ([DESK_SKELETON_DELAY_MILLIS]), so a fast Room read never flashes a skeleton.
     */
    data class Loading(val showSkeleton: Boolean = false) : DeskScreenState

    /** The layout itself could not be read (Room failure). Tile-level failures live in [DeskTileContent.Error]. */
    data class Error(val retrying: Boolean = false) : DeskScreenState

    /**
     * The desk is up.
     *
     * Three channels are kept apart on purpose (DESIGN_SPEC §13): [pack] / placements are the layout,
     * [tileTags] are transient 2 s badges ON tiles, and [voice] (v1b) carries the transcript. A voice
     * op changes placements and adds a tag; the transcript is never derived from either.
     *
     * @property todayEpochDay the local day [headline] and the tiles were computed for. A change while
     *   visible (midnight) recomputes everything except the Morning brief composition (§3.8).
     * @property headline the header state line (DESIGN_SPEC §1.4 + owner decisions 2/3).
     * @property pack the packed layout for the current density, ghost included.
     * @property tiles per-tile content keyed by [DeskPlacement.id]. A placement without an entry is
     *   still loading its data.
     * @property isEmpty no tiles at all (brief off and every tile removed) → `EmptyState`.
     * @property snackbar the one snackbar in the reserved bottom space; the bottom padding grows while
     *   it is non-null, so it is state, not a side effect.
     * @property voiceEditAvailable gates EVERY "Change by voice" entry — tile menu, edit bar and the
     *   tile's accessibility custom action. `false` until epic step 5 ships voice (owner answer 7);
     *   the Screen must not render a voice entry while it is `false`.
     */
    @Immutable
    data class Content(
        val todayEpochDay: Long,
        val headline: DeskHeadline,
        val pack: DeskPackResult,
        val tiles: Map<Long, DeskTileContent>,
        val isEmpty: Boolean,
        val briefEnabled: Boolean,
        val editMode: DeskEditMode? = null,
        val tileTags: List<DeskTileTag> = emptyList(),
        val itemSheet: DeskItemSheetTarget? = null,
        /**
         * Everything the shared item sheet renders while [itemSheet] is open — the same [ItemSheetUi]
         * the Inbox hosts. Non-null only with [itemSheet] AND a loaded row (null for the first frames
         * after a cold open, before the row is read).
         */
        val itemSheetUi: ItemSheetUi? = null,
        /**
         * The sheet offers "Open list" ([DeskIntent.OpenItemSheetList]). False for the system Inbox:
         * it has no detail screen of its own (same rule as the Inbox sheet's "Open project").
         */
        val itemSheetCanOpenList: Boolean = false,
        /** The list the sheet's task lives in; null = the list is gone. */
        val itemSheetProject: ItemSheetProject? = null,
        val snackbar: DeskSnackbar? = null,
        val pinOffer: Boolean = false,
        val exportSupported: Boolean = false,
        val voiceEditAvailable: Boolean = false,
        val voice: DeskVoiceUi? = null,
        val listPicker: DeskListPicker? = null,
        /**
         * The tile the latest Add / AddPreset op created (the first of a preset), for the UI to scroll
         * to and pulse once. Set with that op's [snackbar] (same `opId`), cleared by the next op, Undo,
         * the snackbar's dismissal or leaving the desk — so it never points at a tile that is gone.
         */
        val revealTileId: Long? = null,
        /** The own item a just-finished onboarding Q2 created: its Today row is tinted for 2 s, once. */
        val highlightItemId: String? = null,
        /** Freed cells held for 2 s after a shrinking resize (already applied to [pack]); null otherwise. */
        val ghost: DeskGhost? = null,
        /** The clock the tiles were derived at (minute resolution) — countdowns should read this one. */
        val nowMillis: Long = 0L,
        /** Gates every way into making or changing an AI widget. While `false` the screen shows none of them. */
        val aiWidgetAvailable: Boolean = false,
        /** Making or changing an AI widget; null while [aiWidgetAvailable] is `false`. */
        val aiStudio: DeskAiStudioUi? = null,
        /**
         * A new, untouched desk with fewer than four tasks: the plate row and the dashed place wait. The
         * gallery and ⋮ offer an own widget all the same.
         */
        val aiEntryHeld: Boolean = false,
    ) : DeskScreenState
}

/**
 * "Choose a list" for a per-list tile: the gallery's Checklist / Progress "Add", or "Choose list" on a
 * tile whose list is gone. [choices] are the user's projects (the system Inbox included last).
 */
@Immutable
data class DeskListPicker(val target: DeskListPickTarget, val choices: List<DeskListChoice>)

@Immutable
data class DeskListChoice(val checklistId: Long, val name: String)

sealed interface DeskListPickTarget {
    /** A new tile of [kind] at [size] (gallery). */
    data class NewTile(val kind: DeskTileKind, val size: DeskTileSize) : DeskListPickTarget

    /** Re-bind an existing tile (SourceGone → "Choose list"). */
    data class Rebind(val tileId: Long) : DeskListPickTarget
}

/** Delay before [DeskScreenState.Loading.showSkeleton] turns on (DESIGN_SPEC §3 common states). */
const val DESK_SKELETON_DELAY_MILLIS: Long = 150L

/** Edit Home (DESIGN_SPEC §5.2). Survives rotation and process death via SavedStateHandle. */
@Immutable
data class DeskEditMode(
    val entry: DeskEditEntry,
    val selectedTileId: Long? = null,
)

enum class DeskEditEntry { Overflow, TileMenu, LongPressDrag }

/** The task the shared `ItemDetailsSheet` is open over (right 70% of a row). */
@Immutable
data class DeskItemSheetTarget(val checklistId: Long, val fillId: Long, val fillItemId: String)

// ─── Tile content ────────────────────────────────────────────────────────────

sealed interface DeskTileContent {
    data object Loading : DeskTileContent

    /** "Couldn't load / Your items are safe. / Try again" — logged with `AppLogger.error`. */
    data object Error : DeskTileContent

    /** The bound list was deleted: "The <list> list is gone" + Remove / Choose list. Never auto-removed. */
    data class SourceGone(val lastKnownTitle: String?) : DeskTileContent

    data class Ready(val data: DeskTileData) : DeskTileContent
}

sealed interface DeskTileData {

    /**
     * Today hero (DESIGN_SPEC §3.1 + owner decisions 1–3).
     *
     * @property rows display order: overdue first (oldest first, `error` colour, meta = original date),
     *   then the hero day's pending items by time, untimed last.
     * @property overflowCount every row candidate (overdue + [heroDay] pending) NOT shown as a row:
     *   `rows.size + overflowCount == overdue.size + heroDayPending.size` ([recentlyDone] is outside the
     *   formula). The task on the Next-reminder tile is one of them like any other.
     *   "%d more today" / "%d more tomorrow" (separate string); on a Tomorrow hero overdue is 0 by
     *   definition — overdue blocks the evening switch — so it counts tomorrow's items only.
     *   Example: 3 overdue + 1 today, capacity 2 → rows = the 2 oldest overdue, overflowCount = 2.
     * @property recentlyDone the one item completed within the last hour (`completedAt`), drawn struck
     *   through after the pending rows if a row is free; `null` otherwise.
     * @property done / [total] TODAY's numbers, also while the hero shows tomorrow. `done` = every item
     *   whose `completedAt` is today, in any list and any fill — a ticked item counts even if it was
     *   overdue (the tick cleared its date). `total = done + today's pending`. Only UNDONE overdue items
     *   stay out of both (owner decision 3).
     */
    @Immutable
    data class Today(
        val heroDay: DeskHeroDay,
        val done: Int,
        val total: Int,
        val rows: List<DeskTodayRow>,
        val overflowCount: Int,
        val recentlyDone: DeskTask?,
        val showFirstRunHint: Boolean,
        /**
         * Every UNDONE overdue item, shown as a row or not — "N overdue" in the header. Counting only
         * the overdue [rows] undercounts once overdue items overflow (gate 2.3b, step 2 finding 2).
         */
        val overdueCount: Int = 0,
        /**
         * EVERY row candidate in display order — [rows] is its first `todayRowCapacity` items, the
         * fixed-capacity fallback. A tile that measures its own height (`DeskFitRows`) shows as many of
         * these as fit and counts the rest itself: `candidateRows.size == rows.size + overflowCount`
         * always holds, so "N more today" stays exact whichever list the UI draws from.
         */
        val candidateRows: List<DeskTodayRow> = emptyList(),
        /**
         * R5 ladder step 2: every item completed today (any list, any fill), most recent first, at most
         * `DESK_DONE_TODAY_CAP` — drawn struck under the pending rows as far as the height holds. The same
         * stream [done] counts. [recentlyDone], when set, is this list's first item.
         */
        val doneToday: List<DeskTask> = emptyList(),
        /**
         * R5 ladder step 3: tomorrow's first pending item, only on a Today hero (`null` on a Tomorrow
         * hero), never the item the Next-reminder tile shows.
         */
        val tomorrowNext: DeskTask? = null,
        /**
         * R6 day arc: every task of the hero day as a time + state dot (see [DeskTodaySummary.dayMarks]).
         * Independent of the row capacity.
         */
        val dayMarks: List<DeskDayMark> = emptyList(),
        /**
         * "N left": same number as the header's [DeskHeadline] (overdue + today's pending on a Today
         * hero; tomorrow's pending on a Tomorrow hero; 0 when all done / nothing planned).
         */
        val leftCount: Int = 0,
        /** Every open task of tomorrow, whichever day the hero shows (see [DeskTodaySummary.tomorrowMarks]). */
        val tomorrowMarks: List<DeskDayMark> = emptyList(),
        /** How many of [leftCount] have no date. */
        val undatedCount: Int = 0,
        /** The person has more than one list, so a row may say which one its task is from. */
        val showListNames: Boolean = false,
    ) : DeskTileData

    /**
     * Next reminder (DESIGN_SPEC §3.2). [reminder] `null` = empty state "Nothing coming up". Its task may
     * stand in the Today tile too (FEATURE_SPEC §4.2).
     */
    @Immutable
    data class NextReminder(val reminder: DeskReminder?) : DeskTileData

    /**
     * A real list, or a virtual Example ([isExample], [checklistId] `null`, rows built from the
     * bundled template with `templateItemId` = the template item id). [materializing] is true while
     * the first touch creates the real list; further touches on the same tile wait for it.
     */
    @Immutable
    data class Checklist(
        val checklistId: Long?,
        val title: String,
        val fillName: String?,
        val done: Int,
        val total: Int,
        val uncheckedRows: List<ChecklistFillItem>,
        val isExample: Boolean,
        val materializing: Boolean = false,
        /** The fill [uncheckedRows] come from — a row tick writes to it. `null` only for an Example. */
        val fillId: Long? = null,
        /**
         * Unchecked items due on an earlier local day (the desk's one overdue rule). They lead
         * [uncheckedRows] (stable: list order otherwise kept). 0 for an Example.
         */
        val overdueCount: Int = 0,
        /**
         * Checked leaf items (folder mirrors excluded, as in [done]), latest `completedAt` first, then
         * items with no stamp in list order, at most `DESK_DONE_TODAY_CAP`. The full count is [done]
         * ("8 more" = `done - doneRows.size`). Empty for an Example.
         */
        val doneRows: List<ChecklistFillItem> = emptyList(),
    ) : DeskTileData

    /**
     * @property nextItem the first unchecked item, in the Checklist tile's row order (overdue first);
     *   `null` when nothing is left. Ticking it in place = `DeskIntent.ToggleItem(checklistId, fillId,
     *   nextItem.id, checked = true, DeskItemSurface.Checklist)`.
     * @property fillId the fill [nextItem] lives in (the tile's bound fill); `null` only hand-built.
     * @property nextItemTitle derived from [nextItem]: "Next: Olive oil" / "Start with: Milk" (the UI
     *   picks by `done == 0`).
     */
    @Immutable
    data class Progress(
        val checklistId: Long,
        val title: String,
        val fillName: String?,
        val done: Int,
        val total: Int,
        val nextItem: ChecklistFillItem? = null,
        val fillId: Long? = null,
    ) : DeskTileData {
        val nextItemTitle: String? get() = nextItem?.text
    }

    /**
     * Seven days from today; [DeskWeekDay.dots] is capped at 3 at the source.
     *
     * @property agenda Large only (Wide ignores it): the week's pending dated items in due order, at
     *   most `WEEK_AGENDA_CAP` (6). Same window as [days], so dots and rows never disagree. Rows are
     *   NOT de-duplicated against Today / Next reminder — the week is its own view.
     * @property agendaOverflowCount week items beyond [agenda]. "N more this week" =
     *   `agenda.size - rowsShown + agendaOverflowCount`; `agenda.size + agendaOverflowCount` = every
     *   pending dated item in the 7 days.
     */
    @Immutable
    data class WeekAhead(
        val days: List<DeskWeekDay>,
        val agenda: List<DeskWeekAgendaRow> = emptyList(),
        val agendaOverflowCount: Int = 0,
        /**
         * Local epoch day of the earliest pending dated item AFTER the seven days (`>= today + 7`),
         * for "Quiet week · Next: Dec 29"; `null` = none.
         */
        val nextBeyondWeekEpochDay: Long? = null,
    ) : DeskTileData

    data object QuickCapture : DeskTileData

    /**
     * @property openTotal open items over ALL projects (not just [top]); default = sum over [top] for
     *   hand-built values.
     * @property completedCount projects that are complete (`total > 0 && open == 0`, the Projects
     *   screen's `isComplete`) among ALL projects.
     */
    @Immutable
    data class Projects(
        val projectCount: Int,
        val top: List<DeskProjectSummary>,
        val openTotal: Int = top.sumOf { it.openCount },
        val completedCount: Int = 0,
    ) : DeskTileData

    /**
     * An AI widget. [recipe] is null only with [DeskAiContent.Unsupported]: a newer build stored one this build
     * cannot read.
     */
    @Immutable
    data class Ai(val recipe: DeskAiRecipe?, val content: DeskAiContent) : DeskTileData
}

/** One Today row. [overdue] rows carry their original due day for the meta ("Yesterday", "Nov 25"). */
@Immutable
data class DeskTodayRow(val task: DeskTask, val overdue: Boolean)

/**
 * @property dueAtMillis absolute instant; the UI renders both "10:30 AM" and "In 25 min" from it and
 *   the minute ticker keeps the countdown honest.
 * @property dueToday shows the tonal Done; otherwise the footer reads "Change time".
 * @property missed the due moment passed without a tick ("Missed · Daily" in `error`).
 */
@Immutable
data class DeskReminder(
    val task: DeskTask,
    val dueAtMillis: Long,
    val repeatRule: ReminderRepeatRule?,
    val dueToday: Boolean,
    val missed: Boolean,
)

/**
 * @property dots that day's pending dated items, capped at 3.
 * @property dotListIds the list (checklist id) of each dot, in due order — `dotListIds.size == dots`
 *   when built by `weekAheadTile`; empty from a hand-built value (the UI then falls back to blue).
 * @property count that day's FULL number of pending dated items ([dots] is `min(count, 3)`); defaults
 *  to [dots] for hand-built values.
 */
@Immutable
data class DeskWeekDay(
    val epochDay: Long,
    val isToday: Boolean,
    val dots: Int,
    val dotListIds: List<Long> = emptyList(),
    val count: Int = dots,
)

/**
 * One Week-ahead agenda row: "Fri · Gym 7:00". [task] is the same carrier a Today row holds, so a tap
 * and a tick go through the same item actions (sheet / `ToggleItem`). Every week item is dated, so
 * [dueAtMillis] (= `task.dueAtMillis`) is never null — the row always has a time.
 */
@Immutable
data class DeskWeekAgendaRow(val task: DeskTask, val epochDay: Long, val dueAtMillis: Long)

/**
 * One project on the Projects tile. Counted by the Projects screen's own rule (`toProjectRow`): leaf
 * items of the default fill, folder mirrors excluded; no fill = every template leaf is open.
 *
 * @property total leaf items; [done] = `total - openCount`, derived so the two cannot drift (the
 *   Projects screen derives it the same way). Defaults to [openCount] (nothing done) for hand-built values.
 */
@Immutable
data class DeskProjectSummary(val checklistId: Long, val name: String, val openCount: Int, val total: Int = openCount) {
    /** Every item ticked — the Projects screen's `isComplete` rule. */
    val isComplete: Boolean get() = total > 0 && openCount == 0

    /** Items ticked — R5 Projects Large's 4dp progress bar is `done / total`. */
    val done: Int get() = (total - openCount).coerceAtLeast(0)
}

// ─── Transient feedback ──────────────────────────────────────────────────────

/** Outcome word on a tile tag (DESIGN_SPEC §5.5): "① New", "③ Smaller". Fades after 2 s. */
enum class DeskTagOutcome { New, Smaller, Bigger, Moved, Removed }

/** A tag drawn as an overlay child of the desk Layout, positioned from the tile's bounds. */
@Immutable
data class DeskTileTag(val tileId: Long, val number: Int, val outcome: DeskTagOutcome)

/** The kinds of op one snackbar can undo (FEATURE_SPEC §7). */
enum class DeskOpKind {
    Add, AddPreset, Remove, Resize, Move, ResetToDefault, ItemAdded,

    /** First sign-in replaced a hand-edited local layout with the account's one; Undo keeps the local one. */
    RestoredFromAccount,

    /** Keep of a new AI widget. */
    AiAdd,

    /** Keep of a changed AI widget: a new recipe in the same tile; Undo brings the old one back. */
    AiChange,
}

/**
 * The snackbar in the reserved bottom space. [opId] guards Undo: an Undo for an op that is no longer
 * the latest is ignored with a log line, never applied over newer edits.
 */
@Immutable
data class DeskSnackbar(
    val opId: Long,
    val kind: DeskOpKind,
    val subject: String?,
    val undoable: Boolean = true,
)

// ─── Voice (v1b — always null in v1) ─────────────────────────────────────────

/**
 * Voice live edit (DESIGN_SPEC §5.5). Deliberately its own object: the transcript is what was heard,
 * the op log is what was applied; placements and [DeskScreenState.Content.tileTags] are the result.
 */
@Immutable
data class DeskVoiceUi(
    val transcript: List<DeskTranscriptClause>,
    val heardTail: String,
    val opLog: List<DeskVoiceOp>,
)

/** A parsed clause; [number] links it to its op row and tile tag. */
@Immutable
data class DeskTranscriptClause(val number: Int, val text: String)

@Immutable
data class DeskVoiceOp(val number: Int, val tileId: Long?, val landed: Boolean, val undone: Boolean)

// ─── Intents ─────────────────────────────────────────────────────────────────

/** Where a desk visit came from — `desk_viewed.source`. */
enum class DeskVisitSource { ColdStart, Resume, Tab, ViewToggle, Onboarding }

enum class DeskOpSource { Gallery, Preset, Onboarding, TileMenu, EditBar, Handle, Drag, Accessibility, Ai }

enum class DeskCaptureKind { Photo, Pdf, Link }

/** Which tile a tick came from — `item_checked.surface` (FEATURE_SPEC §12). */
enum class DeskItemSurface {
    Today, Checklist, Reminder,

    /** A Week-ahead (Large) agenda row. Not [Today]: the first-tick pin offer is Today-only. */
    Week,

    /** The round check of the item sheet, whatever tile opened it. */
    Sheet,
}

sealed interface DeskIntent : Intent {
    // Lifecycle / environment
    data class Started(val source: DeskVisitSource) : DeskIntent
    data object Stopped : DeskIntent
    data class EnvironmentChanged(val widthDp: Int, val fontScale: Float) : DeskIntent
    data object Retry : DeskIntent
    data class RetryTile(val tileId: Long) : DeskIntent

    // Items (Today rows, Checklist rows, Next reminder)
    data class ToggleItem(
        val checklistId: Long,
        val fillId: Long,
        val fillItemId: String,
        val checked: Boolean,
        val surface: DeskItemSurface = DeskItemSurface.Today,
    ) : DeskIntent
    data class OpenItem(val target: DeskItemSheetTarget) : DeskIntent
    data object CloseItemSheet : DeskIntent

    /** Any action inside the open shared item sheet (reminder, note, rename, attachments, delete…). */
    data class ItemSheet(val action: ItemSheetAction) : DeskIntent

    /** The sheet's "Open list" row: closes the sheet and opens the item's list (its own fill). */
    data object OpenItemSheetList : DeskIntent

    /** The sheet's "Remind me" switch. */
    data class ItemSheetAlarm(val enabled: Boolean) : DeskIntent
    data class MarkReminderDone(val checklistId: Long, val fillId: Long, val fillItemId: String) : DeskIntent
    data class ChangeReminderTime(val target: DeskItemSheetTarget) : DeskIntent
    data object AddReminder : DeskIntent
    data class AddItemFor(val day: DeskHeroDay) : DeskIntent
    data class OpenOverflow(val day: DeskHeroDay) : DeskIntent

    // Tile actions
    data class OpenChecklist(val checklistId: Long, val fillId: Long?) : DeskIntent
    data class StartNewRound(val checklistId: Long) : DeskIntent

    /**
     * "Add an item" footer on a REAL list's Checklist tile (the Example twin is [AddItemToExample]).
     * Opens the list's own v1 screen, whose add-task input takes the item — the desk has no input of
     * its own. [fillId] = [DeskTileData.Checklist.fillId]: the default fill (or null) opens the list's
     * detail, any other fill opens that fill's screen, so the item lands where the tile's rows come from.
     */
    data class AddItemToChecklist(val checklistId: Long, val fillId: Long?) : DeskIntent

    // Virtual Example tiles — each is a "first touch" that materialises the real list first
    data class OpenExample(val tileId: Long) : DeskIntent
    data class ToggleExampleItem(val tileId: Long, val templateItemId: String, val checked: Boolean) : DeskIntent
    data class AddItemToExample(val tileId: Long) : DeskIntent
    data class Capture(val kind: DeskCaptureKind) : DeskIntent
    data class OpenWeekDay(val epochDay: Long?) : DeskIntent
    data class OpenProject(val checklistId: Long?) : DeskIntent
    data object NewProject : DeskIntent

    // Layout edits — each one is a separately undoable op
    /**
     * @param tileId the tile whose menu opened Edit Home ([DeskEditEntry.TileMenu]): the edit grid
     *   repacks without the brief, so the ViewModel reveals that tile ([DeskScreenState.Content.revealTileId])
     *   instead of leaving the user wherever the old scroll offset now points (QA 2026-12-10 frame 49).
     */
    data class EnterEdit(val entry: DeskEditEntry, val tileId: Long? = null) : DeskIntent
    data object ExitEdit : DeskIntent
    data class SelectTile(val tileId: Long?) : DeskIntent
    data class AddTile(val kind: DeskTileKind, val size: DeskTileSize, val binding: DeskTileBinding, val source: DeskOpSource) : DeskIntent
    data class AddPreset(val presetId: String) : DeskIntent
    data class RemoveTile(val tileId: Long, val source: DeskOpSource) : DeskIntent
    data class ResizeTile(val tileId: Long, val size: DeskTileSize, val source: DeskOpSource) : DeskIntent
    data class MoveTile(val tileId: Long, val toOrder: Int, val source: DeskOpSource) : DeskIntent
    data class Undo(val opId: Long) : DeskIntent
    data class SnackbarDismissed(val opId: Long) : DeskIntent

    // "Choose a list" for per-list tiles (gallery Checklist/Progress, SourceGone → Choose list)
    data class OpenListPicker(val target: DeskListPickTarget) : DeskIntent
    data class PickList(val checklistId: Long) : DeskIntent
    data object DismissListPicker : DeskIntent

    // Settings
    data class SetBriefEnabled(val enabled: Boolean) : DeskIntent
    data object OpenHomeSettings : DeskIntent

    // Export (Glance) + pin offer
    data class RequestExport(val tileId: Long) : DeskIntent
    data class ExportResult(val tileId: Long, val outcome: DeskExportOutcome) : DeskIntent
    data object PinOfferShown : DeskIntent
    data object PinOfferAccepted : DeskIntent
    data object PinOfferDismissed : DeskIntent

    /** Pin the Today tile to the phone, asked for from outside the grid (the hint about it). */
    data object ExportToday : DeskIntent

    /** Everything about making and changing an AI widget ([DeskScreenState.Content.aiStudio]). */
    data class Ai(val action: DeskAiAction) : DeskIntent
}

// ─── Side effects ────────────────────────────────────────────────────────────

/** Inbox sections the desk can deep-link into. */
enum class DeskInboxTarget { Today, Upcoming }

/** One-shot messages; the Screen maps each to a `core/designsystem` string. */
enum class DeskMessage {
    SaveFailed, ItemUpdateFailed, LayoutReset, PinnedToHomeScreen, ExportFailed, HomeFull,

    /** A newer layout from another device replaced the visible one (layout sync, FEATURE_SPEC §5.4). */
    UpdatedFromAnotherDevice,

    /** Creating the real list behind an Example failed for a reason other than the Free limit. */
    ExampleCreateFailed,

    /** The item under the open sheet was deleted elsewhere (another screen, another device). */
    ItemGone,
}

/**
 * Most tiles one desk holds. A rendering cap (the desk is a plain `Column`, not Lazy — DESIGN_SPEC
 * §1.4), not a monetisation limit, so it is a local constant and not a Remote Config key.
 */
const val DESK_MAX_TILES: Int = 24

sealed interface DeskSideEffect : SideEffect {
    data class OpenInbox(val target: DeskInboxTarget) : DeskSideEffect
    data class OpenChecklist(val checklistId: Long, val fillId: Long?) : DeskSideEffect
    data class OpenCalendar(val epochDay: Long?) : DeskSideEffect
    data class OpenAnalyze(val kind: DeskCaptureKind) : DeskSideEffect
    data object OpenProjects : DeskSideEffect
    data object OpenNewProject : DeskSideEffect
    /**
     * Raise the shell's capture dock. [day] = the day the item is FOR ("+ Add for today/tomorrow"):
     * the dock arrives with that day's chip on. Null = a plain add (the Inbox list tile's "+ Add an
     * item"): no date is forced on an item the user only asked to put in a list.
     */
    data class OpenAddItem(val day: DeskHeroDay?) : DeskSideEffect
    /**
     * "Set a reminder" on the Next-reminder tile with nothing to point at. INTERIM: the desk has no
     * capture surface of its own yet (DESIGN_SPEC gap), so the Route raises the Inbox capture dock.
     * A reminder on an EXISTING item opens the shared item sheet instead ([DeskIntent.ChangeReminderTime]).
     */
    data object OpenReminderPlanner : DeskSideEffect
    data object OpenHomeSettings : DeskSideEffect
    data class RequestPinWidget(val spec: DeskExportSpec) : DeskSideEffect
    data object ShowExportManual : DeskSideEffect

    /**
     * Materialising an Example hit the Free checklist limit (read from Remote Config through the
     * existing `UserLimits` gate). Opens the same limit / Premium surface the other create paths
     * use, with paywall source `desk_example`; the Example stays virtual and the touch is not applied.
     */
    data object OpenChecklistLimit : DeskSideEffect
    data class ShowMessage(val message: DeskMessage) : DeskSideEffect

    /** A message from the shared item sheet — the same strings the Inbox shows for the same action. */
    data class ShowSheetMessage(val text: StringResource) : DeskSideEffect

    /** The item sheet refused one more attachment on Free. */
    data class ShowAttachmentLimit(val freeLimit: Int) : DeskSideEffect

    /** "Open externally" in the attachment viewer: a path the platform viewer can read. */
    data class OpenAttachmentExternally(val path: String, val mimeType: String?) : DeskSideEffect

    /** The reminder sheet's "Upgrade" (Free active-reminder ceiling); [source] = paywall attribution. */
    data class OpenPaywall(val source: String) : DeskSideEffect
}
