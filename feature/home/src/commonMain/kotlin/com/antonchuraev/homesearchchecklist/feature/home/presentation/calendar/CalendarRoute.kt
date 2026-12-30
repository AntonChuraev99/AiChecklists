package com.antonchuraev.homesearchchecklist.feature.home.presentation.calendar

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.inbox_open_project_action
import androidx.compose.material3.DrawerState
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AttachmentOpener
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.CaptureDictationSurface
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.checklistDisplayName
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.rememberCaptureDictation
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.NotificationPermissionAction
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.rememberNotificationPermissionController
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.AskGistiRequest
import com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet.ItemSheetAction
import com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet.ItemSheetHost
import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.CaptureQuestionHost
import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.CaptureQuestionSurface
import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.rememberQuestionSlot
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.EveningHost
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.EveningIntent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.EveningState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.TodayIntent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.TodaySideEffect
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.TodayViewModel
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.TodayScreenState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.MyDayState
import com.antonchuraev.homesearchchecklist.feature.paywall.presentation.components.CreditsChipSource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/**
 * Route composable for the Calendar destination.
 *
 * Hosts a 2-tab UI ("Today" and "Calendar"). The screen embeds the Today
 * agenda body in tab 0 and the week-grid + range agenda in tab 1. Two
 * separate ViewModels are injected — they live for the lifetime of this
 * route and survive tab switches without re-creation.
 *
 * SideEffect routing pattern: this project routes navigation directly from
 * each ViewModel via [AppNavigator], so no LaunchedEffect side-effect
 * collection is needed here.
 */
