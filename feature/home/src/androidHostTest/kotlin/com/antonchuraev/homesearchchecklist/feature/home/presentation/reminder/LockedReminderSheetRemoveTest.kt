package com.antonchuraev.homesearchchecklist.feature.home.presentation.reminder

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.reminder_remove
import aichecklists.core.designsystem.generated.resources.reminder_remove_repeat
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onRoot
import androidx.compose.material3.Surface
import com.github.takahirom.roborazzi.captureRoboImage
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode
import java.util.Locale
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.ReminderSheetCallbacks
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.ReminderSheetContent
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.ReminderSheetState
import org.jetbrains.compose.resources.stringResource
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/** The free limit closes the reminder editor, but what is already stored must stay removable. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LockedReminderSheetRemoveTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val calls = mutableListOf<String>()
    private var removeReminder = ""
    private var removeRepeat = ""

    private fun showLocked(currentReminder: Long?, currentRepeatRule: ReminderRepeatRule?, limit: Int = 5) {
        composeTestRule.setContent {
            removeReminder = stringResource(Res.string.reminder_remove)
            removeRepeat = stringResource(Res.string.reminder_remove_repeat)
            AppTheme(darkTheme = false) {
                Surface {
                ReminderSheetContent(
                    state = ReminderSheetState(
                        lockedAtLimit = limit,
                        currentReminder = currentReminder,
                        currentRepeatRule = currentRepeatRule,
                    ),
                    callbacks = callbacks(),
                )
                }
            }
        }
        composeTestRule.waitForIdle()
    }

    /** A series that has run out keeps its rule and has no next date. */
    @Test
    fun lockedWithOnlyARepeat_theRepeatCanBeRemoved() {
        showLocked(currentReminder = null, currentRepeatRule = ReminderRepeatRule(type = RepeatType.DAILY))

        composeTestRule.onNodeWithText(removeRepeat).performClick()

        assertEquals(listOf("repeat"), calls)
    }

    @Test
    fun lockedWithADate_theReminderIsRemovedAsBefore() {
        showLocked(currentReminder = 1_700_000_000_000L, currentRepeatRule = ReminderRepeatRule(type = RepeatType.DAILY))

        composeTestRule.onNodeWithText(removeRepeat).assertDoesNotExist()
        composeTestRule.onNodeWithText(removeReminder).performClick()

        assertEquals(listOf("reminder"), calls)
    }

    @Test
    fun lockedWithNothingStored_offersNothingToRemove() {
        showLocked(currentReminder = null, currentRepeatRule = null)

        composeTestRule.onNodeWithText(removeReminder).assertDoesNotExist()
        composeTestRule.onNodeWithText(removeRepeat).assertDoesNotExist()
    }

    /** After Premium ends a person may hold more than the limit: the sheet states the limit, not a count. */
    @Test
    @Config(qualifiers = "w360dp-h780dp-xhdpi")
    fun lockedSheet_statesTheLimit_andDoesNotClaimItAsTheCount() {
        showLocked(currentReminder = null, currentRepeatRule = null, limit = 7)

        composeTestRule.onNodeWithText("The free plan allows 7 active reminders", substring = true).assertExists()
        composeTestRule.onNodeWithText("You have 7", substring = true).assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w360dp-h780dp-xhdpi")
    fun shot_ru() = shot(fontScale = 1f)

    @Test
    @Config(qualifiers = "w360dp-h780dp-xhdpi")
    fun shot_ru_fs15() = shot(fontScale = 1.5f)

    private fun shot(fontScale: Float) {
        val previous = Locale.getDefault()
        Locale.setDefault(Locale("ru"))
        RuntimeEnvironment.setFontScale(fontScale)
        try {
            showLocked(currentReminder = 1_700_000_000_000L, currentRepeatRule = null)
            composeTestRule.onRoot().captureRoboImage("build/fix-texts-shots/reminder_limit_ru_$fontScale.png")
        } finally {
            Locale.setDefault(previous)
            RuntimeEnvironment.setFontScale(1f)
        }
    }

    private fun callbacks() = ReminderSheetCallbacks(
        onTabSelected = {},
        onPresetSelected = {},
        onCustomDateRequested = {},
        onRemoveReminder = { calls += "reminder" },
        onSmartPresetSelected = {},
        onRepeatIntervalChanged = {},
        onWeekDayToggled = {},
        onResetChecksToggled = {},
        onRepeatTimeChanged = { _, _ -> },
        onEndConditionClick = {},
        onEndConditionSelected = {},
        onDismissEndCondition = {},
        onSaveRepeat = {},
        onRemoveRepeat = { calls += "repeat" },
        onDismiss = {},
    )
}
