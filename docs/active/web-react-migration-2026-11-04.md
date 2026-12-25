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
| 3. Implementation | Spike gate → module split → rule extraction → web scaffold → screens (plan below) | in progress — 3.0 spike, 3.1a and 3.1b done 2026-11-18; `master` merged and web scaffold (3.3, React side on the mock store) done 2026-12-11; 3.2a–d, 3.3a–b, 3.4 W1/W2 done 2026-12-11 |
| 4. Cutover | Replace the wasmJs app on `app.gisti-ai.com` | done — React live on prod 2026-12-25 (PR #104); the `wasmJs` target and the Compose web code removed 2026-12-25 (branch `worktree-remove-wasmjs-target`) |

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

**2026-12-25 — cutover.** The owner said to ship. Telegram Stars backend deployed first, in order: worker `gisti-telegram`, then `telegram_bot_internal` and `get_credits_info` (Cloud Run revisions serve 100%, `get_credits_info` returns `telegram_premium_price_stars`). Master with #103 (one reminder count) merged in: the shared `ReminderLimitGate` and the web usage number now read `countRemindersUnderFreeLimit()`, the same count as the Android screens; the gate's test fake answers list repeats instead of refusing them, new test `reminder_listRepeats_shareTheCeiling`. Merged to `master` as PR #104. **Next action:** check `app.gisti-ai.com` after the Workers Build, then the "Left after the cutover merge" list below.

**Branch state (2026-12-11 evening).** Everything is committed and pushed (`ed77fab9` feat, merge of `master` `85affb9d`, review fixes `664718d1`); the Cloudflare preview build of the branch runs the new `.cloudflare/build.sh`. Steps 3.2a–d, 3.3a, 3.3b, 3.4 W1/W2 and the hosting switch (3.3c without the wasm removal) are done — see Iterations. The React app runs on the Kotlin store by default and was checked live on :9090 against Firebase and the Cloud Functions.

**Owner decisions (2026-12-11):** finish in this session so the site is ready to publish; the wasm web app has no users and may be switched off and dropped; Cloudflare builds and deploys the new app (both Workers Builds triggers run `.cloudflare/build.sh` — no dashboard change). Claude drives the smoke on the emulator `Pixel_9`; merge into `master` = production web deploy, done after `/task-gate` and the owner's confirmation.

**Left after the cutover merge:** (1) a separate PR that removes the `wasmJs` target and the Compose web code (kept in this MR so a rollback is one revert of `build.sh` + `wrangler.jsonc`), plus the dead `/composeResources/` branch and the "Compose/Skiko canvas" wording in `src/redirect.js`, and the 11 legacy `web_*` keys moved from `strings.xml` to `strings_web.xml`; (2) a real Google sign-in on the production origin (auth proxy `/__/auth/*`), a successful AI turn and a Telegram link — need a person; (3) web gaps from 3.3b (attachments, several photos, link `focus`, repeat expansion in Calendar); (4) emulator smoke of the 3.2 changes on Android (the emulator was closed for low memory — ask before restarting it); (5) `strings_web.xml` exists only in `values/` — the web-only strings show in English on the RU and HI interface until `values-ru` / `values-hi` copies exist; (6) Google sign-in on the `*.workers.dev` preview host is not expected to work (not a Firebase authorized domain) — verify sign-in on `app.gisti-ai.com` after the merge.

**Open owner questions** ((a), (f) and (g) are closed: since 1.28.0 one limit covers one-shot and recurring reminders, `ReminderLimitGate`): (b) Upgrade Q1–Q4 taken at the designer's recommendation; the official Play badge needs the owner to accept the partner-hub terms; (c) `login_*` events only from the home path (3.2c, kept); (d) `web/e2e/scaffold.spec.ts:18` expects the legacy gallery link to stay on the template page, the app now creates the list and opens `/p/<id>` — the new expectation needs the owner's word; (e) template icons show the first letter, not the real icon. <!-- docs-leak-scan: reviewed — line numbers and question ids, no metrics -->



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
- 2026-12-11 — `master` merged (20 commits incl. Kotlin 2.5 / CMP 1.13 / AGP 9.5, credits-only
  gate, background Analyze, Gemini Live voice, Telegram), merge commit `8df9268f`.
  android-platform-expert resolved 20 conflicts: master files added inside moved directories
  stay in the data modules (none uses Compose or `Res`); new data bindings
  (`StoreEntitlementSource`, `AiActionCostProvider`, `LiveVoiceToolExecutor`,
  `AgentRequestContextProvider`) went to the data modules, ViewModels stay in the UI modules;
  the 8 branch-created modules moved to the `compileSdk { minorApiLevel }` DSL;
  `kotlin-js-store/yarn.lock` refreshed; `AnalysisJob.kt` moved to `:feature:analyze:data`.
  Android debug, wasmJs compile, `:shared` js library green; 3747 host tests, 0 failed (the two
  `CaptureDockShoulderTest` cases now pass). Left in UI / composeApp for later steps: the
  background-analysis job (its notifications use `Res`), `telegramModule` (mixes data and
  `TelegramViewModel`), `MilestoneReviewTrigger`. Emulator smoke (Pixel_9 AVD, debug): cold
  start, Inbox, Analyze by link ran to a 6-item checklist through the background job, the voice
  call screen and the chat sheet opened; no Koin error in logcat. The Live call itself failed on
  App Check 403 (emulator attestation), not on DI.
- 2026-12-11 — react-ui-expert finished the 3.3 web scaffold exit checks: `typecheck`, `build`,
  44 Vitest tests and 21 Playwright cases (shell + Inbox at 1440 / 390, light / dark, `hi`, 200%
  zoom, four routing scenarios) green; `npm audit` 0. One fix: `web/tsconfig.node.json` needs the
  DOM lib for Playwright types. Screenshot baselines stay local (root `.gitignore` drops `*.png`,
  baselines are win32-only). The scaffold still differs from DESIGN_SPEC §3/§6 (one temporary
  frame instead of three shells, Inbox and Create are stubs); step 3.4 replaces them.
- 2026-12-11 — 3.2a, core-expert: limit gates moved to `:feature:paywall:data`
  (`domain/gate/`: `ChecklistLimitGate`, `OneShotReminderLimitGate`, `AttachmentLimitGate`, one
  RC reader per key shared with `GetUserLimitsUseCase`). `MainScreenViewModel`,
  `CreateChecklistViewModel`, `ChecklistDetailViewModel`, `InboxViewModel`, `DraftDueController`,
  `ChecklistDetailScreen` and `ToolCallDispatcherImpl` call them; five local limit literals
  removed. Behaviour change: the chat's attachment limit and the item sheet's add buttons now read
  `max_attachments_per_item_free` instead of a hard-coded 3 (same result while RC = 3). 25 new
  tests with two config values per gate; 3772 host tests, 0 failed; Android, wasm and `:shared`
  js green. For `js` in 3.3: `core:remoteconfig:api`, `feature:user`, `core:datastore:api` and
  then `feature:paywall:data` need a `js` target. Open product question:
  `openItemCreateRepeatSheet` gates the *recurring* sheet of a new item by the *one-shot* count
  (kept as is).
- 2026-12-11 — 3.2b, core-expert: `ReminderCoordinator` (`:feature:checklist:data`,
  `domain/reminder/`) owns every write-then-arm / disarm sequence; `firstRepeatTriggerAt` replaces
  four copies of the first-trigger rule. Detail, Inbox, Today, Create and
  `ActivationReminderApplier` call it; the ViewModels keep the scheduler only for permission and
  settings queries. 20 new tests (call order asserted through a shared log); 3792 host tests, 0
  failed; Android, wasm, `:shared` js green. Kept as is, suspicious: quick-add in Today and Inbox
  can arm a repeat alarm the row does not carry; deleting a checklist cancels only its own alarms,
  not its tasks'. For `js` in 3.3: a no-op `ChecklistReminderScheduler` (web reminders are
  delivered server-side from the synced fields).
