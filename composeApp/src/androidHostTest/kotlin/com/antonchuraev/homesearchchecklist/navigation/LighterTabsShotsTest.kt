package com.antonchuraev.homesearchchecklist.navigation

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteractionCollection
import androidx.compose.ui.test.filter
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import com.antonchuraev.homesearchchecklist.feature.home.presentation.calendar.AgendaItem
import com.antonchuraev.homesearchchecklist.feature.home.presentation.calendar.CalendarDays
import com.antonchuraev.homesearchchecklist.feature.home.presentation.calendar.CalendarScreen
import com.antonchuraev.homesearchchecklist.feature.home.presentation.calendar.CalendarState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.calendar.CalendarWeekState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.projects.ProjectRow
import com.antonchuraev.homesearchchecklist.feature.home.presentation.projects.ProjectsScreen
import com.antonchuraev.homesearchchecklist.feature.home.presentation.projects.ProjectsScreenState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.MyDayState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.MyDayTask
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.TodayReminderInfo
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.TodayScreenState
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import java.util.Locale
import java.util.TimeZone
import kotlinx.datetime.LocalDate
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
 * The lighter Projects, My day and Calendar inside the REAL v2 shell, on the same matrix as
 * [LighterScreensShotsTest]. Reports only (`build/ux-report/lighter-tabs`), never goldens.
 *
 *   ./gradlew :composeApp:testAndroidHostTest --tests "com.antonchuraev.homesearchchecklist.navigation.LighterTabsShotsTest"
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LighterTabsShotsTest(private val frame: LighterScreensShotsTest.Frame) {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val defaultLocale: Locale = Locale.getDefault()
    private val defaultZone: TimeZone = TimeZone.getDefault()

    @Before
    fun setUp() {
        Locale.setDefault(Locale.forLanguageTag(frame.locale))
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        RuntimeEnvironment.setQualifiers(frame.qualifiers)
        RuntimeEnvironment.setFontScale(frame.fontScale)
        stopKoin()
        startKoin {
            modules(
                module {
                    single<AnalyticsTracker> { NoopAnalytics }
                    single<AppLogger> { NoopLogger }
                },
            )
        }
    }

    @After
    fun tearDown() {
        Locale.setDefault(defaultLocale)
        TimeZone.setDefault(defaultZone)
        RuntimeEnvironment.setFontScale(1f)
        stopKoin()
    }

    // ── Projects ─────────────────────────────────────────────────────────────────────────────────

    @Test
    fun projects() = projects(
        "projects",
        ProjectsScreenState.Content(
            listOf(
                row(1, t("Groceries", "Продукты"), open = 5, total = 7, color = 0, emoji = "\uD83D\uDED2"),
                row(2, t("Work", "Работа"), open = 12, total = 20, color = 1),
                row(3, t("Trip to Kazan", "Поездка в Казань"), open = 3, total = 6, color = 5, emoji = "\uD83E\uDDF3"),
                row(4, t("Home", "Дом"), open = 0, total = 4),
                row(5, t("Apartment renovation and moving to the new place", "Ремонт квартиры и переезд на новое место"), open = 128, total = 140),
                row(6, t("Ideas", "Идеи"), open = 0, total = 0),
            ),
        ),
    )

    @Test
    fun projectsMany() = projects(
        "projects_many",
        ProjectsScreenState.Content((1L..20L).map { row(it, t("Project $it", "Проект $it"), open = it.toInt(), total = 30, color = (it % 8).toInt().takeIf { c -> c > 3 }) }),
    )

    @Test
    fun projectsEmpty() = projects("projects_empty", ProjectsScreenState.Content(emptyList()))

    @Test
    fun projectsLoading() = projects("projects_loading", ProjectsScreenState.Loading)

    @Test
    fun projectsError() = projects("projects_error", ProjectsScreenState.Error)

    // ── My day ───────────────────────────────────────────────────────────────────────────────────

    @Test
    fun myDay() = calendar("my_day", normal)

    @Test
    fun myDayOverloaded() = calendar("my_day_overloaded", overloaded)

    @Test
    fun myDayOverdue() = calendar("my_day_only_overdue", onlyOverdue)

    @Test
    fun myDayDone() = calendar("my_day_all_done", allDone)

    @Test
    fun myDayEmpty() = calendar("my_day_empty", emptyList())

    @Test
    fun myDayLoading() = calendar("my_day_loading", emptyList(), loading = true)

    // ── Calendar ─────────────────────────────────────────────────────────────────────────────────

    @Test
    fun calendar() = calendar("calendar", normal, week = true)

    @Test
    fun calendarOverloaded() = calendar("calendar_overloaded", overloaded, week = true)

    @Test
    fun calendarOverdue() = calendar("calendar_only_overdue", onlyOverdue, week = true)

    @Test
    fun calendarDone() = calendar("calendar_all_done", allDone, week = true)

    @Test
    fun calendarEmpty() = calendar("calendar_empty", emptyList(), week = true)

    @Test
    fun calendarLoading() = calendar("calendar_loading", emptyList(), loading = true, week = true)

    // ── harness ──────────────────────────────────────────────────────────────────────────────────

    private fun t(en: String, ru: String) = if (frame.locale == "ru") ru else en

    private val passport get() = t("Renew the passport", "Продлить загранпаспорт")
    private val dentist get() = t("Call the dentist", "Позвонить стоматологу")
    private val parcel get() = t(
        "Pick up the parcel from the post office on the corner before it closes for the holidays",
        "Забрать посылку из почтового отделения на углу, пока оно не закрылось на праздники",
    )
    private val home get() = t("Home", "Дом")

    private val normal get() = listOf(
        entry("late", passport, NOW - 3 * DAY, home, color = 2),
        entry("done1", t("Morning pills", "Утренние таблетки"), NOW - HOUR, done = true),
        entry("done2", t("Take out the bins", "Вынести мусор"), NOW - 2 * HOUR, home, color = 2, done = true),
        entry("next", dentist, NOW + 40 * MINUTE),
        entry("parcel", parcel, NOW + 3 * HOUR, t("Repairs", "Ремонт"), color = 0, emoji = "\uD83D\uDD28"),
        entry("plants", t("Water the plants", "Полить цветы"), NOW + 10 * HOUR, repeat = ReminderRepeatRule(RepeatType.DAILY)),
        entry("internet", t("Pay for internet", "Оплатить интернет"), NOW + 11 * HOUR, home, color = 2, alarm = false),
        entry("t1", t("Meet the plumber", "Встретить сантехника"), NOW + DAY + 2 * HOUR, home, color = 2),
        entry("t2", t("Buy a gift for mum", "Купить подарок маме"), NOW + DAY + 6 * HOUR),
        entry("w1", "Run", NOW + 2 * DAY, t("Sport", "Спорт"), color = 4),
    )

    private val overloaded get() = (1..18).map {
        entry("o$it", if (it % 5 == 0) parcel else t("Task $it", "Дело $it"), NOW - 3 * HOUR + it * 45 * MINUTE, if (it % 3 == 0) home else null, color = 2)
    } + (1..4).map { entry("y$it", t("Missed $it", "Пропущено $it"), NOW - it * DAY, home, color = 2) }

    private val onlyOverdue get() = listOf(
        entry("a", passport, NOW - 3 * DAY, home, color = 2),
        entry("b", dentist, NOW - DAY),
        entry("c", parcel, NOW - 2 * DAY, t("Repairs", "Ремонт"), color = 0, emoji = "\uD83D\uDD28"),
    )

    private val allDone get() = listOf(
        entry("a", passport, NOW - 3 * HOUR, home, color = 2, done = true),
        entry("b", dentist, NOW - 2 * HOUR, done = true),
        entry("c", parcel, NOW - HOUR, done = true),
        entry("t1", t("Meet the plumber", "Встретить сантехника"), NOW + DAY + 2 * HOUR, home, color = 2),
    )

    private fun row(id: Long, title: String, open: Int, total: Int, color: Int? = null, emoji: String? = null) = ProjectRow(
        checklistId = id,
        title = title,
        openCount = open,
        totalCount = total,
        reminderCount = 0,
        isComplete = total > 0 && open == 0,
        isEmpty = total == 0,
        colorIndex = color,
        emoji = emoji,
    )

    /** [list] null = the Inbox. */
    private fun entry(
        id: String, title: String, at: Long, list: String? = null, color: Int? = null, emoji: String? = null,
        done: Boolean = false, repeat: ReminderRepeatRule? = null, alarm: Boolean = true,
    ) = TodayReminderInfo.ItemLevel(
        checklistId = if (list == null) 1L else 2L, checklistName = list ?: "Inbox", fillId = 1L, itemId = id, itemText = title,
        reminderAt = at, isRecurring = repeat != null, isInbox = list == null, colorIndex = color.takeIf { list != null },
        emoji = emoji, isDone = done, repeatRule = repeat, alarmEnabled = alarm,
    )

    private fun TodayReminderInfo.ItemLevel.asTask() = MyDayTask(
        id = itemId, checklistId = checklistId, fillId = fillId, itemId = itemId, title = itemText, checklistName = checklistName,
        isInbox = isInbox, dueAt = reminderAt, isRecurring = isRecurring, repeatRule = repeatRule, alarmEnabled = alarmEnabled,
        colorIndex = colorIndex, emoji = emoji,
    )

    private fun dateOf(at: Long) = LocalDate.fromEpochDays((at / DAY).toInt())

    private fun projects(name: String, state: ProjectsScreenState) = shell(name, V2Destination.Projects) {
        ProjectsScreen(state = state, onIntent = {}, contentBottomPadding = V2ShellMetrics.FabBandPadding)
    }

    private fun calendar(name: String, all: List<TodayReminderInfo.ItemLevel>, loading: Boolean = false, week: Boolean = false) =
        shell(
            name, V2Destination.Calendar,
            prepare = {
                if (week) {
                    rule.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).filterPages()[1]
                        .performSemanticsAction(SemanticsActions.OnClick)
                    rule.mainClock.advanceTimeBy(1_000)
                }
            },
        ) { Calendar(all.sortedBy { it.reminderAt }, loading) }

    /** The page tabs, without the tabs of the shell's own bar. */
    private fun SemanticsNodeInteractionCollection.filterPages() = filter(hasAnyAncestor(hasTestTag("calendar_tabs")))

    @Composable
    private fun Calendar(all: List<TodayReminderInfo.ItemLevel>, loading: Boolean) {
        val today = dateOf(NOW)
        val open = all.filter { !it.isDone }
        CalendarScreen(
            todayState = TodayScreenState.Loading,
            calendarState = when {
                loading -> CalendarState.Loading
                open.isEmpty() -> CalendarState.Empty
                else -> CalendarState.Content(
                    open.groupBy { dateOf(it.reminderAt).takeIf { day -> day >= today } }.flatMap { (day, rows) ->
                        listOf(AgendaItem.DateHeader(epochDay = day?.toEpochDays() ?: Long.MIN_VALUE, label = "")) +
                            rows.map { AgendaItem.ReminderRow(it) }
                    },
                )
            },
            drawerState = null,
            onTodayReminderClick = { _, _ -> },
            onTodayRetry = {},
            onCalendarIntent = {},
            contentBottomPadding = V2ShellMetrics.FabBandPadding,
            captureEnabled = true,
            onPinnedAddClick = {},
            myDay = if (loading) {
                MyDayState.Loading
            } else {
                MyDayState.Content(
                    nowMillis = NOW,
                    today = open.filter { dateOf(it.reminderAt) <= today }.map { it.asTask() },
                    doneToday = all.count { it.isDone },
                    tomorrow = open.filter { dateOf(it.reminderAt) > today && it.reminderAt < NOW + 2 * DAY - 8 * HOUR }.map { it.asTask() },
                )
            },
            week = if (loading) {
                CalendarWeekState.Loading
            } else {
                CalendarWeekState.Content(
                    CalendarDays(today, all.groupBy { dateOf(it.reminderAt) }, open.filter { dateOf(it.reminderAt) < today }),
                )
            },
        )
    }

    private fun shell(name: String, tab: String, prepare: () -> Unit = {}, screen: @Composable () -> Unit) {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            AppTheme(darkTheme = frame.dark) {
                V2NavigationShell(
                    selectedTab = tab,
                    onNavigate = {},
                    onOpenChat = {},
                    onOpenSettings = {},
                    onOpenUpdates = {},
                    onOpenChatVoice = {},
                    onStartVoiceCall = {},
                    onAddTask = {},
                    content = { Box(Modifier.fillMaxSize()) { screen() } },
                )
            }
        }
        rule.mainClock.advanceTimeBy(2_000)
        prepare()
        rule.onRoot().captureRoboImage(
            "build/ux-report/lighter-tabs/${name}_${frame.name.lowercase()}.png",
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
        )
    }

    private object NoopLogger : AppLogger {
        override fun debug(tag: String, message: String) {}
        override fun info(tag: String, message: String) {}
        override fun warning(tag: String, message: String) {}
        override fun error(tag: String, message: String, throwable: Throwable?) {}
    }

    private object NoopAnalytics : AnalyticsTracker {
        override fun setUserId(userId: String) {}
        override fun setUserProperties(properties: Map<String, Any>) {}
        override fun screenView(name: String) {}
        override fun event(name: String, params: Map<String, Any>) {}
    }

    companion object {
        /** 2025-12-25, 08:00 UTC. */
        private const val NOW = 1_766_649_600_000L
        private const val MINUTE = 60_000L
        private const val HOUR = 60 * MINUTE
        private const val DAY = 24 * HOUR

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun frames(): List<Array<Any>> = LighterScreensShotsTest.Frame.entries.map { arrayOf(it) }
    }
}
