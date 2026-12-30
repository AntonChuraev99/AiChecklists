package com.antonchuraev.homesearchchecklist.feature.analyze.domain.dates

import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.RemoteConfigProvider
import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.freeReminderLimit
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.reminder.ReminderCoordinator
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.countRemindersUnderFreeLimit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update

/** How many reminders can still be set: [left] of [limit]. Premium has no such number. */
data class ReminderRoom(val limit: Int, val left: Int)

/** [count] dates stayed in the text of their items: the free plan has room for [limit] reminders. */
data class DatesLeftInText(val count: Int, val limit: Int)

/**
 * Turns the dates named by the items of an AI list into real reminders.
 *
 * Every date that fits is set and its words leave the title; the date is then on the row of the list the
 * person is taken to. One that does not fit under the free limit keeps its words, so nothing is lost, and
 * [leftInText] says so. No permission is asked for here: a list appearing is not the moment for a system dialog.
 */
class ItemDates(
    private val reader: ItemDateReader,
    private val checklistRepository: ChecklistRepository,
    private val reminderCoordinator: ReminderCoordinator,
    private val remoteConfigProvider: RemoteConfigProvider,
    private val isPremium: suspend () -> Boolean,
    private val logger: AppLogger,
) {
    private val _leftInText = MutableStateFlow<DatesLeftInText?>(null)

    /** Waits for the app-level snackbar host, because the list may be made with no screen of its own. */
    val leftInText: StateFlow<DatesLeftInText?> = _leftInText.asStateFlow()

    fun onLeftInTextShown(shown: DatesLeftInText) = _leftInText.update { if (it == shown) null else it }

    fun read(text: String): FoundItemDate? = reader.read(text)

    /** Null = no limit. */
    suspend fun room(): ReminderRoom? {
        if (isPremium()) return null
        val limit = remoteConfigProvider.freeReminderLimit()
        return ReminderRoom(limit, (limit - checklistRepository.countRemindersUnderFreeLimit()).coerceAtLeast(0))
    }

    /**
     * Sets the dates of [checklistId], which has just been written with its texts whole. Title and
     * reminder change in ONE write, so an interrupted run leaves the words where they were.
     *
     * @param onlyItems template ids to look at; null = every item.
     * @param keepAsText texts whose date the person took off before saving.
     * @param announce tell about the dates that did not fit; false when the screen before has said it.
     * @return how many were set. A failure is logged and never fails the list itself.
     */
    suspend fun apply(
        checklistId: Long,
        onlyItems: Set<String>? = null,
        keepAsText: Set<String> = emptySet(),
        announce: Boolean = true,
    ): Int = try {
        set(checklistId, onlyItems, keepAsText, announce)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logger.error(TAG, "dates of list $checklistId were not set, they stay in the text: ${e.message}", e)
        0
    }

    private suspend fun set(checklistId: Long, onlyItems: Set<String>?, keepAsText: Set<String>, announce: Boolean): Int {
        val list = checklistRepository.getChecklistById(checklistId)
        val fill = checklistRepository.getDefaultFillByChecklistId(checklistId).first()
        if (list == null || fill == null) {
            logger.warning(TAG, "no list or fill for $checklistId: its dates stay in the text")
            return 0
        }
        val found = list.items
            .filter { !it.isFolder && (onlyItems == null || it.id in onlyItems) && it.text !in keepAsText }
            .mapNotNull { item -> read(item.text)?.let { item.id to it } }
        if (found.isEmpty()) return 0

        val room = room()
        val fitting = if (room == null) found else found.take(room.left)
        if (room != null && announce && fitting.size < found.size) {
            _leftInText.value = DatesLeftInText(found.size - fitting.size, room.limit)
        }
        if (fitting.isEmpty()) return 0

        val dates = fitting.toMap()
        val dated = fill.items.map { item ->
            val date = dates[item.templateItemId] ?: return@map item
            item.withText(date.title).withReminderAt(date.dueAt)
        }
        checklistRepository.reorderItems(
            fill = fill.copy(items = dated),
            checklist = list.copy(items = list.items.map { item -> dates[item.id]?.let { item.withText(it.title) } ?: item }),
        )
        val armed = dated.filter { it.templateItemId in dates }
        armed.forEach { item ->
            reminderCoordinator.armItem(checklistId, fill.id, item.id, reminderAt = item.reminderAt, repeatAt = null)
        }
        return armed.size
    }

    private companion object {
        const val TAG = "ItemDates"
    }
}
