package com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet

import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsParams
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.AttachmentStoragePort
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.calendar.CalendarEventLauncher
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.afterRepeatPassed
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.ReminderTab
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.UserLimits
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Test
import java.lang.reflect.Proxy
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Dates set from the item sheet itself (tiles, "Pick a date", the "Remind me" switch), no reminder sheet open. */
class ItemSheetDueTest {

    private val later = System.currentTimeMillis() + 3_600_000L
    private val task = ChecklistFillItem(text = "Pay the rent", checked = false)
    private var fill = fillOf(task)
    private val rung = mutableListOf<Long>()
    private val rungRepeats = mutableListOf<Long>()
    private val events = mutableListOf<Pair<String, String>>()
    private var permission = true
    private var limits: UserLimits? = null
    private var activeReminders = 0

    private val sheet = ItemSheetController(
        scope = CoroutineScope(Dispatchers.Unconfined),
        repository = fake<ChecklistRepository> { name, args ->
            when (name) {
                "getChecklistById" -> Checklist(id = 1L, name = "Home", items = emptyList())
                "getFillById" -> fill
                // One of the places is a list's own repeat: only the sum reaches the limit.
                "countActiveReminders" -> activeReminders - 1
                "countActiveRepeatSchedules" -> 1
                "updateFill" -> { fill = args[0] as ChecklistFill; Unit }
                else -> error("ChecklistRepository.$name")
            }
        },
        reminderScheduler = fake<ChecklistReminderScheduler> { name, args ->
            when (name) {
                "hasNotificationPermission" -> permission
                "scheduleItemReminder" -> { rung += args[3] as Long; Unit }
                "scheduleItemRepeat" -> { rungRepeats += args[3] as Long; Unit }
                else -> Unit
            }
        },
        analytics = fake<AnalyticsTracker> { name, args ->
            if (name == "event") {
                @Suppress("UNCHECKED_CAST")
                events += args[0] as String to (args[1] as Map<String, Any>)[AnalyticsParams.SOURCE].toString()
            }
            Unit
        },
        logger = fake<AppLogger> { _, _ -> Unit },
        attachmentStorage = fake<AttachmentStoragePort> { name, _ -> error(name) },
        calendarEventLauncher = fake<CalendarEventLauncher> { name, _ -> error(name) },
        config = ItemSheetHostConfig(tag = "Test", analyticsSource = "test", permissionSource = "test", deletedEvent = null),
        userLimits = { limits },
        rows = { id -> fill.items.find { it.id == id }?.let { ItemSheetRow(checklistId = 1L, fillId = 11L, item = it) } },
        onMessage = { error("unexpected message $it") },
        onAttachmentLimit = { error("unexpected attachment limit $it") },
        onOpenAttachment = { _, _ -> },
        onUpgradeClick = {},
    )

    @Test
    fun aTileSetsTheDateWithItsAlarmAndTheSecondTapTakesItOff() {
        open(task)
        sheet.onAction(ItemSheetAction.ReminderPresetSelected(later))
        assertEquals(task.withReminderAt(later), stored)
        assertEquals(listOf(later), rung)

        sheet.onAction(ItemSheetAction.ReminderRemove)
        assertEquals(task, stored)
        assertEquals(
            listOf(AnalyticsEvents.Reminder.ITEM_SET to "test", AnalyticsEvents.Reminder.ITEM_REMOVED to "test"),
            events,
        )
    }

    @Test
    fun aTileKeepsTheTasksFullScreenAndItsMutedAlarm() {
        val muted = task.withReminderAt(later).withReminderFullScreen(true).withAlarmEnabled(false)
        open(muted)
        permission = false
        sheet.onAction(ItemSheetAction.ReminderPresetSelected(later + 60_000L))
        assertEquals(muted.withReminderAt(later + 60_000L), stored)
        assertEquals(emptyList(), rung)
        assertEquals(false, sheet.state.value.notificationPermissionOpen, "a date without an alarm needs no permission")
    }

