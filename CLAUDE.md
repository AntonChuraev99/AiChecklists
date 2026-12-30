# CLAUDE.md

Guidance for Claude Code in this repo. Keep this file **≤200 lines** (Anthropic memory limit — longer files reduce adherence). Detailed, file-scoped rules live in `.claude/rules/*.md` (auto-loaded only when you edit matching files — see the map at the bottom); deep reference lives in `docs/`.

## Project Overview

**Gisti — AI Checklists** is a Kotlin Multiplatform app (Jetpack Compose Multiplatform). Turns anything into a checklist with AI. Android is the only supported platform for now.

| Target | Status | Where |
|--------|--------|-------|
| Android | Production | Google Play |
| Web | Production (React SPA since 2026-12-25) | <https://app.gisti-ai.com/> (Cloudflare Workers Static Assets; legacy checklists.gisti.workers.dev 301-redirects) |
| iOS | Code-only, not released | published after Android revenue covers the $99/yr Apple fee |

**The web app is the React SPA in `web/` (React 19 + Vite + Tailwind), live since 2026-12-25.** It reuses the Kotlin data layer through the `js` target of `:shared` (`shared/src/jsMain` — the `GistiWebStore` facade, ports onto the Firebase JS SDK, `sharedJsDataModule`), built as the `gisti-shared` library. **The old Compose Multiplatform `wasmJs` web app is gone** (removed 2026-12-25): there is no `wasmJs` target, no `wasmJsMain`, no `composeApp` web build — do not reintroduce one, and a new `expect` needs no web actual unless its module has a `js` target. Web UI is React code, not Compose; web-only behaviour lives in `web/src` or `shared/src/jsMain`. ⚠️ A push to `master` deploys the web (Workers Builds, `.cloudflare/build.sh`).

**MCP server** (`mcp-server/`): a remote Cloudflare Worker exposing each signed-in user's checklists (read + AI-generate + CRUD) to any MCP client over Google OAuth — live at `https://gisti-mcp.gisti.workers.dev/mcp`. Full reference: `mcp-server/README.md`.

**Product:** the AI Chat Assistant is the flagship interaction layer; secondary AI flows (Create/Fill) turn content into checklists. UI languages: EN · RU · HI.
**→ Start here for anything product-shaped: `docs/PRODUCT.md`** — positioning, competitors, business model, live A/B, decisions-not-to-reopen, current metrics, open forks. Feature-level detail (per-feature UX, parity matrix, version history): `docs/product-features.md`. Both gitignored.

**Business model:** Free (5 checklists, 5 fills each, 5 reminders, 1 weekly, 3 attachments/item) · Premium $1.99/mo (unlimited + Calendar + Weekly) · 3-day trial · entitlement `"AiChecklists Pro"`, premium = `revenueCat || firestore`.
⚠️ **Credits are the ONLY AI gate — there is no daily request cap (owner decision 2026-11-26: «никакой логики лимитов, всё через кредиты»).** 100 lifetime credits at 20/action = **5 AI generations ever**, no Free refill, 0 on web until Google sign-in; Premium refills to `premium_daily_credits_cap` at 12:00 CET (Firestore `remote_config/current`, not Firebase RC). An empty wallet = HTTP 402 → the chat's out-of-credits banner / Analyze's "Become Pro" CTA; never reintroduce a 429 request counter (the old `ai_daily_limit_*` keys are gone).

## Repository Visibility & Security

Repo is **PUBLIC** since 2026-06-16 (history was rewritten with `git filter-repo` to purge every secret/IP before going public — audit: `docs/completed/repo-public-preparation-2026-06-16.md`; playbook: `docs/security-playbook.md`). **Public = every push is instantly world-visible and indexed; there is no undo.** Treat each commit as a permanent publication.

