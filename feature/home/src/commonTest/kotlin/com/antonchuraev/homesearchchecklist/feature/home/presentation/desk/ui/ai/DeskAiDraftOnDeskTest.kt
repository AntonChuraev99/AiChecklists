package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai

import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskDensity
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskHeadline
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPackInput
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPlacement
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskScreenState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileSize
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.FirstFitDeskPacker
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiDraftUi
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiPhase
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiStudioUi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * A kept AI widget being changed is drawn as its draft in its own place; the stored layout does not move.
 *
 *   ./gradlew :feature:home:testAndroidHostTest --tests "com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai.DeskAiDraftOnDeskTest"
 */
class DeskAiDraftOnDeskTest {

    private val placements = listOf(
        DeskPlacement(1, DeskTileKind.AiWidget, DeskTileSize.Square, order = 0),
        DeskPlacement(2, DeskTileKind.Projects, DeskTileSize.Square, order = 1),
    )
    private val draftTile = DeskTileData.Ai(recipe = null, content = DeskAiContent.TargetGone)

    private fun desk(editing: Long?, size: DeskTileSize) = DeskScreenState.Content(
        todayEpochDay = 0L,
        headline = DeskHeadline.NothingPlanned,
        pack = FirstFitDeskPacker.pack(DeskPackInput(placements, DeskDensity.Regular)),
        tiles = placements.associate { it.id to DeskTileContent.Loading },
        isEmpty = false,
        briefEnabled = false,
        aiWidgetAvailable = true,
        aiStudio = DeskAiStudioUi(
            phase = DeskAiPhase.Draft(DeskAiDraftUi(draftTile, size, listTitle = null, newListName = null)),
            open = true,
            editingTileId = editing,
        ),
    )

    @Test
    fun aNewDraftLeavesTheGridAlone() {
        val desk = desk(editing = null, DeskTileSize.Large)
        assertEquals(desk, desk.withDraft(DeskDensity.Regular))
        assertTrue(desk.aiStudio!!.onStage)
    }

    @Test
    fun aGrownDraftPushesItsNeighbourDownAndKeepsTheStoredSizes() {
        val shown = desk(editing = 1, DeskTileSize.Large).withDraft(DeskDensity.Regular)
        assertEquals(DeskTileContent.Ready(draftTile), shown.tiles[1])
        assertEquals(listOf(DeskTileSize.Large, DeskTileSize.Square), shown.pack.tiles.map { it.renderSize })
        assertEquals(listOf(0, 2), shown.pack.tiles.map { it.cells.row })
        assertEquals(placements, shown.pack.tiles.map { it.placement })
        assertFalse(shown.aiStudio!!.onStage)
    }

    @Test
    fun aDraftOfARemovedTileGoesToTheEndOfTheDesk() {
        val shown = desk(editing = 9, DeskTileSize.Square).withDraft(DeskDensity.Regular)
        assertTrue(shown.aiStudio!!.onStage)
        assertEquals(placements, shown.pack.tiles.map { it.placement })
    }
}
