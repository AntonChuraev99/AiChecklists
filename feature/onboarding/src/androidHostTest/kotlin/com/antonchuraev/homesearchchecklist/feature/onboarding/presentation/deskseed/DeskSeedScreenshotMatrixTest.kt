package com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.deskseed

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ActivityScenario
import com.antonchuraev.homesearchchecklist.core.common.api.DESK_EVENING_START_HOUR
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/**
 * Home Deck onboarding Q1 / Q2 (DESIGN_SPEC §5.7, §12: picks 0 / 2 / 3, Q2 No reminder), forced
 * Record into `build/ux-report/deskseed/` — evidence, not goldens.
 *
 *   ./gradlew :feature:onboarding:testAndroidHostTest --tests "*DeskSeedScreenshotMatrixTest*"
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DeskSeedScreenshotMatrixTest(private val frame: Frame) {

    data class Frame(val no: Int, val state: String, val w: Int, val h: Int, val fontScale: Float, val lang: String = "en") {
        override fun toString(): String =
            "deskseed_%02d_%s_%dx%d_fs%d_%s".format(no, state, w, h, (fontScale * 10).toInt(), lang)
    }

    @get:Rule
    val composeRule = createEmptyComposeRule()

    @Test
    fun capture() {
        RuntimeEnvironment.setQualifiers("w${frame.w}dp-h${frame.h}dp-port-xhdpi")
        RuntimeEnvironment.setFontScale(frame.fontScale)
        val previous = Locale.getDefault()
        Locale.setDefault(Locale.forLanguageTag(frame.lang))
        try {
            ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
                scenario.onActivity { activity ->
                    activity.setContent {
                        AppTheme {
                            CompositionLocalProvider(LocalReducedMotion provides true) { Content() }
                        }
                    }
                }
                composeRule.waitForIdle()
                composeRule.onRoot().captureRoboImage(
                    filePath = "build/ux-report/deskseed/$frame.png",
                    roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
                )
            }
        } finally {
            Locale.setDefault(previous)
        }
    }

    @androidx.compose.runtime.Composable
    private fun Content() {
        val two = listOf(OnboardingCategory.Study, OnboardingCategory.Home)
        val three = two + OnboardingCategory.Fitness
        // Maya opens Q2 at 20:12 — past the shared evening constant, so the default chip is Tomorrow.
        val eveningDefault = if (20 >= DESK_EVENING_START_HOUR) OnboardingRemindDay.Tomorrow else OnboardingRemindDay.Today
        when (frame.state) {
            "q1none" -> q1(emptyList(), false)
            "q1two" -> q1(two, false)
            "q1three" -> q1(three, false)
            "q1limit" -> q1(three, true)
            "q2tomorrow" -> q2("Return library books", eveningDefault, false, two)
            "q2none" -> q2("Return library books", OnboardingRemindDay.None, false, two)
            "q2empty" -> q2("", OnboardingRemindDay.Today, true, emptyList())
            "q2long" -> q2("Pick up dry cleaning before the store closes at six", eveningDefault, false, three)
        }
    }

    @androidx.compose.runtime.Composable
    private fun q1(picks: List<OnboardingCategory>, limit: Boolean) = OnboardingDeskQ1Content(
        picks = picks,
        limitReached = limit,
        onToggle = {},
        onContinue = {},
        onBack = {},
        onSkip = {},
    )

    @androidx.compose.runtime.Composable
    private fun q2(task: String, day: OnboardingRemindDay, error: Boolean, picks: List<OnboardingCategory>) = OnboardingDeskQ2Content(
        task = task,
        onTaskChange = {},
        day = day,
        timeText = "09:00",
        showEmptyError = error,
        picks = picks,
        onVerb = {},
        onDay = {},
        onTimeClick = {},
        onAdd = {},
        onBack = {},
        onSkip = {},
    )

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun frames(): List<Frame> {
            var n = 0
            fun f(state: String, w: Int, h: Int, fs: Float, lang: String = "en") = Frame(++n, state, w, h, fs, lang)
            return listOf(
                f("q1none", 360, 800, 1.0f),
                f("q1two", 360, 800, 1.0f),
                f("q1three", 412, 915, 1.0f),
                f("q1limit", 360, 800, 1.5f),
                f("q1two", 360, 800, 2.0f),
                f("q1two", 600, 960, 1.0f),
                f("q1two", 360, 800, 1.0f, "ru"),
                f("q1three", 412, 915, 1.3f, "hi"),
                f("q2tomorrow", 360, 800, 1.0f),
                f("q2none", 360, 800, 1.0f),
                f("q2empty", 412, 915, 1.0f),
                f("q2long", 360, 800, 1.5f),
                f("q2tomorrow", 360, 800, 2.0f),
                f("q2tomorrow", 412, 915, 1.0f, "ru"),
                f("q2tomorrow", 600, 960, 1.0f),
            )
        }
    }
}