- 2026-12-11 — owner: the wasm web app has no users, so it can be switched off and dropped at
  cutover; Cloudflare builds and deploys the new app itself. Both Workers Builds triggers already
  run `bash .cloudflare/build.sh` from the repo, so rewriting that script and `assets.directory`
  in the branch switches previews now and production at merge, with no dashboard change.
- 2026-12-11 — design-expert: DESIGN_SPEC §6.6 rewritten for D5 plus the Telegram Stars channel
  (ADR 2026-11-19): plan comparison from config, two equal pay cards (Google Play badge link,
  Telegram Stars via the bot link token), "Already paid?" → `refreshPlan()`, premium seen on the
  web through the realtime credits document. Contract gaps for 3.3/3.4: Telegram link API,
  `?tg_link=` handling, `refreshPlan()`, `premium_daily_credits_cap` instead of the removed daily
  request limit, an Upgrade `source`. Owner questions Q1–Q4 taken at the designer's
  recommendation (Q1 needs a bot change, out of scope). The official Play badge needs the owner
  to accept the partner-hub terms.
- 2026-12-11 — 3.2c, feature-expert: `BootUseCase` + `SessionCoordinator`
  (`:feature:paywall:data`, `domain/session/`; coordinator is a `single` in `:shared`) own boot
  (registration, background sync, RevenueCat link, RC fetch), session restore, the push-on-edit
  trigger, the credits listener (`UserCreditsSync` deleted, logic moved unchanged), Google
  sign-in → link and sign-out. `SplashViewModel`, `MainScreenViewModel` and `App.kt` call them.
  Fixed on the way: a throw from `linkGoogleAccount` in `App.kt` crashed; sign-out exceptions
  crashed; `start()` is now latched (activity recreation attached a second listener). Kept:
  only the home path tracks `login_*` (`trackFunnel` flag).
  30 new tests; 3822 host
  tests, 0 failed. For 3.3: `js` on `feature:paywall:data` / `feature:user` /
  `core:datastore:api`, a `js` `PaywallRepository` stub, ports for Google auth, Firestore user
  doc, Remote Config and analytics; the contract's `SignInFailure` needs the other reasons.
