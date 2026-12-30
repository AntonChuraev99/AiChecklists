package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.desk_msg_save_failed
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.desingsystem.components.PlatformBackHandler
import com.antonchuraev.homesearchchecklist.desingsystem.containers.AdaptiveContentMaxWidth
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.CaptureDay
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.CaptureRequest
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskMaxContentWidth
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskPagePadding
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.HomeHeader
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.HomeHeaderHeight
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.HomeViewMotion
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.homeHeaderWidth
import com.antonchuraev.homesearchchecklist.feature.home.presentation.hints.HomeHintEffect
import com.antonchuraev.homesearchchecklist.feature.home.presentation.hints.HomeHintNod
import com.antonchuraev.homesearchchecklist.feature.home.presentation.hints.HomeHintTab
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.koin.compose.koinInject
import kotlin.math.abs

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
 *   or the list is the transient "N more today" view); `backReturnsToDesk`
 *   is true while that transient view shows, or the list was opened from the desk's line — the host must
 *   NOT swallow BACK then, so it returns to the desk; `captureRequest` is the desk add flow running now (its day + a per-start id; null =
 *   none) — the host passes it to `InboxRoute(captureRequest = …)` so the dock arrives with that
 *   day's chip on, on EVERY start of the flow ([HomeViewHolder.captureRequest]).
 * @param covered something of the host's own is over Home: the chat, a call, a sheet. No hint appears then, and
 *   one on screen goes. Read outside composition.
 * @param appSnackbar the host's snackbar, which may show over Home.
 * @param onTop the Home tab is the top of the back stack. A screen pushed beside it (tablets) takes BACK first.
 */
@Composable
fun HomeTabRoute(
    inbox: @Composable (sharedHeader: HomeHeaderHost?, backReturnsToDesk: Boolean, captureRequest: CaptureRequest?) -> Unit,
    onAddItem: (DeskHeroDay?) -> Unit,
    captureDockOpen: Boolean,
    onOpenProjects: () -> Unit,
    onOpenChat: () -> Unit,
    covered: () -> Boolean = { false },
    appSnackbar: SnackbarHostState? = null,
    holder: HomeViewHolder = koinInject(),
    onTop: Boolean = true,
    /** Analytics `source` of the credits chip in the widgets view; the list view's is the host's own. */
    deskCreditsSource: String? = null,
) {
    val viewState = holder.view.collectAsStateWithLifecycle()
    val view by viewState
    val transient by holder.transientList.collectAsStateWithLifecycle()
    val captureRequest by holder.captureRequest.collectAsStateWithLifecycle()
    val backToDesk by holder.backReturnsToDesk.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val latestCaptureDockOpen by rememberUpdatedState(captureDockOpen)
    LaunchedEffect(holder) { holder.ensureLoaded() }
    // Every dock transition reaches the holder; it ends a desk add flow's borrowed list on close.
    LaunchedEffect(holder, captureDockOpen) { holder.onCaptureDockChanged(captureDockOpen) }

    val pick = remember(holder) { HomeViewPick(holder) }
    val shownView = pick.picked ?: view ?: HomeView.Inbox
    val page = if (view == null) null else if (transient) HomeView.Inbox else shownView
    LaunchedEffect(holder, page) { page?.let(holder::onPageOpened) }
    val header = remember { HomeHeaderHost() }
    SideEffect { header.snackbars = listOfNotNull(snackbarHostState, appSnackbar) }
    val withData = if (holder.deskSupported) rememberPagesWithData() else emptySet()
    fun select(target: HomeView, entry: HomeViewSwitchEntry) {
        // A tap on the header while it fades out under the borrowed list: Back owns that view.
        if (transient || target == shownView) return
        if (target == HomeView.Desk) header.deskToTop = true
        scope.launch {
            // Not before the collected view has caught up, or the old one would show for a frame.
            val saved = pick.pick(target, entry) { snapshotFlow { viewState.value }.first { it == holder.view.value } }
            if (!saved) snackbarHostState.showSnackbar(getString(Res.string.desk_msg_save_failed))
        }
    }

    if (holder.deskSupported) {
        SideEffect { header.openList = { select(HomeView.Inbox, HomeViewSwitchEntry.DeskLine) } }
        HomeHintTab(
            header = header,
            view = page,
            engaged = { transient || latestCaptureDockOpen || covered() },
            onEffect = { effect ->
                when (effect) {
                    is HomeHintEffect.SwitchTo -> select(effect.view, HomeViewSwitchEntry.Hint)
                    // The hints about tiles show on the desk only, so it is there.
                    HomeHintEffect.OpenGallery ->
                        header.desk?.let { it.local = it.local.copy(galleryOpen = true, galleryKind = null, menuTileId = null) }
                    HomeHintEffect.OpenChat -> onOpenChat()
                    HomeHintEffect.ExportToday -> header.desk?.onIntent?.invoke(DeskIntent.ExportToday)
                }
            },
        )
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
                    creditsSource = deskCreditsSource,
                )
            },
            list = { shown ->
                // "N more today" → BACK returns to the desk, never leaves the app. Live flag, not the
                // pane's: a transient list fading out must not hold BACK any more.
                // The list opened by the desk's line goes back to the desk too, but only while Home is on top.
                val fromDesk = backToDesk && onTop && shownView == HomeView.Inbox
                PlatformBackHandler(enabled = transient || fromDesk) {
                    if (transient) holder.closeTransientList() else select(HomeView.Desk, HomeViewSwitchEntry.Back)
                }
                // The pane's own flag: the list fading out keeps the header it had.
                inbox(header.takeIf { holder.deskSupported && !shown.transient }, shown.transient || backToDesk, captureRequest)
            },
            header = if (holder.deskSupported) {
                { pane, motion ->
                    HomeSharedHeader(
                        host = header,
                        selected = if (pane.desk || pane.transient) HomeView.Desk else HomeView.Inbox,
                        motion = motion,
                        // The entry names the header the tap was on: the view being left.
                        onSelect = { select(it, if (it == HomeView.Desk) HomeViewSwitchEntry.InboxHeader else HomeViewSwitchEntry.DeskHeader) },
                    )
                }
            } else {
                null
            },
            // An overlay inside a page — the list's capture dock with its dim, the desk's tile menu —
            // covers the header too.
            pageCoversHeader = { pane -> if (pane.desk) header.desk?.local?.menuTileId != null else captureDockOpen },
            buildAhead = holder.buildsAhead(shown = page, withData = withData),
            pageReady = { pane -> if (pane.desk) header.desk?.content != null else header.list?.ready == true },
            // Sheets are windows of their own: a touch on them never gets here.
            canSwipeToList = { !transient && header.desk?.busy != true },
            onSwipeToList = { select(HomeView.Inbox, HomeViewSwitchEntry.DeskSwipe) },
            modifier = Modifier.fillMaxSize(),
        )
        SnackbarHost(snackbarHostState, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
    }
}

