package com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.onboarding_example_bill
import aichecklists.core.designsystem.generated.resources.onboarding_example_call
import aichecklists.core.designsystem.generated.resources.onboarding_example_plants
import aichecklists.core.designsystem.generated.resources.onboarding_first_task_save_error
import aichecklists.core.designsystem.generated.resources.onboarding_sign_in_offline
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onLast
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ActivityScenario
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.parser.SmartDateParserImpl
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.TaskDraft
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import java.time.Duration
import java.util.Locale
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The first screen as it is met: with the keyboard up and the system bars in place, at the windows, font
 * scales and languages of SPEC onboarding-best-2026-12-26. The keyboard itself is the empty strip below.
 *
 *   ./gradlew :feature:onboarding:recordRoborazziAndroidHostTest
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FirstTaskScreenshotTest(private val frame: Frame) {

    data class Frame(
        val state: String,
        val w: Int,
        val h: Int,
        val dark: Boolean = false,
        val lang: String = "en",
        val fontScale: Float = 1f,
        val imeDp: Int = 0,
        val message: StringResource? = null,
        val suffix: String = "",
        val statusDp: Int = 24,
    ) {
        val fileName: String
            get() = "first_task_${state}${suffix}_${w}x${h}_${if (dark) "dark" else "light"}_${lang}_fs${(fontScale * 10).toInt()}" +
                if (imeDp > 0) "_ime" else ""

        override fun toString(): String = fileName
    }

    @get:Rule
    val composeRule = createEmptyComposeRule()

    @OptIn(ExperimentalRoborazziApi::class)
    @Test
    fun capture() {
        val land = if (frame.w > frame.h) "-land" else "-port"
        RuntimeEnvironment.setQualifiers("${frame.lang}-w${frame.w}dp-h${frame.h}dp$land-xhdpi")
        RuntimeEnvironment.setFontScale(frame.fontScale)
        val previous = Locale.getDefault()
        Locale.setDefault(Locale.forLanguageTag(frame.lang))
        try {
            val state = state(frame.state)
            val message = frame.message?.let { runBlocking { getString(it) } }
            ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
                scenario.onActivity { activity ->
                    WindowCompat.setDecorFitsSystemWindows(activity.window, false)
                    activity.setContent {
                        AppTheme(darkTheme = frame.dark) {
                            CompositionLocalProvider(LocalReducedMotion provides true) {
                                val snackbars = SnackbarHostState()
                                OnboardingContent(
                                    state = state,
                                    onIntent = {},
                                    snackbarHostState = snackbars,
                                    nowMillis = OnboardingPreviewFixtures.now.toEpochMilliseconds(),
                                )
                                LaunchedEffect(Unit) {
                                    message?.let { snackbars.showSnackbar(it, duration = SnackbarDuration.Indefinite) }
                                }
                            }
                        }
                    }
                }
                settle()
                scenario.onActivity { activity ->
                    val density = activity.resources.displayMetrics.density
                    fun px(dp: Int) = (dp * density).toInt()
                    val insets = WindowInsetsCompat.Builder()
                        .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, px(frame.statusDp), 0, 0))
                        .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, px(24)))
                        .setVisible(WindowInsetsCompat.Type.navigationBars(), true)
                        .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, px(frame.imeDp)))
                        .setVisible(WindowInsetsCompat.Type.ime(), frame.imeDp > 0)
                        .build()
                    ViewCompat.dispatchApplyWindowInsets(activity.window.decorView, insets)
                }
                settle()
                val path = "src/androidHostTest/roborazzi/${frame.fileName}.png"
                if (state.isStartSheetOpen) {
                    // The sheet lives in a window of its own.
                    captureScreenRoboImage(filePath = path)
                } else {
                    composeRule.onAllNodes(isRoot()).onLast().captureRoboImage(filePath = path)
                }
            }
        } finally {
            Locale.setDefault(previous)
        }
    }

    /** Past every timed step of the screen: its waits run on the rule's clock, the sheet on the looper. */
    private fun settle() {
        composeRule.mainClock.advanceTimeBy(2_000)
        composeRule.waitForIdle()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(2_000))
        composeRule.waitForIdle()
    }

    /** The fixtures with their words in the language of the frame. */
    private fun state(name: String): OnboardingUiState = runBlocking {
        fun example(which: OnboardingExample, text: String) = OnboardingUiState(isCallAvailable = true, example = which).let {
            val draft = which.toDraft(text, OnboardingPreviewFixtures.now, TimeZone.currentSystemDefault())
            it.copy(inputText = text, draft = draft)
        }
        when (name) {
            "empty" -> OnboardingPreviewFixtures.firstTaskEmpty
            "typedTime" -> typedWithTime(TYPED_TIME.getValue(frame.lang))
            "split" -> OnboardingPreviewFixtures.firstTask(SPLIT.getValue(frame.lang))
            "splitNone" -> OnboardingPreviewFixtures.firstTask(SPLIT.getValue(frame.lang)).copy(aiBreakdowns = AiBreakdowns.Left(0))
            "typed" -> OnboardingPreviewFixtures.firstTask(TYPED.getValue(frame.lang))
            "typedLong" -> OnboardingPreviewFixtures.firstTask(TYPED_LONG.getValue(frame.lang))
            "exampleCall" -> example(OnboardingExample.CallMum, getString(Res.string.onboarding_example_call))
            "exampleBill" -> example(OnboardingExample.PayBill, getString(Res.string.onboarding_example_bill))
            "examplePlants" -> example(OnboardingExample.WaterPlants, getString(Res.string.onboarding_example_plants))
            "sheet" -> OnboardingPreviewFixtures.firstTaskSheet
            "signingIn" -> OnboardingPreviewFixtures.firstTaskSigningIn
            "signedIn" -> OnboardingPreviewFixtures.firstTaskSignedIn
            "saving" -> OnboardingPreviewFixtures.firstTask(TYPED.getValue(frame.lang))
                .copy(phase = OnboardingPhase.Creating(OnboardingSeed.FirstTask))
            "recording" -> OnboardingPreviewFixtures.firstTaskRecording
            "skipPending" -> OnboardingPreviewFixtures.firstTaskSkipPending
            else -> error("no state $name")
        }
    }

    private fun typedWithTime(text: String): OnboardingUiState {
        val now = OnboardingPreviewFixtures.now.toEpochMilliseconds()
        val token = SmartDateParserImpl(NoLogger).parse(text, now, TimeZone.currentSystemDefault())
        return OnboardingPreviewFixtures.firstTask(text).copy(draft = TaskDraft(text = text, parsedToken = token))
    }

    companion object {
        private const val IME = 294
        private const val IME_SMALL = 240
        private val TYPED = mapOf("en" to "Book a dentist appointment", "ru" to "Записаться к стоматологу", "hi" to "डेंटिस्ट से समय लेना")
        private val TYPED_TIME = mapOf("en" to "Call mom tomorrow at 7 pm", "ru" to "Позвонить маме завтра в 19:00")
        private val SPLIT = mapOf(
            "en" to "Pack the suitcase, buy tickets, water the plants, call the taxi",
            "ru" to "Собрать чемодан, купить билеты, полить цветы, вызвать такси на утро",
            "hi" to "सूटकेस पैक करना, टिकट खरीदना, पौधों को पानी देना, टैक्सी बुलाना",
        )
        private val TYPED_LONG = mapOf(
            "en" to "Ask the landlord about the boiler, the window in the kitchen and the lease before the end of the month",
            "ru" to "Спросить у хозяина про котёл, окно на кухне и договор аренды до конца месяца",
            "hi" to "महीने के आखिर से पहले मकान मालिक से बॉयलर और रसोई की खिड़की के बारे में पूछना",
        )

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun frames(): List<Frame> = buildList {
            // The three languages at the main window, light and dark.
            for (lang in listOf("en", "ru", "hi")) {
                add(Frame("empty", 360, 800, lang = lang, imeDp = IME))
                add(Frame("exampleCall", 360, 800, lang = lang, imeDp = IME))
                add(Frame("empty", 412, 915, dark = true, lang = lang, imeDp = IME))
                add(Frame("sheet", 360, 800, lang = lang))
                // The tightest corner of each language.
                add(Frame("empty", 320, 640, lang = lang, imeDp = IME_SMALL))
                // The owner's phone: its window, bars, keyboard and font step. The label over the tiles takes one
                // line there, and the promise stays under the question.
                add(Frame("empty", 360, 808, lang = lang, fontScale = 1.2f, imeDp = 291, statusDp = 49))
                add(Frame("empty", 360, 800, lang = lang, fontScale = 1.3f, imeDp = IME))
                add(Frame("empty", 360, 800, lang = lang, fontScale = 1.3f))
                add(Frame("empty", 360, 800, lang = lang, fontScale = 2f, imeDp = IME))
                add(Frame("exampleCall", 320, 640, lang = lang, fontScale = 2f, imeDp = IME_SMALL))
                add(Frame("sheet", 320, 640, lang = lang, fontScale = 2f))
            }
            // The band over a long text, and what it says with nothing left.
            for (lang in listOf("en", "ru", "hi")) add(Frame("split", 360, 800, lang = lang, imeDp = IME))
            add(Frame("splitNone", 360, 800, dark = true, imeDp = IME))
            add(Frame("split", 360, 800, lang = "ru", fontScale = 1.5f, imeDp = IME))
            add(Frame("split", 320, 640, lang = "ru", imeDp = IME_SMALL))
            add(Frame("split", 840, 1280, imeDp = 340))
            // Every state once.
            add(Frame("typedTime", 360, 800, lang = "ru", imeDp = IME))
            add(Frame("typed", 360, 800, imeDp = IME))
            add(Frame("typedLong", 360, 800, lang = "ru", imeDp = IME))
            add(Frame("exampleBill", 360, 800, imeDp = IME))
            add(Frame("examplePlants", 360, 800, lang = "ru", imeDp = IME))
            add(Frame("signingIn", 360, 800, imeDp = IME))
            add(Frame("signedIn", 360, 800, imeDp = IME))
            add(Frame("saving", 360, 800, imeDp = IME))
            add(Frame("recording", 360, 800, imeDp = IME))
            add(Frame("skipPending", 360, 800, imeDp = IME))
            add(Frame("empty", 360, 800, imeDp = IME, message = Res.string.onboarding_sign_in_offline, suffix = "Offline"))
            add(Frame("exampleCall", 360, 800, imeDp = IME, message = Res.string.onboarding_first_task_save_error, suffix = "SaveError"))
            add(Frame("exampleCall", 320, 640, lang = "ru", imeDp = IME_SMALL, message = Res.string.onboarding_first_task_save_error, suffix = "SaveError"))
            // Without the keyboard, and the middle font step.
            add(Frame("empty", 360, 800))
            add(Frame("empty", 360, 800, dark = true))
            add(Frame("exampleCall", 360, 800, dark = true, imeDp = IME))
            add(Frame("empty", 360, 800, lang = "ru", fontScale = 1.5f, imeDp = IME))
            add(Frame("exampleCall", 412, 915, lang = "ru", fontScale = 1.5f, imeDp = IME))
            add(Frame("sheet", 412, 915, dark = true, lang = "ru"))
            // Tablet and landscape.
            add(Frame("empty", 840, 1280))
            add(Frame("empty", 840, 1280, lang = "ru", imeDp = 340))
            add(Frame("exampleCall", 840, 1280, dark = true, imeDp = 340))
            add(Frame("sheet", 840, 1280))
            add(Frame("empty", 780, 360))
            // The dock must not cut the terms in half.
            add(Frame("typed", 800, 360, lang = "ru"))
            add(Frame("split", 800, 360, lang = "ru"))
            add(Frame("split", 800, 360, lang = "ru", fontScale = 1.5f))
        }
    }
}

private object NoLogger : AppLogger {
    override fun debug(tag: String, message: String) = Unit
    override fun info(tag: String, message: String) = Unit
    override fun warning(tag: String, message: String) = Unit
    override fun error(tag: String, message: String, throwable: Throwable?) = Unit
}
