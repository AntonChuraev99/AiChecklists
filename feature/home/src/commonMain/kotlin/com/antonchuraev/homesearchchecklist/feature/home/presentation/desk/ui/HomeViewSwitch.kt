package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.desk_view_home
import aichecklists.core.designsystem.generated.resources.desk_view_list
import aichecklists.core.designsystem.generated.resources.desk_view_toggle_a11y
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDeskColors
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTilePalette
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalIsDarkTheme
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomeView
import org.jetbrains.compose.resources.stringResource
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.sin

/**
 * The list ⇄ widgets switch of the Home header: an opening pill. The open view shows glyph + word on
 * an ink thumb, the other one is a bare glyph on the track; while it moves, the three list rows fold
 * into the three tiles of the desk.
 *
 * The width is constant, so nothing beside it moves. Offered less room than the words need, it drops
 * both words ([HomeHeader] keeps a minimum for the title that way); the words stay in semantics.
 *
 * Everything that moves is drawn from [motion] in the draw phase. The two touch areas are laid out by
 * [selected] — the view being opened — so they never travel with the thumb.
 */
@Composable
internal fun HomeViewSwitch(
    selected: HomeView,
    motion: HomeViewMotion,
    onSelect: (HomeView) -> Unit,
    modifier: Modifier = Modifier,
) = CappedFontScale(LABEL_FONT_SCALE_CAP) {
    val scope = rememberCoroutineScope()
    val groupLabel = stringResource(Res.string.desk_view_toggle_a11y)
    val listLabel = stringResource(Res.string.desk_view_list)
    val deskLabel = stringResource(Res.string.desk_view_home)
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelLarge
    val words = remember(measurer, listLabel, deskLabel, labelStyle) {
        listOf(listLabel, deskLabel).map { measurer.measure(it, labelStyle, softWrap = false, maxLines = 1) }
    }
    val dark = LocalIsDarkTheme.current
    val colors = SwitchColors(
        track = MaterialTheme.colorScheme.surfaceContainerHighest,
        thumb = MaterialTheme.colorScheme.onSurface,
        onThumb = MaterialTheme.colorScheme.surfaceContainerLowest,
        resting = MaterialTheme.colorScheme.onSurfaceVariant,
        // The thumb turns light in the dark theme, so the pieces take the deep colour of the same palettes.
        tiles = listOf(AppTilePalette.Blue, AppTilePalette.Amber, AppTilePalette.Green).map { if (dark) it.ground else it.mark },
    )
    Layout(
        content = {
            Side(listLabel, selected == HomeView.Inbox, "desk_view_toggle_list") { onSelect(HomeView.Inbox) }
            Side(deskLabel, selected == HomeView.Desk, "desk_view_toggle_home") { onSelect(HomeView.Desk) }
        },
        modifier = modifier
            .semantics { contentDescription = groupLabel }
            .selectableGroup()
            .pointerInput(motion) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    motion.holdNod()
                    try {
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                        } while (event.changes.any { it.pressed })
                    } finally {
                        motion.dropNod(scope)
                    }
                }
            }
            .drawWithCache {
                val clip = Path()
                onDrawBehind { drawSwitch(motion, words, colors, clip) }
            },
    ) { sides, constraints ->
        val closed = ClosedSide.roundToPx()
        val inset = Inset.roundToPx()
        val wordWidth = words.maxOf { ceil(it.multiParagraph.maxIntrinsicWidth).toInt() }
        val full = (GlyphPad + GlyphWidth + WordGap + WordPad).roundToPx() + wordWidth + closed + inset * 2
        val width = if (full <= constraints.maxWidth) full else closed * 2 + inset * 2
        val open = width - closed - inset * 2
        val listWidth = inset + if (selected == HomeView.Inbox) open else closed
        val height = SwitchHeight.roundToPx()
        val list = sides[0].measure(Constraints.fixed(listWidth, height))
        val desk = sides[1].measure(Constraints.fixed(width - listWidth, height))
        layout(width, height) {
            list.placeRelative(0, 0)
            desk.placeRelative(listWidth, 0)
        }
    }
}

@Composable
private fun Side(label: String, selected: Boolean, tag: String, onClick: () -> Unit) {
    Box(
        Modifier
            .testTag(tag)
            .clip(CircleShape)
            // Tapping the open side does nothing: it is already the answer.
            .selectable(selected = selected, role = Role.RadioButton, onClick = { if (!selected) onClick() })
            .semantics { contentDescription = label },
    )
}

private class SwitchColors(val track: Color, val thumb: Color, val onThumb: Color, val resting: Color, val tiles: List<Color>)

