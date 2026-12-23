package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import com.antonchuraev.homesearchchecklist.desingsystem.adaptive.classifyWindowWidth
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskDensity
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskIntent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPackInput
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPlacement
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskScreenState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileSize
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.FirstFitDeskPacker
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiAccent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiAction
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiDraftUi
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiDrawing
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiEntry
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiMeasure
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiNotice
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiNoticeKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiObject
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiPhase
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiRecipe
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiSheetData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiSource
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiStudioUi
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskFixtures
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskItemActions
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskLocalUi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The AI widget on the desk itself: where it is made, what brings it into view, what its bar and snackbar send.
 * Frames: `build/ux-report/desk-ai-on-desk/`.
 *
 *   ./gradlew :feature:home:testAndroidHostTest --tests "com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai.DeskAiOnDeskTest"
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DeskAiOnDeskTest {

    @get:Rule
    val rule = createEmptyComposeRule()

    private var state by mutableStateOf<DeskScreenState>(DeskFixtures.active())
    private var local by mutableStateOf(DeskLocalUi())
    private val sent = mutableListOf<DeskIntent>()
    private val actions get() = sent.filterIsInstance<DeskIntent.Ai>().map { it.action }

    private val tile = DeskTileData.Ai(
        recipe = DeskAiRecipe("w_1", "Books this year", DeskAiMeasure.Done, DeskAiAccent.Lilac, DeskAiObject.Shelf, DeskAiSource.List),
        content = DeskAiContent.Ready(number = 14, drawing = DeskAiDrawing(14), sheet = DeskAiSheetData.Rows(emptyList())),
    )
    private val draft = DeskAiDraftUi(tile, DeskTileSize.Square, listTitle = "Books", newListName = null)

    private fun desk(studio: DeskAiStudioUi) = DeskFixtures.active().copy(aiWidgetAvailable = true, aiStudio = studio)

    /** A kept Square AI widget first, one more Square beside it. */
    private fun kept(studio: DeskAiStudioUi): DeskScreenState.Content {
        val placements = listOf(
            DeskPlacement(KEPT, DeskTileKind.AiWidget, DeskTileSize.Square, order = 0, recipe = tile.recipe),
            DeskPlacement(DeskFixtures.ProjectsId, DeskTileKind.Projects, DeskTileSize.Square, order = 1),
        )
        return desk(studio).copy(
            pack = FirstFitDeskPacker.pack(DeskPackInput(placements, DeskDensity.Regular)),
            tiles = mapOf(KEPT to DeskTileContent.Ready(tile), DeskFixtures.ProjectsId to DeskFixtures.activeTiles().getValue(DeskFixtures.ProjectsId)),
        )
    }

    private fun show(first: DeskScreenState, width: Int = 360, block: () -> Unit) {
        RuntimeEnvironment.setQualifiers("en-w${width}dp-h780dp-port-xhdpi")
        state = first
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    AppTheme(darkTheme = false) {
                        CompositionLocalProvider(LocalReducedMotion provides true) {
                            Box(Modifier.fillMaxSize().background(AppSurface.ground())) {
                                DeskContent(
                                    state = state,
                                    onIntent = { sent += it },
                                    actions = DeskItemActions.Preview,
                                    nowMillis = DeskFixtures.NowMorning,
                                    local = local,
                                    onLocalChange = { local = it },
                                    windowSizeClass = classifyWindowWidth(width),
                                    timeZone = DeskFixtures.Tz,
                                    skeletonDelayMillis = 0L,
                                )
                            }
                        }
                    }
                }
            }
            rule.waitForIdle()
            block()
        }
    }

    private fun shoot(name: String) = rule.onRoot().captureRoboImage(
        filePath = "build/ux-report/desk-ai-on-desk/$name.png",
        roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
    )

    @Test
    fun aBuildAndItsDraftAreInViewAtTheEndOfTheDesk() = show(desk(DeskAiStudioUi())) {
        state = desk(DeskAiStudioUi(DeskAiPhase.Building(), open = true))
        rule.waitForIdle()
        rule.onNodeWithTag(DESK_AI_STATUS_TAG).assertIsDisplayed()
        shoot("building")
        state = desk(DeskAiStudioUi(DeskAiPhase.Draft(draft), open = true, buildCost = 20, editCost = 5, balance = 80))
        rule.waitForIdle()
        rule.onNodeWithTag(DESK_AI_DRAFT_TAG).assertIsDisplayed()
        shoot("draft")
    }

    @Test
    fun onAWideScreenTheBarStandsUnderTheDesk() = show(desk(DeskAiStudioUi(DeskAiPhase.Draft(draft), open = true, buildCost = 20, editCost = 5, balance = 80)), width = 800) {
        rule.onNodeWithTag(DESK_AI_DRAFT_TAG).assertIsDisplayed()
        rule.onNodeWithTag("desk_ai_keep").assertIsDisplayed()
        shoot("draft_wide")
        rule.onNodeWithTag("desk_ai_change").performClick()
        rule.waitForIdle()
        assertTrue(local.aiChanging)
        shoot("change_wide")
        rule.onNodeWithTag("desk_ai_color_green").performClick()
        assertTrue(actions.single() is DeskAiAction.Restyle)
    }

    @Test
    fun aDraftLeftBehindOpensWithATap() = show(desk(DeskAiStudioUi(DeskAiPhase.Draft(draft), open = true))) {
        state = desk(DeskAiStudioUi(DeskAiPhase.Draft(draft), open = false))
        rule.waitForIdle()
        rule.onNodeWithTag(DESK_AI_DRAFT_TAG).performClick()
        assertEquals(listOf<DeskAiAction>(DeskAiAction.Open(DeskAiEntry.Desk)), actions)
    }

    @Test
    fun aKeptWidgetIsChangedInItsOwnPlace() =
        show(kept(DeskAiStudioUi(DeskAiPhase.Draft(draft.copy(size = DeskTileSize.Large)), open = true, editingTileId = KEPT))) {
            rule.onNodeWithTag(DESK_AI_DRAFT_TAG).assertDoesNotExist()
            shoot("changing_kept")
        }

    @Test
    fun aDiscardedDraftCanComeBackUntilItsSnackbarGoes() = show(desk(DeskAiStudioUi(notice = DeskAiNotice(7, DeskAiNoticeKind.Dropped)))) {
        shoot("notice")
        rule.onNodeWithText("Undo").performClick()
        assertEquals(listOf<DeskAiAction>(DeskAiAction.RestoreDraft), actions)
        rule.mainClock.advanceTimeBy(20_000)
        rule.waitForIdle()
        assertEquals(DeskAiAction.NoticeDismissed(7), actions.last())
    }

    @Test
    fun theQuestionAboutADayOpensTheCalendar() = show(desk(DeskAiStudioUi(DeskAiPhase.NeedsDate("Trip", null), open = true))) {
        rule.onNodeWithText("Pick a date").performClick()
        rule.waitForIdle()
        assertTrue(local.aiDatePicker)
        rule.onNodeWithText("Cancel").performClick()
        rule.waitForIdle()
        assertTrue(!local.aiDatePicker)
    }

    private companion object {
        const val KEPT = 77L
    }
}
