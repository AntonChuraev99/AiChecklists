package com.antonchuraev.homesearchchecklist.feature.home.presentation.today

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.inbox_add_task_row
import aichecklists.core.designsystem.generated.resources.today_all_done_description
import aichecklists.core.designsystem.generated.resources.today_all_done_title
import aichecklists.core.designsystem.generated.resources.today_empty_state_description
import aichecklists.core.designsystem.generated.resources.today_empty_state_description_no_capture
import aichecklists.core.designsystem.generated.resources.today_empty_state_title
import aichecklists.core.designsystem.generated.resources.today_error_description
import aichecklists.core.designsystem.generated.resources.today_error_retry
import aichecklists.core.designsystem.generated.resources.today_error_title
import aichecklists.core.designsystem.generated.resources.today_no_checklists_description
import aichecklists.core.designsystem.generated.resources.today_no_checklists_title
import aichecklists.core.designsystem.generated.resources.today_open_menu
import aichecklists.core.designsystem.generated.resources.today_section_past_due
import aichecklists.core.designsystem.generated.resources.today_section_today
import aichecklists.core.designsystem.generated.resources.today_title
import com.antonchuraev.homesearchchecklist.core.common.api.State
import com.antonchuraev.homesearchchecklist.desingsystem.components.EmptyState
import com.antonchuraev.homesearchchecklist.desingsystem.components.NoDockReserve
import com.antonchuraev.homesearchchecklist.desingsystem.components.rememberDockReservePadding
import com.antonchuraev.homesearchchecklist.desingsystem.containers.AppScaffold
import com.antonchuraev.homesearchchecklist.desingsystem.containers.adaptiveContentWidth
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.checklistDisplayName
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.homeFullDate
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.stringResource

// ---------------------------------------------------------------------------
// TodayScreen — "My Day" view
//
// Displays all reminders (checklist-level + item-level) that fire today,
// grouped into "Past due" (reminderAt < now, within today) and "Today"
// (reminderAt >= now, within today) sections via stickyHeader.
//
// This file is UI-only. ViewModel + data wiring is handled by @android-expert.
// State is modelled here with stub data classes so the composable is
// testable and previewable without Koin/Room dependencies.
//
// Design decisions:
//  - ListItem-style rows (no AppCard per item) — cleaner, TickTick-like.
//    Cards add visual weight; a flat list with dividers is more appropriate
//    for a dense reminder-view. AppCard is reserved for checklist tiles on
//    the Lists tab where hierarchy needs more prominence.
//  - stickyHeader for sections — standard LazyColumn pattern.
//  - "Past due" section uses errorContainer/onErrorContainer for soft accent
//    without being alarming. MD3 error role is for validation; error-container
//    (lighter) is the right choice for a "gentle warning" state.
//  - Empty state reuses the design-system EmptyState component as required.
//  - Loading state uses CircularProgressIndicator (full-screen centered) —
//    consistent with existing screens (MainScreen.kt:132).
//  - Accessibility: each reminder row has semantics role Button + merged
//    contentDescription combining time + item + checklist name.
// ---------------------------------------------------------------------------

// ---------------------------------------------------------------------------
// Data models (stub — ViewModel will supply real instances)
// ---------------------------------------------------------------------------

/**
 * A single reminder entry shown in TodayScreen.
 *
 * @param id Stable unique key for `items(key = …)`.
 * @param itemName The name of the checklist item (or null if checklist-level reminder).
 * @param checklistName Parent checklist title — always shown as context.
 * @param checklistId Used for navigation to ChecklistDetail.
 * @param focusItemId Item to scroll to and highlight on ChecklistDetail — the reminder's item id, or
 *   null for a checklist-level reminder. A tap opens the standard checklist page (the one Projects
 *   opens), never FillDetail: item reminders come from the DEFAULT fill, which ChecklistDetail is.
 * @param timeLabel Human-readable time string, e.g. "14:30" or "09:00".
 * @param isPastDue True if reminderAt < nowMillis within today.
 * @param isRecurring True if this is a recurring reminder (visual indicator only).
 * @param isInbox True when the parent is the system Inbox: [checklistName] is then the stored name,
 *   frozen in the creating language, and the row prints the localized Inbox name instead.
 */
data class TodayReminderItem(
    val id: String,
    val itemName: String?,
    val checklistName: String,
    val checklistId: Long,
    val focusItemId: String?,
    val timeLabel: String,
    val isPastDue: Boolean,
    val isRecurring: Boolean = false,
    val isInbox: Boolean = false,
)

