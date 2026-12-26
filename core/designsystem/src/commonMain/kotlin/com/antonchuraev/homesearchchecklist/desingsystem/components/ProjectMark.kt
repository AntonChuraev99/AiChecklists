package com.antonchuraev.homesearchchecklist.desingsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import com.antonchuraev.homesearchchecklist.desingsystem.theme.GistiColors

/**
 * A project's mark: a tile of [size], a circle below 40dp and a rounded square from 40dp.
 *
 * | chosen | drawn |
 * |---|---|
 * | emoji and colour | emoji on the colour's pale tint |
 * | emoji only | emoji on the recessed surface |
 * | colour only | the solid colour, with [content] on it |
 * | nothing | [showAuto]: the automatic solid of [autoKey], with [content]; else no node at all |
 *
 * @param plainWhenUnset a project the user never styled gets a quiet tile instead of an automatic colour,
 *   so in a list only chosen colours stand out.
 *
 * [content] (a count, a letter) inherits the on-colour and a size tied to [size], not to the font
 * scale: the tile is fixed, so a scaled glyph would be cut. Decorative: the name beside it speaks.
 */
@Composable
fun ProjectMark(
    colorIndex: Int?,
    emoji: String?,
    autoKey: Long,
    modifier: Modifier = Modifier,
    size: Dp = ProjectMarkDefaults.Size,
    showAuto: Boolean = true,
    plainWhenUnset: Boolean = false,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val glyph = emoji?.takeIf { it.isNotBlank() }
    if (glyph == null && colorIndex == null && !showAuto) return
    val plain = plainWhenUnset && glyph == null && colorIndex == null
    val fill = when {
        plain -> AppSurface.recessed()
        glyph == null -> GistiColors.projectSolid(autoKey, colorIndex)
        colorIndex != null -> GistiColors.projectTint(autoKey, colorIndex)
        else -> AppSurface.recessed()
    }
    val shape = if (size < ProjectMarkDefaults.SquareFrom) {
        CircleShape
    } else {
        RoundedCornerShape(size * ProjectMarkDefaults.CornerFraction)
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(size).clip(shape).background(fill),
    ) {
        if (glyph != null) {
            EmojiGlyph(glyph, size * ProjectMarkDefaults.EmojiFraction)
        } else {
            val text = fixedSp(size * ProjectMarkDefaults.TextFraction)
            val line = fixedSp(size * (ProjectMarkDefaults.TextFraction * 1.2f))
            CompositionLocalProvider(LocalContentColor provides if (plain) MaterialTheme.colorScheme.onSurfaceVariant else GistiColors.onSolid) {
                ProvideTextStyle(
                    MaterialTheme.typography.titleLarge.copy(
                        fontSize = text,
                        lineHeight = line,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                    ),
                ) { content() }
            }
        }
    }
}

/**
 * The mark of a project tab: a 24dp emoji tile, else a 10dp dot of the chosen colour, else nothing.
 * A project the user never styled stays unmarked (owner: no automatic dots in tabs).
 */
@Composable
fun ProjectMarkInline(
    colorIndex: Int?,
    emoji: String?,
    modifier: Modifier = Modifier,
) {
    when {
        !emoji.isNullOrBlank() ->
            ProjectMark(colorIndex, emoji, autoKey = 0L, modifier = modifier, size = ProjectMarkDefaults.TabSize)
        colorIndex != null -> Dot(colorIndex, ProjectMarkDefaults.DotSize, modifier)
    }
}

/** The mark inside a caption line: a bare 14dp emoji, else an 8dp dot, else nothing. */
@Composable
fun ProjectMarkCaption(
    colorIndex: Int?,
    emoji: String?,
    modifier: Modifier = Modifier,
) {
    when {
        !emoji.isNullOrBlank() -> EmojiGlyph(emoji, ProjectMarkDefaults.CaptionEmojiSize, modifier)
        colorIndex != null -> Dot(colorIndex, ProjectMarkDefaults.CaptionDotSize, modifier)
    }
}

/** Sizing for [ProjectMark], [ProjectMarkInline] and [ProjectMarkCaption]. */
object ProjectMarkDefaults {
    val Size: Dp = 60.dp
    val TabSize: Dp = 24.dp
    val DotSize: Dp = 10.dp
    val CaptionEmojiSize: Dp = 14.dp
    val CaptionDotSize: Dp = 8.dp
    val SquareFrom: Dp = 40.dp
    const val CornerFraction: Float = 0.3f
    const val EmojiFraction: Float = 0.56f
    const val TextFraction: Float = 0.4f
}

/** The theme-aware hue: the deep fill would sink into the dark page. */
@Composable
private fun Dot(colorIndex: Int, size: Dp, modifier: Modifier) {
    Box(modifier.size(size).background(GistiColors.paletteContent(colorIndex.mod(GistiColors.ProjectColorCount)), CircleShape))
}

/** A dp size as sp, so the font scale does not apply. */
@Composable
private fun fixedSp(size: Dp): TextUnit = with(LocalDensity.current) { size.toSp() }

@Composable
private fun EmojiGlyph(emoji: String, size: Dp, modifier: Modifier = Modifier) {
    Text(
        text = emoji,
        fontSize = fixedSp(size),
        lineHeight = fixedSp(size * 1.2f),
        maxLines = 1,
        softWrap = false,
        modifier = modifier.clearAndSetSemantics {},
    )
}
