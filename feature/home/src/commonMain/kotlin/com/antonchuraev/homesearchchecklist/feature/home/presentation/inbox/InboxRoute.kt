package com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.antonchuraev.homesearchchecklist.core.common.api.AttachmentOpener
import com.antonchuraev.homesearchchecklist.core.navigation.api.ShellLaunch
import com.antonchuraev.homesearchchecklist.feature.home.presentation.components.ProjectStartActions
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.CaptureDictationSurface
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.CaptureRequest
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.checklistDisplayName
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.rememberCaptureDictation
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomeHeaderHost
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.LocalHomePageShown
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.WhilePageShown
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.homePageStateOwner
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.NotificationPermissionAction
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.rememberNotificationPermissionController
import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.CaptureQuestionHost
import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.CaptureQuestionSurface
import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.rememberQuestionSlot
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/**
 * What the capture dock hands to the chat.
 *
 * @param text the draft, trimmed; empty = just open the chat with the keyboard.
 * @param checklistId the project picked in the dock, null for the system Inbox.
 * @param onAccepted call once the message is in the chat: only then the draft is cleared, so a refused
 *   turn never loses what the user typed.
 */
data class AskGistiRequest(
    val text: String,
    val checklistId: Long?,
    val projectName: String?,
    val onAccepted: () -> Unit,
)

/**
 * Route composable for the v2 Inbox tab.
 *
 * Public because App.kt (module `composeApp`) mounts it from `entry<AppNavRoute.Inbox>`; [InboxScreen]
 * stays a pure state-in / intents-out composable so it can be previewed and screenshot-tested without
 * Koin. This split matches `TodayRoute` / `TodayScreen`.
 *
 * The snackbar host is owned HERE rather than inside the screen so the side-effect collector and the
 * host share one instance — collecting in the screen would recreate the host on every state change
 * and drop in-flight messages.
 *
 * @param contentBottomPadding inset the v2 shell reserves for the part of its raised AI button that
 *   overhangs the bottom bar and is drawn over this screen. Defaults to 0.dp so any caller that is
 *   not the v2 shell (previews, tests) gets the plain layout.
 * @param swallowRootBack forwarded to [InboxScreen]. Defaults to true (today's behaviour: BACK at the
 *   v2 root is swallowed so it can never finish() the app). The host MUST pass false while this entry
 *   is not the top of the back stack — on Expanded the Inbox is a two-pane listPane that stays
 *   composed beside a pushed ChecklistDetail, and swallowing there kills the BACK that should dismiss
 *   the detail pane.
 * @param createDockOpen whether the capture dock is showing. Hoisted to the shell host rather than
 *   held here because the shell's own chrome — the raised AI button, and the "+" it still renders on
 *   the rail and the permanent drawer — is drawn ABOVE this screen and must hide while the dock is
 *   up; a flag private to this screen would leave that chrome floating over the dock it raised.
 * @param onCreateDockDismiss fired when the user dismisses the dock (BACK, scrim tap). The host
 *   clears [createDockOpen]; this screen never hides the dock on its own.
 * @param onAddTaskRowClick the plate's "+ Add task" or the first row of an empty page was tapped — the host
 *   must RAISE [createDockOpen] (and close any other bottom dock first, since two of them cannot
 *   share the bottom edge). Deliberately without a default, matching [createDockOpen] above: a host
 *   that forgets it renders a row that looks tappable and does nothing, which is exactly the dead
 *   affordance this arm already shipped once on the rail.
 *
 *   ⚠️ The host must NOT emit `nav_create_fab_tapped` in this callback — [InboxViewModel] already
 *   does, with `source = "pinned_bar"`. Emitting there as well double-counts the series.
 * @param homeSignal monotonic counter the shell increments every time the Inbox TAB is tapped. The
 *   pager page lives in the screen and survives the tab's pop-to-root, so without this signal the tab
 *   named "Inbox" reopens whatever project page was last swiped to. A counter rather than a Boolean:
 *   a repeated tap on the already-selected tab must still return home.
 */