/**
 * Screen state for TodayScreen.
 * ViewModel emits one of these states; UI renders accordingly.
 */
sealed interface TodayScreenState : State {
    data object Loading : TodayScreenState
    data object Empty : TodayScreenState

    /** All reminders done for today (checked or completed). */
    data object AllDone : TodayScreenState

    /** No checklists created yet — show onboarding-promo state. */
    data object NoChecklists : TodayScreenState

    /**
     * Reminders could not be loaded (repository/DB failure).
     *
     * Carries no payload by design: the technical detail (exception + message) goes to
     * [com.antonchuraev.homesearchchecklist.core.common.api.AppLogger] only. The UI shows a
     * localized, actionable message from `strings.xml` — never a raw exception message,
     * which is untranslated, meaningless to users, and frequently null.
     */
    data object Error : TodayScreenState

    data class Success(
        /** The day shown; the screen words it in the app's language. */
        val epochDay: Long,
        val pastDue: List<TodayReminderItem>,
        val today: List<TodayReminderItem>,
    ) : TodayScreenState
}

/**
 * Does [TodayBody] host the add-task action INSIDE its own placeholder for this state?
 *
 * The single source of truth for a decision that has two readers on two different sides of the pager:
 *  - [TodayBody] builds its `EmptyState(action = …)` slot from it;
 *  - the host ([com.antonchuraev.homesearchchecklist.feature.home.presentation.calendar.CalendarScreen])
 *    withholds its PINNED add-task row for exactly these states.
 *
 * Written once because the failure mode of writing it twice is visible: agree wrongly one way and the
 * screen shows two controls both labelled "Add task" (two identically-named nodes — ambiguous to a
 * screen reader and to every UI test matching on the label); agree wrongly the other way and an empty
 * Today page has no way to add a task at all, which on Compact is this tab's ONLY route into the
 * capture dock.
 *
 * ## Why these three states and not the others
 * - `Empty` / `AllDone` — nothing to act on, the placeholder fills the screen, and the placeholder is
 *   where the eye is. These are the states the owner's request is about ("All clear / Nothing is
 *   scheduled…").
 * - `NoChecklists` joined them on 2026-08-19. It used to be excluded because it carried a CTA of its
 *   own — but that CTA was "Create Checklist", the last one on this surface still naming a checklist
 *   where everything else names a task, and its tap navigated TWICE (the ViewModel pushed Templates
 *   while the host pushed CreateChecklist on the same click). Replacing it with the add-task action
 *   rather than stacking a second button under it is what keeps the placeholder a one-button
 *   placeholder.
 * - `Error` still carries its own CTA ("Retry"). Stacking a second button under it would make the
 *   placeholder a two-button dialog, and the pinned row is still on screen there — so nothing is lost.
 * - `Loading` and `Success` render no placeholder at all, so there is no slot to put anything in.
 */
internal fun TodayScreenState.hostsAddTaskAction(): Boolean = when (this) {
    TodayScreenState.Empty,
    TodayScreenState.AllDone,
    TodayScreenState.NoChecklists,
    -> true
    TodayScreenState.Loading,
    TodayScreenState.Error,
    is TodayScreenState.Success,
    -> false
}

// ---------------------------------------------------------------------------
// TodayScreen — root composable
// ---------------------------------------------------------------------------

