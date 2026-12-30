package com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet

import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.AttachmentStoragePort
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.calendar.CalendarEventLauncher
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Attachment
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.ReminderTab
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.UserLimits
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.lang.reflect.Proxy
import kotlin.test.assertEquals

/** The sheet of the Inbox and the desk; the list screen has its own (`ChecklistDetailItemReminderTest`). */
@OptIn(ExperimentalCoroutinesApi::class)
class ItemSheetReminderTest {

    private val task = ChecklistFillItem(text = "Pay the rent", checked = false)
    private var fill = ChecklistFill(id = 11L, checklistId = 1L, name = "", items = listOf(task.withChecked(true, 1_000L)), isDefault = true)
    private val messages = mutableListOf<Any>()
    private var limits: UserLimits? = null
    private var activeReminders = 0
    private var repeatingLists = 0
    private var permitted = true
    private var exactAsks = 0
    private val attachmentLimits = mutableListOf<Int>()

    private val repository = fake<ChecklistRepository> { name, args ->
        when (name) {
            "getChecklistById" -> Checklist(id = 1L, name = "Home", items = emptyList())
            "getFillById" -> fill
            "countActiveReminders" -> activeReminders
            "countActiveRepeatSchedules" -> repeatingLists
            "updateFill" -> { fill = args[0] as ChecklistFill; Unit }
            "updateChecklistTemplate" -> Unit
            else -> error("ChecklistRepository.$name")
        }
    }
    private val scheduler = fake<ChecklistReminderScheduler> { name, _ -> if (name == "hasNotificationPermission") permitted else Unit }
    private val analytics = fake<AnalyticsTracker> { _, _ -> Unit }
    private val logger = fake<AppLogger> { _, _ -> Unit }

    private val sheet = ItemSheetController(
        scope = CoroutineScope(Dispatchers.Unconfined),
        repository = repository,
        reminderScheduler = scheduler,
        analytics = analytics,
        logger = logger,
        attachmentStorage = fake<AttachmentStoragePort> { name, _ -> error(name) },
        calendarEventLauncher = fake<CalendarEventLauncher> { name, _ -> error(name) },
        config = ItemSheetHostConfig(tag = "Test", analyticsSource = "test", permissionSource = "test", deletedEvent = null),
        userLimits = { limits },
        rows = { id -> fill.items.find { it.id == id }?.let { ItemSheetRow(checklistId = 1L, fillId = 11L, item = it) } },
        onMessage = { messages += it },
        onAttachmentLimit = { attachmentLimits += it },
        onOpenAttachment = { _, _ -> },
        onUpgradeClick = {},
        exactAlarm = { exactAsks++ },
    )

    /** A done task never rings, so asking to be reminded of it means it is not done. */
    @Test
    fun aReminderSetOnADoneTaskReopensIt() {
        val at = System.currentTimeMillis() + 3_600_000L
        sheet.open(task.id)
        sheet.onAction(ItemSheetAction.ReminderPresetSelected(at))
        assertEquals(emptyList(), messages)
        assertEquals(listOf(task.withReminderAt(at)), fill.items)
    }

    /** Two served values, so that a number written in the code cannot pass. */
    @Test
    fun aNewReminderIsLockedOnlyAtTheServedLimit() {
        for (limit in listOf(5, 7)) {
            limits = freeLimits(limit)
            for (active in 0..limit) {
                activeReminders = active
                sheet.open(task.id)
                sheet.onAction(ItemSheetAction.ReminderClick)
                assertEquals(limit.takeIf { active == limit }, sheet.state.value.reminder?.lockedAtLimit, "limit $limit, active $active")
                assertEquals(active == limit, sheet.state.value.reminder?.locked, "limit $limit, active $active")
            }
        }
    }

    @Test
    fun theRepeatOfAListTakesAPlaceToo() {
        activeReminders = 3
        repeatingLists = 2
        for (limit in listOf(5, 6)) {
            limits = freeLimits(limit)
            sheet.open(task.id)
            sheet.onAction(ItemSheetAction.ReminderClick)
            assertEquals(limit == 5, sheet.state.value.reminder?.locked, "limit $limit")
        }
    }

    /** Over the limit already: what is set can still be moved and removed, in a fill that is not the default one as well. */
    @Test
    fun aReminderInAnAdditionalFillCanBeChangedOverTheLimit() {
        val at = System.currentTimeMillis() + 3_600_000L
        fill = fill.copy(name = "June", isDefault = false, items = listOf(task.withReminderAt(at)))
        limits = freeLimits(5)
        activeReminders = 7
        sheet.open(task.id)
        sheet.onAction(ItemSheetAction.ReminderClick)
        assertEquals(false, sheet.state.value.reminder?.locked)

        sheet.onAction(ItemSheetAction.ReminderPresetSelected(at + 1_000L))
        assertEquals(at + 1_000L, fill.items.single().reminderAt)

        sheet.onAction(ItemSheetAction.ReminderClick)
        sheet.onAction(ItemSheetAction.ReminderRemove)
        assertEquals(null, fill.items.single().reminderAt)
        assertEquals(emptyList(), messages)
    }

    private fun asksAfter(vararg steps: () -> Unit): List<Int> = steps.map { step ->
        exactAsks = 0
        step()
        exactAsks
    }