- 2026-12-11 — 3.4 W1, react-ui-expert (mock store): `AppShell` with the three shells (sidebar ≥
  1024, rail 640–1023, top bar + bottom plate < 640), Inbox (sections, `TaskRow`,
  `InlineAddTask`, display menu, undo), Project with the full Android task-details set (note,
  links, reminder + repeat with limits, importance, attachments with limit, folder / project
  move, delete with undo), Create with AI (six sources, progress, 402 banner, sign-in prompt),
  keyboard map and reduced motion. Web strings move to `values/strings_web.xml` (59 keys; the
  i18n generator merges both files and fails on a duplicate). Contract: `InboxViewDto.tasks`,
  `setTaskFolder`. Checks: typecheck, 80 Vitest, build, 94 Playwright green. Chat opens as a
  drawer for now; ⌘K is a stub.
- 2026-12-11 — owner paused 15:43, resumed 17:31 (both stopped agents resumed with their context).
- 2026-12-11 — 3.4 W2, react-ui-expert (mock store): chat (docked ≥ 1024, then the task panel
  becomes a drawer; choice cards, credits banner for guest / Free / Premium, errors, "Ask Gisti
  about this task" context), ⌘K palette, Today, Calendar (month / week, Free upsell), Projects,
  Templates (`?use=1` creates once and lands on `/p/<id>`), Updates, Settings, Sign in, `tg_link`
  return, Upgrade per §6.6. Contract: `LimitsDto` drops `aiDailyLimitPremium`, adds
  `freeStartCredits` / `premiumDailyCreditsCap` / `telegramPremiumPriceStars`; wider
  `SignInFailure` and `ChatFailure`; `UpgradeSource`; `refreshPlan`, `subscribeTelegramLink`,
  `createTelegramLinkToken`, `claimTelegramLink`, `searchTasks`, `sendChatMessage(…, context?)`.
  `strings_web.xml` 171 keys. Checks: typecheck, 129 Vitest, build, Playwright 234 passed, 1
  failed — `scaffold.spec.ts:18` expects the scaffold behaviour (stay on the template page); the
  spec now creates the list, so the test is obsolete and its new expectation is the owner's call.
- 2026-12-11 — 3.2d, feature-expert: `ChatSessionController` (`:feature:aichat:data`,
  `impl/session/`, a `factory` in `:shared` taking the scope) owns the chat turn (L2 → L3, L1
  still off), plan approve / decline / abandon, the which-list picker, the 402 latch and banner,
  network errors, clear, ratings and analytics, moved from `ChatViewModel` by substitution; the
  VM keeps composer, voice and sheets. Tool previews are typed (`ToolCall.toPreview()` →
  `ToolCallPreview` rows with `Text` / `Files` / `DateTime` / `DayRange` values, 1:1 to
  `ChoiceObjectRowDto`); text comes through the `ChatCopy` port (`ResChatCopy` on Android). Fixed
  on the way: relaying the session's effects with `merge` dropped early side effects (broke
  existing VM tests); now
  one `SharedFlow` fed by an `UNDISPATCHED` collector. `ChatMessageKeyResolutionTest` got the
  controller added to its producer sources (assertions unchanged). 24 new tests; 3846 host tests,
  0 failed. `cancel()` abandons a waiting plan only, not an in-flight turn. For 3.3: `js` on
  `:feature:aichat:data` + ktor-client-js, `js` `ChatCopy` / `ChatDateFormatter` /
  `ToolCallPreviewRenderer`; contract additions (`isProcessing`, `outOfCredits`, choice edit /
  remember / batch items, send result).
