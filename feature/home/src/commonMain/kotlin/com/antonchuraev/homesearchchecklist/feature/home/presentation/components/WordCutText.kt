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
import androidx.compose.ui.semantics.getTextLayoutResult
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import kotlin.math.ceil

/**
 * What the user wrote, cut after a whole word: "Pick up the parcel from…", not "…from the po…". The platform's
 * ellipsis stops at any letter.
 *
 * @param tail never cut: the time after a task's name ("Buy a gift…, 20:00").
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
    onTextLayout: (TextLayoutResult) -> Unit = {},
) {
    val measurer = rememberTextMeasurer(cacheSize = 2)
    val resolved = LocalTextStyle.current.merge(style)
    var shown by remember { mutableStateOf<TextLayoutResult?>(null) }
    val policy = remember(measurer, text, tail, resolved, maxLines, onTextLayout) {
        WordCutPolicy(measurer, text, tail, resolved, maxLines) {
            shown = it
            onTextLayout(it)
        }
    }
    Layout(
        modifier = modifier
            // A screen reader gets every word.
            .semantics {
                this.text = AnnotatedString(text + tail)
                getTextLayoutResult { results -> shown?.let(results::add) ?: false }
            }
            .drawBehind { shown?.let { drawText(it, color) } },
        measurePolicy = policy,
    )
}

private class WordCutPolicy(
    private val measurer: TextMeasurer,
    private val text: String,
    private val tail: String,
    private val style: TextStyle,
    private val maxLines: Int,
    private val onResult: (TextLayoutResult) -> Unit,
) : MeasurePolicy {

    private fun fit(constraints: Constraints): TextLayoutResult {
        val loose = constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity)
        fun lay(words: String) = measurer.measure(words, style, maxLines = maxLines, constraints = loose)
        val whole = lay(text + tail)
        if (!whole.hasVisualOverflow) return whole
        var result = whole
        cutAtWord(text, whole.getLineEnd(whole.lineCount - 1, visibleEnd = true)) { cut ->
            result = lay(cut + tail)
            !result.hasVisualOverflow
        }
        return result
    }

    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
        val result = fit(constraints)
        onResult(result)
        val width = constraints.constrainWidth(result.size.width)
        return layout(width, constraints.constrainHeight(result.size.height)) {}
    }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        ceil(measurer.measure(text + tail, style).multiParagraph.minIntrinsicWidth).toInt()

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        ceil(measurer.measure(text + tail, style).multiParagraph.maxIntrinsicWidth).toInt()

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