- **NEVER commit:** API keys/tokens/passwords; `google-services.json` / `GoogleService-Info.plist`; service-account JSON; `.env` with real values; security docs referencing real credentials. Before committing a new file, verify no `AIzaSy*` / hardcoded tokens (`.gitleaks.toml` + pre-commit configured).
- **Server AI prompts are IP — keep them OUT of git.** The 8 prompts live in gitignored `firebase-functions/prompts_private.py` (redacted `prompts_private_example.py` is tracked); `main.py` imports via `try/except ImportError` fallback. ⚠️ `prompts_private.py` MUST exist locally at `firebase deploy` — otherwise stub prompts deploy and the AI breaks.
- **Already gitignored (NOT in public):** `commonMain/` (stubs), `SECURITY.md`, `hosting/.firebase/`, `prompts_private.py`, `.firebaserc`, `extensions/*.env`, `graphify-out/`, `claude_design/`, `google_play_translate/`, `.claude/` except `rules/` — each ships a tracked `*.example` where a template helps. ⚠️ `.claude/skills/` stays out because it holds verbatim end-user chat messages; `.claude/hooks/` because it hardcodes a machine-local checkout path.
- **Docs are published by whitelist, numbers never (since 2026-08-18).** `docs/` used to be ignored wholesale, so a task's documentation could not ride in its own MR. Now the task-shaped directories (`solutions` · `decisions` · `active` · `completed` · `plans` · `todos` · `backlog` · `work` · `guidelines` · `reference` · `brainstorms` · `archive` · `designs` · `redesign` · `roadmap`) are tracked as **`.md` only** — every binary stays out, because 311 MB of video and screenshots would sit in history forever. **What a doc describes is publishable; what it measures is not.** No revenue, MRR, ARPU, LTV, payback, purchase/subscriber/install counts, conversion or retention percentages, A/B arm results, audience sizes, crash-free rates, ad-account ids, private dashboard links or third-party identities. Enforced by `scripts/docs_leak_scan.py` — pre-commit locally, `.github/workflows/docs-leak-guard.yml` in CI (CI is the binding one; the hook is absent on a fresh clone). Permanently ignored: `docs/marketing/`, `docs/reports/`, `docs/healthcheck/`, `docs/PRODUCT.md`, `docs/product-features.md`, `docs/unit-economics.md`, `docs/pricing-strategy.md`. **Adding a directory to the whitelist is not a review** — it only means the scanner now watches it; a regex cannot read a sentence, so a number phrased without its keyword ("the funnel loses a third here") still needs your eyes.
- **Safe to commit** (semi-public by design): Firebase project id `aichecklists-40230`, `firebase.json`, Cloud Functions base URL — defended by App Check + key restrictions (package + SHA-1), not by secrecy. Gemini key only in Google Cloud Secret Manager (`gemini-api-key:latest`), never in client/env/BuildConfig.

## Project Language

All code comments, docs, commit messages in **English**. Marketing/store/onboarding copy: **English only** — RU localization only on explicit request or when fixing existing RU strings. Commit style: Conventional Commits (skill `git-commit-conventions`).

**No hardcoded user-facing strings (recurring bug, 2026-06-07):** every user-visible string MUST come from `core/designsystem` `strings.xml` — `stringResource(Res.string.x)` in a `@Composable`, `getString(Res.string.x)` (suspend) in a ViewModel/coroutine. **Never** a string literal in Kotlin: a literal hardcodes one language (this bug shipped the Russian error "Введите название чек-листа" on the English UI). Applies equally to **default names** ("New Checklist", "AI Fill") and error/snackbar text. `getString` is `suspend` — wrap a non-coroutine call site in `viewModelScope.launch { }`. The **domain layer** (UseCase) must NOT touch Compose Resources — pass the resolved string in as a parameter from presentation. NOT user-facing, leave as literals: parser lexicons (`RuIntentLexicon`, `RuDateLexicon`), regex, log tags, analytics event keys. Details: rule `compose-resources-kmp`.

**Strings escaping (recurring bug):** in `composeResources/**/strings.xml` write apostrophes & quotes **literally** (`can't`, `"quoted"`) — **never** Android-style `\'`. Compose Resources is parsed by `org.jetbrains.compose.resources`, not AAPT: `\'` renders the backslash on screen as `can\'t`. Only `\n` / `\t` / `\uXXXX` are real escapes; XML metachars use `&amp;` / `&lt;` / `&gt;`. Match existing strings (`don't`, `What's`, `You've`). Details: rule `compose-resources-kmp`.

## Build Commands

**AGP 9 module split (since 2026-05-10):** `composeApp` is a **KMP library**; the Android **application** is `:androidApp`. Use `:androidApp` for any `assemble*`/`bundle*`/`install*`/`connectedAndroidTest`; KMP/iOS tasks stay on `:composeApp`. Details: `docs/solutions/build-system/agp-9-migration-2026-05-10.md`.

