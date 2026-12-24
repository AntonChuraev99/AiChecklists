package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.antonchuraev.homesearchchecklist.desingsystem.adaptive.AppWindowSizeClass
import com.antonchuraev.homesearchchecklist.desingsystem.chrome.BottomChrome
import com.antonchuraev.homesearchchecklist.desingsystem.chrome.BottomChromeOverrideState
import com.antonchuraev.homesearchchecklist.desingsystem.chrome.LocalBottomChromeOverride
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskScreenState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileSize
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiAccent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiDraftUi
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiDrawing
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiMeasure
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
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskScreen
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * FEATURE_SPEC ai-widget-2026-12-23 §2.3, "Rotation, dark theme, font size: kept". The Change panel and the words typed
 * in it live on the screen only, so a new Activity must bring both back.
 *
 *   ./gradlew :feature:home:testAndroidHostTest --tests "com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai.DeskAiChangeRestoreTest"
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-w800dp-h780dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DeskAiChangeRestoreTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()
    private val restoration = StateRestorationTester(rule)

    private fun tile(title: String) = DeskTileData.Ai(
        recipe = DeskAiRecipe("w_1", title, DeskAiMeasure.Done, DeskAiAccent.Lilac, DeskAiObject.Shelf, DeskAiSource.List),
        content = DeskAiContent.Ready(number = 14, drawing = DeskAiDrawing(14), sheet = DeskAiSheetData.Rows(emptyList())),
    )

    private val books = DeskAiDraftUi(tile("Books"), DeskTileSize.Square, listTitle = "Books", newListName = null)
    private val novels = books.copy(tile = tile("Novels"))

    private var state by mutableStateOf<DeskScreenState>(desk(DeskAiPhase.Draft(books)))
    private var local by mutableStateOf(DeskLocalUi(aiChanging = true))
    private var sizeClass by mutableStateOf(AppWindowSizeClass.Medium)

    /** Runs while there is no screen: the old one is gone, the new one is not there yet. */
    private var whileAway: () -> Unit = {}

    private fun desk(phase: DeskAiPhase) =
        DeskFixtures.active().copy(aiWidgetAvailable = true, aiStudio = DeskAiStudioUi(phase, open = true, buildCost = 20, editCost = 5, balance = 80))

    @Composable
    private fun Stage(content: @Composable () -> Unit) = AppTheme(darkTheme = false) {
        DisposableEffect(Unit) { onDispose { whileAway() } }
        CompositionLocalProvider(LocalReducedMotion provides true, content = content)
    }

    /** The page with its local state held by the test, over the slot the shell gives to its bar on a phone. */
    @Composable
    private fun Page() = Stage {
        val chrome = remember { BottomChromeOverrideState() }
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) {
                CompositionLocalProvider(LocalBottomChromeOverride provides chrome) {
                    DeskContent(
                        state = state,
                        onIntent = {},
                        actions = DeskItemActions.Preview,
                        nowMillis = DeskFixtures.NowMorning,
                        local = local,
                        onLocalChange = { local = it },
                        windowSizeClass = sizeClass,
                        timeZone = DeskFixtures.Tz,
                        skeletonDelayMillis = 0L,
                    )
                }
            }
            (chrome.active as? BottomChrome.Replace)?.content?.invoke()
        }
    }

    private fun type(words: String) {
        rule.onNodeWithTag(FIELD).performTextInput(words)
        rule.waitForIdle()
        assertEquals(words, typed())
    }

    private fun typed(): String = rule.onNodeWithTag(FIELD).fetchSemanticsNode().config[SemanticsProperties.EditableText].text

    private fun phase(phase: DeskAiPhase) {
        rule.runOnIdle { state = desk(phase) }
        rule.waitForIdle()
    }

    @Test
    fun theOpenPanelComesBackWithItsWords() {
        restoration.setContent {
            Stage { DeskScreen(state = state, onIntent = {}, actions = DeskItemActions.Preview) }
        }
        rule.onNodeWithTag("desk_ai_change").performClick()
        type(WORDS)

        restoration.emulateSavedInstanceStateRestore()

        rule.onNodeWithTag(FIELD).assertExists()
        assertEquals(WORDS, typed())
    }

    @Test
    fun theWordsAreNotWiped() {
        restoration.setContent { Page() }
        type(WORDS)

        restoration.emulateSavedInstanceStateRestore()

        assertEquals(WORDS, typed())
    }

    @Test
    fun aTurnedPhoneMovesTheBarWithItsWords() {
        sizeClass = AppWindowSizeClass.Compact
        restoration.setContent { Page() }
        type(WORDS)

        rule.runOnIdle { sizeClass = AppWindowSizeClass.Medium }
        restoration.emulateSavedInstanceStateRestore()

        assertEquals(WORDS, typed())
    }

    @Test
    fun aChangeThatFailedAfterTheRestoreGivesTheWordsBack() {
        restoration.setContent { Page() }
        type(WORDS)
        phase(DeskAiPhase.Editing(books))

        restoration.emulateSavedInstanceStateRestore()
        phase(DeskAiPhase.Draft(books))

        assertEquals(WORDS, typed())
    }

    @Test
    fun aChangeThatHappenedWhileAwayTakesTheWords() {
        restoration.setContent { Page() }
        type(WORDS)
        phase(DeskAiPhase.Editing(books))

        whileAway = { state = desk(DeskAiPhase.Draft(novels)) }
        restoration.emulateSavedInstanceStateRestore()

        assertEquals("", typed())
    }

    @Test
    fun theNextDraftStartsWithoutTheOldWords() {
        restoration.setContent { Page() }
        type(WORDS)

        rule.runOnIdle { state = DeskFixtures.active().copy(aiWidgetAvailable = true, aiStudio = DeskAiStudioUi()) }
        rule.waitForIdle()
        assertEquals(false, local.aiChanging)
        phase(DeskAiPhase.Draft(novels))
        rule.runOnIdle { local = local.copy(aiChanging = true) }

        assertEquals("", typed())
    }

    private companion object {
        const val FIELD = "desk_ai_change_field"
        const val WORDS = "Count only novels"
    }
}
