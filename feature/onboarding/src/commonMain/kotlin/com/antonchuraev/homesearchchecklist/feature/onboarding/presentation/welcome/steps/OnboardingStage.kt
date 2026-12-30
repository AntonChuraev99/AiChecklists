package com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.steps

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButton
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiCloud
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiCloudMood
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppMotion
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapeTokens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.OnboardingStep
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.OnboardingWindow

/** How the stage is laid out: a phone, the same with a large font, or a phone on its side. */
@Immutable
internal class StageForm(val isLarge: Boolean, val isWide: Boolean, val isHuge: Boolean, val isTight: Boolean) {
    /** A low window keeps the object in sight with a smaller cloud, and the agreement with none: it is read whole before "Deal". */
    fun cloudWidth(step: OnboardingStep) = if (isTight) (if (step == OnboardingStep.Pact) 0.dp else 84.dp) else if (step == OnboardingStep.Widget) 100.dp else 120.dp
}

@Composable
internal fun stageForm(window: OnboardingWindow): StageForm {
    val scale = LocalDensity.current.fontScale
    return StageForm(isLarge = scale >= LARGE_FONT, isWide = window.heightCompact, isHuge = scale >= HUGE_FONT, isTight = !window.tall)
}

/**
 * The one place of screens 2-5 (SPEC onboarding-best-2026-12-26 §2): a title, the cloud sitting on the object under
 * it, the answers at the bottom. The cloud and the bar stay while the steps change: only the object is another one.
 *
 * @param cloudUp the cloud has hopped off the paper.
 * @param swap moves its content with the step, see [StepSwap].
 */
@Composable
internal fun OnboardingStage(
    form: StageForm,
    mood: GistiCloudMood,
    cloudWidth: Dp,
    cloudUp: Boolean,
    title: @Composable () -> Unit,
    content: @Composable () -> Unit,
    answers: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scroll = rememberScrollState()
    if (form.isWide) {
        Row(modifier.fillMaxSize().navigationBarsPadding().padding(horizontal = AppDimens.ScreenPaddingHorizontal)) {
            Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                Column(Modifier.verticalScroll(scroll).padding(bottom = AppDimens.SpacingLg)) {
                    if (form.isLarge) content() else UnderCloud(mood, cloudWidth, cloudUp, content)
                }
            }
            Spacer(Modifier.width(AppDimens.SpacingXl))
            Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                Column(
                    Modifier.verticalScroll(rememberScrollState()).padding(bottom = AppDimens.SpacingSm),
                    verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingXl),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    title()
                    answers()
                }
            }
        }
        return
    }
    Column(modifier.fillMaxSize().navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .weight(1f)
                .widthIn(max = ContentWidth)
                .fillMaxWidth()
                .verticalScroll(scroll)
                .padding(horizontal = AppDimens.ScreenPaddingHorizontal)
                .padding(bottom = AppDimens.SpacingLg),
        ) {
            Box(
                Modifier.fillMaxWidth().heightIn(min = if (form.isLarge || cloudWidth == 0.dp) 0.dp else TitleZone),
                contentAlignment = if (form.isLarge) Alignment.CenterStart else Alignment.Center,
            ) { title() }
            if (form.isLarge) {
                Spacer(Modifier.height(AppDimens.SpacingLg))
                content()
            } else {
                UnderCloud(mood, cloudWidth, cloudUp, content)
            }
        }
        if (scroll.canScrollForward) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Box(
            Modifier
                .widthIn(max = ContentWidth)
                .fillMaxWidth()
                .padding(horizontal = AppDimens.ScreenPaddingHorizontal)
                .padding(top = AppDimens.SpacingSm, bottom = AppDimens.SpacingSm),
        ) { answers() }
    }
}

/** The object with the cloud on its upper edge. */
@Composable
private fun UnderCloud(mood: GistiCloudMood, cloudWidth: Dp, cloudUp: Boolean, content: @Composable () -> Unit) {
    val reduced = LocalReducedMotion.current
    val width by animateDpAsState(cloudWidth, if (reduced) tween(0) else AppMotion.spatialDefaultAs())
    val hop by animateFloatAsState(if (cloudUp) 1f else 0f, if (reduced) tween(0) else AppMotion.spatialDefault)
    val shadow = MaterialTheme.colorScheme.onSurface
    // Without the cloud the seal still needs its half of the room above the paper.
    val objectTop = (width * CLOUD_ROOM).coerceAtLeast(AppDimens.SpacingXl)
    Box(contentAlignment = Alignment.TopCenter, modifier = Modifier.fillMaxWidth()) {
        Box(Modifier.padding(top = objectTop).fillMaxWidth(), contentAlignment = Alignment.TopCenter) { content() }
        if (width < SmallestCloud) return@Box
        Box(
            Modifier
                .padding(top = objectTop - ShadowHeight / 2)
                .size(width * 0.84f, ShadowHeight)
                .drawBehind { drawOval(shadow, alpha = SHADOW_ALPHA * hop.coerceIn(0f, 1f)) },
        )
        GistiCloud(
            width = width,
            mood = mood,
            animated = true,
            modifier = Modifier
                .padding(top = objectTop - width * CLOUD_HEIGHT + width * CLOUD_SITS)
                .offset { IntOffset(0, -(HopHeight.toPx() * hop).toInt()) },
        )
    }
}

/**
 * Content that changes with the step: it fades, and with [moves] slides [StepShift] in the direction of travel. The
 * picture that leaves is drawn with the step it belongs to.
 */
