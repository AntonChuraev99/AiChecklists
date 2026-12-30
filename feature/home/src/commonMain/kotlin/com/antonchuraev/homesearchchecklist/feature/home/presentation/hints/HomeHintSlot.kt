package com.antonchuraev.homesearchchecklist.feature.home.presentation.hints

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.home_hint_add
import aichecklists.core.designsystem.generated.resources.home_hint_add_action
import aichecklists.core.designsystem.generated.resources.home_hint_cloud
import aichecklists.core.designsystem.generated.resources.home_hint_cloud_action
import aichecklists.core.designsystem.generated.resources.home_hint_dismiss_a11y
import aichecklists.core.designsystem.generated.resources.home_hint_phone
import aichecklists.core.designsystem.generated.resources.home_hint_phone_action
import aichecklists.core.designsystem.generated.resources.home_hint_switch_action
import aichecklists.core.designsystem.generated.resources.home_hint_switch_to_list
import aichecklists.core.designsystem.generated.resources.home_hint_switch_to_widgets
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppMotion
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomeHeaderHost
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomeView
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.HomeViewMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.stringResource

/**
 * The place of the hint on one page of the Home tab, above the bottom plate. Draws [HomeHeaderHost.hint] when it
 * speaks about [view]; a snackbar takes the place for as long as it stays, the hint comes back after it.
 *
 * Every read of the host is in here, so a hint that comes or goes does not recompose the page.
 *
 * @param reservePx set to what the hint covers of the page, its gap included, for as long as the hint lives (also
 *   under a snackbar, or a page scrolled to its end would jump twice). Read it in the measure pass.
 */
@Composable
internal fun HomeHintSlot(header: HomeHeaderHost, view: HomeView, reservePx: MutableIntState, modifier: Modifier = Modifier) {
    val messageShown by remember(header) { derivedStateOf { header.messageShown } }
    val own = header.hint?.takeIf { it.view == view }
    val shown = own?.takeIf { !messageShown }

    // The one that is leaving still has to be drawn.
    var last by remember { mutableStateOf<HomeHintUi?>(null) }
    val drawn = shown ?: last
    SideEffect { if (shown != null) last = shown }

    // Survives a rotation: the row is then simply there, neither announced nor animated again.
    var seen by rememberSaveable { mutableLongStateOf(NOT_SHOWN) }
    val restored = remember { seen }
    val announce = remember(shown?.showId) { shown != null && shown.showId != seen }
    LaunchedEffect(shown?.showId) { if (shown != null) seen = shown.showId }

    if (shown != null) {
        LifecycleResumeEffect(shown.showId, header) {
            header.onHint(HomeHintEvent.OnScreen(true))
            onPauseOrDispose { header.onHint(HomeHintEvent.OnScreen(false)) }
        }
    }

    var heightPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val gapPx = with(density) { HomeHintGap.roundToPx() }
    val reserve = if (own != null && heightPx > 0) heightPx + gapPx else 0
    SideEffect { reservePx.intValue = reserve }
    DisposableEffect(reservePx) { onDispose { reservePx.intValue = 0 } }

    val reduced = LocalReducedMotion.current
    val short = tween<Float>(AppMotion.ReducedMotionMillis)
    val risePx = with(density) { AppearRise.roundToPx() }
    AnimatedVisibility(
        visible = shown != null,
        modifier = modifier,
        enter = when {
            shown?.showId == restored -> EnterTransition.None
            reduced -> fadeIn(short)
            else -> fadeIn(AppMotion.effectsDefault) + slideInVertically(AppMotion.spatialDefaultAs()) { risePx }
        },
        exit = fadeOut(if (reduced) short else AppMotion.effectsFast),
    ) {
        if (drawn != null) {
            // A tap on the row that is already fading out answers nothing.
            fun send(event: HomeHintEvent) {
                if (shown != null) header.onHint(event)
            }
            HomeHint(
                art = drawn.id,
                text = drawn.text(),
                action = drawn.action(),
                closeLabel = stringResource(Res.string.home_hint_dismiss_a11y),
                onAction = { send(HomeHintEvent.Action) },
                onClose = { send(HomeHintEvent.Dismiss) },
                modifier = Modifier.onSizeChanged { heightPx = it.height },
                announce = announce,
            )
        }
    }
}

/**
 * The switch nods once for the hint about it, a moment after the row has settled. Not again after a rotation, and
 * not at all with reduced motion.
 */
@Composable
internal fun HomeHintNod(header: HomeHeaderHost, motion: HomeViewMotion) {
    val reduced = LocalReducedMotion.current
    // Longer than the effect below: the hint may go while the switch still swings back.
    val scope = rememberCoroutineScope()
    var nodded by rememberSaveable { mutableLongStateOf(NOT_SHOWN) }
    val showId = header.hint?.takeIf { it.id == HomeHintId.Switch }?.showId
    LaunchedEffect(showId, reduced, motion) {
        if (showId == null || reduced || nodded == showId) return@LaunchedEffect
        do {
            snapshotFlow { header.messageShown }.first { !it }
            delay(NOD_DELAY_MILLIS)
        } while (header.messageShown)
        nodded = showId
        motion.nod(scope)
    }
}

/** Empty room as high as [px], read in the measure pass only. */
internal fun Modifier.heightPx(px: () -> Int): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minHeight = 0, maxHeight = 0))
    layout(placeable.width, px().coerceAtLeast(0)) { }
}

@Composable
private fun HomeHintUi.text(): String = stringResource(
    when (id) {
        HomeHintId.Switch -> if (view == HomeView.Desk) Res.string.home_hint_switch_to_list else Res.string.home_hint_switch_to_widgets
        HomeHintId.Add -> Res.string.home_hint_add
        HomeHintId.Phone -> Res.string.home_hint_phone
        HomeHintId.Cloud -> Res.string.home_hint_cloud
    },
)

@Composable
private fun HomeHintUi.action(): String = stringResource(
    when (id) {
        HomeHintId.Switch -> Res.string.home_hint_switch_action
        HomeHintId.Add -> Res.string.home_hint_add_action
        HomeHintId.Phone -> Res.string.home_hint_phone_action
        HomeHintId.Cloud -> Res.string.home_hint_cloud_action
    },
)

private val AppearRise = HomeHintGap
private const val NOT_SHOWN = -1L

/** The row settles, then 300 ms of rest. */
private const val NOD_DELAY_MILLIS = AppMotion.SpatialDefaultMillis + 300L
