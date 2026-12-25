package com.antonchuraev.homesearchchecklist.navigation

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.datastore.api.InboxDisplayOptions
import com.antonchuraev.homesearchchecklist.core.datastore.api.InboxLayout
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import com.antonchuraev.homesearchchecklist.feature.home.presentation.calendar.CalendarScreen
import com.antonchuraev.homesearchchecklist.feature.home.presentation.calendar.CalendarState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxPage
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxScreen
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxScreenState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxTask
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.MyDayState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.MyDayTask
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.TodayScreenState
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.After
import org.junit.Assert.assertTrue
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

/**
 * The lighter task list and the plate with "Add task" inside the REAL v2 shell, on the window / theme /
 * language matrix. Reports only (`build/ux-report/lighter-screens`), never goldens.
 *
 *   ./gradlew :composeApp:testAndroidHostTest --tests "com.antonchuraev.homesearchchecklist.navigation.LighterScreensShotsTest"
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LighterScreensShotsTest(private val frame: Frame) {

    enum class Frame(val qualifiers: String, val locale: String = "en", val dark: Boolean = false, val fontScale: Float = 1f) {
        W360("w360dp-h780dp-port-xhdpi"),
        W360_RU("w360dp-h780dp-port-xhdpi", "ru"),
        W360_DARK("w360dp-h780dp-port-night-xhdpi", dark = true),
        W320_RU_13("w320dp-h568dp-port-xhdpi", "ru", fontScale = 1.3f),
        W412_HI("w412dp-h892dp-port-xhdpi", "hi"),
        W320_RU_20("w320dp-h568dp-port-xhdpi", "ru", fontScale = 2f),
        W700_RAIL("w700dp-h900dp-port-xhdpi"),
    }

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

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
                    single<AnalyticsTracker> { NoopAnalytics }
                    single<AppLogger> { NoopLogger }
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

    private fun t(en: String, ru: String) = if (frame.locale == "ru") ru else en

    private val passport get() = t("Renew the passport", "Продлить паспорт")
    private val dentist get() = t("Call the dentist", "Позвонить стоматологу")
    private val long get() = t(
        "Pick up the parcel from the post office on the corner before it closes for the holidays",
        "Забрать посылку из почтового отделения на углу, пока оно не закрылось на праздники",
    )
    private val plants get() = t("Water the plants", "Полить цветы")
    private val gift get() = t("Buy a gift for mum", "Купить подарок маме")
    private val filter get() = t("Order a filter for the coffee machine", "Заказать фильтр для кофемашины")
    private val idea get() = t("Sort the photos", "Разобрать фотографии")

    private fun task(text: String, at: Long? = null, repeat: ReminderRepeatRule? = null, alarm: Boolean = true, priority: Int = 0) =
        InboxTask(
            item = ChecklistFillItem(text = text, checked = false)
                .withPriority(priority)
                .let { if (repeat == null) it.withReminderAt(at) else it.withRepeatRule(repeat, 0, checkNotNull(at)) }
                .withAlarmEnabled(alarm),
        )

    private val dated = listOf(
        task(passport, NOW - DAY),
        task(dentist, NOW + 40 * MINUTE),
        task(long, NOW + 3 * HOUR),
        task(plants, NOW + 6 * HOUR, repeat = ReminderRepeatRule(RepeatType.DAILY)),
        task(gift, NOW + 8 * HOUR, alarm = false),
        task(filter, NOW + DAY),
        task(idea),
        task(t("Read about bread", "Прочитать про хлеб"), priority = 1),
    )

    private fun inbox(tasks: List<InboxTask>) = InboxScreenState.Content(
        pages = listOf(
            InboxPage(1L, "Inbox", true, tasks),
            InboxPage(2L, t("Groceries", "Продукты"), false, listOf(task("Milk")), colorIndex = 0, emoji = "\uD83D\uDED2"),
            InboxPage(3L, t("Work", "Работа"), false, emptyList(), colorIndex = 1),
        ),
        nowMillis = NOW,
    )

    @Test
    fun inboxDated() = shell("inbox", V2Destination.Inbox) { Inbox(inbox(dated)) }

    @Test
    fun inboxCompact() = shell("inbox_compact", V2Destination.Inbox) { Inbox(inbox(dated), InboxLayout.COMPACT) }

    @Test
    fun inboxOne() = shell("inbox_one", V2Destination.Inbox) { Inbox(inbox(listOf(task(idea)))) }

    @Test
    fun inboxEmpty() = shell("inbox_empty", V2Destination.Inbox) { Inbox(inbox(emptyList())) }

    /** The end of a long list: its last row ends above the plate. */
    @Test
    fun inboxThirty() {
        val last = t("Task 30", "Дело 30")
        shell("inbox_thirty", V2Destination.Inbox) { Inbox(inbox(List(30) { task(t("Task ${it + 1}", "Дело ${it + 1}")) })) }
        rule.mainClock.autoAdvance = true
        rule.onAllNodes(hasScrollToIndexAction()).onLast().performScrollToNode(hasText(last))
        rule.onAllNodes(hasScrollToIndexAction()).onLast().performTouchInput { swipeUp() }
        rule.waitForIdle()
        save("inbox_thirty_end")
        val bottom = rule.onNodeWithText(last).fetchSemanticsNode().boundsInRoot.bottom
        val add = rule.onNodeWithTag("plate_add_task").fetchSemanticsNode().boundsInRoot.top
        assertTrue("the last task ends at $bottom, \"Add task\" starts at $add", bottom <= add)
    }

    /** A finger held on "Add task". */
    @Test
    fun pressed() {
        shell("press_before", V2Destination.Inbox) { Inbox(inbox(listOf(task(idea)))) }
        rule.onNodeWithTag("plate_add_task").performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(400)
        save("pressed")
    }

    @Test
    fun myDay() = shell("my_day", V2Destination.Calendar) { MyDay(day) }

    @Test
    fun myDayDone() = shell("my_day_done", V2Destination.Calendar) { MyDay(emptyList(), done = 3) }

    @Test
    fun myDayEmpty() = shell("my_day_empty", V2Destination.Calendar) { MyDay(emptyList()) }

    /** Tabs whose screens have no capture of their own still have "Add task". */
    @Test
    fun projectsTab() = shell("tab_projects", V2Destination.Projects) {}

    private val day get() = listOf(
        due("a", passport, NOW - 2 * HOUR),
        due("b", dentist, NOW + 40 * MINUTE),
        due("c", long, NOW + 3 * HOUR),
        due("d", plants, NOW + 6 * HOUR, repeat = ReminderRepeatRule(RepeatType.DAILY)),
        due("e", gift, NOW + 8 * HOUR, alarm = false),
        MyDayTask("f", 2L, null, null, null, t("Groceries", "Продукты"), false, NOW + 9 * HOUR, false),
    )

    private fun due(id: String, title: String, at: Long, repeat: ReminderRepeatRule? = null, alarm: Boolean = true) = MyDayTask(
        id = id,
        checklistId = 1L,
        fillId = 1L,
        itemId = id,
        title = title,
        checklistName = "Inbox",
        isInbox = true,
        dueAt = at,
        isRecurring = repeat != null,
        repeatRule = repeat,
        alarmEnabled = alarm,
    )

    @Composable
    private fun Inbox(state: InboxScreenState.Content, layout: InboxLayout = InboxLayout.CARDS) = InboxScreen(
        state = state.copy(displayOptions = InboxDisplayOptions(layout = layout)),
        contentBottomPadding = V2ShellMetrics.FabBandPadding,
        onIntent = {},
        snackbarHostState = remember { SnackbarHostState() },
        swallowRootBack = false,
        createDockOpen = false,
        onCreateDockDismiss = {},
        anchorChecklistId = 1L,
        onAddWidget = {},
    )

    @Composable
    private fun MyDay(today: List<MyDayTask>, done: Int = 0) = CalendarScreen(
        todayState = TodayScreenState.Loading,
        calendarState = CalendarState.Empty,
        drawerState = null,
        onTodayReminderClick = { _, _ -> },
        onTodayRetry = {},
        onCalendarIntent = {},
        contentBottomPadding = V2ShellMetrics.FabBandPadding,
        captureEnabled = true,
        onPinnedAddClick = {},
        myDay = MyDayState.Content(nowMillis = NOW, today = today, doneToday = done),
    )

    private fun shell(name: String, tab: String, screen: @Composable () -> Unit) {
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
        save(name)
    }

    private fun save(name: String) = rule.onRoot().captureRoboImage(
        "build/ux-report/lighter-screens/${name}_${frame.name.lowercase()}.png",
        roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
    )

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
        fun frames(): List<Array<Any>> = Frame.entries.map { arrayOf(it) }
    }
}
