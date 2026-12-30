package com.antonchuraev.homesearchchecklist.feature.checklist.data.repository

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.AppResult
import com.antonchuraev.homesearchchecklist.core.common.api.AttachmentCloudStoragePort
import com.antonchuraev.homesearchchecklist.core.common.api.AttachmentStoragePort
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistDao
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistDatabase
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistDatabaseConstructor
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistEntity
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistFillDao
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistFillEntity
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistRow
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.RoomChecklistTransactionRunner
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Attachment
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.SyncStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * What a write costs the screens, on real Room: where the rows are mapped, how often the streams emit, and that writes
 * which belong together land together. Real time and threads, because Room's invalidation has no virtual clock.
 */
class ChecklistRepositoryWritesAndFlowsTest {

    private val file = File.createTempFile("writes_and_flows_", ".db").apply { delete() }
    private lateinit var db: ChecklistDatabase

    @BeforeTest
    fun setUp() {
        db = ChecklistDatabase.getRoomDatabase(
            Room.databaseBuilder<ChecklistDatabase>(name = file.absolutePath, factory = { ChecklistDatabaseConstructor.initialize() })
                .setDriver(BundledSQLiteDriver()),
        )
    }

    @AfterTest
    fun tearDown() {
        db.close()
        listOf("", "-wal", "-shm", "-journal").forEach { File(file.absolutePath + it).delete() }
    }

    // ─── Where the rows are mapped ───

    /** The screens collect on the main thread; the items JSON of every list must not be decoded there. */
    @Test
    fun rowsAreNotMappedOnTheCollectorsThread() = onRealTime {
        val seed = seed()
        val threads = CopyOnWriteArrayList<String>()
        val repository = repository(TracingChecklistDao(db.checklistDao(), threads), TracingFillDao(db.checklistFillDao(), threads))
        val streams: Map<String, Flow<*>> = mapOf(
            "checklists" to repository.checklists,
            "projects" to repository.projects,
            "observeInbox" to repository.observeInbox(),
            "getFillsByChecklistId" to repository.getFillsByChecklistId(seed.home),
            "getAdditionalFillsByChecklistId" to repository.getAdditionalFillsByChecklistId(seed.home),
            "observeRemindersInRange" to repository.observeRemindersInRange(0L, 1L),
            "observeRemindersInRangeWithDone" to repository.observeRemindersInRangeWithDone(0L, 1L),
        )

        val onCollector = Executors.newSingleThreadExecutor { Thread(it, COLLECTOR) }.asCoroutineDispatcher().use { collector ->
            streams.filter { (name, stream) ->
                threads.clear()
                withContext(collector) { stream.first() }
                assertTrue(threads.isNotEmpty(), "$name has read no row, the test proves nothing")
                threads.any { it.startsWith(COLLECTOR) }
            }.keys
        }

        assertEquals(emptySet(), onCollector, "mapped on the collector's thread")
    }

    // ─── One change, one wave ───

    @Test
    fun updateFill_isOneChangeOfBothTables_andMarksTheParentForSync() = onRealTime {
        val seed = seed()
        // Long enough between the two writes for a separate first one to be noticed.
        val slowTouch = object : ChecklistDao by db.checklistDao() {
            override suspend fun touchForSync(id: Long, updatedAt: Long) {
                delay(SETTLE)
                db.checklistDao().touchForSync(id, updatedAt)
            }
        }
        val waves = record(db.invalidationTracker.createFlow("checklists", "checklist_fills"))
        waves.clear()

        repository(slowTouch).updateFill(seed.homeFill.ticked())
        delay(SETTLE)

        assertEquals(listOf(setOf("checklists", "checklist_fills")), waves.toList())
        val parent = checkNotNull(db.checklistDao().getById(seed.home))
        assertEquals(SyncStatus.PENDING_UPLOAD.value, parent.syncStatus)
        assertEquals(checkNotNull(db.checklistFillDao().getById(seed.homeFill.id)).updatedAt, parent.updatedAt)
    }

    /** The push listens to `checklists`: a tick has to come through there, and nowhere it changes nothing. */
    @Test
    fun aTick_isSeenByTheSyncAndItsOwnFill_andByNobodyElse() = onRealTime {
        val seed = seed()
        val repository = repository()
        val checklists = record(repository.checklists)
        val fill = record(repository.getDefaultFillByChecklistId(seed.home))
        val quiet = mapOf(
            "projects" to record(repository.projects),
            "observeInbox" to record(repository.observeInbox()),
            "the fill of another list" to record(repository.getDefaultFillByChecklistId(seed.trip)),
            "the fills of another list" to record(repository.getFillsByChecklistId(seed.trip)),
        )
        (quiet.values + listOf(checklists, fill)).forEach { it.clear() }

        repository.updateFill(seed.homeFill.ticked())
        delay(SETTLE)

        assertEquals(SyncStatus.PENDING_UPLOAD.value, checklists.single().single { it.id == seed.home }.syncStatus)
        assertEquals(true, fill.single()?.items?.first()?.checked)
        assertEquals(emptySet(), quiet.filterValues { it.isNotEmpty() }.keys, "emitted although nothing in them has changed")

        // What they show still comes through.
        repository.updateChecklistTemplate(checkNotNull(repository.getChecklistById(seed.home)).copy(name = "House"))
        delay(SETTLE)
        assertTrue(quiet.getValue("projects").isNotEmpty(), "a new name has to reach the projects")
    }