/**
 * "Today" (My Day) screen — shows all reminders scheduled for today.
 *
 * @param state Current screen state (Loading / Empty / AllDone / NoChecklists / Success).
 * @param drawerState Lifted [DrawerState] from App.kt — hamburger opens it.
 *   Null on Medium/Expanded where NavigationRail/PermanentDrawer is always visible —
 *   in that case the hamburger icon is omitted from the TopAppBar.
 * @param onReminderClick Navigation callback. Receives checklistId and optional focusItemId; both
 *        open ChecklistDetail(checklistId, focusItemId).
 * @param onRetry Called from the [TodayScreenState.Error] retry CTA — re-fetches reminders.
 * @param onBack Optional explicit back affordance, rendered as the TopAppBar back arrow ONLY when
 *   [drawerState] is null (with a drawer the hamburger owns that slot).
 *
 *   Required by hosts that PUSH this screen instead of showing it as a top-level destination — the
 *   v2 shell reaches Today from the Overview tab, where Today is not a tab, so the bottom bar and
 *   FAB are hidden and `drawerState` is null. Without an arrow the only way off the screen would be
 *   Android's system BACK: on iOS `PlatformBackHandler` is a no-op and Navigation 3
 *   has no browser-history integration, so the user would be stranded on a production platform.
 *   Every other pushed destination (Mcp / Settings / UpdateFeed / AiChat) already passes one.
 *
 *   Null (the default) → no arrow, i.e. rendering is identical to before for every existing caller.
 * @param modifier Optional modifier for the root scaffold.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(
    state: TodayScreenState,
    drawerState: DrawerState?,
    onReminderClick: (checklistId: Long, focusItemId: String?) -> Unit,
    onRetry: () -> Unit,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    AppScaffold(
        title = stringResource(Res.string.today_title),
        // The hamburger wins whenever a drawer exists (AppScaffold prefers navigationIcon over
        // onBackButtonClick anyway — spelled out here so the precedence is visible at this call site
        // and cannot flip if AppScaffold's resolution order is ever touched).
        onBackButtonClick = if (drawerState == null) onBack else null,
        navigationIcon = if (drawerState != null) {
            {
                IconButton(onClick = { scope.launch { drawerState.open() } }) {
                    Icon(
                        imageVector = Icons.Filled.Menu,
                        contentDescription = stringResource(Res.string.today_open_menu),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else null,
        scrollBehavior = scrollBehavior,
    ) {
        TodayBody(
            state = state,
            onReminderClick = onReminderClick,
            onRetry = onRetry,
        )
    }
}

/**
 * Renders the Today screen body (without the [AppScaffold] wrapper).
 *
 * Used directly inside the Calendar tab host so the tab area gets the Today
 * agenda content without nesting a second top bar. The standalone
 * [TodayScreen] composable wraps this body in [AppScaffold].
 *
 * @param onRetry Called from the [TodayScreenState.Error] retry CTA — re-fetches reminders.
 * @param contentBottomPadding extra bottom inset the HOST reserves below the agenda list (v2 shell:
 *   bottom bar + chat FAB). 0.dp — the default, and what the standalone [TodayScreen] and the
 *   control-arm Calendar tab pass — reproduces the previous padding exactly.
 * @param canCapture whether the HOST offers a quick-capture input for this body. Only the empty
 *   state reads it, and only to pick its wording: this body has three hosts and just one of them
 *   (the v2 Calendar tab) has a capture affordance, so the capture-aware copy — which points at an
 *   input — is a lie on the standalone Today route and on the classic Calendar screen, neither of
 *   which renders a FAB or a dock. Default false = the neutral wording, i.e. every existing caller
 *   is correct without a change.
 * @param onAddTaskClick non-null makes the empty states that [hostsAddTaskAction] names carry an
 *   "Add task" button INSIDE the placeholder (owner request, 2026-08-17 — the Calendar page's own CTA
 *   was the reference). Null — the default, and what the standalone [TodayScreen] and the classic
 *   Calendar tab pass — renders exactly what it rendered before.
 *
 *   The HOST must withhold its pinned add-task row for precisely the states [hostsAddTaskAction]
 *   returns true for, which is why that predicate is public and shared rather than a `when` written
 *   twice. Both readers derive from it, so "the button is here" and "the row is not there" cannot
 *   drift into a screen with two "Add task" controls or none at all.
 */
