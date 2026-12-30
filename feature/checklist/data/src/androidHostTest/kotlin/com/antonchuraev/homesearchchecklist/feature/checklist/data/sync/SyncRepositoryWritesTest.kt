package com.antonchuraev.homesearchchecklist.feature.checklist.data.sync

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.antonchuraev.homesearchchecklist.core.auth.api.GoogleAuthRepository
import com.antonchuraev.homesearchchecklist.core.auth.api.GoogleAuthState
import com.antonchuraev.homesearchchecklist.core.auth.api.GoogleUser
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
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.RoomChecklistTransactionRunner
import com.antonchuraev.homesearchchecklist.feature.checklist.data.repository.ChecklistRepositoryImpl
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Attachment
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.SyncStatus
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.SyncState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * What a sync writes locally, on real Room: one wave per list, and nothing the user did while the network was busy is
 * lost. Real time and threads, because Room's invalidation has no virtual clock.
 */
class SyncRepositoryWritesTest {

    private val file = File.createTempFile("sync_writes_", ".db").apply { delete() }
    private lateinit var db: ChecklistDatabase
    private val cloud = Cloud()
    private val storage = Storage()
    private val jobs = mutableListOf<Job>()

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

    // ─── Push ───

    @Test
    fun anUploadedListWithItsFills_isMarkedInOneWave() = onRealTime {
        val list = listWithThreeFills()
        val waves = record(db.invalidationTracker.createFlow("checklists", "checklist_fills"))
        waves.clear()

        sync().pushPendingChanges()
        delay(SETTLE)

        assertEquals(listOf(setOf("checklists", "checklist_fills")), waves.toList())
        assertEquals(SyncStatus.SYNCED.value, storedList(list).syncStatus)
        assertEquals(List(3) { SyncStatus.SYNCED.value }, storedFills(list).map { it.syncStatus })
        // LWW: the row carries the time its document was written with.
        assertEquals(cloud.uploads.single().updatedAt, storedList(list).updatedAt)
    }

    @Test
    fun anEditDuringTheUpload_staysPending_andGoesOutWithTheNextPush() = onRealTime {
        val list = listWithThreeFills()
        val sync = sync()
        var editedAt = 0L
        cloud.duringUpload = {
            tickFirstItem(list)
            editedAt = storedList(list).updatedAt
        }

        sync.pushPendingChanges()

        assertEquals(SyncStatus.PENDING_UPLOAD.value, storedList(list).syncStatus)
        assertEquals(editedAt, storedList(list).updatedAt, "the edit must not be dated back to the upload")
        assertEquals(
            mapOf(true to SyncStatus.PENDING_UPLOAD.value, false to SyncStatus.SYNCED.value),
            storedFills(list).associate { it.isDefault to it.syncStatus },
            "only the edited fill still has something to send",
        )

        cloud.duringUpload = {}
        sync.pushPendingChanges()

        val sent = cloud.uploads.last().fills.single { it.isDefault }
        assertEquals(true, "\"checked\":true" in sent.itemsJson, "the tick must reach the cloud: ${sent.itemsJson}")
        assertEquals(SyncStatus.SYNCED.value, storedList(list).syncStatus)
    }

    @Test
    fun aListDeletedDuringItsUpload_isStillDeletedInTheCloud() = onRealTime {
        val list = listWithThreeFills()
        val sync = sync()
        cloud.duringUpload = { repository().deleteChecklist(checkNotNull(repository().getChecklistById(list))) }

        sync.pushPendingChanges()
        cloud.duringUpload = {}
        sync.pushPendingChanges()

        assertEquals(listOf(cloud.uploads.single().cloudId), cloud.deleted.toList())
    }

    @Test
    fun aFailedUpload_writesNothing() = onRealTime {
        val list = listWithThreeFills()
        val before = storedList(list) to storedFills(list)
        cloud.uploadResult = AppResult.Error(Exception("offline"))

        sync().pushPendingChanges()

        assertEquals(before, storedList(list) to storedFills(list))
    }

    @Test
    fun anEditDuringTheAttachmentUpload_isKept_andTheAttachmentIsStampedToo() = onRealTime {
        val list = listWithThreeFills()
        val fill = checkNotNull(repository().getDefaultFillOneShot(list))
        val attachment = Attachment(id = "a1", path = "/a1", fileName = "a1.jpg", mimeType = null, sizeBytes = 1L, createdAt = 0L)
        repository().addAttachment(fill.id, fill.items.last().id, attachment)
        storage.duringUpload = { tickFirstItem(list) }

        sync().pushPendingChanges()

        val stored = checkNotNull(db.checklistFillDao().getById(fill.id))
        assertEquals(true, stored.items.first().checked, "the tick made while the photo was uploading")
        assertNotNull(stored.items.last().attachments.single().storagePath)
        assertEquals(SyncStatus.PENDING_UPLOAD.value, storedList(list).syncStatus)
    }