/** [homePagesWithData] of the app's own storage. Android only: elsewhere there is no desk to build. */
@Composable
private fun rememberPagesWithData(): Set<HomeView> {
    val desk: DeskRepository = koinInject()
    val lists: ChecklistRepository = koinInject()
    val logger: AppLogger = koinInject()
    val pages = remember(desk, lists, logger) {
        homePagesWithData(desk.observeLayout().map { it.seeded }, lists.observeInbox().map { it != null }, logger)
    }
    return pages.collectAsStateWithLifecycle(emptySet()).value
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
    suspend fun pick(
        target: HomeView,
        entry: HomeViewSwitchEntry = if (target == HomeView.Desk) HomeViewSwitchEntry.InboxHeader else HomeViewSwitchEntry.DeskHeader,
        awaitStored: suspend () -> Unit = {},
    ): Boolean {
        picked = target
        val own = ++last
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
) {
    HomeHintNod(host, motion)
    if (selected == HomeView.Desk && host.desk?.editing == true) return
    Box(Modifier.statusBarsPadding().fillMaxWidth().height(HomeHeaderHeight).clipToBounds()) {
        HomeHeader(
            selected = selected,
            list = host.list,
            desk = host.desk,
            motion = motion,
            onSelect = onSelect,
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
 * A page that was shown stays composed, hidden by [HomePageHost], so only the first
 * switch could build one. That one is built ahead of the tap too ([buildAhead]), once the page on screen has
 * shown its data ([pageReady]) and the tab has then been quiet for a moment. Building a page inside the
 * frame of the tap is what made the switch stutter (owner, Pixel 9, 2026-12-23). A page therefore learns
 * that it is seen, or left, from its lifecycle and [WhilePageShown], never from being composed.
 *
 * On the desk a clearly horizontal swipe, either way, pulls the list back ([detectSwipeToList]).
 *
 * @param header drawn above the pages; null = the pages draw their own.
 * @param pageCoversHeader an overlay is open inside the page on screen: the header goes under the page.
 *   The pages are see-through for that; the ground is painted here.
 * @param buildAhead the other page has its data, or was opened before. Without data it must not be built: its
 *   ViewModel then writes on creation (the desk's default layout, the system Inbox).
 * @param pageReady the page on screen shows its data, not a loading state. Read outside composition.
 * @param canSwipeToList asked during a touch on the desk, not in composition.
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
    buildAhead: Boolean = false,
    pageReady: (HomePane) -> Boolean = { true },
    canSwipeToList: () -> Boolean = { false },
    onSwipeToList: () -> Unit = {},
) {
    val reducedMotion = LocalReducedMotion.current
    val shift = PageShift * (if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1)
    val scope = rememberCoroutineScope()
    LaunchedEffect(pane) { motion.go(pane, reducedMotion, scope) }

    var lastTouch by remember { mutableIntStateOf(0) }
    var warm by remember { mutableStateOf(false) }
    val latestPane by rememberUpdatedState(pane)
    val latestReady by rememberUpdatedState(pageReady)
    if (buildAhead && pane.resolved && !warm) {
        LaunchedEffect(Unit) {
            snapshotFlow { latestReady(latestPane) }.first { it }
            // The data is known before it is drawn: the first frame composes and draws it.
            repeat(2) { withFrameNanos { } }
            do {
                val seen = lastTouch
                delay(WARM_UP_QUIET_MILLIS)
            } while (seen != lastTouch || motion.restingDesk == null)
            warm = true
        }
    }

    val resting = motion.restingDesk
    val showDesk = pane.desk || resting != false
    val showList = !pane.desk || resting != true
    val pages = remember { KeptPages() }
    pages.update(pane, resting, showDesk || warm, showList || warm)
    // The list fading out keeps being the list it was (borrowed or not); once hidden it is the plain one again.
    var lastList by remember { mutableStateOf(pane) }
    val nextList = if (!pane.desk) pane else if (!showList) pane.copy(desk = false, transient = false) else lastList
    if (lastList != nextList) lastList = nextList
    val covers = pageCoversHeader(pane)
    // The page being opened is on top: the one leaving must not take its touches.
    fun Modifier.page(opened: Boolean) = fillMaxSize().zIndex(if (!opened) 0f else if (covers) COVERING_PAGE else OPENED_PAGE)

    val direction = LocalLayoutDirection.current
    val gestureInsets = WindowInsets.systemGestures
    val onDesk by rememberUpdatedState(pane.desk && pane.resolved)
    val latestCanSwipe by rememberUpdatedState(canSwipeToList)
    val latestOnSwipe by rememberUpdatedState(onSwipeToList)
    val swipe = Modifier.pointerInput(motion, reducedMotion, direction, gestureInsets) {
        // The pages shift towards the end side; the finger is measured the same way.
        val end = if (direction == LayoutDirection.Rtl) -1f else 1f
        val distance = SwipeDistance.toPx()
        detectSwipeToList(
            edge = { left -> if (left) gestureInsets.getLeft(this, direction) else gestureInsets.getRight(this, direction) },
            canSwipe = { onDesk && motion.borrowed == 0f && latestCanSwipe() },
            alreadyMoved = { if (reducedMotion) 0f else motion.pulled * end * distance },
            onMove = { dx -> if (!reducedMotion) motion.dragTo(dx * end / distance, scope) },
            onRelease = { dx, velocity ->
                val fling = if (abs(velocity) >= SwipeFling.toPx()) velocity else 0f
                val away = if (fling != 0f) fling * dx > 0f else abs(dx) >= distance / 2
                val toList = away && onDesk && latestCanSwipe()
                if (!reducedMotion) motion.release(toList, velocity * end / distance, scope)
                if (toList) latestOnSwipe()
            },
        )
    }

    Box(
        modifier
            .background(AppSurface.ground())
            .pointerInput(Unit) {
                awaitPointerEventScope { while (true) { awaitPointerEvent(PointerEventPass.Initial); lastTouch++ } }
            }
            .then(swipe),
    ) {
        if (pages.list) {
            HomePageHost(
                visible = showList,
                shown = pages.listShown,
                modifier = Modifier.page(opened = !pane.desk).graphicsLayer {
                    alpha = motion.listAlpha()
                    translationX = motion.listShift() * shift.toPx()
                },
            ) { list(lastList) }
        }
        if (pages.desk) {
            HomePageHost(
                visible = showDesk,
                shown = pages.deskShown,
                modifier = Modifier.page(opened = pane.desk).graphicsLayer {
                    alpha = motion.deskAlpha()
                    translationX = motion.deskShift() * shift.toPx()
                },
            ) { desk() }
        }
        // Under the borrowed list there is no shared header once the desk has faded out.
        if (header != null && (!pane.transient || showDesk)) {
            Box(Modifier.fillMaxWidth().zIndex(HEADER)) { header(pane, motion) }
        }
    }
}

/** Which pages are composed and which one the user is on. Written and read in [HomePaneSwitcher]'s composition only. */
private class KeptPages {
    var desk = false
        private set
    var list = false
        private set
    var deskShown = false
        private set
    var listShown = false
        private set

    fun update(pane: HomePane, resting: Boolean?, needDesk: Boolean, needList: Boolean) {
        desk = desk || needDesk
        list = list || needList
        // Until the motion rests on the other page: a switch turned back mid-way is not a second visit.
        deskShown = pane.desk || (deskShown && resting != false)
        listShown = !pane.desk || (listShown && resting != true)
    }
}

private fun DeskHeroDay.toCaptureDay(): CaptureDay = when (this) {
    DeskHeroDay.Today -> CaptureDay.Today
    DeskHeroDay.Tomorrow -> CaptureDay.Tomorrow
}

/** The shift is a hint of direction, not a page turn. */
private val PageShift: Dp = 36.dp

/** The finger's way from the desk to the list; half of it is enough. */
private val SwipeDistance: Dp = 160.dp

/** Per second: a flick this fast decides by its direction alone. */
private val SwipeFling: Dp = 500.dp

/** No touch and no motion for this long: the other page may be built without anyone noticing. */
private const val WARM_UP_QUIET_MILLIS = 700L

private const val OPENED_PAGE = 1f
private const val HEADER = 2f
private const val COVERING_PAGE = 3f
