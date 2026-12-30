package com.antonchuraev.homesearchchecklist.navigation

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarDuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.ReminderTarget
import com.antonchuraev.homesearchchecklist.core.datastore.api.HintsRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeViewPrefsRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.InboxDisplayOptions
import com.antonchuraev.homesearchchecklist.core.datastore.api.InboxLayout
import com.antonchuraev.homesearchchecklist.core.datastore.api.WidgetOfferGate
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistTransactionRunner
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.DeskDao
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.home.presentation.calendar.CalendarScreen
import com.antonchuraev.homesearchchecklist.feature.home.presentation.calendar.CalendarState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.components.ProjectStartActions
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.TaskDraft
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.withCustomReminder
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskRepository
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomeHeaderHost
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomeTabRoute
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomeView
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomeViewHolder
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.NotificationsBannerUi
import com.antonchuraev.homesearchchecklist.feature.home.presentation.hints.HomeHintJournal
import com.antonchuraev.homesearchchecklist.feature.home.presentation.hints.HomeHintViewModel
import com.antonchuraev.homesearchchecklist.feature.home.presentation.hints.HomeLaunchSession
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.CarryOverTask
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.CarryOverUi
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxPage
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxScreen
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxScreenState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxTask
import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.CaptureQuestionSlot
import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.CaptureQuestionUi
import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.MorningQuestionUi
import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.ReminderChoice
import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.ReminderChoiceDay
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.MyDayState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.MyDayTask
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.TodayScreenState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.TomorrowRow
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.flow.flowOf
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.lang.reflect.Proxy
import java.util.Locale
import java.util.TimeZone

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
        W360_RU_15("w360dp-h800dp-port-xhdpi", "ru", fontScale = 1.5f),
        W320("w320dp-h640dp-port-xhdpi"),

        /** What a keyboard leaves of 360 x 640. */
        W360_KEYBOARD("w360dp-h390dp-port-xhdpi", "ru"),
    }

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
                    homeTab()
                },
            )
        }
    }

    /** What [HomeTabRoute] asks for: the list is the stored view, the desk is not seeded, hints are off. */
    private fun Module.homeTab() {
        single {
            HomeViewHolder(
                prefs = stub<HomeViewPrefsRepository>("getHomeView" to HomeView.Inbox.storageKey),
                analytics = get(),
                logger = get(),
                deskSupported = true,
            )
        }
        single {
            DeskRepository(
                deskDao = stub<DeskDao>("observeTiles" to flowOf(emptyList<Any>()), "observeState" to flowOf(null)),
                transactionRunner = ChecklistTransactionRunner { it() },
                pullSettled = flowOf(true),
                logger = get(),
            )
        }
        single { stub<ChecklistRepository>("observeInbox" to flowOf(null)) }
        viewModel {
            HomeHintViewModel(
                journal = HomeHintJournal(stub<HintsRepository>(), get(), enabled = false, nowMs = { NOW }),
                session = HomeLaunchSession { NOW },
                facts = { error("hints are off") },
                widgetOffer = stub<WidgetOfferGate>(),
                analytics = get(),
                logger = get(),
                nowMs = { NOW },
                onHome = flowOf(true),
            )
        }
    }

    /** [answers] by method name; any other call fails the capture. */
    private inline fun <reified T : Any> stub(vararg answers: Pair<String, Any>): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf<Class<*>>(T::class.java)) { self, method, args ->
            when (method.name) {
                // Compose compares it as a `remember` key.
                "equals" -> self === args[0]
                "hashCode" -> System.identityHashCode(self)
                else -> answers.firstOrNull { it.first == method.name }?.second
                    ?: error("${T::class.simpleName}.${method.name} is not expected")
            }
        } as T

    @After
    fun tearDown() {
        Locale.setDefault(defaultLocale)
        TimeZone.setDefault(defaultZone)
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
                .let { if (repeat == null) it.withReminderAt(at) else it.withRepeatRule(repeat, (checkNotNull(at) / MINUTE % 1440).toInt(), at) }
                .withAlarmEnabled(alarm),
        )

    private val dated = listOf(
        task(passport, NOW - DAY),
        task(dentist, NOW + 40 * MINUTE),
        task(long, NOW + 3 * HOUR),
        task(plants, NOW + 13 * HOUR, repeat = ReminderRepeatRule(RepeatType.DAILY)),
        task(gift, NOW + 8 * HOUR, alarm = false),
        task(filter, NOW + DAY),
        task(idea),
        task(t("Read about bread", "Прочитать про хлеб"), priority = 1),
    )

    private fun done(text: String) = InboxTask(item = ChecklistFillItem(text = text, checked = true))

    private val project = InboxPage(
        checklistId = 2L,
        title = t("Repairs", "Ремонт"),
        isInbox = false,
        tasks = listOf(
            task(t("Choose the tiles for the bathroom", "Выбрать плитку в ванную")),
            task(t("Call the plumber", "Позвонить сантехнику"), NOW + 7 * HOUR),
            task(t("Order the kitchen", "Заказать кухню"), NOW + 3 * DAY),
            task(t("Measure the hallway", "Замерить коридор")),
            done(t("Find a designer", "Найти дизайнера")),
            done(t("Agree on the budget", "Согласовать бюджет")),
        ),
        colorIndex = 0,
        emoji = "\uD83D\uDD28",
    )

    private fun projectPage(page: InboxPage) = inbox(dated).let { it.copy(pages = listOf(it.pages[0], page, it.pages[2]), selectedPage = 1) }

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

    @Test
    fun projectPage() = shell("project_page", V2Destination.Inbox) { Inbox(projectPage(project), anchor = 2L) }

    @Test
    fun projectPageDoneOpen() {
        shell("project_page_done_before", V2Destination.Inbox) { Inbox(projectPage(project), anchor = 2L) }
        rule.mainClock.autoAdvance = true
        // Below the fold on a small window: the list is the inner of the two scrollers.
        repeat(3) { rule.onRoot().performTouchInput { swipeUp(startY = height * 0.7f, endY = height * 0.3f) } }
        rule.onNodeWithTag("inbox_done_fold").performClick()
        rule.waitForIdle()
        repeat(3) { rule.onRoot().performTouchInput { swipeUp(startY = height * 0.7f, endY = height * 0.3f) } }
        rule.waitForIdle()
        save("project_page_done")
    }

    @Test
    fun projectPageEmpty() = shell("project_page_empty", V2Destination.Inbox) { Inbox(projectPage(project.copy(tasks = emptyList())), anchor = 2L) }

    // The strips, one frame each.

    @Test
    fun stripMorning() = shell("strip_morning", V2Destination.Inbox) {
        Inbox(inbox(dated).copy(carryOver = CarryOverUi(List(3) { CarryOverTask("$it", "Task $it", "Inbox", listIsInbox = true) })))
    }

    // "When should I remind you?": above the plate, in the open dock, and what is left once it is answered.

    private fun question(text: String = idea, late: Boolean = false, saving: Boolean = false) = CaptureQuestionSlot(
        question = CaptureQuestionUi(
            id = 1L,
            task = ReminderTarget.Item(1L, 1L, "a", text),
            first = if (late) ReminderChoice(ReminderChoiceDay.InOneHour, NOW + 12 * HOUR) else ReminderChoice(ReminderChoiceDay.Today, NOW + 11 * HOUR),
            second = ReminderChoice(ReminderChoiceDay.Tomorrow, NOW + DAY + HOUR),
            saving = saving,
        ),
        busy = true,
        pickerOpen = false,
        quietStart = true,
        onAnswer = { _, _ -> },
        onShown = { _, _ -> },
    )

    @Test
    fun questionOne() = shell("question_one", V2Destination.Inbox) { Inbox(inbox(listOf(task(idea))), question = question()) }

    @Test
    fun questionLong() = shell("question_long", V2Destination.Inbox) { Inbox(inbox(dated), question = question(long, late = true)) }

    @Test
    fun questionDock() = shell("question_dock", V2Destination.Inbox, dock = true) { Inbox(inbox(dated), question = question(), dock = true) }

    @Test
    fun questionMyDay() = shell("question_my_day", V2Destination.Calendar) { MyDay(emptyList(), question = question()) }

    @Test
    fun questionMyDayDock() = shell("question_my_day_dock", V2Destination.Calendar, dock = true) { MyDay(emptyList(), question = question(), dock = true) }

    /** The next task is being typed: the question is gone, the chips are back. */
    @Test
    fun questionDockTyping() = shell("question_dock_typing", V2Destination.Inbox, dock = true) {
        Inbox(inbox(dated).let { it.copy(draft = it.draft.copy(text = gift)) }, question = question().copy(question = null, busy = false), dock = true)
    }

    @Test
    fun questionAnswered() = shell("question_answered", V2Destination.Inbox, dock = true) {
        Inbox(
            inbox(dated),
            question = question().copy(question = null, busy = false),
            dock = true,
            message = t("I'll remind you today at 19:00", "Напомню сегодня в 19:00") to t("Undo", "Отменить"),
        )
    }

    // "Send your plan at 8:00?" on the list, and "What about tomorrow?" on the finished day.

    private val plan get() = question().copy(question = null, morning = MorningQuestionUi(minutes = 480))

    @Test
    fun planQuestion() = shell("plan_question", V2Destination.Inbox) { Inbox(inbox(dated), question = plan) }

    @Test
    fun planQuestionSaving() = shell("plan_question_saving", V2Destination.Inbox) {
        Inbox(inbox(dated), question = plan.copy(morning = MorningQuestionUi(minutes = 480, saving = true)))
    }

    @Test
    fun tomorrowAsk() = shell("tomorrow_ask", V2Destination.Calendar) { MyDay(emptyList(), done = 3, tomorrow = TomorrowRow.Ask) }

    @Test
    fun tomorrowAdded() = shell("tomorrow_added", V2Destination.Calendar) {
        MyDay(emptyList(), done = 3, tomorrow = TomorrowRow.Added(2), next = listOf(due("a", passport, NOW + DAY), due("b", dentist, NOW + DAY + HOUR)))
    }

    @Test
    fun tomorrowDock() = shell("tomorrow_dock", V2Destination.Calendar, dock = true) {
        MyDay(emptyList(), done = 3, tomorrow = TomorrowRow.Ask, dock = true, draft = TaskDraft().withCustomReminder(System.currentTimeMillis().let { it - it % DAY } + DAY + 9 * HOUR))
    }

    @Test
    fun oneSources() {
        shell("inbox_one_before", V2Destination.Inbox) { Inbox(inbox(listOf(task(idea)))) }
        openSheet("inbox_sparse_sources", "inbox_one_sources")
    }

    @Test
    fun stripNotifications() = shell("strip_notifications", V2Destination.Inbox) {
        Inbox(inbox(dated).copy(notificationsBanner = NotificationsBannerUi(reminderVariant = true, settingsRequired = false)))
    }

    @Test
    fun stripDenied() = shell("strip_denied", V2Destination.Inbox) {
        Inbox(inbox(dated).copy(notificationsBanner = NotificationsBannerUi(reminderVariant = true, settingsRequired = true)))
    }

    @Test
    fun stripTelegram() = shell("strip_telegram", V2Destination.Inbox) { Inbox(inbox(dated).copy(telegramPromoVisible = true)) }

    /** Notifications are off, but there is no task with a time yet: no strip. */
    @Test
    fun stripOverEmpty() = shell("strip_empty", V2Destination.Inbox) {
        Inbox(inbox(emptyList()).copy(notificationsBanner = NotificationsBannerUi(reminderVariant = false, settingsRequired = false)))
    }

    @Test
    fun stripDetails() {
        shell("strip_details_before", V2Destination.Inbox) {
            Inbox(inbox(dated).copy(notificationsBanner = NotificationsBannerUi(reminderVariant = true, settingsRequired = true)))
        }
        openSheet("inbox_strip_details", "strip_details")
    }

    @Test
    fun emptySources() {
        shell("inbox_empty_before", V2Destination.Inbox) { Inbox(inbox(emptyList())) }
        openSheet("inbox_empty_sources", "inbox_empty_sources")
    }

    private fun openSheet(tag: String, name: String) {
        rule.mainClock.autoAdvance = true
        rule.onNodeWithTag(tag).performScrollTo().performClick()
        rule.waitForIdle()
        rule.onAllNodes(isRoot()).onLast().captureRoboImage(
            "build/ux-report/lighter-screens/${name}_${frame.name.lowercase()}.png",
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
        )
    }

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
        due("d", plants, NOW + 13 * HOUR, repeat = ReminderRepeatRule(RepeatType.DAILY)),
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

    /** Through the Home tab, as App.kt mounts it: the tab draws the header with the switch. */
    @Composable
    private fun Inbox(state: InboxScreenState.Content, layout: InboxLayout = InboxLayout.CARDS, anchor: Long = 1L, question: CaptureQuestionSlot? = null, dock: Boolean = false, message: Pair<String, String>? = null) = HomeTabRoute(
        inbox = { sharedHeader, _, _ -> InboxPages(state, layout, anchor, sharedHeader, question, dock, message) },
        onAddItem = {},
        captureDockOpen = dock,
        onOpenProjects = {},
        onOpenChat = {},
    )

    @Composable
    private fun InboxPages(state: InboxScreenState.Content, layout: InboxLayout, anchor: Long, header: HomeHeaderHost?, question: CaptureQuestionSlot?, dock: Boolean, message: Pair<String, String>?) {
        val snackbars = remember { SnackbarHostState() }
        InboxScreen(
            state = state.copy(displayOptions = InboxDisplayOptions(layout = layout)),
            contentBottomPadding = V2ShellMetrics.FabBandPadding,
            onIntent = {},
            snackbarHostState = snackbars,
            swallowRootBack = false,
            createDockOpen = dock,
            onCreateDockDismiss = {},
            anchorChecklistId = anchor,
            onAddWidget = {},
            sharedHeader = header,
            projectStart = ProjectStartActions(onAskGisti = { _, _ -> }, onVoice = { _, _ -> }),
            question = question,
        )
        if (message != null) LaunchedEffect(Unit) { snackbars.showSnackbar(message.first, message.second, duration = SnackbarDuration.Indefinite) }
    }

    @Composable
    private fun MyDay(today: List<MyDayTask>, done: Int = 0, question: CaptureQuestionSlot? = null, dock: Boolean = false, tomorrow: TomorrowRow? = null, next: List<MyDayTask> = emptyList(), draft: TaskDraft = TaskDraft()) = CalendarScreen(
        todayState = TodayScreenState.Loading,
        calendarState = CalendarState.Empty,
        drawerState = null,
        onTodayReminderClick = { _, _ -> },
        onTodayRetry = {},
        onCalendarIntent = {},
        contentBottomPadding = V2ShellMetrics.FabBandPadding,
        captureEnabled = true,
        onPinnedAddClick = {},
        myDay = MyDayState.Content(nowMillis = NOW, today = today, doneToday = done, tomorrow = next),
        tomorrow = tomorrow,
        draft = draft,
        captureDockOpen = dock,
        question = question,
    )

    private fun shell(name: String, tab: String, dock: Boolean = false, screen: @Composable () -> Unit) {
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
                    captureOpen = dock,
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
