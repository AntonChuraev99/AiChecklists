package com.antonchuraev.homesearchchecklist.feature.voicecall.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import kotlin.math.min


/**
 * Text that shows a window of at most [maxLines] lines anchored to the BOTTOM: the tail of a partial
 * utterance, or (with [anchorChar]) the line being spoken plus the next one. Older lines leave
 * upward under a 16dp fade. When the parent gives less height than the window, the bottom stays
 * visible and the top is cut — the current phrase is never the part that disappears.
 *
 * The window is computed in the layout phase from the text layout, so a moving [anchorChar] only
 * re-lays out this node.
 */
@Composable
fun BottomWindowText(
    text: AnnotatedString,
    style: TextStyle,
    color: Color,
    maxLines: Int,
    modifier: Modifier = Modifier,
    anchorChar: Int? = null,
    textAlign: TextAlign = TextAlign.Start,
) {
    val layoutHolder = remember { arrayOfNulls<TextLayoutResult>(1) }
    val fadeFromTop = remember { mutableIntStateOf(0) }
    Box(
        modifier = modifier
            .clipToBounds()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                if (fadeFromTop.intValue > 0) {
                    val fade = VoiceCallDefaults.TranscriptFade.toPx()
                    drawRect(
                        brush = Brush.verticalGradient(0f to Color.Transparent, fade / size.height to Color.Black),
                        blendMode = BlendMode.DstIn,
                    )
                }
            },
    ) {
        Text(
            text = text,
            style = style,
            color = color,
            textAlign = textAlign,
            onTextLayout = { layoutHolder[0] = it },
            modifier = Modifier.layout { measurable, constraints ->
                val placeable = measurable.measure(constraints.copy(maxHeight = Constraints.Infinity))
                val result = layoutHolder[0]
                if (result == null || result.lineCount == 0) {
                    val h = min(placeable.height, constraints.maxHeight)
                    return@layout layout(placeable.width, h) { placeable.place(0, h - placeable.height) }
                }
                val n = result.lineCount
                val anchorLine = anchorChar
                    ?.let { result.getLineForOffset(it.coerceIn(0, text.length)) }
                    ?: (n - 1)
                val window = transcriptWindow(n, anchorLine, maxLines)
                val start = window.first
                val top = result.getLineTop(start)
                val bottom = result.getLineBottom(window.last)
                val windowH = (bottom - top).toInt()
                val h = min(windowH, constraints.maxHeight)
                // A cut top (window start > 0, or the parent gave less than the window) gets the fade.
                fadeFromTop.intValue = if (start > 0 || h < windowH) 1 else 0
                val y = -(bottom.toInt() - h)
                layout(placeable.width, h) { placeable.place(0, y) }
            },
        )
    }
}

/**
 * Gisti's reply as large captions: the spoken part in full ink, the rest dimmed.
 *
 * @param who the author line above the text.
 */
@Composable
fun ReplyCaptions(who: String, spoken: String, pending: String, large: Boolean, modifier: Modifier = Modifier) {
    val spokenColor = MaterialTheme.colorScheme.onSurface
    val pendingColor = AppCallColors.onGround(PENDING_INK)
    val text = remember(spoken, pending, spokenColor, pendingColor) {
        buildAnnotatedString {
            withStyle(SpanStyle(color = spokenColor)) { append(spoken) }
            withStyle(SpanStyle(color = pendingColor)) { append(pending) }
        }
    }
    CaptionBlock(
        who = who,
        text = text,
        large = large,
        maxLines = CAPTION_MAX_LINES,
        anchorChar = spoken.length,
        // Not a live region: TTS already says it, and a growing text would be re-announced.
        modifier = modifier.clearAndSetSemantics { contentDescription = spoken + pending },
    )
}

/** What the user is saying (its tail) or has just said, in the same large type. */
@Composable
fun UserCaptions(who: String, text: String, large: Boolean, modifier: Modifier = Modifier) = CaptionBlock(
    who = who,
    text = AnnotatedString(text),
    large = large,
    maxLines = PARTIAL_MAX_LINES,
    anchorChar = null,
    modifier = modifier,
)

@Composable
private fun CaptionBlock(
    who: String,
    text: AnnotatedString,
    large: Boolean,
    maxLines: Int,
    anchorChar: Int?,
    modifier: Modifier,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingXs)) {
        FontScaleCap {
            Text(
                text = who,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        val style = if (large) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge
        FontScaleCap(VoiceCallDefaults.CaptionFontScaleCap) {
            BottomWindowText(
                text = text,
                style = style.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = maxLines,
                anchorChar = anchorChar,
                modifier = Modifier.weight(1f, fill = false).fillMaxWidth(),
            )
        }
    }
}

private const val CAPTION_MAX_LINES = 4
private const val PARTIAL_MAX_LINES = 3
private const val PENDING_INK = 0.68f
