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
| 3. Implementation | Spike gate → module split → rule extraction → web scaffold → screens (plan below) | in progress — 3.0 spike, 3.1a and 3.1b done 2026-11-18; web scaffold (3.3) WIP; next 3.2 |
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
path. Closed in 3.1a: `AppViewModel` pulling lifecycle into `core:common:api`, and the Room
database singleton reading the global `KoinPlatform`.

## Phase 3 plan

| Step | Content | Agents | Exit check |
|---|---|---|---|
| 3.0 Spike | ADR gate: `js` target on the checklist data code, a minimal facade, a bare Vite page | android-platform-expert, wasmjs-expert | The five pass criteria in the ADR |
| 3.1 Module split | Data and domain into Compose-free modules, the `:shared` Koin graph, `AppViewModel` moved | android-platform-expert, core-expert | Android and wasm build, all tests green, device smoke |
| 3.2 Rule extraction | The table above → shared use cases and one session coordinator; Android ViewModels call them | core-expert, feature-expert | Tests with two config values per gate; behaviour unchanged on the device |
| 3.3 Web scaffold | `js` target on the shared modules, port implementations, facade; a Vite + React 19 + TypeScript + Tailwind 4 app (router and other libraries picked after a WebSearch); TypeScript ports ported from `init.js.template`; token and i18n generators | wasmjs-expert, react-ui-expert | A preview deploy signs in and lists real data |
| 3.4 Screens | DESIGN_SPEC order: shell + Inbox → Project + details → chat + ⌘K → Create with AI → Upgrade (Android-only checkout, D5: first rework the dialog with `@design-expert` and check that an Android purchase shows as Premium for the same signed-in user on the web) → Today, Calendar, Projects, Templates, Settings, Updates, sign-in, mobile web | react-ui-expert | Playwright screenshot matrix (DESIGN_SPEC §12) |
| 4. Cutover | Preview soak, assets switch, deep-link redirect, removal of the `wasmJs` target and the Compose web code | — | Prod smoke; rollback = revert |

### Step 3.1 slices (2026-11-18)

Step 3.1 is cut into two slices. Each slice ends with the Android and wasm builds and all host tests green; the owner's device smoke closes the step.

| Slice | Content |
|---|---|
| 3.1a | `:feature:checklist:data` takes the checklist `data/`, `domain/`, the data Koin module and the Room schemas; `:shared` depends on it instead of compiling its sources; the Room singleton gets its logger from Koin; `AppViewModel` moves to `:core:common:mvi` |
| 3.1b | The other features in dependency order, then the `:shared` Koin graph (inventory below) |

Package names stay unchanged in both slices, so no consumer import changes. This includes `AppViewModel`, which keeps the `core.common.api` package inside `:core:common:mvi`. Renaming it would edit 49 files on a long-lived branch, and every `master` merge would then conflict and break new ViewModels coming from `master`.

3.1b inventory (2026-11-18):
- Already Compose-free, nothing to move: `feature:user`, `feature:aichat:api`, every `core/*` module. `feature:user` still depends on `core:datastore:impl`.
- Order: user → paywall → create, analyze, aichat. Create's domain uses paywall's domain, paywall uses user, aichat uses the checklist DAOs.
- `feature:paywall` → `:feature:paywall:data`. RevenueCat and Play Billing stay in the mobile source sets. `createPaywallRepository` (`PaywallRepositoryFactory.kt` in `feature/paywall/src/mobileMain`), `BillingPreCheckFactory.android.kt` and `PurchaseAnalyticsCollector.android.kt` read `GlobalContext` — the same blocker as the Room singleton. `PremiumEntryPoint` stays in the UI module because it uses Navigation 3 types from `core:navigation:api`.
- `feature:create` → `:feature:create:data`. `TemplatesRepositoryImpl` reads `files/templates.json` through Compose `Res.readBytes`; it gets a byte-source port that the UI module implements.
- `feature:analyze` and `feature:updatefeed` → data modules; `UpdateFeedDeepLinkHandler` stays in the UI module (Navigation 3). In `feature:sharing` only `ChecklistFormatter` is data; in `feature:voicecall` only `VoiceSessionGatewayImpl`.
- `feature:aichat:impl` → `:feature:aichat:data` (Ktor services, repositories, agent, the parked Layer 1 parser). `ChatDateFormatterImpl` and `ToolCallPreviewRenderer` use `Res` strings and stay in the UI module until 3.2 replaces them with typed previews (ADR §3).
- Clean `composeApp` data code — `sync`, the activation applier, `CsatManager`, `deeplink`, `ToolCallDispatcherImpl`, the data bindings of `AppModule.kt` and `aiChatDispatcherModule` (`AiChatDispatcherModule.kt`) — moves into `:shared`. `:shared` then gains Android and iOS targets and becomes the single data Koin graph. Platform bindings (`FirestoreSyncDataSource`, `AnalyticsTracker`, attachment ports) stay in the platform modules.
- Every Koin module that mixes `viewModel` / `viewModelOf` with data bindings is split; the ViewModel lines stay in the UI module.
- Left for 3.3: `js` actuals for the six wasm-only interop files (`AppDatastore`, Remote Config factory, Google auth provider, device id, file reader, audio bytes) and the `ktor-client-js` engine.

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
- Resolved in 3.1a: `:shared` no longer compiles the checklist sources a second time; it depends on `:feature:checklist:data`, which has its own `js` target, so a dependency without a `js` variant now breaks that module's own build.