    // ─── Both writes or none ───

    @Test
    fun aFailedSecondWrite_leavesNothingOfTheFirst() = onRealTime {
        val seed = seed()
        val attachment = Attachment(id = "a1", path = "/a1", fileName = "a1", mimeType = null, sizeBytes = 1L, createdAt = 0L)
        val item = seed.homeFill.items.first().id
        repository().addAttachment(seed.homeFill.id, item, attachment)
        repository().updateFill(checkNotNull(repository().getFillById(seed.homeFill.id)).ticked())
        repository().setRepeatSchedule(seed.home, DAILY, 540, 1L)
        val fill = checkNotNull(repository().getFillById(seed.homeFill.id))
        val home = checkNotNull(repository().getChecklistById(seed.home))
        // By the write that fails.
        val edits: List<Triple<String, String, suspend ChecklistRepositoryImpl.() -> Unit>> = listOf(
            Triple(TOUCH, "updateFill") { updateFill(fill.copy(items = emptyList())) },
            Triple(TOUCH, "addFill") { addFill(ChecklistFill(checklistId = seed.home, name = "June", items = emptyList())) },
            Triple(TOUCH, "deleteFill") { deleteFill(fill) },
            Triple(TOUCH, "resetDefaultFillChecks") { resetDefaultFillChecks(seed.home) },
            Triple(TOUCH, "addAttachment") { addAttachment(fill.id, item, attachment.copy(id = "a2")) },
            Triple(TOUCH, "removeAttachment") { removeAttachment(fill.id, item, attachment.id) },
            Triple(TOUCH, "setFoldersEnabled") { setFoldersEnabled(seed.home, !home.foldersEnabled) },
            Triple(TOUCH, "setReminder") { setReminder(seed.home, 5L) },
            Triple(TOUCH, "setReminderFullScreen") { setReminderFullScreen(seed.home, !home.reminderFullScreen) },
            Triple(TOUCH, "setRepeatSchedule") { setRepeatSchedule(seed.home, DAILY, 600, 2L) },
            Triple(TOUCH, "clearRepeatSchedule") { clearRepeatSchedule(seed.home) },
            Triple(INSERT_FILL, "addChecklist") { addChecklist(Checklist(name = "New", items = emptyList())) },
            Triple(INSERT_FILL, "updateChecklist") { updateChecklist(home.copy(name = "House")) },
            Triple(INSERT_FILL, "ensureInbox") { ensureInbox("Inbox") },
            Triple(UPDATE_LIST, "togglePriority") { togglePriority(fill.id, item).getOrThrow() },
            Triple(UPDATE_LIST, "deleteCompletedItems") { deleteCompletedItems(seed.home) },
            Triple(FIRST_POSITION, "deleteChecklist") { deleteChecklist(checkNotNull(getChecklistById(seed.trip))) },
            Triple(SECOND_POSITION, "reorderChecklists") { reorderChecklists(listOf(seed.home, seed.trip)) },
        )

        val halfWritten = edits.filter { (broken, name, edit) ->
            // ensureInbox writes only where there is no Inbox yet.
            if (name == "ensureInbox") db.checklistDao().deleteById(seed.inbox)
            val before = stored()
            val failure = runCatching { repository(BrokenChecklistDao(db.checklistDao(), broken), BrokenFillDao(db.checklistFillDao(), broken)).edit() }
            assertEquals(BROKEN, failure.exceptionOrNull()?.message, "$name must fail for the test to prove anything")
            (stored() != before).also { changed -> if (changed) restore(before) }
        }.map { it.second }

        assertEquals(emptyList(), halfWritten)
    }

    // ─── Fixture ───

    private class Seed(val inbox: Long, val home: Long, val trip: Long, val homeFill: ChecklistFill)

    /** Positions: Trip 0, Home 1. All rows are synced, as after a push. */
    private suspend fun seed(): Seed {
        val repository = repository()
        val inbox = repository.ensureInbox("Inbox")
        val home = repository.addChecklist(Checklist(name = "Home", items = listOf(ChecklistItem(text = "Milk"), ChecklistItem(text = "Bread"))))
        val trip = repository.addChecklist(Checklist(name = "Trip", items = listOf(ChecklistItem(text = "Passport"))))
        repository.addFill(ChecklistFill(checklistId = home, name = "May", items = emptyList()))
        db.checklistDao().getAllActive().forEach { db.checklistDao().markSynced(it.id, updatedAt = 100L) }
        db.checklistFillDao().getAllLiveFills().forEach { db.checklistFillDao().markSynced(it.id, updatedAt = 100L) }
        return Seed(inbox, home, trip, checkNotNull(repository.getDefaultFillOneShot(home)))
    }

