package com.antonchuraev.homesearchchecklist.feature.home.presentation.calendar

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.desingsystem.theme.GistiColors
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.TodayReminderInfo
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.CaptureTarget
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.TaskDraft
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.EveningChoice
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.EveningState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.EveningTask
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.MyDayState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.NightContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.NightState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.NightSummary
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.NightUndo
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.TodayScreenState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.TomorrowStart
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.WrapUpContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.WrapUpState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.toMyDayTask
import com.github.takahirom.roborazzi.captureRoboImage
import java.util.Locale
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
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

/**
 * The `Calendar`, `WrapUp` and `Night` boards and the v2 "My day" on the window / theme / language matrix.
 *
 *   ./gradlew :feature:home:recordRoborazziAndroidHostTest --tests "<this class>"
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CalendarDesignShotsTest(private val frame: Frame) {

    enum class Frame(val qualifiers: String, val locale: String, val dark: Boolean = false, val fontScale: Float = 1f) {
        W360_LIGHT("w360dp-h780dp-port-xhdpi", "en-GB"),
        W360_DARK("w360dp-h780dp-port-night-xhdpi", "en-US", dark = true),
        W320_RU_13("w320dp-h640dp-port-xhdpi", "ru-RU", fontScale = 1.3f),
        W412_HI("w412dp-h892dp-port-xhdpi", "hi-IN"),
        W1000_LIGHT("w1000dp-h700dp-land-xhdpi", "en-GB"),
    }

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val defaultLocale: Locale = Locale.getDefault()

    @Before
    fun setUp() {
        Locale.setDefault(Locale.forLanguageTag(frame.locale))
        RuntimeEnvironment.setQualifiers(frame.qualifiers)
        RuntimeEnvironment.setFontScale(frame.fontScale)
        stopKoin()
        startKoin {
            modules(
                module {
                    single<AnalyticsTracker> { Analytics }
                    single<AppLogger> { Logger }
                },
            )
        }
    }

    @After
    fun tearDown() {
        Locale.setDefault(defaultLocale)
        RuntimeEnvironment.setFontScale(1f)
        stopKoin()
    }

    @Test
    fun day() = calendarShot("calendar_day", infos())

    @Test
    fun overdue() = calendarShot(
        "calendar_overdue",
        infos() + entry("late", text("Renew the passport", "Продлить загранпаспорт"), 22, 10, home, colorIndex = 2),
    )

    @Test
    fun otherDay() = calendarShot("calendar_other_day", infos(), tap = 26)

    /** The 27th closes a Monday week; a Sunday week (US, Hindi) has the 20th free, which is a past day. */
    @Test
    fun emptyDay() = calendarShot(
        "calendar_empty_day", infos(), tap = if (localeFirstDayOfWeek() == DayOfWeek.MONDAY) 27 else 20,
    )

    @Test
    fun captureForDay() = shot("calendar_capture") {
        Screen(infos(), dockOpen = true, draft = TaskDraft(text = text("Buy candles", "Купить свечи")))
    }

    @Test
    fun wideAgenda() = calendarShot("calendar_agenda", infos())

    @Test
    fun myDayEvening() = shot("my_day_evening") { Screen(infos(), evening = EveningState(leftCount = 3), hour = 19) }

    @Test
    fun wrapUp() = shot("wrap_up") {
        Surface(color = MaterialTheme.colorScheme.background) {
            WrapUpContent(
                WrapUpState(
                    infos().filterIsInstance<TodayReminderInfo.ItemLevel>().filter { !it.isDone }.mapIndexed { i, info ->
                        EveningTask(info, EveningChoice.entries[if (i == 1) 2 else if (i == 2) 1 else 0])
                    },
                ),
                onIntent = {},
            )
        }
    }

    @Test
    fun night() = shot("night") {
        Surface(color = GistiColors.inboxSolid, contentColor = GistiColors.onSolid) {
            NightContent(
                NightState(
                    doneToday = 1,
                    tomorrow = TomorrowStart(at(25, 10), text("Dentist", "Стоматолог")),
                    moved = 3,
                    dropped = 1,
                    undo = NightUndo.Available,
                    summary = NightSummary(enabled = true, timeMinutes = 480),
                ),
                onIntent = {},
                onSummaryToggle = {},
            )
        }
    }

    // ── harness ──────────────────────────────────────────────────────────────────────────────────

    private fun calendarShot(name: String, infos: List<TodayReminderInfo>, tap: Int? = null) =
        shot(name, prepare = {
            openCalendarTab()
            if (tap != null) day(tap)
        }) { Screen(infos) }

    private fun openCalendarTab() {
        composeTestRule.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))[1]
            .performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.mainClock.advanceTimeBy(1_000)
    }

    private fun day(number: Int) {
        if (frame == Frame.W1000_LIGHT) return
        val spoken = hasContentDescription(" $number", substring = true) or hasContentDescription("$number ", substring = true)
        composeTestRule.onAllNodes(spoken and isSelectable())[0].performSemanticsAction(SemanticsActions.OnClick)
        // The clock is paused: the plain state write reaches the recomposer only when it is applied.
        composeTestRule.runOnIdle { Snapshot.sendApplyNotifications() }
        composeTestRule.mainClock.advanceTimeBy(1_000)
    }

    private fun shot(name: String, prepare: () -> Unit = {}, content: @Composable () -> Unit) {
        // Clouds animate; a pinned clock keeps the frame reproducible.
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent { AppTheme(darkTheme = frame.dark, content = content) }
        composeTestRule.mainClock.advanceTimeBy(1_000)
        prepare()
        composeTestRule.onRoot().captureRoboImage("$OUTPUT/${name}_${frame.name.lowercase()}.png")
    }

    @Composable
    private fun Screen(
        infos: List<TodayReminderInfo>,
        dockOpen: Boolean = false,
        draft: TaskDraft = TaskDraft(),
        evening: EveningState = EveningState(),
        hour: Int = 16,
    ) = CalendarScreen(
        todayState = TodayScreenState.Loading,
        calendarState = CalendarState.Content(
            infos.filter { !it.isDone }.groupBy { dayOf(it) }.toSortedMap().flatMap { (day, rows) ->
                listOf(AgendaItem.DateHeader(epochDay = LocalDate(2026, 12, day).toEpochDays(), label = "")) +
                    rows.sortedBy { it.reminderAt }.map { AgendaItem.ReminderRow(it) }
            },
        ),
        drawerState = null,
        onTodayReminderClick = { _, _ -> },
        onTodayRetry = {},
        onCalendarIntent = {},
        contentBottomPadding = 8.dp,
        captureEnabled = true,
        captureDockOpen = dockOpen,
        draft = draft,
        myDay = MyDayState.Content(
            nowMillis = at(24, hour),
            today = infos.filter { dayOf(it) == 24 && !it.isDone }.map { it.toMyDayTask() },
            doneToday = 1,
        ),
        week = CalendarWeekState.Content(calendarDays(infos, LocalDate(2026, 12, 24), TimeZone.currentSystemDefault())),
        captureTargets = listOf(CaptureTarget(1L, "Inbox", isInbox = true)),
        onAskGisti = {},
        evening = evening,
    )

    private fun text(en: String, ru: String) = if (frame.locale.startsWith("ru")) ru else en
    private val home get() = text("Home", "Дом")

    private fun at(day: Int, hour: Int, minute: Int = 0): Long =
        LocalDateTime(2026, 12, day, hour, minute).toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds()

    private fun dayOf(info: TodayReminderInfo): Int = (21..27).first { info.reminderAt < at(it + 1, 0) && info.reminderAt >= at(it, 0) }

    private fun entry(
        id: String, title: String, day: Int, hour: Int, list: String,
        colorIndex: Int? = null, emoji: String? = null, done: Boolean = false, inbox: Boolean = false,
        repeat: ReminderRepeatRule? = null, minute: Int = 0,
    ) = TodayReminderInfo.ItemLevel(
        checklistId = if (inbox) 1L else 2L, checklistName = list, fillId = 1L, itemId = id, itemText = title,
        reminderAt = at(day, hour, minute), isRecurring = repeat != null, isInbox = inbox,
        colorIndex = colorIndex, emoji = emoji, isDone = done, repeatRule = repeat,
    )

    private fun infos(): List<TodayReminderInfo> {
        val birthday = text("Maya's birthday", "День рождения Майи")
        return listOf(
            entry("m", "Bins", 21, 9, home, colorIndex = 2, done = true),
            entry("t", "Read", 22, 9, "Books", colorIndex = 3, done = true),
            entry("w1", "Run", 23, 9, "Sport", colorIndex = 4, done = true),
            entry("w2", "Swim", 23, 10, "Sport", colorIndex = 4, done = true),
            entry("bins", text("Take out the bins", "Вынести мусор"), 24, 9, home, colorIndex = 2, done = true),
            entry("plumber", text("Call the plumber", "Позвонить сантехнику по поводу крана"), 24, 17, home, colorIndex = 2),
            entry("cake", text("Pick up the cake", "Забрать торт"), 24, 18, birthday, colorIndex = 5, emoji = "\uD83C\uDF82", minute = 30),
            entry(
                "plants", text("Water the plants", "Полить цветы"), 24, 20, "Inbox", inbox = true,
                repeat = ReminderRepeatRule(type = RepeatType.WEEKLY, interval = 1),
            ),
            entry("invoice", text("Send the invoice", "Отправить счёт"), 24, 20, "Inbox", inbox = true),
            entry("f1", text("Dentist", "Стоматолог"), 25, 10, "Inbox", inbox = true),
            entry("f2", "Candles", 25, 12, birthday, colorIndex = 5),
            entry("s1", text("Set the table", "Накрыть на стол"), 26, 12, birthday, colorIndex = 5, emoji = "\uD83C\uDF82"),
            entry("s2", text("Meet the guests", "Встретить гостей"), 26, 15, birthday, colorIndex = 5, emoji = "\uD83C\uDF82"),
            entry("s3", "Cake", 26, 16, birthday, colorIndex = 5),
            entry("s4", "Clean up", 26, 20, home, colorIndex = 2),
            entry("s5", "Fifth", 26, 21, home, colorIndex = 2),
        )
    }

    private object Logger : AppLogger {
        override fun debug(tag: String, message: String) = Unit
        override fun info(tag: String, message: String) = Unit
        override fun warning(tag: String, message: String) = Unit
        override fun error(tag: String, message: String, throwable: Throwable?) = Unit
    }

    private object Analytics : AnalyticsTracker {
        override fun setUserId(userId: String) = Unit
        override fun setUserProperties(properties: Map<String, Any>) = Unit
        override fun screenView(name: String) = Unit
        override fun event(name: String, params: Map<String, Any>) = Unit
    }

    companion object {
        private const val OUTPUT = "build/design-refresh-shots"

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun frames(): List<Array<Any>> = Frame.entries.map { arrayOf(it) }
    }
}
