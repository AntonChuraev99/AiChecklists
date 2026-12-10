package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.desk_msg_save_failed
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.antonchuraev.homesearchchecklist.desingsystem.components.PlatformBackHandler
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppMotion
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.CaptureDay
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.CaptureRequest
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.LocalHomeViewToggleEnteringFrom
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.koin.compose.koinInject

/**
 * The v2 first tab: the Inbox list or the Home desk, by [HomeViewHolder] (FEATURE_SPEC §6).
 *
 * The host keeps mounting its own `InboxRoute` through [inbox] (it owns the dock state and the shell
 * callbacks the Inbox needs); this composable only decides which of the two shows and wires the
 * switch.
 *
 * @param onAddItem the desk asked for an input ("+ Add for today", "Set one"): the list is already
 *   switched to its transient view when this runs; the host raises its capture dock. The day the
 *   item is FOR reaches the Inbox through [inbox]'s `captureRequest`, not through this callback.
 * @param captureDockOpen the host's capture-dock flag. A desk add flow lives on the transient list
 *   only while this dock is up: when it closes, the desk comes back (owner report 2026-12-10).
 * @param inbox the host's Inbox. `onShowDesk` is the header segment's callback (null = no segment:
 *   the desk is unsupported here, or the list is the transient "N more today" view); `transientList`
 *   is true while that transient view shows — the host must NOT swallow BACK then, so it returns to
 *   the desk; `captureRequest` is the desk add flow running now (its day + a per-start id; null =
 *   none) — the host passes it to `InboxRoute(captureRequest = …)` so the dock arrives with that
 *   day's chip on, on EVERY start of the flow ([HomeViewHolder.captureRequest]).
 */
