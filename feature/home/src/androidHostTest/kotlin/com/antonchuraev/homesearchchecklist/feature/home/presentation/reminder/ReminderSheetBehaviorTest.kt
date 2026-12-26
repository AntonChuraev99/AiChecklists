package com.antonchuraev.homesearchchecklist.feature.home.presentation.reminder

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatEndCondition
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.PendingRepeatConfig
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.ReminderSheetCallbacks
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.ReminderSheetContent
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.ReminderSheetState
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.ReminderTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDateTime
import java.time.ZoneId

/** The sheet over a host that answers the way every real one does: it keeps one pending config. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-w360dp-h780dp-xhdpi")
class ReminderSheetBehaviorTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private var state by mutableStateOf(ReminderSheetState())
    private val savedAt = mutableListOf<Long>()
    private var savedConfig: PendingRepeatConfig? = null

    private val now = at(25, 14, 20)

    private fun at(day: Int, hour: Int, minute: Int = 0): Long =
        LocalDateTime.of(2026, 12, day, hour, minute).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun edit(change: (PendingRepeatConfig) -> PendingRepeatConfig) {
        state = state.copy(pendingRepeatConfig = change(state.pendingRepeatConfig ?: PendingRepeatConfig()))
    }

    private fun open(initial: ReminderSheetState) {
        state = initial
        composeRule.setContent {
            AppTheme(darkTheme = false) {
                ReminderSheetContent(state = state, callbacks = host, nowMillis = now)
            }
        }
        composeRule.waitForIdle()
    }

    private val host = ReminderSheetCallbacks(
        onTabSelected = { state = state.copy(activeTab = it) },
        onPresetSelected = { savedAt += it },
        onCustomDateRequested = {},
        onRemoveReminder = {},
        onRepeatTypeSelected = { type -> edit { it.copy(type = type, interval = 1, weekDays = emptySet(), isCustom = false) } },
        onSmartPresetSelected = { config -> edit { config } },
        onRepeatIntervalChanged = { n -> edit { it.copy(interval = n.coerceIn(1, 99), isCustom = true) } },
        onWeekDayToggled = { day ->
            edit { it.copy(weekDays = if (day in it.weekDays) it.weekDays - day else it.weekDays + day, isCustom = true) }
        },
        onResetChecksToggled = { on -> edit { it.copy(resetChecks = on) } },
        onRepeatTimeChanged = { h, m -> edit { it.copy(timeHour = h, timeMinute = m) } },
        onEndConditionClick = { state = state.copy(showEndConditionPicker = true) },
        onEndConditionSelected = { end ->
            edit { it.copy(endCondition = end) }
            state = state.copy(showEndConditionPicker = false)
        },
        onDismissEndCondition = { state = state.copy(showEndConditionPicker = false) },
        onSaveRepeat = { savedConfig = state.pendingRepeatConfig },
        onRemoveRepeat = {},
        onDismiss = {},
    )

    private fun tap(tag: String) {
        composeRule.onNodeWithTag(tag).performScrollTo().performClick()
        composeRule.waitForIdle()
    }

    private fun save() = composeRule.onNodeWithTag("reminder_sheet_save").performClick()

    @Test
    fun aTapSavesTheTimeOnTheRow() {
        open(ReminderSheetState())

        composeRule.onNodeWithTag("reminder_sheet_once_inonehour").assertTextContains("15:20")
        tap("reminder_sheet_once_inonehour")
        tap("reminder_sheet_once_tonight")

        assertEquals(listOf(at(25, 15, 20), at(25, 18)), savedAt)
    }

    /** A list's task sheet opens Repeat without a config when there is no series; Save used to do nothing. */
    @Test
    fun untouchedEveryDay_canBeSaved() {
        open(ReminderSheetState())
        state = state.copy(activeTab = ReminderTab.REPEAT)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("reminder_sheet_repeat_daily").assertIsSelected()
        save()

        assertEquals(PendingRepeatConfig(), savedConfig)
    }

    /** The host reads the stored rule a moment later: the sheet must not put "Every day" in its place. */
    @Test
    fun aStoredRule_isLeftForTheHostToSeed() {
        open(ReminderSheetState(activeTab = ReminderTab.REPEAT, currentRepeatRule = ReminderRepeatRule(type = RepeatType.MONTHLY)))

        assertNull(state.pendingRepeatConfig)
    }

    @Test
    fun saveIsPinned_andOffOnlyForWeeksWithoutADay() {
        open(ReminderSheetState(activeTab = ReminderTab.REPEAT, pendingRepeatConfig = PendingRepeatConfig()))
        composeRule.onNodeWithTag("reminder_sheet_save").assertIsDisplayed().assertIsEnabled()

        tap("reminder_sheet_repeat_other")
        tap("reminder_sheet_unit_weekly")
        // Friday, today, is chosen for the user.
        assertEquals(setOf(5), state.pendingRepeatConfig?.weekDays)
        composeRule.onNodeWithTag("reminder_sheet_save").assertIsDisplayed().assertIsEnabled()

        tap("reminder_sheet_day_5")
        composeRule.onNodeWithTag("reminder_sheet_save").assertIsNotEnabled()
    }

    /** "Every 1 week, no days" is what "Every week" stands for, but the user is still editing "Other". */
    @Test
    fun otherStaysOpen_whileItsNumbersSpellAnotherRow() {
        open(
            ReminderSheetState(
                activeTab = ReminderTab.REPEAT,
                pendingRepeatConfig = PendingRepeatConfig(type = RepeatType.MONTHLY, interval = 2, isCustom = true),
            ),
        )

        tap("reminder_sheet_interval_less")

        assertEquals(1, state.pendingRepeatConfig?.interval)
        composeRule.onNodeWithTag("reminder_sheet_repeat_other").assertIsSelected()
        composeRule.onNodeWithTag("reminder_sheet_interval").assertExists()
    }

    @Test
    fun theNumberTakesTheKeyboard() {
        open(
            ReminderSheetState(
                activeTab = ReminderTab.REPEAT,
                pendingRepeatConfig = PendingRepeatConfig(interval = 2, isCustom = true),
            ),
        )

        composeRule.onNodeWithTag("reminder_sheet_interval").performScrollTo().performTextClearance()
        composeRule.onNodeWithTag("reminder_sheet_interval").performTextInput("12")
        composeRule.waitForIdle()

        assertEquals(12, state.pendingRepeatConfig?.interval)
    }

    @Test
    fun moreAndBack_keepsEverything() {
        open(
            ReminderSheetState(
                activeTab = ReminderTab.REPEAT,
                pendingRepeatConfig = PendingRepeatConfig(type = RepeatType.WEEKLY, interval = 2, weekDays = setOf(1), isCustom = true),
            ),
        )

        tap("reminder_sheet_more")
        tap("reminder_sheet_reset")
        tap("reminder_sheet_ends_count")
        composeRule.onNodeWithTag("reminder_sheet_ends_count_field").performTextClearance()
        composeRule.onNodeWithTag("reminder_sheet_ends_count_field").performTextInput("4")
        composeRule.onNodeWithTag("reminder_sheet_ends_count_done").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reminder_sheet_ends_count").assertIsSelected()
        // The system Back does what the arrow does: the sheet stays.
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reminder_sheet_repeat_other").assertIsSelected()
        // A preset after that keeps the end and the reset too.
        tap("reminder_sheet_repeat_weekdays")
        save()

        assertEquals(
            PendingRepeatConfig(
                type = RepeatType.WEEKLY,
                weekDays = setOf(1, 2, 3, 4, 5),
                resetChecks = true,
                endCondition = RepeatEndCondition.AfterCount(4),
            ),
            savedConfig,
        )
    }

    @Test
    fun calendarRow_isThereOnlyWhenItDoesSomething() {
        open(ReminderSheetState())

        composeRule.onNodeWithTag("reminder_sheet_calendar").assertDoesNotExist()
    }
}
