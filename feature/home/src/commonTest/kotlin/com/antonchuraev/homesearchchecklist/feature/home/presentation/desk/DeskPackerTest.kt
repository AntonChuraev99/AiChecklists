package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * FEATURE_SPEC §3 / §13 `DeskPackerTest`: first-fit, row-major, deterministic.
 *
 * Run:
 *   ./gradlew :feature:home:testAndroidHostTest --tests "com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPackerTest"
 */
class DeskPackerTest {

    private val packer = FirstFitDeskPacker

    /** desk-active, Regular: the worked example of §3. */
    @Test
    fun deskActive_workedExample() {
        val tiles = listOf(
            p(1, DeskTileKind.Today, DeskTileSize.Large, brief = 0),
            p(2, DeskTileKind.NextReminder, DeskTileSize.Square, brief = 1),
            p(3, DeskTileKind.Progress, DeskTileSize.Small, brief = 2),
            p(4, DeskTileKind.Projects, DeskTileSize.Small, order = 3),
            p(5, DeskTileKind.QuickCapture, DeskTileSize.Wide, order = 4),
        )

        val r = packer.pack(DeskPackInput(tiles, DeskDensity.Regular))

        assertEquals(DeskCellRect(0, 0, 4, 2), r.cellsOf(1))
        assertEquals(DeskCellRect(0, 2, 2, 2), r.cellsOf(2))
        assertEquals(DeskCellRect(2, 2, 2, 1), r.cellsOf(3))
        assertEquals(DeskCellRect(2, 3, 2, 1), r.cellsOf(4), "Projects fills the hole beside the brief")
        assertEquals(DeskCellRect(0, 4, 4, 1), r.cellsOf(5))
        assertEquals(5, r.rowCount)
        assertEquals(emptyList(), r.holes)
    }

    /** Width never changes packing: the function has no width input at all; density does. */
    @Test
    fun density_changesPacking_sameDensitySameOutput() {
        val tiles = listOf(
            p(1, DeskTileKind.Progress, DeskTileSize.Small, order = 0),
            p(2, DeskTileKind.Projects, DeskTileSize.Small, order = 1),
        )
        val regularA = packer.pack(DeskPackInput(tiles, DeskDensity.of(1.0f)))
        val regularB = packer.pack(DeskPackInput(tiles, DeskDensity.of(1.0f)))
        val huge = packer.pack(DeskPackInput(tiles, DeskDensity.of(1.5f)))

        assertEquals(regularA, regularB)
        assertNotEquals(regularA, huge)
        assertEquals(DeskCellRect(2, 0, 2, 1), regularA.cellsOf(2), "two Smalls share a row at Regular")
        assertEquals(DeskTileSize.Wide, huge.tiles[1].renderSize, "Small → Wide at Huge")
        assertEquals(DeskCellRect(0, 1, 4, 1), huge.cellsOf(2))
        assertEquals(DeskTileSize.Small, huge.tiles[1].placement.size, "the stored size is untouched")
    }

    @Test
    fun laterSmall_fillsAnEarlierHole_earlierTileNeverMoves() {
        val tiles = listOf(
            p(1, DeskTileKind.Progress, DeskTileSize.Small, order = 0),
            p(2, DeskTileKind.QuickCapture, DeskTileSize.Wide, order = 1),
            p(3, DeskTileKind.Projects, DeskTileSize.Small, order = 2),
        )

        val r = packer.pack(DeskPackInput(tiles, DeskDensity.Regular))

        assertEquals(DeskCellRect(0, 0, 2, 1), r.cellsOf(1))
        assertEquals(DeskCellRect(0, 1, 4, 1), r.cellsOf(2))
        assertEquals(DeskCellRect(2, 0, 2, 1), r.cellsOf(3), "the later Small fills the hole above the Wide")
    }

