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
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.UserLimits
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
    private var limits: UserLimits? = null
    private var activeReminders = 0

    private val sheet = ItemSheetController(
        scope = CoroutineScope(Dispatchers.Unconfined),
        repository = fake<ChecklistRepository> { name, args ->
            when (name) {
                "getChecklistById" -> Checklist(id = 1L, name = "Home", items = emptyList())
                "getFillById" -> fill
                "countActiveReminders" -> activeReminders
                "updateFill" -> { fill = args[0] as ChecklistFill; Unit }
                else -> error("ChecklistRepository.$name")
            }
        },
        reminderScheduler = fake<ChecklistReminderScheduler> { name, _ -> if (name == "hasNotificationPermission") true else Unit },
        analytics = fake<AnalyticsTracker> { _, _ -> Unit },
        logger = fake<AppLogger> { _, _ -> Unit },
        attachmentStorage = fake<AttachmentStoragePort> { name, _ -> error(name) },
        calendarEventLauncher = fake<CalendarEventLauncher> { name, _ -> error(name) },
        config = ItemSheetHostConfig(tag = "Test", analyticsSource = "test", permissionSource = "test", deletedEvent = null),
        userLimits = { limits },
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

    /** Two served values, so that a number written in the code cannot pass. */
    @Test
    fun aNewReminderIsLockedOnlyAtTheServedLimit() {
        for (limit in listOf(5, 7)) {
            limits = UserLimits(
                maxChecklists = 5,
                maxFillsPerChecklist = 5,
                currentChecklistCount = 1,
                isPremium = false,
                maxRecurringReminders = limit,
            )
            for (active in 0..limit) {
                activeReminders = active
                sheet.open(task.id)
                sheet.onAction(ItemSheetAction.ReminderClick)
                assertEquals(limit.takeIf { active == limit }, sheet.state.value.reminder?.lockedAtLimit, "limit $limit, active $active")
                assertEquals(active == limit, sheet.state.value.reminder?.locked, "limit $limit, active $active")
            }
        }
    }

    private inline fun <reified T : Any> fake(crossinline answer: (String, Array<Any?>) -> Any?): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, args -> answer(method.name, args ?: emptyArray()) } as T
}
