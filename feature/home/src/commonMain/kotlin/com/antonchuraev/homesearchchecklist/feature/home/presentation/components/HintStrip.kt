package com.antonchuraev.homesearchchecklist.feature.home.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiCloud
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapeTokens

/**
 * The one line Gisti may say above a list: its face, a short sentence and one blue button (SPEC
 * lighter-screens-2026-12-25, "Morning"). A tap on the sentence opens the rest: the details, the other
 * answers and the way to put it away. Never two strips at a time.
 *
 * The button stands beside the sentence while that keeps room for a readable column; otherwise, and from
 * [WrapFontScale] on, it goes below. Neither text is ever cut: the strip grows. The one exception is a task's
 * name, see [tail].
 *
 * @param tail what must stay after a [text] the user wrote: ", 20:00". Such a text is cut after a whole word.
 * @param onHide also a TalkBack action of the sentence, so that hiding takes no trip through the details.
 */
@Composable
internal fun HintStrip(
    text: String,
    action: String,
    onAction: () -> Unit,
    onDetails: () -> Unit,
    detailsLabel: String,
    onHide: () -> Unit,
    hideLabel: String,
    modifier: Modifier = Modifier,
    tail: String? = null,
    art: @Composable () -> Unit = { GistiCloud(width = ArtSize) },
) {
    val wraps = LocalDensity.current.fontScale >= WrapFontScale
    Layout(
        contents = listOf(
            { Box(contentAlignment = Alignment.Center) { art() } },
            {
                Box(
                    contentAlignment = Alignment.CenterStart,
                    modifier = Modifier
                        .testTag("inbox_strip_details")
                        .clip(AppShapeTokens.Group)
                        .clickable(role = Role.Button, onClickLabel = detailsLabel, onClick = onDetails)
                        .semantics { customActions = listOf(CustomAccessibilityAction(hideLabel) { onHide(); true }) }
                        .heightIn(min = AppDimens.MinTouchTarget)
                        // The round corners of the press must not cut the letters.
                        .padding(horizontal = TextInset, vertical = AppDimens.SpacingXs),
                ) {
                    val style = MaterialTheme.typography.bodyLarge
                    val ink = MaterialTheme.colorScheme.onSurface
                    if (tail == null) {
                        Text(text, style = style, color = ink)
                    } else {
                        WordCutText(text, style, ink, maxLines = if (wraps) TaskLinesWrapped else TaskLines, tail = tail)
                    }
                }
            },
            { StripButton(action, onAction, Modifier.testTag("inbox_strip_action")) },
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag(HINT_STRIP_TAG)
            .background(MaterialTheme.colorScheme.primaryContainer, AppShapeTokens.Group)
            .padding(start = 10.dp, top = AppDimens.SpacingXs, end = AppDimens.SpacingXs, bottom = AppDimens.SpacingXs),
    ) { (arts, texts, buttons), constraints ->
        val gap = (10.dp - TextInset).roundToPx()
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val face = arts.first().measure(loose)
        val textStart = face.width + gap
        val button = buttons.first()
        val beside = constraints.maxWidth - textStart - gap - button.maxIntrinsicWidth(constraints.maxHeight)
        // The longest word must fit too, or it would be broken in the middle.
        val words = texts.first().minIntrinsicWidth(constraints.maxHeight)
        val inline = !wraps && beside >= maxOf((TextBasis * fontScale + TextInset * 2).roundToPx(), words)
        val textWidth = if (inline) beside else (constraints.maxWidth - textStart).coerceAtLeast(0)
        val sentence = texts.first().measure(loose.copy(minWidth = textWidth, maxWidth = textWidth))
        val pill = button.measure(loose.copy(maxWidth = if (inline) loose.maxWidth else (textWidth - TextInset.roundToPx()).coerceAtLeast(0)))
        val firstRow = maxOf(face.height, sentence.height)
        val height = if (inline) maxOf(firstRow, pill.height) else firstRow + pill.height + WrappedBottom.roundToPx()
        layout(constraints.maxWidth, height) {
            val row = if (inline) height else firstRow
            face.placeRelative(0, (row - face.height) / 2)
            sentence.placeRelative(textStart, (row - sentence.height) / 2)
            if (inline) {
                pill.placeRelative(constraints.maxWidth - pill.width, (row - pill.height) / 2)
            } else {
                pill.placeRelative(textStart + TextInset.roundToPx(), firstRow)
            }
        }
    }
}

@Composable
private fun StripButton(text: String, onClick: () -> Unit, modifier: Modifier) {
    Surface(
        onClick = onClick,
        shape = AppShapeTokens.Pill,
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        modifier = modifier,
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .heightIn(min = AppDimens.MinTouchTarget)
                .padding(horizontal = AppDimens.SpacingLg, vertical = AppDimens.SpacingSm),
        ) {
            Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
        }
    }
}

internal const val HINT_STRIP_TAG = "inbox_hint_strip"

private val ArtSize = 40.dp

/** The narrowest column the sentence accepts beside the button, at font scale 1. */
private val TextBasis = 100.dp
private val TextInset = 8.dp

/** Under a button on a row of its own, so that it does not sit on the strip's edge. */
private val WrappedBottom = 6.dp
private const val WrapFontScale = 1.5f
private const val TaskLines = 2
private const val TaskLinesWrapped = 3
