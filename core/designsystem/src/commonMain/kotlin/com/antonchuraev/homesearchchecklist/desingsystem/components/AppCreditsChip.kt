package com.antonchuraev.homesearchchecklist.desingsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight
import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.credits_display
import aichecklists.core.designsystem.generated.resources.credits_get_more
import aichecklists.core.designsystem.generated.resources.credits_pro_badge
import org.jetbrains.compose.resources.stringResource
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiCloud
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens

/** Geometry of [AppCreditsChip] that a neighbour in the same header row has to match. */
/** Radius of the CTA disc behind Gisti, as a share of his width. */
private const val CtaDiscRadius = 0.6f

object AppCreditsChipDefaults {

    /** Padding above and below the chip's single line. */
    val VerticalPadding: Dp = 6.dp

    /**
     * The chip's drawn height at the current font scale: its one `labelMedium` line or its 16dp icon,
     * whichever is taller, plus [VerticalPadding] twice. 28dp at fontScale 1.0, larger as the font
     * grows.
     *
     * The line is MEASURED, not read off `lineHeight`: at large scales (2.0×) the font's own height
     * outgrows the nonlinearly scaled line height and the text box follows the font.
     *
     * For a control that sits beside the chip and must read as the same height (the Home tab's
     * List | Home switch, owner 2026-12-10).
     */
    @Composable
    fun visualHeight(): Dp {
        val style = MaterialTheme.typography.labelMedium
        val measurer = rememberTextMeasurer(cacheSize = 1)
        val linePx = remember(measurer, style) { measurer.measure("0", style, maxLines = 1).size.height }
        val line = with(LocalDensity.current) { linePx.toDp() }
        return maxOf(line, AppDimens.IconSizeSm) + VerticalPadding * 2
    }
}

/**
 * Shared credit-balance pill chip used across screens that display AI credits.
 *
 * ## Behaviour matrix
 *
 * | credits | isPremium | onClick | Visual |
 * |---------|-----------|---------|--------|
 * | > 0     | false     | any     | cloud + count (primaryContainer bg) |
 * | > 0     | true      | any     | cloud + count (primaryContainer bg) |
 * | ≤ 0     | false     | non-null| "Get More" label (primary bg, onPrimary text) — clickable CTA |
 * | ≤ 0     | false     | null    | Hidden — caller is responsible for not rendering |
 * | ≤ 0     | true      | any     | cloud + 0 (refills next day) |
 *
 * Premium tier has a **300 credits/day** quota, not unlimited — showing ∞ would
 * mislead users into thinking refills are free of any cap.
 *
 * ## Usage
 *
 * Interactive (MainScreen top bar, ChatHeader):
 * ```kotlin
 * AppCreditsChip(
 *     credits = state.aiCredits,
 *     isPremium = state.isPremium,
 *     onClick = { navigate(Paywall) },
 * )
 * ```
 *
 * Read-only (places where you only want the number shown, no navigate):
 * ```kotlin
 * AppCreditsChip(credits = balance, onClick = null)
 * ```
 *
 * ## Token mapping (MD3 Expressive)
 * - Normal: container = `primaryContainer`, content = `onPrimaryContainer` / icon = `primary`
 * - CTA "Get More": container = `primary`, content = `onPrimary`
 *
 * @param credits   Current AI credit balance. Negative values are treated as 0.
 * @param isPremium When true the chip suppresses the "Get More" CTA (premium users
 *                  cannot upgrade further) but still shows the actual credit count —
 *                  premium has a daily 300 credits cap, not unlimited.
 * @param onClick   Navigation/action callback. `null` = chip has no ripple and is not announced
 *                  as a button by TalkBack (read-only display). Pass a lambda to make it tappable.
 * @param modifier  Standard Compose modifier.
 * @param quiet     For a row that already has its own subject (the Home tab's tab row): a neutral fill
 *                  and the bare number in every state (zero included, no "PRO" badge), so the chip never
 *                  competes with a first-run hint. The accessibility label and the tap are the same as in the
 *                  loud form.
 */