    @Test
    fun anEditDuringTheInitialUpload_staysPending() = onRealTime {
        val list = listWithThreeFills()
        cloud.duringUpload = { tickFirstItem(list) }

        assertIs<AppResult.Success<Unit>>(sync().initialUpload())

        assertEquals(SyncStatus.PENDING_UPLOAD.value, storedList(list).syncStatus)
    }

    /** Marking the rows SYNCED comes back to the push as one more change of `checklists`. */
    @Test
    fun aPushWithNothingToSend_isNotShownAsASync_butClearsAnEarlierError() = onRealTime {
        listWithThreeFills()
        var broken = false
        val slowReads = object : ChecklistDao by db.checklistDao() {
            override suspend fun getPendingSync(): List<ChecklistEntity> {
                delay(STEP)
                if (broken) error("disk")
                return db.checklistDao().getPendingSync()
            }
        }
        val sync = sync(lists = slowReads)
        sync.pushPendingChanges()
        val states = record(sync.syncState)
        states.clear()

        sync.pushPendingChanges()
        delay(STEP)
        assertEquals(emptyList(), states.toList())
        assertEquals(1, cloud.uploads.size)

        broken = true
        sync.pushPendingChanges()
        assertIs<SyncState.Error>(sync.syncState.value)
        broken = false
        sync.pushPendingChanges()
        assertEquals(SyncState.Idle, sync.syncState.value)
    }

    // ─── Pull ───

    @Test
    fun aListFromTheCloud_isWrittenInOneWave_andAnUnchangedOneInNone() = onRealTime {
        val list = listWithThreeFills()
        val sync = sync()
        sync.pushPendingChanges()
        val document = cloud.uploads.single()
        val later = document.updatedAt + 1
        cloud.documents = listOf(
            document.copy(name = "House", updatedAt = later, fills = document.fills.map { it.copy(name = "x", updatedAt = later) }),
        )
        delay(SETTLE)
        val waves = record(db.invalidationTracker.createFlow("checklists", "checklist_fills"))
        waves.clear()

        sync.pullAndMerge()
        delay(SETTLE)
        assertEquals(listOf(setOf("checklists", "checklist_fills")), waves.toList())
        assertEquals("House", storedList(list).name)
        assertEquals(setOf("x"), storedFills(list).map { it.name }.toSet())

        waves.clear()
        sync.pullAndMerge()
        delay(SETTLE)
        assertEquals(emptyList(), waves.toList())
    }

    @Test
    fun listsDeletedElsewhere_goInOneWave() = onRealTime {
        val lists = listOf(listWithThreeFills(), listWithThreeFills())
        val sync = sync()
        sync.pushPendingChanges()
        delay(SETTLE)
        val waves = record(db.invalidationTracker.createFlow("checklists", "checklist_fills"))
        waves.clear()

        sync.pullAndMerge()
        delay(SETTLE)

        assertEquals(1, waves.size, "$waves")
        assertEquals(emptyList(), db.checklistDao().getAllActive())
        assertEquals(emptyList(), lists.flatMap { storedFills(it) })
    }

    // ─── Fixture ───

    private suspend fun listWithThreeFills(): Long {
        val list = repository().addChecklist(Checklist(name = "Home", items = listOf(ChecklistItem(text = "Milk"), ChecklistItem(text = "Bread"))))
        listOf("May", "June").forEach { repository().addFill(ChecklistFill(checklistId = list, name = it, items = emptyList())) }
        // Older than anything the test does, so an edit always has a time of its own.
        delay(5.milliseconds)
        return list
    }

    private suspend fun tickFirstItem(list: Long) {
        val fill = checkNotNull(repository().getDefaultFillOneShot(list))
        repository().updateFill(fill.copy(items = fill.items.mapIndexed { index, item -> if (index == 0) item.withChecked(true, 1L) else item }))
    }

    private suspend fun storedList(id: Long): ChecklistEntity = checkNotNull(db.checklistDao().getById(id))
    private suspend fun storedFills(list: Long): List<ChecklistFillEntity> = db.checklistFillDao().getAllFillsByChecklistId(list).sortedBy { it.id }

    /** Everything [flow] emits from now on, its first value included; returns once that has come. */
    private suspend fun <T> CoroutineScope.record(flow: Flow<T>): MutableList<T> {
        val emissions = CopyOnWriteArrayList<T>()
        jobs += launch(Dispatchers.IO) { flow.collect { emissions += it } }
        withTimeout(10.seconds) { while (emissions.isEmpty()) delay(5.milliseconds) }
        return emissions
    }

    private fun onRealTime(block: suspend CoroutineScope.() -> Unit) {
        runBlocking(Dispatchers.IO) {
            block()
            jobs.forEach { it.cancelAndJoin() }
        }
    }

    private fun repository() = ChecklistRepositoryImpl(
        checklistDao = db.checklistDao(),
        fillDao = db.checklistFillDao(),
        attachmentStorage = NoLocalFiles,
        attachmentCloudStorage = Storage(),
        transactionRunner = RoomChecklistTransactionRunner(db),
        logger = NoLogger,
    )

