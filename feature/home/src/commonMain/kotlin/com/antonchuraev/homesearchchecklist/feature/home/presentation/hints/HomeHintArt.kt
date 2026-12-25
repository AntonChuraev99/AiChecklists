package com.antonchuraev.homesearchchecklist.feature.home.presentation.hints

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiCloud
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTilePalette

/** The picture of a hint. Decorative: it has no semantics. */
@Composable
internal fun HomeHintArt(id: HomeHintId, modifier: Modifier = Modifier) {
    if (id == HomeHintId.Cloud) {
        // The hint is about the cloud itself: the same face as on the plate below.
        Box(modifier, contentAlignment = Alignment.Center) { GistiCloud(width = 40.dp) }
        return
    }
    val line = MaterialTheme.colorScheme.onSurfaceVariant
    val ink = MaterialTheme.colorScheme.onSurface
    Canvas(modifier) {
        // Every number below is on a 48 x 48 grid.
        val side = size.minDimension
        withTransform({
            translate((size.width - side) / 2f, (size.height - side) / 2f)
            scale(side / GRID, side / GRID, Offset.Zero)
        }) {
            when (id) {
                HomeHintId.Switch -> drawListBesideTiles(line)
                HomeHintId.Add -> drawPlaceForOneMore(line, ink)
                HomeHintId.Phone -> drawPhoneWithToday(line)
                HomeHintId.Cloud -> Unit
            }
        }
    }
}

/** Four list lines next to three tiles of the same height. */
private fun DrawScope.drawListBesideTiles(line: Color) {
    repeat(4) { box(line, 2f, 6f + it * 32f / 3f, 17f, 4f, 2f) }
    box(AppTilePalette.Blue.ground, 24f, 6f, 22f, 16.5f, 5f)
    box(AppTilePalette.Peach.ground, 24f, 25.5f, 9.5f, 16.5f, 4f)
    box(AppTilePalette.Green.ground, 36.5f, 25.5f, 9.5f, 16.5f, 4f)
}

/** Three tiles and a dashed fourth with a plus. */
private fun DrawScope.drawPlaceForOneMore(line: Color, ink: Color) {
    box(AppTilePalette.Blue.ground, 2f, 6f, 20.5f, 16.5f, 5f)
    box(AppTilePalette.Amber.ground, 25.5f, 6f, 20.5f, 16.5f, 5f)
    box(AppTilePalette.Peach.ground, 2f, 25.5f, 20.5f, 16.5f, 5f)
    // Its outline is 59.1 long: eleven whole dashes, so there is no seam.
    drawRoundRect(
        line,
        Offset(26.5f, 26.5f),
        Size(18.5f, 14.5f),
        CornerRadius(4f),
        style = Stroke(2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f, 2.375f))),
    )
    drawLine(ink, Offset(35.75f, 30.25f), Offset(35.75f, 37.25f), 2f, StrokeCap.Round)
    drawLine(ink, Offset(32.25f, 33.75f), Offset(39.25f, 33.75f), 2f, StrokeCap.Round)
}

/** A phone whose home screen holds one big widget over a row of app icons. */
private fun DrawScope.drawPhoneWithToday(line: Color) {
    box(line, 11f, 2f, 26f, 44f, 6f)
    box(AppTilePalette.Blue.soft, 13f, 4f, 22f, 40f, 4f)
    box(AppTilePalette.Blue.ground, 15f, 9f, 18f, 16f, 4f)
    box(AppTilePalette.Paper, 24f, 11f, 7f, 12f, 2f)
    repeat(3) { box(AppTilePalette.Blue.onPaperSoft, 16f + it * 6f, 35f, 4f, 4f, 1.4f) }
}

private fun DrawScope.box(color: Color, x: Float, y: Float, width: Float, height: Float, corner: Float) =
    drawRoundRect(color, Offset(x, y), Size(width, height), CornerRadius(corner))

private const val GRID = 48f
