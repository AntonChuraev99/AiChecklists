package com.antonchuraev.homesearchchecklist.feature.home.presentation

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.AttachmentOpener
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import com.antonchuraev.homesearchchecklist.feature.home.presentation.components.ProjectStartActions
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.ChecklistDetailContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.ChecklistDetailState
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
 * The lighter project screen: open rows on one card, done ones on their own, the plate without tabs.
 *
 *   ./gradlew :feature:home:testAndroidHostTest --tests "*LighterProjectShotsTest*"
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LighterProjectShotsTest(private val frame: Frame) {

    enum class Frame(val qualifiers: String, val locale: String, val dark: Boolean = false, val fontScale: Float = 1f) {
        W360_LIGHT("w360dp-h780dp-port-xhdpi", "en"),
        W360_RU("w360dp-h780dp-port-xhdpi", "ru"),
        W360_DARK("w360dp-h780dp-port-night-xhdpi", "en", dark = true),
        W320_RU_13("w320dp-h640dp-port-xhdpi", "ru", fontScale = 1.3f),
        W320_RU_20("w320dp-h568dp-port-xhdpi", "ru", fontScale = 2f),
        W412_HI("w412dp-h892dp-port-xhdpi", "hi"),
        W800_LIGHT("w800dp-h1100dp-port-xhdpi", "en"),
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
    fun dated() = shot("project_dated") { Detail(datedProject()) }

    /** The mark, a reminder of the project itself, and everything the header can hold. */
    @Test
    fun marked() = shot("project_marked") {
        val state = datedProject()
        Detail(
            state.copy(
                checklist = state.checklist.copy(
                    colorIndex = 5,
                    emoji = "\uD83E\uDDF3",
                    reminderAt = System.currentTimeMillis() + 24 * HOUR,
                ),
            ),
        )
    }

    /** Nothing is left: the done rows are open. */
    @Test
    fun allDone() = shot("project_all_done") {
        Detail(project(text("Groceries", "Продукты"), listOf(text("Oat milk", "Овсяное молоко") to true, text("Candles", "Свечи") to true)))
    }

    @Test
    fun single() = shot("project_one") { Detail(project(text("Groceries", "Продукты"), listOf(text("Oat milk", "Овсяное молоко") to false))) }

    @Test
    fun empty() = shot("project_empty") { Detail(project(text("Groceries", "Продукты"), emptyList())) }

    /** More rows than fit: the last one ends above the plate. */
    @Test
    fun thirty() {
        val last = text("Task 30", "Дело 30")
        shot("project_thirty") { Detail(project(text("Move", "Переезд"), (1..30).map { text("Task $it", "Дело $it") to false })) }
        composeTestRule.mainClock.autoAdvance = true
        composeTestRule.onAllNodes(hasScrollToIndexAction()).onLast().performScrollToNode(hasText(last))
        composeTestRule.waitForIdle()
        save("project_thirty_end")
        val bottom = composeTestRule.onNodeWithText(last).fetchSemanticsNode().boundsInRoot.bottom
        val add = composeTestRule.onNodeWithTag("plate_add_task").fetchSemanticsNode().boundsInRoot.top
        assertTrue("the last task ends at $bottom, \"Add task\" starts at $add", bottom <= add)
    }

    // ── harness ──────────────────────────────────────────────────────────────────────────────────

    private fun shot(name: String, content: @Composable () -> Unit) {
        // Clouds animate; a pinned clock keeps the frame reproducible.
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent { AppTheme(darkTheme = frame.dark, content = content) }
        composeTestRule.mainClock.advanceTimeBy(1_000)
        save(name)
    }

    private fun save(name: String) = composeTestRule.onAllNodes(isRoot()).onLast().captureRoboImage(
        "$OUTPUT/${name}_${frame.name.lowercase()}.png",
        roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
    )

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

    /** Dates are relative to the real clock: the screen reads it itself. */
    private fun datedProject(): ChecklistDetailState.Content {
        val now = System.currentTimeMillis()
        val state = project(
            text("Trip to Kazan", "Поездка в Казань"),
            listOf(
                text("Book the hotel", "Забронировать отель") to false,
                text(
                    "Buy train tickets there and back while the cheap ones are still on sale",
                    "Купить билеты на поезд туда и обратно, пока в продаже есть дешёвые",
                ) to false,
                text("Pack the charger", "Положить зарядку") to false,
                text("Water the plants", "Полить цветы") to false,
                text("Print the insurance", "Распечатать страховку") to false,
                text("Coffee beans", "Кофе в зёрнах") to true,
                text("Napkins", "Салфетки") to true,
            ),
        )
        val fill = checkNotNull(state.defaultFill)
        val items = fill.items.mapIndexed { i, item ->
            when (i) {
                0 -> item.withReminderAt(now - 24 * HOUR)
                1 -> item.withReminderAt(now + 48 * HOUR)
                3 -> item.withRepeatRule(ReminderRepeatRule(RepeatType.DAILY), 0, now + 24 * HOUR)
                4 -> item.withReminderAt(now + 24 * HOUR).withAlarmEnabled(false).withPriority(1)
                else -> item
            }
        }
        return state.copy(defaultFill = fill.copy(items = items))
    }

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
        private const val HOUR = 3_600_000L

        /** A build directory: these frames are for eyes, not goldens. */
        private const val OUTPUT = "build/lighter-screens"

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun frames(): List<Array<Any>> = Frame.entries.map { arrayOf(it) }
    }
}
