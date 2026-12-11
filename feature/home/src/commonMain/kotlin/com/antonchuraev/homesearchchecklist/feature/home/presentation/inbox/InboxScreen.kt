package com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.cancel
import aichecklists.core.designsystem.generated.resources.capture_dock_ai_entry_title
import aichecklists.core.designsystem.generated.resources.checklist_delete_message
import aichecklists.core.designsystem.generated.resources.checklist_delete_title
import aichecklists.core.designsystem.generated.resources.checklist_name_placeholder
import aichecklists.core.designsystem.generated.resources.checklist_rename
import aichecklists.core.designsystem.generated.resources.inbox_project_rename_title
import aichecklists.core.designsystem.generated.resources.delete
import aichecklists.core.designsystem.generated.resources.inbox_project_delete
import aichecklists.core.designsystem.generated.resources.inbox_add_task_row
import aichecklists.core.designsystem.generated.resources.inbox_checklist_name
import aichecklists.core.designsystem.generated.resources.inbox_ai_entry_title
import aichecklists.core.designsystem.generated.resources.inbox_display_options
import aichecklists.core.designsystem.generated.resources.inbox_empty_ai_hint
import aichecklists.core.designsystem.generated.resources.inbox_empty_description
import aichecklists.core.designsystem.generated.resources.inbox_empty_title
import aichecklists.core.designsystem.generated.resources.inbox_error_retry
import aichecklists.core.designsystem.generated.resources.inbox_header_date
import aichecklists.core.designsystem.generated.resources.inbox_list_actions
import aichecklists.core.designsystem.generated.resources.inbox_open_project_action
import aichecklists.core.designsystem.generated.resources.inbox_project_empty_description
import aichecklists.core.designsystem.generated.resources.inbox_quick_add_placeholder
import aichecklists.core.designsystem.generated.resources.inbox_section_anytime
import aichecklists.core.designsystem.generated.resources.inbox_section_overdue
import aichecklists.core.designsystem.generated.resources.inbox_section_today
import aichecklists.core.designsystem.generated.resources.inbox_section_upcoming
import aichecklists.core.designsystem.generated.resources.inbox_task_count
import aichecklists.core.designsystem.generated.resources.inbox_task_sheet_move
import aichecklists.core.designsystem.generated.resources.inbox_title
import aichecklists.core.designsystem.generated.resources.month_abbr_apr
import aichecklists.core.designsystem.generated.resources.month_abbr_aug
import aichecklists.core.designsystem.generated.resources.month_abbr_dec
import aichecklists.core.designsystem.generated.resources.month_abbr_feb
import aichecklists.core.designsystem.generated.resources.month_abbr_jan
import aichecklists.core.designsystem.generated.resources.month_abbr_jul
import aichecklists.core.designsystem.generated.resources.month_abbr_jun
import aichecklists.core.designsystem.generated.resources.month_abbr_mar
import aichecklists.core.designsystem.generated.resources.month_abbr_may
import aichecklists.core.designsystem.generated.resources.month_abbr_nov
import aichecklists.core.designsystem.generated.resources.month_abbr_oct
import aichecklists.core.designsystem.generated.resources.month_abbr_sep
import aichecklists.core.designsystem.generated.resources.save
import aichecklists.core.designsystem.generated.resources.weekday_friday
import aichecklists.core.designsystem.generated.resources.weekday_monday
import aichecklists.core.designsystem.generated.resources.weekday_saturday
import aichecklists.core.designsystem.generated.resources.weekday_sunday
import aichecklists.core.designsystem.generated.resources.weekday_thursday
import aichecklists.core.designsystem.generated.resources.weekday_tuesday
import aichecklists.core.designsystem.generated.resources.weekday_wednesday
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.outlined.ChecklistRtl
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.core.common.api.AiEntrySource
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsScreens
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.currentTimeMillis
import com.antonchuraev.homesearchchecklist.core.datastore.api.InboxLayout
import com.antonchuraev.homesearchchecklist.desingsystem.adaptive.AppWindowSizeClass
import com.antonchuraev.homesearchchecklist.desingsystem.adaptive.rememberAppWindowSizeClass
import com.antonchuraev.homesearchchecklist.core.filepicker.api.picker.FilePickerResult
import com.antonchuraev.homesearchchecklist.core.filepicker.api.picker.FilePickerType
import com.antonchuraev.homesearchchecklist.core.filepicker.api.picker.rememberFilePickerLauncher
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.checklistDisplayName
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.checklistDisplayName as resolveChecklistDisplayName
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.ReminderDateTimePicker
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.ReminderSheet
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.ReminderSheetCallbacks
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.ReminderSheetState
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.rememberReminderDelivery
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.withDelivery
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.AttachmentFullscreenViewer
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.ItemDetailsSheet
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.ItemDetailsSheetRow
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.NoteDialog
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.NotificationPermissionSheet
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.NotificationPermissionAction
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.AnimatedNotificationsOffBanner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.rememberNotificationPermissionController
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButtonSecondary
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppCardDefaults
import com.antonchuraev.homesearchchecklist.desingsystem.components.AiInviteStyle
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppPageChipRow
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppPlanNudge
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppSectionHeader
import com.antonchuraev.homesearchchecklist.desingsystem.components.GroupPosition
import com.antonchuraev.homesearchchecklist.desingsystem.components.PageChip
import com.antonchuraev.homesearchchecklist.desingsystem.components.groupPositionOf
import com.antonchuraev.homesearchchecklist.desingsystem.components.groupSegment
import com.antonchuraev.homesearchchecklist.desingsystem.components.groupSegmentShape
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppSkeletonLine
import com.antonchuraev.homesearchchecklist.desingsystem.components.CaptureChromeScrim
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppTextField
import com.antonchuraev.homesearchchecklist.desingsystem.components.CaptureDockTopUnmeasured
import com.antonchuraev.homesearchchecklist.desingsystem.components.EmptyState
import com.antonchuraev.homesearchchecklist.desingsystem.components.ImportantStarToggle
import com.antonchuraev.homesearchchecklist.desingsystem.components.PlatformBackHandler
import com.antonchuraev.homesearchchecklist.desingsystem.components.QuickCaptureDock
import com.antonchuraev.homesearchchecklist.desingsystem.components.SourceRowSection
import com.antonchuraev.homesearchchecklist.desingsystem.components.SourceRowSectionStyle
import com.antonchuraev.homesearchchecklist.desingsystem.components.captureDockScrimColor
import com.antonchuraev.homesearchchecklist.desingsystem.components.captureScrimBottomPx
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiItemCreateAction
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.CollapsibleSourceRow
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.DraftDueIntent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.DraftDueSheetHost
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.DueRailSection
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.smartAddHighlightRange
import com.antonchuraev.homesearchchecklist.feature.paywall.presentation.components.CreditsChipSource
import com.antonchuraev.homesearchchecklist.feature.paywall.presentation.components.CreditsToolbarAction
import com.antonchuraev.homesearchchecklist.desingsystem.containers.AppScaffold
import com.antonchuraev.homesearchchecklist.desingsystem.containers.adaptiveContentWidth
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDensity
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapeTokens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import com.antonchuraev.homesearchchecklist.desingsystem.components.SourceTileRow
import com.antonchuraev.homesearchchecklist.desingsystem.illustrations.InboxConvertIllustration
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyzeInputKind
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppMotion
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTextStyles
import com.antonchuraev.homesearchchecklist.desingsystem.theme.GistiColors
import com.antonchuraev.homesearchchecklist.desingsystem.theme.GistiSchedule
import com.antonchuraev.homesearchchecklist.feature.home.presentation.components.AddTaskRow
import com.antonchuraev.homesearchchecklist.feature.home.presentation.components.RowContainer
import com.antonchuraev.homesearchchecklist.feature.home.presentation.components.TaskRow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.Month
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.math.roundToInt
import kotlin.time.Instant

/**
 * The v2 Inbox tab — quick capture first, triage later.
 *
 * Layout, top to bottom: the page header ([InboxHeader]: date, page title, open count, credits and
 * toolbar actions), the project chips ([AppPageChipRow]), a [HorizontalPager] of task lists,
 * and — only while [createDockOpen] — a capture dock over the bottom edge. Because that dock targets
 * whichever page is showing, one control is both "capture into the Inbox" and "quick-add to this
 * project".
 *
 * The chip row *scrolls* (unlike CalendarScreen's fixed two-tab `PrimaryTabRow`) because the project
 * count is unbounded — a fixed row collapses its overflow to zero width instead of shrinking. It
 * replaced the pager dots one-for-one in redesign B (DESIGN_SPEC_B §2.4, owner-approved R1) and keeps
 * every dot behaviour: hidden on one page, `Role.Tab` names, auto-centre, tap-to-jump.
 *
 * ## Where capture is reached from
 * On COMPACT, an [AddTaskRow] at the END of the task list, scrolling with it — Todoist's anatomy,
 * picked by the owner after seeing it and a pinned variant rendered side by side. It replaced the
 * shell's floating "+" FAB, which read as chrome hovering over the content and left the tab's
 * primary action off the list it acts on. Two earlier shapes were tried and rejected: a row PINNED
 * above the bottom bar (it made the tab read as an input form) and the FAB (self-evident, but
 * detached). At rail and permanent-drawer width the shell KEEPS its "+" and the row is withheld —
 * see `showAddTaskRow` in the body.
 *
 * The row is composed for EVERY page state, empty ones included — see the empty-state item in
 * [InboxPageList]. A new user's Inbox is empty by definition, so an add affordance that only appears
 * once there is something to add is no affordance at all.
 *
 * @param contentBottomPadding the breathing gap the v2 shell reserves above its bottom plate. (The
 *   plate itself needs no reserve: the shell renders it outside the content slot and consumes its
 *   measured height and `WindowInsets.navigationBars` there.)
 *   Applied to the BOTTOMMOST element — the capture dock while it is up, the pager's content padding
 *   otherwise — because applying it to both would reserve the space twice.
 * @param swallowRootBack whether BACK is swallowed here. Same shape as `MainScreen.swallowRootBack`.
 *   Default true = today's behaviour: at the v2 root BACK must not reach the Activity. The host has
 *   to pass false whenever this screen is NOT the top of the back stack — on Expanded the Inbox is a
 *   `ListDetailSceneStrategy` listPane and stays composed next to a pushed ChecklistDetail, and an
 *   always-enabled handler there SWALLOWS the BACK that should dismiss the detail pane.
 * @param createDockOpen whether the capture dock is showing. Owned by the host (see [InboxRoute]).
 * @param onCreateDockDismiss BACK or a tap outside the dock. The host clears the flag.
 */