    /**
     * Emulator frame 04k: Projects resized to Large. The cell under the brief's Progress (beside the
     * tall Next reminder) is 2 wide; every later tile is 4 wide, so nothing can back-fill it — and an
     * earlier tile never moves (§3.3). The hole is the spec's result, reported for the drag hint.
     */
    @Test
    fun frame04k_projectsLarge_holeBesideTallReminder_isUnavoidable() {
        val tiles = listOf(
            p(1, DeskTileKind.Today, DeskTileSize.Large, brief = 0),
            p(2, DeskTileKind.NextReminder, DeskTileSize.Square, brief = 1),
            p(3, DeskTileKind.Progress, DeskTileSize.Small, brief = 2),
            p(10, DeskTileKind.QuickCapture, DeskTileSize.Wide, order = 3),
            p(11, DeskTileKind.Projects, DeskTileSize.Large, order = 4),
        )

        val r = packer.pack(DeskPackInput(tiles, DeskDensity.Regular))

        assertEquals(DeskCellRect(0, 4, 4, 1), r.cellsOf(10))
        assertEquals(DeskCellRect(0, 5, 4, 2), r.cellsOf(11))
        assertEquals(listOf(DeskHole(DeskCellRect(2, 3, 2, 1))), r.holes)
    }

    /** The same desk with Projects Small (frame 03a): the later Small back-fills that hole. */
    @Test
    fun frame03a_projectsSmall_backFillsTheHoleBesideTheTallReminder() {
        val tiles = listOf(
            p(1, DeskTileKind.Today, DeskTileSize.Large, brief = 0),
            p(2, DeskTileKind.NextReminder, DeskTileSize.Square, brief = 1),
            p(3, DeskTileKind.Progress, DeskTileSize.Small, brief = 2),
            p(10, DeskTileKind.QuickCapture, DeskTileSize.Wide, order = 3),
            p(11, DeskTileKind.Projects, DeskTileSize.Small, order = 4),
        )

        val r = packer.pack(DeskPackInput(tiles, DeskDensity.Regular))

        assertEquals(DeskCellRect(2, 3, 2, 1), r.cellsOf(11))
        assertEquals(emptyList(), r.holes)
    }

    /** A Small never sits right while its left neighbour cell in the same row is free. */
    @Test
    fun small_takesTheLeftCell_whenItIsFree() {
        val tiles = listOf(
            p(1, DeskTileKind.QuickCapture, DeskTileSize.Wide, order = 0),
            p(2, DeskTileKind.Projects, DeskTileSize.Small, order = 1),
        )

        assertEquals(DeskCellRect(0, 1, 2, 1), packer.pack(DeskPackInput(tiles, DeskDensity.Regular)).cellsOf(2))
    }

    @Test
    fun hole_isReported_whenNoLaterTileFits() {
        val tiles = listOf(
            p(1, DeskTileKind.Progress, DeskTileSize.Small, order = 0),
            p(2, DeskTileKind.QuickCapture, DeskTileSize.Wide, order = 1),
        )

        val r = packer.pack(DeskPackInput(tiles, DeskDensity.Regular))

        assertEquals(listOf(DeskHole(DeskCellRect(2, 0, 2, 1))), r.holes)
    }

    @Test
    fun huge_orphanSquare_rendersLarge_pairedSquaresStay() {
        val three = listOf(
            p(1, DeskTileKind.NextReminder, DeskTileSize.Square, order = 0),
            p(2, DeskTileKind.Checklist, DeskTileSize.Square, order = 1),
            p(3, DeskTileKind.Progress, DeskTileSize.Square, order = 2),
        )

        val r = packer.pack(DeskPackInput(three, DeskDensity.Huge))

        assertEquals(listOf(DeskTileSize.Square, DeskTileSize.Square, DeskTileSize.Large), r.tiles.map { it.renderSize })
        assertEquals(DeskCellRect(2, 0, 2, 2), r.cellsOf(2), "the pair shares the rows")
        assertEquals(DeskCellRect(0, 2, 4, 2), r.cellsOf(3))
        assertTrue(r.holes.isEmpty())
    }

    /** At 1.3× every Small is full width, so nothing can stand beside a lone Square: it takes the row. */
    @Test
    fun large_loneSquare_leavesNoEmptyHalf_aPairStays() {
        val brief = listOf(
            p(1, DeskTileKind.Today, DeskTileSize.Large, brief = 0),
            p(2, DeskTileKind.NextReminder, DeskTileSize.Square, brief = 1),
            p(3, DeskTileKind.Progress, DeskTileSize.Small, brief = 2),
            p(4, DeskTileKind.Projects, DeskTileSize.Small, order = 3),
        )

        val lone = packer.pack(DeskPackInput(brief, DeskDensity.Large))
        val pair = packer.pack(DeskPackInput(brief + p(5, DeskTileKind.Checklist, DeskTileSize.Square, order = 4), DeskDensity.Large))

        assertEquals(DeskCellRect(0, 2, 4, 2), lone.cellsOf(2))
        assertEquals(emptyList(), lone.holes)
        assertEquals(DeskCellRect(0, 2, 2, 2), pair.cellsOf(2))
        assertEquals(DeskCellRect(2, 2, 2, 2), pair.cellsOf(5), "the later Square stands beside it")
        assertEquals(emptyList(), pair.holes)
    }

