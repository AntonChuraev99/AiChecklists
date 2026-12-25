package com.antonchuraev.homesearchchecklist.feature.home.presentation

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onLast
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.AttachmentOpener
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistItem
import com.antonchuraev.homesearchchecklist.feature.home.presentation.components.ProjectStartActions
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.ChecklistDetailContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.ChecklistDetailState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.projects.ProjectRow
import com.antonchuraev.homesearchchecklist.feature.home.presentation.projects.ProjectsScreen
import com.antonchuraev.homesearchchecklist.feature.home.presentation.projects.ProjectsScreenState
import com.github.takahirom.roborazzi.captureRoboImage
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
 * Design refresh, wave 2: the Projects tab and the project screen on the window / theme / language
 * matrix, through the real screens on fake state.
 *
 *   ./gradlew :feature:home:recordRoborazziAndroidHostTest --tests "<this class>"
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ProjectDesignShotsTest(private val frame: HomeDesignRefreshShotsTest.Frame) {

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
    fun lists() = shot("lists") {
        ProjectsScreen(
            state = ProjectsScreenState.Content(
                listOf(
                    row(1, text("Groceries", "Продукты"), open = 5, total = 7, next = text("Oat milk", "Овсяное молоко"), color = 0, emoji = "\uD83D\uDED2"),
                    row(2, text("Work", "Работа"), open = 2, total = 2, next = text("Reply to Marta", "Ответить Марте"), color = 3, reminders = 1),
                    row(3, text("Apartment renovation and moving", "Ремонт квартиры и переезд"), open = 12, total = 40, next = text("Call the plumber about the kitchen sink", "Позвонить сантехнику насчёт кухонной раковины")),
                    row(4, text("Packed bags", "Собранные сумки"), open = 0, total = 4),
                    row(5, text("Ideas", "Идеи"), open = 0, total = 0),
                ),
            ),
            onIntent = {},
        )
    }

    @Test
    fun open() = shot("open") { Detail(groceries()) }

    @Test
    fun openWithMark() = shot("open_mark") {
        val state = groceries()
        Detail(state.copy(checklist = state.checklist.copy(colorIndex = 0, emoji = "\uD83D\uDED2", reminderAt = 1L)))
    }

    /** More rows than fit: the last one ends above the plate. */
    @Test
    fun openLong() = shot("open_long") {
        Detail(project(text("Apartment renovation and moving", "Ремонт квартиры и переезд"), (1..25).map { text("Task $it", "Задача $it") to (it > 20) }))
    }

    @Test
    fun openEmpty() = shot("open_empty") { Detail(project(text("Groceries", "Продукты"), emptyList())) }

    @Test
    fun openDock() = shot("open_dock") { Detail(groceries().copy(itemCreateMode = true)) }

    @Test
    fun openMenu() = shot("open_menu") { Detail(groceries().copy(showOverflowSheet = true)) }

    // ── harness ──────────────────────────────────────────────────────────────────────────────────

    private fun shot(name: String, content: @Composable () -> Unit) {
        // Clouds animate; a pinned clock keeps the frame reproducible.
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent { AppTheme(darkTheme = frame.dark, content = content) }
        composeTestRule.mainClock.advanceTimeBy(1_000)
        // The last root is the sheet when one is open.
        composeTestRule.onAllNodes(isRoot()).onLast().captureRoboImage("$OUTPUT/${name}_${frame.name.lowercase()}.png")
    }

    @Composable
    private fun Detail(state: ChecklistDetailState.Content) = ChecklistDetailContent(
        state = state,
        onIntent = {},
        useInlineAddRow = true,
        onOpenChat = {},
        onMicClick = {},
        onCallClick = {},
        projectStart = ProjectStartActions(onAskGisti = { _, _ -> }, onVoice = { _, _ -> }),
        onAskGisti = {},
    )

    private fun groceries() = project(
        text("Groceries", "Продукты"),
        listOf(
            text("Oat milk", "Овсяное молоко") to false,
            text("Candles", "Свечи") to false,
            text("Paper plates", "Бумажные тарелки") to false,
            text("Tomatoes", "Помидоры") to false,
            text("Ice cream", "Мороженое") to false,
            text("Coffee beans", "Кофе в зёрнах") to true,
            text("Napkins", "Салфетки") to true,
        ),
    )

    private fun project(name: String, rows: List<Pair<String, Boolean>>): ChecklistDetailState.Content {
        val template = rows.map { ChecklistItem(text = it.first) }
        val items = rows.zip(template).map { (row, item) ->
            ChecklistFillItem(text = row.first, checked = row.second, templateItemId = item.id)
        }
        return ChecklistDetailState.Content(
            checklist = Checklist(id = 1L, name = name, items = template),
            defaultFill = ChecklistFill(id = 1L, checklistId = 1L, name = name, items = items, isDefault = true),
            separateCompleted = true,
        )
    }

    private fun text(en: String, ru: String) = if (frame.locale == "ru") ru else en

    private fun row(id: Long, title: String, open: Int, total: Int, next: String? = null, color: Int? = null, emoji: String? = null, reminders: Int = 0) =
        ProjectRow(
            checklistId = id,
            title = title,
            openCount = open,
            totalCount = total,
            reminderCount = reminders,
            isComplete = total > 0 && open == 0,
            isEmpty = total == 0,
            nextTitle = next,
            colorIndex = color,
            emoji = emoji,
        )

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

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun frames(): List<Array<Any>> = HomeDesignRefreshShotsTest.Frame.entries.map { arrayOf(it) }
    }
}
