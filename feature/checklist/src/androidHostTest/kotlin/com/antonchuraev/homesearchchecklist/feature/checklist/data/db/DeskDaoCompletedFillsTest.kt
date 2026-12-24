package com.antonchuraev.homesearchchecklist.feature.checklist.data.db

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.feature.checklist.data.repository.CompletedItemsRepositoryImpl
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The completed stream through real SQL (FEATURE_SPEC §4.1): every fill of every LIVE checklist —
 * a non-default fill counts, a soft-deleted checklist's fills and a soft-deleted fill do not.
 */
class DeskDaoCompletedFillsTest {

    private val file = File.createTempFile("desk_completed_", ".db").apply { delete() }

    @AfterTest
    fun cleanup() {
        listOf("", "-wal", "-shm", "-journal").forEach { File(file.absolutePath + it).delete() }
    }

    @Test
    fun liveChecklistsOnly_allFills_windowedBySince() = runTest {
        val db = ChecklistDatabase.getRoomDatabase(
            Room.databaseBuilder<ChecklistDatabase>(name = file.absolutePath, factory = { ChecklistDatabaseConstructor.initialize() })
                .setDriver(BundledSQLiteDriver()),
        )
        try {
            val since = 1_000_000L
            val checklists = db.checklistDao()
            val fills = db.checklistFillDao()
            val live = checklists.insert(ChecklistEntity(name = "Groceries", items = emptyList()))
            val deleted = checklists.insert(ChecklistEntity(name = "Old", items = emptyList(), isDeleted = true))

            fun tick(text: String, at: Long?) = ChecklistFillItem(text, checked = false).withChecked(true, at)
            fills.insert(fill(live, isDefault = true, tick("milk", since + 5), tick("yesterday", since - 1)))
            fills.insert(fill(live, isDefault = false, tick("Saturday eggs", since + 10)))
            fills.insert(fill(live, isDefault = false, tick("deleted fill", since + 10), isDeleted = true))
            fills.insert(fill(deleted, isDefault = true, tick("deleted list", since + 10)))
            fills.insert(fill(live, isDefault = false, tick("legacy", null)))

            val repo = CompletedItemsRepositoryImpl(db.deskDao(), NoLogger, Dispatchers.Unconfined)
            val result = repo.observeItemsCompletedSince(since).first()

            assertEquals(setOf("milk", "Saturday eggs"), result.map { it.item.text }.toSet())
        } finally {
            db.close()
        }
    }

    private fun fill(checklistId: Long, isDefault: Boolean, vararg items: ChecklistFillItem, isDeleted: Boolean = false) =
        ChecklistFillEntity(
            checklistId = checklistId, name = "", coverImagePath = null, items = items.toList(),
            createdAt = 0L, isDefault = isDefault, isDeleted = isDeleted,
        )

    private object NoLogger : AppLogger {
        override fun debug(tag: String, message: String) {}
        override fun info(tag: String, message: String) {}
        override fun warning(tag: String, message: String) {}
        override fun error(tag: String, message: String, throwable: Throwable?) {}
    }
}
