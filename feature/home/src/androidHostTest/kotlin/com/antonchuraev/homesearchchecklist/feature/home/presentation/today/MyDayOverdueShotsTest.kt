package com.antonchuraev.homesearchchecklist.feature.home.presentation.today

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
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
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/**
 * Old debts on "My day" do not push today's tasks off the screen; frames in `build/my-day-overdue`.
 *
 *   ./gradlew :feature:home:testAndroidHostTest --tests "*MyDayOverdueShotsTest*"
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MyDayOverdueShotsTest(private val fontScale: Float) {

    @get:Rule
    val rule = createEmptyComposeRule()
    private val defaultLocale = Locale.getDefault()

    @Before
    fun setUp() {
        Locale.setDefault(Locale.forLanguageTag("ru"))
        RuntimeEnvironment.setQualifiers("ru-w360dp-h808dp-port-notnight-xhdpi")
        RuntimeEnvironment.setFontScale(fontScale)
    }

    @After
    fun tearDown() {
        Locale.setDefault(defaultLocale)
        RuntimeEnvironment.setFontScale(1f)
    }

    @Test
    fun two() = show(overdue = 2) {
        rule.onNodeWithTag(FOLD).assertDoesNotExist()
        save("my_day_overdue_2")
    }

    /** The line would hide one task and take its place. */
    @Test
    fun four() = show(overdue = 4) {
        rule.onNodeWithTag(FOLD).assertDoesNotExist()
        save("my_day_overdue_4")
    }

    @Test
    fun thirty_foldAndOpenAgain() = show(overdue = 30) {
        rule.onNodeWithText("Показать ещё 27").assertIsDisplayed()
        save("my_day_overdue_30")

        rule.onNodeWithTag(FOLD).performClick()
        settle()
        scrollBy(6_000f)
        rule.onNodeWithText("Свернуть").assertIsDisplayed()
        save("my_day_overdue_30_open_end")

        rule.onNodeWithTag(FOLD).performClick()
        settle()
        scrollBy(-6_000f)
        rule.onNodeWithText("Показать ещё 27").assertIsDisplayed()
    }

    /** `performScrollToNode` waits for frames that a paused clock never gives. */
    private fun scrollBy(px: Float) {
        rule.onNode(hasScrollToNodeAction()).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, px) }
        settle()
    }

    private fun show(overdue: Int, check: () -> Unit) {
        rule.mainClock.autoAdvance = false
        val content = MyDayState.Content(nowMillis = at(27, 13), today = debts(overdue) + today)
        ActivityScenario.launch(ComponentActivity::class.java).onActivity { activity ->
            activity.setContent {
                AppTheme(darkTheme = false) {
                    MyDayBody(content, onIntent = {}, onAddTask = null, contentBottomPadding = 0.dp, dockReservePx = { 0 })
                }
            }
        }
        settle()
        check()
    }

    private fun settle() {
        rule.runOnIdle { Snapshot.sendApplyNotifications() }
        rule.mainClock.advanceTimeBy(1_500)
    }

    private fun save(name: String) = captureScreenRoboImage(
        "build/my-day-overdue/${name}_${(fontScale * 10).toInt()}.png",
        RoborazziOptions(taskType = RoborazziTaskType.Record),
    )

    private fun debts(count: Int) = List(count) {
        task("debt$it", DEBTS[it % DEBTS.size], LocalDateTime(2026, 12, 26, 10, 0).toMillis() - (count - it) * 20 * 3_600_000L)
    }

    private val today = listOf(
        task("a", "Позвонить стоматологу", at(27, 15)),
        task("b", "Забрать посылку", at(27, 17)),
        task("c", "Полить цветы", at(27, 20)),
    )

    private fun task(id: String, title: String, dueAt: Long) =
        MyDayTask(id = id, checklistId = 1L, fillId = 1L, itemId = id, title = title, checklistName = "Inbox", isInbox = true, dueAt = dueAt, isRecurring = false, priority = 0)

    private fun at(day: Int, hour: Int) = LocalDateTime(2026, 12, day, hour, 0).toMillis()

    private fun LocalDateTime.toMillis() = toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds()

    companion object {
        private const val FOLD = "my_day_overdue_fold"
        private val DEBTS = listOf("Продлить загранпаспорт", "Оплатить интернет и мобильную связь за декабрь", "Сдать показания счётчиков", "Записаться на техосмотр")

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun scales(): List<Array<Any>> = listOf(arrayOf(1f), arrayOf(1.3f))
    }
}
