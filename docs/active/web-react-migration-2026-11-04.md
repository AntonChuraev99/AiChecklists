# Web — React migration and web-native redesign

**Статус:** In Progress
Started 2026-11-04 · branch `worktree-web-react-redesign`

## Goal

Move the Gisti web APP (`app.gisti-ai.com`) from the Compose wasmJs canvas (Skiko) to a
client-rendered React front end. The app UI is redesigned to web layout standards, not ported
screen-for-screen from Android.

What the migration buys now that SEO is out: web-native layout (sidebar, side panels, hover and
keyboard), a real DOM (text selection, browser find, accessibility, autofill, extensions) and a
start-up without downloading and booting the wasm runtime.

**Out of scope (owner, 2026-11-04):** the public pages — landing, `/checklists/` gallery,
category and template pages, `/hi/` mirror, `/mcp` — already exist, are designed and work.
They are not redesigned. **No SEO work in this migration**: template SEO is already served by
the static gallery; the app stays `noindex`. So server-side rendering is NOT a requirement — the
app is a client-rendered React SPA; Node is build tooling unless phase 2 finds another reason
for a server.

## Decisions (owner, 2026-11-04)

1. **Stack:** JS + React, client-rendered SPA (no SSR); Node.js as tooling.
2. **The data layer stays SHARED with the Android app.** It is extracted into a Kotlin
   Multiplatform library (domain models, repositories, sync, business rules, limits) and
   compiled to a JS package; the React site imports that package instead of re-implementing
   the data layer in TypeScript. One source of truth for rules such as free limits, fills,
   reminders and sync, so web and Android cannot drift.
3. **Design first** — done: the app design below is approved.

## Approved design (owner, 2026-11-04)

Spec: [`docs/designs/web-react-2026-11-04/DESIGN_SPEC.md`](../designs/web-react-2026-11-04/DESIGN_SPEC.md)
(app sections are binding; public-page sections are a round-1 record only). The prototype lives
on a private claude.ai design canvas — its link is in the project memory note
`web-react-redesign-2026-11-04`, not in this public repo. Its `.dc.html` boards and
`gisti-tokens.css` are the visual reference for implementation.

Approved screens:

| Screen | Route | Essentials |
|---|---|---|
| Inbox | `/inbox` | Left sidebar nav (Inbox, Today, Calendar, Projects, Templates, Settings); top bar with ⌘K search, credits chip, Create with AI, Ask Gisti; sections Overdue / Today / Upcoming / Anytime with open-task counters; rows show read-only indicators only |
| Project + task details | `/p/{id}/t/{taskId}` | Folders, inline "Add task", completed section separated and collapsed, fill switcher; right side panel = full v1 `ItemDetailsSheet` fields (note, reminder + repeat, priority/star, attachments, move to project, delete) + "Ask Gisti about this task" |
| AI chat | docked right panel | The list updates beside the chat while it acts; actions live inside the reply bubble (Cancel as a ghost chip in the same row) |
| Create with AI | `/create?source=…` | Dialog with six sources as vertical tabs (Photo, PDF, Text, Link, Voice, File); credit cost visible; the Create button is the view's only AI-gradient element |
| Upgrade / paywall | `/upgrade` | Free vs Premium, Premium marked by a primary border (no gradient). **D5 = Android-only:** no checkout, no trial button and no Restore purchases on the web — the dialog sends to Google Play and is reworked with `@design-expert` before step 3.4 |
| Mobile web (<640px) | — | Same as Android redesign B: warm-sand bottom plate with the Ask pill (attach, label, mic, call) over Inbox · Calendar · Projects · Overview |

Design rules carried into code:
- Palette values from the shipped `Color.kt` (warm sand), token NAMES from the Gisti design system.
  The Gisti DS artifact still holds the older cream/white values and needs a re-sync.
- Generate the web tokens from `core/designsystem` rather than copying them by hand, so web and
  Android cannot drift again.
- App zone font: system-ui stack (+ Noto Sans Devanagari), as in the DS.

Design decisions (owner, 2026-11-18):

| # | Question | Decision |
|---|---|---|
| D1 | Palette: shipped sand vs DS cream/white | Sand; re-sync the DS artifact |
| D3 | Sidebar tone: chrome sand vs page tone + hairline | Chrome sand |
| D4 | Desktop chat: docked panel + ⌘K / palette only / full `/chat` page | Docked panel + ⌘K |
| D5 | Paying on the web: web billing vs Android-only | **Android-only, as today** — the web Upgrade screen sends to Google Play; no checkout on the web |
| D6 | Chat send key | Enter sends, Shift+Enter new line |
| D7 | White label on the AI-gradient button (contrast) | 18px Bold label + darker gradient start |