    @Test
    fun ghost_blocksCells_untilRemoved() {
        val tiles = listOf(
            p(1, DeskTileKind.Today, DeskTileSize.Wide, order = 0),
            p(2, DeskTileKind.QuickCapture, DeskTileSize.Wide, order = 1),
        )
        // Today just shrank Large → Wide: its old second row is held.
        val ghost = DeskGhost(tileId = 1, cells = DeskCellRect(0, 1, 4, 1))

        val held = packer.pack(DeskPackInput(tiles, DeskDensity.Regular, ghost))
        val closed = packer.pack(DeskPackInput(tiles, DeskDensity.Regular))

        assertEquals(DeskCellRect(0, 2, 4, 1), held.cellsOf(2), "the freed row stays empty for 2 s")
        assertEquals(DeskCellRect(0, 1, 4, 1), closed.cellsOf(2), "then the pack closes up")
    }

    @Test
    fun briefTiles_comeFirst_inSlotOrder_whateverTheirStoredOrder() {
        val tiles = listOf(
            p(10, DeskTileKind.QuickCapture, DeskTileSize.Wide, order = 0),
            p(11, DeskTileKind.NextReminder, DeskTileSize.Wide, order = 5, brief = 1),
            p(12, DeskTileKind.Today, DeskTileSize.Wide, order = 9, brief = 0),
        )

        val r = packer.pack(DeskPackInput(tiles, DeskDensity.Regular))

        assertEquals(listOf(12L, 11L, 10L), r.tiles.map { it.placement.id })
    }

    @Test
    fun twentyFourTiles_allPlaced_noOverlap() {
        val tiles = (0 until DESK_MAX_TILES).map { i ->
            val size = if (i % 3 == 0) DeskTileSize.Square else DeskTileSize.Small
            p(i.toLong() + 1, DeskTileKind.Progress, size, order = i)
        }

        val r = packer.pack(DeskPackInput(tiles, DeskDensity.Regular))

        assertEquals(DESK_MAX_TILES, r.tiles.size)
        val cells = r.tiles.flatMap { t -> (t.cells.row until t.cells.row + t.cells.rows).flatMap { row -> (t.cells.col until t.cells.col + t.cells.cols).map { row to it } } }
        assertEquals(cells.size, cells.toSet().size, "no two tiles share a cell")
    }

    // ── Gallery preview = what the desk will render (QA 2026-12-10 frames 15/16) ──────────

    @Test
    fun previewRenderSize_smallAtLargeDensity_isWide() {
        val desk = listOf(p(1, DeskTileKind.Today, DeskTileSize.Large, brief = 0))

        assertEquals(DeskTileSize.Wide, deskPreviewRenderSize(desk, DeskTileKind.NextReminder, DeskTileSize.Small, DeskDensity.Large))
        assertEquals(DeskTileSize.Small, deskPreviewRenderSize(desk, DeskTileKind.NextReminder, DeskTileSize.Small, DeskDensity.Regular))
    }

    /** At Huge an unpaired Square renders Large — whether the new one is unpaired depends on the desk. */
    @Test
    fun previewRenderSize_hugeSquare_dependsOnTheSquaresAlreadyOnTheDesk() {
        val none = listOf(p(1, DeskTileKind.Today, DeskTileSize.Large, brief = 0))
        val one = none + p(2, DeskTileKind.Progress, DeskTileSize.Square, order = 1)

        assertEquals(DeskTileSize.Large, deskPreviewRenderSize(none, DeskTileKind.QuickCapture, DeskTileSize.Square, DeskDensity.Huge))
        assertEquals(DeskTileSize.Square, deskPreviewRenderSize(one, DeskTileKind.QuickCapture, DeskTileSize.Square, DeskDensity.Huge))
    }

    private fun p(id: Long, kind: DeskTileKind, size: DeskTileSize, order: Int = 0, brief: Int? = null) =
        DeskPlacement(id = id, kind = kind, size = size, order = brief ?: order, briefSlot = brief)

    private fun DeskPackResult.cellsOf(id: Long) = tiles.first { it.placement.id == id }.cells
}
