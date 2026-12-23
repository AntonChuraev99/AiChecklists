package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.desk_msg_save_failed
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.antonchuraev.homesearchchecklist.desingsystem.components.PlatformBackHandler
import com.antonchuraev.homesearchchecklist.desingsystem.containers.AdaptiveContentMaxWidth
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.CaptureDay
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.CaptureRequest
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskMaxContentWidth
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskPagePadding
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.HomeHeader
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.HomeHeaderHeight
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.HomeViewMotion
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.homeHeaderWidth
import com.antonchuraev.homesearchchecklist.feature.paywall.presentation.components.CreditsChipSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.koin.compose.koinInject

/**
 * The v2 first tab: the Inbox list or the Home desk, by [HomeViewHolder] (FEATURE_SPEC §6).
 *
 * The host keeps mounting its own `InboxRoute` through [inbox] (it owns the dock state and the shell
 * callbacks the Inbox needs); this composable decides which of the two shows and draws the one header
 * with the switch above both ([HomeHeader], DESIGN_SPEC home-header-2026-12-23).
 *
 * @param onAddItem the desk asked for an input ("+ Add for today", "Set one"): the list is already
 *   switched to its transient view when this runs; the host raises its capture dock. The day the
 *   item is FOR reaches the Inbox through [inbox]'s `captureRequest`, not through this callback.
 * @param captureDockOpen the host's capture-dock flag. A desk add flow lives on the transient list
 *   only while this dock is up: when it closes, the desk comes back (owner report 2026-12-10).
 * @param inbox the host's Inbox. `sharedHeader` is the header drawn here, which the Inbox fills in and
 *   leaves room for (null = the Inbox draws its own, without the switch: the desk is unsupported here,
 *   or the list is the transient "N more today" view); `transientList`
 *   is true while that transient view shows — the host must NOT swallow BACK then, so it returns to
 *   the desk; `captureRequest` is the desk add flow running now (its day + a per-start id; null =
 *   none) — the host passes it to `InboxRoute(captureRequest = …)` so the dock arrives with that
 *   day's chip on, on EVERY start of the flow ([HomeViewHolder.captureRequest]).
 */
