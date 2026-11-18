@file:OptIn(ExperimentalJsExport::class)

package com.antonchuraev.homesearchchecklist.shared

import androidx.sqlite.driver.web.WebWorkerSQLiteDriver
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.getDatabaseBuilder
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistDatabase
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistItemConverters
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistRow
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ReminderConverters
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.toChecklistSafe
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistNodeType
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.w3c.dom.Worker

/**
 * One checklist row for the React app. Plain shape per ADR §5: no `Long` (ids as decimal strings so
 * they round-trip exactly, epoch ms as `number`), no Kotlin collections.
 */
@JsExport
class ChecklistDto(
    val id: String,
    val name: String,
    /** Leaf items of the template (folders excluded). Checked state lives in fills, not here. */
    val itemCount: Int,
    val isInbox: Boolean,
    /** Epoch milliseconds. */
    val updatedAt: Double,
)

/**
 * Spike facade over the checklist Room database.
 *
 * [worker] is the sqlite-wasm Worker created on the TS side
 * (`new Worker(new URL(..., import.meta.url), { type: 'module' })`) so Vite can detect and bundle it.
 * The database is the same file as the wasm app's (`ChecklistDatabase.db`, same version and
 * migrations via [ChecklistDatabase.getRoomDatabase]); OPFS is origin-scoped, so data is shared
 * only on the same scheme + host + port.
 */
@JsExport
class GistiChecklistStore(worker: Worker) {

    private val logger: AppLogger = ConsoleAppLogger
    private val itemConverters = ChecklistItemConverters()
    private val reminderConverters = ReminderConverters()

    private val db: ChecklistDatabase = ChecklistDatabase.getRoomDatabase(
        getDatabaseBuilder<ChecklistDatabase>(DATABASE_NAME)
            .setDriver(WebWorkerSQLiteDriver(worker)),
    )

    /** Current non-deleted checklists, ordered by position. */
    suspend fun listChecklists(): Array<ChecklistDto> =
        db.checklistDao().observeChecklistRows().first().toDtos()

    /**
     * Calls [onChange] with the full list now and after every change to the `checklists` table.
     * Returns the unsubscribe function.
     */
    fun subscribeChecklists(onChange: (Array<ChecklistDto>) -> Unit): () -> Unit {
        val job = db.getCoroutineScope().launch {
            db.checklistDao().observeChecklistRows()
                .catch { e -> logger.error(TAG, "subscribeChecklists failed: ${e.message}", e) }
                .collect { rows -> onChange(rows.toDtos()) }
        }
        return { job.cancel() }
    }

    /** Closes the database; the store is unusable afterwards. */
    fun close() {
        db.close()
    }

    private fun List<ChecklistRow>.toDtos(): Array<ChecklistDto> =
        map { row ->
            val checklist = row.toChecklistSafe(itemConverters, reminderConverters, logger)
            ChecklistDto(
                id = checklist.id.toString(),
                name = checklist.name,
                itemCount = checklist.items.count { it.type == ChecklistNodeType.ITEM },
                isInbox = checklist.isInbox,
                updatedAt = checklist.updatedAt.toDouble(),
            )
        }.toTypedArray()

    private companion object {
        // Same base name as ChecklistDataModule — getDatabaseBuilder appends ".db".
        const val DATABASE_NAME = "ChecklistDatabase"
        const val TAG = "GistiChecklistStore"
    }
}
