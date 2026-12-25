package com.antonchuraev.homesearchchecklist.feature.checklist.di

import androidx.sqlite.SQLiteDriver
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.AttachmentCloudStoragePort
import com.antonchuraev.homesearchchecklist.core.common.api.AttachmentStoragePort
import com.antonchuraev.homesearchchecklist.core.common.api.getDatabaseBuilder
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistDatabase
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.RoomChecklistTransactionRunner
import com.antonchuraev.homesearchchecklist.feature.checklist.data.repository.ChecklistRepositoryImpl
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository

/**
 * Builds the Room 3.0 [ChecklistDatabase] — Android, iOS and the React web app (OPFS).
 *
 * Called from exactly one Koin `single` (see ChecklistFeatureModule), which is what keeps one
 * database instance per process: production starts a single Koin application per process
 * (`startKoin` guarded by `GlobalContext.getOrNull()`), and nothing else builds this database.
 *
 * The driver-fallback report becomes a Crashlytics non-fatal: it is how we count devices running on
 * OS SQLite (Crashlytics 9775ecb7).
 */
internal fun createChecklistDatabase(
    logger: AppLogger,
    driverPort: ChecklistDatabaseDriverPort? = null,
): ChecklistDatabase {
    val builder = getDatabaseBuilder<ChecklistDatabase>(CHECKLIST_DATABASE_NAME) { cause ->
        logger.error(
            DATABASE_TAG,
            "Bundled SQLite (libsqliteJni.so) is not loadable, falling back to OS SQLite " +
                "(AndroidSQLiteDriver): ${cause.message}",
            cause,
        )
    }
    // Only the `js` builder comes without a driver; every other platform binds no port.
    driverPort?.let { builder.setDriver(it.createDriver()) }
    return ChecklistDatabase.getRoomDatabase(builder)
}

/**
 * Supplies the SQLite driver for a platform whose `getDatabaseBuilder` sets none — the React web
 * app's `js` target, where TypeScript creates the sqlite-wasm Worker (so Vite can bundle it) and
 * hands it to Kotlin (ADR 2026-11-18 §4). Bound only in `:shared`'s `js` Koin module; Android, iOS
 * bind nothing and keep the driver their builder already set.
 */
fun interface ChecklistDatabaseDriverPort {
    fun createDriver(): SQLiteDriver
}

/**
 * Base name of the checklist database file — `getDatabaseBuilder` appends ".db".
 *
 * This is the on-device file name, so every opener MUST use this one constant: Android and iOS
 * (app storage), the former Compose/wasm web app and the React web app's :shared library (both the same OPFS origin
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