```bash
./gradlew build                                       # All targets
./gradlew androidApp:assembleDebug                    # Android debug APK
./gradlew androidApp:bundleRelease                    # Android release AAB
./gradlew androidApp:connectedAndroidTest             # Instrumented tests
./gradlew :shared:jsBrowserProductionLibraryDistribution  # Kotlin/JS library the web app imports
npm --prefix web run dev                              # Web dev server :9090 (needs the library above)
npm --prefix web run build                            # Web prod bundle → web/dist
```

iOS: open `iosApp/iosApp.xcodeproj` in Xcode. Emulators: `Pixel_9`, `Medium_Phone_API_36.1`. Install on device/emulator via skills `/install-device`, `/install-emulator` (reinstall, keep data).

**Deploy Web:** Workers Builds runs `.cloudflare/build.sh` (`:shared:jsBrowserProductionLibraryDistribution` → `npm --prefix web ci && npm --prefix web run build`), then `npx wrangler deploy` uploads `web/dist`. CI: push to `master` → prod, other branches → preview. Firebase web config comes from CF build variables (`FIREBASE_WEB_*` → `VITE_FIREBASE_*`); locally `npm --prefix web run env:local`. CFs must deploy with CORS handlers. Config in `wrangler.jsonc`.

**Pre-deploy: ALWAYS verify project ↔ account link FIRST (mandatory, 2026-07-01).** Before ANY `wrangler deploy`/`versions upload`, run `npx wrangler@4 whoami` and confirm the login owns the target zone/worker. The `gisti-ai.com` zone + `checklists` worker live in the owner's **personal** CF account (workers.dev subdomain `gisti`; the account id is the one in `wrangler.jsonc`) — the local wrangler is often still logged into a **different, work** account used for an unrelated project, which has neither the zone nor the worker. Wrong login → the script uploads into the wrong account and the route fails (`Could not find zone` / `register a workers.dev subdomain`). Confirm the config's `account_id` matches the intended account before deploying; if `whoami` shows the work account, STOP and have the user re-auth (`wrangler login`) or supply a `CLOUDFLARE_API_TOKEN` scoped to the personal account. Precedent: a probe deploy landed a throwaway `gisti-app-stage` worker in both work accounts before erroring on the zone (deleted after). Exact addresses and account ids: `~/.claude/config/project-credentials.local.md` (never in this repo). Details: project memory `cloudflare-deploy-accounts-and-workers-dev-default`.

**Backend may be deployed from a feature branch for testing (owner rule, 2026-12-30)**, before the merge and without asking, as long as it does not break backward compatibility with the app version currently in the store. Applies to Cloud Functions, `telegram-bot/` and `mcp-server/`. Before the deploy, compare the changed requests, responses and stored fields with what the store version sends and reads (its release commit, not the branch); if it would break or you cannot tell, ask first. The web is not covered: it ships from `master`.

**Web checks:** a change to `web/` or `shared/src/jsMain` runs `npm --prefix web run typecheck`, `npm --prefix web test` and `:shared:jsTest`; a UI change also gets screenshots (`npm --prefix web run test:visual`). Port 9090 is fixed on purpose: OPFS storage is per-origin, and `localhost:9090` is the dev origin allowed in `firebase-functions/cors.py`.

### `adb uninstall` — acceptable now that data is Google-synced

Google-account sync (Firestore) makes a reinstall recoverable: for a **signed-in** user, checklists/fills/reminders restore from the cloud by `google_uid`. So `adb uninstall` for a clean slate is fine on a dev device you're signed into. This supersedes the old absolute ban (after the 2026-05-24 Room-wipe incident, before sync covered the data).

- ⚠️ Sync restores by **Google identity only**. An anonymous (not-signed-in) install keys data to a device-registration id that changes on reinstall — its local-only data does NOT come back. On a device holding real *anonymous* data, confirm sign-in first (or accept the loss).
- `adb install -r <apk>` still preserves data with no caveats — the default for `/install-device`.

### Device interaction — never drive the UI yourself unless explicitly asked

This **overrides** the global "do it yourself via tools" autonomy rule for the physical device. Build, install (`adb install -r`), read logs (`adb logcat`), `screencap`, and `dumpsys` are fine without asking. But do **NOT** drive the app's UI yourself — no `adb shell input tap`/`swipe`/`text`/`keyevent`, no auto-clicking buttons or navigating screens — unless the user **explicitly** asks. It is the user's device; they may be using it. To verify a change, hand the test to the user (they reproduce; you may capture `adb logcat` while they click) or ask first.

