package com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.onboarding_ai_slow_longer
import aichecklists.core.designsystem.generated.resources.onboarding_ai_slow_thanks
import aichecklists.core.designsystem.generated.resources.onboarding_ai_step_ideas
import aichecklists.core.designsystem.generated.resources.onboarding_ai_step_magic
import aichecklists.core.designsystem.generated.resources.onboarding_ai_step_order
import aichecklists.core.designsystem.generated.resources.onboarding_ai_step_read
import aichecklists.core.designsystem.generated.resources.onboarding_try_generating_prompt
import aichecklists.core.designsystem.generated.resources.onboarding_try_generating_slow
import aichecklists.core.designsystem.generated.resources.onboarding_welcome_generating
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.withFrameMillis
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppRoundCheckbox
import com.antonchuraev.homesearchchecklist.desingsystem.components.GroupPosition
import com.antonchuraev.homesearchchecklist.desingsystem.components.groupSegment
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDensity
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppMotion
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The typed-text AI loader (DESIGN_SPEC 2026-11-17 §L2): the headline, the user's own words in
 * quotes, and a card of four steps on the checklist-row glyphs. The steps tick on a UI clock
 * ([AiLoaderTimeline]); the last one stays in progress until the phase leaves — the server reports
 * no progress, so the card never shows "all done" while we still wait. Slow captions at 8 / 16 / 26 s.
 * Non-dismissible.
 *
 * The clock runs on the frame clock (withFrameMillis), never `delay()`: it is what Robolectric's
 * paused looper and the compose test clock advance. It starts when the loader first composes and
 * keeps running through `Leaving(Typed)` (same call site); a retry composes a fresh loader.
 *
 * Compact mode (only the active row) is chosen by MEASURED fit — the full layout with the tallest
 * caption against the viewport — once per window size, never per frame (§L2.7).
 */
@Composable
internal fun AiGeneratingLoader(
    prompt: String,
    isSlow: Boolean,
    modifier: Modifier = Modifier,
) {
    val reduced = LocalReducedMotion.current
    val pinned = LocalAiLoaderElapsedOverride.current
    var clock by remember { mutableLongStateOf(0L) }
    val elapsed = pinned ?: clock
    LaunchedEffect(Unit) {
        if (pinned != null) return@LaunchedEffect // a pinned snapshot: no clock
        val start = withFrameMillis { it }
        for (milestone in AiLoaderTimeline.milestones) {
            while (withFrameMillis { it } - start < milestone) Unit
            clock = milestone
        }
    }
    // Sticky: Leaving(Typed) reports isSlow = false, the caption must not vanish on the last frame.
    var slowSeen by remember { mutableStateOf(false) }
    LaunchedEffect(isSlow) { if (isSlow) slowSeen = true }
    val slow = isSlow || slowSeen
    // Entry (§L2.5): block fade 220ms, rows staggered 40ms. Reduced motion: no entry animation.
    val entry = remember { Animatable(if (reduced) ENTRY_TOTAL_MS.toFloat() else 0f) }
    LaunchedEffect(Unit) { entry.animateTo(ENTRY_TOTAL_MS.toFloat(), tween(ENTRY_TOTAL_MS, easing = LinearEasing)) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        val viewport = maxHeight
        val decision = remember(constraints.maxWidth, constraints.maxHeight) { CompactDecision() }
        SubcomposeLayout(Modifier.fillMaxSize()) { c ->
            val compact = decision.compact ?: run {
                val probe = subcompose(LoaderSlot.Probe) {
                    LoaderBlock(prompt, step = 0, caption = 0, compact = false, entry = { ENTRY_TOTAL_MS.toFloat() }, probe = true)
                }.first().measure(Constraints(maxWidth = c.maxWidth))
                (probe.height > c.maxHeight).also { decision.compact = it }
            }
            val main = subcompose(LoaderSlot.Main) {
                Column(
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    LoaderBlock(
                        prompt = prompt,
                        step = AiLoaderTimeline.activeStep(elapsed),
                        caption = AiLoaderTimeline.caption(elapsed, slow),
                        compact = compact,
                        entry = { entry.value },
                        modifier = Modifier.heightIn(min = viewport),
                    )
                }
            }.first().measure(c)
            layout(c.maxWidth, c.maxHeight) { main.place(0, 0) }
        }
    }
}

/**
 * The loader's column. [probe] = the worst case for the fit measure: every label SemiBold, the
 * tallest caption, no infinite animation.
 */