@Composable
fun InboxRoute(
    contentBottomPadding: Dp = 0.dp,
    swallowRootBack: Boolean = true,
    // No defaults — see InboxScreen: a host that forgets to wire these gets a dead "+" button and a
    // silent compiler, which is how the rail shipped one.
    createDockOpen: Boolean,
    onCreateDockDismiss: () -> Unit,
    onAddTaskRowClick: () -> Unit,
    homeSignal: Int = 0,
    /**
     * Checklist the pager should open on, hoisted to the SHELL because nothing inside this entry
     * outlives it.
     *
     * Opening a checklist pushes the detail route over this entry, and on the way back both the
     * composition and the ViewModel are gone — measured on an emulator, not assumed: seeding the
     * pager from the ViewModel's own `selectedPage` left it on the Inbox all the same, because that
     * ViewModel had been rebuilt. The shell composable is the nearest scope that survives, so the
     * anchor lives there.
     *
     * A checklist ID rather than a page index: a new checklist is inserted at position 0, so an index
     * silently points at a different list after any create.
     */
    anchorChecklistId: Long? = null,
    onAnchorChecklistChanged: (Long?) -> Unit = {},
    /** The Home tab's shared header; null = this screen draws its own (see [InboxScreen]). */
    sharedHeader: HomeHeaderHost? = null,
    /**
     * The Home-desk add flow running now ("+ Add for today / tomorrow"): the dock's draft arrives with
     * that day's chip on, on every start of the flow. Null = no desk flow; a seed the user did not
     * touch is taken back then.
     */
    captureRequest: CaptureRequest? = null,
    /** Text left on another screen for this dock; the host drops it after [onHandedDraftShown]. */
    handedDraft: ShellLaunch.OpenCapture? = null,
    onHandedDraftShown: (ShellLaunch.OpenCapture) -> Unit = {},
    /** The host's faster ways to fill an empty project page; null (or a null action) = not drawn. */
    projectStart: ProjectStartActions? = null,
    /**
     * "Ask Gisti" in the capture dock: the host closes the dock and opens the chat with the request.
     * No default, for the same reason as [createDockOpen].
     */
    onAskGisti: (AskGistiRequest) -> Unit,
    /** Opens the "add a widget" flow from the "Notifications are off" card; null = no such button. */
    onAddWidget: (() -> Unit)? = null,
    viewModel: InboxViewModel = koinViewModel(),
    /** Analytics `source` of the credits chip on the tab row; null draws no chip. */
    creditsSource: String? = null,
) {
    val state by viewModel.screenState.collectAsStateWithLifecycle(homePageStateOwner())
    // A state, not an event: re-sending the same request is a no-op in the ViewModel, so a remount of
    // this route while the flow is open does not overwrite a date the user changed in the dock — but
    // each new flow start carries a new id, so a repeat "+ Add for today" seeds again.
    LaunchedEffect(viewModel, captureRequest) {
        viewModel.sendIntent(InboxIntent.OnCaptureRequestChanged(captureRequest))
    }
    val handOver = handedDraft?.let { InboxIntent.OnDraftHandedOver(it.text, it.due) }
    LaunchedEffect(viewModel, handOver) {
        if (handOver != null) viewModel.sendIntent(handOver)
    }
    val snackbarHostState = remember { SnackbarHostState() }

    val attachmentOpener: AttachmentOpener = koinInject()

    // Notifications state is re-read on every resume (back from settings / the system dialog).
    // Sent to the ViewModel directly, NOT through InboxScreen's onIntent: that channel carries user
    // actions, and a host treats any non-OnPageSelected intent as one (InboxAddTaskRowTest pins it).
    val notificationPermission = rememberNotificationPermissionController { }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.sendIntent(
            InboxIntent.OnNotificationsStatusCheck(
                settingsRequired = notificationPermission.nextAction() == NotificationPermissionAction.Settings,
            ),
        )
    }

    WhilePageShown {
        LaunchedEffect(viewModel) {
            viewModel.sideEffect.collect { effect ->
                when (effect) {
                    // The text is already resolved from Compose Resources by the ViewModel — the screen
                    // never maps a key, so a message can never silently fall through to a raw literal.
                    is InboxSideEffect.ShowMessage -> {
                        val answer = snackbarHostState.showSnackbar(
                            message = effect.text,
                            actionLabel = effect.actionLabel,
                            duration = if (effect.actionLabel == null) SnackbarDuration.Short else SnackbarDuration.Long,
                        )
                        if (answer == SnackbarResult.ActionPerformed) effect.undo?.let(viewModel::sendIntent)
                    }
                    // Handing a file to the platform viewer is an ACTION, so it is done once, here, on
                    // arrival — not held in state and re-fired on every recomposition.
                    is InboxSideEffect.ShowMoved -> {
                        // With an action the default duration is Indefinite.
                        val answer = snackbarHostState.showSnackbar(effect.text, effect.actionLabel, duration = SnackbarDuration.Long)
                        if (answer == SnackbarResult.ActionPerformed) viewModel.sendIntent(InboxIntent.OnCarryOverUndo(effect.moves))
                    }
                    is InboxSideEffect.OpenAttachmentExternally ->
                        attachmentOpener.openExternally(effect.path, effect.mimeType)
                }
            }
        }
    }

    // The add-task row's intent is BROADCAST, not routed: the ViewModel gets it for the analytics,
    // the host gets it to raise the dock it owns. Same shape as CalendarRoute's
    // OnCreateChecklistClick, and the reason it is not simply a screen parameter is that the screen
    // would then have two ways to report a tap and a future action could pick the wrong one.
    //
    // Remembered rather than allocated inline: `onIntent` used to be the method reference
    // `viewModel::sendIntent`, which is a stable instance, and replacing it with a fresh lambda every
    // composition would hand the screen a new value each time — i.e. re-invalidate the whole tab on
    // any recomposition of this route, for a callback that never changes.
    val askGisti by rememberUpdatedState(onAskGisti)
    val onIntent = remember(viewModel, onAddTaskRowClick) {
        { intent: InboxIntent ->
            if (intent is InboxIntent.OnAskGistiClick) {
                (viewModel.screenState.value as? InboxScreenState.Content)?.let { content ->
                    val text = content.draft.text.trim()
                    val project = content.capturePage?.takeUnless { it.isInbox }
                    askGisti(
                        AskGistiRequest(
                            text = text,
                            checklistId = project?.checklistId,
                            projectName = project?.title,
                            onAccepted = { viewModel.sendIntent(InboxIntent.OnDraftHandedToChat(text)) },
                        ),
                    )
                }
            }
            if (intent is InboxIntent.OnAddTaskRowClick || intent is InboxIntent.OnExampleClick) onAddTaskRowClick()
            viewModel.sendIntent(intent)
        }
    }

    // TODO(ux-overhaul step 8): pass `onPlanDayClick = { navigator.navigateToDailyReview() }` once
    //  DailyReviewScreen and its route exist. Left UNPASSED rather than wired to a no-op on purpose:
    //  InboxScreen does not compose the plan-your-day nudge at all while the callback is null, so
    //  today the affordance is simply absent instead of being a button that swallows its own tap.
    val dockOpen = createDockOpen && LocalHomePageShown.current
    val content = state as? InboxScreenState.Content
    val handedDraftShown = handOver != null && dockOpen && content?.handedOver == handOver
    LaunchedEffect(handedDraftShown) {
        if (handedDraftShown && handedDraft != null) {
            onHandedDraftShown(handedDraft)
            viewModel.sendIntent(InboxIntent.OnHandedDraftShown)
        }
    }
    val capturePage = content?.capturePage
    val voice = rememberCaptureDictation(
        surface = CaptureDictationSurface.INBOX,
        open = dockOpen && content != null,
        listId = capturePage?.checklistId,
        listName = checklistDisplayName(capturePage?.title.orEmpty(), capturePage?.isInbox == true),
        draft = content?.draft?.text.orEmpty(),
        onText = { viewModel.sendIntent(InboxIntent.OnQuickAddTextChanged(it)) },
        snackbars = snackbarHostState,
    )
    InboxScreen(
        state = state,
        contentBottomPadding = contentBottomPadding,
        onIntent = onIntent,
        snackbarHostState = snackbarHostState,
        swallowRootBack = swallowRootBack,
        // The dock takes focus and the keyboard; a hidden list must not raise it.
        createDockOpen = dockOpen,
        onCreateDockDismiss = onCreateDockDismiss,
        homeSignal = homeSignal,
        anchorChecklistId = anchorChecklistId,
        onAnchorChecklistChanged = onAnchorChecklistChanged,
        sharedHeader = sharedHeader,
        projectStart = projectStart,
        onAddWidget = onAddWidget,
        captureVoice = voice,
        creditsSource = creditsSource,
        question = rememberQuestionSlot(viewModel.captureQuestion),
    )
    viewModel.captureQuestion?.let { holder ->
        WhilePageShown {
            val surface = if (dockOpen) CaptureQuestionSurface.Dock else CaptureQuestionSurface.List
            CaptureQuestionHost(holder, surface, snackbarHostState, offersPlan = true)
        }
    }
}