private fun DrawScope.drawSwitch(motion: HomeViewMotion, words: List<TextLayoutResult>, colors: SwitchColors, clip: Path) {
    val one = 1.dp.toPx()
    val inset = Inset.toPx()
    val closed = ClosedSide.toPx()
    val open = size.width - closed - inset * 2
    val rtl = layoutDirection == LayoutDirection.Rtl
    // The whole switch is computed left to right; each rectangle is mirrored on its way out.
    fun box(x: Float, y: Float, w: Float, h: Float, r: Float, color: Color, alpha: Float = 1f, stroke: Float = 0f) = drawRoundRect(
        color = color,
        topLeft = Offset(if (rtl) size.width - x - w else x, y),
        size = Size(w, h),
        cornerRadius = CornerRadius(r),
        style = if (stroke > 0f) Stroke(stroke) else androidx.compose.ui.graphics.drawscope.Fill,
        alpha = alpha,
    )

    box(0f, 0f, size.width, size.height, size.height / 2f, colors.track)

    // Resting glyphs lie on the track and never move; the opaque thumb covers and uncovers them.
    val glyphY = (size.height - GlyphHeight.toPx()) / 2f
    val listX = inset + GlyphPad.toPx()
    val restingTilesX = inset + open + GlyphPad.toPx()
    ListRows.forEach { r ->
        box(listX + r.x * one, glyphY + r.y * one, r.w * one, r.h * one, r.r * one, colors.resting)
        box(listX, glyphY + (r.y - 0.5f) * one, DOT * one, DOT * one, DOT / 2f * one, colors.resting)
    }
    DeskTilesGlyph.forEach { t ->
        val half = OUTLINE / 2f
        box(
            restingTilesX + (t.x + half) * one, glyphY + (t.y + half) * one,
            (t.w - OUTLINE) * one, (t.h - OUTLINE) * one, 2.2f * one, colors.resting, stroke = OUTLINE * one,
        )
    }

    val x0 = (inset + motion.leftEdge * closed).coerceIn(inset, inset + closed)
    val x1 = (inset + open + motion.rightEdge * closed).coerceIn(inset + open, size.width - inset)
    val thumbHeight = size.height - inset * 2
    box(x0, inset, x1 - x0, thumbHeight, thumbHeight / 2f, colors.thumb)

    val reveal = motion.revealAlpha
    val deskX = listX + closed
    val pieces = List(HomeViewMotion.PIECES) { motion.piece(it) }

    // Words roll with the thumb and trail the last piece, so no piece ever crosses a word.
    if (open > closed + one) {
        val p = motion.switchProgress
        val left = if (rtl) size.width - x1 else x0
        clip.rewind()
        clip.addRoundRect(RoundRect(Rect(left, inset, left + x1 - x0, inset + thumbHeight), CornerRadius(thumbHeight / 2f)))
        clipPath(clip) {
            val wordX = lerp(listX, deskX, pieces.max()) + (GlyphWidth + WordGap).toPx()
            val roll = WordRoll.toPx()
            fun word(word: TextLayoutResult, alpha: Float, shift: Float) {
                if (alpha <= 0f) return
                val w = word.size.width
                drawText(
                    word,
                    color = colors.onThumb,
                    topLeft = Offset(if (rtl) size.width - wordX - w else wordX, (size.height - word.size.height) / 2f + shift),
                    alpha = alpha * reveal,
                )
            }
            word(words[0], (1f - p * 3f).coerceIn(0f, 1f), -roll * p)
            word(words[1], (p * 2.2f - 1.2f).coerceIn(0f, 1f), roll * (1f - p))
        }
    }

    pieces.forEachIndexed { i, k ->
        val row = ListRows[i]
        val tile = DeskTilesGlyph[i]
        val kc = k.coerceIn(0f, 1f)
        val x = lerp(listX, deskX, k)
        val y = glyphY - HOP * one * sin(PI.toFloat() * kc)
        val color = AppDeskColors.mix(colors.onThumb, colors.tiles[i], (kc * 1.3f).coerceAtMost(1f))
        box(
            x + lerp(row.x, tile.x, k) * one, y + lerp(row.y, tile.y, k) * one,
            lerp(row.w, tile.w, k) * one, lerp(row.h, tile.h, k) * one, lerp(row.r, tile.r, k) * one,
            color, reveal,
        )
        val dotAlpha = 1f - kc * 2.5f
        if (dotAlpha > 0f) {
            box(
                x + lerp(0f, tile.x + 2f, k) * one, y + lerp(row.y - 0.5f, tile.y + 2f, k) * one,
                DOT * one, DOT * one, DOT / 2f * one, color, dotAlpha * reveal,
            )
        }
    }
}

private class GlyphBox(val x: Float, val y: Float, val w: Float, val h: Float, val r: Float)

/** Three list rows in a 24 × 20 box; each also carries a [DOT] at its start. */
private val ListRows = List(HomeViewMotion.PIECES) { GlyphBox(7f, 1.5f + 7f * it, 17f, 3f, 1.5f) }

/** The desk in the same box: one wide tile over two halves. Row N folds into tile N. */
private val DeskTilesGlyph = listOf(GlyphBox(0f, 0f, 24f, 9f, 3f), GlyphBox(0f, 11f, 11f, 9f, 3f), GlyphBox(13f, 11f, 11f, 9f, 3f))

internal val SwitchHeight = 48.dp
private val ClosedSide = 48.dp
private val Inset = 4.dp
private val GlyphPad = 12.dp
private val GlyphWidth = 24.dp
private val GlyphHeight = 20.dp
private val WordGap = 8.dp
private val WordPad = 14.dp
private val WordRoll = 24.dp
private const val DOT = 4f
private const val OUTLINE = 1.8f
private const val HOP = 4f
private const val LABEL_FONT_SCALE_CAP = 1.3f
