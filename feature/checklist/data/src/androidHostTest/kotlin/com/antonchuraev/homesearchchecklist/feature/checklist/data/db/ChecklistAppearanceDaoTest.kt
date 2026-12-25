package com.antonchuraev.homesearchchecklist.feature.checklist.data.db

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.SyncStatus
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** [ChecklistDao.updateAppearance] on real SQLite: the three stored states and the sync marks. */
class ChecklistAppearanceDaoTest {

    @Test
    fun updateAppearance_nullRemovesAChoice_butIsNotARemovalWhereThereWasNone() = withDao { dao ->
        val id = dao.insert(row())

        dao.updateAppearance(id, colorIndex = null, emoji = "🧳", updatedAt = 1L)
        assertEquals(null to "🧳", dao.look(id), "the colour was never chosen: not \"taken off\"")

        dao.updateAppearance(id, colorIndex = 3, emoji = "🏠", updatedAt = 2L)
        assertEquals(3 to "🏠", dao.look(id))

        dao.updateAppearance(id, colorIndex = null, emoji = null, updatedAt = 3L)
        assertEquals(CLEARED_COLOR_INDEX to CLEARED_EMOJI, dao.look(id))
        assertEquals(null to null, dao.getById(id)!!.toDomain().let { it.colorIndex to it.emoji })

        dao.updateAppearance(id, colorIndex = 0, emoji = null, updatedAt = 4L)
        assertEquals(0 to CLEARED_EMOJI, dao.look(id))
    }

    @Test
    fun updateAppearance_marksTheRowForSync_andTouchesNothingElse() = withDao { dao ->
        val before = row().copy(items = listOf(ChecklistItem(text = "Milk")), position = 4, reminderAt = 9L)
        val id = dao.insert(before)

        dao.updateAppearance(id, colorIndex = 1, emoji = "🧳", updatedAt = 50L)

        assertEquals(
            before.copy(id = id, colorIndex = 1, emoji = "🧳", updatedAt = 50L, syncStatus = SyncStatus.PENDING_UPLOAD.value),
            dao.getById(id),
        )
    }

    @Test
    fun updateAppearance_doesNotBringADeletedListBack() = withDao { dao ->
        val id = dao.insert(row())
        dao.softDelete(id, updatedAt = 10L)

        assertEquals(0, dao.updateAppearance(id, colorIndex = 1, emoji = null, updatedAt = 50L))
        assertEquals(listOf(SyncStatus.PENDING_DELETE.value), dao.getPendingSync().map { it.syncStatus })
    }

    private fun row() = ChecklistEntity(name = "Trip", items = emptyList(), updatedAt = 1L)

    private suspend fun ChecklistDao.look(id: Long) = getById(id)!!.let { it.colorIndex to it.emoji }

    private fun withDao(block: suspend (ChecklistDao) -> Unit) = runTest {
        val db = Room.inMemoryDatabaseBuilder<ChecklistDatabase>(factory = { ChecklistDatabaseConstructor.initialize() })
            .setDriver(BundledSQLiteDriver())
            .build()
        try {
            block(db.checklistDao())
        } finally {
            db.close()
        }
    }
}