@Composable
private fun LoaderBlock(
    prompt: String,
    step: Int,
    caption: Int,
    compact: Boolean,
    entry: () -> Float,
    modifier: Modifier = Modifier,
    probe: Boolean = false,
) {
    val reduced = LocalReducedMotion.current
    val labels = AiLoaderSteps.map { stringResource(it) }
    Column(
        modifier = modifier
            .widthIn(max = OverlayMaxWidth)
            .fillMaxWidth()
            .graphicsLayer { alpha = (entry() / ENTRY_FADE_MS).coerceIn(0f, 1f) }
            .padding(horizontal = AppDimens.ScreenPaddingHorizontal, vertical = AppDimens.SpacingXl),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(Res.string.onboarding_welcome_generating),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics {
                heading()
                liveRegion = LiveRegionMode.Polite
            },
        )
        Spacer(Modifier.height(AppDimens.SpacingSm))
        Text(
            text = stringResource(Res.string.onboarding_try_generating_prompt, prompt),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = if (compact || LocalDensity.current.fontScale >= PROMPT_TWO_LINE_FONT_SCALE) 2 else PROMPT_MAX_LINES,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(AppDimens.SpacingXl))
        val activeLabel = labels[step]
        Column(
            modifier = Modifier
                .widthIn(max = LoaderCardMaxWidth)
                .fillMaxWidth()
                .groupSegment(GroupPosition.Single)
                .padding(vertical = AppDimens.SpacingSm)
                // ONE node: "Gathering ideas, in progress". No live region — the ticks are not pushed.
                .clearAndSetSemantics {
                    contentDescription = activeLabel
                    progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
                },
        ) {
            if (compact) {
                AnimatedContent(
                    targetState = step,
                    transitionSpec = {
                        val spec = if (reduced) tween<Float>(AppMotion.ReducedMotionMillis) else AppMotion.effectsDefaultTween()
                        fadeIn(spec) togetherWith fadeOut(spec)
                    },
                    label = "loaderCompactStep",
                ) { s -> StepRow(labels[s], StepState.Active, animate = !reduced && !probe) }
            } else {
                labels.forEachIndexed { i, label ->
                    val state = when {
                        probe -> StepState.Active
                        i < step -> StepState.Done
                        i == step -> StepState.Active
                        else -> StepState.Pending
                    }
                    StepRow(
                        label = label,
                        state = state,
                        animate = !reduced && !probe,
                        modifier = Modifier.graphicsLayer {
                            alpha = ((entry() - i * ENTRY_STAGGER_MS) / ENTRY_FADE_MS).coerceIn(0f, 1f)
                        },
                    )
                }
            }
        }
        if (probe) {
            // The tallest of the three captions decides the fit.
            Box(Modifier.padding(top = AppDimens.SpacingMd)) {
                AiLoaderCaptions.forEach { SlowCaption(stringResource(it), live = false) }
            }
        } else {
            AnimatedContent(
                targetState = caption,
                transitionSpec = {
                    val spec = if (reduced) tween<Float>(AppMotion.ReducedMotionMillis) else AppMotion.effectsDefaultTween()
                    fadeIn(spec) togetherWith fadeOut(spec)
                },
                label = "loaderCaption",
            ) { level ->
                if (level > 0) {
                    SlowCaption(
                        text = stringResource(AiLoaderCaptions[level - 1]),
                        // Only caption 1 is announced: one every 10 s would be noise (§L2.8).
                        live = level == 1,
                        modifier = Modifier.padding(top = AppDimens.SpacingMd),
                    )
                }
            }
        }
    }
}

@Composable
private fun SlowCaption(text: String, live: Boolean, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = if (live) modifier.semantics { liveRegion = LiveRegionMode.Polite } else modifier,
    )
}

private enum class StepState { Done, Active, Pending }

/**
 * One step: the glyph in a one-line-high box (so it sits on the FIRST line of a wrapped label), the
 * label beside it. Fixed slots — a tick changes glyph and type, never position.
 */
