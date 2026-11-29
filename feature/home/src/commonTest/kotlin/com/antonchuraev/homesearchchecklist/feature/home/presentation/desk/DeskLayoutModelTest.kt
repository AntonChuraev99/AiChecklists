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

    @Test
    fun everySize_fitsTheFourColumnGrid() {
        DeskTileSize.entries.forEach { size -> assertTrue(size.cols <= DESK_GRID_COLUMNS, "$size") }
    }
}
