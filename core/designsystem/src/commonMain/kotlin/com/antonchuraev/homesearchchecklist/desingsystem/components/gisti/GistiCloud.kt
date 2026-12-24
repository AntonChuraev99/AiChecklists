package com.antonchuraev.homesearchchecklist.desingsystem.components.gisti

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion

/** What the [GistiCloud] face shows. */
enum class GistiCloudMood {
    /** Resting face: round eyes and a smile. */
    Idle,

    /** Hearing the user: wider eyes, a small smile. */
    Listen,

    /** Working on an answer: eyes up, a flat mouth. */
    Think,

    /** Something went well: closed smiling eyes. */
    Happy,

    /** Nothing going on: closed eyes. */
    Sleep,
}

/**
 * Gisti's face: a one-colour cloud drawn on a 64x48 grid.
 *
 * Decorative: it has no semantics, the control around it carries the label.
 *
 * Below 44dp the eyes and the lines get heavier so the face still reads at 20-40dp.
 *
 * @param width cloud width; the height is always `width * 0.75`.
 * @param animated plays the mood's motion: blink (Idle), breathe (Listen, Sleep), look around
 *   (Think). Off by default, so a list of avatars costs no frames. Ignored under
 *   [LocalReducedMotion]: the infinite transition is then not created at all.
 */
@Composable
fun GistiCloud(
    modifier: Modifier = Modifier,
    width: Dp = 40.dp,
    mood: GistiCloudMood = GistiCloudMood.Idle,
    color: Color = MaterialTheme.colorScheme.primary,
    faceColor: Color = MaterialTheme.colorScheme.onPrimary,
    animated: Boolean = false,
) {
    val phase: State<Float>? =
        if (animated && !LocalReducedMotion.current) rememberMoodPhase(mood) else null
    val small = width < SmallBelow

    Canvas(modifier.width(width).height(width * HeightRatio)) {
        // Read in the draw phase only: a running mood redraws the cloud and recomposes nothing.
        val value = phase?.value
        val unit = size.width / GridWidth
        withTransform({
            scale(unit, unit, Offset.Zero)
            if (value != null && mood.breathes) {
                scale(1f + 0.07f * value, 1f - 0.05f * value, BreathePivot)
            }
        }) {
            drawPath(BodyPath, color)
            drawFace(mood, small, faceColor, value)
        }
    }
}

private fun DrawScope.drawFace(mood: GistiCloudMood, small: Boolean, color: Color, phase: Float?) {
    val stroke = if (small) SmallStroke else RegularStroke
    withTransform({
        if (phase != null && mood == GistiCloudMood.Think) {
            translate(left = -2f + 6f * phase, top = -1.5f - phase)
        }
    }) {
        if (mood.hasRoundEyes) {
            val radius = (if (small) 3.6f else 2.9f) + if (mood == GistiCloudMood.Listen) 0.6f else 0f
            val eyeY = if (mood == GistiCloudMood.Think) 30f else 32f
            withTransform({
                if (phase != null && mood == GistiCloudMood.Idle) scale(1f, phase, BlinkPivot)
            }) {
                drawCircle(color, radius, Offset(24f, eyeY))
                drawCircle(color, radius, Offset(44f, eyeY))
            }
        }
        val lines = when (mood) {
            GistiCloudMood.Idle -> if (small) SmallSmilePath else SmilePath
            GistiCloudMood.Listen -> ListenPath
            GistiCloudMood.Think -> ThinkPath
            GistiCloudMood.Happy -> HappyPath
            GistiCloudMood.Sleep -> SleepPath
        }
        drawPath(lines, color, style = stroke)
    }
}

/** The one value a mood animates; null when the mood is still. */
@Composable
private fun rememberMoodPhase(mood: GistiCloudMood): State<Float>? {
    if (mood == GistiCloudMood.Happy) return null
    val transition = rememberInfiniteTransition(label = "gistiCloud")
    return when (mood) {
        // Vertical scale of the eyes: open for 92% of the period, one quick blink at the end.
        GistiCloudMood.Idle -> transition.animateFloat(
            initialValue = 1f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                keyframes {
                    durationMillis = BlinkMillis
                    1f at BlinkMillis * 92 / 100 using LinearEasing
                    0.08f at BlinkMillis * 96 / 100 using LinearEasing
                },
            ),
            label = "blink",
        )
        else -> transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                // Half a period: the way back is the reversed second half.
                animation = tween(
                    durationMillis = when (mood) {
                        GistiCloudMood.Listen -> ListenMillis / 2
                        GistiCloudMood.Think -> ThinkMillis / 2
                        else -> SleepMillis / 2
                    },
                    easing = EaseInOutCss,
                ),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "mood",
        )
    }
}

private val GistiCloudMood.hasRoundEyes: Boolean
    get() = this != GistiCloudMood.Happy && this != GistiCloudMood.Sleep

private val GistiCloudMood.breathes: Boolean
    get() = this == GistiCloudMood.Listen || this == GistiCloudMood.Sleep

private const val GridWidth = 64f
private const val HeightRatio = 0.75f
private val SmallBelow = 44.dp

private const val BlinkMillis = 5000
private const val ListenMillis = 1100
private const val ThinkMillis = 1600
private const val SleepMillis = 4000
private val EaseInOutCss = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)

private val BlinkPivot = Offset(34f, 32f)
private val BreathePivot = Offset(32f, 46f)

private val RegularStroke = Stroke(width = 2.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
private val SmallStroke = Stroke(width = 3.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)

// Parsed once per process, in grid units: the canvas scales, the paths never change.
private val BodyPath = parse(
    "M9 46 A9 9 0 0 1 8.7 28 A13.6 13.6 0 0 1 26.9 17.8 " +
        "A16.3 16.3 0 1 1 59 24.3 A12.2 12.2 0 0 1 52.7 46 Z",
)
private val SmilePath = parse("M30 35.5 C31.8 38.6 36.2 38.6 38 35.5")
private val SmallSmilePath = parse("M29.5 35.5 C31.5 39 36.5 39 38.5 35.5")
private val ListenPath = parse("M32 37.5 C33 38.6 35 38.6 36 37.5")
private val ThinkPath = parse("M32.5 37.2 H37")
private val HappyPath = parse(
    "M20.5 32.5 C22 29 26 29 27.5 32.5 M40.5 32.5 C42 29 46 29 47.5 32.5 " +
        "M29.5 36 C31.5 40 36.5 40 38.5 36",
)
private val SleepPath = parse(
    "M20.5 31.5 C22 34.5 26 34.5 27.5 31.5 M40.5 31.5 C42 34.5 46 34.5 47.5 31.5 " +
        "M32 38.3 C33 39 35 39 36 38.3",
)

private fun parse(data: String): Path = PathParser().parsePathString(data).toPath()