    /** Wherever on the sheet a time that rings is stored, exact time is asked about once, and never before it is stored. */
    @Test
    fun everyStoredTimeAsksForExactTime() {
        val at = System.currentTimeMillis() + 3_600_000L
        sheet.open(task.id)
        assertEquals(
            listOf(1, 0, 1, 0, 1, 0, 1, 0, 1, 0),
            asksAfter(
                { sheet.onAction(ItemSheetAction.ReminderPresetSelected(at)) },
                { sheet.onAction(ItemSheetAction.ReminderClick) },
                { sheet.onAction(ItemSheetAction.ReminderPresetSelected(at + 1L)) },
                { sheet.setAlarmEnabled(false) },
                { sheet.setAlarmEnabled(true) },
                { sheet.onAction(ItemSheetAction.ReminderTabSelected(ReminderTab.REPEAT)) },
                { sheet.onAction(ItemSheetAction.RepeatSave) },
                { sheet.setAlarmEnabled(false) },
                { sheet.setAlarmEnabled(true) },
                { sheet.onAction(ItemSheetAction.ReminderRemove) },
            ),
        )
        assertEquals(emptyList(), messages)
    }

    @Test
    fun notificationsAreAskedAboutFirst() {
        val at = System.currentTimeMillis() + 3_600_000L
        permitted = false
        sheet.open(task.id)
        sheet.onAction(ItemSheetAction.ReminderPresetSelected(at))
        assertEquals(true, sheet.state.value.notificationPermissionOpen)
        assertEquals(0, exactAsks)
        permitted = true
        sheet.onAction(ItemSheetAction.NotificationPermissionResult(granted = true, permanentlyDenied = false))
        assertEquals(1, exactAsks)

        // From the reminder sheet the permission comes before the time: nothing is stored yet.
        permitted = false
        sheet.onAction(ItemSheetAction.ReminderClick)
        permitted = true
        sheet.onAction(ItemSheetAction.NotificationPermissionResult(granted = true, permanentlyDenied = false))
        assertEquals(1, exactAsks)
        sheet.onAction(ItemSheetAction.ReminderPresetSelected(at + 1L))
        assertEquals(2, exactAsks)
    }

    /** Two served values: the message must state the quota that refused, not a number written in the text. */
    @Test
    fun theAttachmentRefusalStatesTheServedQuota() {
        for (limit in listOf(2, 7)) {
            attachmentLimits.clear()
            limits = freeLimits(5).copy(maxAttachmentsPerItem = limit)
            val files = List(limit) { Attachment("a$it", "/local/a$it", "a.jpg", "image/jpeg", 1L, 0L) }
            fill = fill.copy(items = listOf(task.withAttachments(files)))
            sheet.open(task.id)
            sheet.onAction(ItemSheetAction.AddImageAttachment)
            assertEquals(listOf(limit), attachmentLimits)
        }
    }

    /** The sheet and a list tick the same fill: whoever comes second must read what the first one wrote. */
    private fun whileATickIsWritten(action: () -> Unit) = runTest(UnconfinedTestDispatcher()) {
        val milk = ChecklistFillItem(text = "Milk", checked = false)
        fill = fill.copy(items = listOf(task, milk))
        val gate = CompletableDeferred<Unit>()
        val slow = object : ChecklistRepository by repository {
            override fun getDefaultFillByChecklistId(checklistId: Long): Flow<ChecklistFill?> = flowOf(fill)
            override suspend fun updateFill(fill: ChecklistFill) {
                gate.await()
                repository.updateFill(fill)
            }
        }
        launch { ItemCheckWriter(slow, scheduler, analytics, logger).setChecked(1L, null, milk.id, checked = true, source = "inbox") }
        sheet.open(task.id)
        action()
        gate.complete(Unit)
        assertEquals(true, fill.items.single { it.id == milk.id }.checked, "the tick is lost")
    }

    @Test
    fun aNoteSavedDuringATickKeepsBoth() {
        whileATickIsWritten {
            sheet.onAction(ItemSheetAction.NoteClick)
            sheet.onAction(ItemSheetAction.NoteDraftChanged("by Friday"))
            sheet.onAction(ItemSheetAction.NoteSave)
        }
        assertEquals("by Friday", fill.items.first().note)
    }

    @Test
    fun aRenameDuringATickKeepsBoth() {
        whileATickIsWritten {
            sheet.onAction(ItemSheetAction.TextEditStart)
            sheet.onAction(ItemSheetAction.TextDraftChanged("Pay it"))
            sheet.onAction(ItemSheetAction.TextEditConfirm)
        }
        assertEquals("Pay it", fill.items.first().text)
    }

    @Test
    fun aDeletionDuringATickKeepsBoth() {
        whileATickIsWritten { sheet.onAction(ItemSheetAction.Delete) }
        assertEquals(listOf("Milk"), fill.items.map { it.text })
    }

    @Test
    fun aDateSetDuringATickKeepsBoth() {
        val at = System.currentTimeMillis() + 3_600_000L
        whileATickIsWritten { sheet.onAction(ItemSheetAction.ReminderPresetSelected(at)) }
        assertEquals(at, fill.items.first().reminderAt)
    }

    private fun freeLimits(maxReminders: Int) = UserLimits(
        maxChecklists = 5,
        maxFillsPerChecklist = 5,
        currentChecklistCount = 1,
        isPremium = false,
        maxRecurringReminders = maxReminders,
    )

    private inline fun <reified T : Any> fake(crossinline answer: (String, Array<Any?>) -> Any?): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, args -> answer(method.name, args ?: emptyArray()) } as T
}
