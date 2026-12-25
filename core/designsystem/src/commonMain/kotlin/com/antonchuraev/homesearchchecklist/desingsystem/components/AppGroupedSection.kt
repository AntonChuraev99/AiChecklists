package com.antonchuraev.homesearchchecklist.desingsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDensity
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapeTokens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface

/**
 * Where one row sits inside a grouped section container (redesign B "Soft & tactile").
 *
 * A section is ONE visual container — 24dp corners and a cream fill — but its rows are
 * separate `LazyColumn` items (reorder, swipe, `animateItem`), so a wrapping `Column` / `Card` is
 * impossible. Each item paints its own SEGMENT of the container instead; see [groupSegment].
 */
enum class GroupPosition { Single, First, Middle, Last }

/** Position of the row at [index] in a run of [size] rows. */
fun groupPositionOf(index: Int, size: Int): GroupPosition = when {
    size <= 1 -> GroupPosition.Single
    index <= 0 -> GroupPosition.First
    index >= size - 1 -> GroupPosition.Last
    else -> GroupPosition.Middle
}

/** True when another row of the same section follows. [groupSegment] draws no line there. */
fun GroupPosition.hasDividerBelow(): Boolean =
    this == GroupPosition.First || this == GroupPosition.Middle

/**
 * The clip shape of one segment: outer corners rounded by [corner] on the first / last / single
 * segment, square everywhere else. Exposed so a row's own overlays (swipe slab, arrival highlight)
 * can clip to exactly the same outline.
 */
fun groupSegmentShape(
    position: GroupPosition,
    corner: Dp = AppShapeTokens.GroupCorner,
): Shape = when (position) {
    GroupPosition.Single -> RoundedCornerShape(corner)
    GroupPosition.First -> RoundedCornerShape(topStart = corner, topEnd = corner)
    GroupPosition.Last -> RoundedCornerShape(bottomStart = corner, bottomEnd = corner)
    GroupPosition.Middle -> RectangleShape
}

/**
 * Paints this item as one segment of a section card: the [color] fill, clipped to [groupSegmentShape].
 *
 * No hairline around the card and no line between its rows: the fill and the round corners carry the
 * grouping, and the air inside a row separates it from the next one. Content is clipped to the segment,
 * so ripples and highlights stay inside.
 *
 * Apply it on the STATIC layer of a row (the one that does not translate while the row swipes). Rows
 * inside the card are transparent. A section that lies straight on the page passes [Color.Transparent]:
 * the same rows, the same inset, no card.
 */
@Composable
fun Modifier.groupSegment(
    position: GroupPosition,
    color: Color = AppSurface.card(),
): Modifier = clip(groupSegmentShape(position)).background(color)

/**
 * The air inside a section card, above its first row and below its last one
 * ([AppDensity.GroupEdgePadding]). Put it after [groupSegment]: the card gets taller, so its round
 * corners do not crowd the text.
 */
fun Modifier.groupEdgePadding(position: GroupPosition): Modifier {
    val first = position == GroupPosition.First || position == GroupPosition.Single
    val last = position == GroupPosition.Last || position == GroupPosition.Single
    return padding(
        top = if (first) AppDensity.GroupEdgePadding else 0.dp,
        bottom = if (last) AppDensity.GroupEdgePadding else 0.dp,
    )
}
