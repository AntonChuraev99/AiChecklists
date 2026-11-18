package com.antonchuraev.homesearchchecklist.feature.checklist.di

import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.AttachmentCloudStoragePort
import com.antonchuraev.homesearchchecklist.core.common.api.AttachmentStoragePort
import com.antonchuraev.homesearchchecklist.core.common.api.getDatabaseBuilder
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistDatabase
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.RoomChecklistTransactionRunner
import com.antonchuraev.homesearchchecklist.feature.checklist.data.repository.ChecklistRepositoryImpl
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository

/**
 * Builds the Room 3.0 [ChecklistDatabase] — Android, iOS and wasmJs (OPFS).
 *
 * Called from exactly one Koin `single` (see ChecklistFeatureModule), which is what keeps one
 * database instance per process: production starts a single Koin application per process
 * (`startKoin` guarded by `GlobalContext.getOrNull()`), and nothing else builds this database.
 *
 * The driver-fallback report becomes a Crashlytics non-fatal: it is how we count devices running on
 * OS SQLite (Crashlytics 9775ecb7).
 */
internal fun createChecklistDatabase(logger: AppLogger): ChecklistDatabase =
    ChecklistDatabase.getRoomDatabase(
        getDatabaseBuilder<ChecklistDatabase>(CHECKLIST_DATABASE_NAME) { cause ->
            logger.error(
                DATABASE_TAG,
                "Bundled SQLite (libsqliteJni.so) is not loadable, falling back to OS SQLite " +
                    "(AndroidSQLiteDriver): ${cause.message}",
                cause,
            )
        }
    )

/**
 * Base name of the checklist database file — `getDatabaseBuilder` appends ".db".
 *
 * This is the on-device file name, so every opener MUST use this one constant: Android and iOS
 * (app storage), the wasm app and the React web app's :shared library (both the same OPFS origin
 * file). A second copy that drifts opens a different, empty database with no error.
 */
const val CHECKLIST_DATABASE_NAME = "ChecklistDatabase"

private const val DATABASE_TAG = "Database"

internal fun createChecklistRepository(
    database: ChecklistDatabase,
    attachmentStorage: AttachmentStoragePort,
    attachmentCloudStorage: AttachmentCloudStoragePort,
    logger: AppLogger,
): ChecklistRepository =
    ChecklistRepositoryImpl(
        checklistDao = database.checklistDao(),
        fillDao = database.checklistFillDao(),
        attachmentStorage = attachmentStorage,
        attachmentCloudStorage = attachmentCloudStorage,
        transactionRunner = RoomChecklistTransactionRunner(database),
        logger = logger,
    )