@Composable
fun AppCreditsChip(
    credits: Int,
    isPremium: Boolean = false,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    quiet: Boolean = false,
) {
    // Premium users always show ∞; free users show numeric or "Get More" CTA
    val showCta = !isPremium && credits <= 0

    // Token selection — M3 tonal pairing rules:
    //   CTA state: primary / onPrimary (high-emphasis, draws the eye to the upsell)
    //   Normal state: primaryContainer / onPrimaryContainer (lower-emphasis badge)
    val containerColor = if (quiet) {
        MaterialTheme.colorScheme.surfaceContainerHighest
    } else if (showCta) {
        MaterialTheme.colorScheme.primary           // md.sys.color.primary
    } else {
        MaterialTheme.colorScheme.primaryContainer  // md.sys.color.primary-container
    }

    val contentColor = if (quiet) {
        MaterialTheme.colorScheme.onSurface
    } else if (showCta) {
        MaterialTheme.colorScheme.onPrimary         // md.sys.color.on-primary
    } else {
        MaterialTheme.colorScheme.onPrimaryContainer // md.sys.color.on-primary-container
    }

    val iconTint = if (showCta && !quiet) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.primary           // the "PRO" badge on container bg
    }

    // Visual label — terse: bare digit or "Get More" CTA. The chip's icon already
    // signals "AI credits"; repeating the word in text is redundant.
    // Premium has a 300/day quota — show the real count, not ∞.
    val visualLabel = when {
        showCta && !quiet -> stringResource(Res.string.credits_get_more)
        else    -> credits.coerceAtLeast(0).toString()
    }

    // Full accessibility label for TalkBack — keeps the noun ("5 credits" /
    // "Get more") so screen readers announce meaning, not bare digits.
    val a11yLabel = when {
        showCta   -> stringResource(Res.string.credits_get_more)
        isPremium -> stringResource(Res.string.credits_pro_badge) + ", " +
            stringResource(Res.string.credits_display, credits.coerceAtLeast(0))
        else      -> stringResource(Res.string.credits_display, credits.coerceAtLeast(0))
    }

    val chipModifier = modifier
        .clip(RoundedCornerShape(16.dp))            // full-pill shape — MD3 shape.full
        .background(containerColor)
        .then(
            if (onClick != null) {
                Modifier
                    .clickable(onClick = onClick)
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = a11yLabel
                    }
            } else {
                Modifier.semantics(mergeDescendants = true) {
                    contentDescription = a11yLabel
                }
            }
        )
        .padding(horizontal = AppDimens.SpacingMd, vertical = AppCreditsChipDefaults.VerticalPadding)

    Row(
        modifier = chipModifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingXs),
    ) {
        // Premium badge — "PRO" leads the chip (before the icon + count) for premium users,
        // when not in the Get-More CTA state. Bold + primary tint = small brand badge.
        // The quiet form drops the badge: beside the Home tab's tabs its width cuts the open tab's name at
        // 320dp with large text. A screen reader still says it.
        if (isPremium && !showCta && !quiet) {
            Text(
                text = stringResource(Res.string.credits_pro_badge),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = iconTint,
            )
        }
        // Decorative — the label is the semantic content. 20dp wide = 15dp of layout, inside the 16dp
        // the chip's height is computed from. Gisti is blue: on the blue CTA chip he needs a disc in
        // the on-colour behind him (drawn, so the chip keeps its size).
        GistiCloud(
            width = 20.dp,
            modifier = if (showCta && !quiet) {
                Modifier.drawBehind { drawCircle(iconTint, radius = size.width * CtaDiscRadius) }
            } else {
                Modifier
            },
        )
        Text(
            text = visualLabel,
            style = MaterialTheme.typography.labelMedium,
            color = contentColor,
        )
    }
}