// AppScaffold's scrollBehavior parameter is typed TopAppBarScrollBehavior, which is still
// @ExperimentalMaterial3Api — an experimental type in the signature forces the opt-in onto every
// call site even though AppScaffold itself already opted in. Mirrors TodayScreen.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InboxScreen(
    state: InboxScreenState,
    contentBottomPadding: Dp,
    onIntent: (InboxIntent) -> Unit,
    snackbarHostState: SnackbarHostState,
    swallowRootBack: Boolean = true,
    // No defaults on these two, deliberately. A host that mounts this screen without wiring them
    // would render an add-task row whose dock never appears — a silently dead affordance, which is
    // exactly the failure this arm already shipped once on the rail. Make the compiler ask.
    createDockOpen: Boolean,
    onCreateDockDismiss: () -> Unit,
    homeSignal: Int = 0,
    /** See [InboxRoute] — hoisted to the shell because this entry does not survive a pushed route. */
    anchorChecklistId: Long? = null,
    onAnchorChecklistChanged: (Long?) -> Unit = {},
    /**
     * Opens the daily review. **Null means the nudge is not drawn at all.**
     *
     * Nullable rather than a no-op default on purpose: the review screen does not exist yet, and an
     * invitation that leads nowhere is worse than no invitation — the user taps once, nothing
     * happens, and they stop trusting the surface. So the affordance is composed only once a host
     * can actually honour it.
     */
    onPlanDayClick: (() -> Unit)? = null,
    /**
     * Analytics `source` for the AI-credits chip in this screen's top bar; **null draws no chip**.
     *
     * Same shape (and same reason) as [CalendarScreen]'s: the chip is an arm-specific affordance, and
     * a screen cannot see the nav arm. Threading the source rather than a boolean means the host
     * cannot mount the chip without also declaring which surface it reports as — the paywall's
     * `source` is the only thing that separates the four v2 tabs in the funnel, and a chip that
     * reports the wrong one is as invisible as a chip that is absent.
     *
     * Pass [CreditsChipSource.V2_INBOX]. Null keeps previews and screenshot tests Koin-free.
     */
    creditsSource: String? = null,
) {
    val analyticsTracker: AnalyticsTracker = koinInject()
    LaunchedEffect(Unit) { analyticsTracker.screenView(AnalyticsScreens.INBOX) }

    // Inbox is the v2 HOME root: the back stack holds a single entry, so NavDisplay's own handler is
    // disabled and an unhandled BACK would reach the Activity and finish() the app — a behaviour v1
    // never had (MainScreen swallows BACK for exactly this reason, its handler #2). Product decision:
    // the user leaves via Home, never by backing out of the app.
    //
    // Gated on swallowRootBack because this screen is NOT always the root: as a two-pane listPane it
    // stays composed under a pushed detail, and a handler registered later than NavDisplay's wins —
    // so an unconditional handler makes BACK dead on Expanded instead of dismissing the detail pane.
    // The two handlers are mutually exclusive by state, so their registration order is irrelevant.
    // 1) Capture dock open → BACK closes it (and nothing else): the user is escaping the keyboard,
    //    not the screen.
    PlatformBackHandler(enabled = createDockOpen) {
        onCreateDockDismiss()
    }
    PlatformBackHandler(enabled = swallowRootBack && !createDockOpen) {
        // Intentionally no-op — see above.
    }

    val content = state as? InboxScreenState.Content

    // Can the dock actually be drawn right now? Not the same question as [createDockOpen], because
    // the dock also needs a page to capture INTO — see the `bottomBar` slot, which is the one place
    // that used to ask this.
    val captureDockRenders = createDockOpen && !content?.pages.isNullOrEmpty()

    // ── The flag must never outlive the dock it stands for ───────────────────────────────────────
    // The v2 shell takes the WHOLE bottom navigation off screen while `createDockOpen` is true (the
    // dock is the bottom chrome in that state — see V2ShellCompactBar). That makes a mismatch between
    // the flag and the dock a dead end rather than a cosmetic slip: a later emission of this screen's
    // state can drop back to Loading (`pages == null` on a re-collect) or to Error (a failed refresh
    // AFTER a successful load), the dock stops rendering with it, and the user is left on a screen
    // with no dock and no navigation. BACK still saves them on Android; on wasmJs `PlatformBackHandler`
    // is a no-op, so there would be no way out at all.
    //
    // Reported to the HOST rather than patched locally: the host owns the flag, and it is the same
    // channel the dismiss gestures use, so the shell's chrome comes back through exactly one path.
    LaunchedEffect(createDockOpen, captureDockRenders) {
        if (createDockOpen && !captureDockRenders) onCreateDockDismiss()
    }

    // The planner belongs to an OPEN dock, and the dock closes through half a dozen paths (BACK, a
    // tap outside, the shell, the guard above). Collapsing it off the one value all of them resolve
    // to is what stops the next open from arriving expanded over a fresh draft, with the AI source
    // row still folded away and no date to justify it.
    //
    // On the TRANSITION only, never on arrival. An effect keyed on the flag alone also runs on first
    // composition — on a screen whose dock is closed, which is the normal case — and reporting a
    // state change that did not happen is not free: it is an intent per mount, and a host that reads
    // "the screen raised something" as "the user reached for the dock" would open it. Not
    // hypothetical: `InboxAddTaskRowTest` is exactly such a host, and this is what it caught.
    // `rememberSaveable`, matching the Calendar host, which runs the identical effect.
    //
    // ⚠️ For CONSISTENCY, not for a reachable bug, and the difference is worth writing down because
    // the obvious reading is wrong. A plain `remember` really is lost on a configuration change — but
    // the restore recreates the composition, which relaunches `LaunchedEffect(captureDockRenders)`
    // with the dock still open, and that re-sets the flag to true before anything can close. The flag
    // self-heals, so the two spellings are behaviourally identical here (verified by mutation, and
    // `CaptureDockPlannerCollapseOnCloseTest` passes on both). What the alignment buys is that the two
    // capture hosts stop disagreeing about a flag that carries the same meaning in both — the kind of
    // difference that reads as a deliberate distinction and is not one. It costs one Boolean in the
    // saved-state bundle.
    var dockWasOpen by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(captureDockRenders) {
        if (captureDockRenders) {
            dockWasOpen = true
        } else if (dockWasOpen) {
            dockWasOpen = false
            onIntent(InboxIntent.OnDue(DraftDueIntent.OnPlannerCollapse))
        }
    }

    // Whether the trailing add-task row is composed at all. Two independent reasons to withhold it,
    // and both are decided here rather than inside the list, which knows neither:
    //
    //  1. NOT COMPACT. The v2 shell drops its floating "+" on Compact only; at rail and
    //     permanent-drawer width it still renders one, and `showCreateFab` covers this tab. Drawing
    //     the row there as well gave ONE action two doors on one screen, and made the shell's own
    //     rationale ("without this button there is no way to add a task at rail width at all")
    //     false. Nothing is lost by narrowing it: every window size keeps exactly one way in.
    //  2. THE DOCK IS UP. The dock is the expanded form of this row; leaving both composed puts two
    //     task inputs on one screen (the Calendar tab hides its pinned copy for the same reason),
    //     and the row is unreachable anyway under the dismiss overlay — a visible control that
    //     cannot be tapped.
    //
    // This screen is mounted by the v2 arm only, so there is no arm gate to read first: the classic
    // shell never composes it.
    val showAddTaskRow = !createDockOpen &&
        rememberAppWindowSizeClass() == AppWindowSizeClass.Compact

    // The in-list "any content -> checklist" block, under the same rule as the row above it: the
    // capture dock hosts the SAME four pills under its own heading, so while the dock is up both
    // were on screen at once — EIGHT identical pills under two different phrasings of one promise,
    // in the state (an almost-empty Inbox) that is exactly a new user (UI audit, 2026-08-19). The
    // list's copy is the one that stands down, not the dock's: under the dismiss overlay it is a
    // control that cannot be tapped anyway, while the dock's copy is the tab's only live route into
    // Analyze during a capture — and content -> checklist is half of all checklist creation here.
    //
    // Not gated on window size, unlike the add-task row: the duplication is caused by the dock
    // being open, and that is true at every width the dock is mounted at.
    val showAiSourceRow = !createDockOpen

    // The toolbar names the page the pager is on — this is what replaced the tab row. Read from the
    // ViewModel's settled index rather than from the pager, because the bar lives OUTSIDE the pager's
    // composable and hoisting the pager state up here would recompose the whole scaffold on every
    // frame of a swipe.
    val currentPage = content?.pages?.getOrNull(content.selectedPage)

    // ── Capture-dock scrim: TWO tiled scrims over the page, one ceiling ──────────────────────────
    // Same anatomy as the item-create scrim on ChecklistDetailScreen. The dock lives in the
    // scaffold's `bottomBar`, so the CONTENT scrim (a child of the content slot) is bounded by that
    // slot's own size and can never reach the dock, the snackbar or the system-nav strip.
    //
    // A single full-screen scrim with the dock's height cut out of the bottom was tried instead and
    // is what this replaces: the slot's ime ∪ navigationBars padding is applied by the scaffold
    // OUTSIDE the measured node, so once the keyboard was up the cut-out sat a keyboard's height
    // BELOW the dock — dimming the input and leaving a bright band under it.
    //
    // [contentTopPx] is the content slot's y in the root, i.e. the height of the zone the scaffold
    // owns above it (status bar + app bar) — the TOP scrim's height, and the seam where the two tiles
    // meet.
    //
    // ⚠️ [dockTopPx] is the CEILING, and it is a separate measurement because the two stop agreeing
    // exactly when it matters. While the scaffold has room, the content slot's offset is above the
    // dock and the seam is the whole story. Once `topBar + bottomBar` exceeds the window — a dock
    // this tall reaches that as soon as the keyboard is up — Material3 places the two bars
    // OVERLAPPING and collapses the content slot to zero height at the top bar's offset, which is now
    // below the dock's top edge. Sized from that offset alone, the top tile ran 65px INTO the dock on
    // a Pixel 9 (owner: "the black bar covers the sheet", 2026-08-17): the dock's first 24dp dimmed
    // once, and its shoulders — already carrying the behind-the-dock tile — dimmed twice. See
    // [captureScrimBottomPx].
    //
    // ⚠️ Both are held as UNDELEGATED state and never read in this body. They change on every frame of
    // the keyboard animation — the dock rides the ime inset — so reading either here would invalidate
    // the whole screen once per frame for the length of that animation (the repo's own
    // `windowinsets-hoist-widens-recomposition-scope` trap). They are read inside
    // [CaptureChromeScrim]'s layout lambda instead, in the LAYOUT phase of that one node.
    val contentTopPx = remember { mutableFloatStateOf(0f) }
    // Keyed on the dock's own gate so the ceiling goes back to "unmeasured" the moment the dock
    // leaves the composition. Only the dock writes this, and a closed dock writes nothing: an
    // unkeyed `remember` would hand the next OPEN its predecessor's number, and if the window
    // changed in between (rotation, keyboard, a resized foldable) the first frame would cap the top
    // tile at a stale offset — a bright band across the toolbar for one frame.
    val dockTopPx = remember(captureDockRenders) { mutableFloatStateOf(CaptureDockTopUnmeasured) }
    val captureScrimColor = captureDockScrimColor()
    val contentSlotHeight = rememberSettlingSlotHeight()

    // Root box so the TOP scrim can be a sibling ABOVE the scaffold — the app bar is the scaffold's
    // own slot, and nothing inside the content can reach it.
    Box(modifier = Modifier.fillMaxSize()) {
        // No title, no actions: AppScaffold then draws NO top bar (redesign B, spec §3.1). The header
        // — date, page title, open count, credits chip and toolbar actions — is [InboxHeader] in the
        // content slot below, composed in EVERY state so the paywall entry survives Loading/Error.
        AppScaffold(
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            // The capture dock lives in the bottomBar SLOT, not inside the content.
            //
            // AppScaffold insets its content by statusBars only and wraps this slot in
            // windowInsetsPadding(ime ∪ navigationBars) — so the slot is the one place that is
            // automatically lifted above the keyboard. Hosting the dock inside the content instead forced
            // a manual imePadding(), and because a bottom inset counts toward a composable's measured
            // HEIGHT, the non-weighted row then claimed the keyboard's height out of the Column: the input
            // slid off-screen while the pager and tab row were squeezed to nothing. That defect is the
            // reason this stays a slot even though the dock is now conditional.
            //
            // Also hidden while there is no page to capture into: with no target checklist the Add button
            // would be an enabled affordance that does nothing (the ViewModel can only log and drop the
            // text). No longer merely defensive — the shell hides the whole bottom navigation while the
            // dock is up, so this condition and the flag must agree; see `captureDockRenders` above,
            // which is where the disagreement is now resolved rather than just tolerated.
            //
            // `content != null` is redundant with `captureDockRenders` (it cannot be non-empty on a
            // null Content) and kept only because the body below smart-casts off it.
            bottomBar = {
                if (captureDockRenders && content != null) {
                    QuickCaptureDock(
                        text = content.draft.text,
                        onTextChange = { onIntent(InboxIntent.OnQuickAddTextChanged(it)) },
                        onAdd = { onIntent(InboxIntent.OnQuickAddSubmit) },
                        placeholder = stringResource(Res.string.inbox_quick_add_placeholder),
                        // Smart-Add made visible IN the sentence, not only in the leading chip: the
                        // recognised phrase is tinted where the user typed it, so "which words did
                        // it read as a date" has an answer without tapping anything. The extension
                        // is what guarantees the offsets belong to THIS string — see its KDoc; both
                        // capture hosts derive it exactly this way and neither computes offsets.
                        highlightRange = content.draft.smartAddHighlightRange(),
                        // Owner decision O3: the keyboard goes down while the planner is open (it
                        // and the planner do not fit a 360×800 window together) and comes back on
                        // Done. UI-local — the dock owns focus, the draft is untouched.
                        inputSuspended = content.due.plannerExpanded,
                        // The THIRD tile of the scrim, and the one that is easy to forget because
                        // nothing about it is dim: it is painted BEHIND an opaque dock, so the only
                        // pixels it ever reaches are the two the dock's `SheetTop` clips away. Those
                        // corners showed the raw page (`#FBFAF8`) against the 45%-dimmed page beside
                        // them (`#8A8988`) — ΔL* +41, the brightest thing in the lower half of the
                        // screen, reported from a Pixel 9 as two light corners next to the dock. The
                        // content scrim cannot reach them: it stops at the content slot's edge, which
                        // is deliberately the dock's top edge. Same colour, same alpha, so the
                        // shoulder and the page above it composite to the same value.
                        //
                        // ...which holds only while this tile is the ONLY one painting below the
                        // dock's top edge, and that is what the measurement in the same chain buys.
                        // It is taken here, on the dock itself, because no slot of the scaffold
                        // reports it once the two bars overlap — see [captureScrimBottomPx]. Reported
                        // in root coordinates to match [contentTopPx], which the tiles below share.
                        modifier = Modifier
                            .onGloballyPositioned { dockTopPx.floatValue = it.positionInRoot().y }
                            .background(captureScrimColor),
                        // The due rail, replacing the chip row this dock carried until now.
                        //
                        // Pick time and Repeat are no longer switched OFF: they moved into the rail's
                        // planner panel, and the sheets behind them are mounted by THIS screen
                        // ([DraftDueSheetHost], below the scaffold) rather than only by the detail
                        // screen. The flags existed so a chip could not swallow its tap; the host now
                        // exists, so the reason is gone.
                        //
                        // The Smart-Add token preview goes with the old row on purpose — the leading
                        // chip is now the single answer to "when" and shows the parsed phrase itself.
                        //
                        // Inside the composer card since redesign B pass 2, under the text row: the
                        // date is a property of the task being typed, so it shares the task's card.
                        // 8dp edge inset — the card already sits 12dp in from the plate.
                        attributes = {
                            DueRailSection(
                                draft = content.draft,
                                due = content.due,
                                onIntent = { onIntent(InboxIntent.OnDue(it)) },
                                // The tab's own ticking clock, so the rail cannot disagree with the
                                // list behind it about whether a time has passed — and so a
                                // screenshot can pin it.
                                nowMillis = content.nowMillis,
                                horizontalPadding = AppDimens.SpacingSm,
                            )
                        },
                        // Important, in the input row beside the "+" since 2026-09-03 — it used to be
                        // pinned right of the due rail, where it read as a second primary action and
                        // folded away with the offers whenever the planner was open. Same intent,
                        // same draft flag; only the seat changed. See `ImportantStarToggle`.
                        trailingToggle = {
                            ImportantStarToggle(
                                selected = content.draft.important,
                                onClick = {
                                    onIntent(
                                        InboxIntent.OnCreateChipAction(GistiItemCreateAction.IMPORTANT)
                                    )
                                },
                            )
                        },
                        // The main entry into Analyze. Inside the dock rather than behind the "+"
                        // or an overflow: content → checklist is HALF of all checklist creation
                        // (20 of 40 unique creators), and the v2 shell shipped with no route to it
                        // at all — the funnel "saw the v2 shell → started a analysis" read 31 → 0.
                        // A door that has to be discovered is the state we are leaving, not
                        // arriving at.
                        //
                        // With its HEADING, not bare: four unlabelled pills sitting under a task
                        // field read as "attach one of these to the task you are typing" — an offer
                        // the app already serves elsewhere — instead of "or hand me this and I will
                        // build the whole list". The Inbox's in-list door has carried a heading for
                        // that exact reason since it shipped; this copy had none, and the owner
                        // reported it (2026-08-17). Its own string rather than the Inbox's: here the
                        // row is the ALTERNATIVE to a task already being typed, so the copy has to
                        // say "or".
                        belowInput = {
                            // Folded away while the planner is open, and folded BACK when it closes.
                            //
                            // Not decoration: measured on a 320dp window at fontScale 1.3 in RU, the
                            // expanded panel and this row together overrun the window and the "Link"
                            // and "Voice" pills are cut off by its edge — with `ime = 0`, i.e. before
                            // a real keyboard takes its ~250dp. Animated rather than swapped, because
                            // a row that vanishes on an unrelated tap reads as a feature that was
                            // removed; this project has shipped that report before.
                            CollapsibleSourceRow(collapsed = content.due.plannerExpanded) {
                                SourceRowSection(
                                    title = stringResource(Res.string.capture_dock_ai_entry_title),
                                    style = SourceRowSectionStyle.Dock,
                                    onSelect = { kind ->
                                        onIntent(
                                            InboxIntent.OnAiSourceTapped(
                                                kind = kind,
                                                source = AiEntrySource.CAPTURE_DOCK_INBOX,
                                            )
                                        )
                                    },
                                )
                            }
                        },
                    )
                }
            },
        ) {
            // The header lives INSIDE the measured box: the content slot now starts right under the
            // status bar, so [contentTopPx] is the status-bar height, the top scrim tile covers only
            // that strip, and the content scrim below dims header + chips + list in one piece.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    // See [holdContentHeightWhileSlotMoves]: the page keeps one height while the
                    // capture dock rides the keyboard, and is clipped back to the slot it really has.
                    .clipToBounds()
                    .holdContentHeightWhileSlotMoves(contentSlotHeight)
                    .onGloballyPositioned { contentTopPx.floatValue = it.positionInRoot().y },
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    InboxHeader(
                        nowMillis = content?.nowMillis,
                        // Via checklistDisplayName: the Inbox's stored title is frozen in the
                        // language that created it, so the system Inbox shows the localized name.
                        title = currentPage?.let { checklistDisplayName(it.title, it.isInbox) }
                            ?: stringResource(Res.string.inbox_title),
                        // Open tasks only, matching Todoist: a count that includes finished ones
                        // answers "how much have I ever put here" instead of "how much is left".
                        subtitle = currentPage?.let { page ->
                            val open = page.tasks.count { !it.checked }
                            pluralStringResource(Res.plurals.inbox_task_count, open, open)
                        },
                    ) {
                        // The credits chip LEADS, and it is composed outside the `content != null`
                        // guard on purpose: the paywall entry point must survive Loading and Error
                        // too. This tab is the v2 home, and "I can't find where to open the paywall
                        // from the home screen" is the report this chip exists to answer.
                        if (creditsSource != null) {
                            CreditsToolbarAction(source = creditsSource)
                        }
                        if (content != null) {
                            InboxToolbarActions(
                                // The system Inbox has no rename/delete, so it gets no overflow at
                                // all rather than an overflow of disabled rows.
                                showListMenu = currentPage?.isInbox == false,
                                listMenuOpen = content.listMenuOpen,
                                onIntent = onIntent,
                            )
                        }
                    }
                    // Error BEFORE the null-content branch. A failed load leaves `content` null too,
                    // so testing for null first is exactly how a failure used to render as a spinner
                    // that never resolved — the defect this branch exists to close.
                    if (state is InboxScreenState.Error) {
                        InboxErrorState(
                            message = state.message,
                            canRetry = state.canRetry,
                            onRetry = { onIntent(InboxIntent.OnRetryLoad) },
                        )
                    } else if (content == null) {
                        // Skeleton rather than a centred spinner: it shows the SHAPE of what is
                        // coming, so the list does not jump from a circle to a group of rows.
                        InboxLoadingSkeleton()
                    } else {
                        InboxContent(
                            content = content,
                            pages = content.pages,
                            layout = content.displayOptions.layout,
                            // While the dock is up it occupies the bottomBar slot, so the Scaffold has
                            // already shortened the content by its height — reserving the shell's gap
                            // on top of that would strand the list above chrome that is not on screen.
                            contentBottomPadding = if (createDockOpen) 0.dp else contentBottomPadding,
                            showAddTaskRow = showAddTaskRow,
                            showAiSourceRow = showAiSourceRow,
                            onIntent = onIntent,
                            homeSignal = homeSignal,
                            anchorChecklistId = anchorChecklistId,
                            onAnchorChecklistChanged = onAnchorChecklistChanged,
                            onPlanDayClick = onPlanDayClick,
                        )
                    }
                }

                // CONTENT scrim + tap-outside-to-dismiss, in one node, and the ONE tile that needs no
                // ceiling: `matchParentSize` binds it to the content slot, which the scaffold lays out
                // either inside `[contentTop, dockTop]` or — when the keyboard leaves no room at all —
                // at zero height. Neither reaches the dock, so the dock, the snackbar and the
                // system-nav strip its slot pads for stay out of the dim (rule `designsystem`).
                //
                // `detectTapGestures`, NOT `clickable`: the dock stays open across several adds, and
                // `clickable` claims the initial press, so the list underneath would stop scrolling
                // while capturing. A tap detector leaves the press unconsumed, so a drag falls through
                // to the LazyColumn and only a real tap dismisses.
                if (createDockOpen && content != null) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(captureScrimColor)
                            .pointerInput(Unit) {
                                detectTapGestures(onTap = { onCreateDockDismiss() })
                            },
                    )
                }
            }
        }

        // TOP-BAR scrim — the other tile. Dims the status-bar zone and the app bar, which belong to
        // the scaffold and are out of reach from inside its content slot. It reaches the content
        // slot's offset, so it meets the content scrim edge-to-edge — but never past the dock's top
        // edge, which is a different number as soon as the keyboard over-constrains the scaffold and
        // is the whole subject of [captureScrimBottomPx].
        //
        // Capping it rather than moving the dim into the scaffold: the tile split exists so the app
        // bar is dimmed WITHOUT its actions being swallowed, and merging the two would cost either
        // the toolbar's tappability (a tap detector over it) or the snackbar's brightness (a single
        // root tile is drawn over the snackbar, which the content tile is not).
        //
        // No pointer-input modifier on purpose: a node with only a background takes no part in
        // hit-testing, so the toolbar's actions stay pressable through the dim instead of being
        // swallowed by it.
        //
        // Both positions arrive as LAMBDAS and the height gate lives in the tile's layout pass — see
        // [CaptureChromeScrim]. Read here instead, they would recompose this whole screen on every
        // frame the keyboard is moving.
        CaptureChromeScrim(
            visible = createDockOpen,
            color = captureScrimColor,
            contentTopPx = { contentTopPx.floatValue },
            dockTopPx = { dockTopPx.floatValue },
        )
    }

    // Sheets live OUTSIDE the scaffold so they float above the whole screen, matching the detail
    // screen's ItemDetailsSheet placement.
    if (content != null) {
        val page = content.pages.getOrNull(content.selectedPage)
        InboxItemSheetHost(content = content, onIntent = onIntent)

        // The v1 reminder sheet and date picker, scoped to the DRAFT rather than to a stored row —
        // the three exits of the capture dock's planner panel.
        //
        // Mounted here, at the screen's level, and never inside the dock: `QuickCaptureDock` lives in
        // `core:designsystem`, which sits UNDER `feature:checklist` in the module graph and cannot
        // name `ReminderSheet` at all. Beside `InboxItemSheetHost` rather than inside it, because
        // that host returns early when no task row is open — which is exactly the state the capture
        // dock is used in.
        DraftDueSheetHost(
            draft = content.draft,
            due = content.due,
            onIntent = { onIntent(InboxIntent.OnDue(it)) },
        )

        content.renameDraft?.let { draft ->
            RenameChecklistDialog(
                draft = draft,
                onDraftChange = { onIntent(InboxIntent.OnRenameDraftChanged(it)) },
                onConfirm = { onIntent(InboxIntent.OnConfirmRenameChecklist) },
                onDismiss = { onIntent(InboxIntent.OnDismissRenameChecklist) },
            )
        }

        if (content.deleteConfirmationOpen && page != null) {
            DeleteChecklistDialog(
                checklistName = page.title,
                onConfirm = { onIntent(InboxIntent.OnConfirmDeleteChecklist) },
                onDismiss = { onIntent(InboxIntent.OnDismissDeleteChecklist) },
            )
        }

        if (content.displayOptionsOpen) {
            InboxDisplayOptionsSheet(options = content.displayOptions, onIntent = onIntent)
        }
    }
}