@Composable
internal fun StepSwap(
    step: OnboardingStep,
    modifier: Modifier = Modifier,
    moves: Boolean = true,
    alignment: Alignment = Alignment.TopCenter,
    content: @Composable (step: OnboardingStep) -> Unit,
) {
    val reduced = LocalReducedMotion.current
    val shift = with(LocalDensity.current) { StepShift.roundToPx() } *
        if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    AnimatedContent(
        targetState = step,
        modifier = modifier,
        contentAlignment = alignment,
        transitionSpec = {
            val fade = if (reduced) tween<Float>(AppMotion.ReducedMotionMillis) else AppMotion.effectsDefaultTween()
            val transform = if (reduced || !moves) {
                fadeIn(fade) togetherWith fadeOut(fade)
            } else {
                val way = if (targetState > initialState) shift else -shift
                (slideInHorizontally(AppMotion.spatialDefaultTween()) { way } + fadeIn(fade)) togetherWith
                    (slideOutHorizontally(AppMotion.spatialDefaultTween()) { -way } + fadeOut(fade))
            }
            // No size animation: the object's height must not push the answers about.
            transform using null
        },
        label = "pathStep",
    ) { content(it) }
}

@Composable
internal fun StageTitle(text: String, line: String?, form: StageForm, modifier: Modifier = Modifier, isAnnounced: Boolean = false) {
    val align = if (form.isLarge) TextAlign.Start else TextAlign.Center
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingXs)) {
        Crossfade(text, animationSpec = AppMotion.effectsFastTween(), label = "stageTitle") { shown ->
            Text(
                text = shown,
                style = MaterialTheme.typography.headlineLarge.copy(lineBreak = LineBreak.Heading),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = align,
                modifier = Modifier.fillMaxWidth().semantics {
                    heading()
                    if (isAnnounced) liveRegion = LiveRegionMode.Polite
                },
            )
        }
        if (line != null) {
            Text(
                text = line,
                style = MaterialTheme.typography.bodyLarge.copy(lineBreak = LineBreak.Heading),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = align,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

// ── Answers ──────────────────────────────────────────────────────────────────

@Composable
internal fun AnswerColumn(content: @Composable ColumnScope.() -> Unit) = Column(
    modifier = Modifier.fillMaxWidth(),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingSm),
    content = content,
)

@Composable
internal fun MainAnswer(text: String, enabled: Boolean, tag: String, checked: Boolean = false, onClick: () -> Unit) = AppButton(
    text = text,
    onClick = onClick,
    enabled = enabled,
    icon = if (checked) Icons.Filled.Check else null,
    modifier = Modifier.fillMaxWidth().heightIn(min = AnswerHeight).testTag(tag),
)

/** The second answer: solid, and quieter than the first. */
@Composable
internal fun QuietAnswer(text: String, enabled: Boolean, tag: String, modifier: Modifier = Modifier.fillMaxWidth(), onClick: () -> Unit) = Button(
    onClick = onClick,
    enabled = enabled,
    shape = AppShapeTokens.Button,
    colors = ButtonDefaults.buttonColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ),
    modifier = modifier.heightIn(min = AppDimens.MinTouchTarget).testTag(tag),
) {
    Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
}

@Composable
internal fun TextAnswer(text: String, enabled: Boolean, tag: String, modifier: Modifier = Modifier.fillMaxWidth(), onClick: () -> Unit) = TextButton(
    onClick = onClick,
    enabled = enabled,
    // As quiet as a refusal is: blue would compete with the main answer.
    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant),
    modifier = modifier.heightIn(min = AppDimens.MinTouchTarget).testTag(tag),
) {
    Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
}

/** Two answers side by side when each stays on one line, one under the other when not. */
@Composable
internal fun AnswerPair(
    first: String,
    second: String,
    isStacked: Boolean,
    firstAnswer: @Composable (Modifier) -> Unit,
    secondAnswer: @Composable (Modifier) -> Unit,
) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelLarge
    val room = with(LocalDensity.current) { ((maxWidth - AppDimens.SpacingSm) / 2 - ButtonSides).roundToPx() }
    if (!isStacked && listOf(first, second).all { measurer.measure(it, style).size.width <= room }) {
        Row(horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSm)) {
            firstAnswer(Modifier.weight(1f))
            secondAnswer(Modifier.weight(1f))
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingSm)) {
            firstAnswer(Modifier.fillMaxWidth())
            secondAnswer(Modifier.fillMaxWidth())
        }
    }
}

private const val LARGE_FONT = 1.5f
private const val HUGE_FONT = 1.8f
private val ContentWidth = 480.dp
private val AnswerHeight = 56.dp

/** Both sides of a button's own padding. */
private val ButtonSides = 48.dp

/** A title and two lines under it at font 1.0. */
private val TitleZone = 92.dp

/** From the title zone to the object, in widths of the cloud: 118 dp for the 120 dp cloud. */
private const val CLOUD_ROOM = 0.98f
private const val CLOUD_HEIGHT = 0.75f

/** How deep the cloud sits: 9 dp of the 120 dp one, less what the picture hangs over its own box. */
private const val CLOUD_SITS = -0.035f
/** On its way to nothing. */
private val SmallestCloud = 24.dp
private val HopHeight = 15.dp
private val ShadowHeight = 8.dp
private const val SHADOW_ALPHA = 0.14f
private val StepShift = 24.dp