@Composable
private fun StepRow(label: String, state: StepState, animate: Boolean, modifier: Modifier = Modifier) {
    val reduced = LocalReducedMotion.current
    val style = MaterialTheme.typography.bodyLarge
    val lineHeight = with(LocalDensity.current) { style.lineHeight.toDp() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = AppDimens.MinTouchTarget)
            .padding(horizontal = AppDensity.GroupRowPaddingHorizontal, vertical = AppDimens.SpacingMd),
        verticalAlignment = Alignment.Top,
    ) {
        Crossfade(
            targetState = state,
            animationSpec = if (reduced) tween(AppMotion.ReducedMotionMillis) else AppMotion.effectsFastTween(),
            modifier = Modifier.width(AppDensity.RoundCheckboxBox).height(lineHeight),
            label = "loaderStepGlyph",
        ) { s ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                when (s) {
                    StepState.Done -> AppRoundCheckbox(checked = true)
                    StepState.Pending -> AppRoundCheckbox(checked = false)
                    StepState.Active -> LoaderStepGlyph(animate)
                }
            }
        }
        Spacer(Modifier.width(AppDensity.GroupRowGap))
        Text(
            text = label,
            style = if (state == StepState.Active) style.copy(fontWeight = FontWeight.SemiBold) else style,
            color = if (state == StepState.Active) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.weight(1f),
        )
    }
}

/**
 * The active step: an indeterminate ring the size of the checkbox. [animate] false (reduced motion,
 * the fit probe) composes NO progress indicator at all — a hidden one keeps its infinite transition
 * running — but a static `primary` ring.
 */
@Composable
private fun LoaderStepGlyph(animate: Boolean) {
    if (animate) {
        CircularProgressIndicator(
            modifier = Modifier.size(AppDensity.RoundCheckboxSize),
            color = MaterialTheme.colorScheme.primary,
            strokeWidth = LoaderRingStroke,
            trackColor = MaterialTheme.colorScheme.outlineVariant,
            strokeCap = StrokeCap.Round,
        )
    } else {
        Box(
            Modifier
                .size(AppDensity.RoundCheckboxSize)
                .border(LoaderRingStroke, MaterialTheme.colorScheme.primary, CircleShape),
        )
    }
}

/**
 * Previews and screenshot tests only (DESIGN_SPEC §L2.14 `elapsedMsOverride`): pins the loader's
 * clock to this many ms so a snapshot shows a given step / caption. null in the app = live clock.
 */
internal val LocalAiLoaderElapsedOverride = staticCompositionLocalOf<Long?> { null }

/** Measured once per window size: null until the fit probe has run (§L2.7, pitfall 2). */
private class CompactDecision {
    var compact: Boolean? = null
}

private enum class LoaderSlot { Probe, Main }

private val AiLoaderSteps: List<StringResource> = listOf(
    Res.string.onboarding_ai_step_read,
    Res.string.onboarding_ai_step_ideas,
    Res.string.onboarding_ai_step_order,
    Res.string.onboarding_ai_step_magic,
)

private val AiLoaderCaptions: List<StringResource> = listOf(
    Res.string.onboarding_try_generating_slow,
    Res.string.onboarding_ai_slow_longer,
    Res.string.onboarding_ai_slow_thanks,
)

/**
 * The loader's UI timeline (DESIGN_SPEC §L2.5). Pure: the composable feeds it the elapsed time of
 * its frame clock. The last step never completes on the clock; captions need the ViewModel's slow
 * flag (8 s) and then follow at 16 / 26 s without looping.
 */
internal object AiLoaderTimeline {
    const val STEP_COUNT = 4
    private val stepTicks = longArrayOf(1_200L, 2_600L, 4_200L)
    private const val CAPTION_2_MS = 16_000L
    private const val CAPTION_3_MS = 26_000L

    /** Every time at which the visible state can change, ascending. */
    val milestones: List<Long> = stepTicks.toList() + listOf(CAPTION_2_MS, CAPTION_3_MS)

    /** Index of the step in progress, 0..[STEP_COUNT]−1; capped at the last one. */
    fun activeStep(elapsedMs: Long): Int = stepTicks.count { elapsedMs >= it }.coerceAtMost(STEP_COUNT - 1)

    /** 0 = no caption, 1..3 = the caption shown. */
    fun caption(elapsedMs: Long, slow: Boolean): Int = when {
        !slow -> 0
        elapsedMs >= CAPTION_3_MS -> 3
        elapsedMs >= CAPTION_2_MS -> 2
        else -> 1
    }
}

// Fixed sizes without a token (DESIGN_SPEC §2.4 / §3.3).
private val OverlayMaxWidth = 560.dp
private const val PROMPT_MAX_LINES = 3
private const val PROMPT_TWO_LINE_FONT_SCALE = 1.5f

// AI loader v2 (DESIGN_SPEC §L2.4 no-token values, §L2.5 entry).
private val LoaderCardMaxWidth = 400.dp
private val LoaderRingStroke = 2.dp
private const val ENTRY_FADE_MS = 220f
private const val ENTRY_STAGGER_MS = 40f
private const val ENTRY_TOTAL_MS = 340