- 2026-12-11 — react-ui-expert: web chat contract aligned 1:1 with `ChatSessionController` —
  `ChatThreadDto.isProcessing` / `executingOptionId` / `outOfCredits` (Guest / Free{cap,
  lowBalance} / Premium{lowBalance}), choice `executingLabel` / `editText` /
  `showMemoryToggle` / `rememberChoice` / `batchItems`, `editChatChoice`,
  `confirmChatChoiceEdit` (blank → hint), `setRememberChoice`, `cancelChat(): Promise<boolean>`,
  `sendChatMessage` → `sent | sent_attachments_only` or `blank | refused`. UI: batch plan, inline
  edit, remember toggle, executing chip, Stop with both outcomes, banner from the thread. 142
  Vitest, 251 Playwright green (except `scaffold.spec.ts:18`). **For the 3.3b facade:** Kotlin
  reports HTTP 402 as `OutOfCreditsRefused` following the `Sent` result; the facade must
  resolve the send as
  `refused` so the composer keeps the text; `refused` also covers "a turn is already running".
- 2026-12-11 — 3.3a, android-platform-expert: `js` on `core:remoteconfig:api`,
  `core:datastore:{api,impl}`, `core:common:impl`, `core:voice:api`, `feature:aichat:api`,
  `feature:user`, `feature:paywall:data` (wasm stubs moved to a shared `webMain`),
  `feature:create:data`, `feature:analyze:data`, `feature:aichat:data`; `ktor-client-js`. New
  `js` actuals: `localStorage` DataStore with the wasm app's `gisti_<name>` keys and format,
  device id, `getPlatformName() = "web"`, staged file / audio bytes, console logger. Ports
  (`shared/src/jsMain/.../ports/WebPorts.kt`): `@JsExport` interfaces implemented in TypeScript
  (`-Xenable-implementing-interfaces-from-typescript`) — `AuthPort`, `FirestorePort` (JSON in the
  `init.js` `_firestoreDocToJson` shape), `RemoteConfigPort`, `AnalyticsPort`, `StringsPort`,
  `TemplatesPort`, plus the Worker. `:shared` `appMain` moved to `commonMain`;
  `sharedJsDataModule(ports)` binds the port adapters, a no-op reminder scheduler and the chat text
  ports. `jsTest`: a resolution test over 28 bindings + 13 adapter tests. 3846 host tests green.
  Library bundle with the whole graph reachable: 1,652 KB raw / 432 KB gzip (spike 124 KB gzip;
  the wasm app is ~5.3 MB brotli) — accepted, trimming Room / Ktor later. Risk: the web
  tool-preview renderer duplicates the Android one.
