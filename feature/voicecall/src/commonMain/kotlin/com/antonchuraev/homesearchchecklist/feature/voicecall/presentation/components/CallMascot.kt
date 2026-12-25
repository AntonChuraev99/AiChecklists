package com.antonchuraev.homesearchchecklist.feature.voicecall.presentation.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiCloud
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiCloudMood
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.OrbMode
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppMotion
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import kotlin.math.exp

/**
 * Gisti on the call: the mascot on a light spot, with a ring that follows the user's voice and halos
 * that follow Gisti's.
 *
 * Fills the square it is given; the spot is `1 / HaloExtent` of it, the rest is room for the halos.
 * [level] (`0..1`, ~20 Hz) is read once per frame by a loop that lives only while a voice is heard, and
 * its smoothed value is read only in the draw phase.
 *
 * @param onClick `null` = decorative (no semantics). Otherwise a button named [clickLabel].
 */
@Composable
fun CallMascot(
    mode: OrbMode,
    level: () -> Float,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    clickLabel: String? = null,
    clickHint: String? = null,
) {
    val reduced = LocalReducedMotion.current
    val live = !reduced && (mode == OrbMode.Listen1 || mode == OrbMode.Speak)
    val smoothed = rememberSmoothedLevel(live, level)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val press by animateFloatAsState(
        targetValue = if (pressed) PRESS_SCALE else 1f,
        animationSpec = if (reduced) tween(0) else AppMotion.spatialFast,
        label = "mascotPress",
    )
    val haptic = LocalHapticFeedback.current

    BoxWithConstraints(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val spot = min(maxWidth, maxHeight) / VoiceCallDefaults.HaloExtent
        Box(
            modifier = Modifier.fillMaxSize().graphicsLayer {
                alpha = if (mode == OrbMode.Breath || mode == OrbMode.Dim) FADED_ALPHA else 1f
                scaleX = press
                scaleY = press
            },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val radius = size.minDimension / 2f / VoiceCallDefaults.HaloExtent
                drawVoice(mode, radius, if (reduced) STATIC_LEVEL else smoothed.floatValue)
                drawCircle(AppCallColors.Spot, radius)
            }
            GistiCloud(
                width = spot * CLOUD_FRACTION,
                mood = mode.mood,
                animated = true,
                modifier = Modifier.graphicsLayer {
                    if (live) {
                        val s = 1f + VOICE_SCALE * smoothed.floatValue
                        scaleX = s
                        scaleY = s
                    }
                },
            )
        }
        val hit = Modifier.fillMaxSize(1f / VoiceCallDefaults.HaloExtent)
        Box(
            if (onClick == null) {
                hit.clearAndSetSemantics {}
            } else {
                hit
                    .testTag("voicecall_mascot")
                    .clickable(interactionSource = interaction, indication = null) {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onClick()
                    }
                    .clearAndSetSemantics {
                        role = Role.Button
                        clickLabel?.let { contentDescription = it }
                        onClick(label = clickHint) { onClick(); true }
                    }
            },
        )
    }
}

private val OrbMode.mood: GistiCloudMood
    get() = when (this) {
        OrbMode.Breath, OrbMode.Think, OrbMode.Dim -> GistiCloudMood.Think
        OrbMode.Listen0, OrbMode.Listen1 -> GistiCloudMood.Listen
        OrbMode.Speak -> GistiCloudMood.Happy
        OrbMode.Muted -> GistiCloudMood.Idle
        OrbMode.Paused -> GistiCloudMood.Sleep
    }

/** Rings around the spot: thin and still while waiting, following the level while a voice is heard. */
private fun DrawScope.drawVoice(mode: OrbMode, radius: Float, level: Float) {
    val ink = AppCallColors.Spot
    when (mode) {
        OrbMode.Listen0 -> drawCircle(ink, radius * 1.08f, alpha = 0.35f, style = Stroke(2.dp.toPx()))
        OrbMode.Listen1 ->
            drawCircle(ink, radius * (1.08f + 0.16f * level), alpha = 0.45f + 0.4f * level, style = Stroke(3.dp.toPx()))
        OrbMode.Speak -> {
            drawCircle(ink, radius * (1.1f + 0.2f * level), alpha = 0.14f)
            drawCircle(ink, radius * (1.04f + 0.12f * level), alpha = 0.22f)
        }
        else -> Unit
    }
}

/** Attack 50 ms, release 150 ms; the frame loop exists only while [live]. */
@Composable
private fun rememberSmoothedLevel(live: Boolean, level: () -> Float): MutableFloatState {
    val state = remember { mutableFloatStateOf(0f) }
    val current by rememberUpdatedState(level)
    if (live) {
        LaunchedEffect(Unit) {
            var last = 0L
            while (true) {
                withFrameNanos { now ->
                    val dt = if (last == 0L) FRAME_SEC else (now - last) / NANOS_PER_SEC
                    last = now
                    val value = state.floatValue
                    val target = current().coerceIn(0f, 1f)
                    val tau = if (target > value) ATTACK_SEC else RELEASE_SEC
                    state.floatValue = value + (target - value) * (1f - exp(-dt / tau))
                }
            }
        }
    }
    return state
}

private const val CLOUD_FRACTION = 0.78f
private const val FADED_ALPHA = 0.6f
private const val PRESS_SCALE = 0.96f
private const val VOICE_SCALE = 0.05f

/** Reduced motion: the rings keep a mid-size pose, so "a voice is heard" still reads. */
private const val STATIC_LEVEL = 0.6f
private const val ATTACK_SEC = 0.05f
private const val RELEASE_SEC = 0.15f
private const val FRAME_SEC = 0.016f
private const val NANOS_PER_SEC = 1_000_000_000f
