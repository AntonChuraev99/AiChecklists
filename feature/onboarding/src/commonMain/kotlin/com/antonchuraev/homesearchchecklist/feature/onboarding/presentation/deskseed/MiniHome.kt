package com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.deskseed

import aichecklists.core.designsystem.generated.resources.*
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppAccent
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppMotion
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTileColors
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTilePalette
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import kotlin.math.PI
import kotlin.math.sin
import org.jetbrains.compose.resources.stringResource

/** What a mini tile draws beside its name: the same object as the real tile, in miniature. */
enum class MiniHomeObject { Day, Pad, Capture, Folder, Week }

/**
 * One named tile of the onboarding mini Home (DESIGN_SPEC §5.7). [wide] spans the row; two non-wide
 * tiles share one. [rows] is 1 or 2 mini row units (38dp each, 5dp gap). [colors] is the field it has on Home.
 */
@Immutable
data class MiniHomeTile(
    val title: String,
    val line: String? = null,
    val wide: Boolean,
    val rows: Int,
    val picture: MiniHomeObject,
    val colors: AppTileColors,
)

/**
 * The mini Home preview shared by Q1 ("Your Home will start with") and Q2 ("On Home"): named mini
 * tiles that update per tap, in the same order the seed packs them (FEATURE_SPEC §9).
 */
@Composable
fun MiniHome(tiles: List<MiniHomeTile>, modifier: Modifier = Modifier, description: String? = null) {
    val shape = RoundedCornerShape(20.dp)
    val reduced = LocalReducedMotion.current
    Column(
        modifier
            .fillMaxWidth()
            .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier)
            .background(AppSurface.recessed(), shape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .then(if (reduced) Modifier else Modifier.animateContentSize(AppMotion.spatialDefaultAs()))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(MiniGap),
    ) {
        var i = 0
        while (i < tiles.size) {
            val tile = tiles[i]
            if (tile.wide) {
                MiniTile(tile, Modifier.fillMaxWidth())
                i++
            } else {
                val next = tiles.getOrNull(i + 1)?.takeIf { !it.wide }
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(MiniGap)) {
                    MiniTile(tile, Modifier.weight(1f).fillMaxHeight())
                    if (next != null) MiniTile(next, Modifier.weight(1f).fillMaxHeight()) else Spacer(Modifier.weight(1f))
                }
                i += if (next != null) 2 else 1
            }
        }
    }
}

@Composable
private fun MiniTile(tile: MiniHomeTile, modifier: Modifier) {
    val c = tile.colors
    val h = MiniRow * tile.rows + MiniGap * (tile.rows - 1)
    Box(modifier.heightIn(min = h).clip(MiniShape).background(c.ground)) {
        when (tile.picture) {
            MiniHomeObject.Day -> Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).heightIn(min = h).padding(5.dp)) {
                Column(Modifier.weight(0.42f).fillMaxHeight().padding(start = 8.dp, end = 10.dp, top = 3.dp)) {
                    MiniTitle(tile.title)
                    Spacer(Modifier.weight(1f))
                    Canvas(Modifier.fillMaxWidth().height(34.dp)) { drawDay(c) }
                }
                Box(
                    Modifier.weight(0.58f).fillMaxHeight().background(AppTilePalette.Paper, RoundedCornerShape(9.dp)).padding(horizontal = 10.dp, vertical = 6.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (tile.line != null) {
                        Text(
                            tile.line,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = c.onPaper,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    } else {
                        Canvas(Modifier.fillMaxSize()) { drawLines(c, rows = 3) }
                    }
                }
            }
            MiniHomeObject.Pad -> Column(Modifier.fillMaxSize().heightIn(min = h).padding(start = 11.dp, end = 11.dp, top = 6.dp)) {
                MiniTitle(tile.title)
                Spacer(Modifier.weight(1f))
                Canvas(Modifier.fillMaxWidth().padding(top = 5.dp).height(40.dp)) { drawPad(c) }
            }
            MiniHomeObject.Capture -> MiniLow(tile.title, h) { Canvas(Modifier.size(width = 96.dp, height = 26.dp)) { drawCapture() } }
            MiniHomeObject.Folder -> MiniLow(tile.title, h) { Canvas(Modifier.size(width = 30.dp, height = 24.dp)) { drawFolder() } }
            MiniHomeObject.Week -> MiniLow(tile.title, h) { Canvas(Modifier.size(width = 104.dp, height = 24.dp)) { drawWeek(c) } }
        }
    }
}

