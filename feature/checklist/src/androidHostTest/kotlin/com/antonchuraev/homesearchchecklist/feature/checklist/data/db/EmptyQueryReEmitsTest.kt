package com.antonchuraev.homesearchchecklist.feature.checklist.data.db

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test

/**
 * A query that finds nothing emits again after every write to its table. The app's `takeDownGoneReminders` learns of
 * all ticks and deletions that way; with real SQL, for it is Room's own behaviour.
 */
class EmptyQueryReEmitsTest {

    private val file = File.createTempFile("empty_query_", ".db").apply { delete() }

    @AfterTest
    fun cleanup() {
        listOf("", "-wal", "-shm", "-journal").forEach { File(file.absolutePath + it).delete() }
    }

    @Test
    fun aWriteToAnyRowIsSeen() = runBlocking {
        val db = ChecklistDatabase.getRoomDatabase(
            Room.databaseBuilder<ChecklistDatabase>(name = file.absolutePath, factory = { ChecklistDatabaseConstructor.initialize() })
                .setDriver(BundledSQLiteDriver()),
        )
        try {
            val listId = db.checklistDao().insert(ChecklistEntity(name = "Home", items = emptyList()))
            val item = ChecklistFillItem("Milk", checked = false)
            val fill = ChecklistFillEntity(checklistId = listId, name = "", coverImagePath = null, items = listOf(item), createdAt = 0L)
            val stored = fill.copy(id = db.checklistFillDao().insert(fill))

            seen(db.checklistFillDao().observeFillsByChecklistId(-1L)) { db.checklistFillDao().insert(stored.copy(items = listOf(item.withChecked(true, 1L)))) }
            seen(db.checklistFillDao().observeFillsByChecklistId(-1L)) { db.checklistFillDao().deleteById(stored.id) }
            seen(db.checklistDao().observeChecklistById(-1L)) { db.checklistDao().softDelete(listId, 1L) }
        } finally {
            db.close()
        }
    }

    private suspend fun seen(query: Flow<*>, write: suspend () -> Unit) = coroutineScope {
        val emissions = Channel<Unit>(Channel.UNLIMITED)
        val job = launch(Dispatchers.IO) { query.collect { emissions.send(Unit) } }
        withTimeout(10_000L) {
            emissions.receive()
            write()
            emissions.receive()
        }
        job.cancel()
    }
}
