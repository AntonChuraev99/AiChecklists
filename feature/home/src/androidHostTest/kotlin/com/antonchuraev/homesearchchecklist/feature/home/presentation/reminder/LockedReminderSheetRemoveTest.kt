package com.antonchuraev.homesearchchecklist.feature.home.presentation.reminder

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.reminder_remove
import aichecklists.core.designsystem.generated.resources.reminder_remove_repeat
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
class LockedReminderSheetRemoveTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val calls = mutableListOf<String>()
    private var removeReminder = ""
    private var removeRepeat = ""

    private fun showLocked(currentReminder: Long?, currentRepeatRule: ReminderRepeatRule?) {
        composeTestRule.setContent {
            removeReminder = stringResource(Res.string.reminder_remove)
            removeRepeat = stringResource(Res.string.reminder_remove_repeat)
            AppTheme(darkTheme = false) {
                ReminderSheetContent(
                    state = ReminderSheetState(
                        lockedAtLimit = 5,
                        currentReminder = currentReminder,
                        currentRepeatRule = currentRepeatRule,
                    ),
                    callbacks = callbacks(),
                )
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

    private fun callbacks() = ReminderSheetCallbacks(
        onTabSelected = {},
        onPresetSelected = {},
        onCustomDateRequested = {},
        onRemoveReminder = { calls += "reminder" },
        onRepeatTypeSelected = {},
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
