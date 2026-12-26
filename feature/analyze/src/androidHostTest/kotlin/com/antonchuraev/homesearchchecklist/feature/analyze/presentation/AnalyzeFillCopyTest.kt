package com.antonchuraev.homesearchchecklist.feature.analyze.presentation

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.model.InputDataType
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/** "Fill via AI" fills a list that already exists: the screen must not talk about making one. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AnalyzeFillCopyTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val koinRule = NoOpLoggerKoinRule()

    private val defaultLocale: Locale = Locale.getDefault()

    @After
    fun restoreLocale() = Locale.setDefault(defaultLocale)

    private val fill = AnalyzeScreenState(
        isFillMode = true,
        targetChecklist = Checklist(id = 1L, name = "Trip to Rome", items = emptyList()),
        selectedInputType = InputDataType.RAW_TEXT,
        inputText = "Passport, tickets",
        aiCredits = 60,
        aiActionCost = 20,
    )
    private val failed = fill.copy(jobPhase = AnalyzeJobPhase.Failed("", FailedCta.Retry))

    @Test
    fun fillForm_buttonSaysFill() {
        show(fill)
        composeTestRule.onNodeWithTag("analyze_analyze_button").assertTextEquals("Fill via AI")
    }

    @Test
    fun makeForm_buttonStillSaysMake() {
        show(AnalyzeScreenState(selectedInputType = InputDataType.RAW_TEXT, aiCredits = 60, aiActionCost = 20))
        composeTestRule.onNodeWithTag("analyze_analyze_button").assertTextEquals("Make a list")
    }

    @Test
    fun fillFailure_titleSaysFill() {
        show(failed)
        composeTestRule.onNodeWithText("Couldn't fill the list").assertExists()
        composeTestRule.onNodeWithText("Couldn't make a list").assertDoesNotExist()
    }

    @Test
    fun shot_form_ru() = shot("fill_form", fill, 1f)

    @Test
    fun shot_form_ru_fs15() = shot("fill_form", fill, 1.5f)

    @Test
    fun shot_failed_ru() = shot("fill_failed", failed, 1f)

    @Test
    fun shot_failed_ru_fs15() = shot("fill_failed", failed, 1.5f)

    private fun shot(name: String, state: AnalyzeScreenState, fontScale: Float) {
        Locale.setDefault(Locale("ru"))
        show(state, fontScale)
        composeTestRule.onRoot().captureRoboImage("build/fix-texts-shots/${name}_ru_$fontScale.png")
    }

    private fun show(state: AnalyzeScreenState, fontScale: Float = 1f) {
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale)) {
                AppTheme(darkTheme = false) { AnalyzeScreenContent(screenState = state, onIntent = {}) }
            }
        }
        composeTestRule.mainClock.advanceTimeBy(1_000L)
        composeTestRule.waitForIdle()
    }
}
