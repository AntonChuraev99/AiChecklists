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
| 3. Implementation | Spike gate → module split → rule extraction → web scaffold → screens (plan below) | pending |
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
