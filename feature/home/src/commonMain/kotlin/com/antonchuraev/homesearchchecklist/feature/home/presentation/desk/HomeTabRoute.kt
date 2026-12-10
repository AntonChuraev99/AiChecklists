package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.desk_msg_save_failed
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.antonchuraev.homesearchchecklist.desingsystem.components.PlatformBackHandler
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.CaptureDay
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.CaptureRequest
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
    // The desk leaves composition while the list shows (the borrowed capture dock, "N more today"):
    // without a holder its saveable state — the scroll position — went with it, and the desk came
    // back at the top (QA 2026-12-10 frame 40).
    val saveableState = rememberSaveableStateHolder()
    LaunchedEffect(holder) { holder.ensureLoaded() }
    // Every dock transition reaches the holder; it ends a desk add flow's borrowed list on close.
    LaunchedEffect(holder, captureDockOpen) { holder.onCaptureDockChanged(captureDockOpen) }

    Box(Modifier.fillMaxSize()) {
        if (holder.deskSupported && view == HomeView.Desk && !transient) {
            saveableState.SaveableStateProvider(DESK_STATE_KEY) {
                DeskRoute(
                    // The capture dock lives in the Inbox screen: show the list (transient, BACK returns
                    // to the desk, closing the dock returns to the desk), then let the host raise its dock.
                    onAddItem = { day ->
                        holder.openTransientCapture(dockAlreadyOpen = latestCaptureDockOpen, day = day?.toCaptureDay())
                        onAddItem(day)
                    },
                    onOpenProjects = onOpenProjects,
                )
            }
        } else {
            // "N more today" → BACK returns to the desk, never leaves the app.
            PlatformBackHandler(enabled = transient) { holder.closeTransientList() }
            val onShowDesk: (() -> Unit)? = if (holder.deskSupported && !transient) {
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
            inbox(onShowDesk, transient, captureRequest)
        }
        SnackbarHost(snackbarHostState, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
    }
}

private fun DeskHeroDay.toCaptureDay(): CaptureDay = when (this) {
    DeskHeroDay.Today -> CaptureDay.Today
    DeskHeroDay.Tomorrow -> CaptureDay.Tomorrow
}

private const val DESK_STATE_KEY = "home_desk"