/**
 * Every surface the per-task item sheet raises, in one place.
 *
 * The sheet itself is the checklist detail screen's [ItemDetailsSheet] — the SAME composable, not a
 * copy. That is the whole point of this host: the Inbox used to draw a four-row look-alike (move,
 * priority, open project, delete), so the screen the v2 user reaches FIRST offered three actions
 * where the screen one tap deeper offered a dozen. Reusing the real sheet means reminder, note,
 * open-link, attachments and inline rename arrive here for free — and stay in step forever, because
 * there is only one of them.
 *
 * [ItemDetailsSheet] renders rows only; each row's target surface belongs to its host. All of them
 * are wired below (reminder sheet, note dialog, date/time picker, notification-permission sheet,
 * file pickers, fullscreen viewer) — a row whose surface is missing is a tap that does nothing, which
 * is worse than an absent row.
 *
 * ## Why the sub-surfaces REPLACE the sheet instead of stacking on it
 * Two simultaneous `ModalBottomSheet`s fight over the scrim and Android's predictive-back gesture.
 * The detail screen sidesteps this by making its item sheet and its reminder sheet mutually
 * exclusive; here the same is done by [subSurfaceOpen], with one improvement: the task id survives,
 * so dismissing a sub-surface returns to the item sheet instead of closing everything.
 */
