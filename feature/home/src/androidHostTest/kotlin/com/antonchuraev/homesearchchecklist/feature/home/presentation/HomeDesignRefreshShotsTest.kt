package com.antonchuraev.homesearchchecklist.feature.home.presentation

import androidx.activity.ComponentActivity
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.AttachmentOpener
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistItem
import com.antonchuraev.homesearchchecklist.feature.home.presentation.calendar.CalendarScreen
import com.antonchuraev.homesearchchecklist.feature.home.presentation.calendar.CalendarState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.components.ProjectStartActions
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.ChecklistDetailContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.ChecklistDetailState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxPage
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxScreen
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxScreenState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxTask
import com.antonchuraev.homesearchchecklist.feature.home.presentation.projects.ProjectsScreen
import com.antonchuraev.homesearchchecklist.feature.home.presentation.projects.ProjectsScreenState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.MyDayState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.MyDayTask
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.TodayScreenState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.UndatedTask
import com.github.takahirom.roborazzi.captureRoboImage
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

/**
 * Design refresh 2026-12, Home: every changed state on the window / theme / language matrix, drawn
 * through the real screens on fake state.
 *
 *   ./gradlew :feature:home:recordRoborazziAndroidHostTest --tests "<this class>"
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeDesignRefreshShotsTest(private val frame: Frame) {

    enum class Frame(val qualifiers: String, val locale: String, val dark: Boolean = false, val fontScale: Float = 1f) {
        W360_LIGHT("w360dp-h780dp-port-xhdpi", "en"),
        W360_DARK("w360dp-h780dp-port-night-xhdpi", "en", dark = true),
        W320_RU_13("w320dp-h640dp-port-xhdpi", "ru", fontScale = 1.3f),
        W412_HI("w412dp-h892dp-port-xhdpi", "hi"),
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
                    single<AnalyticsTracker> { NoopAnalytics }
                    single<AppLogger> { NoopLogger }
                    single { AttachmentOpener() }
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
    fun inboxCard() = shot("inbox_card") {
        Inbox(
            page(
                tasks = listOf(
                    InboxTask(item(text("Pick up the parcel", "Забрать посылку на почте")).withReminderAt(at(17))),
                    InboxTask(item(text("Pay for internet", "Оплатить интернет")).withReminderAt(at(21))),
                    InboxTask(item(text("Order a filter for the coffee machine", "Заказать фильтр для кофемашины"))),
                    InboxTask(item(text("Ask Lena about the keys", "Спросить у Лены про ключи"))),
                ),
            ),
        )
    }

    @Test
    fun emptyInbox() = shot("empty_inbox") { Inbox(page(tasks = emptyList())) }

    @Test
    fun emptyProject() = shot("empty_project") {
        Inbox(InboxPage(checklistId = 7L, title = groceries, isInbox = false, tasks = emptyList()))
    }

    @Test
    fun myDay() = shot("my_day") {
        Day(
            MyDayState.Content(
                nowMillis = now,
                today = listOf(
                    task("a", text("Pick up the parcel", "Забрать посылку на почте"), at(17), isInbox = true),
                    task("b", text("Morning pills", "Утренние таблетки"), at(9), recurring = true),
                    task("c", text("Pay for internet", "Оплатить интернет"), at(21)),
                    task("d", null, at(20)),
                ),
            ),
        )
    }

    @Test
    fun emptyDay() = shot("empty_day") {
        Day(
            MyDayState.Content(
                nowMillis = now,
                today = emptyList(),
                undated = listOf(
                    UndatedTask(1L, "1", text("Order a filter for the coffee machine", "Заказать фильтр для кофемашины"), "Inbox", true),
                    UndatedTask(2L, "2", text("Olive oil", "Оливковое масло"), groceries, false),
                    UndatedTask(2L, "3", text("Bread", "Хлеб"), groceries, false),
                ),
            ),
        )
    }

    @Test
    fun allDone() = shot("all_done") {
        Day(
            MyDayState.Content(
                nowMillis = now,
                today = emptyList(),
                doneToday = 6,
                tomorrow = listOf(
                    task("t1", text("Call the dentist", "Позвонить стоматологу"), at(9) + DAY, isInbox = true),
                    task("t2", text("Water the plants", "Полить цветы"), at(18) + DAY, recurring = true),
                ),
            ),
        )
    }

    @Test
    fun project() = shot("project") {
        Detail(
            rows = listOf(
                text("Orange juice", "Апельсиновый сок") to false,
                text("Olive oil", "Оливковое масло") to false,
                text("Eggs", "Яйца") to true,
            ),
        )
    }

    @Test
    fun projectEmpty() = shot("project_empty") { Detail(rows = emptyList()) }

    @Test
    fun emptyLists() = shot("empty_lists") {
        ProjectsScreen(state = ProjectsScreenState.Content(emptyList()), onIntent = {})
    }

    // ── harness ──────────────────────────────────────────────────────────────────────────────────

    private fun shot(name: String, content: @Composable () -> Unit) {
        // The happy cloud animates; a pinned clock keeps the frame reproducible.
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent { AppTheme(darkTheme = frame.dark, content = content) }
        composeTestRule.mainClock.advanceTimeBy(1_000)
        composeTestRule.onRoot().captureRoboImage("$OUTPUT/${name}_${frame.name.lowercase()}.png")
    }

    @Composable
    private fun Inbox(page: InboxPage) = InboxScreen(
        state = InboxScreenState.Content(pages = listOf(page), nowMillis = now),
        contentBottomPadding = 0.dp,
        onIntent = {},
        snackbarHostState = SnackbarHostState(),
        swallowRootBack = false,
        createDockOpen = false,
        onCreateDockDismiss = {},
        projectStart = startActions,
    )

    @Composable
    private fun Day(state: MyDayState) = CalendarScreen(
        todayState = TodayScreenState.Loading,
        calendarState = CalendarState.Empty,
        drawerState = null,
        onTodayReminderClick = { _, _ -> },
        onTodayRetry = {},
        onCalendarIntent = {},
        contentBottomPadding = 0.dp,
        captureEnabled = true,
        onAddTaskRowClick = {},
        myDay = state,
    )

    @Composable
    private fun Detail(rows: List<Pair<String, Boolean>>) {
        val template = rows.map { ChecklistItem(text = it.first) }
        val items = rows.zip(template).map { (row, item) ->
            ChecklistFillItem(text = row.first, checked = row.second, templateItemId = item.id)
        }
        ChecklistDetailContent(
            state = ChecklistDetailState.Content(
                checklist = Checklist(id = 1L, name = groceries, items = template),
                defaultFill = ChecklistFill(id = 1L, checklistId = 1L, name = groceries, items = items, isDefault = true),
                separateCompleted = true,
            ),
            onIntent = {},
            useInlineAddRow = true,
            onOpenChat = {},
            onMicClick = {},
            onCallClick = {},
            projectStart = startActions,
        )
    }

    private val groceries get() = text("Groceries", "Продукты")
    private val startActions = ProjectStartActions(onAskGisti = { _, _ -> }, onVoice = { _, _ -> })

    private fun text(en: String, ru: String) = if (frame.locale == "ru") ru else en

    private fun item(text: String) = ChecklistFillItem(text = text, checked = false)

    private fun page(tasks: List<InboxTask>) =
        InboxPage(checklistId = 1L, title = "Inbox", isInbox = true, tasks = tasks)

    private fun task(id: String, title: String?, dueAt: Long, isInbox: Boolean = false, recurring: Boolean = false) =
        MyDayTask(
            id = id,
            checklistId = if (isInbox) 1L else 3L,
            fillId = 1L,
            itemId = id.takeIf { title != null },
            title = title,
            checklistName = if (isInbox) "Inbox" else groceries,
            isInbox = isInbox,
            dueAt = dueAt,
            isRecurring = recurring,
        )

    private val now = at(16, 20)

    private fun at(hour: Int, minute: Int = 0): Long = LocalDateTime(2026, 12, 23, hour, minute)
        .toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds()

    private object NoopLogger : AppLogger {
        override fun debug(tag: String, message: String) = Unit
        override fun info(tag: String, message: String) = Unit
        override fun warning(tag: String, message: String) = Unit
        override fun error(tag: String, message: String, throwable: Throwable?) = Unit
    }

    private object NoopAnalytics : AnalyticsTracker {
        override fun setUserId(userId: String) = Unit
        override fun setUserProperties(properties: Map<String, Any>) = Unit
        override fun screenView(name: String) = Unit
        override fun event(name: String, params: Map<String, Any>) = Unit
    }

    companion object {
        /** A build directory: these frames are for eyes, not goldens. */
        private const val OUTPUT = "build/design-refresh-shots"
        private const val DAY = 24 * 60 * 60 * 1000L

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun frames(): List<Array<Any>> = Frame.entries.map { arrayOf(it) }
    }
}