## Architecture

```
composeApp/  commonMain (UI side of activation/csat/deeplink, appupdate, mcp, App.kt, appModule)
shared/      sharedDataModule = the one data Koin graph (appMain: ToolCallDispatcherImpl, activation applier, CsatManager, deeplink handler, SessionCoordinator binding); jsMain = JS facade for the React web app
             androidMain (widget, retention/push, notifications, AlarmManager, calendar, attribution, ProcessText, review)
             iosMain (built, not released)
web/         React SPA (app.gisti-ai.com) — imports `:shared` jsMain as `gisti-shared`
core/        common(api|impl|mvi) · designsystem · datastore(api|impl) · navigation(api|impl) · remoteconfig(api|impl) · auth(api|impl) · filepicker(api)
feature/     aichat(api|impl|data) · analyze(+data) · capture (quick-add dock) · checklist(+data: Compose-free Room/repos/sync) · create(+data) · debug · home · onboarding · paywall(+data) · settings · sharing · splash · updatefeed(+data) · user
```
Outside Gradle: `firebase-functions/` (Python CFs) · `mcp-server/` (TS Cloudflare Worker) · `landing/` + `landing-src/` (SEO site) · `data/checklists/` (81 gallery JSONs) · `hosting/` · `web/` (React web app, own `web/e2e` Playwright tests) · `sqlite-wasm-worker/` (SQLite worker the web app loads).

- **API/impl split:** core modules expose interfaces in `api`, impls in `impl`. Reference modules as `projects.core.common.api`.
- **MVI:** ViewModels extend `AppViewModel<State, Intent, SideEffect>` (module `core:common:mvi`, package still `core.common.api`). Files: `*ScreenContract.kt` (State/Intent sealed), `*ViewModel.kt` (`onIntent()`), `*Screen.kt` (observes `screenState`, calls `sendIntent()`).
- **DI:** Koin; each module has its own module, aggregated in `appModule`; ViewModels via `koinViewModel()`.
- **expect/actual:** logging, database, file pickers, audio, build config (`AppBuildConfig`), reminders, in-app review.
- **StateFlow** for all reactive state. Navigation 3 (no `NavController`) — see rule `adaptive-navigation`.

**Reuse the v1 surface, don't re-invent it in v2 (owner rule, 2026-08-07).** The classic layout is years of shipped, debugged UX; the v2 shell is a new arrangement of the SAME product. When a v2 screen needs a sheet, a row, an input or a flow that v1 already has, **lift the v1 component and extend it** — never write a thinner v2 twin. A reduced re-implementation reads to the user as lost features, and it is: it re-opens the defects v1 already closed and doubles every future fix. If the v1 component genuinely does not fit, say which part and why *before* writing a replacement. Precedent: the v2 Inbox shipped a 3-action triage sheet (move / complete / delete) beside v1's full `ItemDetailsSheet` (reminder, repeat, note, attachments, priority) — the owner's verdict was «пользователю просто не даёшь выбрать и настроить». The fix is v1's sheet plus a "move to project" row, not a second sheet.

### Error Logging — Mandatory for all new code

Every error path **MUST** use `AppLogger.error(tag, message, throwable)` — never silent catch, never `println`. The `throwable` param triggers Crashlytics `recordException` (Android) / `console.error` (js).
- Catch blocks: `logger.error(TAG, "context: ${e.message}", e)`.
- Silent fallback (default value on error): log `warning` with the reason. Silent-skip on a UX path is a bug — give feedback (snackbar/toast), don't `return` quietly.
- Tag = class or feature area (`"Sync"`, `"UserApi"`, `"Analyze"`).

## Features

One-liner map; deep rules load when you edit the feature. Full catalog: `docs/product-features.md`.