@Composable
private fun InboxItemSheetHost(
    content: InboxScreenState.Content,
    onIntent: (InboxIntent) -> Unit,
) {
    // Searched across ALL pages, not just the selected one: a sync can shift the pager under an open
    // sheet, and looking the row up by index would then render a different task's data into it.
    val task = content.sheetForTaskId?.let { id ->
        content.pages.firstNotNullOfOrNull { page -> page.tasks.firstOrNull { it.fillItemId == id } }
    }
    val page = content.sheetForTaskId?.let { id ->
        content.pages.firstOrNull { p -> p.tasks.any { it.fillItemId == id } }
    }

    // ── Attachment pickers ───────────────────────────────────────────────────────────────────
    // Composed unconditionally (this host is called for every Content state) so the launcher is
    // still registered when the picker Activity returns. On wasmJs a picker callback captures
    // Compose state at composition time, so both `onIntent` and the pending id are read through
    // rememberUpdatedState — the stale-closure trap this project has hit before.
    val latestOnIntent by rememberUpdatedState(onIntent)
    val pendingAttachmentTaskId by rememberUpdatedState(content.pendingAttachmentTaskId)
    val logger: AppLogger = koinInject()

    val onPicked: (String, FilePickerResult?) -> Unit = { launchedIntentTag, result ->
        val taskId = pendingAttachmentTaskId
        if (taskId == null) {
            // Never silent: a dropped result looks exactly like a picker that did nothing.
            logger.warning("InboxAttachments", "$launchedIntentTag: no pending task — result dropped")
        } else if (result != null) {
            latestOnIntent(
                InboxIntent.OnAttachmentPicked(
                    taskId = taskId,
                    sourcePath = result.filePath,
                    fileName = result.fileName,
                    mimeType = result.mimeType,
                )
            )
        }
    }

    val imagePicker = rememberFilePickerLauncher(type = FilePickerType.IMAGE) { result ->
        latestOnIntent(InboxIntent.OnImagePickerLaunched)
        onPicked("image picker", result)
    }
    val filePicker = rememberFilePickerLauncher(type = FilePickerType.ANY) { result ->
        latestOnIntent(InboxIntent.OnFilePickerLaunched)
        onPicked("file picker", result)
    }
    LaunchedEffect(content.triggerImagePicker) {
        if (content.triggerImagePicker) imagePicker.launch()
    }
    LaunchedEffect(content.triggerFilePicker) {
        if (content.triggerFilePicker) filePicker.launch()
    }

    if (task == null) return

    // ONE surface at a time, arbitrated by a pure function so the "never two modals" rule is pinned
    // by a test rather than by the order of the `if`s below.
    val surface = resolveItemSheetSurface(content, taskFound = true)

    if (surface == InboxItemSheetSurface.ITEM_SHEET) {
        ItemDetailsSheet(
            item = task.item,
            isEditingText = content.sheetTextEditing,
            editingTextDraft = content.sheetTextDraft,
            onStartTextEdit = { onIntent(InboxIntent.OnTaskTextEditStart) },
            onTextDraftChange = { onIntent(InboxIntent.OnTaskTextDraftChanged(it)) },
            onConfirmTextEdit = { onIntent(InboxIntent.OnTaskTextEditConfirm) },
            onReminderClick = { onIntent(InboxIntent.OnTaskReminderClick) },
            onNoteClick = { onIntent(InboxIntent.OnTaskNoteClick) },
            onTogglePriority = { onIntent(InboxIntent.OnToggleImportant) },
            onDelete = { onIntent(InboxIntent.OnDeleteTask) },
            onDismiss = { onIntent(InboxIntent.OnTaskSheetDismiss) },
            onAttachmentClick = { id -> onIntent(InboxIntent.OnAttachmentClick(id)) },
            onAddImageClick = { onIntent(InboxIntent.OnAddImageAttachment) },
            onAddFileClick = { onIntent(InboxIntent.OnAddFileAttachment) },
            canAddAttachment = content.canAddAttachment(task.item.attachments.size),
            hostActions = {
                // "Move to project" — the row this round exists to add. Offered on every page: from
                // the Inbox it is triage, from a project it is a re-file.
                ItemDetailsSheetRow(
                    icon = Icons.AutoMirrored.Outlined.DriveFileMove,
                    iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                    title = stringResource(Res.string.inbox_task_sheet_move),
                    subtitle = null,
                    showChevron = true,
                    onClick = { onIntent(InboxIntent.OnMovePickerOpen) },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // "Open project" — carried over from the sheet this replaced. Only on project pages:
                // the system Inbox page has no detail screen to open.
                if (page != null && !page.isInbox) {
                    ItemDetailsSheetRow(
                        icon = Icons.Outlined.ChecklistRtl,
                        iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                        title = stringResource(Res.string.inbox_open_project_action),
                        subtitle = null,
                        showChevron = true,
                        onClick = { onIntent(InboxIntent.OnOpenProject(page.checklistId)) },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            },
        )
    }

    if (surface == InboxItemSheetSurface.MOVE_PICKER) {
        InboxMoveProjectPicker(moveTargets = content.moveTargets, onIntent = onIntent)
    }

    content.noteDraft?.takeIf { surface == InboxItemSheetSurface.NOTE_DIALOG }?.let { draft ->
        NoteDialog(
            note = draft,
            onNoteChanged = { onIntent(InboxIntent.OnTaskNoteDraftChanged(it)) },
            onDismiss = { onIntent(InboxIntent.OnTaskNoteDismiss) },
            onConfirm = { onIntent(InboxIntent.OnTaskNoteSave) },
        )
    }

    // Asked BEFORE the reminder sheet is usable: on Android 13+ an alarm scheduled without the
    // notification permission is posted and dropped, so the user would be told a reminder is set and
    // never hear it.
    if (surface == InboxItemSheetSurface.NOTIFICATION_PERMISSION) {
        val permission = rememberNotificationPermissionController { result ->
            onIntent(InboxIntent.OnNotificationPermissionResult(result.granted, result.permanentlyDenied))
        }
        NotificationPermissionSheet(
            onEnableClick = {
                when (permission.request()) {
                    NotificationPermissionAction.SystemDialog ->
                        onIntent(InboxIntent.OnNotificationPermissionRequested)
                    // Dialog no longer available: settings opened; resolve as a permanent denial so
                    // the sheet closes with the existing "permission denied" message.
                    NotificationPermissionAction.Settings ->
                        onIntent(InboxIntent.OnNotificationPermissionResult(granted = false, settingsHandoff = true))
                    NotificationPermissionAction.AlreadyEnabled -> Unit
                }
            },
            onSkip = { onIntent(InboxIntent.OnNotificationPermissionSkip) },
            onDismiss = { onIntent(InboxIntent.OnNotificationPermissionSkip) },
        )
    }

    // The same shared ReminderSheet the detail screen opens for a per-item reminder — once/repeat
    // tabs, full-screen delivery toggle, calendar export, free-tier locked banner.
    //
    // Held back while the permission sheet or the date picker is up: all three are modal, and the
    // ViewModel keeps `reminderSheet` non-null across both so their state (notably the full-screen
    // toggle) survives and dismissing them lands back here instead of closing everything.
    content.reminderSheet?.takeIf { surface == InboxItemSheetSurface.REMINDER_SHEET }?.let { reminder ->
        val delivery = rememberReminderDelivery(AnalyticsEvents.Telegram.SURFACE_INBOX_TASK)
        ReminderSheet(
            state = ReminderSheetState(
                activeTab = reminder.tab,
                currentReminder = task.item.reminderAt,
                currentRepeatRule = task.item.repeatRule,
                repeatRuleSummary = reminder.repeatRuleSummary,
                pendingRepeatConfig = reminder.pendingRepeatConfig,
                showEndConditionPicker = reminder.showEndConditionPicker,
                isLocked = reminder.locked,
                showFullScreenOption = true,
                fullScreenEnabled = reminder.fullScreen,
            ).withDelivery(delivery),
            callbacks = ReminderSheetCallbacks(
                onTabSelected = { onIntent(InboxIntent.OnReminderTabSelected(it)) },
                onPresetSelected = { onIntent(InboxIntent.OnReminderPresetSelected(it)) },
                onCustomDateRequested = { onIntent(InboxIntent.OnCustomDateRequested) },
                onRemoveReminder = { onIntent(InboxIntent.OnReminderRemove) },
                onRepeatTypeSelected = { onIntent(InboxIntent.OnRepeatTypeSelected(it)) },
                onSmartPresetSelected = { onIntent(InboxIntent.OnSmartPresetSelected(it)) },
                onRepeatIntervalChanged = { onIntent(InboxIntent.OnRepeatIntervalChanged(it)) },
                onWeekDayToggled = { onIntent(InboxIntent.OnWeekDayToggled(it)) },
                onResetChecksToggled = { onIntent(InboxIntent.OnResetChecksToggled(it)) },
                onRepeatTimeChanged = { h, m -> onIntent(InboxIntent.OnRepeatTimeChanged(h, m)) },
                onEndConditionClick = { onIntent(InboxIntent.OnEndConditionClick) },
                onEndConditionSelected = { onIntent(InboxIntent.OnEndConditionSelected(it)) },
                onDismissEndCondition = { onIntent(InboxIntent.OnEndConditionDismiss) },
                onSaveRepeat = { onIntent(InboxIntent.OnRepeatSave) },
                onRemoveRepeat = { onIntent(InboxIntent.OnRepeatRemove) },
                onAddToCalendar = { onIntent(InboxIntent.OnReminderAddToCalendar) },
                onFullScreenToggled = { onIntent(InboxIntent.OnReminderFullScreenToggled(it)) },
                onDismiss = { onIntent(InboxIntent.OnReminderSheetDismiss) },
                onUpgradeClick = { onIntent(InboxIntent.OnReminderUpgradeClick) },
            ).withDelivery(delivery),
        )
    }

    content.customPicker?.takeIf { surface == InboxItemSheetSurface.CUSTOM_DATE_PICKER }?.let { picker ->
        ReminderDateTimePicker(
            selectedDateMillis = picker.dateMillis,
            minDateMillis = picker.minDateMillis,
            initialHour = picker.initialHour,
            isTimeInPast = picker.timeInPast,
            onDateSelected = { onIntent(InboxIntent.OnCustomDateSelected(it)) },
            onTimeChanged = { h, m -> onIntent(InboxIntent.OnCustomTimeChanged(h, m)) },
            onTimeSelected = { h, m -> onIntent(InboxIntent.OnCustomTimeSelected(h, m)) },
            onDismiss = { onIntent(InboxIntent.OnCustomPickerDismiss) },
        )
    }

    // Drawn ON TOP of the item sheet rather than replacing it (it is a Dialog, not a bottom sheet —
    // the stacking constraint above does not apply), matching the detail screen.
    content.attachmentViewerFor?.let { initialAttachmentId ->
        if (task.item.attachments.isNotEmpty()) {
            AttachmentFullscreenViewer(
                attachments = task.item.attachments,
                initialAttachmentId = initialAttachmentId,
                onClose = { onIntent(InboxIntent.OnAttachmentViewerClose) },
                onDelete = { id -> onIntent(InboxIntent.OnAttachmentDelete(id)) },
                onOpenExternally = { id -> onIntent(InboxIntent.OnAttachmentOpenExternally(id)) },
            )
        } else {
            // Last attachment deleted while the viewer was up — close it instead of showing a blank.
            LaunchedEffect(Unit) { onIntent(InboxIntent.OnAttachmentViewerClose) }
        }
    }
}

/**
 * The Inbox page header (redesign B, spec §3.1) — replaces the app bar this screen used to draw.
 *
 * Date overline (`inbox_header_date`, from the screen's ticking clock) · page title in
 * `headlineLarge`, up to two lines · open-task subtitle · the toolbar actions on the trailing edge.
 * Not fixed-height: at fontScale 1.5 the title wraps and the pager simply gets what is left.
 *
 * Capped with the list (`adaptiveContentWidth`) so on a rail / drawer window it lines up with the
 * rows instead of spanning the pane.
 *
 * @param nowMillis the screen's clock; null while Loading/Error, when a remembered wall-clock read
 *   stands in so the header does not jump when the data lands.
 * @param actions emitted into a Row in order — the credits chip, then display options + overflow.
 */
@Composable
private fun InboxHeader(
    nowMillis: Long?,
    title: String,
    subtitle: String?,
    actions: @Composable () -> Unit,
) {
    val fallbackNow = remember { currentTimeMillis() }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .wrapContentWidth(Alignment.CenterHorizontally)
            .adaptiveContentWidth()
            .padding(start = AppDimens.ScreenPaddingHorizontal, end = AppDimens.SpacingXs)
            .padding(top = AppDimens.SpacingSm, bottom = AppDimens.SpacingSm),
    ) {
        Text(
            text = inboxHeaderDate(nowMillis ?: fallbackNow),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(verticalAlignment = Alignment.Top) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(top = AppDimens.SpacingXs),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    // ONE line, owner decision 2026-11-16 (layout-debug): a two-line headlineLarge
                    // project name pushed the whole page down. Ellipsis on screen; the full name
                    // stays in the Text's semantics for a screen reader.
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() },
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) { actions() }
        }
    }
}

/** "Friday, Oct 16" in the device time zone, from string resources only (EN / RU / HI order). */
@Composable
private fun inboxHeaderDate(nowMillis: Long): String {
    val date = Instant.fromEpochMilliseconds(nowMillis)
        .toLocalDateTime(TimeZone.currentSystemDefault())
        .date
    val weekday = stringResource(
        when (date.dayOfWeek) {
            DayOfWeek.MONDAY -> Res.string.weekday_monday
            DayOfWeek.TUESDAY -> Res.string.weekday_tuesday
            DayOfWeek.WEDNESDAY -> Res.string.weekday_wednesday
            DayOfWeek.THURSDAY -> Res.string.weekday_thursday
            DayOfWeek.FRIDAY -> Res.string.weekday_friday
            DayOfWeek.SATURDAY -> Res.string.weekday_saturday
            DayOfWeek.SUNDAY -> Res.string.weekday_sunday
        },
    )
    val month = stringResource(
        when (date.month) {
            Month.JANUARY -> Res.string.month_abbr_jan
            Month.FEBRUARY -> Res.string.month_abbr_feb
            Month.MARCH -> Res.string.month_abbr_mar
            Month.APRIL -> Res.string.month_abbr_apr
            Month.MAY -> Res.string.month_abbr_may
            Month.JUNE -> Res.string.month_abbr_jun
            Month.JULY -> Res.string.month_abbr_jul
            Month.AUGUST -> Res.string.month_abbr_aug
            Month.SEPTEMBER -> Res.string.month_abbr_sep
            Month.OCTOBER -> Res.string.month_abbr_oct
            Month.NOVEMBER -> Res.string.month_abbr_nov
            Month.DECEMBER -> Res.string.month_abbr_dec
        },
    )
    return stringResource(Res.string.inbox_header_date, weekday, month, date.day)
}

/**
 * The two trailing toolbar icons, in Todoist's order: display options first, overflow second.
 *
 * The overflow anchors its menu on its own [Box] rather than on the app bar, so the popup opens under
 * the icon instead of at the bar's top-start corner.
 */
@Composable
private fun InboxToolbarActions(
    showListMenu: Boolean,
    listMenuOpen: Boolean,
    onIntent: (InboxIntent) -> Unit,
) {
    IconButton(onClick = { onIntent(InboxIntent.OnDisplayOptionsClick) }) {
        Icon(
            imageVector = Icons.Outlined.Tune,
            contentDescription = stringResource(Res.string.inbox_display_options),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    if (showListMenu) {
        Box {
            IconButton(onClick = { onIntent(InboxIntent.OnListMenuOpen) }) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = stringResource(Res.string.inbox_list_actions),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            DropdownMenu(
                expanded = listMenuOpen,
                onDismissRequest = { onIntent(InboxIntent.OnListMenuDismiss) },
            ) {
                DropdownMenuItem(
                    text = { Text(stringResource(Res.string.inbox_open_project_action)) },
                    leadingIcon = {
                        Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null)
                    },
                    // The id is resolved by the ViewModel from the settled page, so the menu never
                    // has to carry one that a swipe could have staled.
                    onClick = { onIntent(InboxIntent.OnOpenCurrentChecklist) },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(Res.string.checklist_rename)) },
                    leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                    onClick = { onIntent(InboxIntent.OnRenameChecklistClick) },
                )
                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(Res.string.inbox_project_delete),
                            color = MaterialTheme.colorScheme.error,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                        )
                    },
                    onClick = { onIntent(InboxIntent.OnDeleteChecklistClick) },
                )
            }
        }
    }
}

