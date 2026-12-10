package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DeskLayoutModelTest {

    @Test
    fun density_boundaries_matchDesignSpecFontScaleTable() {
        assertEquals(DeskDensity.Regular, DeskDensity.of(1.0f))
        assertEquals(DeskDensity.Regular, DeskDensity.of(1.15f))
        assertEquals(DeskDensity.Large, DeskDensity.of(1.16f))
        assertEquals(DeskDensity.Large, DeskDensity.of(1.30f))
        assertEquals(DeskDensity.Huge, DeskDensity.of(1.31f))
        assertEquals(DeskDensity.Huge, DeskDensity.of(2.0f))
    }

    @Test
    fun everyKind_defaultSizeIsOneOfItsLegalSizes() {
        DeskTileKind.entries.forEach { kind ->
            assertTrue(kind.defaultSize in kind.sizes, "$kind default ${kind.defaultSize} not in ${kind.sizes}")
        }
    }

    /** Owner decision 2026-12-10: Next reminder Wide showed Small's content — the gallery/menu offer Square · Small. */
    @Test
    fun nextReminder_offersSquareAndSmallOnly() {
        assertEquals(listOf(DeskTileSize.Square, DeskTileSize.Small), DeskTileKind.NextReminder.sizes)
    }

    @Test
    fun legalSize_retiredReminderWideIsSmall_otherIllegalIsDefault_legalIsItself() {
        assertEquals(DeskTileSize.Small, DeskTileKind.NextReminder.legalSize(DeskTileSize.Wide))
        assertEquals(DeskTileSize.Square, DeskTileKind.NextReminder.legalSize(DeskTileSize.Large))
        assertEquals(DeskTileSize.Small, DeskTileKind.Projects.legalSize(DeskTileSize.Wide))
        assertEquals(DeskTileSize.Wide, DeskTileKind.Today.legalSize(DeskTileSize.Wide))
        assertEquals(null, DeskTileKind.Today.retiredSizeSuccessor(DeskTileSize.Small))
    }

    @Test
    fun addTile_retiredReminderWide_landsSmall() {
        val added = addTile(emptyList(), DeskTileKind.NextReminder, DeskTileSize.Wide, DeskTileBinding.None)

        assertEquals(DeskTileSize.Small, added.single().size)
    }

    @Test
    fun everySize_fitsTheFourColumnGrid() {
        DeskTileSize.entries.forEach { size -> assertTrue(size.cols <= DESK_GRID_COLUMNS, "$size") }
    }
}
