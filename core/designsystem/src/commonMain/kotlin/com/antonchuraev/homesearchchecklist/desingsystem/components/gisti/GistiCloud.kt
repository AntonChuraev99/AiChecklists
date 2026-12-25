package com.antonchuraev.homesearchchecklist.desingsystem.components.gisti

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.gisti_happy
import aichecklists.core.designsystem.generated.resources.gisti_idle
import aichecklists.core.designsystem.generated.resources.gisti_listen
import aichecklists.core.designsystem.generated.resources.gisti_sleep
import aichecklists.core.designsystem.generated.resources.gisti_think
import aichecklists.core.designsystem.generated.resources.gisti_tiny
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

/** Which pose [GistiCloud] takes. */
enum class GistiCloudMood {
    /** Resting. */
    Idle,

    /** Hearing the user. */
    Listen,

    /** Working on an answer. */
    Think,

    /** Something went well. */
    Happy,

    /** Nothing going on. */
    Sleep,
}

/**
 * Gisti, the mascot: a blue cloud with a golden tick for a tuft, drawn from bitmap poses.
 *
 * Decorative: it has no semantics, the control around it carries the label.
 *
 * Up to 40dp the simplified `tiny` picture is drawn whatever the [mood]; above that each mood has its
 * own pose, and a change of mood crossfades when [animated].
 *
 * The layout footprint is `width` x `width * 0.75`. The character is about `width * 0.96` tall, so it is
 * drawn centred on that footprint and overhangs it by about `width * 0.11` above and below. Do not put a
 * clipping modifier (`clip`, `Modifier.alpha`) on [modifier]; use [alpha] to dim it.
 *
 * @param width character width.
 * @param animated breathing, swaying or bobbing by mood. Off by default, so a list of avatars costs no
 *   frames. Ignored under [LocalReducedMotion]: the infinite transition is then not created at all.
 * @param alpha opacity of the picture, e.g. for a disabled control.
 */
@Composable
fun GistiCloud(
    modifier: Modifier = Modifier,
    width: Dp = 40.dp,
    mood: GistiCloudMood = GistiCloudMood.Idle,
    animated: Boolean = false,
    alpha: Float = 1f,
) {
    val moving = animated && !LocalReducedMotion.current
    val phase: State<Float>? = if (moving) rememberMoodPhase(mood) else null
    val tiny = width <= TinyUpTo

    Box(modifier.size(width, width * HeightRatio), contentAlignment = Alignment.Center) {
        // The picture's own layer is the full square, so no transition layer can cut the overhang.
        val picture = Modifier
            .requiredSize(width)
            .graphicsLayer {
                // The character sits low in its square frame: lift it onto the footprint's centre.
                translationY = -size.height * FrameLift
                // Read in the draw phase only: a running mood moves the layer and recomposes nothing.
                val value = phase?.value ?: return@graphicsLayer
                transformOrigin = BottomPivot
                when (mood) {
                    GistiCloudMood.Think -> rotationZ = (value * 2f - 1f) * SwayDegrees
                    GistiCloudMood.Happy -> translationY -= size.height * BobHeight * value
                    else -> {
                        val depth = if (mood == GistiCloudMood.Listen) ListenBreath else RestBreath
                        scaleX = 1f - depth / 2f * value
                        scaleY = 1f + depth * value
                    }
                }
            }
        // Resource reads are synchronous on Android, so neither the first frame nor a new pose is blank.
        if (moving && !tiny) {
            Crossfade(
                targetState = mood,
                modifier = picture,
                animationSpec = tween(PoseFadeMillis),
                label = "gistiPose",
            ) { Pose(it.drawable, alpha, Modifier.fillMaxSize()) }
        } else {
            Pose(if (tiny) Res.drawable.gisti_tiny else mood.drawable, alpha, picture)
        }
    }
}

@Composable
private fun Pose(drawable: DrawableResource, alpha: Float, modifier: Modifier) {
    Image(
        painter = painterResource(drawable),
        contentDescription = null,
        alpha = alpha,
        modifier = modifier,
    )
}

private val GistiCloudMood.drawable: DrawableResource
    get() = when (this) {
        GistiCloudMood.Idle -> Res.drawable.gisti_idle
        GistiCloudMood.Listen -> Res.drawable.gisti_listen
        GistiCloudMood.Think -> Res.drawable.gisti_think
        GistiCloudMood.Happy -> Res.drawable.gisti_happy
        GistiCloudMood.Sleep -> Res.drawable.gisti_sleep
    }

/** 0..1 and back, one period per mood. */
@Composable
private fun rememberMoodPhase(mood: GistiCloudMood): State<Float> =
    rememberInfiniteTransition(label = "gistiCloud").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            // Half a period: the way back is the reversed second half.
            animation = tween(
                durationMillis = when (mood) {
                    GistiCloudMood.Listen -> ListenMillis
                    GistiCloudMood.Think -> ThinkMillis
                    GistiCloudMood.Happy -> HappyMillis
                    GistiCloudMood.Idle, GistiCloudMood.Sleep -> RestMillis
                } / 2,
                easing = EaseInOutCss,
            ),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "mood",
    )

private val TinyUpTo = 40.dp
private const val HeightRatio = 0.75f
private const val FrameLift = 0.02f

private const val RestMillis = 4000
private const val ListenMillis = 1100
private const val ThinkMillis = 1800
private const val HappyMillis = 1400
private const val PoseFadeMillis = 220
private const val RestBreath = 0.03f
private const val ListenBreath = 0.06f
private const val SwayDegrees = 4f
private const val BobHeight = 0.045f
private val BottomPivot = TransformOrigin(0.5f, 1f)
private val EaseInOutCss = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)
