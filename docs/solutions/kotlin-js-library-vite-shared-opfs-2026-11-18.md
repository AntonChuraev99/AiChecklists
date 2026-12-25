---
title: "Kotlin/JS library from KMP consumed by Vite, reading the wasm app's OPFS database"
summary: "A `js` IR library (ESM + .d.mts) from a KMP module is imported by a Vite page through an alias; the TS side creates the sqlite-wasm worker, so the page opens the same OPFS Room database as the wasm app on the same origin."
date: 2026-11-18
type: pattern
modules: [shared, core/common/api, core/auth/api, feature/checklist]
keywords: [storage, kotlin-js, JsExport, vite, room3, opfs-sahpool, WebWorkerSQLiteDriver, d.mts, wasmjs, web]
project: Checklists
---

# Kotlin/JS library from KMP consumed by Vite, sharing the wasm app's OPFS database

**Суть:** build the library with `:shared:jsBrowserProductionLibraryDistribution`, alias `gisti-shared` to its `.mjs` in `web/vite.config.ts`, and create the SQLite `Worker` in TypeScript, passing it into the `@JsExport` facade. The page sees the wasm app's data only on the same scheme, host and port, with the wasm tab closed.

## Проблема / Контекст

Spike 3.0 of the [web React ADR](../decisions/2026-11-18-web-react-shared-kotlin-js-library.md): prove that a React app can import the Kotlin data layer as one ESM package and keep the wasm app's local data. Results per criterion live in the [task doc](../active/web-react-migration-2026-11-04.md).

## Решение

- `shared/build.gradle.kts`: `js { outputModuleName.set("gisti-shared"); browser(); binaries.library(); useEsModules(); generateTypeScriptDefinitions() }`. Room KSP for `js` (`add("kspJs", libs.room3.compiler)`) runs in `:feature:checklist:data` since step 3.1a; `:shared` only depends on that module. Output: `shared/build/dist/js/productionLibrary/`, one `.mjs` per klib plus the declarations file `gisti-shared.d.mts` — point TypeScript at that name.
- `suspend fun` in an `@JsExport` class exports as `Promise<T>` on Kotlin 2.4.21 with no compiler flag, but the feature is Experimental since Kotlin 2.3 (source: kotlinlang.org/docs/whatsnew23.html); `promise {}` wrappers give the same TypeScript shape.
- `getDatabaseBuilder` on `js` sets no driver; the facade adds `WebWorkerSQLiteDriver(worker)` and finishes through `ChecklistDatabase.getRoomDatabase` — same file and migrations as the wasm app.
- `web/src/main.ts` creates the worker literally: `new Worker(new URL('../../sqlite-wasm-worker/worker.js', import.meta.url), { type: 'module' })`; `vite.config.ts` dedupes and excludes `@sqlite.org/sqlite-wasm`.
- `web/tsconfig.json` maps `gisti-shared` to the `.d.mts` through `paths` and keeps `skipLibCheck: false`.
- To read the wasm app's data: stop the wasm dev server, then `npm --prefix web run dev` — `vite.config.ts` pins port 9090 with `strictPort`, the wasm app's origin.

## Почему именно так

A worker created inside Kotlin `js()` resolves its URL against the library file, and Vite does not detect it. An alias keeps Vite from pre-bundling the library, so a Gradle rebuild needs no `--force`. Room requests WAL on the web, and opfs-sahpool keeps `delete` without an error.

## Связанные файлы

- `shared/build.gradle.kts`
- `shared/src/jsMain/kotlin/com/antonchuraev/homesearchchecklist/shared/GistiChecklistStore.kt`
- `core/common/api/src/jsMain/kotlin/com/antonchuraev/homesearchchecklist/core/common/api/DatabaseBuilder.js.kt`
- `web/vite.config.ts`, `web/src/main.ts`, `web/tsconfig.json`
- `sqlite-wasm-worker/worker.js`
