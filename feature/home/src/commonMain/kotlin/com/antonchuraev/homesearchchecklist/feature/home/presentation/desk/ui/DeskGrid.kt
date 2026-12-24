package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import aichecklists.core.designsystem.generated.resources.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.ParentDataModifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import com.antonchuraev.homesearchchecklist.desingsystem.theme.GistiColors
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskCellRect
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskHole
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPackedTile
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTagOutcome
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileTag
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DESK_GRID_COLUMNS
import org.jetbrains.compose.resources.stringResource

/**
 * The desk grid: a custom [Layout] that places every child at the cells [DeskPackedTile.cells] says —
 * nothing here decides WHERE a tile goes, the packer did (FEATURE_SPEC §3).
 *
 * The things that overflow a tile's bounds — the voice tags and the resize handle (DESIGN_SPEC §13
 * trap 1) — are children of THIS layout, positioned from the tile's rect, so no tile clip can cut them.
 *
 * Geometry (§1.1): 4 columns, [DeskGutter] between them, row unit [rowUnit]. `col = (W − 3·8) / 4`;
 * at 360dp that is 76 → Small 160×88, Square 160×184.
 *
 * @param rowOffset rows subtracted from every rect — edit mode draws the user's tiles without the
 *   brief rows above them.
 * @param handleTileId the selected tile in edit mode; its bottom-end corner gets the resize handle.
 * @param edgeAllowance how far past the grid's end edge the handle's 48dp target may reach (the page
 *   padding) — the target is clamped to it so it never leaves the window.
 */
@Composable
internal fun DeskGrid(
    tiles: List<DeskPackedTile>,
    rowUnit: Dp,
    modifier: Modifier = Modifier,
    rowOffset: Int = 0,
    hints: List<DeskHole> = emptyList(),
    ghost: DeskCellRect? = null,
    tags: List<DeskTileTag> = emptyList(),
    handleTileId: Long? = null,
    edgeAllowance: Dp = DeskPagePadding,
    handle: @Composable (DeskPackedTile) -> Unit = {},
    tile: @Composable (DeskPackedTile) -> Unit,
) {
    val byId = tiles.associateBy { it.placement.id }
    fun DeskCellRect.shift() = copy(row = row - rowOffset)
    Layout(
        modifier = modifier,
        content = {
            // A hole above the first drawn row lies in rows this grid does not show (the brief collapsed
            // in edit mode): shifted, it would land over whatever sits above the grid.
            hints.filter { it.cells.row >= rowOffset }.forEach { hole ->
                DeskHintSlot(hole.cells.cols >= DESK_GRID_COLUMNS, Modifier.then(GridSlot(hole.cells.shift(), SlotRole.Cell)))
            }
            if (ghost != null) DeskGhostSlot(Modifier.then(GridSlot(ghost.shift(), SlotRole.Cell)))
            tiles.forEach { packed ->
                androidx.compose.runtime.key(packed.placement.id) {
                    Box(Modifier.then(GridSlot(packed.cells.shift(), SlotRole.Cell))) { tile(packed) }
                }
            }
            tags.forEach { tag ->
                val target = byId[tag.tileId] ?: return@forEach
                DeskTileTagChip(tag, Modifier.then(GridSlot(target.cells.shift(), SlotRole.Tag)))
            }
            val selected = handleTileId?.let { byId[it] }
            if (selected != null) {
                ResizeHandleDisc(Modifier.then(GridSlot(selected.cells.shift(), SlotRole.HandleDisc)))
                Box(Modifier.then(GridSlot(selected.cells.shift(), SlotRole.HandleTarget))) { handle(selected) }
            }
        },
    ) { measurables, constraints ->
        val gutter = DeskGutter.roundToPx()
        val unit = rowUnit.roundToPx()
        val width = constraints.maxWidth
        val colW = (width - gutter * (DESK_GRID_COLUMNS - 1)) / DESK_GRID_COLUMNS
        val rows = tiles.maxOfOrNull { it.cells.row + it.cells.rows - rowOffset } ?: 0
        val ghostRows = ghost?.let { it.row + it.rows - rowOffset } ?: 0
        val totalRows = maxOf(rows, ghostRows)
        val height = if (totalRows == 0) 0 else totalRows * unit + (totalRows - 1) * gutter
        fun x(c: DeskCellRect) = c.col * (colW + gutter)
        fun y(c: DeskCellRect) = c.row * (unit + gutter)
        fun w(c: DeskCellRect) = c.cols * colW + (c.cols - 1) * gutter
        fun h(c: DeskCellRect) = c.rows * unit + (c.rows - 1) * gutter
        val target48 = 48.dp.roundToPx()
        val allowance = edgeAllowance.roundToPx()

        val placed = measurables.map { m ->
            val slot = m.parentData as GridSlot
            val c = slot.rect
            when (slot.role) {
                SlotRole.Cell -> Triple(m.measure(Constraints.fixed(w(c), h(c))), x(c), y(c))
                SlotRole.Tag -> {
                    val p = m.measure(Constraints(maxWidth = w(c)))
                    Triple(p, x(c) + w(c) - p.width - 12.dp.roundToPx(), y(c) - p.height / 2)
                }
                SlotRole.HandleDisc -> {
                    val p = m.measure(Constraints())
                    Triple(p, x(c) + w(c) - p.width / 2, y(c) + h(c) - p.height / 2)
                }
                SlotRole.HandleTarget -> {
                    val p = m.measure(Constraints.fixed(target48, target48))
                    val cornerX = x(c) + w(c) - target48 / 2
                    Triple(p, cornerX.coerceAtMost(width + allowance - target48), y(c) + h(c) - target48 / 2)
                }
            }
        }
        layout(width, height) {
            placed.forEach { (p, px, py) -> p.placeRelative(px, py) }
        }
    }
}