@Composable
private fun RenameChecklistDialog(
    draft: String,
    onDraftChange: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    // The dialog exists to edit one field; opening it without the keyboard costs a tap every time.
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.inbox_project_rename_title)) },
        text = {
            AppTextField(
                value = draft,
                onValueChange = onDraftChange,
                placeholder = stringResource(Res.string.checklist_name_placeholder),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
            )
        },
        confirmButton = {
            // Enabled state mirrors the ViewModel's own blank check. Both exist on purpose: this one
            // stops the user before the fact, the ViewModel's covers a whitespace-only draft that
            // isBlank() catches and this button (isNotBlank) would too — they agree, so a rename can
            // never be silently dropped.
            TextButton(onClick = onConfirm, enabled = draft.isNotBlank()) {
                Text(stringResource(Res.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) }
        },
    )
}

@Composable
private fun DeleteChecklistDialog(
    checklistName: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.checklist_delete_title)) },
        // Names the checklist: the pager can have moved since the menu was opened, and "are you sure"
        // with no subject is exactly how the wrong list gets deleted.
        text = { Text(stringResource(Res.string.checklist_delete_message, checklistName)) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = stringResource(Res.string.delete),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) }
        },
    )
}

@Composable
private fun InboxContent(
    content: InboxScreenState.Content,
    pages: List<InboxPage>,
    layout: InboxLayout,
    contentBottomPadding: Dp,
    showAddTaskRow: Boolean,
    showAiSourceRow: Boolean,
    onIntent: (InboxIntent) -> Unit,
    homeSignal: Int = 0,
    anchorChecklistId: Long? = null,
    onAnchorChecklistChanged: (Long?) -> Unit = {},
    onPlanDayClick: (() -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    // Notifications-off banner CTA: its dialog answer goes back through onIntent (a reply to a tap).
    // The ON_RESUME re-read is NOT raised from here — this screen's onIntent carries user actions
    // only (plus OnPageSelected); InboxRoute sends the lifecycle check straight to the ViewModel.
    val bannerPermission = rememberNotificationPermissionController { result ->
        onIntent(InboxIntent.OnNotificationsBannerPermissionResult(result))
    }
    // pageCount is a lambda, not a snapshot: rememberPagerState re-reads it every composition, so a
    // project created or deleted while the tab is open resizes the pager without a state reset.
    //
    // initialPage is resolved from the SHELL-held anchor, not from a literal 0 and not from the
    // ViewModel.
    //
    // Opening a checklist pushes the detail route over this entry, and coming back neither this
    // composition nor the InboxViewModel survives — measured on an emulator, not reasoned about: an
    // earlier fix seeded the pager from `content.selectedPage` and the tab still landed on the Inbox,
    // because the ViewModel holding that page had itself been rebuilt. Worse, the write-back effect
    // below then reported the fresh 0 outward, so the composition did not merely lose its own state,
    // it overwrote whatever had survived elsewhere.
    //
    // The anchor is therefore owned by the shell, which outlives the entry, and is a checklist ID
    // rather than an index — a create inserts at position 0 and shifts every index by one.
    val initialPage = remember(pages) {
        pages.indexOfFirst { it.checklistId == anchorChecklistId }.coerceAtLeast(0)
    }
    val pagerState = rememberPagerState(
        initialPage = initialPage,
        pageCount = { pages.size },
    )

    // Pager indices are POSITIONAL, and a new checklist is inserted at position 0
    // (ChecklistRepositoryImpl.addChecklist increments every other position), so it lands at pages[1]
    // and shifts every project one slot right. Anchoring on the checklist id of the page the user
    // settled on is what keeps them on THEIR project when a checklist is created elsewhere (AI chat,
    // widget, sync from another device) — without it the pager silently shows a different project and
    // the pinned quick-add row retargets with it.
    //
    // The anchor itself is the hoisted [anchorChecklistId] param, NOT a local `remember`. A local one
    // dies with this composition, which is precisely why it could not survive opening a checklist.

    // Swipes are the source of truth for the selected page; this mirrors them back into the
    // ViewModel so quick-add and the move-target list follow the finger, and outward to the shell so
    // the page survives a pushed route. Tab taps go the other way (animateScrollToPage), and land
    // here on settle — one direction each, so no feedback loop.
    // Deliberately NOT keyed on `pages`: re-running it on every list edit would re-report an index
    // the user never moved to.
    //
    // Observed through snapshotFlow rather than as a LaunchedEffect KEY: a key is read in composition,
    // so every page flip — including the mid-swipe one — recomposed this whole screen (chip row,
    // pager, banners) before the ViewModel's own emission recomposed it again. snapshotFlow emits the
    // initial page and then each distinct change, which is exactly when the keyed effect re-ran; the
    // updated-state holders keep the long-lived collector on the latest `pages` and callbacks.
    val latestPages by rememberUpdatedState(pages)
    val latestOnIntent by rememberUpdatedState(onIntent)
    val latestOnAnchorChanged by rememberUpdatedState(onAnchorChecklistChanged)
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }.collect { page ->
            latestOnAnchorChanged(latestPages.getOrNull(page)?.checklistId)
            latestOnIntent(InboxIntent.OnPageSelected(page))
        }
    }

    // Tapping the tab named "Inbox" returns to the Inbox page. The pager's page survives the tab's
    // pop-to-root (it lives in this screen, not in the back stack), so without this the tab lands on
    // whichever project was last swiped to and the inbox itself is reachable only by swiping back.
    // The host sends a monotonic counter, so a second tap on an already-selected tab still fires.
    // Page 0 is the Inbox by construction — InboxViewModel builds `pages` with it first.
    LaunchedEffect(homeSignal) {
        if (homeSignal == 0) return@LaunchedEffect
        pagerState.animateScrollToPage(0)
    }

    // The other half of the anchor: when the SET of pages changes, follow the anchored checklist to
    // its new slot. scrollToPage settles immediately, so the effect above then reports the new index
    // and re-records the same anchor — no feedback loop, because the anchor id does not change.
    //
    // Keyed on the id LIST, not on `pages`: an InboxPage carries its tasks, so keying on the whole
    // list re-ran this on every checked box and every background sync — i.e. constantly, for changes
    // that cannot move a page. The isScrollInProgress guard covers the rest: mid-swipe `currentPage`
    // may already report the neighbour, and calling scrollToPage then yanks the pager out from under
    // the user's finger.
    val pageIds = remember(pages) { pages.map { it.checklistId } }
    LaunchedEffect(pageIds) {
        val anchor = anchorChecklistId ?: return@LaunchedEffect
        if (pagerState.isScrollInProgress) return@LaunchedEffect
        val index = pageIds.indexOfFirst { it == anchor }
        if (index < 0) {
            // Anchored checklist gone (deleted here or on another device): re-anchor on whatever
            // occupies the slot now instead of chasing a dead id on every future change.
            onAnchorChecklistChanged(pages.getOrNull(pagerState.currentPage)?.checklistId)
        } else if (index != pagerState.currentPage) {
            pagerState.scrollToPage(index)
        }
    }

    // No imePadding here: the keyboard inset is owned by the capture dock, and the dock lives in the
    // scaffold's bottomBar slot, which applies it already. Insetting this Column on top of that
    // shortens the content twice — AppScaffold's content slot already sits inside the resolved
    // window insets.
    Column(modifier = Modifier.fillMaxSize()) {
        if (pages.isEmpty()) {
            // Defensive only: the ViewModel holds InboxScreenState.Loading until the system Inbox row
            // exists, so Content always carries at least the Inbox page and this branch is
            // unreachable. Kept as a legible fallback (a 0-page pager is tolerated but flashes an
            // unexplained blank) rather than as an assumption that crashes if the invariant moves.
            Box(modifier = Modifier.weight(1f)) {
                EmptyState(
                    icon = Icons.Outlined.Inbox,
                    title = stringResource(Res.string.inbox_empty_title),
                    description = stringResource(Res.string.inbox_empty_description),
                )
            }
        } else {
            // Redesign B: chips replace the dots one-for-one (spec §2.4). Inbox → inbox glyph, a
            // project → its palette dot (the same hue as its avatar tile on Projects). Every dot
            // behaviour is the chip row's: hidden on one page, Role.Tab + selected, auto-centre on
            // every page change, tap → animate the pager.
            // Resolved outside the map: stringResource is @Composable and the lambda is not. The
            // pure rule then keeps the Inbox chip in the current UI language.
            val inboxName = stringResource(Res.string.inbox_checklist_name)
            // Not `remember`ed: avatarContent is a (read-only) composable and cannot run inside a
            // remember block. It does not need to be — a rebuilt list of equal PageChips compares
            // equal, so the chip row and every unchanged chip still skip. Since the current page is
            // read in InboxPageChipRow, not here, this map runs only when the Content itself changes.
            val chips = pages.map { page ->
                val chipTitle = resolveChecklistDisplayName(page.title, page.isInbox, inboxName)
                if (page.isInbox) {
                    PageChip(title = chipTitle, leadingIcon = Icons.Outlined.Inbox)
                } else {
                    PageChip(title = chipTitle, dotColor = GistiColors.avatarContent(page.checklistId))
                }
            }
            InboxPageChipRow(
                pagerState = pagerState,
                chips = chips,
                onSelect = { index -> scope.launch { pagerState.animateScrollToPage(index) } },
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentWidth(Alignment.CenterHorizontally)
                    .adaptiveContentWidth()
                    .padding(bottom = AppDimens.SpacingXs),
            )

            // Notifications-off banner: the FIRST item of every page's list, so it scrolls away with
            // the rows (owner, layout-debug 2026-11-16: "банер должен скролиться вместе с пунктами").
            // It used to be a fixed header above the pager, which kept ~180dp of every page pinned.
            // Same placement as checklist detail, where the banner is already a list item. Nothing in
            // the page list addresses items by index, so the extra leading item moves no logic.
            // One lambda for all pages: the banner is per-screen state, not per-project.
            //
            // The header lambdas capture the three fields they read, NOT `content`: a captured
            // `content` is a new instance on every emission (a page change included), so the lambda
            // was rebuilt every time and every page's InboxPageList recomposed with it. Captured
            // fields keep the same identity across a page change, so the pages skip.
            val bannerState = content.notificationsBanner
            val promoTracksSlot = content.telegramPromoTracksSlot
            val promoVisible = content.telegramPromoVisible
            val notificationsBanner: @Composable () -> Unit = {
                AnimatedNotificationsOffBanner(
                    banner = bannerState,
                    onCta = { onIntent(InboxIntent.OnNotificationsBannerCta(bannerPermission.request())) },
                    onDismiss = { onIntent(InboxIntent.OnNotificationsBannerDismiss) },
                    modifier = Modifier
                        .padding(horizontal = AppDimens.ScreenPaddingHorizontal)
                        .padding(bottom = AppDimens.SpacingSm),
                )
            }
            // The Inbox page's header: the same ONE slot, at most one banner in it (spec §4.1). The
            // notifications-off banner reports something broken and wins; the Telegram promo is a
            // suggestion, Inbox page only (a project page gets `notificationsBanner` alone). The VM
            // already yields the promo to the notifications banner — the guard below keeps the UI
            // from ever drawing both even if the two flags disagree for a frame.
            val inboxHeader: @Composable () -> Unit = {
                // "On screen" signal for the promo's seen days / shown event / auto-rest: this header
                // is a LazyColumn item, so it is composed only while (near) visible, and the effect
                // reports pause and disposal (scrolled away, page gone, app backgrounded) as off.
                if (promoTracksSlot) {
                    LifecycleResumeEffect(Unit) {
                        onIntent(InboxIntent.OnTelegramPromoSlotOnScreen(true))
                        onPauseOrDispose { onIntent(InboxIntent.OnTelegramPromoSlotOnScreen(false)) }
                    }
                }
                Column {
                    notificationsBanner()
                    AnimatedTelegramPromoBanner(
                        visible = promoVisible && bannerState == null,
                        onOpenTelegram = { onIntent(InboxIntent.OnTelegramPromoClick) },
                        onDismiss = { onIntent(InboxIntent.OnTelegramPromoDismiss) },
                        modifier = Modifier
                            .padding(horizontal = AppDimens.ScreenPaddingHorizontal)
                            .padding(bottom = AppDimens.SpacingSm),
                    )
                }
            }

            // Same reason as the header fields above: the page lambda captures the values it reads,
            // not `content`, so a page change (a new Content with equal fields) leaves it unchanged.
            val groupByDate = content.displayOptions.groupByDate
            val nowMillis = content.nowMillis
            val sheetOpen = content.sheetForTaskId != null
            val planNudgeSuppressed = content.planNudgeDismissed
            // beyondViewportPageCount stays at its default 0 on purpose: the pager already prefetches
            // the neighbour in the scroll direction once a swipe starts, while 1 would compose THREE
            // full task lists on every entry into the tab — the frame the tab switch already pays for.
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f),
                // Stable page identity. Without a key the pager identifies its pages by INDEX, so an
                // insert at position 0 keeps the user's index while the CONTENT under it becomes a
                // different project. getOrNull guards the frame where pageCount has already shrunk
                // but this lambda is still asked about the old index (a Long id and an Int index can
                // never collide as keys — Long.equals(Int) is false).
                key = { index -> pages.getOrNull(index)?.checklistId ?: index },
            ) { pageIndex ->
                val page = pages.getOrNull(pageIndex)
                when {
                    page == null -> Box(modifier = Modifier.fillMaxSize())
                    else -> InboxPageList(
                        page = page,
                        compact = layout == InboxLayout.COMPACT,
                        groupByDate = groupByDate,
                        nowMillis = nowMillis,
                        // The other half of the "do not move a row out from under the finger"
                        // rule: a sheet is open over the list, so the row it describes must not be
                        // re-filed while the user is reading it.
                        sheetOpen = sheetOpen,
                        contentBottomPadding = contentBottomPadding,
                        showAddTaskRow = showAddTaskRow,
                        showAiSourceRow = showAiSourceRow,
                        planNudgeSuppressed = planNudgeSuppressed,
                        onPlanDayClick = onPlanDayClick,
                        onIntent = onIntent,
                        listHeader = if (page.isInbox) inboxHeader else notificationsBanner,
                    )
                }
            }
        }

        // The capture DOCK is not here — it is the scaffold's bottomBar (see InboxScreen), the only
        // slot that gets lifted above the keyboard automatically. What this Column owns is the
        // add-task ROW that raises it, and that row sits INSIDE the pager's LazyColumn rather than
        // pinned here. No imePadding() belongs anywhere in this content: the dock owns the keyboard
        // inset from its slot, and a second reader of it here would fight the scaffold for the same
        // space (that defect already shipped once on this screen).
    }
}

