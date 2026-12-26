package com.antonchuraev.homesearchchecklist.feature.home.presentation.today

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.TodayReminderInfo
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale
import kotlin.test.assertEquals

/**
 * "Leave the rest for tomorrow?": the choice of a task is one menu, and everything the three buttons of the
 * old rows did is in it. Report shots go to `build/design-refresh-shots`.
 *
 * Run: ./gradlew :feature:home:testAndroidHostTest --tests "*WrapUpScreenTest*"
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-port-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WrapUpScreenTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val defaultLocale = Locale.getDefault()
    private val intents = mutableListOf<EveningIntent>()
    private var state by mutableStateOf(WrapUpState(listOf(task("a", "Call the plumber about the kitchen tap"), task("b", "Pick up the cake"))))

    @After
    fun tearDown() {
        Locale.setDefault(defaultLocale)
        RuntimeEnvironment.setFontScale(1f)
    }

    @Test
    fun aTaskGoesWhereItsMenuSays() {
        show()
        EveningChoice.entries.forEach { choice ->
            compose.onNodeWithText("Pick up the cake").performClick()
            compose.onNodeWithTag(wrapUpChoiceTag(EveningChoice.Tomorrow)).assertIsSelected()
            if (choice == EveningChoice.Drop) shot("wrap_up_menu_w360_light")
            compose.onNodeWithTag(wrapUpChoiceTag(choice)).performClick()
            compose.onNodeWithTag(wrapUpChoiceTag(choice)).assertDoesNotExist()
        }
        assertEquals(EveningChoice.entries.map { EveningIntent.Choose("b", it) }, intents.toList<Any>())
    }

    @Test
    fun theButtonFinishesAndTheCrossLeaves() {
        show()
        compose.onNodeWithTag(WrapUpDoneTag).performClick()
        compose.onNodeWithTag(WrapUpCloseTag).performClick()
        assertEquals(listOf<EveningIntent>(EveningIntent.Finish, EveningIntent.CloseWrapUp), intents)
    }

    @Test
    fun nothingChangesWhileSaving() {
        show()
        compose.onNodeWithText("Pick up the cake").assertIsEnabled()
        state = state.copy(saving = true)
        compose.onNodeWithText("Pick up the cake").assertIsNotEnabled()
        compose.onNodeWithTag(WrapUpCloseTag).assertIsNotEnabled()
        compose.onNodeWithTag(WrapUpDoneTag).performClick()
        assertEquals(emptyList(), intents)
    }

    @Test
    fun largeLetters() {
        RuntimeEnvironment.setQualifiers("w320dp-h640dp-port-xhdpi")
        RuntimeEnvironment.setFontScale(2f)
        state = state.copy(failed = true)
        show()
        shot("wrap_up_w320_20")
    }

    @Test
    fun russian() {
        Locale.setDefault(Locale.forLanguageTag("ru-RU"))
        state = WrapUpState(listOf(task("a", "Позвонить сантехнику"), task("b", "Забрать торт", EveningChoice.Someday), task("c", "Отправить счёт", EveningChoice.Drop)))
        show()
        shot("wrap_up_w360_ru")
    }

    private fun show() {
        compose.setContent {
            AppTheme(darkTheme = false) {
                Surface(color = MaterialTheme.colorScheme.background) { WrapUpContent(state, onIntent = { intents += it }) }
            }
        }
        compose.waitForIdle()
    }

    @OptIn(ExperimentalRoborazziApi::class)
    private fun shot(name: String) =
        captureScreenRoboImage("build/design-refresh-shots/$name.png", RoborazziOptions(taskType = RoborazziTaskType.Record))

    private fun task(id: String, text: String, choice: EveningChoice = EveningChoice.Tomorrow) = EveningTask(
        TodayReminderInfo.ItemLevel(
            checklistId = 1L, checklistName = "Home", fillId = 1L, itemId = id, itemText = text, reminderAt = 0L, isRecurring = false,
        ),
        choice,
    )
}
