package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk

/**
 * THE desk packer (FEATURE_SPEC §3): first-fit, row-major, over the 4-column grid.
 *
 * 1. Order: brief placements (`briefSlot` non-null) first in slot order, then the rest by `order`
 *    (ties by id). The caller passes only VISIBLE placements — brief rows only while the brief is on,
 *    a collapsed Next reminder dropped.
 * 2. Render size: [DeskDensity.Large]/[DeskDensity.Huge] turn Small into Wide; the Squares then pair in
 *    list order and an unpaired last Square renders Large (the orphan rule) — with every Small full
 *    width nothing is left to fill the half beside it.
 * 3. Each tile goes to the first origin, scanning rows top-down and columns left-right, where its
 *    cells are free. Origins are even columns only (0 or 2): every width is 2 or 4, and a tile
 *    straddling the middle line would break the two-column rhythm of the design.
 *    A later tile may fill an earlier hole; an earlier tile never moves.
 * 4. Ghost cells count as occupied.
 * 5. Holes: every free 2-wide run in a row from the top through the last occupied row.
 *
 * Pure: no clock, no randomness — same input, same output.
 */
/**
 * The size a tile of [kind] added at [size] will RENDER at on this desk — what the widget gallery must
 * preview. The packer's density rules decide it, and one of them (the orphan Square) depends on
 * the Squares already placed, so the answer is read off a real pack with the new tile appended last,
 * where Add puts it. QA 2026-12-10 frames 15/16: a "Small" Next reminder previewed half-width and
 * landed full-width at fontScale 1.3.
 *
 * @param visible the placements currently packed (`DeskScreenState.Content.pack.tiles[*].placement`).
 */
fun deskPreviewRenderSize(
    visible: List<DeskPlacement>,
    kind: DeskTileKind,
    size: DeskTileSize,
    density: DeskDensity,
    packer: DeskPacker = FirstFitDeskPacker,
): DeskTileSize {
    val legal = kind.legalSize(size)
    val candidate = DeskPlacement(
        id = PREVIEW_TILE_ID,
        kind = kind,
        size = legal,
        order = (visible.maxOfOrNull { it.order } ?: -1) + 1,
    )
    return packer.pack(DeskPackInput(visible + candidate, density))
        .tiles.first { it.placement.id == PREVIEW_TILE_ID }.renderSize
}

/** Never a stored id (Room ids are positive). */
private const val PREVIEW_TILE_ID = -1L

object FirstFitDeskPacker : DeskPacker {

    override fun pack(input: DeskPackInput): DeskPackResult {
        val ordered = input.placements.sortedWith(
            compareBy<DeskPlacement>({ if (it.briefSlot != null) 0 else 1 }, { it.briefSlot ?: 0 }, { it.order }, { it.id }),
        )
        val renderSizes = renderSizes(ordered, input.density)
        val occupied = HashSet<Long>()
        input.ghost?.cells?.let { occupied += it.cellKeys() }

        val tiles = ordered.mapIndexed { index, placement ->
            val size = renderSizes[index]
            val rect = firstFit(size, occupied)
            occupied += rect.cellKeys()
            DeskPackedTile(placement = placement, renderSize = size, cells = rect)
        }

        val ghostBottom = input.ghost?.cells?.let { it.row + it.rows } ?: 0
        val tilesBottom = tiles.maxOfOrNull { it.cells.row + it.cells.rows } ?: 0
        val rowCount = maxOf(ghostBottom, tilesBottom)
        val holes = buildList {
            for (row in 0 until tilesBottom) {
                for (col in 0 until DESK_GRID_COLUMNS step 2) {
                    val rect = DeskCellRect(col, row, 2, 1)
                    if (rect.cellKeys().none { it in occupied }) add(DeskHole(rect))
                }
            }
        }
        return DeskPackResult(tiles = tiles, holes = holes, rowCount = rowCount)
    }

    private fun renderSizes(ordered: List<DeskPlacement>, density: DeskDensity): List<DeskTileSize> {
        val sizes = ordered.map { placement ->
            if (density != DeskDensity.Regular && placement.size == DeskTileSize.Small) DeskTileSize.Wide else placement.size
        }.toMutableList()
        if (density != DeskDensity.Regular) {
            val squares = sizes.indices.filter { sizes[it] == DeskTileSize.Square }
            if (squares.size % 2 == 1) sizes[squares.last()] = DeskTileSize.Large
        }
        return sizes
    }

    private fun firstFit(size: DeskTileSize, occupied: Set<Long>): DeskCellRect {
        var row = 0
        while (true) {
            var col = 0
            while (col + size.cols <= DESK_GRID_COLUMNS) {
                val rect = DeskCellRect(col, row, size.cols, size.rows)
                if (rect.cellKeys().none { it in occupied }) return rect
                col += 2
            }
            row++
        }
    }

    private fun DeskCellRect.cellKeys(): List<Long> = buildList {
        for (r in row until row + rows) for (c in col until col + cols) add(r.toLong() * DESK_GRID_COLUMNS + c)
    }
}
