package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ActivityScenario
import com.antonchuraev.homesearchchecklist.desingsystem.adaptive.AppWindowSizeClass
import com.antonchuraev.homesearchchecklist.core.common.api.ReminderTarget
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskBriefPick
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskDensity
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskListData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskScreenState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskViewInput
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomeDeskHeader
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomeHeaderHost
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomePane
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomeSharedHeader
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomeView
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.buildDeskView
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.pendingTasks
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.readyWaitingTiles
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.seedLayout
import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.CaptureQuestionSlot
import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.CaptureQuestionUi
import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.ReminderChoice
import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.ReminderChoiceDay
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import kotlin.time.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/**
 * The second day's desk (SPEC first-minutes §9), built by the real derivation: 0 to 4 tasks, one
 * without a date, a mix. Frames go to build/reports/desk-day-two/ to be looked at.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DeskDayTwoShotsTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    private val defaultLocale = Locale.getDefault()
    private val defaultZone = java.util.TimeZone.getDefault()

    /** A row words its time in the device's zone: the frames must share the derivation's. */
    @Before
    fun setUp() = java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone(DeskFixtures.Tz.id))

    @After
    fun tearDown() {
        java.util.TimeZone.setDefault(defaultZone)
        Locale.setDefault(defaultLocale)
        stopKoin()
    }

    private class Look(val name: String, val width: Int, val lang: String = "en", val fontScale: Float = 1f, val dark: Boolean = false)

    private val looks = listOf(
        Look("w360", 360),
        Look("w360_ru", 360, "ru"),
        Look("w360_dark", 360, "ru", dark = true),
        Look("w320_ru_13", 320, "ru", 1.3f),
        Look("w320_ru_20", 320, "ru", 2f),
        Look("w412_hi", 412, "hi"),
    )

    @Test fun none() = shoot("t0") { emptyList() }

    @Test fun one() = shoot("t1") { lang -> listOf(task(lang, 0, hour = 18)) }

    @Test fun two() = shoot("t2") { lang -> listOf(task(lang, 0, hour = 18), task(lang, 1, hour = 12)) }

    @Test fun three() = shoot("t3") { lang -> listOf(task(lang, 0, hour = 18), task(lang, 1, hour = 12), task(lang, 2, hour = 20)) }

    @Test fun four() = shoot("t4") { lang ->
        listOf(task(lang, 0, hour = 18), task(lang, 1, hour = 12), task(lang, 2, hour = 20), task(lang, 3, hour = 21))
    }

    /** The question of the capture dock, over a desk with a tile behind it. */
    @Test fun question() = shoot(
        "question",
        CaptureQuestionSlot(
            question = CaptureQuestionUi(
                id = 1L,
                task = ReminderTarget.Item(1L, 11L, "a", "Call mum"),
                first = ReminderChoice(ReminderChoiceDay.Today, DeskFixtures.NowMorning),
                second = ReminderChoice(ReminderChoiceDay.Tomorrow, DeskFixtures.NowMorning),
            ),
            busy = true,
            pickerOpen = false,
            quietStart = false,
            onAnswer = { _, _ -> },
            onShown = { _, _ -> },
        ),
    ) { lang -> listOf(task(lang, 0, hour = 18), task(lang, 1, hour = 12), task(lang, 2, hour = 20)) }

    @Test fun undated() = shoot("undated") { lang -> listOf(task(lang, 0, hour = null)) }

    @Test fun mixed() = shoot("mixed") { lang -> listOf(task(lang, 0, hour = null), task(lang, 1, hour = 12), task(lang, 2, hour = 20)) }

    private fun task(lang: String, index: Int, hour: Int?): ChecklistFillItem {
        val text = when (lang) {
            "ru" -> listOf("Записаться к врачу", "Купить корм коту", "Позвонить маме", "Оплатить интернет")
            "hi" -> listOf("डॉक्टर से मिलना", "बिल्ली का खाना लाना", "माँ को फ़ोन करना", "इंटरनेट का बिल भरना")
            else -> listOf("Book a doctor's visit", "Buy cat food", "Call mum", "Pay the internet bill")
        }[index]
        val item = ChecklistFillItem(text = text, checked = false)
        // NowMorning is the reference instant; hours count from its day's midnight.
        if (hour == null) return item
        val day = Instant.fromEpochMilliseconds(DeskFixtures.NowMorning).toLocalDateTime(DeskFixtures.Tz).date
        return item.withReminderAt(LocalDateTime(day, LocalTime(hour, 0)).toInstant(DeskFixtures.Tz).toEpochMilliseconds())
    }

    private fun state(items: List<ChecklistFillItem>, lang: String, density: DeskDensity): DeskScreenState.Content {
        val inbox = DeskListData(
            Checklist(id = 1, name = "Inbox", items = emptyList(), isInbox = true),
            ChecklistFill(id = 11, checklistId = 1, name = "default", isDefault = true, items = items),
        )
        val now = DeskFixtures.NowMorning
        val pending = pendingTasks(listOf(inbox), "Inbox")
        val placements = seedLayout(
            listOf(DeskBriefPick(DeskTileKind.Today)),
            ready = readyWaitingTiles(listOf(inbox), pending, now, DeskFixtures.Tz),
        ).mapIndexed { i, p -> p.copy(id = i + 1L) }
        val view = buildDeskView(
            DeskViewInput(
                placements = placements,
                briefEnabled = true,
                pullSettled = true,
                density = density,
                lists = listOf(inbox),
                completed = emptyList(),
                boundFills = emptyMap(),
                templates = emptyMap(),
                nowMillis = now,
                timeZone = DeskFixtures.Tz,
                firstTickDone = items.size != 1,
                inboxTitle = if (lang == "ru") "Входящие" else "Inbox",
            ),
        )
        return DeskScreenState.Content(
            todayEpochDay = view.todayEpochDay,
            headline = view.headline,
            pack = view.pack,
            tiles = view.tiles,
            isEmpty = view.isEmpty,
            briefEnabled = true,
            nowMillis = now,
        )
    }

    @OptIn(ExperimentalRoborazziApi::class)
    private fun shoot(name: String, question: CaptureQuestionSlot? = null, items: (lang: String) -> List<ChecklistFillItem>) {
        for (look in looks) {
            Locale.setDefault(Locale.forLanguageTag(look.lang))
            val night = if (look.dark) "night" else "notnight"
            RuntimeEnvironment.setQualifiers("${look.lang}-w${look.width}dp-h780dp-port-$night-xhdpi")
            RuntimeEnvironment.setFontScale(look.fontScale)
            val state = state(items(look.lang), look.lang, DeskDensity.of(look.fontScale))
            ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
                scenario.onActivity { activity ->
                    activity.setContent {
                        AppTheme(darkTheme = look.dark) {
                            CompositionLocalProvider(LocalReducedMotion provides true) {
                                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                                    val scroll = rememberScrollState()
                                    val host = remember {
                                        HomeHeaderHost().apply {
                                            desk = HomeDeskHeader(mutableStateOf(state), mutableStateOf(DeskLocalUi()), scroll) {}
                                            openList = {}
                                        }
                                    }
                                    DeskContent(
                                        state = state,
                                        onIntent = {},
                                        actions = DeskItemActions.Preview,
                                        nowMillis = DeskFixtures.NowMorning,
                                        local = DeskLocalUi(),
                                        onLocalChange = {},
                                        windowSizeClass = AppWindowSizeClass.Compact,
                                        timeZone = DeskFixtures.Tz,
                                        skeletonDelayMillis = 0L,
                                        scroll = scroll,
                                        header = host,
                                        question = question,
                                    )
                                    HomeSharedHeader(
                                        host = host,
                                        selected = HomeView.Desk,
                                        motion = remember { HomeViewMotion(HomePane(desk = true, transient = false, resolved = true)) },
                                        onSelect = {},
                                    )
                                }
                            }
                        }
                    }
                }
                composeRule.waitForIdle()
                // The question waits a moment for its task.
                if (question != null) composeRule.mainClock.advanceTimeBy(1_000)
                composeRule.onRoot().captureRoboImage(
                    filePath = "build/reports/desk-day-two/${name}_${look.name}.png",
                    roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
                )
            }
        }
    }

}