## Phases

| Phase | Content | Status |
|---|---|---|
| 1. Design | DESIGN_SPEC + canvas prototype of the app, owner review | done (approved 2026-11-04) |
| 2. Architecture | Shared data library: module boundary, JS export surface, target, persistence and Firebase on the web, hosting | done (approved 2026-11-18) — [ADR](../decisions/2026-11-18-web-react-shared-kotlin-js-library.md) |
| 3. Implementation | Spike gate → module split → rule extraction → web scaffold → screens (plan below) | in progress — 3.0 spike passed 2026-11-18; next 3.1 |
| 4. Cutover | Replace the wasmJs app on `app.gisti-ai.com` | pending |

## Phase 2 — answers

Decisions and sources: [ADR 2026-11-18](../decisions/2026-11-18-web-react-shared-kotlin-js-library.md).

| Question | Answer |
|---|---|
| Kotlin target, `suspend` / `Flow` | `js` (IR). A facade of plain DTOs; Promise for suspend, subscribe/unsubscribe for flows. Native suspend export stays off (Experimental) |
| Local persistence | Room 3 on `js` through the same SQLite worker and the same OPFS database file; same `localStorage` keys, so local data and the device id survive the cutover |
| Firebase on the web | npm `firebase` lives in the React app and is injected into Kotlin through typed ports |
| Hosting | Unchanged: `checklists` worker, Static Assets, `src/redirect.js` (auth proxy, App Links), `authDomain` = `app.gisti-ai.com` |
| Deep links | The router maps `/?g=create&template=<slug>&utm_*` to `/templates/{slug}?use=1`, keeping `utm_*` (DESIGN_SPEC §1) |

### Rules to extract (code map 2026-11-18)

They live in ViewModels today; each becomes one shared use case that Android calls too (ADR §3).

| Rule | Where it lives now |
|---|---|
| List-count and weekly gates | `MainScreenViewModel`, `CreateChecklistViewModel` |
| Fill limit | `ChecklistDetailViewModel` |
| One-shot reminder Free limit (a literal, no Remote Config key) | `ChecklistDetailViewModel`, `InboxViewModel`, `CreateChecklistViewModel` |
| Recurring reminder gate | `ChecklistDetailViewModel`, `CreateChecklistViewModel`, `DraftDueController` |
| Attachment limit | `ChecklistDetailViewModel` (its fallback constant is also read by `ChecklistDetailScreen`), `InboxViewModel`, `ToolCallDispatcherImpl` |
| Reminder scheduling | `ChecklistDetailViewModel`, `InboxViewModel`, `TodayViewModel`, `CreateChecklistViewModel`, `composeApp/src/commonMain/kotlin/com/antonchuraev/homesearchchecklist/activation/ActivationReminderApplier.kt` |
| Sync triggers, session restore, credits listener | `MainScreenViewModel`, `App.kt` |
| Boot: registration, server sync, Remote Config fetch | `SplashViewModel` |
| Google sign-in → link account | `App.kt`, `MainScreenViewModel` |
| Out-of-credits handling | `ChatViewModel` |

Other blockers for a Compose-free package: `TemplatesRepositoryImpl` reads a Compose resource;
`ChatDateFormatterImpl` and `ToolCallPreviewRenderer` put `Res` strings on the chat tool-execution
path; `AppViewModel` in `core:common:api` pulls in lifecycle; the Room database singleton reads the
global `KoinPlatform`.

## Phase 3 plan

| Step | Content | Agents | Exit check |
|---|---|---|---|
| 3.0 Spike | ADR gate: `js` target on the checklist data code, a minimal facade, a bare Vite page | android-platform-expert, wasmjs-expert | The five pass criteria in the ADR |
| 3.1 Module split | Data and domain into Compose-free modules, the `:shared` Koin graph, `AppViewModel` moved | android-platform-expert, core-expert | Android and wasm build, all tests green, device smoke |
| 3.2 Rule extraction | The table above → shared use cases and one session coordinator; Android ViewModels call them | core-expert, feature-expert | Tests with two config values per gate; behaviour unchanged on the device |
| 3.3 Web scaffold | `js` target on the shared modules, port implementations, facade; a Vite + React 19 + TypeScript + Tailwind 4 app (router and other libraries picked after a WebSearch); TypeScript ports ported from `init.js.template`; token and i18n generators | wasmjs-expert, react-ui-expert | A preview deploy signs in and lists real data |
| 3.4 Screens | DESIGN_SPEC order: shell + Inbox → Project + details → chat + ⌘K → Create with AI → Upgrade (Android-only checkout, D5: first rework the dialog with `@design-expert` and check that an Android purchase shows as Premium for the same signed-in user on the web) → Today, Calendar, Projects, Templates, Settings, Updates, sign-in, mobile web | react-ui-expert | Playwright screenshot matrix (DESIGN_SPEC §12) |
| 4. Cutover | Preview soak, assets switch, deep-link redirect, removal of the `wasmJs` target and the Compose web code | — | Prod smoke; rollback = revert |