- 2026-12-11 — 3.3b, wasmjs-expert: `@JsExport` facade `GistiWebStore` (`shared/src/jsMain`,
  JSON DTOs, `promise {}`, callback + unsubscribe streams) over the js Koin graph; TypeScript
  ports on npm `firebase` 13.5.0 + Amplitude 2.48.1 (behaviour ported from `init.js`);
  `KotlinGistiStore implements GistiStore` with pure projections (`workspace.ts`) is the default
  store, the mock stays for tests / dev `?mock=`; the spike facade is deleted. Env: `npm run
  env:local` writes the gitignored `web/.env.local` from `local.properties` (Amplitude uses the
  debug key locally). Live run on :9090 against Firebase and the Cloud Functions: anonymous boot
  registers, Inbox / project / task edits (reminder + repeat, note, star) persist after reload,
  templates `use` creates a 20-item list, Create with AI and chat reach their functions (guest →
  402 path), Updates / Settings / Today / Calendar render, the sign-in popup opens on the
  firebaseapp auth domain. Fixed on the way: overlapping read-modify-write commands lost updates
  (now serialized). 20 `jsTest`, 154 Vitest, Playwright 251 / 1 known. Gaps: attachments are
  `unsupported_file` on the web, only the first photo is sent, link `focus` not passed, calendar
  does not expand repeats. Console: anonymous `observeUserDoc` permission denied, the
  `AMPLITUDE_DEBUG_KEY` is rejected by Amplitude. Not verified: a real Google sign-in, a
  successful AI turn, Telegram link, the production auth proxy.
- 2026-12-11 — hosting switch (wasmjs-expert): `.cloudflare/build.sh` builds the `:shared` js
  library and the Vite app (`FIREBASE_WEB_*` / `AMPLITUDE_KEY` → `VITE_*`), `wrangler.jsonc`
  serves `./web/dist`, `web/public/_headers` carries COOP and the cache rules; the worker
  (`src/redirect.js`, auth proxy, App Links, 301s) is unchanged. Pushed: the Cloudflare preview
  build of the branch passed in about 4 minutes; on the preview the app boots on the Kotlin
  store, a task added in Inbox survives a reload, templates load, a deep link returns the SPA
  shell with COOP, `assetlinks.json` is served.
- 2026-12-11 — `/task-gate` full, diff review (Standards + Spec): Spec clean; Standards found a
  copied free-tier gate in the facade, screen-named log tags in the shared session classes and
  the chat credit costs mirrored in the facade. Fixed by wasmjs-expert: `FillLimitGate` and
  `RecurringReminderLimitGate` over public `FreeTierLimit` readers (8 tests pinning two config
  values), tags `Session` / `Boot`, one `ChatCreditCost`. 3912 host tests green.
- 2026-12-11 — owner: the check-mark `LogoMark` above the account button is not the app icon,
  remove it. react-ui-expert removed it from `AppSidebar` and `AppRail` (the compact top bar and
  the sign-in page keep it until the owner decides); Playwright baselines re-shot. Open: the
  `inbox-hi-390-dark` frame differs only in Hindi time labels — not re-shot, not caused by this.