@Composable
fun TodayBody(
    state: TodayScreenState,
    onReminderClick: (checklistId: Long, focusItemId: String?) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    contentBottomPadding: Dp = 0.dp,
    /**
     * The host's capture-dock overlay reach, in px, added to the agenda's bottom content padding in
     * its MEASURE pass (it moves with the keyboard). Default: no dock.
     */
    dockReservePx: () -> Int = NoDockReserve,
    canCapture: Boolean = false,
    onAddTaskClick: (() -> Unit)? = null,
) {
    // ONE nullable callback, gated by the SAME predicate the host reads, handed to every branch
    // [hostsAddTaskAction] covers. Deriving it once rather than inline per branch is what makes the
    // two sides consistent by construction: if the predicate says false this is null and no branch can
    // draw a button, and if it says true for a branch that forgot to wire it, the branch renders no
    // action while the host has already withheld its row. Guarded by CONSTRUCTION rather than by a
    // test: both sides read this one predicate, so there is no second reader to drift from it.
    val onAddTask: (() -> Unit)? = onAddTaskClick?.takeIf { state.hostsAddTaskAction() }

    Box(modifier = modifier.fillMaxSize()) {
        when (state) {
            TodayScreenState.Loading -> TodayLoadingContent()

            TodayScreenState.Empty -> EmptyState(
                icon = Icons.Outlined.WbSunny,
                title = stringResource(Res.string.today_empty_state_title),
                description = if (canCapture) {
                    stringResource(Res.string.today_empty_state_description)
                } else {
                    stringResource(Res.string.today_empty_state_description_no_capture)
                },
                actionLabel = stringResource(Res.string.inbox_add_task_row),
                onAction = onAddTask,
            )

            TodayScreenState.AllDone -> EmptyState(
                icon = Icons.Outlined.CheckCircle,
                title = stringResource(Res.string.today_all_done_title),
                description = stringResource(Res.string.today_all_done_description),
                actionLabel = stringResource(Res.string.inbox_add_task_row),
                onAction = onAddTask,
            )

            // Its own title, not `today_empty_state_title` ("All clear"): a user who has never
            // created anything has nothing to be clear of, and the two states now differ only by
            // copy — both offer the same one button.
            TodayScreenState.NoChecklists -> EmptyState(
                icon = Icons.Outlined.WbSunny,
                title = stringResource(Res.string.today_no_checklists_title),
                description = stringResource(Res.string.today_no_checklists_description),
                actionLabel = stringResource(Res.string.inbox_add_task_row),
                onAction = onAddTask,
            )

            TodayScreenState.Error -> EmptyState(
                icon = Icons.Outlined.ErrorOutline,
                title = stringResource(Res.string.today_error_title),
                description = stringResource(Res.string.today_error_description),
                actionLabel = stringResource(Res.string.today_error_retry),
                onAction = onRetry,
            )

            is TodayScreenState.Success -> TodaySuccessContent(
                state = state,
                onReminderClick = onReminderClick,
                contentBottomPadding = contentBottomPadding,
                dockReservePx = dockReservePx,
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Loading state — 3 skeleton rows
// ---------------------------------------------------------------------------

@Composable
private fun TodayLoadingContent() {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
    }
}

// ---------------------------------------------------------------------------
// Success state — date header + LazyColumn with sticky section headers
// ---------------------------------------------------------------------------

@Composable
private fun TodaySuccessContent(
    state: TodayScreenState.Success,
    onReminderClick: (checklistId: Long, focusItemId: String?) -> Unit,
    contentBottomPadding: Dp = 0.dp,
    dockReservePx: () -> Int = NoDockReserve,
) {
    LazyColumn(
        // wrapContentWidth between the fill and the cap is what makes the cap bind at all:
        // fillMaxSize pins minWidth == maxWidth to the pane, and Constraints.constrain() coerces a
        // widthIn(max) back up into that fixed range, so `.fillMaxSize().adaptiveContentWidth()` is
        // a no-op — on a 1280dp window the rows spanned the whole pane, alarm icon at one edge and
        // time at the other. This relaxes the minimum back to 0 so the cap can cut the width, then
        // centres the capped column in the pane it still occupies. Same chain as the Inbox and
        // Projects tabs.
        modifier = Modifier
            .fillMaxSize()
            .wrapContentWidth(Alignment.CenterHorizontally)
            .adaptiveContentWidth(),
        // Host reserve ADDED to the existing SpacingXl (0.dp in the control arm → unchanged).
        contentPadding = rememberDockReservePadding(
            bottom = AppDimens.SpacingXl + contentBottomPadding,
            reservePx = dockReservePx,
        ),
    ) {
        // ---- Date header ----
        item(key = "date_header") {
            val day = LocalDate.fromEpochDays(state.epochDay)
            TodayDateHeader(dateLabel = homeFullDate(day, today = day))
        }

        // ---- "Past due" section ----
        if (state.pastDue.isNotEmpty()) {
            stickyHeader(key = "header_past_due") {
                TodaySectionHeader(
                    title = stringResource(Res.string.today_section_past_due),
                    isPastDue = true,
                )
            }
            items(
                items = state.pastDue,
                key = { it.id },
            ) { reminder ->
                TodayReminderRow(
                    item = reminder,
                    onClick = { onReminderClick(reminder.checklistId, reminder.focusItemId) },
                )
            }
        }

        // ---- "Today" section ----
        if (state.today.isNotEmpty()) {
            stickyHeader(key = "header_today") {
                TodaySectionHeader(
                    title = stringResource(Res.string.today_section_today),
                    isPastDue = false,
                )
            }
            items(
                items = state.today,
                key = { it.id },
            ) { reminder ->
                TodayReminderRow(
                    item = reminder,
                    onClick = { onReminderClick(reminder.checklistId, reminder.focusItemId) },
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Date header — e.g. "Tuesday, Dec 29"
// ---------------------------------------------------------------------------

@Composable
private fun TodayDateHeader(
    dateLabel: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = AppDimens.ScreenPaddingHorizontal)
            .padding(top = AppDimens.SpacingLg, bottom = AppDimens.SpacingMd),
    ) {
        Text(
            text = dateLabel,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

// ---------------------------------------------------------------------------
// Section header — sticky, colored differently for "Past due"
// ---------------------------------------------------------------------------

@Composable
private fun TodaySectionHeader(
    title: String,
    isPastDue: Boolean,
    modifier: Modifier = Modifier,
) {
    // Sticky headers need a background to cover scrolled content.
    val bgColor = MaterialTheme.colorScheme.background
    val labelColor = if (isPastDue) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(bgColor)
            .padding(horizontal = AppDimens.ScreenPaddingHorizontal)
            .padding(top = AppDimens.SpacingLg, bottom = AppDimens.SpacingXs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingXs),
    ) {
        if (isPastDue) {
            Icon(
                imageVector = Icons.Outlined.Alarm,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(AppDimens.IconSizeMd),
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = labelColor,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

// ---------------------------------------------------------------------------
// Reminder row — ListItem-style (no AppCard — flat list is more appropriate)
// ---------------------------------------------------------------------------

/**
 * A single reminder row in the Today list.
 *
 * Layout (horizontal):
 *   [icon 24dp] [spacer 16dp] [column: itemName + checklistName / timeLabel] [spacer] [recurring badge?]
 *
 * Touch target: entire row is clickable (min 56dp height via padding).
 * Accessibility: merged semantics — screen reader reads "14:30 — Buy milk in Groceries".
 */
@Composable
private fun TodayReminderRow(
    item: TodayReminderItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Localized for the system Inbox — see [TodayReminderItem.isInbox].
    val checklistName = checklistDisplayName(item.checklistName, item.isInbox)
    // Compose full contentDescription for screen reader
    val rowDescription = buildString {
        append(item.timeLabel)
        append(" — ")
        if (item.itemName != null) {
            append(item.itemName)
            append(" in ")
        }
        append(checklistName)
        if (item.isRecurring) append(", recurring")
        if (item.isPastDue) append(", past due")
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = rowDescription
                role = Role.Button
            }
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = AppDimens.ScreenPaddingHorizontal,
                    vertical = AppDimens.SpacingMd,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Leading icon: clock for regular, bell for recurring
            val iconTint = if (item.isPastDue) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.primary
            }
            Icon(
                imageVector = if (item.isRecurring) Icons.Outlined.Notifications else Icons.Outlined.Alarm,
                contentDescription = null, // merged via parent semantics
                tint = iconTint,
                modifier = Modifier.size(AppDimens.IconSizeMd),
            )

            Spacer(modifier = Modifier.width(AppDimens.SpacingLg))

            // Text block — takes all remaining width
            Column(modifier = Modifier.weight(1f)) {
                // Item name (primary line) OR checklist name when reminder is checklist-level
                val primaryText = item.itemName ?: checklistName
                Text(
                    text = primaryText,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = if (item.isPastDue) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    // TWO lines for the task's NAME, one for everything else. The name is the only
                    // thing that identifies this row; the supporting line under it (checklist + time)
                    // means nothing on its own and still gets a full line, so spending the row's
                    // second line on the name is the cheaper half of the budget. RU copy runs ~30%
                    // longer than EN and fontScale 1.3 halves the budget again — at one line that
                    // combination truncates mid-word ("Позвонить в поликлинику и запис…") and the
                    // row stops being identifiable. The row has no fixed height, so it simply grows.
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )

                // Supporting line: context (parent checklist) + time. Stays at ONE line — it is
                // context, and a wrapping subtitle under a wrapping title turns the list into prose.
                Row(
                    horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingXs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Show parent checklist only for item-level reminders
                    if (item.itemName != null) {
                        Text(
                            text = checklistName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Text(
                            text = "·",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = item.timeLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Divider between rows (not after last item — handled by LazyColumn gap)
        HorizontalDivider(
            modifier = Modifier.padding(start = AppDimens.ScreenPaddingHorizontal + AppDimens.IconSizeMd + AppDimens.SpacingLg),
            thickness = AppDimens.DividerThickness,
            color = MaterialTheme.colorScheme.outlineVariant,
        )
    }
}

// ---------------------------------------------------------------------------
// Note: this screen has NO Compose Previews yet, and they cannot be added here —
// commonMain does not support @Preview without the multiplatform preview plugin.
// Add them in androidMain (the file does not exist yet):
//   feature/home/src/androidMain/.../today/TodayScreenPreviews.kt
// ---------------------------------------------------------------------------