### Spike 3.0 — result (2026-11-18): gate passed

All five ADR criteria pass, so the facade approach stands and no data migration is needed.

| # | Criterion | Result | Evidence |
|---|---|---|---|
| 1 | The wasm app's OPFS database opens with its data intact | pass | Same origin `localhost:9090`, one Playwright context, anonymous user. The wasm app created two template checklists with 18 items each. The Vite page then listed both plus the system Inbox, and the wasm app reopened afterwards with the data unchanged. Room ran no migration (`user_version` 19, identity hash accepted) |
| 2 | Generated declarations pass `tsc --strict` unedited | pass | `tsc --noEmit -p web/tsconfig.json` with `strict: true`, `skipLibCheck: false` exits 0 on TypeScript 7.0.2 and 6.0.3; a negative control file produces the three expected type errors, so the types are not `any` |
| 3 | Kotlin bundle size next to today's wasm download | measured | Table below |
| 4 | Gradle library task, ESM output and Vite consumption on Kotlin 2.4.21 | pass | `:shared:jsBrowserProductionLibraryDistribution` writes ESM `.mjs` plus `gisti-shared.d.mts`; `vite` dev, `vite build` and `vite preview` all serve the list |
| 5 | DataStore preferences-core resolves for `js` | pass | `stringPreferencesKey` compiles in `shared/src/jsMain` |

Size, bytes (raw / gzip -9 / brotli; source: `ls -l web/dist/assets` and `gzip -9 -c … \| wc -c` for the first two columns, brotli figures from the wasmjs-expert run; the gzip of the production files is from the same run):

| Asset | raw | gzip | brotli |
|---|---|---|---|
| Vite: Kotlin + page chunk | 467,455 | 124,091 | 101,831 |
| Vite: worker | 220,147 | 65,125 | 56,687 |
| Vite: `sqlite3.wasm` | 879,084 | 406,480 | 352,905 |
| Production `app.gisti-ai.com`: app wasm + skiko wasm + JS and HTML | 23,955,194 | 7,273,201 | 5,345,707 |

The Kotlin chunk is dominated by Room runtime, coroutines and the stdlib. The Compose runtime that `core:common:api` drags in is tree-shaken to zero bytes by Vite.

Findings for the next steps:
- Room asks for `PRAGMA journal_mode = WAL` on the web (source: `?trace-sql` log of the spike page, the Room/SQLite pragma name); the SAH-pool VFS silently keeps `delete`. No error, no action needed.
- The declarations file is `gisti-shared.d.mts` — point TypeScript at that name.
- The spike facade exports `suspend` natively, and on 2.4.21 that compiles without a compiler flag. Kotlin 2.3 introduced it as Experimental (source: kotlinlang.org/docs/whatsnew23.html) and no release note marks it stable, so the Phase 2 answer above stands: 3.3 writes `promise {}` wrappers unless the Kotlin docs by then call the feature stable. The TypeScript shape (`Promise<T>`) is the same either way, so the gate result does not depend on it.
- Both web apps open one database file, and `ChecklistDatabase.getRoomDatabase` allows destructive fallback. A `:shared` build older than the wasm app's schema would wipe the local data on open, so `:shared` and the wasm app must ship the same schema version until cutover.
- Not verified: `subscribeChecklists` re-emitting after a write, because the facade has no write method and a second tab on the same origin cannot hold the SAH pool. It is checked when 3.3 adds the first write.
- `subscribeChecklists` only logs a flow error; the real facade in 3.3 needs an error callback so the UI can tell the user.
- `npm audit` reports a high-severity ReDoS in `picomatch` under Vite (dev dependency only); the forced fix would downgrade Vite to 6.2.7, so it is left as is.
- Until 3.1, `:shared` compiles the `feature:checklist` `data/` and `domain/` sources a second time; a change there that adds a dependency without a `js` variant breaks only `:shared:compileKotlinJs`.

## Next session — resume here

**Branch state (2026-11-18).** The spike is committed on `worktree-web-react-redesign` (commit `66d81ae9`, gate passed with one warning: merging into `master` triggers the production web deploy). By the owner's decision the branch is NOT merged into `master` yet: step 3.1 continues in this same branch and worktree. The local commits were not pushed to `origin` on 2026-11-18.

