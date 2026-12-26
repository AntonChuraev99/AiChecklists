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
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ItemReminderInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.SyncStatus
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.TodayReminderInfo
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.toInstant
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.util.TimeZone
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Done repeating tasks through real SQL: opened on their next day, and what is promised about them until then. */
class DoneRepeatsTest {

    private val before = TimeZone.getDefault()
    private val file = File.createTempFile("done_repeats_", ".db").apply { delete() }
    private lateinit var db: ChecklistDatabase
    private lateinit var repository: ChecklistRepositoryImpl

    @BeforeTest
    fun setUp() {
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Berlin"))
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
        TimeZone.setDefault(before)
        listOf("", "-wal", "-shm", "-journal").forEach { File(file.absolutePath + it).delete() }
    }

    @Test
    fun opensTheDoneOnesOfEveryFill_withoutMarkingThemForUpload() = runTest {
        val list = addList()
        val tablets = done("Tablets")
        val other = open("Vitamins")
        val stored = addFill(list, tablets, other)
        val named = addFill(list, done("Plants"), isDefault = false)
        val rows = db.checklistFillDao()
        rows.insert(checkNotNull(rows.getById(stored)).copy(syncStatus = SyncStatus.SYNCED.value))
        val row = checkNotNull(rows.getById(stored))

        assertFalse(repository.reopenDoneRepeats(ms("2027-01-20T23:00")), "still its day")
        assertEquals(row, rows.getById(stored))
        assertTrue(repository.reopenDoneRepeats(ms("2027-01-21T00:01")))

        val after = checkNotNull(rows.getById(stored))
        assertEquals(row.copy(items = after.items), after, "nothing but the task has changed")
        assertEquals(listOf(false, false), after.items.map { it.checked })
        assertEquals(ms("2027-01-21T09:00"), after.items.first().repeatNextAt)
        assertEquals(other, after.items.last())
        assertFalse(checkNotNull(rows.getById(named)).items.single().checked)
        assertFalse(repository.reopenDoneRepeats(ms("2027-01-21T00:02")), "nothing left to open")
    }

    /** Opening is not uploaded, so the tick stays in the cloud and comes back with every change made elsewhere. */
    @Test
    fun aTickOf20DaysAgoComesWithAChangeOfTheBot_theTaskIsOpenAndRings() = runTest {
        val tablets = done("Tablets")
        val fill = addFill(addList(), tablets)
        assertTrue(repository.reopenDoneRepeats(ms("2027-01-21T00:01")))

        val stored = checkNotNull(db.checklistFillDao().getById(fill))
        db.checklistFillDao().insert(stored.copy(items = listOf(tablets, ChecklistFillItem(text = "Milk", checked = false))))
        assertTrue(repository.reopenDoneRepeats(ms("2027-02-09T08:00")))

        assertEquals(listOf(false, false), checkNotNull(db.checklistFillDao().getById(fill)).items.map { it.checked })
        val alarm = repository.getAllItemRemindersForRescheduling().single()
        assertEquals(tablets.id to ms("2027-02-09T09:00"), alarm.itemId to alarm.repeatNextAt)
    }

    // The repository looks at the wall clock below, so the dates are counted from today.

    @Test
    fun theAlarmAfterARebootIsOfItsNextDay() = runTest {
        val fill = addFill(addList(), done("Tablets", today).withReminderAt(today.at("08:00")))
        val alarm: ItemReminderInfo = repository.getAllItemRemindersForRescheduling().single()
        assertEquals(1, repository.countActiveReminders())
        assertEquals(Triple(fill, null, today.plusDays(1).at("09:00")), Triple(alarm.fillId, alarm.reminderAt, alarm.repeatNextAt))
    }

    @Test
    fun theCalendarHasItDoneOnItsDay_andUndoneOnTheNextOnes() = runTest {
        addFill(addList(), done("Tablets", today))
        val from = today.at("00:00")
        val to = today.plusDays(2).at("23:59")
        val next = listOf(today.plusDays(1).at("09:00") to false, today.plusDays(2).at("09:00") to false)

        assertEquals(listOf(today.at("09:00") to true) + next, repository.observeRemindersInRangeWithDone(from, to).first().times())
        assertEquals(next, repository.observeRemindersInRange(from, to).first().times())
        assertEquals(emptyList(), repository.observeRemindersInRange(from, today.at("23:59")).first(), "nothing is left for today")
    }

    @Test
    fun doneBeforeTasksCameBack_nothingWaitsForIt() = runTest {
        val longAgo = LocalDate.parse("2026-12-20")
        val fill = addFill(addList(), done("Tablets", longAgo))
        val row = db.checklistFillDao().getById(fill)

        assertFalse(repository.reopenDoneRepeats(System.currentTimeMillis()))
        assertEquals(row, db.checklistFillDao().getById(fill))
        assertEquals(emptyList(), repository.getAllItemRemindersForRescheduling())
        assertEquals(0, repository.countActiveReminders())
        val from = longAgo.at("00:00")
        val to = today.plusDays(2).at("23:59")
        assertEquals(emptyList(), repository.observeRemindersInRange(from, to).first())
        assertEquals(listOf(longAgo.at("09:00") to true), repository.observeRemindersInRangeWithDone(from, to).first().times())
    }

    private fun List<TodayReminderInfo>.times() =
        filterIsInstance<TodayReminderInfo.ItemLevel>().map { it.reminderAt to it.isDone }.sortedBy { it.first }

    private val today: LocalDate = LocalDate.now(ZoneId.of("Europe/Berlin"))
    private val fixedDay: LocalDate = LocalDate.parse("2027-01-20")

    private fun open(text: String, day: LocalDate = fixedDay) = ChecklistFillItem(text = text, checked = false)
        .withRepeatRule(ReminderRepeatRule(type = RepeatType.DAILY), 540, day.at("09:00"))

    private fun done(text: String, day: LocalDate = fixedDay) = open(text, day).withChecked(true, day.at("09:05"))

    private fun LocalDate.at(time: String): Long = ms("${this}T$time")

    private suspend fun addList(): Long = repository.addChecklist(Checklist(id = 0L, name = "Health", items = emptyList()))

    private suspend fun addFill(list: Long, vararg items: ChecklistFillItem, isDefault: Boolean = true): Long {
        if (isDefault) {
            val fill = checkNotNull(repository.getDefaultFillOneShot(list))
            repository.updateFill(fill.copy(items = items.toList()))
            return fill.id
        }
        return repository.addFill(ChecklistFill(checklistId = list, name = "June", items = items.toList(), createdAt = 0L, isDefault = false))
    }

    private fun ms(local: String): Long =
        LocalDateTime.parse(local).toInstant(kotlinx.datetime.TimeZone.currentSystemDefault()).toEpochMilliseconds()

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
}