private enum class SlotRole { Cell, Tag, HandleDisc, HandleTarget }

private class GridSlot(val rect: DeskCellRect, val role: SlotRole) : ParentDataModifier {
    override fun Density.modifyParentData(parentData: Any?): Any = this@GridSlot
}

/** Dashed `outline` @ 70%, 16dp corners: "Drop a small widget here" — shown only while dragging (§3.10). */
@Composable
private fun DeskHintSlot(wide: Boolean, modifier: Modifier) {
    val color = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
    Box(
        modifier.dashedBorder(color, TileCorner),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            stringResource(if (wide) Res.string.desk_edit_hint_wide else Res.string.desk_edit_hint_small),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 12.dp),
        )
    }
}

/** The freed space a resize holds for 2 s — dashed `aiStart` (§5.5 / §6). */
@Composable
private fun DeskGhostSlot(modifier: Modifier) {
    Box(modifier.dashedBorder(GistiColors.aiStart, TileCorner))
}

private fun Modifier.dashedBorder(color: Color, radius: Dp): Modifier = drawBehind {
    val stroke = 1.5.dp.toPx()
    drawRoundRect(
        color = color,
        topLeft = androidx.compose.ui.geometry.Offset(stroke / 2, stroke / 2),
        size = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke),
        cornerRadius = CornerRadius(radius.toPx()),
        style = Stroke(width = stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
    )
}

/** "③ Smaller": card, 1dp `aiStart`, 16dp numbered badge + `labelSmall` outcome (§5.5). */
@Composable
private fun DeskTileTagChip(tag: DeskTileTag, modifier: Modifier) {
    val word = stringResource(
        when (tag.outcome) {
            DeskTagOutcome.New -> Res.string.desk_tag_new
            DeskTagOutcome.Smaller -> Res.string.desk_tag_smaller
            DeskTagOutcome.Bigger -> Res.string.desk_tag_bigger
            DeskTagOutcome.Moved -> Res.string.desk_tag_moved
            DeskTagOutcome.Removed -> Res.string.desk_tag_removed
        },
    )
    val a11y = stringResource(Res.string.desk_tag_a11y, tag.number, word)
    Row(
        modifier
            .clearAndSetSemantics { contentDescription = a11y }
            .background(AppSurface.card(), RoundedCornerShape(12.dp))
            .border(1.dp, GistiColors.aiStart, RoundedCornerShape(12.dp))
            .padding(start = 4.dp, end = 8.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(16.dp).background(GistiColors.aiStart, CircleShape), contentAlignment = Alignment.Center) {
            Text(tag.number.toString(), style = MaterialTheme.typography.labelSmall, color = Color.White, maxLines = 1)
        }
        Spacer(Modifier.width(4.dp))
        Text(word, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
    }
}

/** 24dp `primary` disc, `OpenInFull` 14, 2dp `ground` ring — centred on the tile corner (§5.2). */
@Composable
private fun ResizeHandleDisc(modifier: Modifier) {
    Box(
        modifier
            .size(28.dp)
            .background(AppSurface.ground(), CircleShape)
            .padding(2.dp)
            .background(MaterialTheme.colorScheme.primary, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Outlined.OpenInFull, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(14.dp))
    }
}

/** The corner of `AppDeskShapes.Tile`: a drop hint is the outline of the tile it waits for. */
private val TileCorner = 24.dp