/**
 * The chip row bound to [pagerState]. Its own composable so that `currentPage` — which flips
 * mid-swipe — is read in THIS restart scope only: a page change recomposes the chip row, not the
 * whole [InboxContent] around it.
 */
@Composable
private fun InboxPageChipRow(
    pagerState: PagerState,
    chips: List<PageChip>,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    AppPageChipRow(
        pages = chips,
        selectedIndex = pagerState.currentPage,
        onSelect = onSelect,
        modifier = modifier,
    )
}

/**
 * One page of the pager: the task list of a single checklist, its empty state, and the add-task row.
 *
 * A composable of its own rather than a lambda body inside [InboxContent] — it is the page anatomy,
 * and inlined it sat eight levels deep, where the horizontal inset below could not be read against
 * the list it applies to.
 *
 * @param showAiSourceRow whether the trailing "any content -> checklist" block is composed. Decided
 *   by [InboxScreen] for the same reason as [showAddTaskRow] and never here — the capture dock hosts
 *   the same four pills, and both on screen at once is eight identical pills under two headings.
 * @param showAddTaskRow whether the trailing add-task row is composed. Decided by [InboxScreen] (see
 *   its `showAddTaskRow`), never here: the reasons are the window size and the host's dock flag, and
 *   neither is this composable's business.
 * @param listHeader the first item of the list (the notifications-off banner; on the Inbox page also
 *   the Telegram promo), composed on every page and always present — it animates its own
 *   visibility, so an empty banner is a 0-height item.
 */
@Composable
private fun InboxPageList(
    page: InboxPage,
    compact: Boolean,
    groupByDate: Boolean,
    nowMillis: Long,
    sheetOpen: Boolean,
    contentBottomPadding: Dp,
    showAddTaskRow: Boolean,
    showAiSourceRow: Boolean,
    planNudgeSuppressed: Boolean,
    onPlanDayClick: (() -> Unit)?,
    onIntent: (InboxIntent) -> Unit,
    listHeader: @Composable () -> Unit = {},
) {
    // The screen's horizontal inset, applied PER ITEM instead of once on the list. It used to sit on
    // the LazyColumn's own modifier, and that broke the moment the empty state moved INSIDE the
    // list: `EmptyState` applies `ScreenPaddingHorizontal` itself, so it was inset twice (32dp, plus
    // the 16dp it puts on its own description = 48dp of margin around a two-sentence paragraph) —
    // the "avoid double padding" rule in `.claude/rules/ui-card-patterns.md`, and a visible
    // difference from the very same empty state on every other screen. Per item, each element
    // carries exactly one inset and the empty state carries only its own.
    val rowInset = Modifier.padding(horizontal = AppDimens.ScreenPaddingHorizontal)

    // ── Which carrier holds the add-task action on THIS page ─────────────────────────────────────
    // The single source of truth for a decision with two readers, written the way the Today page
    // writes it (`hostsAddTaskAction()`): the placeholder's `onAction` slot is this, and the trailing
    // row is composed for the complement of it. Both derive from ONE named condition, so the pair
    // cannot drift into a page with two controls labelled "Add task" (ambiguous to a screen reader and
    // to every UI test matching that label) or with none at all — which on Compact would delete this
    // tab's only route into the capture dock.
    //
    // `page.tasks`, not a leaf projection: it is the very list the sections below are built from, so
    // "the page renders no rows" and "this is true" are the same statement. (The trap is real in this
    // repo — `visibleFillItemIds` held only leaves while the list rendered folder nodes too, and an
    // emptiness test on the wrong set printed "No tasks yet" over a screen full of folders.)
    val emptyStateHostsAddTask = showAddTaskRow && page.tasks.isEmpty()

    // Hoisted out of the LazyColumn purely so the regroup below can ask whether the user's finger
    // is currently on the list. Same scope the implicit one lived in, so scroll position survives
    // exactly as before.
    val listState = rememberLazyListState()

    // 🔴 The clock the SECTIONS are built from, which is not the same thing as the clock the
    // ViewModel ticks. The tick and its application are deliberately separate steps: a minute
    // boundary crossed mid-scroll would re-file a row and slide it out from under the finger that
    // was aiming at it, and the same is true while a sheet describes one of these rows. So the new
    // value waits for the user to be idle.
    //
    // The due chips read this same settled value rather than the live one on purpose: a chip that
    // says "Overdue" under a heading that still says "Today" is a worse defect than a chip that is
    // up to one scroll-gesture stale.
    val settledNow = rememberSettledNow(nowMillis) { listState.isScrollInProgress || sheetOpen }

    val sections = remember(page.tasks, groupByDate, settledNow) {
        sectionInboxTasks(tasks = page.tasks, groupByDate = groupByDate, nowMillis = settledNow)
    }
    val arrivals = rememberSectionArrivals(sections)

    // ONE number from the page: its height, which the empty state is sized against. It has to come
    // from the page rather than from the list because `fillParentMaxHeight` — the only list-side
    // option — can set a FIXED height and nothing else, which is the defect below.
    //
    // Captured in the page's MEASURE pass and read in the empty item's measure pass — never in
    // composition. This used to be a BoxWithConstraints, and a SubcomposeLayout re-runs its whole
    // content lambda every time its constraints change: while the capture dock rides the keyboard
    // the page height changes on every frame, so the entire LazyColumn call (sections, rows,
    // arrivals) was recomposed inside `measureAndLayout` once per frame of the keyboard animation
    // — on a page that is not even empty. Now a height change re-measures one Box, and only when
    // the empty state is on screen. Same pixels: `(maxHeight * fraction).roundToPx()` is
    // `(maxHeightPx * fraction).roundToInt()`.
    val pageHeightPx = remember { mutableIntStateOf(0) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .layout { measurable, constraints ->
                if (constraints.hasBoundedHeight) pageHeightPx.intValue = constraints.maxHeight
                val placeable = measurable.measure(constraints)
                layout(placeable.width, placeable.height) { placeable.place(0, 0) }
            },
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                // wrapContentWidth sits between the fill and the cap, and it is what makes the cap
                // bind at all: fillMaxSize pins minWidth == maxWidth to the pane, and a widthIn(max)
                // coerced into a fixed range does nothing — on a 1280dp window the rows spanned the
                // whole pane, checkbox at one edge and star at the other. This relaxes the minimum
                // back to 0 so adaptiveContentWidth can actually cut the width, then centres the
                // capped column in the pane it still holds.
                .wrapContentWidth(Alignment.CenterHorizontally)
                .adaptiveContentWidth(),
            // Zero in BOTH layouts (redesign B): rows of one section are segments of ONE grouped
            // container, separated by the segment's own inset divider; groups are separated by the
            // section header's top gap.
            verticalArrangement = Arrangement.spacedBy(0.dp),
            // 4dp under the chip row; the bottom reserve is the shell's gap above its plate.
            contentPadding = PaddingValues(
                top = AppDimens.SpacingXs,
                bottom = AppDimens.SpacingXl + contentBottomPadding,
            ),
        ) {
            // Always composed (a hidden banner is a 0-height item) so its grant / dismiss exit
            // animates inside the list instead of the item being removed under it.
            // contentType on every item (here and below): task rows are recycled only into slots of
            // their own type, so a header or a banner leaving the viewport is not reused as a row.
            item(key = "notifications_banner", contentType = "notifications_banner") { listHeader() }

            // The empty state is an ITEM of the list rather than a replacement for it, and that is
            // the whole point: it used to be rendered INSTEAD of the LazyColumn, so an add-task row
            // that lives inside the list would have been composed nowhere on an empty page — and a
            // brand-new user, whose Inbox is empty by definition, would have had no visible way to
            // add anything at all.
            //
            // Height-capped instead of filling the viewport: at 100% the row below would sit exactly
            // one screen down, i.e. off-screen, which is the same defect one scroll further out. At
            // 60% the illustration still reads as a centred empty state and the row lands just under
            // it.
            //
            // A MINIMUM, not a fixed height. `EmptyState` is an 88dp icon plus two text blocks, so
            // on a short viewport at fontScale 1.3 in the longest locale it outgrows 60% — and a
            // fixed box does not clip the overflow, it lets it draw straight over the add-task row
            // underneath. Lazy items are measured with an unbounded height, so `fillMaxSize()`
            // inside `EmptyState` resolves to wrap-content here and this Box takes whichever is
            // taller: the 60% band or the content.
            // ── The EMPTY INBOX: one card that holds every way to create (concept C, owner 2026-11-16) ──
            // The illustration, the promise, the four material tiles AND the plain "Add task" row, in
            // that order, inside ONE card — the owner's correction after picking C: "все виды создания
            // в одной карточке", no "or" divider. Pinned to the top of the list rather than centred in a
            // 60% band: the card IS the content, and a band would push the add-task row towards the fold.
            //
            // The add-task row inside the card is gated on `emptyStateHostsAddTask` — the same ONE
            // named condition that withholds the trailing `"inline_add_task"` row below — so the page
            // never carries two controls named "Add task", nor none on Compact.
            //
            // Project pages keep their own `EmptyState` placeholder in the branch further down.
            if (page.tasks.isEmpty() && page.isInbox) {
                item(key = "empty_state", contentType = "inbox_empty_state") {
                    if (showAiSourceRow || emptyStateHostsAddTask) {
                        InboxEmptyStartCard(
                            showSources = showAiSourceRow,
                            onSourceSelect = { kind ->
                                onIntent(InboxIntent.OnAiSourceTapped(kind, AiEntrySource.INBOX_EMPTY))
                            },
                            onAddTask = if (emptyStateHostsAddTask) {
                                { onIntent(InboxIntent.OnAddTaskRowClick) }
                            } else {
                                null
                            },
                            modifier = rowInset.padding(top = AppDimens.SpacingSm),
                        )
                    } else {
                        // The capture dock is up: it carries both the sources and the input, so the
                        // card stands down entirely — but a blank page under the scrim would read as a
                        // failed load, so one quiet line still says what this page is.
                        Text(
                            text = stringResource(Res.string.inbox_empty_title),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = rowInset
                                .fillMaxWidth()
                                .padding(top = AppDimens.SpacingXl),
                        )
                    }
                }
            }

            if (page.tasks.isEmpty() && !page.isInbox) {
                item(key = "empty_state", contentType = "project_empty_state") {
                    // ── The add-task action IS the placeholder's action slot ──────────────────────
                    // On an empty page the "add task" affordance moved from a separate row under the
                    // illustration INTO `EmptyState`'s own `action` slot (owner request, 2026-08-17;
                    // the Calendar page's "Create Checklist" CTA was the named reference). Two things
                    // this buys: the one thing to do next sits where the eye already is, and the empty
                    // state stops being a dead-end panel with the action orphaned below it.
                    //
                    // Gated on `emptyStateHostsAddTask` — the ONE named condition the trailing row is
                    // withheld by, declared at the top of this composable. It folds in
                    // `showAddTaskRow`, not just `page.tasks`: at rail and drawer width the shell keeps
                    // its own "+", and while the dock is up the dock IS this control expanded. Either
                    // must silence the button exactly as it silences the row.
                    //
                    // Same string as the row (`inbox_add_task_row`) on purpose: it is one action, and
                    // two spellings of it would read as two features.
                    val onAddTask: (() -> Unit)? =
                        if (emptyStateHostsAddTask) ({ onIntent(InboxIntent.OnAddTaskRowClick) }) else null
                    val addTaskLabel = stringResource(Res.string.inbox_add_task_row)
                    Box(
                        // `heightIn(min = pageHeight * fraction)`, resolved in the measure pass —
                        // see `pageHeightPx` above.
                        modifier = Modifier.layout { measurable, constraints ->
                            val minHeight = (pageHeightPx.intValue * InboxEmptyStateHeightFraction)
                                .roundToInt()
                                .coerceIn(constraints.minHeight, constraints.maxHeight)
                            val placeable = measurable.measure(constraints.copy(minHeight = minHeight))
                            layout(placeable.width, placeable.height) { placeable.place(0, 0) }
                        },
                        contentAlignment = Alignment.Center,
                    ) {
                        EmptyState(
                            icon = Icons.Outlined.ChecklistRtl,
                            title = page.title,
                            description = stringResource(
                                Res.string.inbox_project_empty_description
                            ),
                            actionLabel = addTaskLabel,
                            onAction = onAddTask,
                        )
                    }
                }
            }

            // The plan nudge belongs to the ANYTIME run, so both are emitted section by section
            // rather than as one flat `itemsIndexed`. With grouping off there is exactly one
            // unheaded section and this loop degenerates to what it replaced.
            sections.forEach { section ->
                // ⛔ Never at the top. At the head of the list this copy reads as a heading, and a
                // heading phrased as an invitation to catch up reads as an accusation. At the tail
                // of the undated run it is what it is: an offer, sitting next to the things it
                // would help with — now as the LAST SEGMENT of that run's group (spec §2.7).
                val showPlanNudge = section.header.isPlanNudgeAnchor() &&
                    onPlanDayClick != null &&
                    !planNudgeSuppressed &&
                    page.undatedOpenTaskCount() >= PlanNudgeMinUndatedTasks
                // Segments in this section's group: its rows, plus the nudge when it closes it.
                val groupSize = section.tasks.size + if (showPlanNudge) 1 else 0

                if (section.header != null) {
                    // NOT `stickyHeader`: a pinned heading eats the list's top padding and its
                    // arrangement spacing, and this list is short enough per group that a heading
                    // scrolling away is not a loss of context.
                    item(key = sectionHeaderKey(section.header), contentType = "section_header") {
                        InboxSectionHeader(
                            kind = section.header,
                            openCount = section.tasks.count { !it.checked },
                            modifier = rowInset,
                        )
                    }
                }

                itemsIndexed(
                    section.tasks,
                    key = { _, task -> task.fillItemId },
                    contentType = { _, _ -> "task_row" },
                ) { index, task ->
                    val position = groupPositionOf(index, groupSize)
                    // ONE grouped container per section, painted per item (spec §2.1 / grabli 1):
                    // the rows stay separate lazy items, so `animateItem`, swipe and reorder keep
                    // working. The inset wrapper sits OUTSIDE the segment — it is the group's outer
                    // margin — and the segment draws the hairline and the inset divider itself.
                    Box(
                        // Placement only. The row's job here is to TRAVEL to its new section when
                        // its date passes; fade specs are left at their defaults so adding and
                        // removing a task looks exactly as it did.
                        modifier = rowInset
                            .animateItem(placementSpec = AppMotion.spatialDefaultAs())
                            .groupSegment(position),
                    ) {
                        SectionArrivalHighlight(
                            active = task.fillItemId in arrivals,
                            shape = groupSegmentShape(position),
                        ) {
                            TaskRow(
                                item = task.item,
                                compact = compact,
                                onCheckedChange = { checked ->
                                    onIntent(InboxIntent.OnTaskCheckedChanged(task.fillItemId, checked))
                                },
                                onDetailsClick = {
                                    onIntent(InboxIntent.OnTaskDetailsClick(task.fillItemId))
                                },
                                nowMillis = settledNow,
                                container = RowContainer.Grouped,
                            )
                        }
                    }
                }

                if (showPlanNudge && onPlanDayClick != null) {
                    item(key = "inbox_plan_nudge", contentType = "inbox_plan_nudge") {
                        PlanNudgeRow(
                            onClick = onPlanDayClick,
                            onDismiss = { onIntent(InboxIntent.OnPlanNudgeDismissed) },
                            modifier = rowInset.groupSegment(
                                groupPositionOf(section.tasks.size, groupSize),
                            ),
                        )
                    }
                }
            }

            // LAST element of the list, and it scrolls with it — the Todoist anatomy the owner
            // picked after seeing a pinned variant rendered too.
            //
            // The extra top gap is what keeps it from reading as one more task: in the compact
            // layout the list's arrangement spacing is zero and the rows are separated by rules, so
            // without it the row would butt straight against the last task with no divider between
            // them. No rule is drawn above it on purpose — a divider would enrol it into the list it
            // must stand apart from.
            // NOT while the placeholder is carrying the same action: the complement of
            // `emptyStateHostsAddTask`, derived from that one named condition rather than from a second
            // `when` over `page.tasks` — see its declaration at the top of this composable for why the
            // two readers must not be written twice. Both at once is what the owner's request rules
            // out, and it would put two nodes labelled "Add task" on one screen, which the strings file
            // explicitly forbids for exactly this pair.
            if (showAddTaskRow && !emptyStateHostsAddTask) {
                item(key = "inline_add_task", contentType = "inline_add_task") {
                    AddTaskRow(
                        onClick = { onIntent(InboxIntent.OnAddTaskRowClick) },
                        // 12dp: the list has no arrangement spacing any more, so this gap alone is
                        // what keeps the pill from reading as one more segment of the last group.
                        modifier = rowInset.padding(top = AppDimens.SpacingMd),
                    )
                }
            }

            // Second door into Analyze, shown only on the INBOX page and only while it is SPARSE.
            //
            // Inbox-only because this composable also renders every PROJECT page of the pager, and
            // the row cannot honestly serve one from the other. Its two surfaces (`INBOX_EMPTY` /
            // `INBOX_SPARSE`) are defined as an Inbox page, so firing them from a project would fuse
            // "the Inbox was empty" with "some project was empty" into one unsplittable series — and
            // the tap itself lands wrong: `navigateToAnalyzeWithInput` carries no `checklistId`, so a
            // user who reached for it from inside a project gets their checklist created elsewhere.
            // The add-task row directly above already draws this line (`SOURCE_INBOX` vs
            // `SOURCE_PROJECT`), and this row must not contradict it.
            //
            // Nothing is lost on a project page: the capture dock hosts the SAME row for the whole
            // tab (see this screen's `bottomBar`), one "+" tap away, and reports its own surface.
            //
            // Sparse-only because this is the moment it helps: an empty or nearly-empty list is a
            // user with nothing to act on, and "hand me a photo instead" is a real answer to that.
            // Once the list fills up the same row would be permanent furniture between the user and
            // their tasks, and the dock's copy is always one tap away regardless.
            //
            // Placed AFTER the add-task row rather than between it and the tasks: that row's own
            // contract is to be the LAST element of the list (its top gap is what stops it reading
            // as one more task), and splitting it from the list it terminates would undo a decision
            // the owner already reviewed on device. The AI block therefore sits below it as a
            // clearly separate offer — still inside the first viewport, which is what the sparse
            // gate guarantees.
            //
            // From ONE task up, never at zero: an empty Inbox already carries the same four doors in
            // its `"empty_state"` card, and both at once would put eight tiles on one page.
            if (showAiSourceRow && page.isInbox && page.tasks.size in 1..SparseInboxTaskLimit) {
                item(key = "ai_source_row", contentType = "ai_source_row") {
                    // The heading carries the promise; the tiles carry the doors. Without it four
                    // bare doors read as "attach something to a task", which is a different (and
                    // already-served) offer — the words are what make this the listing's own
                    // "any content -> checklist".
                    //
                    // Tiles, the SAME `SourceTileRow` the empty card mounts (owner's pick, concept C):
                    // going from 0 to 1 task must not swap the doors' look under the user's finger.
                    // The capture dock keeps its pills — it is a different plane.
                    Column(modifier = rowInset.padding(top = AppDimens.SpacingLg)) {
                        Text(
                            text = stringResource(Res.string.inbox_ai_entry_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = AppDimens.SpacingXs)
                                .semantics { heading() },
                        )
                        SourceTileRow(
                            onSelect = { kind ->
                                // INBOX_SPARSE only: the empty case is the card's, with its own surface.
                                onIntent(InboxIntent.OnAiSourceTapped(kind, AiEntrySource.INBOX_SPARSE))
                            },
                        )
                    }
                }
            }
        }
    }
}

