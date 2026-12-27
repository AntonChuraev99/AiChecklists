package com.antonchuraev.homesearchchecklist.feature.home.presentation

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.AttachmentOpener
import com.antonchuraev.homesearchchecklist.desingsystem.components.CaptureVoice
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.parser.SmartDateParserImpl
import com.antonchuraev.homesearchchecklist.feature.home.presentation.calendar.CalendarScreen
import com.antonchuraev.homesearchchecklist.feature.home.presentation.calendar.CalendarState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.CaptureAskGistiTag
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.CaptureTarget
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.DraftDueUiState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.ItemCreateReminderPreset
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.TaskDraft
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.withPreset
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.ChecklistDetailContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.ChecklistDetailState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.NoOpAppLogger
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxAiEntryAnalyticsTest
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxPage
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxScreen
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxScreenState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxTask
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.MyDayState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.TodayScreenState
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureScreenRoboImage
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale
import kotlin.time.Instant

/**
 * The line under the field of a new task: "when" as one pill, the star and Gisti as circles, the project in
 * the field; `build/new-task`.
 *
 *   ./gradlew :feature:home:testAndroidHostTest --tests "*NewTaskShotsTest*"
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NewTaskShotsTest(private val frame: Frame) {

    enum class Frame(val lang: String, val width: Int, val fontScale: Float) {
        RU_360_10("ru", 360, 1f),
        RU_360_13("ru", 360, 1.3f),
        RU_360_15("ru", 360, 1.5f),
        RU_360_20("ru", 360, 2f),
        RU_320_13("ru", 320, 1.3f),
        EN_360_13("en", 360, 1.3f),
        HI_360_13("hi", 360, 1.3f),
    }

    @get:Rule
    val rule = createEmptyComposeRule()
    private val defaultLocale = Locale.getDefault()

    @Before
    fun setUp() {
        stopKoin()
        startKoin {
            modules(
                module {
                    single<AnalyticsTracker> { InboxAiEntryAnalyticsTest.NoOpAnalytics }
                    single<AppLogger> { NoOpAppLogger }
                    single { AttachmentOpener() }
                },
            )
        }
        Locale.setDefault(Locale.forLanguageTag(frame.lang))
        RuntimeEnvironment.setQualifiers("${frame.lang}-w${frame.width}dp-h640dp-port-notnight-xhdpi")
        RuntimeEnvironment.setFontScale(frame.fontScale)
    }

    @After
    fun tearDown() {
        Locale.setDefault(defaultLocale)
        RuntimeEnvironment.setFontScale(1f)
        stopKoin()
    }

    @Test
    fun empty() = shoot("empty") { Inbox(TaskDraft()) }

    @Test
    fun typed() = shoot("typed") {
        val words = text("Call the dentist today at 15:00", "Позвонить стоматологу сегодня в 15:00", "आज 15:00 बजे डेंटिस्ट को फ़ोन")
        Inbox(TaskDraft(text = words, parsedToken = SmartDateParserImpl(NoOpAppLogger).parse(words, NOW, TimeZone.currentSystemDefault())))
    }

    @Test
    fun tomorrow() = shoot("tomorrow") { Inbox(draft().withPreset(ItemCreateReminderPreset.TOMORROW_MORNING, Instant.fromEpochMilliseconds(NOW))) }

    @Test
    fun later() = shoot("later") {
        Inbox(draft().copy(reminderPreset = ItemCreateReminderPreset.CUSTOM, reminderAt = NOW + 6 * 86_400_000L))
    }

    @Test
    fun projectAndStar() = shoot("project") { Inbox(draft().copy(important = true), target = 2L) }

    @Test
    fun planner() = shoot("planner") { Inbox(TaskDraft(), DraftDueUiState(plannerExpanded = true)) }

    @Test
    fun plannerDated() = shoot("planner_dated") {
        Inbox(draft().withPreset(ItemCreateReminderPreset.TONIGHT, Instant.fromEpochMilliseconds(NOW)), DraftDueUiState(plannerExpanded = true))
    }

    @Test
    fun recording() = shoot("recording") { Inbox(TaskDraft(), voice = voice(recording = true)) }

    @Test
    fun gisti() = shoot("gisti", act = { rule.onNodeWithTag(CaptureAskGistiTag).performClick() }) { Inbox(TaskDraft()) }

    @Test
    fun calendar() = shoot("calendar") {
        CalendarScreen(
            todayState = TodayScreenState.Loading,
            calendarState = CalendarState.Empty,
            drawerState = null,
            onTodayReminderClick = { _, _ -> },
            onTodayRetry = {},
            onCalendarIntent = {},
            contentBottomPadding = 0.dp,
            captureEnabled = true,
            captureDockOpen = true,
            myDay = MyDayState.Content(nowMillis = NOW, today = emptyList()),
            captureTargets = listOf(CaptureTarget(1L, "Inbox", isInbox = true)),
            onAskGisti = {},
            captureVoice = voice(),
        )
    }

    /** Its own set of chips, the same as before. */
    @Test
    fun projectScreen() = shoot("own_screen") {
        val name = text("Groceries", "Продукты", "किराना")
        ChecklistDetailContent(
            state = ChecklistDetailState.Content(
                checklist = Checklist(id = 2L, name = name, items = emptyList()),
                defaultFill = ChecklistFill(id = 1L, checklistId = 2L, name = name, items = emptyList()),
            ).copy(itemCreateMode = true),
            onIntent = {},
            useInlineAddRow = true,
            onAskGisti = {},
            captureVoice = voice(),
        )
    }

    @Composable
    private fun Inbox(draft: TaskDraft, due: DraftDueUiState = DraftDueUiState(), voice: CaptureVoice = voice(), target: Long? = null) = InboxScreen(
        state = InboxScreenState.Content(
            pages = listOf(
                InboxPage(
                    checklistId = 1L,
                    title = "Inbox",
                    isInbox = true,
                    tasks = listOf(InboxTask(ChecklistFillItem(text = text("Renew the passport", "Продлить загранпаспорт", "पासपोर्ट नवीनीकरण"), checked = false))),
                ),
                InboxPage(
                    checklistId = 2L,
                    title = text("Apartment renovation and moving to the new one", "Ремонт квартиры и переезд на новую квартиру", "नए घर की मरम्मत"),
                    isInbox = false,
                    tasks = emptyList(),
                    colorIndex = 1,
                ),
            ),
            draft = draft,
            due = due,
            nowMillis = NOW,
            captureTargetId = target,
        ),
        contentBottomPadding = 0.dp,
        onIntent = {},
        snackbarHostState = SnackbarHostState(),
        createDockOpen = true,
        onCreateDockDismiss = {},
        captureVoice = voice,
    )

    private fun draft() = TaskDraft(text = text("Buy tile adhesive", "Купить плиточный клей", "टाइल का गोंद खरीदना"))

    private fun voice(recording: Boolean = false) =
        CaptureVoice(recording, isTranscribing = false, onStart = {}, onStop = {}, onCancel = {}, level = { 0.6f })

    private fun text(en: String, ru: String, hi: String) = when (frame.lang) {
        "ru" -> ru
        "hi" -> hi
        else -> en
    }

    private fun shoot(name: String, act: () -> Unit = {}, content: @Composable () -> Unit) {
        // The caret and the clouds never rest.
        rule.mainClock.autoAdvance = false
        ActivityScenario.launch(ComponentActivity::class.java).onActivity { activity ->
            activity.setContent { AppTheme(darkTheme = false) { content() } }
        }
        rule.mainClock.advanceTimeBy(1_500)
        act()
        repeat(3) {
            rule.runOnIdle { Snapshot.sendApplyNotifications() }
            rule.mainClock.advanceTimeBy(1_000)
        }
        captureScreenRoboImage(
            "build/new-task/new_task_${name}_${frame.name.lowercase()}.png",
            RoborazziOptions(taskType = RoborazziTaskType.Record),
        )
    }

    companion object {
        /** Sunday, 27 December 2026, 13:18: the afternoon, so "Today" says "Tonight". */
        private val NOW = LocalDateTime(2026, 12, 27, 13, 18).toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds()

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun frames(): List<Array<Any>> = Frame.entries.map { arrayOf(it) }
    }
}