@Composable
fun HomeTabRoute(
    inbox: @Composable (sharedHeader: HomeHeaderHost?, transientList: Boolean, captureRequest: CaptureRequest?) -> Unit,
    onAddItem: (DeskHeroDay?) -> Unit,
    captureDockOpen: Boolean,
    onOpenProjects: () -> Unit,
    holder: HomeViewHolder = koinInject(),
) {
    val viewState = holder.view.collectAsStateWithLifecycle()
    val view by viewState
    val transient by holder.transientList.collectAsStateWithLifecycle()
    val captureRequest by holder.captureRequest.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val latestCaptureDockOpen by rememberUpdatedState(captureDockOpen)
    LaunchedEffect(holder) { holder.ensureLoaded() }
    // Every dock transition reaches the holder; it ends a desk add flow's borrowed list on close.
    LaunchedEffect(holder, captureDockOpen) { holder.onCaptureDockChanged(captureDockOpen) }

    val pick = remember(holder) { HomeViewPick(holder) }
    val shownView = pick.picked ?: view ?: HomeView.Inbox
    val header = remember { HomeHeaderHost() }
    val onSelect: (HomeView) -> Unit = select@{ target ->
        // A tap on the header while it fades out under the borrowed list: Back owns that view.
        if (transient || target == shownView) return@select
        if (target == HomeView.Desk) header.deskToTop = true
        scope.launch {
            // Not before the collected view has caught up, or the old one would show for a frame.
            val saved = pick.pick(target) { snapshotFlow { viewState.value }.first { it == holder.view.value } }
            if (!saved) snackbarHostState.showSnackbar(getString(Res.string.desk_msg_save_failed))
        }
    }

    Box(Modifier.fillMaxSize()) {
        HomePaneSwitcher(
            pane = HomePane(
                desk = holder.deskSupported && shownView == HomeView.Desk && !transient,
                transient = transient,
                resolved = view != null,
            ),
            desk = {
                DeskRoute(
                    // The capture dock lives in the Inbox screen: show the list (transient, BACK returns
                    // to the desk, closing the dock returns to the desk), then let the host raise its dock.
                    onAddItem = { day ->
                        holder.openTransientCapture(dockAlreadyOpen = latestCaptureDockOpen, day = day?.toCaptureDay()) {
                            onAddItem(day)
                        }
                    },
                    onOpenProjects = onOpenProjects,
                    header = header,
                )
            },
            list = { shown ->
                // "N more today" → BACK returns to the desk, never leaves the app. Live flag, not the
                // pane's: a transient list fading out must not hold BACK any more.
                PlatformBackHandler(enabled = transient) { holder.closeTransientList() }
                // The pane's own flag: the list fading out keeps the header it had.
                inbox(header.takeIf { holder.deskSupported && !shown.transient }, shown.transient, captureRequest)
            },
            header = if (holder.deskSupported) {
                { pane, motion ->
                    HomeSharedHeader(
                        host = header,
                        selected = if (pane.desk || pane.transient) HomeView.Desk else HomeView.Inbox,
                        motion = motion,
                        onSelect = onSelect,
                    )
                }
            } else {
                null
            },
            // An overlay inside a page — the list's capture dock with its dim, the desk's tile menu —
            // covers the header too.
            pageCoversHeader = { pane -> if (pane.desk) header.desk?.local?.menuTileId != null else captureDockOpen },
            modifier = Modifier.fillMaxSize(),
        )
        SnackbarHost(snackbarHostState, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
    }
}

/**
 * The view just tapped, shown while its write is still on the way: the switch answers the finger, not the
 * disk. A write that fails drops it, and the same motion carries the header back. Of several quick taps
 * only the last one's end counts.
 */
@Stable
internal class HomeViewPick(private val holder: HomeViewHolder) {
    /** Non-null = show this instead of the stored view. */
    var picked: HomeView? by mutableStateOf(null)
        private set
    private var last = 0

    /** @param awaitStored returns once the caller sees the newly stored view. */
    suspend fun pick(target: HomeView, awaitStored: suspend () -> Unit = {}): Boolean {
        picked = target
        val own = ++last
        // The entry names the header the tap was on: the view being left.
        val entry = if (target == HomeView.Desk) HomeViewSwitchEntry.InboxHeader else HomeViewSwitchEntry.DeskHeader
        val saved = holder.switchTo(target, entry)
        if (saved) awaitStored()
        if (own == last) picked = null
        return saved
    }
}

/**
 * The header above both pages: fixed over the list, scrolled away with the tiles over the desk. Edit Home
 * replaces it with its own pinned bar.
 */
@Composable
internal fun HomeSharedHeader(
    host: HomeHeaderHost,
    selected: HomeView,
    motion: HomeViewMotion,
    onSelect: (HomeView) -> Unit,
    creditsSource: String? = if (selected == HomeView.Desk) CreditsChipSource.V2_DESK else CreditsChipSource.V2_INBOX,
) {
    if (selected == HomeView.Desk && host.desk?.editing == true) return
    Box(Modifier.statusBarsPadding().fillMaxWidth().height(HomeHeaderHeight).clipToBounds()) {
        HomeHeader(
            selected = selected,
            list = host.list,
            desk = host.desk,
            motion = motion,
            creditsSource = creditsSource,
            onSelect = onSelect,
            onListDateFits = { host.listDateMoved = !it },
            modifier = Modifier
                .graphicsLayer {
                    val scrolled = (host.desk?.scroll?.value ?: 0).toFloat().coerceAtMost(size.height)
                    translationY = -scrolled * motion.clampedProgress
                    // The borrowed list brings its own header: the two crossfade with their pages.
                    alpha = 1f - motion.borrowed
                }
                .homeHeaderWidth(motion, list = AdaptiveContentMaxWidth, desk = DeskMaxContentWidth + DeskPagePadding * 2),
        )
    }
}

/**
 * What the Home tab shows. [desk] picks the page; the rest only chooses how the change animates.
 *
 * @param transient the list is the desk's borrowed "N more today" / add-flow view, not a mode the
 *   user picked.
 * @param resolved the stored view is known. Before that the list stands in; the resolution itself is
 *   not a user action and must not animate.
 */
internal data class HomePane(val desk: Boolean, val transient: Boolean, val resolved: Boolean)

/**
 * The Home tab's list ⇄ desk swap. Both pages, the header above them and the switch inside it are drawn
 * from ONE [HomeViewMotion], so they cannot drift apart.
 *
 * - **Mode switch** (the header's switch): the pages crossfade with a short horizontal shift — the desk
 *   sits at the end side, mirrored in RTL.
 * - **Transient list** (desk "+ Add for today" / "N more today", and back): crossfade only. It is not a
 *   mode change, and the capture dock rises at the same moment — two motions on one tap.
 * - **First resolution** of the stored view: instant. Reduced motion: a short fade in place.
 *
 * The desk is wrapped in a [rememberSaveableStateHolder] entry: it leaves composition when the list
 * settles, and without the holder its scroll position went with it (QA 2026-12-10 frame 40). A page is
 * dropped only when the motion rests on the other one, so a switch turned back mid-way reuses the page
 * already there and the desk is never composed twice under one key.
 *
 * @param header drawn above the pages; null = the pages draw their own.
 * @param pageCoversHeader an overlay is open inside the page on screen: the header goes under the page.
 *   The pages are see-through for that; the ground is painted here.
 */
@Composable
internal fun HomePaneSwitcher(
    pane: HomePane,
    desk: @Composable () -> Unit,
    list: @Composable (shown: HomePane) -> Unit,
    modifier: Modifier = Modifier,
    motion: HomeViewMotion = remember { HomeViewMotion(pane) },
    header: (@Composable (pane: HomePane, motion: HomeViewMotion) -> Unit)? = null,
    pageCoversHeader: (HomePane) -> Boolean = { false },
) {
    val saveableState = rememberSaveableStateHolder()
    val reducedMotion = LocalReducedMotion.current
    val shift = PageShift * (if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1)
    val scope = rememberCoroutineScope()
    LaunchedEffect(pane) { motion.go(pane, reducedMotion, scope) }

    // The list fading out keeps being the list it was (borrowed or not).
    var lastList by remember { mutableStateOf(pane) }
    if (!pane.desk && lastList != pane) lastList = pane
    val resting = motion.restingDesk
    val showDesk = pane.desk || resting != false
    val showList = !pane.desk || resting != true
    val covers = pageCoversHeader(pane)
    // The page being opened is on top: the one leaving must not take its touches.
    fun Modifier.page(opened: Boolean) = fillMaxSize().zIndex(if (!opened) 0f else if (covers) COVERING_PAGE else OPENED_PAGE)

    Box(modifier.background(AppSurface.ground())) {
        if (showList) {
            Box(
                Modifier.page(opened = !pane.desk).graphicsLayer {
                    alpha = motion.listAlpha()
                    translationX = motion.listShift() * shift.toPx()
                },
            ) { list(lastList) }
        }
        if (showDesk) {
            Box(
                Modifier.page(opened = pane.desk).graphicsLayer {
                    alpha = motion.deskAlpha()
                    translationX = motion.deskShift() * shift.toPx()
                },
            ) { saveableState.SaveableStateProvider(DESK_STATE_KEY) { desk() } }
        }
        // Under the borrowed list there is no shared header once the desk has faded out.
        if (header != null && (!pane.transient || showDesk)) {
            Box(Modifier.fillMaxWidth().zIndex(HEADER)) { header(pane, motion) }
        }
    }
}

private fun DeskHeroDay.toCaptureDay(): CaptureDay = when (this) {
    DeskHeroDay.Today -> CaptureDay.Today
    DeskHeroDay.Tomorrow -> CaptureDay.Tomorrow
}

private const val DESK_STATE_KEY = "home_desk"

/** The shift is a hint of direction, not a page turn. */
private val PageShift: Dp = 36.dp

private const val OPENED_PAGE = 1f
private const val HEADER = 2f
private const val COVERING_PAGE = 3f
