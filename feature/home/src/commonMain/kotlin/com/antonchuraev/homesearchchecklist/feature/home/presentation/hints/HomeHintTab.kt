package com.antonchuraev.homesearchchecklist.feature.home.presentation.hints

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomeHeaderHost
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomeView
import org.koin.compose.viewmodel.koinViewModel

/**
 * Ties the hints to the Home tab: tells them what is on screen, hands the one to draw to [header], carries out the
 * button. Draws nothing.
 *
 * @param view the page on screen, null until known.
 * @param engaged what the tab itself knows to be in the way. Read outside composition, like all of the scene.
 */
@Composable
internal fun HomeHintTab(
    header: HomeHeaderHost,
    view: HomeView?,
    engaged: () -> Boolean,
    onEffect: (HomeHintEffect) -> Unit,
    viewModel: HomeHintViewModel = koinViewModel(),
) {
    val state by viewModel.screenState.collectAsStateWithLifecycle()
    val window = LocalWindowInfo.current
    val density = LocalDensity.current
    val ime = WindowInsets.ime
    val lifecycle = LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val latestView by rememberUpdatedState(view)
    val latestEngaged by rememberUpdatedState(engaged)
    val latestOnEffect by rememberUpdatedState(onEffect)
    val roomy = with(density) { window.containerSize.height.toDp().value } >= HOME_HINT_MIN_WINDOW_HEIGHT

    SideEffect {
        header.hint = state.hint.takeIf { roomy }
        header.onHint = viewModel::onIntent
    }
    LaunchedEffect(viewModel, header, roomy, density, ime) {
        snapshotFlow {
            val page = latestView
            HomeHintScene(
                active = lifecycle.value.isAtLeast(Lifecycle.State.RESUMED) && window.isWindowFocused,
                view = page,
                ready = when (page) {
                    HomeView.Desk -> header.desk?.content?.isEmpty == false
                    HomeView.Inbox -> header.list?.ready == true
                    null -> false
                },
                engaged = latestEngaged() || ime.getBottom(density) > 0 || when (page) {
                    HomeView.Desk -> header.desk?.engaged == true
                    HomeView.Inbox -> header.list?.busy == true
                    null -> false
                },
                message = header.messageShown,
                roomy = roomy,
            )
        }.collect { viewModel.onIntent(HomeHintIntent.SceneChanged(it)) }
    }
    LaunchedEffect(viewModel) { viewModel.effects.collect { latestOnEffect(it) } }
}