- **AI Chat** (`feature/aichat/`) — flagship. **TWO active layers, not three:** L2 classifier CF `classify_chat_intent` (1 credit) → L3 agent CF `chat_agent` (3 flat/turn, 10 tools, max 5 rounds). **L1 `LocalIntentRouterImpl` is DISCONNECTED** (no Koin binding, `AiChatFeatureModule.kt:43`, decision 2026-07-15) — code + 168 tests parked; ⛔ never widen its lexicon. Legacy `chat_completion` still deployed, gets 0 calls. Hard rules → rule `ai-chat`; skill `/ai-chat-feedback-fixer`.
- **Analyze** (`feature/analyze/`) — Gemini via Cloud Functions (Photo/PDF/Text/Link/Voice). `GeminiAiAnalyzer`, `AnalyzeViewModel`.
- **Templates** (`feature/create/`) — **81 templates / 15 categories** in a bundled Compose Resource read by `TemplatesRepositoryImpl` (the `templates_json` RC key is dead/unread); mirrored as `data/checklists/*.json` for the SEO gallery. Templates → TemplatePreview → Use.
- **Paywall** (`feature/paywall/`) — RevenueCat. Credit-restore flow → rule `credit-restore`.
- **Sharing** (`feature/sharing/`) — `ShareFormat.Text`/`.Pdf`; `ShareLauncher`/`PdfGenerator` expect/actual.
- **Updates Feed** (`feature/updatefeed/`) — in-code release feed. Hard rules → rule `updates-feed`; skill `/create-release`.
- **Reminders / Checklist domain** — template-vs-fill, repeat rules, KMP constraints → rule `checklist-domain`.
- **Widget** (`composeApp/androidMain/widget/`) — Glance, binds a checklist, WorkManager sync, deep-links to detail.
- **CSAT** (`composeApp/commonMain/csat/`) — `CsatManager` survey + Play in-app review (`InAppReviewLauncher`).
- **Debug** (`feature/debug/`) — debug builds; unlock Volume Up→Down→Up.
- **Onboarding** (`feature/onboarding/`) — one flow, `ai_welcome` (first screen = the person's first task, saved at once, beside three AI tiles; then "When should I remind you?", "Send your plan at 8:00?" and the deal, after which the Android notification dialog comes once; a refusal leads to the widget offer; Home asks only what was skipped), on every platform. RC `onboarding`: `none` skips it; any other value (incl. legacy `default` / `interactive`, removed 2026-11-04) → `ai_welcome`. **No paywall step** (deliberate, [ADR 07-28], [ADR 09-17]). Spec: `docs/designs/onboarding-best-2026-12-26/SPEC.md`, why: `docs/decisions/2026-12-26-onboarding-first-task.md`.
- **MCP** (`mcp-server/` + `composeApp/commonMain/mcp/`) — remote Cloudflare Worker, 16 tools, Google OAuth; in-app connection screen. Reference: `mcp-server/README.md`.
- **Retention / push** (`composeApp/androidMain/retention/`, `push/`) — day-1 comeback + habit nudges, `PushTimingResolver`. Note `push_timing_arm` exists in **no** RC template → everyone runs `behavioral`.
- **Gallery deep-link** (`composeApp/commonMain/deeplink/`) — SEO page → create-from-template via App Link `app.gisti-ai.com`. `gisti://` is **internal only**, not in the manifest.

## Diagnostics

"AI не ответил" / "AI processing failed" — diagnose, don't blind-patch the client. Server runbook: `docs/cloud-functions-diagnostics.md` (gcloud logs → smoke test → symptom table). Client HTTP layer: `docs/client-diagnostics.md`. Skill `/test-firebase-function` automates the smoke test.

## Analytics & A/B — keep the source-of-truth docs current

`docs/marketing/ab-tests-overview-2026-06-18.md` is the source of truth for A/B experiments and Remote Config params; its §7 metrics block is a **dated snapshot, not current state** — for that read `docs/PRODUCT.md` §9. **Update it whenever you** change an RC key (both `RemoteConfigKeys` and `RemoteConfigDefaults` live in `RemoteConfigKeys.kt` — there is no separate `RemoteConfigDefaults.kt` — or the Firebase RC template), start/stop a Firebase A/B experiment, or pull a fresh Amplitude snapshot — otherwise it silently drifts from prod.
**Config has THREE layers** — check all before concluding: Firebase RC client template (Android and web; in-code defaults in `RemoteConfigKeys.kt`) · server template `firebase-server` (all percentage conditions) · Firestore `remote_config/current` (credits). Mandatory measurement filters: `products_load_failed = 0` (strips review emulators; without it the RC-fail share reads an order of magnitude high) and `rc_activated = True`; compare **raw** shares across runs, never cleaned ones. **No new revenue-objective experiments** at the current purchase volume ([ADR 07-15]). Keep the RC-limits table in `docs/unit-economics.md` in sync too. Both docs are gitignored (local-only) — they hold the numbers, this file does not. Prod truth = Firebase Console (RC + A/B Tests) + Amplitude (project id in `docs/PRODUCT.md`). <!-- docs-leak-scan: reviewed — no figure here, only where the figures live -->

**Starting/stopping a Firebase A/B experiment ALSO requires syncing the daily Telegram analytics routine.** The Claude cloud routine "Gisti — Daily Analytics → Telegram" emails a morning report whose A/B block carries a **hardcoded experiment registry inside the routine prompt** — Firebase A/B results have no public API, so it cannot auto-refresh. When you start or stop an experiment, tell Claude **"обнови A/B в рутине"** and it will sync the registry (via the `RemoteTrigger` tool / `/schedule`) so the report stops showing a stale experiment set. Bot token/chat_id live ONLY in the routine prompt (never commit them). Details: project memory `telegram-daily-analytics-routine`.

## Copy Guidelines

Simple, clear, benefit-focused, action-oriented. Do: "Create Checklist", "Fill via AI", "Save". Don't: "Add New", "Submit", "Continue".

**Play Store listing — source of truth: `docs/store-screenshots/store-listing-en.md`** (tracked; the rest of `docs/store-screenshots/` is screenshots and stays ignored). Any listing change starts in this doc (title/short/full with char limits 30/80/4000, keyword-coverage table), then is pasted into Play Console → Main store listing — and any console edit must be mirrored back, otherwise the doc silently drifts from prod (this happened before the 2026-07-02 ASO audit).

## SEO / Organic Growth

Strategy + phased plan: **`docs/plans/2026-07-14-seo-organic-growth-strategy.md`** (Tier 1 programmatic-SEO checklist gallery · Tier 2 Pinterest · Tier 3 GEO). Read it before any organic-traffic / landing / gallery / indexing work.

- **Indexable pages are static files under `landing/`, served by worker `gisti-landing` (`wrangler.landing.jsonc`, apex + www). NEVER an app route** — `app.gisti-ai.com` is a signed-in client-rendered SPA with no public content — nothing there to rank. Replicate the `landing/mcp/index.html` pattern for new pages.
- **Public gallery = curated/opt-in content ONLY** — never expose Firestore user checklists (private data under `users/{google_uid}`).
- Phase 0 foundation LIVE: `robots.txt` + `sitemap.xml` (en + hi, verified 2026-08-03) + IndexNow, all serving; GSC domain property verified. Pages **are** indexed — the gap is **ranking / domain authority**, not infra or indexing. Current GSC numbers (impressions, average position, backlink count) + owner actions live in the SEO plan's verification block, which stays gitignored.
- Landing infra + deploy account trap (gmail acct, `wrangler whoami` first): `docs/plans/2026-07-01-landing-root-swap-migration-plan.md`; SEO-landing history: `docs/completed/seo-landing-page-2026-07-01.md`.
- **Legal pages live on Firebase Hosting, NOT on `gisti-ai.com`:** `https://gisti-app.web.app/privacy-policy` and `/terms` (files `hosting/public/*.html`, `firebase.json` sets `cleanUrls: true`). Both the landing footer and the app (`PaywallConfig.kt:12-13`) already point there. ⚠️ `gisti-ai.com/privacy` has never existed — its 404 is not a defect. **A 404 is only a finding once you have grepped who links that URL**; no linker, no finding (precedent 2026-08-11: typical paths were probed blind and the 404s reported as a broken landing page).

## Dependencies & Economics

All dependency versions live in `gradle/libs.versions.toml` — the single source of truth; check it, don't trust a number duplicated in prose. **Gemini SDK is intentionally NOT a client dependency** — all AI inference is server-side, with ONE exception: the Android voice call's Gemini Live engine (`firebase-ai`, Vertex via Firebase AI Logic + App Check, no key on the client) streams audio from the device. Its config — including `chat_agent`'s system prompt — comes from `voice_session` `start`, so that prompt is readable by any signed-in caller (owner accepted 2026-12-11). Live Vertex traffic is client-side: look for it outside the CFs. Prerequisites: `docs/solutions/gemini-live-voice-call-ai-logic-prerequisites-2026-12-11.md`. Unit economics: `docs/unit-economics.md` (gemini-2.5-flash-lite ~$0.0002/req, positive at max usage). Geo-tiered pricing & organic-growth strategy (India + low-ARPU markets priced at minimal markup to drive organic installs/ratings; **gitignored, business-sensitive**): `docs/pricing-strategy.md`.

**Gemini models are an allowlist, not a constant** (`MODEL_OVERRIDE_ALLOWLIST` in `main.py`): `gemini-3.1-flash-lite` · `gemini-3.5-flash` · `gemini-3.5-flash-lite` (2.5 removed 2026-10-14); anything else falls back to the default. Since 2026-10-14 every in-code default runs `gemini-3.5-flash-lite`, and 3.1 Flash-Lite is the RC rollback target. ⚠️ 3.5 Flash-Lite returns 400 on `thinking_budget`, so use `thinking_level` (`docs/solutions/gemini-3-5-flash-lite-migration-2026-10-14.md`). The A/B is closed (`docs/decisions/2026-09-17-lock-ab-winners-stop-experiments.md`). ⏰ **All `gemini-2.5-*` hit EOL 2026-10-16** — the `main.py` defaults reach prod only with a Cloud Functions redeploy before that date.

| Limit (Remote Config) | Free | Premium | Defaults in code |
|---|---|---|---|
| AI credits | 100 once | refill to 300/day | Firestore `remote_config/current` (not RC) | <!-- docs-leak-scan: reviewed — published Free/Premium limits, visible in-app -->
| Max checklists | 5 | unlimited | `:82` |
| Max fills/checklist | 5 | unlimited | `:83` |
| Active reminders (one-off and recurring) | 5 | unlimited | `:84` |
| Weekly checklists | 1 | unlimited | `:85` |
| Attachments per item | 3 | unlimited | `:86` |
| Items per checklist | 100 | 100 | `:70` |

⚠️ **Read limits from Remote Config, never from a local constant.** A comment saying "mirrors X" is not checked by the compiler — treat it as a smell, not as documentation. Known stale mirrors, tracked in `docs/todos/` + `docs/backlog/`: `ToolCallDispatcherImpl.kt` still hardcodes `FREE_ATTACH_LIMIT_PER_ITEM = 3` against `max_attachments_per_item_free`, `PaywallScreen.kt:572` carries the same stale comment, and `main.py` `DEFAULT_PREMIUM_DAILY_CREDITS_CAP` is the server-side fallback for the premium credit cap — the client must read that number only via `get_credits_info` (`CreditsConfigProvider`), never a literal.

The shape of that class of defect matters more than any one number: a gate copy-pasted into two handlers drifts, so fixing one site leaves the other wrong — collapse it into one helper. Regression tests must pin **two different** config values; a fake pinned to the served value passes against a hardcoded number just as happily. Reference fix: `ToolCallDispatcherImpl.freeChecklistCeilingReached()` (2026-08-10).

## `.claude/rules/` map (file-scoped, auto-loaded on matching edits)

| Rule | Loads when you edit |
|---|---|
| `designsystem` | `core/designsystem/**`, `*Screen.kt` — colors, spacing, components, edge-to-edge insets |
| `compose-resources-kmp` | `composeResources/**`, `build.gradle.kts`, `strings.xml` — androidResources opt-in, localization |
| `gradle-compose-tooling-deps` | `**/build.gradle.kts` — ui-tooling/test deps must stay debug/test-only, not in release |
| `ui-card-patterns` | `*Card*.kt`, `*ItemDetailsSheet*.kt`, `*Pager*.kt`, `feature/home/**` — hit-zone, pager, double-padding |
| `adaptive-navigation` | `navigation/**`, `App.kt`, `*Navigator*.kt` — WindowSizeClass, Nav 3, adding destinations |
| `credit-restore` | `*Purchase*.kt`, `*Credits*.kt`, `*Restore*.kt`, `*Paywall*.kt` — restore flow, Firestore |
| `ai-chat` | `feature/aichat/**`, `firebase-functions/**` — tier routing, FEATURE_CATALOG, TDD rule | <!-- docs-leak-scan: reviewed — constant name in a rules index -->
| `checklist-domain` | `feature/checklist/**`, `*Checklist*.kt`, `*Fill*.kt`, `*Reminder*.kt` — template vs fill, reminders, KMP |
| `updates-feed` | `feature/updatefeed/**` — post rules, CTA whitelist |

Web architecture and its open work: `docs/active/web-react-migration-2026-11-04.md`.
