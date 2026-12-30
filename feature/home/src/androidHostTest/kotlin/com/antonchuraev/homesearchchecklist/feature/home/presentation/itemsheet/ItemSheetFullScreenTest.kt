package com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.AttachmentStoragePort
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppDatastore
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.calendar.CalendarEventLauncher
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import com.antonchuraev.homesearchchecklist.feature.home.presentation.fullscreen.FullScreenAsk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Test
import java.lang.reflect.Proxy
import kotlin.test.assertEquals

/** The "Full screen" switch of the reminder sheet on the Inbox, the Calendar and the desk. */
class ItemSheetFullScreenTest {

    private val later = System.currentTimeMillis() + 3_600_000L
    private val bare = ChecklistFillItem(text = "Pay the rent", checked = false)
    private val ringing = bare.withReminderAt(later)
    private var fill = fillOf(ringing)
    private val stored get() = fill.items.single()

    private var writeFails = false
    private var permitted = true
    private var allowed = false
    private var settings = 0
    private val messages = mutableListOf<Any>()
    private var exactAnswer = CompletableDeferred(Unit)
    private val store = AppDatastore(MemoryStore(), Dispatchers.Unconfined)
    private val logger = fake<AppLogger> { _, _ -> Unit }

    private val scheduler = fake<ChecklistReminderScheduler> { name, _ ->
        when (name) {
            "hasNotificationPermission", "areNotificationsEnabled" -> permitted
            "canUseFullScreenIntent" -> allowed
            "openFullScreenIntentSettings" -> settings++
            else -> Unit
        }
    }
    private var ask = newAsk()
    private val sheet by lazy { controller() }

    private fun newAsk() = FullScreenAsk(scheduler, store, logger, CoroutineScope(Dispatchers.Unconfined))

    private fun controller() = ItemSheetController(
        scope = CoroutineScope(Dispatchers.Unconfined),
        repository = fake<ChecklistRepository> { name, args ->
            when (name) {
                "getChecklistById" -> Checklist(id = 1L, name = "Home", items = emptyList())
                "getFillById" -> fill
                "updateFill" -> {
                    if (writeFails) error("disk is full")
                    fill = args[0] as ChecklistFill
                    Unit
                }
                else -> error("ChecklistRepository.$name")
            }
        },
        reminderScheduler = scheduler,
        analytics = fake<AnalyticsTracker> { _, _ -> Unit },
        logger = logger,
        attachmentStorage = fake<AttachmentStoragePort> { name, _ -> error(name) },
        calendarEventLauncher = fake<CalendarEventLauncher> { name, _ -> error(name) },
        config = ItemSheetHostConfig(tag = "Test", analyticsSource = "test", permissionSource = "test", deletedEvent = null),
        userLimits = { null },
        rows = { id -> fill.items.find { it.id == id }?.let { ItemSheetRow(checklistId = 1L, fillId = 11L, item = it) } },
        onMessage = { messages += it },
        onAttachmentLimit = {},
        onOpenAttachment = { _, _ -> },
        onUpgradeClick = {},
        exactAlarm = { exactAnswer.await() },
        fullScreenAsk = ask,
    )

    private fun fillOf(item: ChecklistFillItem) =
        ChecklistFill(id = 11L, checklistId = 1L, name = "", items = listOf(item), isDefault = true)

    private fun openReminder(item: ChecklistFillItem) {
        fill = fillOf(item)
        sheet.open(item.id)
        sheet.onAction(ItemSheetAction.ReminderClick)
    }

    private fun toggle(on: Boolean) = sheet.onAction(ItemSheetAction.ReminderFullScreenToggled(on))

    // ── The switch is kept ─────────────────────────────────────────────────

    @Test
    fun theSwitchOfAStoredReminderOutlivesBack() {
        openReminder(ringing)
        toggle(true)
        sheet.onAction(ItemSheetAction.ReminderSheetDismiss)
        assertEquals(ringing.withReminderFullScreen(true), stored)

        sheet.onAction(ItemSheetAction.ReminderClick)
        assertEquals(true, sheet.state.value.reminder?.fullScreen)
        toggle(false)
        sheet.onAction(ItemSheetAction.ReminderSheetDismiss)
        assertEquals(ringing, stored)
    }