/**
 * Up to this many tasks the page still counts as sparse and shows the AI source row.
 *
 * Two rather than zero: a list holding one or two captured lines is still a user who has not got
 * going, and the empty state alone would hide the affordance the moment they typed anything.
 */
private const val SparseInboxTaskLimit = 2

/**
 * The empty Inbox's start card (concept C "show the transformation", owner 2026-11-16): picture →
 * promise → the four material tiles → the plain "Add task" row, all in ONE card.
 *
 * TalkBack order follows the drawing order: heading, hint, Photo · PDF · Link · Voice, Add task. The
 * illustration is cleared from the tree.
 *
 * @param showSources whether the picture, heading, hint and tiles are drawn. False only while the
 *   capture dock is up (the dock hosts the same doors) — then the card carries just [onAddTask], if any.
 * @param onAddTask the add-task row's action, or null when this page must not carry one (rail/drawer:
 *   the shell's "+" is the door; dock open: the dock IS the row expanded). Decided by the caller's
 *   `emptyStateHostsAddTask`, never here.
 */
@Composable
private fun InboxEmptyStartCard(
    showSources: Boolean,
    onSourceSelect: (AnalyzeInputKind) -> Unit,
    onAddTask: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    // The picture is the first thing to go when room runs out: on a short window or at a large font
    // scale it pushed the add-task row under the bottom bar (320×568 @ 1.3 RU). Words and doors stay.
    //
    // Two steps, one per constraint: a short window OR a large font drops the picture; a short window
    // AND a large font also drops the hint line — at 320×568 @ 1.3 RU the picture alone was not
    // enough (the 3-line hint still put the row ~60dp under the bar). The heading and the named tiles
    // carry the same promise without it.
    val windowHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    val shortWindow = windowHeight < InboxIllustrationMinWindowHeight
    val largeFont = LocalDensity.current.fontScale >= InboxIllustrationMaxFontScale
    val showIllustration = showSources && !shortWindow && !largeFont
    val showHint = !(shortWindow && largeFont)

    Surface(
        shape = AppShapeTokens.Group,
        color = AppSurface.card(),
        border = BorderStroke(AppDimens.DividerThickness, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag(InboxEmptyStartTag),
    ) {
        Column {
            if (showIllustration) {
                InboxConvertIllustration(modifier = Modifier.padding(AppDimens.SpacingSm))
            }
            Column(modifier = Modifier.padding(AppDimens.SpacingLg)) {
                if (showSources) {
                    Text(
                        text = stringResource(Res.string.inbox_ai_entry_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { heading() },
                    )
                    if (showHint) {
                        Text(
                            text = stringResource(Res.string.inbox_empty_ai_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = AppDimens.SpacingXxs),
                        )
                    }
                    Spacer(Modifier.height(AppDimens.SpacingMd))
                    SourceTileRow(onSelect = onSourceSelect)
                }
                if (onAddTask != null) {
                    if (showSources) Spacer(Modifier.height(AppDimens.SpacingMd))
                    // The SAME row the list ends with on a non-empty page — one action, one look.
                    AddTaskRow(onClick = onAddTask)
                }
            }
        }
    }
}

/** testTag of the empty-Inbox start card (`<screen>_<element>`). */
internal const val InboxEmptyStartTag = "inbox_empty_start"

/** Below this window height the empty card drops its picture (spec 3C, height degradation). */
private val InboxIllustrationMinWindowHeight = 640.dp

/** From this font scale up the empty card drops its picture. */
private const val InboxIllustrationMaxFontScale = 1.3f

/**
 * Holds the section clock steady while the user is working.
 *
 * The ViewModel ticks once a minute; this is the *other* half of that mechanism, and the two are
 * deliberately separate. Applying a new minute the instant it arrives is what makes a row jump to
 * another section mid-scroll — the finger is aiming at a row that is no longer there. So a new value
 * is parked until [busy] reports the user is neither scrolling nor reading a sheet, and only then
 * becomes the clock the list is built from.
 *
 * [busy] is polled through `snapshotFlow` rather than read in composition: `isScrollInProgress`
 * flips twice per gesture, and reading it in the body would invalidate the whole page for it.
 * `rememberUpdatedState` is what keeps the effect looking at the CURRENT predicate — without it the
 * effect would keep evaluating the closure captured when the tick arrived, whose `sheetOpen` never
 * changes again, and the regroup would never be applied at all.
 */
@Composable
private fun rememberSettledNow(nowMillis: Long, busy: () -> Boolean): Long {
    var settled by remember { mutableStateOf(nowMillis) }
    val currentBusy by rememberUpdatedState(busy)

    LaunchedEffect(nowMillis) {
        snapshotFlow { currentBusy() }.first { !it }
        settled = nowMillis
    }
    return settled
}

/**
 * Task ids that changed section since the previous grouping — the rows that just travelled.
 *
 * Returned as a set the list reads per row, rather than as a flag inside the row, because "did this
 * move" is a question about the list's previous shape and only the list knows it.
 *
 * The set is CLEARED on every regrouping, not only on the ones that produce arrivals. A lazy item is
 * disposed as it scrolls out of view and re-created on the way back, so a set left populated would
 * replay the highlight minutes later on a row that had not moved at all.
 */
@Composable
private fun rememberSectionArrivals(sections: List<InboxTaskSection>): Set<String> {
    val assignment = remember(sections) {
        sections.flatMap { section -> section.tasks.map { it.fillItemId to section.header } }.toMap()
    }
    var arrivals by remember { mutableStateOf(emptySet<String>()) }
    val previous = remember { mutableStateOf<Map<String, InboxSectionKind?>>(emptyMap()) }

    LaunchedEffect(assignment) {
        val before = previous.value
        previous.value = assignment
        // The first pass has nothing to compare against: every row would count as an arrival and
        // the whole list would flash on open.
        arrivals = if (before.isEmpty()) {
            emptySet()
        } else {
            assignment.filter { (id, kind) -> before.containsKey(id) && before[id] != kind }.keys
        }
        if (arrivals.isEmpty()) return@LaunchedEffect
        delay(SectionArrivalHoldMillis)
        arrivals = emptySet()
    }
    return arrivals
}

/**
 * One pass of colour over a row that has just moved to another section.
 *
 * The same language the freshly-captured row already speaks — a tint that fades out once — rather
 * than a second vocabulary for "look here". It is drawn OVER the row and clipped to the row's own
 * shape: painting it behind would put it under the card's opaque fill and leave only a ring.
 *
 * The alpha is read inside `drawWithContent`, so the fade invalidates the draw phase alone; read in
 * composition it would recompose the row on every frame of the fade.
 */
@Composable
private fun SectionArrivalHighlight(
    active: Boolean,
    shape: Shape,
    content: @Composable () -> Unit,
) {
    val highlight = GistiSchedule.overdueContainer
    // [shape] is the row's group SEGMENT shape: rounded only on the group's outer corners.
    // Keyed on `active` so the pass runs exactly ONCE per arrival; re-creating it at 0f on the way
    // back out costs nothing and draws nothing.
    val fade = remember(active) { Animatable(if (active) SectionArrivalAlpha else 0f) }
    LaunchedEffect(active) { if (active) fade.animateTo(0f, AppMotion.effectsSlow) }

    Box(
        // propagateMinConstraints so this wrapper is invisible to layout: the row must measure
        // exactly as it does without it.
        propagateMinConstraints = true,
        modifier = Modifier.drawWithContent {
            drawContent()
            val alpha = fade.value
            if (alpha > 0f) {
                drawOutline(
                    outline = shape.createOutline(size, layoutDirection, this),
                    color = highlight,
                    alpha = alpha,
                )
            }
        },
    ) {
        content()
    }
}

/**
 * A group heading — "Overdue", "Today" — with its icon tile and the section's OPEN-task count.
 *
 * Count ON by owner decision 2026-10-16 (redesign B, matching the approved mock). This reopens the
 * earlier "no debt counter" rule that stood here ("Overdue 7" as a standing reproach); the owner
 * reviewed the mock with counts and kept them. The page total stays in the header subtitle.
 *
 * Kind → icon / colours (spec §2.3), all from tokens: OVERDUE history on the overdue tint, TODAY sun
 * on palette peach, UPCOMING event on `primaryContainer`, ANYTIME ∞ on palette lilac.
 *
 * Not `stickyHeader`: pinning eats the list's own top padding and arrangement spacing, and a heading
 * that scrolls away costs nothing here because the groups are short.
 */
@Composable
private fun InboxSectionHeader(
    kind: InboxSectionKind,
    openCount: Int,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val (icon, container, iconContent) = when (kind) {
        InboxSectionKind.OVERDUE -> Triple(
            Icons.Filled.History,
            GistiSchedule.overdueContainer,
            GistiSchedule.overdueContent,
        )
        InboxSectionKind.TODAY -> Triple(
            Icons.Filled.WbSunny,
            GistiColors.paletteTint(PalettePeach),
            GistiColors.paletteContent(PalettePeach),
        )
        InboxSectionKind.UPCOMING -> Triple(Icons.Filled.Event, colors.primaryContainer, colors.primary)
        InboxSectionKind.ANYTIME -> Triple(
            Icons.Filled.AllInclusive,
            GistiColors.paletteTint(PaletteLilac),
            GistiColors.paletteContent(PaletteLilac),
        )
    }
    AppSectionHeader(
        label = stringResource(kind.labelResource()),
        icon = icon,
        iconContainer = container,
        iconContent = iconContent,
        count = openCount,
        modifier = modifier,
    )
}

/** `GistiColors` palette positions used by the section icons (0 green · 1 blue · 2 peach · 3 lilac). */
private const val PalettePeach = 2
private const val PaletteLilac = 3

private fun InboxSectionKind.labelResource(): StringResource = when (this) {
    InboxSectionKind.OVERDUE -> Res.string.inbox_section_overdue
    InboxSectionKind.TODAY -> Res.string.inbox_section_today
    InboxSectionKind.UPCOMING -> Res.string.inbox_section_upcoming
    InboxSectionKind.ANYTIME -> Res.string.inbox_section_anytime
}

/** Lazy-list key for a heading. Prefixed so it can never collide with a fill-item id. */
private fun sectionHeaderKey(kind: InboxSectionKind): String = "inbox_section_${kind.name}"

/**
 * Whether the plan nudge belongs at the end of this section.
 *
 * `null` = the unheaded single run, whose tail IS the list's tail. Otherwise only after the undated
 * group, which is both last in the order and the one the invitation is about.
 */
private fun InboxSectionKind?.isPlanNudgeAnchor(): Boolean =
    this == null || this == InboxSectionKind.ANYTIME

/**
 * How many undated tasks are still open on this page.
 *
 * Open ones only. A finished task is not something left to plan, and counting it would make the
 * invitation appear and disappear as the "Completed tasks" switch is flipped — which has nothing to
 * do with how much there is to schedule.
 */
private fun InboxPage.undatedOpenTaskCount(): Int = tasks.count { !it.checked && it.isUndated() }

/**
 * The plan-your-day invitation, swipeable away.
 *
 * Swipe is a **trigger, not a dismiss**: `snapTo(Settled)` puts the row straight back and the
 * ViewModel is what removes it, after persisting the snooze. Letting the box dismiss it locally
 * would hide the row on a device where the write failed — a nudge that is gone until the next launch
 * and then inexplicably back.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlanNudgeRow(
    onClick: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dismissState = rememberSwipeToDismissBoxState()

    LaunchedEffect(dismissState.currentValue) {
        if (dismissState.currentValue != SwipeToDismissBoxValue.Settled) {
            onDismiss()
            dismissState.snapTo(SwipeToDismissBoxValue.Settled)
        }
    }

    SwipeToDismissBox(
        state = dismissState,
        modifier = modifier,
        // Nothing behind it on purpose. A coloured slab with an icon is the vocabulary of deleting
        // something of the user's; this only puts an offer away for a day.
        backgroundContent = {},
    ) {
        // GroupRow: no container of its own — it is the last segment of the ANYTIME group, and the
        // caller's `groupSegment` paints the fill and the hairline.
        AppPlanNudge(
            onClick = onClick,
            style = AiInviteStyle.GroupRow,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * The loading state: the SHAPE of the list that is arriving.
 *
 * Replaced a centred spinner. A spinner says "something is happening somewhere"; five card-shaped
 * placeholders say "your tasks are coming, and they will be here" — and because they are the same
 * cards at the same height, the layout does not jump when the real rows land. The widths are uneven
 * by design: five identical bars read as a graphic, five ragged ones read as text.
 */
@Composable
private fun InboxLoadingSkeleton() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            // Same width treatment as the real list, so a wide window does not show a full-bleed
            // skeleton that snaps to a narrower column the moment the data lands.
            .wrapContentWidth(Alignment.CenterHorizontally)
            .adaptiveContentWidth()
            .padding(horizontal = AppDimens.ScreenPaddingHorizontal)
            .padding(top = AppDimens.SpacingSm),
    ) {
        // ONE group of five segments — the same container the real rows land in (redesign B).
        InboxSkeletonWidthFractions.forEachIndexed { index, fraction ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    // No checkbox slot here, so the divider starts under the bar, not at 52dp.
                    .groupSegment(
                        position = groupPositionOf(index, InboxSkeletonWidthFractions.size),
                        dividerInsetStart = AppDensity.GroupRowPaddingHorizontal,
                    )
                    .heightIn(min = AppDensity.RowMinHeightComfortable)
                    .padding(
                        horizontal = AppDensity.GroupRowPaddingHorizontal,
                        vertical = AppDensity.RowPaddingVertical,
                    ),
                contentAlignment = Alignment.CenterStart,
            ) {
                AppSkeletonLine(widthFraction = fraction)
            }
        }
    }
}

