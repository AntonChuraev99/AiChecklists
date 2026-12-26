package com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.components

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.back
import aichecklists.core.designsystem.generated.resources.onboarding_have_account
import aichecklists.core.designsystem.generated.resources.onboarding_progress_a11y
import aichecklists.core.designsystem.generated.resources.onboarding_skip
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppMotion
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapeTokens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapes
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import org.jetbrains.compose.resources.stringResource

/**
 * The corners of the first screen: the way in for someone who already has lists, and the way past.
 *
 * @param skipEnabled apart from [enabled]: Skip answers while words are being recognised.
 */
@Composable
internal fun FirstTaskTopBar(
    canSignIn: Boolean,
    isSigningIn: Boolean,
    isSkipPending: Boolean,
    enabled: Boolean,
    skipEnabled: Boolean,
    onSignIn: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = AppDimens.MinTouchTarget)
            .padding(horizontal = AppDimens.SpacingXs),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (canSignIn) {
            CornerButton(
                text = stringResource(Res.string.onboarding_have_account),
                busy = isSigningIn,
                enabled = enabled && !isSigningIn,
                onClick = onSignIn,
                modifier = Modifier.weight(1f, fill = false).testTag("onboarding_have_account"),
            )
        } else {
            Spacer(Modifier.weight(1f))
        }
        CornerButton(
            text = stringResource(Res.string.onboarding_skip),
            busy = isSkipPending,
            spinnerFirst = true,
            enabled = skipEnabled,
            onClick = onSkip,
            modifier = Modifier.testTag("onboarding_skip"),
        )
    }
}

/** @param spinnerFirst the spinner stands on the side away from the window's edge, so that the words stay put. */
@Composable
private fun CornerButton(
    text: String,
    busy: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
    spinnerFirst: Boolean = false,
) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled || busy) 1f else DISABLED_ALPHA)
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(SKIP_FONT_SCALE_CAP)),
    ) {
        Row(
            modifier = modifier
                .heightIn(min = AppDimens.MinTouchTarget)
                .clip(AppShapeTokens.Pill)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .padding(horizontal = AppDimens.SpacingMd),
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (busy && spinnerFirst) CornerSpinner(color)
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = color,
                maxLines = 2,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (busy && !spinnerFirst) CornerSpinner(color)
        }
    }
}

/** With a track: a ring at any moment of the turn, not a speck. */
@Composable
private fun CornerSpinner(color: Color) = CircularProgressIndicator(
    color = color,
    trackColor = color.copy(alpha = 0.25f),
    strokeWidth = 2.dp,
    modifier = Modifier.size(16.dp),
)

/**
 * The bar of every screen but the first (DESIGN_SPEC §1.1): ← · 2-segment progress · Skip, the example without
 * the progress ([stepCount] 0). The progress sits
 * in a WEIGHTED centre slot, not absolutely centred: at RU × fontScale 2.0 "Пропустить" is wide enough
 * that an absolutely centred bar would touch it.
 */
@Composable
internal fun OnboardingTopBar(
    stepIndex: Int,
    stepCount: Int,
    enabled: Boolean,
    onBack: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = AppDimens.MinTouchTarget)
            .padding(horizontal = AppDimens.SpacingXs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack, enabled = enabled) {
            // Explicit tint: the onboarding root is a plain Box, not a Surface, so the inherited
            // content colour would be black on the dark page.
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(Res.string.back),
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else DISABLED_ALPHA),
            )
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            if (stepCount > 0) StepProgress(current = stepIndex, count = stepCount)
        }
        SkipButton(enabled = enabled, onClick = onSkip)
    }
}

/**
 * The bar of the questions after the first task: Back, three segments in the middle of the screen, Skip.
 *
 * @param segment how many of the three are filled; 0 = the last screen, with neither progress nor Skip.
 */
@Composable
internal fun PathTopBar(segment: Int, enabled: Boolean, onBack: () -> Unit, onSkip: () -> Unit, modifier: Modifier = Modifier) {
    val progress: @Composable () -> Unit = {
        if (segment > 0) StepProgress(segment, PATH_SEGMENTS, inactive = MaterialTheme.colorScheme.outlineVariant)
    }
    // A large Skip would reach the middle: the progress then takes what is left.
    val isLarge = LocalDensity.current.fontScale > PROGRESS_CENTRED_UP_TO
    Box(modifier.fillMaxWidth().heightIn(min = AppDimens.MinTouchTarget), contentAlignment = Alignment.Center) {
        Row(Modifier.fillMaxWidth().padding(horizontal = AppDimens.SpacingXs), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, enabled = enabled) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(Res.string.back),
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else DISABLED_ALPHA),
                )
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { if (isLarge) progress() }
            if (segment > 0) {
                CornerButton(
                    text = stringResource(Res.string.onboarding_skip),
                    busy = false,
                    enabled = enabled,
                    onClick = onSkip,
                    modifier = Modifier.testTag("onboarding_skip"),
                )
            }
        }
        if (!isLarge) progress()
    }
}

/** Two 24×4dp segments; a segment is filled once its step is reached. One a11y node: "Step 1 of 2". */
@Composable
internal fun StepProgress(
    current: Int,
    count: Int,
    modifier: Modifier = Modifier,
    inactive: Color = MaterialTheme.colorScheme.outline.copy(alpha = INACTIVE_ALPHA),
) {
    val description = stringResource(Res.string.onboarding_progress_a11y, current, count)
    val active = MaterialTheme.colorScheme.primary
    val reduced = LocalReducedMotion.current
    Row(
        modifier = modifier.clearAndSetSemantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(SegmentGap),
    ) {
        repeat(count) { i ->
            val filled by animateFloatAsState(if (i < current) 1f else 0f, if (reduced) snap() else AppMotion.effectsDefault)
            Box(
                Modifier
                    .size(SegmentWidth, SegmentHeight)
                    .clip(AppShapes.extraSmall)
                    .background(if (filled < 1f) inactive else active)
                    .drawBehind {
                        if (filled <= 0f || filled >= 1f) return@drawBehind
                        val run = size.width * filled
                        drawRect(active, topLeft = Offset(if (layoutDirection == LayoutDirection.Rtl) size.width - run else 0f, 0f), size = size.copy(width = run))
                    },
            )
        }
    }
}

/**
 * "Skip ›" with a 48dp hit zone (the old row was 36dp). Its label is capped at [SKIP_FONT_SCALE_CAP]:
 * the bar has ~270dp for back + progress + Skip at 320dp, and an uncapped RU label at 2.0 eats the
 * progress slot whole.
 */
@Composable
private fun SkipButton(enabled: Boolean, onClick: () -> Unit) {
    val label = stringResource(Res.string.onboarding_skip)
    val color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else DISABLED_ALPHA)
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(SKIP_FONT_SCALE_CAP)),
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = AppDimens.MinTouchTarget)
                .clip(AppShapeTokens.Pill)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .padding(start = AppDimens.SpacingMd, end = AppDimens.SpacingXs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = label, style = MaterialTheme.typography.bodyLarge, color = color, maxLines = 1)
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

private val SegmentWidth = 24.dp
private val SegmentHeight = 4.dp
private val SegmentGap = 6.dp
private const val PATH_SEGMENTS = 3
private const val PROGRESS_CENTRED_UP_TO = 1.3f
private const val INACTIVE_ALPHA = 0.28f
private const val DISABLED_ALPHA = 0.38f
private const val SKIP_FONT_SCALE_CAP = 1.5f