    @Test
    fun withNoDateTheSwitchIsADraftUntilTheSave() {
        openReminder(bare)
        toggle(true)
        assertEquals(bare, stored)
        sheet.onAction(ItemSheetAction.ReminderPresetSelected(later))
        assertEquals(ringing.withReminderFullScreen(true), stored)
    }

    @Test
    fun aFailedWriteIsToldAndTheSwitchGoesBack() {
        openReminder(ringing)
        writeFails = true
        toggle(true)
        assertEquals(false, sheet.state.value.reminder?.fullScreen)
        assertEquals(1, messages.size)
        assertEquals(false, ask.shown.value)
    }

    // ── The permission ─────────────────────────────────────────────────────

    @Test
    fun turningTheSwitchOnAsks_offOrAllowedDoesNot() {
        openReminder(ringing)
        toggle(true)
        assertEquals(true, ask.shown.value)
        ask.skip()
        toggle(false)
        assertEquals(false, ask.shown.value)
        // Each time it is turned on, as on the list screen.
        toggle(true)
        assertEquals(true, ask.shown.value)
        ask.skip()
        toggle(false)
        allowed = true
        toggle(true)
        assertEquals(false, ask.shown.value)
    }

    /** Every way to store a time that rings while the switch is already on; each starts as after a new launch. */
    @Test
    fun aTimeSavedWithTheSwitchAlreadyOnAsksAfterExactTime() {
        val ways = mapOf<String, ItemSheetController.() -> Unit>(
            "a tile of the task sheet" to { onAction(ItemSheetAction.ReminderPresetSelected(later + 1L)) },
            "the reminder sheet" to {
                onAction(ItemSheetAction.ReminderClick)
                onAction(ItemSheetAction.ReminderPresetSelected(later + 2L))
            },
            "the alarm switched back on" to {
                setAlarmEnabled(false)
                setAlarmEnabled(true)
            },
            "notifications allowed after the save" to {
                permitted = false
                onAction(ItemSheetAction.ReminderPresetSelected(later + 3L))
                permitted = true
                onAction(ItemSheetAction.NotificationPermissionResult(granted = true, permanentlyDenied = false))
            },
        )
        for ((way, save) in ways) {
            ask = newAsk()
            exactAnswer = CompletableDeferred()
            fill = fillOf(ringing.withReminderFullScreen(true))
            controller().apply { open(ringing.id) }.save()
            assertEquals(false, ask.shown.value, "$way: two sheets at once")
            exactAnswer.complete(Unit)
            assertEquals(true, ask.shown.value, way)
        }
    }

    @Test
    fun aSaveDoesNotAskWithoutTheSwitchOrRightAfterSkip() {
        openReminder(ringing)
        sheet.onAction(ItemSheetAction.ReminderPresetSelected(later + 1L))
        assertEquals(false, ask.shown.value)

        openReminder(ringing)
        toggle(true)
        ask.skip()
        sheet.onAction(ItemSheetAction.ReminderPresetSelected(later + 2L))
        assertEquals(true, stored.reminderFullScreen)
        assertEquals(false, ask.shown.value)
    }

    @Test
    fun dontShowAgainHoldsAfterARestart() {
        openReminder(ringing)
        toggle(true)
        ask.setDontShowAgain(true)
        ask.openSettings()
        assertEquals(1, settings)
        assertEquals(false, ask.shown.value)

        ask = newAsk()
        controller().apply {
            open(ringing.id)
            onAction(ItemSheetAction.ReminderClick)
            onAction(ItemSheetAction.ReminderFullScreenToggled(true))
        }
        assertEquals(false, ask.shown.value)
    }

    private inline fun <reified T : Any> fake(crossinline answer: (String, Array<Any?>) -> Any?): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, args -> answer(method.name, args ?: emptyArray()) } as T

    private class MemoryStore : DataStore<Preferences> {
        private val state = MutableStateFlow(emptyPreferences())
        override val data: Flow<Preferences> = state
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            transform(state.value).also { state.value = it }
    }
}
