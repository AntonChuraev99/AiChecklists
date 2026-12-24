package com.antonchuraev.homesearchchecklist.feature.checklist.data.repository

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.AppResult
import com.antonchuraev.homesearchchecklist.core.common.api.AttachmentCloudStoragePort
import com.antonchuraev.homesearchchecklist.core.common.api.AttachmentStoragePort
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistDatabase
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistDatabaseConstructor
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.RoomChecklistTransactionRunner
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistViewMode
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The free limits through real SQL. Deleting a list only flags its row until a sync removes it, and
 * without an account that never happens, so it must stop counting at once.
 */
class DeletedListReminderLimitTest {

    private val file = File.createTempFile("deleted_list_limit_", ".db").apply { delete() }
    private lateinit var db: ChecklistDatabase
    private lateinit var repository: ChecklistRepositoryImpl

    @BeforeTest
    fun setUp() {
        db = ChecklistDatabase.getRoomDatabase(
            Room.databaseBuilder<ChecklistDatabase>(name = file.absolutePath, factory = { ChecklistDatabaseConstructor.initialize() })
                .setDriver(BundledSQLiteDriver()),
        )
        repository = ChecklistRepositoryImpl(
            checklistDao = db.checklistDao(),
            fillDao = db.checklistFillDao(),
            attachmentStorage = NoAttachments,
            attachmentCloudStorage = NoCloudAttachments,
            transactionRunner = RoomChecklistTransactionRunner(db),
            logger = NoLogger,
        )
    }

    @AfterTest
    fun tearDown() {
        db.close()
        listOf("", "-wal", "-shm", "-journal").forEach { File(file.absolutePath + it).delete() }
    }

    @Test
    fun countActiveReminders_leavesOutTheListReminderOfADeletedList() = runTest {
        repository.setReminder(addList("Kept"), FAR_AHEAD)
        val deleted = addList("Deleted")
        repository.setReminder(deleted, FAR_AHEAD)
        assertEquals(2, repository.countActiveReminders(), "both lists are alive")

        delete(deleted)

        assertEquals(1, repository.countActiveReminders())
    }

    @Test
    fun countActiveReminders_leavesOutTheTasksOfADeletedList() = runTest {
        remindAboutEveryTask(addList("Kept", "milk"))
        val deleted = addList("Deleted", "bread", "eggs")
        remindAboutEveryTask(deleted)
        assertEquals(3, repository.countActiveReminders(), "both lists are alive")

        delete(deleted)

        assertEquals(1, repository.countActiveReminders())
    }

    @Test
    fun countActiveRepeatSchedules_leavesOutADeletedList() = runTest {
        repeatDaily(addList("Kept"))
        val deleted = addList("Deleted")
        repeatDaily(deleted)
        assertEquals(2, repository.countActiveRepeatSchedules(), "both lists are alive")

        delete(deleted)

        assertEquals(1, repository.countActiveRepeatSchedules())
    }

    @Test
    fun weeklyChecklistCount_leavesOutADeletedList() = runTest {
        addWeekly("Kept")
        val deleted = addWeekly("Deleted")
        assertEquals(2 to 2, repository.getWeeklyChecklistCount() to repository.weeklyChecklistCount.first(), "both lists are alive")

        delete(deleted)

        assertEquals(1, repository.getWeeklyChecklistCount(), "one-off read")
        assertEquals(1, repository.weeklyChecklistCount.first(), "the flow the free limit reads")
    }

    private suspend fun addWeekly(name: String): Long =
        repository.addChecklist(Checklist(id = 0L, name = name, items = emptyList(), viewMode = ChecklistViewMode.Weekly))

    private suspend fun repeatDaily(checklistId: Long) =
        repository.setRepeatSchedule(checklistId, ReminderRepeatRule(type = RepeatType.DAILY), 540, FAR_AHEAD)

    private suspend fun addList(name: String, vararg tasks: String): Long =
        repository.addChecklist(Checklist(id = 0L, name = name, items = tasks.map { ChecklistItem(text = it, checked = false) }))

    private suspend fun remindAboutEveryTask(checklistId: Long) {
        val fill = checkNotNull(repository.getDefaultFillOneShot(checklistId))
        repository.updateFill(fill.copy(items = fill.items.map { it.withReminderAt(FAR_AHEAD) }))
    }

    private suspend fun delete(checklistId: Long) =
        repository.deleteChecklist(checkNotNull(repository.getChecklistById(checklistId)))

    private object NoAttachments : AttachmentStoragePort {
        override suspend fun storeAttachment(
            sourcePath: String,
            fillId: Long,
            itemId: String,
            attachmentId: String,
            originalFileName: String,
        ): String? = null

        override suspend fun deleteAttachment(path: String) {}
        override suspend fun deleteAttachmentsFor(fillId: Long, itemId: String) {}
        override suspend fun deleteAttachmentsForFill(fillId: Long) {}
        override suspend fun probeImage(path: String, mimeType: String?): Pair<Int?, Int?> = null to null
        override suspend fun sizeOf(path: String): Long = 0L
    }

    private object NoCloudAttachments : AttachmentCloudStoragePort {
        override suspend fun upload(localPath: String, storagePath: String): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun download(storagePath: String, localPath: String): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun delete(storagePath: String): AppResult<Unit> = AppResult.Success(Unit)
    }

    private object NoLogger : AppLogger {
        override fun debug(tag: String, message: String) {}
        override fun info(tag: String, message: String) {}
        override fun warning(tag: String, message: String) {}
        override fun error(tag: String, message: String, throwable: Throwable?) {}
    }

    private companion object {
        const val FAR_AHEAD = 4_000_000_000_000L
    }
}