## Next session — resume here

**Branch state (paused by the owner, 2026-11-18).** Commits: spike 3.0 (`66d81ae9`), 3.1a (`e753b327`), 3.1b (`0e131bf6`, full task gate READY: both review axes clean, smoke on Pixel 9 + emulator). Nothing is pushed. `master` had not moved on 2026-11-18; at the start of the next session run `git fetch origin master` and merge it in if it moved.

**Owner decisions for the rest of the run (2026-11-18):** do all remaining steps in one go; Claude drives the device smoke itself (on the emulator `Pixel_9` — the owner asked to move off the phone); the branch may be pushed for a preview deploy (3.3 exit check); cutover (phase 4, merge into `master` = production web deploy) is approved after a green 3.4.

**Work in progress at the pause (committed as a WIP checkpoint right after `0e131bf6`, unverified):**
- `web/**` (51 source files) and 11 EN `web_*` strings in `core/designsystem` `strings.xml` — the 3.3 web scaffold by react-ui-expert, stopped before its exit checks (it was about to run `typecheck`). Brief: TanStack Router 1.170.46, Base UI 1.9.0 + cmdk 1.1.1, Tailwind 4.3.4, `GistiStore` contract (`web/src/data/contract.ts`) + deterministic mock store, token and i18n generators, Vitest 5.1.0 + Playwright 1.64.1. Resume: finish it, run `npm --prefix web run build`, `typecheck`, the tests and the screenshot smoke, review the added strings.
- No Kotlin changes: the 3.2 run (core-expert, sub-steps 3.2a limit gates + 3.2b reminder scheduling) was stopped while still reading code.

**Next steps:** finish the web scaffold → 3.2a/b (core-expert) → 3.2c session coordinator + 3.2d chat typed previews (feature-expert) → 3.2 gate + emulator smoke → 3.3 Kotlin side (`js` targets on the data modules, the six `js` actuals, ports, facade) → 3.4 screens → cutover. When committing while `web/` is dirty, commit with a pathspec (`git commit -- . ':(exclude)web' …`) — the scaffold agent stages its own files.

Open inputs from 3.1b:
- On `js`, `getDatabaseBuilder` (`DatabaseBuilder.js.kt`) sets no driver: the caller adds `WebWorkerSQLiteDriver` with the Worker from TypeScript. `createChecklistDatabase` builds the database from `getDatabaseBuilder` alone, so the `:shared` Koin graph has to pass the Worker in as a port (ADR §4).
- The `js` attachment actuals in `core/common/api/src/jsMain` are stubs (`PlatformCapabilities.attachmentsSupported = false`); real ports come in 3.3.
- Step 3.1 changes the Android app, so each slice ends with a device smoke. 3.1a passed it on 2026-11-18 (Iterations below); 3.1b needs its own, including the home-screen widget and a firing reminder.
- `feature:home` `CaptureDockShoulderTest` has two failing cases (pixel assertions on the Inbox capture dock) that fail identically on a clean checkout of `770e2735`, before 3.1a; they are not part of this migration.

**Re-running the spike page** (OPFS is per origin, the SAH pool allows one tab):
1. `./gradlew :shared:jsBrowserProductionLibraryDistribution`
2. `npm --prefix web install` (first run only)
3. Stop the wasm dev server and close any wasm app tab on `localhost:9090`.
4. `npm --prefix web run dev` → `http://localhost:9090/` (port pinned with `strictPort` in `web/vite.config.ts`).

**Traps met in this worktree (2026-11-18):**
- A leftover Vite server binds `[::1]:9090` while the wasm webpack server binds `[::]:9090`, so both start and `localhost` reaches Vite: the page title reads "Gisti web spike" instead of the app. Check the listeners with `Get-NetTCPConnection -LocalPort 9090 -State Listen` and stop the stale one.
- `ast-index` in this worktree answers from the main checkout's index and does not see the branch (moved files show their old paths); search branch symbols with `Grep`.
- In Git Bash, `adb pull /sdcard/...` gets the path rewritten to a Windows path; write `//sdcard/...`.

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
- 2026-11-18 — step 3.1 cut into slices 3.1a and 3.1b; an Explore pass inventoried the other
  features (section "Step 3.1 slices").
