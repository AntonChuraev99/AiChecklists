package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai

import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskEditEntry
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskEditMode
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskHeadline
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPackResult
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskScreenState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiFailure
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiPhase
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiStudioUi
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * When the ways in to an own widget show (DESIGN_SPEC ai-widget-2026-12-23 §2).
 *
 * Run:
 *   ./gradlew :feature:home:testAndroidHostTest --tests "com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai.DeskAiEntryShownTest"
 */
class DeskAiEntryShownTest {

    private val desk = DeskScreenState.Content(
        todayEpochDay = 0L,
        headline = DeskHeadline.NothingPlanned,
        pack = DeskPackResult(emptyList(), emptyList(), 0),
        tiles = emptyMap(),
        isEmpty = true,
        briefEnabled = false,
        aiWidgetAvailable = true,
    )

    private fun shown(phase: DeskAiPhase) = desk.copy(aiStudio = DeskAiStudioUi(phase)).showsAiEntry()

    @Test
    fun onlyWhereOwnWidgetsAreAvailable() {
        assertTrue(desk.showsAiEntry())
        assertFalse(desk.copy(aiWidgetAvailable = false).showsAiEntry())
    }

    @Test
    fun notInEditHome() = assertFalse(desk.copy(editMode = DeskEditMode(DeskEditEntry.Overflow)).showsAiEntry())

    @Test
    fun staysWhileTheSheetIsAllThereIs() {
        assertTrue(shown(DeskAiPhase.Closed))
        assertTrue(shown(DeskAiPhase.Input("books")))
        assertTrue(shown(DeskAiPhase.NoCredits("books")))
    }

    @Test
    fun givesItsPlaceToTheWorkOnTheDesk() {
        assertFalse(shown(DeskAiPhase.Building()))
        assertFalse(shown(DeskAiPhase.NeedsDate("Trip", null)))
        assertFalse(shown(DeskAiPhase.Failed(DeskAiFailure.Offline, null)))
    }
}