    @Test
    fun withoutThePermissionTheDateIsKeptAndThePermissionIsAsked() {
        permission = false
        open(task)
        sheet.onAction(ItemSheetAction.ReminderPresetSelected(later))
        assertEquals(later, stored.reminderAt)
        assertTrue(sheet.state.value.notificationPermissionOpen)
    }

    /** Two served values, so that a number written in the code cannot pass. */
    @Test
    fun atTheServedLimitATileAndThePickerOpenTheLockedSheetInstead() {
        for (limit in listOf(5, 7)) {
            limits = UserLimits(
                maxChecklists = 5, maxFillsPerChecklist = 5, currentChecklistCount = 1, isPremium = false,
                maxRecurringReminders = limit,
            )
            for (action in listOf(ItemSheetAction.ReminderPresetSelected(later), ItemSheetAction.CustomDateRequested)) {
                activeReminders = limit
                open(task)
                sheet.onAction(action)
                assertEquals(limit, sheet.state.value.reminder?.lockedAtLimit)
                assertNull(sheet.state.value.customPicker)
                assertNull(stored.reminderAt)
            }
            activeReminders = limit - 1
            open(task)
            sheet.onAction(ItemSheetAction.CustomDateRequested)
            assertNotNull(sheet.state.value.customPicker)
        }
    }

    @Test
    fun theSwitchMutesTheDateAndRingsItAgain() {
        open(task.withReminderAt(later))
        sheet.setAlarmEnabled(false)
        assertEquals(task.withReminderAt(later).withAlarmEnabled(false), stored)
        assertEquals(emptyList(), rung)

        sheet.setAlarmEnabled(true)
        assertEquals(task.withReminderAt(later), stored)
        assertEquals(listOf(later), rung)
        assertEquals(listOf("test_alarm_off", "test_alarm_on"), events.map { it.second })
    }

    /** Off is "Remove repeat"; on again in the same sheet brings the same rule, time and full screen back. */
    @Test
    fun theSwitchOfASeriesTakesItOffAndPutsItBack() {
        val series = task.withReminderFullScreen(true)
            .withRepeatRule(ReminderRepeatRule(type = RepeatType.WEEKLY, interval = 1, weekDays = setOf(1, 4)), 20 * 60, later)
        open(series)
        sheet.setAlarmEnabled(false)
        assertNull(stored.repeatRule)
        assertNull(stored.repeatNextAt)
        assertEquals(series, sheet.state.value.pausedSeries)

        sheet.setAlarmEnabled(true)
        assertEquals(series.repeatRule, stored.repeatRule)
        assertEquals(20 * 60, stored.repeatTimeOfDayMinutes)
        assertNotNull(stored.repeatNextAt)
        assertEquals(true, stored.reminderFullScreen)
        assertNull(sheet.state.value.pausedSeries)

        sheet.setAlarmEnabled(false)
        sheet.open(series.id)
        assertNull(sheet.state.value.pausedSeries, "a sheet opened anew remembers nothing")
    }

    /** "Every month on the 1st" stays on the 1st: today is only the day the switch was touched. */
    @Test
    fun theSwitchDoesNotMoveTheDaysOfASeries() {
        val rules = mapOf(
            ReminderRepeatRule(type = RepeatType.MONTHLY) to 12,
            ReminderRepeatRule(type = RepeatType.YEARLY) to 200,
            ReminderRepeatRule(type = RepeatType.WEEKLY, interval = 2) to 9,
        )
        for ((rule, days) in rules) {
            val next = later + days * DAY
            val series = task.withReminderFullScreen(true).withRepeatRule(rule, 20 * 60, next).withReminderAt(later)
            open(series)
            rung.clear()
            rungRepeats.clear()
            sheet.setAlarmEnabled(false)
            sheet.setAlarmEnabled(true)
            assertEquals(series, stored, "$rule")
            assertEquals(listOf(next), rungRepeats, "$rule")
            assertEquals(listOf(later), rung, "$rule")
        }
    }