- 2026-11-18 — 3.1a, android-platform-expert: `:feature:checklist:data` (android, iOS, wasmJs,
  js; Room KSP on all five) takes the checklist `data/`, `domain/`, both Koin data modules, their
  tests and the Room schemas. Everything moved with `git mv`, packages unchanged. `feature:checklist`
  keeps `ui/` and re-exports the data module through `api`, so its 12 consumers build unchanged.
  `:shared` depends on the module instead of compiling its sources. The Room database is now a Koin
  `single` with `AppLogger` injected; the global lazy that read `KoinPlatform` is gone. That holds
  one database per process because production starts one Koin application per process (`startKoin`
  behind a `GlobalContext` check, no component in its own process). `AppViewModel` moved to
  `:core:common:mvi` on the JetBrains `lifecycle-viewmodel`. `core:common:api` dropped both
  lifecycle-compose artifacts and declares `core-ktx` `compileOnly`, because `toUri()` and
  `FileProvider` used to come through them. Two source edits beyond build files: `toChecklistSafe`
  became public for the facade, and `ChipDisplayFormatter` copies `timeMinutes` into a local `val`
  (no smart cast across modules). Checks: Android debug assemble, wasm distribution (the worker sync
  task now runs from the new module), `:shared` library + `vite build` + `tsc`, schema files
  unchanged. Host tests: 3167, two failing in `feature:home` `CaptureDockShoulderTest`; the same two
  fail with the same pixel values on a clean checkout of `770e2735`, so they predate the split. iOS
  not compiled (Windows host).
- 2026-11-18 — 3.1a runtime check: the wasm dev server on :9090 booted Inbox through the new Koin
  graph and opened the existing OPFS database with the spike's checklists; no Koin or Room error in
  the console.
- 2026-11-18 — 3.1a device smoke on a Pixel 9 (debug build, `install -r`, existing data): cold
  start, Inbox, Projects, a checklist's details, Calendar and the AI chat sheet open with the user's
  data. No Koin or Room error in logcat; one Koin start per process; the bundled SQLite loaded with
  no fallback; the app keeps a single `ChecklistDatabase.db`. The home-screen widget and a firing
  reminder were not exercised.
- 2026-11-18 — owner: run all remaining steps in one go, including cutover; Claude drives the device
  smoke itself; the branch may be pushed for a preview deploy.
- 2026-11-18 — 3.1b, android-platform-expert: new data modules `:feature:paywall:data`,
  `:feature:create:data`, `:feature:analyze:data`, `:feature:updatefeed:data`, `:feature:aichat:data`
  (UI modules re-export them with `api`); `ChecklistFormatter` went into `:feature:checklist:data`,
  `VoiceSessionGatewayImpl` into `:feature:aichat:data`. 19 Compose-free `composeApp` files moved into
  `:shared` (`appMain` source set: android, iOS, wasmJs); `sharedDataModule` is the single data graph,
  each `<x>FeatureModule` keeps UI bindings and includes its data module. Paywall `GlobalContext`
  readers replaced by Koin (`paywallPlatformModule()`, `PlayStoreVersionProvider`); templates read
  through the `TemplatesJsonSource` port; the `js` SQLite Worker reaches Room through
  `ChecklistDatabaseDriverPort`. **Deviation:** only `:feature:updatefeed:data` has a `js` target —
  the other data modules depend on the six wasm-only `expect` declarations whose `js` actuals are
  3.3 work, so their `js` target moves to 3.3. Checks: Android assemble, wasm distribution, `:shared`
  JS library + `vite build` + `tsc`, 3167 host tests with only the two known
  `CaptureDockShoulderTest` failures, schemas unchanged. No Koin `verify()` test exists.
- 2026-11-18 — best-practices-scout, web stack (versions published ≤ 2026-11-04): TanStack Router
  1.170.46, Tailwind 4.3.4, Base UI 1.9.0 + cmdk 1.1.1, own typed i18n generator on
  `Intl.PluralRules`, `useSyncExternalStore` over the facade instead of TanStack Query, firebase
  13.2.0 with `signInWithPopup` on the same-origin `authDomain`, Vitest 5.1.0, Playwright 1.64.1.
- 2026-11-18 — 3.1b smoke. Pixel 9: cold start, Inbox, Calendar, Projects, details, paywall with
  the RevenueCat price, chat, Updates; the reminder alarm fired, but the app's notifications are off
  in the phone's system settings (`importance=NONE`). Emulator `Pixel_9`: widget added, check-off from
  the widget written (1/4), reminder notification shown, Templates loaded through
  `TemplatesJsonSource`; no Koin error in logcat. wasm on :9090 boots; its Firestore
  `Missing or insufficient permissions` on the credits listener also appears on production, so it
  predates 3.1b.
- 2026-11-18 — the usage limit paused the 3.1b task gate and the web scaffold agent; both resumed
  from their saved state once the limit reset. The 3.1b diff is reviewed on its own paths
  (`git diff --cached -M 57dc12cf -- . ':(exclude)web'`), separately from the web scaffold.
- 2026-11-18 — 3.1b task gate (full): Standards and Spec review clean (Koin load order checked
  against koin-core 4.2.2 `flatten`: the platform `AppLogger` still overrides the common one; no
  duplicate singletons; `PlayStoreVersionProvider` is passed in production). Committed as
  `0e131bf6`. 3.2a/b started with core-expert.
- 2026-11-18 — owner paused the run: both agents stopped (3.2 had written nothing yet); the web
  scaffold committed as a WIP checkpoint; resume point in "Next session — resume here".
