package com.antonchuraev.homesearchchecklist.feature.home.presentation.components

import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.getTextLayoutResult
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * What the user wrote, cut after a whole word: "Pick up the parcel from…", not "…from the po…". The platform's
 * ellipsis stops at any letter.
 *
 * @param tail never cut: the time after a task's name ("Buy a gift…, 20:00").
 * @param mark stands right after the last word, on its line, and wraps with it; never cut (the star).
 * @param markSize the room [mark] takes, its gap from the word included.
 * @param onTextLayout called while the text is measured, like the one of `Text`.
 */
@Composable
internal fun WordCutText(
    text: String,
    style: TextStyle,
    color: Color,
    maxLines: Int,
    modifier: Modifier = Modifier,
    tail: String = "",
    mark: (@Composable () -> Unit)? = null,
    markSize: DpSize = DpSize.Zero,
    onTextLayout: (TextLayoutResult) -> Unit = {},
) = WordCutText(remember(text) { AnnotatedString(text) }, style, color, maxLines, modifier, tail, mark, markSize, onTextLayout)

/** The same for a text with spans of its own (a coloured link). */
@Composable
internal fun WordCutText(
    text: AnnotatedString,
    style: TextStyle,
    color: Color,
    maxLines: Int,
    modifier: Modifier = Modifier,
    tail: String = "",
    mark: (@Composable () -> Unit)? = null,
    markSize: DpSize = DpSize.Zero,
    onTextLayout: (TextLayoutResult) -> Unit = {},
) {
    val measurer = rememberTextMeasurer(cacheSize = 2)
    val resolved = LocalTextStyle.current.merge(style)
    var shown by remember { mutableStateOf<TextLayoutResult?>(null) }
    val density = LocalDensity.current
    val room = remember(mark != null, markSize, density) {
        if (mark == null) null else with(density) { Placeholder(markSize.width.toSp(), markSize.height.toSp(), PlaceholderVerticalAlign.TextCenter) }
    }
    val policy = remember(measurer, text, tail, resolved, maxLines, room, onTextLayout) {
        WordCutPolicy(measurer, text, tail, resolved, maxLines, room) {
            shown = it
            onTextLayout(it)
        }
    }
    Layout(
        content = { mark?.invoke() },
        modifier = modifier
            // A screen reader gets every word.
            .semantics {
                this.text = text + AnnotatedString(tail)
                getTextLayoutResult { results -> shown?.let(results::add) ?: false }
            }
            .drawBehind { shown?.let { drawText(it, color) } },
        measurePolicy = policy,
    )
}

private class WordCutPolicy(
    private val measurer: TextMeasurer,
    private val text: AnnotatedString,
    private val tail: String,
    private val style: TextStyle,
    private val maxLines: Int,
    private val room: Placeholder?,
    private val onResult: (TextLayoutResult) -> Unit,
) : MeasurePolicy {

    private fun fit(constraints: Constraints): TextLayoutResult {
        val loose = constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity)
        val whole = lay(text, maxLines, loose)
        if (!whole.hasVisualOverflow) return whole
        var result = whole
        cutAtWord(text.text, whole.getLineEnd(whole.lineCount - 1, visibleEnd = true)) { cut ->
            // The cut is a start of the text and "…": keep the spans of that start.
            val words = text.subSequence(0, cut.length - ELLIPSIS.length) + AnnotatedString(ELLIPSIS)
            result = lay(words, maxLines, loose)
            !result.hasVisualOverflow
        }
        return result
    }

    private fun lay(words: AnnotatedString, maxLines: Int = Int.MAX_VALUE, constraints: Constraints = Constraints()): TextLayoutResult {
        val end = words + AnnotatedString(tail)
        if (room == null) return measurer.measure(end, style, maxLines = maxLines, constraints = constraints)
        // The joiner keeps the mark on the line of the last word; a done task's line does not cross it.
        val marked = end + AnnotatedString(WORD_JOINER + MARK_CHAR, SpanStyle(textDecoration = TextDecoration.None))
        val at = AnnotatedString.Range(room, marked.length - MARK_CHAR.length, marked.length)
        return measurer.measure(marked, style, maxLines = maxLines, constraints = constraints, placeholders = listOf(at))
    }

    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
        val result = fit(constraints)
        onResult(result)
        val width = constraints.constrainWidth(result.size.width)
        val markAt = result.placeholderRects.firstOrNull()
        val mark = measurables.firstOrNull()?.measure(Constraints())
        return layout(width, constraints.constrainHeight(result.size.height)) {
            if (mark != null && markAt != null) {
                mark.place((markAt.right - mark.width).roundToInt(), (markAt.center.y - mark.height / 2f).roundToInt())
            }
        }
    }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        ceil(lay(text).multiParagraph.minIntrinsicWidth).toInt()

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        ceil(lay(text).multiParagraph.maxIntrinsicWidth).toInt()

    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
        fit(Constraints(maxWidth = width)).size.height

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
        minIntrinsicHeight(measurables, width)
}

/**
 * The longest start of [text] that ends with a whole word and [fits] with "…" after it. Only a link and the
 * like ([LongWord]) is cut inside: it is often all there is. A "to" or "из" left hanging goes too.
 *
 * @param from nothing past this index can be shown.
 */
internal fun cutAtWord(text: String, from: Int, fits: (String) -> Boolean): String {
    val limit = from.coerceIn(0, text.length)
    var end = if (limit < text.length && text[limit].isWhitespace()) limit else text.lastIndexOf(' ', (limit - 1).coerceAtLeast(0))
    while (end > 0) {
        val dropped = text.indexOf(' ', end + 1).let { if (it < 0) text.length else it } - end - 1
        if (dropped > LongWord) break
        val cut = text.take(end).withoutHangingWord().ended()
        if (fits(cut)) return cut
        end = text.lastIndexOf(' ', end - 1)
    }
    for (length in limit downTo 1) {
        val cut = text.take(length).ended()
        if (fits(cut)) return cut
    }
    return ELLIPSIS
}

private fun String.withoutHangingWord(): String {
    val space = trimEnd().lastIndexOf(' ')
    val last = substring(space + 1)
    return if (space > 0 && last.length <= 2 && last.all(Char::isLetter)) take(space).withoutHangingWord() else this
}

private fun String.ended() = trimEnd { it.isWhitespace() || it in ",.;:!?-–—" } + ELLIPSIS

private const val LongWord = 20
private const val ELLIPSIS = "\u2026"
private const val WORD_JOINER = "\u2060"
private const val MARK_CHAR = "\uFFFD"