    @Test
    fun anOccurrenceThatPassedMeanwhileGivesWayToTheNextOneOfTheRule() {
        val series = task.withRepeatRule(ReminderRepeatRule(type = RepeatType.MONTHLY), 20 * 60, later - 3 * DAY)
        open(series)
        sheet.setAlarmEnabled(false)
        sheet.setAlarmEnabled(true)
        val next = series.afterRepeatPassed(System.currentTimeMillis(), isFolder = false)
        assertEquals(next, stored)
        assertEquals(listOf(next.repeatNextAt), rungRepeats)
    }

    @Test
    fun theRepeatRowOpensTheReminderSheetOnRepeat() {
        open(task)
        sheet.onAction(ItemSheetAction.ReminderTabSelected(ReminderTab.REPEAT))
        assertEquals(ReminderTab.REPEAT, sheet.state.value.reminder?.tab)
        assertNotNull(sheet.state.value.reminder?.pendingRepeatConfig, "Save needs a rule to store")
    }

    // ── A repeat out of the task's own date ──

    private fun moment(daysAhead: Long, hour: Int, minute: Int): Long =
        LocalDate.now().plusDays(daysAhead).atTime(hour, minute).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun repeatConfig() = assertNotNull(sheet.state.value.reminder?.pendingRepeatConfig)

    @Test
    fun aRepeatStartsOnTheTasksDateAndTime() {
        val own = moment(40, 17, 36)
        for (type in RepeatType.entries) {
            open(task.withReminderAt(own))
            rungRepeats.clear()
            sheet.onAction(ItemSheetAction.ReminderTabSelected(ReminderTab.REPEAT))
            sheet.onAction(ItemSheetAction.SmartPresetSelected(repeatConfig().copy(type = type)))
            sheet.onAction(ItemSheetAction.RepeatSave)

            assertEquals(task.withRepeatRule(ReminderRepeatRule(type), 17 * 60 + 36, own), stored, "$type")
            assertEquals(listOf(own), rungRepeats, "$type")
        }
    }

    /** The other way in: the reminder sheet opened on "Once", then its Repeat tab. */
    @Test
    fun anotherTimeChosenInTheSheetKeepsTheTasksDate() {
        open(task.withReminderAt(moment(40, 17, 36)))
        sheet.onAction(ItemSheetAction.ReminderClick)
        sheet.onAction(ItemSheetAction.ReminderTabSelected(ReminderTab.REPEAT))
        sheet.onAction(ItemSheetAction.SmartPresetSelected(repeatConfig().copy(type = RepeatType.MONTHLY)))
        sheet.onAction(ItemSheetAction.RepeatTimeChanged(8, 5))
        sheet.onAction(ItemSheetAction.RepeatSave)

        assertEquals(moment(40, 8, 5), stored.repeatNextAt)
    }

    @Test
    fun aStoredSeriesOpenedAndSavedStaysWhereItWas() {
        val series = task.withRepeatRule(ReminderRepeatRule(RepeatType.MONTHLY), 20 * 60, moment(12, 20, 0))
        open(series)
        sheet.onAction(ItemSheetAction.ReminderTabSelected(ReminderTab.REPEAT))
        assertEquals(series, stored)

        sheet.onAction(ItemSheetAction.RepeatSave)
        assertEquals(series, stored)
    }

    private companion object {
        const val DAY = 86_400_000L
    }

    private val stored get() = fill.items.single()

    private fun open(item: ChecklistFillItem) {
        fill = fillOf(item)
        sheet.open(item.id)
    }

    private fun fillOf(item: ChecklistFillItem) =
        ChecklistFill(id = 11L, checklistId = 1L, name = "", items = listOf(item), isDefault = true)

    private inline fun <reified T : Any> fake(crossinline answer: (String, Array<Any?>) -> Any?): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, args -> answer(method.name, args ?: emptyArray()) } as T
}