    private fun sync(lists: ChecklistDao = db.checklistDao()) = SyncRepositoryImpl(
        checklistDao = SlowListWrites(lists),
        fillDao = SlowFillWrites(db.checklistFillDao()),
        transactionRunner = RoomChecklistTransactionRunner(db),
        firestoreDataSource = cloud,
        authRepository = SignedIn,
        initialUploadGate = Uploaded,
        attachmentCloudStorage = storage,
        scope = CoroutineScope(Dispatchers.Default + Job().also { jobs += it }),
        logger = NoLogger,
    )

    /** Long enough after each write for a wave of its own to be noticed. */
    private class SlowListWrites(private val real: ChecklistDao) : ChecklistDao by real {
        override suspend fun markSynced(id: Long, status: Int, updatedAt: Long) = real.markSynced(id, status, updatedAt).also { delay(STEP) }
        override suspend fun update(checklist: ChecklistEntity) = real.update(checklist).also { delay(STEP) }
        override suspend fun deleteById(id: Long) = real.deleteById(id).also { delay(STEP) }
    }

    private class SlowFillWrites(private val real: ChecklistFillDao) : ChecklistFillDao by real {
        override suspend fun markSynced(id: Long, status: Int, updatedAt: Long) = real.markSynced(id, status, updatedAt).also { delay(STEP) }
        override suspend fun insert(fill: ChecklistFillEntity): Long = real.insert(fill).also { delay(STEP) }
        override suspend fun deleteByChecklistId(checklistId: Long) = real.deleteByChecklistId(checklistId).also { delay(STEP) }
    }

    private class Cloud : FirestoreSyncDataSource {
        var duringUpload: suspend () -> Unit = {}
        var uploadResult: AppResult<Unit> = AppResult.Success(Unit)
        var documents: List<ChecklistSyncData> = emptyList()
        val uploads = CopyOnWriteArrayList<ChecklistSyncData>()
        val deleted = CopyOnWriteArrayList<String>()

        override suspend fun uploadChecklist(userId: String, data: ChecklistSyncData): AppResult<Unit> {
            uploads += data
            duringUpload()
            return uploadResult
        }

        override suspend fun uploadBatch(userId: String, checklists: List<ChecklistSyncData>): AppResult<Unit> {
            uploads += checklists
            duringUpload()
            return uploadResult
        }

        override suspend fun deleteChecklist(userId: String, cloudId: String): AppResult<Unit> {
            deleted += cloudId
            return AppResult.Success(Unit)
        }

        override suspend fun fetchAllChecklists(userId: String): AppResult<List<ChecklistSyncData>> = AppResult.Success(documents)
        override fun observeChecklistIds(userId: String): Flow<AppResult<List<String>>> = emptyFlow()
        override fun observeChecklist(userId: String, cloudId: String): Flow<AppResult<ChecklistSyncData>> = emptyFlow()
        override fun observeUserDoc(userId: String): Flow<AppResult<UserDocSyncData?>> = emptyFlow()
        override suspend fun findUserIdByGoogleUid(googleUid: String): AppResult<String?> = AppResult.Success(null)
        override suspend fun fetchGalleryTemplate(slug: String): AppResult<GalleryTemplateSyncData?> = AppResult.Success(null)
    }

    private class Storage : AttachmentCloudStoragePort {
        var duringUpload: suspend () -> Unit = {}
        override suspend fun upload(localPath: String, storagePath: String): AppResult<Unit> {
            duringUpload()
            return AppResult.Success(Unit)
        }
        override suspend fun download(storagePath: String, localPath: String): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun delete(storagePath: String): AppResult<Unit> = AppResult.Success(Unit)
    }

    /** Signed in without an auth event, so that only the call under test touches the tables. */
    private object SignedIn : GoogleAuthRepository {
        override val authState: StateFlow<GoogleAuthState> = MutableStateFlow(GoogleAuthState.Loading)
        override val currentUser = GoogleUser(firebaseUid = "uid-1", email = "a@b.c", displayName = "A")
        override suspend fun signInWithGoogle(): Result<GoogleUser> = Result.success(currentUser)
        override suspend fun signOut() {}
        override suspend fun getIdToken(): String? = null
        override suspend fun restoreSession() {}
    }

    private object Uploaded : InitialUploadGate {
        override suspend fun isInitialUploadDone(uid: String) = true
        override suspend fun markInitialUploadDone(uid: String) {}
    }

    private object NoLocalFiles : AttachmentStoragePort {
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

    private object NoLogger : AppLogger {
        override fun debug(tag: String, message: String) {}
        override fun info(tag: String, message: String) {}
        override fun warning(tag: String, message: String) {}
        override fun error(tag: String, message: String, throwable: Throwable?) {}
    }

    private companion object {
        val STEP = 60.milliseconds
        val SETTLE = 400.milliseconds
    }
}
