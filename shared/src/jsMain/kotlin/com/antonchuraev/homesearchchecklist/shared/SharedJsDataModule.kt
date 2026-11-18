package com.antonchuraev.homesearchchecklist.shared

import androidx.sqlite.driver.web.WebWorkerSQLiteDriver
import com.antonchuraev.homesearchchecklist.feature.checklist.di.ChecklistDatabaseDriverPort
import com.antonchuraev.homesearchchecklist.feature.checklist.di.checklistFeatureModule
import org.koin.core.module.Module
import org.koin.dsl.module

/**
 * The `js` data Koin graph of the React web app, as far as step 3.1b goes: the checklist data module
 * plus the SQLite Worker port (ADR 2026-11-18 §4). `getDatabaseBuilder` sets no driver on `js`;
 * TypeScript creates the sqlite-wasm [worker] (so Vite can detect and bundle it) and passes it in
 * here, and `checklistFeatureModule` builds THE database with it.
 *
 * Step 3.3 adds the rest: `js` targets on the other data modules, the TypeScript ports
 * (attachments, Firestore, auth, analytics) and a facade that starts Koin from this module instead
 * of building the database itself (`GistiChecklistStore`, the spike facade, still does).
 */
fun sharedJsDataModule(worker: org.w3c.dom.Worker): Module = module {
    includes(checklistFeatureModule)
    single<ChecklistDatabaseDriverPort> { ChecklistDatabaseDriverPort { WebWorkerSQLiteDriver(worker) } }
}