/** A one-row tile: its name, its object at the end. */
@Composable
private fun MiniLow(title: String, height: Dp, picture: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = height).padding(start = 13.dp, end = 11.dp, top = 5.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        MiniTitle(title, Modifier.weight(1f).padding(end = 8.dp))
        picture()
    }
}

@Composable
private fun MiniTitle(text: String, modifier: Modifier = Modifier) = Text(
    text,
    style = MaterialTheme.typography.labelLarge,
    fontWeight = FontWeight.SemiBold,
    color = AppTilePalette.Ink,
    maxLines = 2,
    overflow = TextOverflow.Ellipsis,
    modifier = modifier,
)

/** The day's path with the sun low on it. */
private fun DrawScope.drawDay(c: AppTileColors) {
    val u = density
    val base = size.height - u
    fun at(f: Float) = Offset(6 * u + (size.width - 12 * u) * f, base - (size.height - 8 * u) * sin(PI.toFloat() * f))
    fun path(a: Float, b: Float) = Path().apply {
        for (i in 0..24) at(a + (b - a) * i / 24).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) }
    }
    drawPath(path(SunAt, 1f), c.dim, style = Stroke(1.75f * u, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.5f * u, 4.5f * u))))
    drawPath(path(0f, SunAt), c.mark, style = Stroke(2f * u, cap = StrokeCap.Round))
    drawLine(c.soft, Offset(u, base), Offset(size.width - u, base), 1.5f * u, StrokeCap.Round)
    drawCircle(AppTilePalette.Sun, 5f * u, at(SunAt))
}

/** Open rings with a line of writing each, ruled. */
private fun DrawScope.drawLines(c: AppTileColors, rows: Int, inset: Float = 0f) {
    val u = density
    val step = size.height / rows
    for (i in 0 until rows) {
        val y = step * (i + 0.5f)
        if (i > 0) drawLine(AppTilePalette.PaperLine, Offset(0f, step * i), Offset(size.width, step * i), u)
        drawCircle(c.onPaperSoft, 3.5f * u, Offset(inset + 4.5f * u, y), style = Stroke(1.5f * u))
        val from = inset + 14 * u
        drawLine(c.onPaperSoft, Offset(from, y), Offset(from + (size.width - from - inset) * LineShare[i % LineShare.size], y), 2.5f * u, StrokeCap.Round, alpha = 0.55f)
    }
}

/** The ring pad, running off the tile's foot. */
private fun DrawScope.drawPad(c: AppTileColors) {
    val u = density
    val top = 4 * u
    drawRoundRect(AppTilePalette.Paper, Offset(0f, top), Size(size.width, size.height), CornerRadius(7 * u))
    val rings = 6
    for (i in 0 until rings) {
        val x = 12 * u + (size.width - 24 * u) * i / (rings - 1)
        drawCircle(c.ground, 1.75f * u, Offset(x, top + 3.5f * u))
        drawLine(c.mark, Offset(x, u), Offset(x, top + 3 * u), 2f * u, StrokeCap.Round)
    }
    inset(0f, top + 6 * u, 0f, 0f) { drawLines(c, rows = 2, inset = 9 * u) }
}

/** A snapshot, a sheet, a link. */
private fun DrawScope.drawCapture() {
    val u = density
    val h = size.height
    val r = CornerRadius(4 * u)
    drawRoundRect(AppTilePalette.Paper, Offset.Zero, Size(38 * u, h), r)
    clipRect(3 * u, 3 * u, 35 * u, h - 6 * u) {
        drawRect(AppTilePalette.PhotoSky)
        drawCircle(AppTilePalette.Sun, 2.5f * u, Offset(27 * u, 8 * u))
        drawPath(
            Path().apply {
                moveTo(3 * u, h)
                lineTo(3 * u, 15 * u)
                lineTo(13 * u, 8 * u)
                lineTo(24 * u, 16 * u)
                lineTo(29 * u, 13 * u)
                lineTo(35 * u, 17 * u)
                lineTo(35 * u, h)
                close()
            },
            AppTilePalette.PhotoHills,
        )
    }
    val pink = AppTilePalette.Pink
    val x = 44 * u
    val fold = 6 * u
    drawPath(
        Path().apply {
            moveTo(x + 3 * u, 0f)
            lineTo(x + 20 * u - fold, 0f)
            lineTo(x + 20 * u, fold)
            lineTo(x + 20 * u, h - 3 * u)
            quadraticTo(x + 20 * u, h, x + 17 * u, h)
            lineTo(x + 3 * u, h)
            quadraticTo(x, h, x, h - 3 * u)
            lineTo(x, 3 * u)
            quadraticTo(x, 0f, x + 3 * u, 0f)
            close()
        },
        pink.mark,
    )
    for (i in 0..1) drawLine(pink.tick, Offset(x + 4 * u, (12 + i * 5) * u), Offset(x + (15 - i * 3) * u, (12 + i * 5) * u), 1.75f * u, StrokeCap.Round)
    val centre = Offset(83 * u, h / 2)
    drawCircle(AppTilePalette.Green.mark, h / 2, centre)
    rotate(-45f, centre) {
        for (dx in listOf(-7.5f, -0.5f)) {
            drawRoundRect(
                AppTilePalette.Green.onPaper,
                Offset(centre.x + dx * u, centre.y - 2.5f * u),
                Size(8 * u, 5 * u),
                CornerRadius(2.5f * u),
                style = Stroke(1.5f * u),
            )
        }
    }
}