    private fun ChecklistFill.ticked() = copy(items = items.mapIndexed { index, item -> if (index == 0) item.withChecked(true, 1L) else item })

    private suspend fun stored(): Pair<List<ChecklistEntity>, List<ChecklistFillEntity>> =
        db.checklistDao().getAllActive().sortedBy { it.id } to db.checklistFillDao().getAllLiveFills().sortedBy { it.id }

    private suspend fun restore(rows: Pair<List<ChecklistEntity>, List<ChecklistFillEntity>>) {
        val (lists, fills) = rows
        (db.checklistDao().getAllActive().map { it.id } - lists.map { it.id }.toSet()).forEach { db.checklistDao().deleteById(it) }
        lists.forEach { db.checklistDao().insert(it) }
        (db.checklistFillDao().getAllLiveFills().map { it.id } - fills.map { it.id }.toSet()).forEach { db.checklistFillDao().deleteById(it) }
        fills.forEach { db.checklistFillDao().insert(it) }
        assertEquals(rows, stored(), "the fixture is back")
    }

    /** Everything [flow] emits from now on, its first value included; returns once that has come. */
    private suspend fun <T> CoroutineScope.record(flow: Flow<T>): MutableList<T> {
        val emissions = CopyOnWriteArrayList<T>()
        val job: Job = launch(Dispatchers.IO) { flow.collect { emissions += it } }
        jobs += job
        withTimeout(10.seconds) { while (emissions.isEmpty()) delay(5.milliseconds) }
        return emissions
    }

    private val jobs = mutableListOf<Job>()

    private fun <T> onRealTime(block: suspend CoroutineScope.() -> T) {
        runBlocking(Dispatchers.IO) {
            block()
            jobs.forEach { it.cancelAndJoin() }
        }
    }

    private fun repository(lists: ChecklistDao = db.checklistDao(), fills: ChecklistFillDao = db.checklistFillDao()) = ChecklistRepositoryImpl(
        checklistDao = lists,
        fillDao = fills,
        attachmentStorage = NoAttachments,
        attachmentCloudStorage = NoCloudAttachments,
        transactionRunner = RoomChecklistTransactionRunner(db),
        logger = NoLogger,
    )

    /** Notes who reads the rows. */
    private class TracedRows<T>(private val rows: List<T>, private val threads: MutableList<String>) : AbstractList<T>() {
        override val size get() = rows.size
        override fun get(index: Int): T = rows[index].also { threads += Thread.currentThread().name }
    }

    private class TracingChecklistDao(private val real: ChecklistDao, private val threads: MutableList<String>) : ChecklistDao by real {
        override fun observeChecklists(): Flow<List<ChecklistEntity>> = real.observeChecklists().map { TracedRows(it, threads) }
        override fun observeChecklistRows(): Flow<List<ChecklistRow>> = real.observeChecklistRows().map { TracedRows(it, threads) }
        override fun observeProjectRows(): Flow<List<ChecklistRow>> = real.observeProjectRows().map { TracedRows(it, threads) }
    }

    private class TracingFillDao(private val real: ChecklistFillDao, private val threads: MutableList<String>) : ChecklistFillDao by real {
        override fun observeFillsByChecklistId(checklistId: Long): Flow<List<ChecklistFillEntity>> =
            real.observeFillsByChecklistId(checklistId).map { TracedRows(it, threads) }
        override fun observeAdditionalFillsByChecklistId(checklistId: Long): Flow<List<ChecklistFillEntity>> =
            real.observeAdditionalFillsByChecklistId(checklistId).map { TracedRows(it, threads) }
        override fun observeAllDefaultFills(): Flow<List<ChecklistFillEntity>> = real.observeAllDefaultFills().map { TracedRows(it, threads) }
    }

    private class BrokenChecklistDao(private val real: ChecklistDao, private val broken: String) : ChecklistDao by real {
        private var positions = 0
        override suspend fun touchForSync(id: Long, updatedAt: Long) = if (broken == TOUCH) error(BROKEN) else real.touchForSync(id, updatedAt)
        override suspend fun update(checklist: ChecklistEntity) = if (broken == UPDATE_LIST) error(BROKEN) else real.update(checklist)
        override suspend fun updatePosition(id: Long, position: Int) {
            positions++
            if (broken == FIRST_POSITION && positions == 1 || broken == SECOND_POSITION && positions == 2) error(BROKEN)
            real.updatePosition(id, position)
        }
    }

    private class BrokenFillDao(private val real: ChecklistFillDao, private val broken: String) : ChecklistFillDao by real {
        override suspend fun insert(fill: ChecklistFillEntity): Long = if (broken == INSERT_FILL) error(BROKEN) else real.insert(fill)
    }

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
        const val COLLECTOR = "the-collector"
        const val BROKEN = "disk full"
        const val TOUCH = "touchForSync"
        const val UPDATE_LIST = "update"
        const val INSERT_FILL = "insert fill"
        const val FIRST_POSITION = "first updatePosition"
        const val SECOND_POSITION = "second updatePosition"
        val DAILY = ReminderRepeatRule(type = RepeatType.DAILY)
        val SETTLE = 400.milliseconds
    }
}
