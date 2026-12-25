package com.antonchuraev.homesearchchecklist.core.common.api

import androidx.room3.Room
import androidx.room3.RoomDatabase
import kotlinx.coroutines.Dispatchers

/**
 * Kotlin/JS (`js` IR) actual — the React web app's path (ADR 2026-11-18).
 *
 * Unlike the former Compose/wasm web app's actual, this one does NOT create the SQLite Worker: a Worker created inside the
 * library resolves its URL relative to the library file and is invisible to Vite's worker detection.
 * The TS side creates the Worker and the caller finishes the builder with
 * `.setDriver(WebWorkerSQLiteDriver(worker))` before `build()` — Room throws on `build()` without
 * a driver, so a forgotten driver fails loudly rather than silently.
 *
 * The file name convention (`"$databaseName.db"`) matches the former Compose/wasm web app, so the React app opens
 * the same OPFS file.
 */
// onDriverFallback is unused: the web has a single driver (WebWorkerSQLiteDriver over OPFS).
@Suppress("UNUSED_PARAMETER")
actual inline fun <reified T : RoomDatabase> getDatabaseBuilder(
    databaseName: String,
    noinline onDriverFallback: (Throwable) -> Unit,
): RoomDatabase.Builder<T> {
    return Room.databaseBuilder<T>(
        name = "$databaseName.db"
    ).setQueryCoroutineContext(Dispatchers.Default)
}