private fun DrawScope.drawFolder() {
    val u = density
    val r = CornerRadius(4 * u)
    drawRoundRect(AppTilePalette.FolderDone, Offset.Zero, Size(15 * u, 12 * u), r)
    drawRoundRect(AppTilePalette.FolderRest, Offset(0f, 4 * u), Size(size.width, size.height - 4 * u), r)
    clipRect(right = size.width * 0.45f) { drawRoundRect(AppTilePalette.FolderDone, Offset(0f, 4 * u), Size(size.width, size.height - 4 * u), r) }
}

private fun DrawScope.drawWeek(c: AppTileColors) {
    val u = density
    val step = size.width / WeekBricks.size
    WeekBricks.forEachIndexed { day, count ->
        val color = if (day == 0) AppTilePalette.Paper else c.dim
        if (count == 0) {
            drawLine(color, Offset(step * day + 2 * u, size.height - u), Offset(step * (day + 1) - 2 * u, size.height - u), 2 * u, StrokeCap.Round)
        }
        for (i in 0 until count) {
            drawRoundRect(color, Offset(step * day + 1.5f * u, size.height - (i + 1) * 8 * u + 1.5f * u), Size(step - 3 * u, 6.5f * u), CornerRadius(2 * u))
        }
    }
}

private val MiniRow = 38.dp
private val MiniGap = 5.dp
private val MiniShape = RoundedCornerShape(14.dp)
private const val SunAt = 0.3f
private val LineShare = listOf(0.8f, 0.55f, 0.68f)
private val WeekBricks = listOf(3, 2, 1, 0, 2, 1, 0)

/**
 * The mini tiles the seed will place (FEATURE_SPEC §9): the hero, one Example per pick, Quick capture.
 * No picks → the default layout (hero, Quick capture, Projects, Week ahead).
 *
 * @param heroTitle "Today" or "Tomorrow" (Q2 follows the chosen day).
 * @param heroLine the own item, "Return library books · 09:00" (Q2 only).
 */
@Composable
fun miniHomeTiles(
    picks: List<OnboardingCategory>,
    heroTitle: String = stringResource(Res.string.desk_tile_today),
    heroLine: String? = null,
): List<MiniHomeTile> {
    val hero = MiniHomeTile(heroTitle, heroLine, wide = true, rows = 2, picture = MiniHomeObject.Day, colors = AppTilePalette.Blue)
    val capture = MiniHomeTile(stringResource(Res.string.desk_capture_title), wide = true, rows = 1, picture = MiniHomeObject.Capture, colors = AppTilePalette.Graphite)
    if (picks.isEmpty()) {
        return listOf(
            hero,
            capture,
            MiniHomeTile(stringResource(Res.string.desk_tile_projects), wide = false, rows = 1, picture = MiniHomeObject.Folder, colors = AppTilePalette.Amber),
            MiniHomeTile(stringResource(Res.string.desk_tile_week), wide = true, rows = 1, picture = MiniHomeObject.Week, colors = AppTilePalette.Lilac),
        )
    }
    return listOf(hero) + picks.map {
        // Every list has a hue of its own on Home; which one is known only once it is created.
        val accent = AppAccent.entries[it.ordinal % AppAccent.entries.size]
        MiniHomeTile(stringResource(it.starterRes), wide = false, rows = 2, picture = MiniHomeObject.Pad, colors = AppTilePalette.of(accent))
    } + capture
}