**Next step: 3.1 module split** (agents and exit check in the Phase 3 plan table). Inputs from the spike:
- `shared/build.gradle.kts` reads `feature/checklist/src/commonMain/kotlin` through `kotlin.srcDir` with an include filter for `data/**` and `domain/**`. 3.1 moves that code into a Compose-free module and replaces the source-directory reference with a project dependency.
- `core:common:api` commonMain depends on `lifecycle-runtime-compose` and `lifecycle-viewmodel-compose` because `AppViewModel` lives there; moving `AppViewModel` (already in the 3.1 row) takes Compose off the shared path.
- On `js`, `getDatabaseBuilder` (`DatabaseBuilder.js.kt`) sets no driver: the caller adds `WebWorkerSQLiteDriver` with the Worker from TypeScript. The `:shared` Koin graph must take the Worker as a port (ADR §4), and the Room singleton must stop reading the global `KoinPlatform` (blocker listed above).
- The `js` attachment actuals in `core/common/api/src/jsMain` are stubs (`PlatformCapabilities.attachmentsSupported = false`); real ports come in 3.3.
- 3.1 changes the Android app: its exit check needs a device smoke, which the owner runs.

**Re-running the spike page** (OPFS is per origin, the SAH pool allows one tab):
1. `./gradlew :shared:jsBrowserProductionLibraryDistribution`
2. `npm --prefix web install` (first run only)
3. Stop the wasm dev server and close any wasm app tab on `localhost:9090`.
4. `npm --prefix web run dev` → `http://localhost:9090/` (port pinned with `strictPort` in `web/vite.config.ts`).

## Iterations

- 2026-11-04 — worktree created; knowledge scan done; design canvas started with the Gisti
  design system.
- 2026-11-04 — design-expert: round 1 → `docs/designs/web-react-2026-11-04/DESIGN_SPEC.md` + 10 canvas
  boards (5 public, 5 app). Palette taken from shipped `Color.kt` (warm sand), not from the stale
  Gisti DS artifact (cream/white). 8 open decisions sent to the owner.
- 2026-11-04 — owner: public pages already exist and work → removed Landing / Gallery / Template
  boards from the canvas; Pricing kept as the in-app Upgrade screen. Scope = the app only; no SEO,
  no SSR.
- 2026-11-04 — owner approved the six app screens. Next session: phase 2 (architecture), then
  implementation.
- 2026-11-18 — master merged into the branch. Phase 2: code map, docs scan and primary-source
  research → [ADR](../decisions/2026-11-18-web-react-shared-kotlin-js-library.md) proposed. Found
  that Room 3 supports `js` and that wasmJs cannot export classes, which settled the target; found
  the rules that live only in ViewModels (table above).
- 2026-11-18 — owner approved the ADR, including moving the rules out of the Android ViewModels;
  D5 = Android-only checkout; D1, D3, D4, D6, D7 accepted as recommended. Next: spike 3.0.
- 2026-11-18 — spike 3.0, android-platform-expert: a `:shared` module with a `js` target compiles
  the `data/` and `domain/` packages of `feature:checklist` from their own source directory (no
  copy; `feature:checklist` gets no `js` target, so its Compose UI is not compiled for JS);
  `core:common:api` and `core:auth:api` gain `js`, with six `jsMain` actuals in `core:common:api`.
  The `@JsExport` facade `GistiChecklistStore(worker)` exposes `listChecklists()` and
  `subscribeChecklists(cb)`. `suspend` exports as `Promise` on Kotlin 2.4.21 without a flag.
  `:shared:jsBrowserProductionLibraryDistribution` writes ESM `.mjs` and `gisti-shared.d.mts`
  (criterion 4, Gradle part: pass); `stringPreferencesKey` compiles for `js` (criterion 5: pass).
  Android assemble, wasm compile and 330 host tests stay green. Found: `core:common:api` pulls the
  Compose runtime into the JS bundle through its lifecycle-compose dependencies.
- 2026-11-18 — spike 3.0, wasmjs-expert: a bare Vite + TypeScript page in `web/` creates the
  same `sqlite-wasm-worker/worker.js` on the TypeScript side and reads the wasm app's OPFS
  database on the same origin; criteria 1–4 pass, size measured (result above). Next: step 3.1.
- 2026-11-18 — task gate (full): diff review found two Spec gaps, both fixed: `web/` was not
  pinned to port 9090 (another origin opens an empty database), and the notes contradicted the
  Phase 2 answer on native `suspend` export (the Phase 2 answer stands). Committed as `66d81ae9`.
- 2026-11-18 — owner: no merge into `master` now; step 3.1 continues in this branch.
