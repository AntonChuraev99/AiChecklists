package com.antonchuraev.homesearchchecklist.shared.web

import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import com.antonchuraev.homesearchchecklist.feature.create.data.repository.TemplatesJsonSource
import com.antonchuraev.homesearchchecklist.shared.ports.TemplatesPort
import kotlinx.coroutines.await

/**
 * The web arms no alarms: a reminder on the web is the synced `reminderAt` / repeat fields, and the
 * server delivers it (push / Telegram) — step 3.2b. Every call is a deliberate no-op, and
 * [supportsSystemNotifications] is false, so the Android-only notification UI stays hidden (same
 * as the former Compose/wasm web app's `StubReminderScheduler`).
 */
internal object NoOpReminderScheduler : ChecklistReminderScheduler {
    override fun scheduleReminder(checklistId: Long, triggerAtMillis: Long) = Unit
    override fun cancelReminder(checklistId: Long) = Unit
    override suspend fun rescheduleAllActiveReminders() = Unit
    override fun scheduleRepeat(checklistId: Long, triggerAtMillis: Long) = Unit
    override fun cancelRepeat(checklistId: Long) = Unit
    override suspend fun rescheduleAllActiveRepeats() = Unit
    override fun scheduleItemReminder(checklistId: Long, fillId: Long, itemId: String, triggerAtMillis: Long) = Unit
    override fun cancelItemReminder(checklistId: Long, fillId: Long, itemId: String) = Unit
    override fun scheduleItemRepeat(checklistId: Long, fillId: Long, itemId: String, triggerAtMillis: Long) = Unit
    override fun cancelItemRepeat(checklistId: Long, fillId: Long, itemId: String) = Unit
    override val supportsSystemNotifications: Boolean get() = false
}

/**
 * The template catalog from the TypeScript [TemplatesPort] (a static asset of the web build).
 * A failed load propagates: `TemplatesRepositoryImpl` logs it and reports the catalog as unavailable.
 */
internal class PortTemplatesJsonSource(private val port: TemplatesPort) : TemplatesJsonSource {
    override suspend fun readTemplatesJson(): ByteArray = port.readTemplatesJson().await().encodeToByteArray()
}