/**
 * The load failed, and says so.
 *
 * Before this branch existed the same failures rendered as [InboxLoadingSkeleton]'s predecessor —
 * a spinner that never resolved. A four-second snackbar is not a substitute: it is gone long before
 * the user works out that nothing is coming.
 *
 * @param message the reason, already localized by the ViewModel.
 * @param canRetry false renders the reason alone rather than a button that cannot help.
 */
@Composable
private fun InboxErrorState(
    message: String,
    canRetry: Boolean,
    onRetry: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(AppDimens.ScreenPaddingHorizontal),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        ) {
            Column(
                modifier = Modifier.padding(AppDimens.SpacingLg),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingMd),
            ) {
                Icon(
                    imageVector = Icons.Outlined.ErrorOutline,
                    // Decorative: the sentence underneath is the message, and announcing "error"
                    // before it would read it out twice.
                    contentDescription = null,
                    modifier = Modifier.size(InboxErrorIconSize),
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                )
                if (canRetry) {
                    AppButtonSecondary(
                        text = stringResource(Res.string.inbox_error_retry),
                        onClick = onRetry,
                        // The block's own palette, not the app accent. Left at the default this
                        // button drew a primary-blue outline and a neutral-grey label on the pink
                        // errorContainer — three palettes in one control, and it read as a
                        // foreign object dropped into the message rather than its action.
                        //
                        // The action stays INSIDE the block deliberately: lifted out onto the page
                        // it becomes an orphan control on an otherwise empty screen, with nothing
                        // tying "something went wrong" to "try again" but proximity.
                        accentColor = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }
        }
    }
}

/**
 * Share of the pager viewport the empty-state illustration gets while it lives INSIDE the list.
 *
 * Not 1f: the add-task row is composed right after it, and a full-height empty state would push that
 * row exactly one screen down — invisible on open, which is the very defect moving the empty state
 * into the list was meant to fix. 0.6 leaves the illustration comfortably centred in the upper part
 * of the page and the row just below it, on every window this tab renders on.
 */
private const val InboxEmptyStateHeightFraction = 0.6f

/**
 * How many OPEN undated tasks a page needs before the plan-your-day invitation appears.
 *
 * Below three there is nothing to triage — a review session of one or two items is more ceremony
 * than the tasks are worth, and offering it there teaches the user the invitation is noise.
 */
private const val PlanNudgeMinUndatedTasks = 3

/** Peak opacity of the one-pass tint on a row that has just changed section. */
private const val SectionArrivalAlpha = 0.35f

/**
 * How long the arrival set stays populated.
 *
 * Comfortably longer than the fade itself ([AppMotion.effectsSlow] settles in ~400 ms), because this
 * is not the animation's clock — the `Animatable` is. It is the window after which a row scrolled
 * back into view must no longer replay the pass.
 */
private const val SectionArrivalHoldMillis = 700L

/**
 * Widths of the five loading placeholders, as fractions of the row.
 *
 * Ragged on purpose, and in this order: an ascending or repeating run reads as a chart, while an
 * uneven one reads as sentences of different lengths — which is what is actually arriving.
 */
private val InboxSkeletonWidthFractions = listOf(0.72f, 0.55f, 0.84f, 0.44f, 0.66f)

/** Error glyph. Small: the sentence is the message, the icon only labels its genre. */
private val InboxErrorIconSize = 20.dp

/**
 * The content slot's height, as seen by [holdContentHeightWhileSlotMoves].
 *
 * [slotPx] is written in the measure pass and read by nothing in measure or composition — only by
 * the settle effect in [rememberSettlingSlotHeight]. [settledPx] is the one value measure reads, so
 * it changes once per resize, at its end. [tallestPx] and [widthPx] are plain fields: they only
 * shape the NEXT measure and must not schedule one.
 */
@Stable
private class SettlingSlotHeight {
    var slotPx by mutableIntStateOf(-1)
    var settledPx by mutableIntStateOf(-1)
    var tallestPx = -1
    var widthPx = -1
}

@Composable
private fun rememberSettlingSlotHeight(): SettlingSlotHeight {
    val holder = remember { SettlingSlotHeight() }
    LaunchedEffect(holder) {
        snapshotFlow { holder.slotPx }.collectLatest { slot ->
            // collectLatest cancels the wait whenever the slot moves again, so the height is only
            // declared settled once it survived whole frames unchanged.
            repeat(ContentSlotSettleFrames) { withFrameNanos { } }
            holder.settledPx = slot
        }
    }
    return holder
}

/**
 * Keeps the page at ONE height while the scaffold's content slot is resizing, and snaps it to the
 * slot once the slot has come to rest.
 *
 * The capture dock lives in the scaffold's bottomBar slot, which is padded by the keyboard inset,
 * so while the keyboard animates — and while the dock's own planner folds open — the content slot
 * changes height on EVERY frame. Laid out directly in that slot, the whole page (header, pager,
 * task list) was re-measured once per frame: 24 distinct heights in one open, ~90 ms of
 * `measureAndLayout` on a Pixel 9 AVD (Perfetto, 2026-11-04).
 *
 * Now, while the slot moves, the page is measured at the tallest slot height seen, i.e. the
 * height it had before the keyboard rose, so its constraints do not change from frame to frame;
 * it is re-measured once more when the slot settles. The node still REPORTS the real slot height and
 * [clipToBounds] sits outside it, so nothing of the page is drawn or hit below the slot's bottom
 * edge — that strip belongs to the dock, and the dock's shoulders must keep showing the scaffold
 * container under their scrim tile, never the page. The visible part of the page is top-anchored,
 * so it is pixel-identical to the per-frame layout; only content anchored to the page's BOTTOM
 * (the empty state's 60 % band) reaches its new position at the end of the resize instead of
 * following it.
 */
private fun Modifier.holdContentHeightWhileSlotMoves(state: SettlingSlotHeight): Modifier =
    layout { measurable, constraints ->
        if (!constraints.hasBoundedHeight) {
            val placeable = measurable.measure(constraints)
            return@layout layout(placeable.width, placeable.height) { placeable.place(0, 0) }
        }
        val slot = constraints.maxHeight
        if (constraints.maxWidth != state.widthPx) {
            // A new width is a new window (rotation, a resized foldable): heights seen at the old
            // width say nothing about this one.
            state.widthPx = constraints.maxWidth
            state.tallestPx = slot
        }
        state.tallestPx = maxOf(state.tallestPx, slot)
        state.slotPx = slot
        val height = if (slot == state.settledPx) slot else state.tallestPx
        val placeable = measurable.measure(constraints.copy(minHeight = height, maxHeight = height))
        layout(placeable.width, slot) { placeable.place(0, 0) }
    }

/** Frames the content slot must hold still before [holdContentHeightWhileSlotMoves] snaps to it. */
private const val ContentSlotSettleFrames = 2