- 2026-12-24 — `master` (1.28.0: Home widgets, AI widget, one reminder limit, `completedAt`,
  Room v20) merged; android-platform-expert resolved 35 conflict hunks in 16 files plus the files
  added under moved directories. Behaviour comes from `master`, structure from this branch:
  `ReminderLimitGate` replaces the one-shot and recurring gates, the new `ItemSheetController` and
  the desk go through the shared gates and `ReminderCoordinator`, `OutOfCreditsBannerState` lives in
  `core/common/api`, `ToolCallDispatcherImpl` takes its "time in the past" text from `ChatCopy`.
  The web has no desk, but its database must be on v20: production wasm already is, both apps open
  one OPFS file and Room's fallback is destructive. Checks: Android debug, wasm compile, `:shared`
  js green; 5512 host tests, 35 `:androidApp` tests, 21 `jsTest`, 0 failed. Koin at runtime not
  exercised yet.
- 2026-12-24 — wasmjs-expert: the React app follows the single reminder limit (contract renamed to
  `free_reminder_limit` / `maxRemindersFree` / `activeReminderCount`; the count comes from Kotlin).
  Live on :9090 as an anonymous user: the sixth reminder is refused with a notice and keeps the
  typed date, a completed task frees its place. The OPFS database written by `c1c3d253` (v19) opened
  on v20 with lists, tasks, reminders and the user id intact. Checks: typecheck, 157 Vitest, build,
  Playwright 246 passed / 6 failed: the known `scaffold.spec.ts:18` and five `scaffold.spec.ts:6`
  frames that differ only in time labels, because that test does not freeze the clock.
- 2026-12-24 — `/task-gate` full, review of the merge resolution (`git show --remerge-diff`): no
  1.28.0 behaviour lost. Fixed: on the web "Don't repeat" on a completed task went through the
  limit and reopened the task; removals now go through `ReminderCoordinator.removeItemReminderParts`.
  Left for the owner: reminders on additional fills and repeats of whole lists stay outside the
  common count (backlog `2026-12-22-task-reminder-review-followups.md`, items 17 and 18). Android smoke in
  apksim before that fix: onboarding, Home widgets, the limit, chat, a template, a restart with data
  kept; no Koin or Room error. The Premium comparison table was not reached (no Play Services).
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
- 2026-12-24 — react-ui-expert: RU and HI strings for the web app (`2a45f558`), with a key and
  placeholder parity test. The gallery link creates the list right away (owner left it to us, §1).
- 2026-12-24 — icons redrawn (`3087ed13`): one set, no sparkles or gradients; white labels fixed
  (`theme-reset.css` drops Tailwind's `white`). Spec and three layout variants by design-expert:
  `docs/designs/web-react-2026-11-04/REFRESH_2026-12-24.md`; the layout waits for the owner's choice.
- 2026-12-24 — **release blocker found:** the React app sends no `screen_view`, no
  `checklist_created` and no gallery funnel (`utm_*`), and a gallery link drops the item notes the
  wasm app kept. core-expert started on it. The owner has not approved the rollout yet.
- 2026-12-24 — core-expert: `screen_view`, `checklist_created` and the gallery funnel through the
  shared `handleGalleryDeepLink`; the main agent fixed the limit check on a cold start and the late
  redirect. Checked on the real store: both funnel outcomes and the item notes. Still missing events:
  [`2026-12-24-web-react-missing-analytics-events`](../backlog/2026-12-24-web-react-missing-analytics-events.md).
- 2026-12-24 — core-expert: the Create with AI and Upgrade funnels. The remaining missing events do
  not block the rollout.
- 2026-12-24 — react-ui-expert: refresh variant B with illustrations (owner's choice) on every
  screen; the main agent fixed the list ids in the mock chat and the hover of disabled buttons.
  Playwright 252 passed. Not checked: Safari, Firefox, a real phone.
- 2026-12-25 — android-platform-expert: removed the `wasmJs` target, `wasmJsMain`/`wasmJsTest`, the composeApp web build, the wasm `e2e/` and `playwright/` suites (`a1f9bfb9`); the `js` target of `:shared` and `sqlite-wasm-worker/` stay. assembleDebug, jsTest, web typecheck/build/vitest green.
