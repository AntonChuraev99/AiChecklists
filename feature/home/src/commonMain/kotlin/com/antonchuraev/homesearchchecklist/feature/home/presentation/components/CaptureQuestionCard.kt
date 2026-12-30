package com.antonchuraev.homesearchchecklist.feature.home.presentation.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppElevation
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapeTokens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalIsDarkTheme

/** One answer. @property description what a screen reader says instead of the tile's bare words. */
@Immutable
class QuestionOption(val label: String, val detail: String?, val description: String, val tag: String, val onClick: () -> Unit)

/**
 * The one card that asks something above the capture field or the bottom plate (SPEC first-minutes-2026-12-25,
 * section 4): what is asked, what about, the answers side by side below, the way out always top right. Every
 * question shares it; only the words differ.
 *
 * With large text ([STACK_FONT_SCALE]) every answer is a row of its own, its time at the end, and the way out
 * becomes the last of them: columns break the words, and the wrapped tiles grow taller than the rows.
 *
 * @param caption the subject, one line; the user's own words are cut with an ellipsis. Gisti's own words are not:
 *   they pass a larger [captionMaxLines].
 * @param enabled false while an answer is being written.
 * @param floating it lies over the list, whose rows are cards of the same tone.
 */
@Composable
internal fun CaptureQuestionCard(
    title: String,
    caption: String,
    options: List<QuestionOption>,
    wayOut: String,
    onWayOut: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    floating: Boolean = false,
    captionMaxLines: Int = 1,
) {
    val scheme = MaterialTheme.colorScheme
    val stacked = LocalDensity.current.fontScale >= STACK_FONT_SCALE
    Surface(
        // In the dark theme this is the dock's own tone, and the tiles are one step up from it: over the dock they
        // set the card off, over a list its ring does.
        color = AppSurface.card(),
        shape = AppShapeTokens.Group,
        shadowElevation = if (floating) AppElevation.shadowInLight(AppElevation.FloatingMenu) else 0.dp,
        border = if (floating && LocalIsDarkTheme.current) BorderStroke(1.dp, scheme.outlineVariant) else null,
        modifier = modifier.fillMaxWidth().testTag(CAPTURE_QUESTION_TAG).semantics { isTraversalGroup = true },
    ) {
        // Large text on a short phone: tighter, so that the card stays below the project tabs.
        val edge = if (stacked) AppDimens.SpacingSm else AppDimens.SpacingMd
        val between = if (stacked) AppDimens.SpacingXs else AppDimens.SpacingSm
        Column(Modifier.padding(start = AppDimens.SpacingMd, end = AppDimens.SpacingMd, bottom = edge)) {
            Row {
                Column(
                    Modifier
                        .weight(1f)
                        .padding(start = AppDimens.SpacingXs, top = edge)
                        .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                ) {
                    Text(title, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                    Text(
                        caption,
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                        maxLines = captionMaxLines,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (!stacked) QuietAnswer(wayOut, enabled, onWayOut)
            }
            val gap = Arrangement.spacedBy(between)
            val rows = if (stacked) {
                (options + QuestionOption(wayOut, null, wayOut, CAPTURE_QUESTION_WAY_OUT_TAG, onWayOut)).chunked(1)
            } else {
                listOf(options)
            }
            Column(verticalArrangement = gap, modifier = Modifier.padding(top = between)) {
                rows.forEach { row ->
                    Row(horizontalArrangement = gap, modifier = Modifier.height(IntrinsicSize.Min)) {
                        row.forEach { AnswerTile(it, enabled, stacked, Modifier.weight(1f).fillMaxHeight()) }
                    }
                }
            }
        }
    }
}

/** Read after the answers, though it stands above them. */
@Composable
private fun QuietAnswer(text: String, enabled: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        shape = AppShapeTokens.Pill,
        modifier = Modifier
            .testTag(CAPTURE_QUESTION_WAY_OUT_TAG)
            .semantics { role = Role.Button; traversalIndex = 1f },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget).padding(horizontal = AppDimens.SpacingSm),
        ) {
            Text(text, style = MaterialTheme.typography.labelLarge, modifier = Modifier.alpha(if (enabled) 1f else DISABLED_ALPHA))
        }
    }
}

@Composable
private fun AnswerTile(option: QuestionOption, enabled: Boolean, wide: Boolean, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = option.onClick,
        enabled = enabled,
        color = AppSurface.recessed(),
        contentColor = scheme.onSurface,
        shape = MaterialTheme.shapes.medium,
        modifier = modifier.testTag(option.tag).semantics { role = Role.Button; contentDescription = option.description },
    ) {
        if (wide) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .heightIn(min = AppDimens.MinTouchTarget)
                    .padding(horizontal = AppDimens.SpacingMd)
                    .alpha(if (enabled) 1f else DISABLED_ALPHA)
                    .clearAndSetSemantics {},
            ) {
                Text(option.label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                if (option.detail != null) {
                    Text(option.detail, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                }
            }
            return@Surface
        }
        Column(
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .heightIn(min = 52.dp)
                .padding(horizontal = AppDimens.SpacingXs, vertical = 6.dp)
                .alpha(if (enabled) 1f else DISABLED_ALPHA)
                .clearAndSetSemantics {},
        ) {
            Text(option.label, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
            if (option.detail != null) {
                Text(
                    option.detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

internal const val CAPTURE_QUESTION_TAG = "capture_question"
internal const val CAPTURE_QUESTION_WAY_OUT_TAG = "capture_question_way_out"

/** From here on every answer is a row of its own, and an open dock has no room for the question. */
internal const val STACK_FONT_SCALE = 1.5f
private const val DISABLED_ALPHA = 0.38f
