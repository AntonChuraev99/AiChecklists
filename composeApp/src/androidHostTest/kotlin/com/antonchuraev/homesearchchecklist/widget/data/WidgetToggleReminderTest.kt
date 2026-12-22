package com.antonchuraev.homesearchchecklist.widget.data

import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistDao
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistFillDao
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistFillEntity
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import kotlinx.coroutines.test.runTest
import java.lang.reflect.Proxy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertSame

/** A tick on the launcher silences the reminder, and a second tap brings it back. */
class WidgetToggleReminderTest {

    private val dueAt = System.currentTimeMillis() + 3_600_000L
    private val item = ChecklistFillItem(text = "pay rent", checked = false).withReminderAt(dueAt)
    private var fill = ChecklistFillEntity(
        id = 10, checklistId = 1, name = "L", coverImagePath = null, items = listOf(item), createdAt = 0L, isDefault = true,
    )
    private val alarms = mutableListOf<String>()

    private val repository = WidgetRepository(
        checklistDao = fake<ChecklistDao> { method, _ -> error("ChecklistDao.$method") },
        fillDao = fake<ChecklistFillDao> { method, args ->
            when (method) {
                "getById" -> fill
                "insert" -> (args.first() as ChecklistFillEntity).let { fill = it; it.id }
                else -> error("ChecklistFillDao.$method")
            }
        },
        reminderScheduler = fake<ChecklistReminderScheduler> { method, args ->
            alarms += "$method ${args.joinToString("/")}"
            Unit
        },
    )

    @Test
    fun tick_cancelsTheAlarms_untickArmsTheReminderAgain() = runTest {
        repository.toggleItem(checklistId = 1, fillId = 10, itemIndex = 0, itemId = item.id)

        assertNotNull(fill.items.single().completedAt)
        assertEquals(dueAt, fill.items.single().reminderAt)
        assertEquals(listOf("cancelItemReminder 1/10/${item.id}", "cancelItemRepeat 1/10/${item.id}"), alarms)

        alarms.clear()
        repository.toggleItem(checklistId = 1, fillId = 10, itemIndex = 0, itemId = item.id)

        assertEquals(item, fill.items.single())
        assertEquals(listOf("scheduleItemReminder 1/10/${item.id}/$dueAt"), alarms)
    }

    @Test
    fun aGivenState_isSavedOnce_andItsRepeatWritesNothing() = runTest {
        suspend fun save(checked: Boolean) = repository.toggleItem(checklistId = 1, fillId = 10, itemIndex = -1, itemId = item.id, checked = checked)

        assertEquals(WidgetToggleResult(10, checked = true, changed = true), save(true))
        alarms.clear()
        val saved = fill
        assertEquals(WidgetToggleResult(10, checked = true, changed = false), save(true))
        assertSame(saved, fill)
        assertEquals(emptyList(), alarms)
        assertEquals(WidgetToggleResult(10, checked = false, changed = true), save(false))
        assertEquals(item, fill.items.single())
    }

    private inline fun <reified T : Any> fake(crossinline answer: (String, List<Any?>) -> Any?): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, args ->
            answer(method.name, args.orEmpty().toList())
        } as T
}
