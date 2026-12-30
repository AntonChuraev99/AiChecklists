package com.antonchuraev.homesearchchecklist.feature.home.presentation.today

import androidx.activity.ComponentActivity
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.desingsystem.theme.GistiColors
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import androidx.compose.ui.test.onRoot
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale
import kotlin.test.assertEquals

/** "Good night": the switch while the plan is off, how tomorrow starts once it is on, neither after a refusal. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-port-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NightScreenTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val defaultLocale = Locale.getDefault()
    private val start = java.time.ZonedDateTime.now().withHour(10).withMinute(0).toInstant().toEpochMilli()
    private var state by mutableStateOf(
        NightState(doneToday = 3, tomorrow = TomorrowStart(start, "Dentist"), summary = NightSummary(enabled = false, timeMinutes = 480)),
    )

    @After
    fun tearDown() {
        Locale.setDefault(defaultLocale)
        RuntimeEnvironment.setFontScale(1f)
    }

    @Test
    fun `turning the plan on puts tomorrow in the place of the switch`() {
        val toggles = mutableListOf<Boolean>()
        show { on ->
            toggles += on
            state = state.copy(summary = state.summary?.copy(enabled = on))
        }
        compose.onNodeWithTag(NightTomorrowTag).assertDoesNotExist()
        compose.onNodeWithText("Tomorrow starts at 10:00 with Dentist.", substring = true).assertExists()
        compose.onNodeWithText("Show me tomorrow at 08:00").performClick()
        compose.waitForIdle()

        assertEquals(listOf(true), toggles)
        compose.onNodeWithTag(NightSwitchTag).assertDoesNotExist()
        compose.onNodeWithText("Tomorrow starts at 10:00 with Dentist.").assertExists()
        compose.onNodeWithText("I'll send your plan at 08:00").assertExists()
    }

    @Test
    fun `the plan time is the chosen one, and an empty tomorrow promises nothing`() {
        state = state.copy(summary = NightSummary(enabled = true, timeMinutes = 570))
        show()
        compose.onNodeWithText("I'll send your plan at 09:30").assertExists()
        state = state.copy(tomorrow = null)
        compose.waitForIdle()
        compose.onNodeWithText("I'll send your plan at 09:30").assertDoesNotExist()
        compose.onNodeWithText("Nothing planned for tomorrow yet.").assertExists()
    }

    @Test
    fun `when it has nothing to ask it only tells`() {
        state = state.copy(asksSummary = false)
        show()
        compose.onNodeWithTag(NightSwitchTag).assertDoesNotExist()
        compose.onNodeWithTag(NightTomorrowTag).assertDoesNotExist()
        compose.onNodeWithText("Tomorrow starts at 10:00 with Dentist.", substring = true).assertExists()
    }

    @Test fun shotPlanOn() = shots("on") { it.copy(summary = NightSummary(enabled = true, timeMinutes = 480)) }

    @Test fun shotQuiet() = shots("quiet") { it.copy(asksSummary = false) }

    private fun shots(name: String, change: (NightState) -> NightState) {
        show()
        val title = mapOf("ru" to "Стоматолог", "hi" to "डेंटिस्ट")
        for ((look, spec) in mapOf(
            "w360_ru" to Triple("w360dp-h800dp-port-xhdpi", "ru", 1f),
            "w360_ru_15" to Triple("w360dp-h800dp-port-xhdpi", "ru", 1.5f),
            "w320_en" to Triple("w320dp-h640dp-port-xhdpi", "en", 1f),
            "w411_hi" to Triple("w411dp-h914dp-port-xhdpi", "hi", 1f),
        )) {
            Locale.setDefault(Locale.forLanguageTag(spec.second))
            RuntimeEnvironment.setQualifiers(spec.first)
            RuntimeEnvironment.setFontScale(spec.third)
            compose.activityRule.scenario.recreate()
            state = change(state.copy(tomorrow = TomorrowStart(start, title[spec.second] ?: "Dentist"), undo = NightUndo.Available, moved = 2))
            show()
            compose.onRoot().captureRoboImage("build/ux-report/tomorrow/night_${name}_$look.png", roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        }
    }

    private fun show(onToggle: (Boolean) -> Unit = {}) {
        compose.activityRule.scenario.onActivity { activity ->
            androidx.compose.ui.platform.ComposeView(activity).also(activity::setContentView).setContent {
                AppTheme(darkTheme = false) {
                    Surface(color = GistiColors.inboxSolid, contentColor = GistiColors.onSolid) { NightContent(state, onIntent = {}, onSummaryToggle = onToggle) }
                }
            }
        }
        compose.waitForIdle()
    }
}