@Composable
fun CalendarRoute(
    drawerState: DrawerState?,
    /**
     * Extra bottom inset the HOST reserves below this screen (v2 shell: bottom bar + chat FAB).
     * The Calendar had no bottom-padding parameter at all, so without this its agenda rows scroll
     * under the v2 NavigationBar. 0.dp — the default and what the control arm passes — reproduces
     * the previous layout byte for byte.
     */
    contentBottomPadding: Dp = 0.dp,
    /**
     * Quick-capture on the Today tab, hoisted to the v2 shell exactly like the Inbox tab's dock: the
     * shell's FABs draw above this screen and must hide while the dock is up, so a flag private to
     * this route would leave the "+" FAB floating over its own dock.
     *
     * Defaults keep the control arm (which passes neither) rendering as before.
     */
    captureDockOpen: Boolean = false,
    /**
     * Whether the HOST offers a capture affordance at all (the v2 shell's "+" FAB) — not whether the
     * dock happens to be open right now. Threaded rather than derived from the nav variant, which
     * this screen cannot see and should not have to: the Today body's empty state promises an input
     * ("Add a task below"), and that promise is only true where a FAB exists to raise the dock.
     *
     * Default false = the classic layout's neutral wording, so the control arm is right unchanged.
     */
    captureEnabled: Boolean = false,
    onCaptureDockDismiss: () -> Unit = {},
    /**
     * An add-task affordance on this tab was tapped — the HOST must raise [captureDockOpen] (and
     * close any other bottom dock first; two of them cannot share the bottom edge).
     *
     * "The row" in the name is now the smaller half of the truth: the same callback also backs the
     * Today page's and the Calendar page's placeholder buttons, which are that row in another
     * carrier. One action, one callback, one analytics series.
     *
     * No default, unlike the capture params above: those have a correct "off" value for the control
     * arm, this one does not. A host that renders the row ([captureEnabled] = true) and forgets this
     * callback ships a row that looks tappable and does nothing — the exact dead affordance this arm
     * already shipped once on the rail. Let the compiler ask.
     *
     * ⚠️ Do NOT emit `nav_create_fab_tapped` here: this route already sends
     * [TodayIntent.OnAddTaskRowClick], and the ViewModel emits it with `source = "inline_row"`.
     */
    onAddTaskRowClick: () -> Unit,
    /**
     * Analytics `source` for the top bar's AI-credits chip — see [CalendarScreen]; **null draws no
     * chip**.
     *
     * Default null, UNLIKE `InboxRoute` / `ProjectsRoute`, and that asymmetry is the point: this
     * route is also what the v1 drawer pushes, so it is the one v2 tab whose screen is shared with
     * the A/B CONTROL arm. Defaulting it on would add a paywall entry point to control and confound
     * the experiment. The v2 host opts in with [CreditsChipSource.V2_CALENDAR]; the control arm
     * passes nothing, exactly as it does for [captureEnabled].
     */
    creditsSource: String? = null,
    /**
     * The plate's "+ Add task" (v2 shell). The host raises the dock AND reports the tap
     * (`source = "pinned_bar"`), so nothing is emitted here. Null = no such button.
     */
    onPinnedAddClick: (() -> Unit)? = null,
    /** Hands the dock's text to the AI chat; null hides "Ask Gisti" (the classic layout). */
    onAskGisti: ((AskGistiRequest) -> Unit)? = null,
    /** See [CalendarScreen]; the host drops the flag on [onMyDayOpened]. */
    openMyDay: Boolean = false,
    onMyDayOpened: () -> Unit = {},
    todayViewModel: TodayViewModel = koinViewModel(),
    calendarViewModel: CalendarViewModel = koinViewModel(),
) {
    val draft by todayViewModel.draft.collectAsStateWithLifecycle()
    val due by todayViewModel.due.collectAsStateWithLifecycle()
    // The v2 shell's page only: the classic Calendar keeps its Today agenda and starts no clock.
    val myDay = if (captureEnabled) todayViewModel.myDay.collectAsStateWithLifecycle().value else null
    // The classic pages. The v2 shell draws the Today agenda only in place of a "My day" that failed.
    val todayState = if (myDay == null || myDay == MyDayState.Failed) {
        todayViewModel.screenState.collectAsStateWithLifecycle().value
    } else {
        TodayScreenState.Loading
    }
    val calendarState = if (captureEnabled) CalendarState.Loading else calendarViewModel.screenState.collectAsStateWithLifecycle().value
    val week = if (captureEnabled) calendarViewModel.week.collectAsStateWithLifecycle().value else CalendarWeekState.Loading
    val captureTargets = if (captureEnabled) todayViewModel.captureTargets.collectAsStateWithLifecycle().value else emptyList()
    val captureTargetId by todayViewModel.captureTargetId.collectAsStateWithLifecycle()
    val evening = if (captureEnabled) todayViewModel.evening.collectAsStateWithLifecycle().value else EveningState()
    val tomorrow = if (captureEnabled) todayViewModel.tomorrow.collectAsStateWithLifecycle().value else null
    val itemSheet = if (captureEnabled) todayViewModel.itemSheet.collectAsStateWithLifecycle().value else null
    val itemSheetProject = if (captureEnabled) todayViewModel.itemSheetProject.collectAsStateWithLifecycle().value else null
    val attachmentOpener: AttachmentOpener = koinInject()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(todayViewModel) {
        todayViewModel.sideEffect.collect { effect ->
            when (effect) {
                is TodaySideEffect.ShowCaptureMessage -> {
                    val result = snackbarHostState.showSnackbar(
                        message = effect.text,
                        actionLabel = effect.actionLabel,
                        // The capture dock stays open for the next task, so the snackbar sits over an
                        // active keyboard; Short is long enough to read "Added to Inbox" and short
                        // enough not to cover the input while typing the next one.
                        duration = SnackbarDuration.Short,
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        todayViewModel.sendIntent(TodayIntent.OnOpenCapturedChecklist)
                    }
                }
                is TodaySideEffect.OpenAttachment -> attachmentOpener.openExternally(effect.path, effect.mimeType)
                is TodaySideEffect.ShowUndoDone -> {
                    val result = snackbarHostState.showSnackbar(
                        message = effect.text,
                        actionLabel = effect.actionLabel,
                        duration = SnackbarDuration.Short,
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        todayViewModel.sendIntent(TodayIntent.OnUndoDone(effect.task))
                    }
                }
            }
        }
    }

    val captureTarget = captureTargets.firstOrNull { it.checklistId == captureTargetId } ?: captureTargets.firstOrNull { it.isInbox }
    val voice = rememberCaptureDictation(
        surface = CaptureDictationSurface.CALENDAR,
        open = captureEnabled && captureDockOpen,
        listId = captureTarget?.checklistId,
        listName = checklistDisplayName(captureTarget?.title.orEmpty(), captureTarget?.isInbox != false),
        draft = draft.text,
        onText = { todayViewModel.sendIntent(TodayIntent.OnQuickAddTextChanged(it)) },
        snackbars = snackbarHostState,
    )
    // What lies over the tab since the evening would cover the day asked for.
    LaunchedEffect(openMyDay) {
        if (openMyDay) {
            todayViewModel.sendIntent(TodayIntent.OnItemSheet(ItemSheetAction.Dismiss))
            todayViewModel.sendIntent(TodayIntent.OnEvening(EveningIntent.CloseWrapUp))
            todayViewModel.sendIntent(TodayIntent.OnEvening(EveningIntent.CloseNight))
        }
    }
    // Where nothing can be captured there is nothing to ask about.
    val question = todayViewModel.captureQuestion?.takeIf { captureEnabled }
    CalendarScreen(
        todayState = todayState,
        calendarState = calendarState,
        drawerState = drawerState,
        contentBottomPadding = contentBottomPadding,
        draft = draft,
        due = due,
        onDueIntent = { todayViewModel.sendIntent(TodayIntent.OnDue(it)) },
        captureDockOpen = captureDockOpen,
        captureEnabled = captureEnabled,
        onCaptureDockDismiss = onCaptureDockDismiss,
        // Broadcast, not routed: the ViewModel gets the tap for the analytics (the event used to
        // hang off the shell's "+" FAB, which is being deleted), the host gets it to raise the dock
        // flag it owns.
        //
        // ONE callback for all THREE doors into the dock on this tab — the pinned row, the Today
        // page's placeholder button and (since 2026-08-19) the Calendar page's. They are one action,
        // so they share one wiring; a second entry point with its own would split `inline_row` into
        // two series that cannot be summed.
        onAddTaskRowClick = {
            todayViewModel.sendIntent(TodayIntent.OnAddTaskRowClick)
            onAddTaskRowClick()
        },
        onQuickAddTextChange = { todayViewModel.sendIntent(TodayIntent.OnQuickAddTextChanged(it)) },
        onQuickAddSubmit = { todayViewModel.sendIntent(TodayIntent.OnQuickAddSubmit) },
        onCreateChipAction = { todayViewModel.sendIntent(TodayIntent.OnCreateChipAction(it)) },
        // Straight to the ViewModel: it owns BOTH halves of the response (the `ai_entry_tapped`
        // emit and the navigation into Analyze). Unlike the add-task row above, the host has
        // nothing to do here — no dock flag changes, so there is no callback to fork.
        onAiSourceTapped = { todayViewModel.sendIntent(TodayIntent.OnAiSourceTapped(it)) },
        snackbarHostState = snackbarHostState,
        onTodayReminderClick = { checklistId, focusItemId ->
            todayViewModel.sendIntent(TodayIntent.OnReminderClick(checklistId, focusItemId))
        },
        onTodayRetry = { todayViewModel.sendIntent(TodayIntent.OnRefresh) },
        creditsSource = creditsSource,
        onPinnedAddClick = onPinnedAddClick,
        onCalendarIntent = calendarViewModel::sendIntent,
        myDay = myDay,
        onMyDayIntent = todayViewModel::sendIntent,
        week = week,
        captureTargets = captureTargets,
        captureTargetId = captureTargetId,
        onAskGisti = onAskGisti?.let { ask ->
            {
                val text = draft.text.trim()
                val project = captureTargets.firstOrNull { it.checklistId == captureTargetId && !it.isInbox }
                ask(
                    AskGistiRequest(
                        text = text,
                        checklistId = project?.checklistId,
                        projectName = project?.title,
                        onAccepted = { todayViewModel.sendIntent(TodayIntent.OnDraftHandedToChat(text)) },
                    ),
                )
            }
        },
        evening = evening,
        tomorrow = tomorrow,
        captureVoice = voice,
        question = question?.let { rememberQuestionSlot(it) },
        openMyDay = openMyDay,
        onMyDayOpened = onMyDayOpened,
    )
    question?.let {
        CaptureQuestionHost(it, if (captureDockOpen) CaptureQuestionSurface.Dock else CaptureQuestionSurface.List, snackbarHostState)
    }

    if (itemSheet != null) {
        ItemSheetHost(
            ui = itemSheet,
            onAction = { todayViewModel.sendIntent(TodayIntent.OnItemSheet(it)) },
            telegramSurface = AnalyticsEvents.Telegram.SURFACE_ITEM,
            onCheckedChange = { todayViewModel.sendIntent(TodayIntent.OnItemSheetTick(it)) },
            onAlarmChange = { todayViewModel.sendIntent(TodayIntent.OnItemSheetAlarm(it)) },
            project = itemSheetProject?.copy(clickLabel = stringResource(Res.string.inbox_open_project_action)),
            onProjectClick = { todayViewModel.sendIntent(TodayIntent.OnItemSheetOpenList) },
        )
    }

    // The morning summary is a notification: ask first, so an "on" switch is never a promise nobody keeps.
    val onEvening: (EveningIntent) -> Unit = { todayViewModel.sendIntent(TodayIntent.OnEvening(it)) }
    var waitingForSettings by rememberSaveable { mutableStateOf(false) }
    val permission = rememberNotificationPermissionController { result ->
        onEvening(if (result.granted) EveningIntent.SetSummary(true) else EveningIntent.SummaryPermissionDenied)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (waitingForSettings) {
            waitingForSettings = false
            val allowed = permission.nextAction() == NotificationPermissionAction.AlreadyEnabled
            onEvening(if (allowed) EveningIntent.SetSummary(true) else EveningIntent.SummaryPermissionDenied)
        }
    }
    EveningHost(
        state = evening,
        onIntent = onEvening,
        onSummaryToggle = { on ->
            if (!on) {
                onEvening(EveningIntent.SetSummary(false))
            } else if (permission.request() == NotificationPermissionAction.Settings) {
                waitingForSettings = true
            }
        },
    )
}
