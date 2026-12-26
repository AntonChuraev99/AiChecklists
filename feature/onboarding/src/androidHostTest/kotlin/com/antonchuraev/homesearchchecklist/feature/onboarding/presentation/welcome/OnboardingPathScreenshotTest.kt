package com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import com.antonchuraev.homesearchchecklist.core.datastore.api.MorningSummaryMessage
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppRoundCheckbox
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDeskShapes
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTilePalette
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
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
 * Screens 2-5 (SPEC onboarding-best-2026-12-26): when, the plan, the agreement open and sealed, the widget. Reduced
 * motion is on, so every frame is a settled one. The widget is a stand-in: the real view belongs to the app module.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class OnboardingPathScreenshotTest(private val name: String, private val state: String, private val window: Window) {

    data class Window(val tag: String, val w: Int, val h: Int, val lang: String, val font: Float = 1f, val dark: Boolean = false)

    @get:Rule
    val composeRule = createEmptyComposeRule()

    @Test
    fun capture() {
        val land = if (window.w > window.h) "-land" else "-port"
        RuntimeEnvironment.setQualifiers("w${window.w}dp-h${window.h}dp$land-xhdpi")
        RuntimeEnvironment.setFontScale(window.font)
        val previous = Locale.getDefault()
        Locale.setDefault(Locale.forLanguageTag(window.lang))
        try {
            ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
                scenario.onActivity { activity ->
                    activity.setContent {
                        AppTheme(darkTheme = window.dark) {
                            CompositionLocalProvider(LocalReducedMotion provides true) {
                                OnboardingContent(
                                    state = stateOf(state, window.lang),
                                    onIntent = {},
                                    snackbarHostState = SnackbarHostState(),
                                    nowMillis = OnboardingPreviewFixtures.now.toEpochMilliseconds(),
                                    slots = OnboardingPathSlots(
                                        notifications = { null },
                                        widget = { StandInWidget(Words.of(window.lang), it) },
                                        widgetByHand = {},
                                    ),
                                )
                            }
                        }
                    }
                }
                composeRule.waitForIdle()
                composeRule.onRoot().captureRoboImage("src/androidHostTest/roborazzi/$name.png")
            }
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Composable
    private fun StandInWidget(words: Words, modifier: Modifier) = Column(
        modifier.background(AppTilePalette.Blue.ground, AppDeskShapes.Tile).padding(8.dp),
    ) {
        Row(Modifier.height(44.dp).padding(horizontal = 6.dp), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(words.widgetHead, color = AppTilePalette.Ink, style = MaterialTheme.typography.headlineMedium)
            Text(words.widgetDay, color = AppTilePalette.Blue.soft, style = MaterialTheme.typography.bodyMedium)
        }
        Row(
            Modifier.fillMaxWidth().background(AppTilePalette.Paper, AppDeskShapes.Inset).height(52.dp).padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppRoundCheckbox(checked = false, modifier = Modifier.size(22.dp))
            Column {
                Text(words.task, color = AppTilePalette.Blue.onPaper, style = MaterialTheme.typography.titleMedium)
                Text("19:00", color = AppTilePalette.Blue.onPaperSoft, style = MaterialTheme.typography.bodySmall)
            }
        }
    }

    private data class Words(val task: String, val timed: MorningSummaryMessage, val untimedTask: String, val untimed: MorningSummaryMessage, val list: String, val widgetHead: String, val widgetDay: String) {
        companion object {
            fun of(lang: String) = when (lang) {
                "ru" -> Words(
                    "Позвонить маме", MorningSummaryMessage("Позвонить маме в 19:00", "На сегодня 1 задача"),
                    "Купить батарейки", MorningSummaryMessage("Купить батарейки", "1 задача без времени"), "На этой неделе", "Ещё 1", "сегодня",
                )
                "hi" -> Words(
                    "माँ को फ़ोन", MorningSummaryMessage("माँ को फ़ोन, 19:00", "आज 1 टास्क"),
                    "बैटरी खरीदना", MorningSummaryMessage("बैटरी खरीदना", "1 टास्क, बिना समय के"), "इस हफ़्ते", "1 बाकी", "आज",
                )
                else -> Words(
                    "Call Mum", MorningSummaryMessage("Call Mum at 19:00", "1 task for today"),
                    "Buy batteries", MorningSummaryMessage("Buy batteries", "1 task without a time"), "This week", "1 left", "today",
                )
            }
        }
    }

    companion object {
        private const val LONG_RU =
            "Позвонить в управляющую компанию и узнать, когда починят лифт, а заодно спросить про домофон и новые ключи"

        private fun stateOf(name: String, lang: String): OnboardingUiState {
            val words = Words.of(lang)
            val f = OnboardingPreviewFixtures
            fun OnboardingUiState.with(change: OnboardingPath.() -> OnboardingPath) = copy(path = path?.change())
            val pact = f.path(OnboardingStep.Pact, words.task, hasTime = true, hasPlan = true)
            val widget = f.path(OnboardingStep.Widget, words.task, hasTime = true)
            return when (name) {
                "when" -> f.path(OnboardingStep.When, words.task)
                "whenLong" -> f.path(OnboardingStep.When, LONG_RU)
                "whenLate" -> f.path(OnboardingStep.When, words.task).with {
                    copy(choices = com.antonchuraev.homesearchchecklist.feature.home.presentation.question.reminderChoices(
                        f.now.plus(kotlin.time.Duration.parse("5h")), kotlinx.datetime.TimeZone.currentSystemDefault(),
                    ).toList())
                }
                "morningTimed" -> f.path(OnboardingStep.Morning, words.task, hasTime = true).with { copy(sample = words.timed) }
                "morningUntimed" -> f.path(OnboardingStep.Morning, words.untimedTask).with { copy(sample = words.untimed) }
                "pact" -> pact
                "pactList" -> f.path(OnboardingStep.Pact, words.task, hasTime = true, hasPlan = true, list = PathList(1, words.list, 3))
                "pactPlan" -> f.path(OnboardingStep.Pact, words.task, hasPlan = true)
                "pactTime" -> f.path(OnboardingStep.Pact, words.task, hasTime = true)
                "pactLong" -> f.path(OnboardingStep.Pact, LONG_RU, hasTime = true, hasPlan = true)
                "pactOneWord" -> f.path(OnboardingStep.Pact, "Ы".repeat(100), hasTime = true, hasPlan = true)
                "pactLongAgreed" -> f.path(OnboardingStep.Pact, LONG_RU, hasTime = true, hasPlan = true).with { copy(pact = PactStage.Agreed) }
                "pactBlocked" -> pact.with { copy(permission = PathPermission.Blocked) }
                "pactAgreed" -> pact.with { copy(pact = PactStage.Agreed) }
                "widget" -> widget
                "widgetBlocked" -> widget.with { copy(permission = PathPermission.Blocked) }
                else -> error(name)
            }
        }

        private val Ru = Window("ru", 360, 800, "ru")
        private val RuLarge = Window("ru_fs15", 360, 800, "ru", 1.5f)
        private val Main = listOf("when", "morningTimed", "pact", "pactAgreed", "widget")

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun frames(): List<Array<Any>> {
            val all = listOf("when", "morningTimed", "morningUntimed", "pact", "pactList", "pactPlan", "pactTime", "pactAgreed", "widget", "widgetBlocked")
            val frames = (all + listOf("whenLong", "whenLate", "pactLong", "pactLongAgreed", "pactOneWord", "pactBlocked")).map { it to Ru } +
                (all + "whenLong").map { it to RuLarge } +
                all.map { it to Window("en_320", 320, 640, "en") } +
                Main.map { it to Window("hi_412", 412, 915, "hi") } +
                Main.map { it to Window("ru_dark", 360, 800, "ru", dark = true) } +
                Main.map { it to Window("ru_land", 800, 360, "ru") } +
                listOf("when", "morningTimed", "pact").map { it to Window("ru_fs20", 360, 800, "ru", 2f) } +
                listOf("pact", "when").map { it to Window("en_wide", 700, 1000, "en") } +
                // The smallest phone and one on its side, less the system bars: every promise stands above the answers.
                listOf("en", "ru", "hi").flatMap { lang ->
                    listOf("pact", "pactAgreed", "pactList").map { it to Window("${lang}_320x592", 320, 592, lang) }
                } +
                listOf("pact", "pactAgreed", "pactList").map { it to Window("ru_land312", 800, 312, "ru") }
            return frames.map { (state, window) -> arrayOf("onboardingPath_${state}_${window.tag}", state, window) }
        }
    }
}
