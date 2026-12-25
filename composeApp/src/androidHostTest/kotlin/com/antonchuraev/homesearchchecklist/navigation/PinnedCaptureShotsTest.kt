package com.antonchuraev.homesearchchecklist.navigation

import aichecklists.core.designsystem.generated.resources.Res
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasText
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.home.presentation.calendar.CalendarScreen
import com.antonchuraev.homesearchchecklist.feature.home.presentation.calendar.CalendarState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.TaskDraft
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.MyDayState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.TodayScreenState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.CarryOverTask
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.CarryOverUi
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxPage
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxScreen
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxScreenState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxTask
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.ReminderAsk
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.ProjectLookUi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.After
import org.junit.Assert.assertTrue
import com.antonchuraev.homesearchchecklist.feature.create.presentation.create.CreateChecklistIntent
import com.antonchuraev.homesearchchecklist.feature.create.presentation.create.CreateChecklistScreen
import com.antonchuraev.homesearchchecklist.feature.create.presentation.create.CreateChecklistViewModel
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.NotificationsBannerUi
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.usecase.GetUserLimitsUseCase
import com.antonchuraev.homesearchchecklist.feature.user.domain.model.UserData
import android.os.Looper
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import org.robolectric.Shadows.shadowOf
import java.lang.reflect.Proxy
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
 * The Inbox and its capture dock inside the REAL v2 shell, on the window / theme / language matrix.
 * Reports only (`build/ux-report/pinned-capture`), never goldens.
 *
 *   ./gradlew :composeApp:testAndroidHostTest --tests "com.antonchuraev.homesearchchecklist.navigation.PinnedCaptureShotsTest"
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PinnedCaptureShotsTest(private val frame: Frame) {

    enum class Frame(val qualifiers: String, val locale: String = "en", val dark: Boolean = false, val fontScale: Float = 1f) {
        W360("w360dp-h780dp-port-xhdpi"),
        W360_DARK("w360dp-h780dp-port-night-xhdpi", dark = true),
        W320_RU_13("w320dp-h568dp-port-xhdpi", "ru", fontScale = 1.3f),
        W412_HI("w412dp-h892dp-port-xhdpi", "hi"),
        W360_FS20("w360dp-h780dp-port-xhdpi", fontScale = 2f),
        W700_RAIL("w700dp-h900dp-port-xhdpi"),
        W1000_DRAWER("w1000dp-h800dp-land-xhdpi"),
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

    private val ru get() = frame.locale == "ru"
    private fun t(en: String, ru: String) = if (this.ru) ru else en

    private fun task(text: String) = InboxTask(item = ChecklistFillItem(text = text, checked = false))

    private val inbox = InboxPage(
        checklistId = 1L,
        title = "Inbox",
        isInbox = true,
        tasks = List(40) { task(t("Task number ${it + 1}", "Задача номер ${it + 1}")) },
    )
    private val groceries = InboxPage(2L, t("Groceries", "Продукты"), false, listOf(task("Milk")), colorIndex = 0, emoji = "🛒")
    private val work = InboxPage(3L, t("Work", "Работа"), false, emptyList(), colorIndex = 1)
    private val plain = InboxPage(4L, t("A very long project name that needs all of sixty characters", "Очень длинное имя проекта на целых шестьдесят символов вот так"), false, emptyList())

    private val base = InboxScreenState.Content(pages = listOf(inbox, groceries, work, plain), nowMillis = NOW)

    /** Acceptance: the last of 40 tasks is fully above the plate and its "Add task". */
    @Test
    fun list() {
        shot("list", base)
        val last = t("Task number 40", "Задача номер 40")
        // With a stopped clock the scroll below would never settle.
        rule.mainClock.autoAdvance = true
        rule.onAllNodes(hasScrollToIndexAction()).onLast().performScrollToNode(hasText(last))
        rule.waitForIdle()
        rule.onNodeWithText(last).assertIsDisplayed()
        val bottom = rule.onNodeWithText(last).fetchSemanticsNode().boundsInRoot.bottom
        val addTop = rule.onNodeWithTag("plate_add_task").fetchSemanticsNode().boundsInRoot.top
        assertTrue("the last task ends at $bottom, \"Add task\" starts at $addTop", bottom <= addTop)
        save("list_end")
    }

    @Test
    fun emptyPage() {
        shot("empty_page", base.copy(pages = listOf(inbox.copy(tasks = emptyList()), groceries)))
    }

    /** "My day" with everything done: nothing on the page adds, so the plate does. */
    @Test
    fun calendarAllDone() { calendar("calendar_all_done", doneToday = 3) }

    /** An empty day starts with its own add row: no second one in the plate. */
    @Test
    fun calendarEmptyDay() { calendar("calendar_empty_day", doneToday = 0) }

    private fun calendar(name: String, doneToday: Int) = inShell(name, V2Destination.Calendar) {
        CalendarScreen(
            todayState = TodayScreenState.Loading,
            calendarState = CalendarState.Empty,
            drawerState = null,
            onTodayReminderClick = { _, _ -> },
            onTodayRetry = {},
            onCalendarIntent = {},
            contentBottomPadding = V2ShellMetrics.FabBandPadding,
            captureEnabled = true,
            onPinnedAddClick = {},
            myDay = MyDayState.Content(nowMillis = NOW, today = emptyList(), doneToday = doneToday),
        )
    }

    @Test
    fun captureEmpty() { shot("capture_empty", base.copy(captureTargetId = 2L), dock = true) }

    @Test
    fun captureText() {
        shot("capture_text", base.copy(captureTargetId = 4L, draft = TaskDraft(text = t("Buy oat milk", "Купить овсяное молоко"))), dock = true)
    }

    @Test
    fun captureFourLines() {
        shot("capture_four_lines", base.copy(draft = TaskDraft(text = t(LONG_EN, LONG_RU))), dock = true)
    }

    @Test
    fun morning() {
        shot("morning", base.copy(carryOver = CarryOverUi(stayed)))
    }

    @Test
    fun remindAsk() {
        shot("remind_ask", base.copy(reminderAsk = ReminderAsk(NOW + 3 * 3_600_000L, "Buy a gift for mum")))
    }

    @Test
    fun denied() {
        shot("denied", base.copy(notificationsBanner = NotificationsBannerUi(reminderVariant = true, settingsRequired = true)))
    }

    /** The project form with a chosen look, and the form's own sheet. */
    @Test
    fun create() {
        val viewModel = CreateChecklistViewModel(
            editChecklistId = null,
            initialText = null,
            checklistRepository = stub(),
            appNavigator = stub(),
            analyticsTracker = NoopAnalytics,
            getUserLimitsUseCase = GetUserLimitsUseCase(stub(), stub(), stub(), stub()),
            reminderScheduler = stub(),
            logger = NoopLogger,
            useProjectForm = true,
        )
        rule.mainClock.autoAdvance = false
        rule.setContent {
            AppTheme(darkTheme = frame.dark) { CreateChecklistScreen(useProjectForm = true, viewModel = viewModel) }
        }
        rule.mainClock.advanceTimeBy(1_000)
        save("create_plain")
        viewModel.sendIntent(CreateChecklistIntent.OnNameChange(t("Garden", "Сад")))
        viewModel.sendIntent(CreateChecklistIntent.OnColorSelected(0))
        viewModel.sendIntent(CreateChecklistIntent.OnEmojiSelected("🌱"))
        settle()
        save("create_look")
        viewModel.sendIntent(CreateChecklistIntent.OnLookClick)
        settle()
        save("create_sheet", windows = true)
    }

    private fun settle() = repeat(3) {
        shadowOf(Looper.getMainLooper()).idle()
        rule.mainClock.advanceTimeBy(1_000)
    }

    /** A dependency the form does not need here: flows never emit, everything else is null. */
    private inline fun <reified T : Any> stub(): T = Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, _ ->
        when (method.returnType) {
            StateFlow::class.java -> MutableStateFlow(UserData())
            Flow::class.java -> emptyFlow<Any>()
            Boolean::class.javaPrimitiveType -> false
            Int::class.javaPrimitiveType -> 0
            Long::class.javaPrimitiveType -> 5L
            else -> null
        }
    } as T

    @Test
    fun choose() { shot("choose", base.copy(carryOver = CarryOverUi(stayed, chosen = setOf("a"))), windows = true) }

    @Test
    fun picker() { shot("picker", base.copy(capturePickerOpen = true), dock = true, windows = true) }

    @Test
    fun look() {
        shot("look", base.copy(selectedPage = 1, projectLook = ProjectLookUi(2L, groceries.title, 0, "🛒")), windows = true)
    }

    private val stayed = listOf(
        CarryOverTask("a", t("Call the dentist", "Позвонить стоматологу"), "Inbox", listIsInbox = true),
        CarryOverTask("b", t("Order a filter for the coffee machine", "Заказать фильтр для кофемашины"), groceries.title),
        CarryOverTask("c", t("Water the plants", "Полить цветы"), work.title),
    )

    private fun shot(name: String, state: InboxScreenState.Content, dock: Boolean = false, windows: Boolean = false) =
        inShell(name, V2Destination.Inbox, dock, windows) {
            InboxScreen(
                state = state,
                contentBottomPadding = V2ShellMetrics.FabBandPadding,
                onIntent = {},
                snackbarHostState = remember { SnackbarHostState() },
                swallowRootBack = false,
                createDockOpen = dock,
                onCreateDockDismiss = {},
                anchorChecklistId = state.pages[state.selectedPage].checklistId,
                onAddWidget = {},
            )
        }

    private fun inShell(
        name: String,
        tab: String,
        dock: Boolean = false,
        windows: Boolean = false,
        screen: @Composable () -> Unit,
    ) {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            AppTheme(darkTheme = frame.dark) {
                V2NavigationShell(
                    selectedTab = tab,
                    onNavigate = {},
                    onOpenChat = {},
                    onOpenSettings = {},
                    onOpenUpdates = {},
                    captureOpen = dock,
                    onOpenChatVoice = {},
                    onStartVoiceCall = {},
                    content = { Box(Modifier.fillMaxSize()) { screen() } },
                )
            }
        }
        rule.mainClock.advanceTimeBy(2_000)
        save(name, windows)
    }

    private fun save(name: String, windows: Boolean = false) {
        val path = "build/ux-report/pinned-capture/${name}_${frame.name.lowercase()}.png"
        val options = RoborazziOptions(taskType = RoborazziTaskType.Record)
        if (windows) {
            captureScreenRoboImage(path, roborazziOptions = options)
        } else {
            rule.onRoot().captureRoboImage(path, roborazziOptions = options)
        }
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
        const val NOW = 1_766_649_600_000L
        const val LONG_EN = "Ask the landlord about the leaking tap, the broken blind in the bedroom, the new key for the gate and when the heating season starts this year"
        const val LONG_RU = "Спросить хозяина про текущий кран, сломанную штору в спальне, новый ключ от калитки и когда в этом году включат отопление"

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun frames() = Frame.entries
    }
}