@Composable
fun HomeTabRoute(
    inbox: @Composable (onShowDesk: (() -> Unit)?, transientList: Boolean, captureRequest: CaptureRequest?) -> Unit,
    onAddItem: (DeskHeroDay?) -> Unit,
    captureDockOpen: Boolean,
    onOpenProjects: () -> Unit,
    holder: HomeViewHolder = koinInject(),
) {
    val view by holder.view.collectAsStateWithLifecycle()
    val transient by holder.transientList.collectAsStateWithLifecycle()
    val captureRequest by holder.captureRequest.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val latestCaptureDockOpen by rememberUpdatedState(captureDockOpen)
    LaunchedEffect(holder) { holder.ensureLoaded() }
    // Every dock transition reaches the holder; it ends a desk add flow's borrowed list on close.
    LaunchedEffect(holder, captureDockOpen) { holder.onCaptureDockChanged(captureDockOpen) }

    Box(Modifier.fillMaxSize()) {
        HomePaneSwitcher(
            pane = HomePane(
                desk = holder.deskSupported && view == HomeView.Desk && !transient,
                transient = transient,
                resolved = view != null,
            ),
            desk = {
                DeskRoute(
                    // The capture dock lives in the Inbox screen: show the list (transient, BACK returns
                    // to the desk, closing the dock returns to the desk), then let the host raise its dock.
                    onAddItem = { day ->
                        holder.openTransientCapture(dockAlreadyOpen = latestCaptureDockOpen, day = day?.toCaptureDay())
                        onAddItem(day)
                    },
                    onOpenProjects = onOpenProjects,
                )
            },
            list = { shown ->
                // "N more today" → BACK returns to the desk, never leaves the app. Live flag, not the
                // pane's: a transient list fading out must not hold BACK any more.
                PlatformBackHandler(enabled = transient) { holder.closeTransientList() }
                // The pane's own flag: the list fading out keeps the header it had.
                val onShowDesk: (() -> Unit)? = if (holder.deskSupported && !shown.transient) {
                    {
                        scope.launch {
                            if (!holder.switchTo(HomeView.Desk, HomeViewSwitchEntry.InboxHeader)) {
                                snackbarHostState.showSnackbar(getString(Res.string.desk_msg_save_failed))
                            }
                        }
                    }
                } else {
                    null
                }
                inbox(onShowDesk, shown.transient, captureRequest)
            },
            modifier = Modifier.fillMaxSize(),
        )
        SnackbarHost(snackbarHostState, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
    }
}

/**
 * What the Home tab shows. [desk] picks the pane; the rest only chooses how the change animates.
 *
 * @param transient the list is the desk's borrowed "N more today" / add-flow view, not a mode the
 *   user picked.
 * @param resolved the stored view is known. Before that the list stands in; the resolution itself is
 *   not a user action and must not animate.
 */
internal data class HomePane(val desk: Boolean, val transient: Boolean, val resolved: Boolean)

/**
 * The Home tab's list ⇄ desk swap, animated (owner 2026-12-10: «добавить анимации смены режима»).
 *
 * - **Mode switch** (the header segment): a short crossfade plus a slight horizontal slide in the
 *   segment's direction — Home enters from the end, List from the start (mirrored in RTL) — and the
 *   incoming header's thumb slides from the segment being left ([LocalHomeViewToggleEnteringFrom]).
 * - **Transient list** (desk "+ Add for today" / "N more today", and back): crossfade only. It is not a
 *   mode change — the segment does not move, and the capture dock rises at the same moment, so a
 *   sideways slide would put two motions on one tap.
 * - **First resolution** of the stored view, or with reduced motion: no slide; resolution is instant,
 *   reduced motion keeps a short fade (the [LocalReducedMotion] contract).
 *
 * Both panes are composed while it runs, so no frame is blank. The desk is wrapped in a
 * [rememberSaveableStateHolder] entry INSIDE the animated content: it leaves composition when the
 * list settles, and without the holder its scroll position went with it (QA 2026-12-10 frame 40).
 * Re-targeting mid-animation reuses the pane already on screen ([AnimatedContent]'s `contentKey`), so
 * the desk is never composed twice under one key.
 */
@Composable
internal fun HomePaneSwitcher(
    pane: HomePane,
    desk: @Composable () -> Unit,
    list: @Composable (shown: HomePane) -> Unit,
    modifier: Modifier = Modifier,
) {
    val saveableState = rememberSaveableStateHolder()
    val reducedMotion = LocalReducedMotion.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val transition = updateTransition(pane, label = "home_pane")
    transition.AnimatedContent(
        modifier = modifier,
        transitionSpec = { homePaneTransition(initialState, targetState, reducedMotion, rtl) using null },
        contentKey = { it.desk },
    ) { shown ->
        // Read once, on the frame this pane enters: was it brought in by a user's mode switch?
        val enteringFrom = remember {
            val from = transition.currentState
            if (from != transition.targetState && from.isModeSwitchTo(shown)) {
                if (from.desk) HomeView.Desk else HomeView.Inbox
            } else {
                null
            }
        }
        // Only while the swap runs: a header composed later (the desk leaving Edit Home) starts in place.
        CompositionLocalProvider(LocalHomeViewToggleEnteringFrom provides enteringFrom.takeIf { transition.isRunning }) {
            if (shown.desk) {
                saveableState.SaveableStateProvider(DESK_STATE_KEY) { desk() }
            } else {
                list(shown)
            }
        }
    }
}

/** A user's List ⇄ Home pick: both ends resolved, neither the borrowed transient list. */
private fun HomePane.isModeSwitchTo(target: HomePane): Boolean =
    resolved && target.resolved && !transient && !target.transient && desk != target.desk

private fun homePaneTransition(
    initial: HomePane,
    target: HomePane,
    reducedMotion: Boolean,
    rtl: Boolean,
): ContentTransform = when {
    !initial.resolved -> EnterTransition.None togetherWith ExitTransition.None
    reducedMotion -> fadeIn(tween(AppMotion.ReducedMotionMillis)) togetherWith
        fadeOut(tween(AppMotion.ReducedMotionMillis))
    !initial.isModeSwitchTo(target) -> fadeIn(AppMotion.effectsDefault) togetherWith fadeOut(AppMotion.effectsDefault)
    else -> {
        // Home sits at the segment's end: going to it, content travels toward the start.
        val sign = (if (target.desk) 1 else -1) * (if (rtl) -1 else 1)
        (
            slideInHorizontally(AppMotion.spatialDefaultAs()) { sign * it / SLIDE_FRACTION } +
                fadeIn(AppMotion.effectsDefault)
            ) togetherWith (
            slideOutHorizontally(AppMotion.spatialDefaultAs()) { -sign * it / SLIDE_FRACTION } +
                fadeOut(AppMotion.effectsDefault)
            )
    }
}

private fun DeskHeroDay.toCaptureDay(): CaptureDay = when (this) {
    DeskHeroDay.Today -> CaptureDay.Today
    DeskHeroDay.Tomorrow -> CaptureDay.Tomorrow
}

private const val DESK_STATE_KEY = "home_desk"

/** The slide is a hint of direction, not a page turn: a tenth of the width. */
private const val SLIDE_FRACTION = 10
