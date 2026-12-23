package com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet

import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.AttachmentStoragePort
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.calendar.CalendarEventLauncher
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Test
import java.lang.reflect.Proxy
import kotlin.test.assertEquals

/** The sheet of the Inbox and the desk; the list screen has its own (`ChecklistDetailItemReminderTest`). */
class ItemSheetReminderTest {

    private val task = ChecklistFillItem(text = "Pay the rent", checked = false)
    private var fill = ChecklistFill(id = 11L, checklistId = 1L, name = "", items = listOf(task.withChecked(true, 1_000L)), isDefault = true)
    private val messages = mutableListOf<Any>()

    private val sheet = ItemSheetController(
        scope = CoroutineScope(Dispatchers.Unconfined),
        repository = fake<ChecklistRepository> { name, args ->
            when (name) {
                "getChecklistById" -> Checklist(id = 1L, name = "Home", items = emptyList())
                "getFillById" -> fill
                "updateFill" -> { fill = args[0] as ChecklistFill; Unit }
                else -> error("ChecklistRepository.$name")
            }
        },
        reminderScheduler = fake<ChecklistReminderScheduler> { _, _ -> Unit },
        analytics = fake<AnalyticsTracker> { _, _ -> Unit },
        logger = fake<AppLogger> { _, _ -> Unit },
        attachmentStorage = fake<AttachmentStoragePort> { name, _ -> error(name) },
        calendarEventLauncher = fake<CalendarEventLauncher> { name, _ -> error(name) },
        config = ItemSheetHostConfig(tag = "Test", analyticsSource = "test", permissionSource = "test", deletedEvent = null),
        userLimits = { null },
        rows = { id -> fill.items.find { it.id == id }?.let { ItemSheetRow(checklistId = 1L, fillId = 11L, item = it) } },
        onMessage = { messages += it },
        onOpenAttachment = { _, _ -> },
        onUpgradeClick = {},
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

    private inline fun <reified T : Any> fake(crossinline answer: (String, Array<Any?>) -> Any?): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, args -> answer(method.name, args ?: emptyArray()) } as T
}
