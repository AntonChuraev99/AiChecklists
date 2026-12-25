---
title: "Web React SPA on a shared Kotlin/JS data library"
summary: "The React web app imports one KMP package built with the js target; it holds models, Room, sync, Cloud Function calls and every business rule, while TypeScript injects the browser services through typed ports."
date: 2026-11-18
type: decision
status: accepted
modules: [composeApp, core:common, core:datastore, core:auth, core:remoteconfig, feature:checklist, feature:user, feature:paywall, feature:aichat, feature:analyze, feature:create]
keywords: [web, react, kotlin-js, jsexport, room3, opfs, shared-library, firebase-js, vite]
project: gisti-checklists
---

# Web React SPA on a shared Kotlin/JS data library

> Объём: 714 слов — nine linked decisions plus the spike gate that unblocks phase 3.

**Summary:** the React SPA on `app.gisti-ai.com` imports one KMP package built with the `js` target. It owns the models, Room, Firestore sync, Cloud Function calls and every business rule, and Android runs the same code. TypeScript injects the browser services through typed ports. Status: **accepted** by the owner on 2026-11-18, including the Android side of §3.

## Problem / Context

Owner, 2026-11-04: a React SPA, with the data layer shared with Android ([task doc](../active/web-react-migration-2026-11-04.md)). Today no module has a `js` target, data code sits inside Compose feature modules and `composeApp`, and many limit, reminder and session rules exist only in ViewModels, some in three copies (inventory in the task doc). The data Koin modules need bindings from `composeApp` (`AiChatDispatcherModule.kt`, `platformModule`).

## Decision

1. **`js` (IR) target, not `wasmJs`.** The Compose wasmJs app compiles until cutover, then the target goes.
2. **Boundary.** Data and domain code moves out of the Compose feature modules into Compose-free `:feature:<x>:data` modules; modules that are already clean only gain `js`. A new `:shared` module (proposed name) holds the one data Koin graph, used by Android and iOS too, and the only JS export facade.
3. **Every rule becomes a shared use case that Android also calls**, extracted behaviour-preserving and pinned by tests with two different config values. Session orchestration (boot, registration, sign-in → link, sync, credits listener) and chat tool execution (`ToolCallDispatcherImpl`, with typed previews instead of `Res` strings) move into `:shared` too.
4. **Browser services are TypeScript ports.** The web app owns the npm `firebase` package, implements Kotlin-declared ports for Firestore, Auth, Remote Config, Storage, Analytics and the OPFS file cache, and passes in the SQLite worker. Kotlin implements the existing `FirestoreSyncDataSource`, `AuthProvider`, `RemoteConfigProvider` and `AnalyticsTracker` on top of them. Ktor, Room, preferences, sync and rules stay in Kotlin.
5. **The JS surface is a facade of plain DTOs:** arrays, epoch milliseconds as `number`, no `Long`. Suspend functions return a Promise, flows become a subscribe call that returns an unsubscribe function.
6. **Same origin, same local data:** the same SQLite worker and OPFS SAH-pool VFS, database file name, Room schema and `gisti_<name>` localStorage keys (`AppDatastore.wasmJs.kt`). Anonymous users keep their lists and device id. The `?clear-data` recovery comes along with the [corrupted-origin risk](../todos/2026-07-15-web-npe-signed-in-app-origin.md).
7. **Hosting unchanged:** the `checklists` worker serves the Vite build through Static Assets; `src/redirect.js` keeps the auth proxy, the App Links file and the redirects. The React app lives in a new top-level web directory. Local dev runs on port 9090, already allowed in `firebase-functions/cors.py`.
8. **Generated, not copied:** web i18n from `strings.xml`, CSS tokens from `Color.kt`. The domain returns typed results, never strings.
9. **No checkout on the web (D5, owner 2026-11-18).** The web Upgrade screen sends the user to Google Play, as today. The web reads Premium through the shared entitlement rule (`premium = revenueCat || firestore`); whether an Android purchase reaches its Firestore half for a signed-in web user is checked before the Upgrade screen is built.

## Why

Kotlin/Wasm exports only top-level functions with primitive types and is Beta; Kotlin/JS exports classes, enums and interfaces (source: kotlinlang.org/docs/wasm-js-interop.html, kotlinlang.org/docs/js-to-kotlin-interop.html). Room 3.0 and androidx.sqlite 2.7 support `js` (source: developer.android.com/jetpack/androidx/releases/room3). SAH-pool needs no COOP/COEP (source: sqlite.org/wasm/doc/trunk/persistence.md). `purchases-kmp` has no JS target (source: github.com/RevenueCat/purchases-kmp).

## Gate: spike before phase 3

A `js` target on the checklist data code plus a minimal facade; a bare Vite page lists checklists through the worker. Pass criteria:

1. The wasm app's existing OPFS database opens with its data intact.
2. The generated TypeScript declarations pass `tsc --strict` without hand edits.
3. The Kotlin bundle size is measured next to today's wasm download.
4. The Gradle library task, ESM output and Vite consumption work on Kotlin 2.4.21.
5. DataStore preferences-core resolves for `js`.

A failure on 1 means a data migration is designed first; on 2 or 4 the facade approach is reopened.

**Result, 2026-11-18: passed.** All five criteria hold; evidence and the size table are in the [task doc](../active/web-react-migration-2026-11-04.md) (section "Spike 3.0 — result").

## Alternatives rejected

- **Export from wasmJs** — no classes or collections.
- **Rules in Kotlin, data access in TypeScript** — sync twice; `mcp-server` already needs a byte-equality golden test to keep its TypeScript copy honest.
- **Rules enforced on the server** — latency, no offline; a later complement, not a replacement.
- **GitLive firebase-kotlin-sdk** — partial API coverage and a second Firebase version to keep aligned.

## Consequences

Phase 3 opens with Android-side refactoring, which is regression risk on the production app: every step ships with build, tests and a device smoke. Both web targets compile until cutover.
