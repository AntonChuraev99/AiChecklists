# Home Deck — implementation (epic, branch `worktree-home-widgets-concepts`)

**Статус:** In Progress
**Дата старта:** 2026-11-29
**Start SHA:** fbebc15e
**Project:** Checklists
**Тип:** feature
**Затронутые модули:** composeApp (shell, widget), feature/home, core/designsystem, feature/aichat/impl

## Цель (продуктовая)

Home Deck: a desk of widgets that becomes Home for new installs (existing users get a switch at the top right), plus export of any widget to the phone's home screen (Glance). v1 = standard free widgets only; AI widgets, `core/genui` and the generator come later as a separate stage.

Sources of truth:
- Design: `docs/designs/home-desk-2026-11-27/DESIGN_SPEC.md` (§13 Handoff = the order of work), `docs/designs/home-desk-2026-11-27/GRAPHICS_SPEC.md`.
- Concept and owner decisions: `docs/brainstorms/2026-11-27-home-desktop-widgets-concepts.md`.
- Step 0 record and the carry-over list for the SPEC: `docs/archive/home-deck-step0-prerequisites-2026-11-29.md` § Выводы.
- **Visual reference — the Claude mockup, owner-approved (2026-11-27, re-confirmed 2026-12-07).** Three phones: A · the deck, B · voice edits the deck live, C · first run. The owner picked this look ("очень мокап понравился"). Every design round and every Compose step keeps it recognisable: remove the AI feel and polish, do not redesign. Files live in the main checkout only (gitignored, binaries stay out of the public repo): `docs/designs/home-desk-2026-11-27/bakeoff/claude/mockup.png` (the image) and `mockup.html` (the source). What to adopt from it and what to drop: brainstorm doc § "Visual reference: the Claude mockup".

## Ветка и merge — решение владельца (2026-11-29)

- **All Home Deck work continues in this one branch**, `worktree-home-widgets-concepts` (worktree `.claude/worktrees/home-widgets-concepts`). Do not open a new branch or worktree per step.
- **Do not push, open a PR or merge** after each step. Step 0 (`631a715a`) was gate-checked and deliberately left unmerged. Merge only when the owner says so. A merge to `master` deploys the web to prod through CI.
- Each step still goes through `/task-gate` and gets committed in the branch.
- Before starting a session: `git fetch origin master` and `git merge origin/master` if the branch fell behind, then rebuild.

## Next stage — planned and started by the owner on 2026-12-23

**State:** the owner asked for all three the same day. Own widget: `docs/designs/ai-widget-2026-12-23/`, two entries chosen (a row above Ask Gisti, a place after the tiles), the server is written and not deployed, the app side is in work. Hints: `docs/designs/home-hints-2026-12-23/`, variant H1, in work. Store frame: the headline is "Personalized widgets for your day", the picture waits for the owner. A finished AI widget that is not kept does NOT return its credits (owner, 2026-12-23). The list below is the original plan.

The owner asked to write these down and take them next time: «пока все эти пункты не делаем, но записываем в план ветки, возьмем в след раз». Do not start them without the owner's word.

1. **Create a widget with AI, and put it on the main widgets screen.**
   - Finish the feature that was left out of v1: describe a widget in words, get a tile.
   - The entry sits on the desk itself, not only inside the gallery.
   - Settled earlier: the credit wallet is the only limit, an AI widget costs the same as any AI action, and it exports to the launcher for free like the others. Concept and decisions: `docs/brainstorms/2026-11-27-home-desktop-widgets-concepts.md`.
   - Not usable as is: `core/genui` lives only in the unmergeable `worktree-main-nav-experiment`.
2. **Hints when the app opens, to guide the user.**
   - Help a person see what to do first: switch the Home view, add a tile, put a widget on the phone's home screen, create one with AI.
   - The format is not chosen: ask `@design-expert` for variants. Hints are short, one at a time, can be closed and do not come back.
   - Related and still deferred: the Q1/Q2 onboarding, and its hand-off `DeskOnboardingLanding`, which nothing calls yet.
3. **A store screenshot about the widgets.**
   - The owner's idea for the headline is "New era of ... widgets", probably "personalized". Confirm the wording with the owner.
   - `@marketing-expert` owns the text and the place in the set, `@design-expert` the picture. A listing change starts in `docs/store-screenshots/store-listing-en.md`.
   - The screenshot must show what the published version can do, so it goes out with the release that has the widgets.

Suggested order: 1, then 2 (the hints point to the finished feature), then 3 (it shows the final look).

## Где остановились — 2026-12-24 (start the next session here)

- **Owner decisions of 2026-12-24:** the store frame is B (the widgets screen in the app); the Today arc is an even half ellipse; the free reminder limit is 5 everywhere; deleted lists do not count in the limits; the server credit fix is deployed. All are done (iteration 49).
- **The owner's Pixel 9 holds the build of iteration 49** (installed 2026-12-24 12:59, data kept).
- **On the day of the release, with the owner's yes at that moment:** Remote Config `max_recurring_reminders_free` 10 → 5 (the served value wins over the code, and it changes the limit for the published versions too); the limit in `firebase-functions/prompts_private.py` + a redeploy of the chat; `landing/index.html` (three places); the store frame B, kept locally in `docs/store-screenshots/widgets-2026-12-24/`.
- **Two counters stay:** reminders (one-off and on tasks) and repeats of whole lists. The list sheet looks at the first one before it opens, so with five reminders on tasks a list repeat cannot be set from it. One common counter only on request.
- **Finds of the review, fixed the same day:** `docs/archive/reminder-limit-followups-2026-12-24.md`.
- **The owner said to prepare the release (2026-12-24):** version 1.28.0 (97), texts in the update feed. The store set is agreed: the widgets frame goes second in place of "Your lists follow you", the Inbox frame is taken again with the new header.
- **`firestore.rules` had no rule for `users/{uid}/desk`,** in the file and on the server, so the desk layout could not sync. The rule is written and deployed on 2026-12-24 with the owner's yes. A real sync between two installs is not checked yet.
- **The release build was checked on an emulator** (1.28.0, code 97, shrunk by R8). It found a defect that debug builds do not have: taps on the launcher widgets did nothing, because R8 had removed the constructors of `OpenChecklistAction` and `ReconfigureAction`. Fixed in `androidApp/proguard-rules.pro`; the reason is in the comment there. By the code and the rules, 1.27.0 in the store has the same defect for the Checklist widget.
- **Released on 2026-12-24** (PR #101, merge `500d06e0`): Remote Config `max_recurring_reminders_free` is 5; `chat_agent`, `voice_session` and `chat_completion` are redeployed with the new catalog and checked with live questions; 1.28.0 (97) is in Google Play as a staged rollout, 1.27.0 stays for the rest. Still open: watch Crashlytics, raise the rollout with the owner's yes, mark `recurring_reminder_recovered` and `recurring_reminder_ended` as Inactive in Amplitude. The landing is moved out: `docs/backlog/2026-12-24-update-landing-free-plan.md`.
- **Voice (step 5) is moved out of this release** by the owner on 2026-12-24: `docs/backlog/2026-12-24-change-widgets-by-voice.md`.
- **`prompts_private.py` of the main checkout has no prompt of the AI widget.** Copy the file of this worktree there before any deploy of the functions from the main checkout.
- **Open finds on the phone:** `docs/backlog/2026-12-23-ai-widget-followups.md`, points 8-12.
- **Waits for the owner:** a look at the build; when to merge.

## Где остановились — 2026-12-23

- **The owner accepted the tiles and the launcher widgets on the phone** (2026-12-23). Do not change them without a new request.
- **The Home header is rebuilt** (iteration 45, `68c72faa`): the owner picked variant A, the expanding switch. Spec: `docs/designs/home-header-2026-12-23/DESIGN_SPEC.md`. It replaces the Inbox header variants of 2026-12-10.
- **The owner's Pixel 9 holds the code of `bca42bbc`** (installed 2026-12-23 22:13, data kept): iteration 48, the AI widget with the fixes of the review, and the hints.
- **Waits for the owner:** ten taps on the switch for the frame measurement; the store frame; the shape of the Today arc; the questions of 2026-12-10; when to merge.
- **Not checked on a device:** everything of iterations 45 and 46 except the switch animation, which the owner liked. Also TalkBack, wide screens, a right-to-left language, a repeat after a real reboot.
- **Next:** the owner tries the AI widget and the hints on the phone. The server is deployed (iteration 47).

## Где остановились — 2026-12-22

- **The widgets and tiles are live now** (iterations 42 and 43): the clock hands, the sky by the hour, the countdown, the closed day, the tick under the finger. Committed up to `7464a296`, nothing is pushed.
- **The two questions about reminders are closed** (iteration 44): a reminder from the chat rings, and Today shows the task of the Next reminder tile.
- **Not checked:** a repeat after a real reboot, the widgets by eye on the real phone, TalkBack, Android 7-11, the Hindi strings by a native speaker, a release build with R8.

## Где остановились — 2026-12-21

- **R6 is finished in code, start here (2026-12-22).** The last two widget fixes (`bdc7f4ae`) passed the full `:composeApp:testAndroidHostTest` and a check on the emulator (Android 16, font scale 1.3): Today keeps its rows after 4x2 → 2x2, twice, and a tap on a task opens its list from a warm start and after the process was killed. They were reviewed together with iteration 41, no blockers. Next: the owner's OK to install this build on the Pixel 9.
- **R6 colour tiles are approved** (2026-12-21) and replace the white R4/R5 tiles. Spec: `docs/designs/home-desk-2026-11-27/R6-colour-tiles-proposal-2026-12-21.md`, decisions included.
- **Order of work:** merge `origin/master` (done) → data contract (done, `37917b4d`, `a56968ce`) → tiles in the app (done, `3a167d68`, `e2e024d6`, `9f4e2a67`) → launcher widgets (done, iterations 37–38) → `/task-gate` (done) → emulator QA (done, iteration 39) → APK for the owner's phone. Nothing is pushed.
- **The owner's Pixel 9 holds the build of `3b7af5cc`** (installed 2026-12-21 with the owner's OK, checked, no crash). It lacks everything from `7a78d654` on: no size choice in the export sheet, and the text fixes of iteration 40. Install a newer APK only after a new OK.
- **Not checked on any device:** TalkBack, and the text sizes of iteration 40.
- **Three older defects are fixed (2026-12-22, owner's word):** the task date lost after an alarm, the reminder lost after a tick, and the missing Russian strings. See iteration 41. New finds wait: `docs/backlog/2026-12-22-task-reminder-review-followups.md`.
- **Known, small:** after a rotation the cursor in "Add a task" stands before the draft text. The field is shared by Inbox, Calendar and the checklist screen, so it needs its own change.
- **Preset boards are hidden in production:** there is no board catalogue behind `AddPreset` (`DeskViewModel.kt`), so the gallery draws the block only for samples passed in by tests.
- The open owner questions in the 2026-12-10 and 2026-12-11 blocks below still stand; their notes about the R5 APK do not.

## Где остановились — 2026-12-11

- **R5 tiles are committed** as `afabef95`, on top of the `origin/master` merge `97f7bd9f`. Nothing is pushed.
  - Gate full: READY WITH WARNINGS. The detail is in iterations 28–33.
  - Spec: DESIGN_SPEC § R5 + `docs/designs/home-desk-2026-11-27/R5-tiles-proposal-2026-12-11.md` (variant A, owner-approved).
- **The R5 APK is built but NOT installed on the Pixel 9.** The owner did not answer the install question.
  - Path: `androidApp/build/outputs/apk/debug/androidApp-debug.apk`, built after the last prod edit; `ChecklistDatabase_Impl` is in the dex.
  - If the code has not changed, install with `adb install -r`. Otherwise rebuild first.
- **Next session:**
  1. Install the APK with the owner's OK and let the owner review the desk on the device. Check that switching Today Large ↔ Square ↔ Wide in Edit Home keeps the "+" stable; a tick adds a struck row without reflowing the desk; "+ Add" and "New round" go where they did.
  2. Ask the owner: should a full Today Square also get the header "+"? Today it has no add when full, the same as in R4.
  3. The Inbox header pick (picker link in project memory) and the 12-10 owner questions below are still open.
  4. After the owner accepts the desk: Glance R4.5 + the two launcher defects → `@android-platform-expert`.
- **Known P2s, not scheduled:**
  - at fs 2.0, "3 more to…" is truncated in Today Wide, and titles are truncated in a narrow Today Square;
  - Week Large with 9 items stretches its one agenda row;
  - Checklist Large all-done keeps a band above "New round";
  - visible rows are now composed twice (probe + real), and perf is not measured;
  - a lone Next reminder Square leaves a hole (packing §1).
- The 2026-12-10 state follows.

## Где остановились — 2026-12-10

- **Milestone B is committed** as `35ae3b69`, and `origin/master` is merged as `bd9e602f`. Nothing is pushed.
- **The R4 restyle is committed** as `e4983709`. Scope: widgets only, by the owner's word.
- **The device-config fixes on top of R4 are done in the working tree** (iterations 23–26):
  - what they fix: the owner's phone report (375dp, density 460, fontScale 1.3), the emulator-pass defects, and two gate-review defects;
  - the gate runs and the commit stay in the branch; nothing is pushed.
- **Next:**
  1. The owner reviews the APK on the Pixel 9.
  2. **Inbox header redesign:** the owner picks a variant on the picker page (link in project memory). Spec: `docs/designs/inbox-header-2026-12-10/DESIGN_SPEC.md`. P0: at 0 credits, ⋮ is pushed off-screen. Then `@compose-expert` + `@feature-expert` implement it.
  3. After the owner accepts the desk, the Glance launcher widgets (R4.5) go to `@android-platform-expert` together with the two launcher defects from iteration 21.
- **Open owner questions:**
  - Fix the paywall "%%" in master?
  - The two one-off Today resizes.
  - Edit-mode packing vs the resting desk.
  - Back-to-root after creating a project.
  - Auto-focus of the add-item input; it needs a `core/navigation` arg.
- The history of 2026-12-07 follows; steps 1–2 of its list are closed.

- Milestone B (2026-12-07) was gate-checked with mode full, verdict READY WITH WARNINGS (iterations 20–21).
- **Waiting on the owner.** The owner is reviewing the desk on the Pixel 9 and will send comments. The debug APK installed there was built from the gate's code state; only docs and a device-flow script changed after it.
- **The report for the owner** is a private HTML artifact with emulator frames, the screenshot matrix, the fixed list and the open list. The link is in project memory, not here.
- **Owner verdict on milestone B (2026-12-07): the look is rejected.** The owner said "everything blends into one mass, unreadable" and asked for a fresh design with coloured accents inside the tiles. A new widget design was drawn in Claude Design and **approved** ("да так лучше"). It is pinned as **`DESIGN_SPEC.md` § R4**, which overrides §2/§3 where they conflict. The canvas link is in project memory.
- **Next session = implement R4, in this order:**
  1. Ask the owner whether to commit milestone B first with `/commit`, as the base that R4 restyles (still uncommitted WIP; no push, no PR, no merge).
  2. `@compose-expert`: tokens first (ground, tile border/radius, the accent ink/tint pairs with one tint-share constant in `core/designsystem`), then the tile anatomy (R4.3) and per-widget accents (R4.4), widget by widget, through the screenshot cycle against the canvas.
  3. `@android-platform-expert`: launcher widgets per R4.5, together with the two launcher defects from iteration 21.
  4. Onboarding Q1/Q2 stays deferred until the owner accepts the restyled desk.
- **Open, not scheduled:**
  - MCP/Telegram `completedAt` (Worker change, its own deploy).
  - "+ Add for today" / "Set a reminder" still raise the Inbox dock (needs `@design-expert`).
  - "Move to project" is not offered on the desk.
  - Single-row tile empty band.
  - Launcher P4 refresh.
  - Device-flow fixes: the `desk-home-smoke` scroll target, a ≥2-projects precondition for `step0-regression`, and `desk-widget-picker` cleanup on the current Pixel launcher.
- **Not verified on a device:** the first-tick pin offer and Example tiles materialising. Both need a clean install with onboarding.

## Технический план

Order from DESIGN_SPEC §13:

0. ✅ **Step 0 — prerequisites a–f** (`631a715a`): bottom-chrome override contract, `ItemDetailsSheet` lift, `OutOfCreditsBanner` → designsystem + `Inline`, `AppProgressRing(completeColor)`, `deskTodaySummary`, `GistiGlanceColors`.
1. **`@feature-expert` Mode: SPEC** — placements, packing (§1.3 incl. the 2 s ghost hold), brief rules (§3.8), evening rule, `UiState` with the voice transcript kept apart from placements and tile tags, per-op undo, desk persistence (Room tables `desk_tile` + `desk_state`, migration 19 → 20, global flags in DataStore; see FEATURE_SPEC §5 — the design's working name "desk_v1" was dropped), Home default for new installs vs a switch for existing users, analytics events. It must close the carry-over list from Step 0 first (owner questions go to the owner). <!-- docs-leak-scan: reviewed — no figure, "2 s" is an animation hold -->

2. **`@compose-expert`** — desk, tiles × sizes, overlays (anchored menu, tags as Layout overlay children, anchored voice sheet), edit mode, gallery, export, onboarding mini-Home, the §12 screenshot matrix.
3. **`@android-platform-expert`** — Glance receivers (110-wide classes), pin flow, configure activity, dynamic + static colours (`GistiGlanceColors`), image checkboxes, tick logging.
4. **`@feature-expert` IMPLEMENT / REVIEW**.

Refined by FEATURE_SPEC §14: core + sync data (`@core-expert`) runs in parallel with step 2. Then step 3 and sync Android (`@android-platform-expert`) run in parallel, then step 4. Sync web is out of this branch (owner decision 13, 2026-11-29). The `firestore.rules` deploy goes before any build with desk sync. Step 5 is voice, then the merge on the owner's word.

Then emulator pass (`/install-emulator` + `/mcp-mobile-test`) — the owner asked for a hands-on run after every code + design step.

Out of v1: AI widgets (§4), `core/genui` (lives only in the unmergeable `worktree-main-nav-experiment`), the Haiku/Vertex generator, voice live-edit ops that need AI.

## Решения владельца по carry-over Step 0 (2026-11-29)

These close the "Carry into the desk feature SPEC" list from the Step 0 record. The SPEC builds on them and does not reopen them.

1. **Struck-through done item (§3.1) — add a completion timestamp to the item model.** A new nullable `completedAt` on the checklist item. Correction from the SPEC: fill items live inside the `itemsJson` TEXT column and travel through both Android sync paths (`AndroidFirestoreSyncDataSource.kt:216-265`), the web and MCP as one opaque string. So there is no Room migration and no new Firestore key: the field goes last in the item model with a round-trip regression test on both Android paths, and MCP adds it to `FILL_ITEM_KEYS` and sets/clears it in `toggleItem`. Set on check, cleared on uncheck. The desk shows an item done within the last hour as a struck-through row. A legacy item with no timestamp counts as "done long ago".
2. **Evening starts at 20:00, not 18:00.** It applies when nothing is left today and tomorrow has ≥ 1 undone item; otherwise the headline stays "All done today". One constant for the desk headline, the hero switch and the onboarding Q2 default "Tomorrow" chip. The spec copy "After 6 PM" becomes "After 8 PM".
3. **Overdue items go into the Today tile, first, in `error`.** Meta shows the original date ("Yesterday", "Nov 25"). They do not enter today's `done`/`total`; they do count in the "N things left today" headline. This reverses the iteration-3 choice "overdue outside Today".
4. **Medium/Expanded edit mode:** the shell override is ignored there, so the desk's edit bar is pinned to the bottom of the content column (560dp, centred, over the scroll). It looks the same as on the phone.

### Owner answers to the SPEC's OPEN_QUESTIONS (2026-11-29)

5. **"Done today" = every item whose `completedAt` falls today, in any list** (option A). Checking an item keeps clearing its reminder as it does now.
6. **Onboarding example tiles stay virtual until first touch.** A real checklist is created only when the user opens an example or adds an item to it, so examples never use up the 5 free checklists.
7. **Voice ("Change by voice") is out of the v1 core, but ships before the feature is released.** It is a separate step in this branch, after step 4 and before the merge. Until then the button is hidden. The approach is decided at that step; the recommended one is desk tools on the existing `chat_agent`.
8. **The desk layout syncs across devices and the web through the Google account — in v1.** This reverses the SPEC's "no sync in v1" recommendation.
9. **One shared "add a widget to your home screen" offer per install.** The existing widget promo (it fires once the user has 2 checklists, `App.kt:3104`) and the desk offer share one flag, `widget_promo_shown`; the menu item "Add to home screen" stays available.

10. **Onboarding Q1/Q2 replaces step 2 ("Try it") of the current `ai_welcome`** for every new install, Android and web (2026-11-29, before step 2). The onboarding paths "own file → Analyze" and "chat / call" go away; Analyze stays reachable from the desk's Quick capture tile and chat from the plate mic. Step 1 (Showcase) is kept.

11. **Today tile row: the new compact 48dp single-line row**, not v1 `TaskRow` (2026-11-29). v1 `TaskRow` carries meta, attachments and priority, so only 2–3 items would fit a tile. Item details still open v1 `ItemDetailsSheet` on tap; the sheet is not duplicated.
12. **Auto-delete of completed items stays as is** (2026-11-29). With `autoDeleteCompleted` on, a checked item is deleted and drops out of "done today". This is accepted as known behaviour; there is no separate done-today log and no extra migration.
13. **The web is out of this branch** (2026-11-29): «на веб не надо, веб не трогай — там будет новая версия на JS, сделаем в той ветке». The web is being rebuilt as a React SPA (ADR 11-18), so the desk, its layout sync and the Q1/Q2 onboarding land there. In this branch:
    - no `wasmJsMain` / `init.js.template` changes. `WasmFirestoreSyncDataSource` keeps the interface default "unsupported", same as iOS, so desk sync is off on the web;
    - the wasmJs build must stay green, and the web keeps today's Home and onboarding. Step 4 gates the desk Home default and the Q1/Q2 onboarding (decision 10) to Android, so a merge to `master` does not ship a half-built desk to the web;
    - the "sync: web" row of FEATURE_SPEC §14 moves to the React SPA work.

Decided by the main agent, technical:
- With the hero on Tomorrow, the overflow row uses its own string "%d more tomorrow".
- The desk's bottom padding is its own 16dp only. The shell content slot already ends above the plate, so "plate height + 16dp" would reserve the plate twice.
- Glance `track` under dynamic colour and the storage for the "Match wallpaper" setting go into the SPEC's persistence section. The colour rule is implemented in step 3.

## Carry into step 4 (feature-expert IMPLEMENT)

Collected from the step 2 reports and its gate review. Each item is a defect or gap once the desk is wired, so step 4 must close all of them.
- **Contract gaps from compose-expert (11):**
  - `fillId` on `DeskTask` / `DeskTileData.Checklist`. This one blocks Today ticks.
  - Intents for "Choose list", "Change by voice" and adding Checklist/Progress from the gallery.
  - The preset catalog.
  - `DeskGhost` in `Content`.
  - Edit-mode repack without the brief.
  - `highlightItemId`.
  - `nowMillis`.
  - **`overdueCount` in `DeskTileData.Today`.** The UI counts only shown rows, so "N overdue" undercounts when overdue items overflow (gate 2.3b spec finding 2).
  - Wide overflow in the header.
  - Snackbar `subject` per kind.
  - Q1/Q2 state: picks, the default chip by `DESK_EVENING_START_HOUR`, the verb at the cursor, real template names in the mini-tiles.
- `DeskTodaySummary.kt` still has its own `DESK_EVENING_START_HOUR = 18`. Switch it to `core.common.api` (20) and rewrite the Step 0 tests under owner decisions 2–3, listing every case.
- The widget promo events in `App.kt` must carry `variant = second_checklist`, and the desk offer `desk_first_tick` (§10.1). `App.kt` should go through `WidgetOfferGate.tryClaim()` rather than `isShown`/`markShown`.
- Call `resolveHomeView` in the splash before onboarding; inject `DeskSyncRepository` at start; handle `RestoredFromAccount` even when the desk VM is not subscribed (the flow has no replay).
- On Medium/Expanded the edit-mode navigation inset may be applied twice to the snackbar and scroll padding (`DeskScreen.kt`, gate optional). Check it on the 600dp frame when wiring.
- Remove the old "Try it" step together with the Q1/Q2 wiring (owner decision 10) — on Android only. On the web, keep today's onboarding and Home (owner decision 13).
- Export wiring (step 3, iteration 10):
  - on `RequestPinWidget`, call `DeskWidgetPinner.requestPin(spec)` from `viewModelScope`. It suspends until the user answers, for up to 3 min. Then send `ExportResult(tileId, outcome)`;
  - read `isPinSupported()` first, to pick the `export-manual` sheet;
  - an `Example` tile must be materialised before export, or "Add to home screen" hidden on it. Otherwise the launcher gets a "Choose a list" widget.
- Move the widget analytics literals (`surface=widget`, `desk_export` / `launcher_picker`, `occurred_at_ms`) from androidMain into `AnalyticsEvents` (core/common).
- A malformed cloud desk document logs `AppLogger.error` on every fetch and snapshot (iteration 9). `DeskSyncRepository` should log it once per document version, not on every retry.
- MCP / Telegram toggles do not set `completedAt` yet — the MCP row in FEATURE_SPEC §14.
- Mapping `desk_tile` → `DeskTileBinding`:
  - `isBindingUnresolved()` → `PendingChecklist` (Loading, never the default fill);
  - the same with `checklistPullSettled` → `SourceGone`;
  - otherwise → `Checklist(checklistId, fillId)`.

## Лог итераций

### Итерация 1 — 2026-11-29 — Step 0 (feature-expert, compose-expert, android-platform-expert, mobile-tester) → committed `631a715a`, gate READY WITH WARNINGS, emulator PASS

Details: `docs/archive/home-deck-step0-prerequisites-2026-11-29.md`.

### Итерация 2 — 2026-11-29 — feature-expert Mode: SPEC → `docs/designs/home-desk-2026-11-27/FEATURE_SPEC.md` + contract (`DeskLayoutModel.kt`, `DeskScreenContract.kt`, `DeskExportContract.kt`, `DeskLayoutModelTest`) → compile OK, desk tests green (Layout 3/3, TodaySummary 17/17)

Findings that change the plan. (1) `completedAt` needs no Room migration, because items ride in `itemsJson`; the only v1 migration is 19 → 20 for `desk_tile`. (2) Checking an item clears its reminder (`InboxViewModel.kt:1252`, `ChecklistDetailViewModel.kt:1042`, verified by the main agent), so Step 0's `done`/`total` count 0 done in prod, and its tests use checked items with a due date the app never produces. (3) The spec's de-dup rule contradicts its own frames, so the SPEC picked the rule that reproduces both. (4) Onboarding cannot see `feature/home`, so the evening constant moves to `core/common/api` and the Q1 choice reaches the desk through DataStore. Five owner questions were opened; the answers are items 5–9 above.

### Итерация 3 — 2026-11-29 — feature-expert Mode: SPEC (amend for owner answers 5–9) → FEATURE_SPEC §5.1/§5.4 layout sync, §9.1 virtual examples, §10.1 shared widget offer, step 5 voice; `DeskSyncData.kt` contract → compile OK, desk tests green, leak scan clean, no new owner questions

Sync design: one Firestore doc `users/{firebaseUid}/desk/main` with `tilesJson`, last write wins on the doc's `updatedAt`, and a PENDING_UPLOAD guard like `mergeRemoteChecklist`. A signed-in guest reconciles in three cases: no server layout, an untouched seed, or a hand-edited layout (server wins, with Undo). A `match /desk/{deskId}` rules block must be deployed before any build that syncs. `home_view` is deliberately not synced. Open for step 5: a `chat_agent` turn costs credits, but the design promises free move/resize/remove.

### Итерация 4 — 2026-11-29 — gate 2.3b review (5 spec findings, all confirmed) → feature-expert fixed 1–4, main fixed 5 → compile OK, desk tests green, leak scan clean

(1) One overflow formula: `rows.size + overflowCount = overdue + hero-day pending`. (2) §4.1 now reads two streams: pending from default fills for the rows, and checked items with `completedAt` from all fills for "done today". (3) Only pending overdue stays out of `done`/`total`; a checked item counts by `completedAt` whatever its origin. (4) `desk_tile.raw_json` keeps the full cloud JSON of each tile and push overlays known fields on it, so unknown fields survive an older client; the doc is written with a merge-set. (5) DESIGN_SPEC §1.4 and Q2 now say 8 PM.

### Итерация 5 — 2026-11-29 — core-expert: core + sync data (`completedAt` + `withChecked(checked, atMillis)` at every check site, completed-items stream, `desk_tile`/`desk_state` + `MIGRATION_19_20`, DataStore desk keys + `home_view` resolver + `WidgetOfferGate`, `DeskSyncRepository`, `DeskStarterCategory` Q1 → template) → checklist 388/0, datastore 14/14, home 824 (only the known `CaptureDockShoulderTest` 2 red), create 67/0, wasmJs + assembleDebug OK

Beyond the SPEC: push writes `updatedAt = max(now, last local edit)`, as `SyncRepositoryImpl` does; an untouched tile is pushed as its `raw_json` byte for byte; the onboarding hand-off interface sits in `core/common/api` because onboarding has no datastore dependency. `withChecked` has no default on purpose, so a missed site fails to compile; AI-proposed checks in Analyze preview pass `null`. Left for step 4: switch `DeskTodaySummary` to the shared constant 20, call the resolver in splash, inject `DeskSyncRepository` at start, and add `variant` to the widget promo events. Open product question for step 4: an item auto-deleted right after its tick (`autoDeleteCompleted`) drops out of "done today".

### Итерация 6 — 2026-11-29 — compose-expert: step 2 UI (`presentation/desk/ui/**`: DeskScreen/Content, DeskGrid `Layout` with overlay tags, 7 tiles × sizes, menu, edit bar Compact/560dp, gallery, export sheets; onboarding `deskseed/` Q1/Q2 + MiniHome; strings en/ru/hi; `AppButtonTonal`) → 47 desk + 15 onboarding frames in `build/ux-report/` (not goldens), home/onboarding/designsystem green except the known `CaptureDockShoulderTest` 2, wasmJs compile OK

The main agent checked `desk_02` against `desk-active`, and `desk_16`/`desk_17` for the voice flag. Eleven CONTRACT_GAPS go to step 4; the blocking one is that `DeskTask` has no `fillId`, so Today ticks cannot become intents. Departures from the design: 24h time (project convention), Material icons (`GistiIcons` does not exist), a hand-built snackbar, and the Today row is a new 48dp single-line row rather than v1 `TaskRow` (taken to the owner).

### Итерация 7 — 2026-11-29 — gate full 2.3b (two reviewers): Standards clean · Spec 3 confirmed → (1) fixed by core-expert, (2)(3) carried into step 4 → `DeskSyncMergeTest` RED 2 → GREEN 18/18, checklist 390/0, assembleDebug OK

(1) A half-resolved binding (the list is on the device, the extra fill not yet) lost `fillCloudId` on push, so the other device rebound the tile to the default fill. Push now keeps the last known cloud id, and `isBindingUnresolved()` re-resolves the tile after a pull.

### Итерация 8 — 2026-11-29 — mobile-tester: emulator Pixel_9 (`emulator-5554`), tick regression after `completedAt` → PASS

Inbox, checklist detail and FillDetail all check and uncheck, the state persists across navigation and a force-stop, and checking an item still clears its reminder. `step0-regression.sh` is green. The new flow `tests/device-flows/item-tick-regression.sh` passed twice, the second time without an LLM. Not covered: onboarding (the data was kept, so it never showed), fill reset (only `ReminderReceiver` calls it), and ticks from AI chat and the launcher widget. No FATAL or app-code errors in logcat. Rows carry no `resource-id` (`testTagsAsResourceId` is missing), so the flow taps by tree order.

### Итерация 9 — 2026-11-29 — android-platform-expert: sync Android (`AndroidFirestoreSyncDataSource` desk methods on `users/{uid}/desk/main`, manual map both ways) → mapping 21/21, existing mapping 8/8, `DeskSyncMergeTest` 18/18, assembleDebug + wasmJs compile OK <!-- docs-leak-scan: reviewed — test counts and a Firestore path, no user metric -->

Upload is a merge-set. A missing document gives `Success(null)`. A malformed document is logged and returned as `AppResult.Error`, never thrown. A missing `tilesJson` counts as malformed on purpose. Defaulting it to `"[]"` would let the first-sign-in reconcile silently adopt an empty desk over the untouched seed. The web's serializer would default it, which is a note for the SPA track. Step 4 has to cap the logs: a malformed cloud document logs an error on every fetch and every snapshot. Not run against real Firestore: the emulator is signed out and the rules are not deployed yet.

### Итерация 10 — 2026-11-29 — android-platform-expert: step 3 Glance export (7 desk kinds, one `DeskGlanceWidget`, pin port `DeskWidgetPinner`, configure-activity desk branch, `DeskGlanceTrackRole`, deferred tick analytics) → widget host tests 28/0 (17 new), assembleDebug + wasmJs compile OK, 7 providers registered on the emulator

Pin port:
- `DeskWidgetPinner`, in `feature/home/.../desk/`, has a common `UnsupportedDeskWidgetPinner`. The web and iOS keep it.
- `AndroidDeskWidgetPinner` overrides it in `androidAppModule`.

`Cancelled` is a heuristic. The platform sends no cancel signal, so "the activity resumed and no callback arrived within 2 s" counts as cancelled.

Launcher ticks:
- Each one is queued on disk (at most 200) and sent as `item_checked` / `item_unchecked` with `surface=widget` on the next `MainActivity.onResume`. Amplitude does not initialise in background processes. <!-- docs-leak-scan: reviewed — 200 is the on-disk queue cap, not a metric -->
- `widget_item_toggled` is unchanged. A tick on a missing item now shows a toast instead of doing nothing.

Quick capture is an "Open in Gisti" tile on the launcher, which DESIGN_SPEC §5.4 allows. Glance layouts are not rendered: the module has no Glance preview setup, so the visual check moves to the emulator pass.

### Итерация 11 — 2026-11-29 — gate 2.3b on step 3 + sync (two reviewers): sync clean; 6 widget defects confirmed → android-platform-expert fixed 5 of 6 + all minor, then stopped at the owner's priority change → widget host tests 36/0, assembleDebug + wasmJs compile OK

Priority change: «лучше сделать сначала экран внутри апки — и на нём фокус». The launcher-widget emulator pass was stopped halfway; it had reached the classic widget bind. Step 4 (feature-expert) started in parallel.

Fixed:
- a desk tick with a stale `itemId` ticked the item at the same index; now it shows the "not found" toast;
- Today on the launcher ignored the evening Tomorrow hero;
- 40dp-tall widgets said "All clear" over open items;
- the pending-pin slot leaked into the next launcher-picker add; it is now token-bound and in-flight only;
- tile bodies did nothing on tap;
- the Next reminder layout now follows §5.4;
- `widget_added` was reported twice;
- some failures were swallowed without a log.

Left for later, step-3 leftovers:
- **P4:** a widget bound to a non-default fill does not refresh after in-app edits.
- **The launcher emulator pass:** the 7 kinds, ticks, "Removed from Gisti", and a regression pass on the classic widget.
- **Possibly pre-existing, unconfirmed on a device:** `OpenChecklistAction` starts `MainActivity` with `checklist_id` but without `ReminderReceiver.ACTION_OPEN_CHECKLIST`, and `MainActivity.extractDeepLinkChecklistId` ignores such an intent. A tap on a widget's list may open the app without opening the list, the classic widget included. Check it on the emulator before fixing.

Launcher deviations kept as is:
- Today shows 1 row at 110dp, not 2;
- no list name, priority flag or header icon in rows;
- no CTA rows on the all-done and empty states;
- the repeat line shows only the base cadence;
- Week ahead opens Calendar as a whole tile.

### Итерация 12 — 2026-11-29 — feature-expert IMPLEMENT milestone A: the desk is Home on real data (Android only) → feature/home 934 tests, 2 red = the known `CaptureDockShoulderTest`; desk suites green; assembleDebug + wasmJs compile OK

New in `feature/home/.../presentation`:
- `desk/`: `FirstFitDeskPacker`, `DeskDerivation` (brief, seed, edit ops), `DeskRepository` (one transaction per op, undo from a raw-row snapshot), `DeskViewModel`, `DeskRoute`, `HomeViewHolder`, `HomeTabRoute`;
- `itemsheet/ItemCheckWriter`: the one tick path, now also used by `InboxViewModel.setTaskChecked`.

How it is reached:
- `HomeTabRoute` inside `entry<AppNavRoute.Inbox>` picks Inbox or the desk. The `HomeViewToggle` sits in both headers.
- `resolveHomeView` runs in `SplashViewModel` before navigation, through `HomeViewStartup` in core/common.
- Desk support is `isWidgetSupported()`, so the web and iOS keep today's Inbox (owner decision 13).

`DeskTodaySummary` now uses the core evening constant (20). The Step 0 test cases were rewritten under decisions 2, 3 and 5, each case with its reason in the agent's report. No assertion was weakened.

Departures and stopgaps:
- The packer places tiles in columns 0 and 2 only.
- Row details open the checklist detail with the item focused; the shared `ItemDetailsSheet` comes in B.
- Not wired yet, deferred to milestone B:
  - "+ Add for today" and "Set a reminder" open a temporary Inbox;
  - export is hidden;
  - the pin offer is off;
  - `DeskSyncRepository` starts when the desk first opens, not at app start;
  - edit mode does not survive process death.

### Итерация 13 — 2026-11-29 — mobile-tester: emulator pass of milestone A (`emulator-5554`) → desk works end to end, `item-tick-regression` + `step0-regression` PASS, no crash; 5 defects → feature-expert (behaviour) ∥ compose-expert (visual)

Passed:
- toggle to the desk, and the choice survives a cold start;
- edit with resize, remove + Undo, adding a Checklist tile with real rows, all persisted;
- Quick capture → Analyze and back;
- "N more today" → Inbox and back;
- a tick through Next reminder Done and through a Checklist tile row shows up in Inbox and in the detail screen.

New flow `tests/device-flows/desk-home-smoke.sh`: PASS.

Defects:
1. System Back in edit mode closes the app.
2. Today is empty when its only task went to Next reminder: "1 more today" plus a tick hint with no row.
3. The grid has holes: the packer uses columns 0/2 only.
4. Content scrolls under the status bar.
5. Large tiles do not fill their height, and a new tile lands below the fold.

The desk has no testTags, so the flow taps by text and position.

The tester expected an item unticked from Inbox to come back to Today. It cannot: a tick clears the reminder, and owner decision 5 keeps that.

### Итерация 14 — 2026-11-29 — feature-expert: emulator defects 1–3 (behaviour) → DeskDerivation 30/0, DeskTodaySummary 28/0, DeskPacker 11/0, screenshot matrix 47/0, assembleDebug + wasmJs compile OK

1. **Back.** System Back now closes the tile menu first, then the sheet, then leaves edit mode. The handler for edit mode is in `DeskRoute`. The tile menu needed one line in `DeskScreen.kt`, because its state is local to the screen.
2. **"Once on Home" rule.** It replaces the old FEATURE_SPEC §4.2 rule, which itself produced the empty Today:
   - Next reminder takes a Today row only when Today has other rows;
   - otherwise the row stays in Today, and Next reminder shows the next item not already listed, or collapses;
   - "N more today" never counts the item Next reminder shows;
   - the tick hint appears only with a tickable row.

   Two milestone-A test cases were rewritten for the new rule, from 2 more to 1 more.
3. **Edit-mode holes.** In edit mode the brief collapses to one line, but tiles were still packed around it. User tiles are now packed separately, below the brief line.

   Packing only columns 0/2 is not a departure. All widths are 2 or 4, so it equals a full scan, and tests pin that.

   The 04k hole stays. It is a free 2-wide cell, and every later tile is 4-wide; placed tiles do not move under §3.3. Closing it would need a change to the packing rules, which is a design or owner decision.

### Итерация 15 — 2026-11-29 — compose-expert: emulator defects 4–5 (visual) + testTags; main: `testTagsAsResourceId` in `MainActivity` (debug only) → desk tests 157/0 (54 screenshot frames), assembleDebug + wasmJs compile OK

Why the screenshot matrix missed the row defects: it rendered at xhdpi, where every dp is a whole number of pixels. At the emulator's 420dpi a Large tile's header plus three 48dp rows overshoots the tile by 1px, so a row was dropped. The matrix now also runs at 420dpi, with real status-bar insets and scrolled frames.

Fixes:
- the status-bar padding sits outside the scroll, as in Inbox;
- rows fit with 2dp of tolerance, and `DeskFitRows` sizes from the measured height, adding "N more" only when rows truly do not fit;
- the Free-day disc and the Week dots;
- a new tile scrolls above its snackbar. The UI infers the tile, since the contract has no `revealTileId`;
- the tags `desk_*`.

Open:
- Today still keeps a ~70dp band when its only item belongs to the reminder: `todayRowCapacity` in `DeskDerivation` is a fixed 2. Feature layer.
- Week ahead Large has an empty band.
- The Example Square tiles now show 1 row + "2 more" instead of silently dropping the third row. Needs a design check.

### Итерация 16 — 2026-11-29 — mobile-tester: device flows updated for desk Home → `desk-home-smoke`, `item-tick-regression`, `step0-regression` PASS ×2 each (one run of each starting from Home = desk), no crash

Changes to the device flows:
- `desk-home-smoke` follows the "once on Home" rule: a sole today task is a Today row, and the tick goes through `desk_today_row_<id>_check`.
- It now selects by the `desk_*` tags and checks Back: the tile menu, then edit mode, then the app stays in the foreground.
- It checks scrolling: the scroll container starts at the status-bar edge.
- New helper `open_inbox_list` in `_analyze-common.sh` switches from the desk to the list. The two regression flows use it, and none of their assertions changed.

Found, not fixed yet:
- Edit Home's Done scrolls with the tiles, and after an add it can sit under the status bar.
- The "<Tile> widget options" text sits on a child node, so two tiles of the same kind share one tag.

Committed as `afb86c72` (milestone A plus the fixes from iterations 14–16).

### Итерация 17 — 2026-11-30 — compose-expert: desk UI tails → desk tests 161/0 (57 screenshot frames), assembleDebug + wasmJs compile OK

- Edit Home's header (title, Done) is pinned above the scroll in edit mode only, and the reveal-after-add scrolls within the area below it.
- Each tile's options button carries its own label and a per-instance tag, `desk_tile_<kind>_<tileId>_options`. `desk-home-smoke.sh` must switch to the id form or the `desk_tile_<kind>_` prefix.
- Week ahead Large is filled with seven full-height day columns.

The reveal still infers the new tile until feature-expert adds an explicit field.

### Итерация 18 — 2026-11-30..12-07 — feature-expert IMPLEMENT milestone B, part 1 (the session ended before it was logged; the main agent reconstructed it from the diff on 12-07) → home/checklist/create 983 tests, only the known `CaptureDockShoulderTest` 2 red; assembleDebug + wasmJs compile OK

Closed from the step-4 carry list:
- export: `RequestPinWidget` → `DeskWidgetPinner.requestPin` from `viewModelScope`, `isPinSupported()` picks the manual sheet, and an `Example` tile is materialised before export;
- the pin offer goes through `WidgetOfferGate.tryClaim()`, shared with the `App.kt` promo, which now sends `variant = second_checklist`;
- Examples materialise on first touch (open, tick, add item) through `CreateChecklistFromTemplateUseCase`, now the one "Use" path that `TemplatePreviewViewModel` shares;
- `DeskSyncEventRelay` starts sync with the app (Android only) and holds `RestoredFromAccount` until the desk consumes it;
- `DeskSyncRepository` logs a repeated failure as an error once per distinct failure, capped at 32 keys;
- the contract gained `revealTileId`, `highlightItemId`, `ghost`, `nowMillis` and `Today.candidateRows`;
- edit mode is kept in `SavedStateHandle`;
- the `DeskOnboardingLanding` hand-off exists on the desk side;
- the widget analytics literals moved to `AnalyticsEvents`;
- new device flow `tests/device-flows/desk-widget-picker.sh`.

Still open in milestone B:
- the shared `ItemDetailsSheet` on the desk. A row's right 70% still goes to `FocusItemInList`, the interim;
- onboarding Q1/Q2 in place of "Try it" on Android, with `DeskOnboardingLanding.offer` called from onboarding. Today nothing offers to it. **Deferred by the owner on 2026-12-07** («давай пока без онбординга»): milestone B goes on without it, and Android keeps today's `ai_welcome` (Showcase → Try it) until the owner brings it back. The order is the owner's: first the owner checks the desk itself on a device, then onboarding is built, and only if the desk is accepted. Decision 10 is on hold, not cancelled. The Q1/Q2 UI in `deskseed/` and the desk-side landing stay in the code, unwired.

### Итерация 19 — 2026-12-07 — feature-expert: the shared `ItemDetailsSheet` on the desk → feature/home 988 tests, only the known `CaptureDockShoulderTest` 2 red; `DeskViewModelTest` 18/18 (5 new); Inbox sheet tests green and unchanged; assembleDebug + wasmJs compile OK

The sheet's logic moved out of `InboxViewModel` into a shared `itemsheet/ItemSheetController`, about 680 lines. The UI is `ItemSheetHost`. Inbox delegates to the controller through `InboxItemSheetBridge` and keeps only "move to project" and "open project". The desk opens the same sheet over the row's own fill. It watches that row live, keeps the target in `SavedStateHandle`, and "Change time" opens the sheet with the reminder. The interim `FocusItemInList` is removed.

Behaviour changes, Inbox included:
- deleting from the sheet now cancels the item's alarms;
- Inbox delete looks the row up across all pages, not only the selected one.

A double snackbar after the desk's own delete ("deleted" + "gone") was caught by a red test and fixed.

Still open from the carry list, found by the gate Spec review on 12-07: MCP and Telegram toggles still do not set `completedAt` (FEATURE_SPEC §11.2, `mcp-server/src/mutate.ts` `toggleItem` + `FILL_ITEM_KEYS`). An item ticked from the bot or an MCP client never counts as "done today" on the desk. It is a Worker change and goes live on its own deploy, so it is not folded silently into the app milestone.

Still interim: "+ Add for today" and "Set a reminder" with no item still raise the Inbox input dock. The desk has no input surface of its own, which needs design (`@design-expert`). "Move to project" is not offered on the desk, a product call.

### Итерация 20 — 2026-12-07 — gate full 2.3b on milestone A+B (two reviewers, range `07a3006a` → working tree, 66 files): Standards 3 hard + 7 judgement · Spec 2 → feature-expert fixed 4 with red-first tests → feature/home 993 tests, only the known `CaptureDockShoulderTest` 2 red; `DeskViewModelTest` 23/23; assembleDebug + wasmJs compile OK

Fixed:
1. **Spec.** The shared sheet's delete, rename and "Important" wrote the checklist template for any fill. The desk opens the sheet over extra fills (a bound tile; a "done today" row from any fill), so deleting an item of "Trip May" would remove it from every future fill. Now the template is written only for the default fill; extra fills are fill-only, as in `FillDetailViewModel`. Inbox always uses the default fill and is unchanged. `ChecklistRepositoryImpl.togglePriority` itself still writes the template for any fill (pre-existing) — the controller no longer calls it for an extra fill.
2. **Standards.** `firstTickDone` read: silent `getOrDefault(true)` now logs a warning and rethrows cancellation.
3. **Standards.** `recomposeBrief` after enabling the brief and `markFirstTickDone` no longer swallow cancellation or report it to Crashlytics.

Triaged as pre-existing: the attachment quota falls back to the Free constant while limits are not loaded (Inbox and detail did the same before the epic). The second Spec finding (MCP/Telegram `completedAt`) is recorded under iteration 19 as open.

### Итерация 21 — 2026-12-07 — mobile-tester: emulator pass of milestone A+B (`emulator-5554`, Pixel launcher) → the desk works end to end, no crash, no `Desk*`/`ItemSheet`/`Inbox` errors in logcat; flows: `item-tick-regression` PASS, three flows FAIL on test data or the launcher, not on the app; 2 launcher-widget defects

Passed on screen:
- desk overview and scroll;
- the shared sheet from a Today row: reminder, Important, rename, delete with a snackbar;
- "Change time" from Next reminder opens the reminder picker;
- Edit Home: resize, remove + Undo, add from the gallery;
- edit mode survives process death when reopened from Recents;
- Back order: menu, then edit mode, then the app stays;
- export: the in-app sheet, the system pin dialog, the widget on the launcher, a launcher tick reaching the app;
- the Inbox sheet still has "Move to project".

The install on the emulator was fresh, so onboarding was skipped and the test data was made by hand. As a result two things were not checked: the first-tick pin offer and Example tiles materialising.

Flow failures, all script or data:
- `desk-home-smoke` got as far as the cold-start step and then lost the Week ahead scroll target to a project of the same name. It also hit a CSAT sheet once and a keyboard Back timing once. The script was updated for the per-instance option tags.
- `step0-regression` needs more than one project, so the list can scroll.
- `desk-widget-picker` cannot remove its widget: the current Pixel launcher shows no "Remove" on long-press. Two test widgets are left on launcher page 2.

Defects, step-3 launcher scope:
1. The launcher Checklist widget shows one row on 2×2 with three open items, and the rest of the widget is empty. The in-app preview offered "Large" and drew three rows, but the system dialog pinned 2×2.
2. A tick on a launcher widget brings the app to the front while it is in the background: `ToggleItemActivity` starts in the app's task. The tick itself is saved. This is pre-existing: the classic widget uses the same trampoline (`ChecklistWidgetContent.kt:165`), and its manifest entry (`androidApp/src/main/AndroidManifest.xml:391`) has no `taskAffinity=""`.

Visual, known from iteration 15: a tile with a single row keeps an empty band below it (Today, Projects Square, Checklist Large).

Merged `origin/master` into the branch (`a8281de6`, docs + `AnalyticsTracker` only). The WIP stays uncommitted until the milestone-B gate.

### Итерация 22 — 2026-12-10 — main: milestone B committed (`35ae3b69`, owner's go) + `origin/master` merged (`bd9e602f`, landing only); compose-expert: R4 restyle of the desk tiles → feature/home + designsystem 993 tests, only the known `CaptureDockShoulderTest` 2 red; new `DeskTileTokensTest` green; wasmJs compile OK

**Owner scope (2026-12-10): «нужно поменять только виджеты».** R4.1's page ground `#F1ECE4` and bottom chrome `#E4DED3` are NOT applied. The page, bottom chrome, desk header and Inbox are unchanged; tiles separate by the white surface plus the `#DDD6CA` border.

What landed:
- **Tokens:** `core/designsystem/.../theme/DeskTileTokens.kt` holds `AppAccent` (6 accents, the avatar-palette order), `AppAccentColors` (ink/text/tint/onText), and `AppDeskColors`: one `TINT_SHARE = 0.16f` plus `mix()`, `accentFor(id)` on the same index as `GistiColors.paletteIndex` (so a list matches its avatar), and the tile surface/border/divider/meta colours. It also holds `AppDeskShapes`. The avatar palette is untouched, because the R4 inks are brighter than `tintContentLight`.
- **Components:** `AppRoundCheckbox` and `AppProgressRing` got optional colour params and a `centre` slot, with defaults, so their other call sites are unchanged.
- **Tiles:** R4.3 anatomy and R4.4 accents in `DeskTileParts.kt` and `DeskTiles.kt`.

Departures:
- The header icon uses the accent `text` tone, because peach and amber `ink` fall below 3:1 on their own tint.
- The low Progress tile has no icon plate, so the title fits.
- A done Today row hides its list chip.

CONTRACT_GAPS for `@feature-expert`:
- `DeskWeekDay` has only a dot count, so the Week dots are all blue, not the list colours.
- `DeskProjectSummary` has no done/total, so there is no 4dp project bar.
- `DeskCaptureKind` has no Voice.
- There is no habit tile and no AI summary tile (v1b).

Seen by the main agent: `desk_02`, `desk_36` and `desk_27` match the canvas hierarchy.

### Итерация 23 — 2026-12-10 — gate full 2.3b on R4 (one reviewer, range `bd9e602f` → working tree): Standards 0 hard + 2 judgement · Spec 6, of which 2 triaged out against the canvas; compose-expert fixed the rest together with two 360dp ru defects the main agent found → same test results; assembleDebug + wasmJs compile OK

Fixed:
- an overdue item that is also important rings red on the desk;
- a desk progress ring keeps its number at 100% ("9/9 · 100%"), because `AppProgressRing` now shows `centre` when complete;
- the Square reminder shows the repeat line and the note again; the note drops first when space runs out;
- the reminder status chip never ellipsizes: the plate gives way, then the chip wraps. On 360dp ru it reads "Через 25 мин" in full;
- a Today list chip shows only when the task title fits beside it in full; otherwise the title gets the room;
- `AppDeskColors.missedAccent()` is a token; the dead `desk_reminder_status` string is removed; the KDoc is updated.

Triaged out:
- Checklist, Quick capture and Projects headers have no icon plate, and the Projects count is grey. The canvas has them the same way.

Declared deviation: the Today plate stays 32dp, not 36. At 36dp the header is 44dp tall and the Wide Today tile loses a row.

Still open:
- At 360dp and fontScale 2.0 (`desk_06`), a ~30dp band remains under "N more today".
- No matrix frame shows the Small reminder at 360dp in ru/hi.

Outside the branch, found by the reviewer and confirmed by the compose-expert's render of `%%`: `paywall_save_percent` is "Save %1$d%%" in en/ru/hi. Compose Resources does not unescape `%%`, so the paywall badge likely reads "Save 50%%" in prod. Not fixed here; this is a separate task for `master`.

### Итерация 24 — 2026-12-10 — owner installed R4 (`e4983709`) on the Pixel 9 and found the layout broken; compose-expert + feature-expert fixed the device-config defects → feature/home 1020 tests, only the known `CaptureDockShoulderTest` 2 red; assembleDebug + wasmJs compile OK

The cause: the owner's phone runs display size 460dpi (physical 420), ~375dp wide, at fontScale 1.3. The matrix had 360/412dp and large fonts only at the stock density, so this combination was never rendered. The compose-expert added the device config as frames 61–71, rendered "before" frames matching the owner's screenshots, and then fixed:

- Projects / Checklist Wide showed "N more" and zero rows. Root: `deskFitRowCount` reserved the overflow line first, so on a one-row tile at fontScale 1.3 (the owner's phone setting) nothing was left for a row. The new pure `deskFitRows` drops the line when it would take the last row.
- The "ai 1/3" Progress tile had all its spare height in one band. The header, bar and fill name are now one centred group.
- The empty Next reminder read "Next re…" and wrapped "+ Add reminder". `DeskQuietHeader` and `DeskFooterAction` are now measured: the icon drops only when that makes the text fit whole.
- Edit Home drew the "Drop a small widget here" slots over the Morning brief and its "Fixed" chip. Root: `packDesk` returned `brief.holes + users.holes` while the brief is collapsed to one locked row in edit mode, so `DeskGrid` shifted those slots to negative rows. Edit mode now offers only the user grid's holes, and `DeskGrid` never draws a slot above `rowOffset` (red-first `DeskDerivationTest.editMode_dropSlotsAreOnlyTheUserGridsHoles`).
- Sparse lists left big empty bands. The feature-expert added `DeskIntent.AddItemToChecklist(checklistId, fillId)`. It opens the list's or fill's own detail screen (v1 surface), or the capture dock for an Inbox-bound tile. The tiles now show "Add an item", an empty-list body and a progress strip.
- Today with a single task left an ~83dp band. The brief's Today now renders Wide when it has exactly one candidate row, nothing recently done and no first-run hint. Only the rendered size changes; the stored Large and its placement are kept, so the tile menu and the resize guard still work. The owner chose to keep the "Add for today" shortcut as a round "+" in the Wide header (`desk_today_add`, same `AddItemFor` intent).

The feature-expert fixed navigation. "Add for today" opened the Inbox in its transient mode, which only Back leaves, and the header toggle is hidden there, so the owner was stuck in the list. `HomeViewHolder.openTransientCapture` now ends the transient list when the capture dock closes (`captureDockOpen` comes from `App.kt`). `InboxScreen` no longer closes a just-requested dock on its first `Loading` frame. Red-first tests are in `HomeViewHolderTest` and `InboxAddTaskRowTest`. "Add reminder" goes through the same path.

A mobile-tester emulator pass on the same config confirmed all five owner defects fixed. It also found a crash: ticking a row on a Checklist tile that then drops a row throws `IndexOutOfBoundsException` in the tile's row list (tested on a build before the "Add an item" and "+" rounds). It also found more defects: long-press on a tile header navigates, fs1.3 truncations, the Add-for-today item gets no date, Projects order, lost scroll position, edit vs desk packing mismatch, the gallery preview size, and navigation after creating a project. Both specialists are on them (iteration 25). The flows are `tests/device-flows/desk-reverify.sh` (PASS) and `desk-checklist-tile-tick.sh` (reproduces the crash).

In parallel, the owner asked to rethink the Inbox header, where credits, the view switch and display options share one row. The design-expert wrote `docs/designs/inbox-header-2026-12-10/DESIGN_SPEC.md` with variants A, B and C. It found a P0: at 0 credits on 375dp at fontScale 1.3 (the owner's phone setting) the "Get More Credits" chip pushes ⋮ off-screen, so Rename and Delete project become unreachable. The variants went to the owner on a picker page, and the choice is pending.

### Итерация 25 — 2026-12-10 — compose-expert + feature-expert fixed the emulator-pass defects; mobile-tester re-verified twice on the owner's config → feature/home 1048 tests, only the known `CaptureDockShoulderTest` 2 red; assembleDebug + wasmJs compile OK; APK installed on the owner's Pixel 9

- **Crash on ticking a row.** Root: `DeskFitRows` composes rows with `subcompose(FitRowSlot(i)) { row(i) }`. When the list shrinks, the new lambda recomposes the slot past the new end before the layout drops it, so `lines[i]` throws `IndexOutOfBoundsException`. The slot now renders only while `i < liveCount`, read through `rememberUpdatedState`, the same way LazyLayout guards its item slots. Red-first tests: `DeskFitRowsShrinkTest`.
- **Long-press on a tile header opened the list.** `detectDragGesturesAfterLongPress` does not consume the release. `Modifier.longPressSwallowsInnerClick()` now consumes it on the Initial pass when the finger did not move. Red-first: `DeskTileLongPressTest`.
- **ANR on resizing the Projects tile from Large to Square in Edit Home.** It took two fixes; the root was confirmed on the emulator by logging measure passes.
  - The first fix let only the lookahead pass decide the rows and made the approach pass reuse that decision. It is kept, because it closes a separate real failure: placing a slot that lookahead never measured. That case is pinned by `DeskFitRowsLookaheadTest`. It did not stop the ANR.
  - The "new content lambda per measure pass" hypothesis was tested with a stable-lambda build and refuted: no recomposition, same loop.
  - Real root: rows that no longer fit were queried for intrinsics but never measured. Each kept a pending lookahead remeasure that bounced back to `DeskFitRows`, so lookahead looped inside one `measureAndLayout`. Hidden rows are now measured and not placed.
  - Robolectric does not reproduce this mechanism; the proof is the device run.
- **Desk jumped about one grid row after any tick.** `briefTodayFitsWide` required `recentlyDone == null`, so ticking an item in any list turned the one-task brief Today from Wide to Large, and an hour later it turned back. Neither render needs the done row to choose the size, so that condition is gone. `briefToday_oneRowPlusRecentlyDone_staysLarge` pinned the defect itself and is now `briefToday_oneRowPlusRecentlyDone_staysWide_withoutTheDoneRow`. The red-first test is `briefToday_oneRow_tickInAnotherList_keepsTheDeskLayout`.
- **Behaviour fixes:**
  - "Add for today" / "tomorrow" seed the capture dock's day chip through `HomeViewHolder.captureDay` → `InboxIntent.OnCaptureDayChanged`, using the same presets as the Today and Calendar tabs. An untouched seed is cleared when the flow ends.
  - The Projects tile ranks projects by most open, then most recent, with empty projects last (`rankProjects`).
  - The desk keeps its scroll position: `onStart` re-emits the last data instead of `LOADING`, and `HomeTabRoute` holds the desk in a `SaveableStateProvider`.
  - "Edit Home" from a tile menu reveals that tile.
  - The gallery preview renders at the size the tile will get (`deskPreviewRenderSize`).
- **UI:**
  - fs1.3 truncations get two-line titles where there is room.
  - `ProjectNameAndOpen` stacks the count under the name when side by side does not fit.
  - Projects gets a "+ New project" row and centred rows.
  - Week ahead Large in edit mode reaches the right edge.
  - Tile containers are tagged `desk_tile_<kind>_<id>`.
- **Not changed, owner decisions:**
  - Edit-mode packing still differs from the resting desk, by design: at rest, user tiles fill holes beside the brief. Making them match would reverse `DeskPackerTest:34` and `DeskDerivationTest:189`.
  - Back after creating a project or deleting a list lands on the v2 root. That is pre-existing `core/navigation` behaviour (`navigateToMainScreen(clearBackStack = true)`), not caused by this branch.
  - Two remaining one-off Today resizes: the first tick ever drops the first-run hint, and ticking Today's only task brings back the empty body.
- **Emulator** (density 460, fs1.3): `tests/device-flows/desk-checklist-tile-tick.sh` and `desk-reverify.sh` both PASS. Projects and Checklist resize Large↔Square with no ANR, and tile bounds are identical before and after a tick.

### Итерация 26 — 2026-12-10 — gate diff review (2.3b) found 2 spec defects; feature-expert + compose-expert fixed both red-first → feature/home 1055 tests, only the known `CaptureDockShoulderTest` 2 red; wasmJs compile OK

- **A repeat "+ Add for today" could open the dock without the Today chip.**
  - Root: `InboxViewModel` deduped capture requests by day (`if (day == captureDay) return`). The end-of-flow `null` never reached it, because `HomeTabRoute` drops `InboxRoute` from composition in the same frame that `HomeViewHolder.closeTransientList()` clears the day. A second Today flow then looked like the first one still running.
  - Fix: every desk start mints a `CaptureRequest(day, flowId)` in `HomeViewHolder`. The dock dedupes by request, not by day: pure `CaptureSeed.onRequest` / `reseed` in `create/TaskDraft.kt`. The intent changed: the old day-only intent (не проверено — removed in this iteration, so it is no longer in the code) became `InboxIntent.OnCaptureRequestChanged`.
  - Red test: `TaskDraftTest.captureSeed_aRepeatFlowForTheSameDay_seedsAgain_evenIfTheEndWasNeverSeen`.
- **Today Large/Square lost its way to hidden tasks.**
  - Root: the shared `deskFitRows` rule "the N-more line never takes the last row" is safe only where the header opens the list (Projects, Checklist). Today's header was not clickable.
  - Fix: the Today Large/Square header opens the day's list (`OpenOverflow`, tag `desk_today_header`), except when empty, in edit mode, or Wide.
  - Restoring the line at the last row was rejected: that is the original "N more and zero rows" defect.
  - Red test: `DeskTodayOverflowReachTest`.
- Also: `DeskFitRows` now measures the "N more" probe without placing it, the same shape as the ANR root fix.

### Итерация 27 — 2026-12-10 — owner's device review, second batch: capture dock as an overlay, header heights + mode-switch animation, widget fit audit, Week ahead Large agenda, Next reminder Wide retired → feature/home 1119 tests, only the known `CaptureDockShoulderTest` shortWindow 2 red; wasmJs compile OK

- **The capture dock squeezed the page behind it.**
  - The owner saw this as half-cut project chips in the Inbox: «шторка должна быть поверх экрана и не должна влиять на экран сзади».
  - Root: `QuickCaptureDock` sat in `AppScaffold(bottomBar)`. Scaffold sizes the content slot as window − bottomBar, and that slot carries the ime ∪ navigationBars padding. With the keyboard up the Inbox page shrank from 411.8dp to 197.9dp (375×412dp window, fs1.3).
  - Fix: a shared `CaptureDockOverlay` (core/designsystem `QuickCaptureDock.kt`), a sibling above the scaffold on Inbox, Calendar and Checklist detail. Plus one full-window scrim, and `rememberDockReservePadding` / `aboveCaptureDock` for list and snackbar room, read in layout only.
  - Deleted, because it only compensated for the slot hosting: `CaptureChromeScrim`, `captureScrimBottomPx`, `CaptureDockTopUnmeasured`, `SettlingSlotHeight`.
  - The App.kt chat dock was already an overlay.
  - Red test: `CaptureDockOverlayTest`.
- **Header:** the List|Home switch is drawn at the credits chip's measured height, `AppCreditsChipDefaults.visualHeight()`. The chip itself is unchanged for other tabs; 48dp touch targets are kept.
- **List ⇄ Home is animated:** `HomePaneSwitcher` (AnimatedContent, `AppMotion` tokens) with the `SaveableStateProvider("home_desk")` inside it. The thumb slides. The transient "Add for today" list only crossfades. Test: `HomePaneSwitcherTest`.
- **Widget fit audit at the owner config:**
  - Quick capture Square squeezed Link into a sliver. It now steps through: column → grid (Photo | PDF / Link) → tight → no header. Every button is ≥ 40dp. Red test: `DeskQuickCaptureFitTest`.
  - Today Large/Square and Progress Square fit better.
  - Audit frames are in the scratchpad, not in the repo.
- **Week ahead Large = 7-day strip + agenda** (owner decision: Large added nothing over Wide).
  - Data: `WeekAhead.agenda` / `agendaOverflowCount`, one source with the dots, `WEEK_AGENDA_CAP = 6`.
  - Week takes no part in the Today/Next reminder dedupe.
  - A tick goes through `DeskItemSurface.Week`.
  - Empty week: "Nothing planned this week" + "Add a task".
- **Next reminder Wide retired** (owner: Small and Wide looked the same).
  - Sizes are now Small and Square. A stored Wide is mapped to Small on read and written back on the next save.
  - The Wide render branch stays: Small renders Wide at fontScale > 1.15 (`FirstFitDeskPacker.renderSizes`). That is why the owner's phone showed the two sizes alike.
- **Open:**
  - 11 `ChecklistDetailRedesignScreenshotTest` goldens differ only at the dock's top corners, which now show the dimmed list. Re-record is pending.
  - The 2 `CaptureDockShoulderTest` shortWindow probes still scan for the dock edge the old way.
  - The switch is now drawn 28dp at fs1.0; the owner may want ~36dp.
- **Emulator pass with a real docked keyboard found three dock defects; all fixed red-first** (`CaptureDockListGestureTest`):
  - Opening the dock with the list at its end jumped it by about 610px. Root: the list read the overlay's height from the previous frame, which was 0 on the opening frame, while the shell bar and the trailing row left. Fix: the overlay records its height in its own measure, is called first in the host `Box` and is raised with `zIndex`.
  - A slow drag over the dimmed list closed the dock instead of scrolling it. This existed at 36f23378. Root: a transparent sibling with `detectTapGestures` sat over the list. Fix: `detectCaptureDockDismissTap` on the list's parent; it steps aside past touch slop.
  - With the keyboard up the list scrolled past its end. Root: the keyboard was reserved twice, once in the overlay height and once by `AppScaffold`. Fix: lists read `pageReservePx`, the dock body only; the snackbar keeps `reservePx`.
  - A stale incremental dex merge dropped `ChecklistDatabase_Impl` from one APK. The app crashed on launch; a clean rebuild fixed it. The build was not a code defect. Two agents had built the same worktree at once.

### Итерация 28 — 2026-12-11 — design-expert (updated agent): R5 tile pass as an HTML preview, no code → variants A (white tiles, recommended) and B (tinted tiles) vs R4; picker page published, waiting on the owner's choice

- Scope: tiles only. Header, ground, bottom chrome and Inbox are untouched.
- R5 delta to R4:
  - a header plate on every tile;
  - content top-aligned, with a fill ladder of real rows;
  - row height grows with the grid row;
  - 2-line titles before ellipsis;
  - a fixed yield order;
  - an action slot in empty and all-done states;
  - Week dots in list colours;
  - Projects Large gets bars.
- Frames live in the session scratchpad only. The picker link is in project memory.
- Known gap in the preview: at fs 2.0, Today Large in A still leaves an empty band.
- Outside the tile scope: at 375 · fs 1.3 a lone Next reminder Square leaves a hole beside it. That is packing (§1).
- Code changes only after the owner picks A or B. R4 stays if the owner says so.
- **Owner picked A as is (2026-12-11).** R5 is folded into DESIGN_SPEC § R5. `origin/master` is merged as `97f7bd9f`; the one `AppModule.kt` conflict kept both bindings.

### Итерация 29 — 2026-12-11 — compose-expert: R5-A tiles (plates, row height by R, top-aligned ladder, word-safe 2-line titles, action slots, Week list-colour dots, Quick capture 2+1) → feature/home 1176/0, wasmJs compile + assembleDebug OK; 47 R5 frames in `build/ux-report/desk-r5/`

- Not closed in the UI layer, because the contract does not carry the data: (a) `Today.doneToday`, (b) `Today.tomorrowNext`, (c) `DeskWeekDay.dotListIds`, (d) `DeskProjectSummary.done/total`.
- So Today Large with one task still has an empty band (~80–100dp), and Projects Large has no bars.
- Main found one visual defect on review: the Projects meta "7 open" is centred, not aligned under the project name.

### Итерация 30 — 2026-12-11 — feature-expert: R5 data fields (a) `doneToday` (b) `tomorrowNext` with Next-reminder de-dup (c) `dotListIds` (d) project `done/total` via `toProjectRow` → feature/home 1184/0, `DeskDerivationTest` 55 (8 new); wasmJs compile + assembleDebug OK

- Week dots are now in list colours on every day.
- Today Large at fs 1.3 with one task is filled.
- Left for compose-expert:
  - Projects Large bars;
  - a ~50dp band at fs 2.0, where a 2-line done row does not fit;
  - the centred Projects meta;
  - done-today rows drawn under a Tomorrow hero;
  - Square "1 task" not filling.
- Behaviour change, per spec: Today now lists every item done today, not only the last hour. `recentlyDone` is the first of them.
- One existing assertion got the new `total` field. It compares the whole object, so the check got stricter, not weaker.

### Итерация 31 — 2026-12-11 — compose-expert round 2 (Projects Large bars, skip-step ladder, Projects meta alignment, no done-today rows under a Tomorrow hero) → 1185/0; gate full 2.3b on the task diff `97f7bd9f` → working tree: Standards 1 · Spec 2 → S1 and Sp2 confirmed, Sp1 kept + test pending; plus empty bands main found on frames → compose-expert round 3

- S1: `WordSafeTextPolicy` measures only the chosen child. It is the same class as the 12-10 resize ANR; `DeskFirstFitText` measures both.
- Sp2: in a Wide reminder, a 2-line title drops the repeat rule along with the note. Per the spec only the note should drop.
- Sp1 is kept. A project without a default fill now counts its template leaves as open, the same as the Projects screen. Before, the tile and the screen disagreed. A no-fill test goes to feature-expert.
- Main found empty bands of 35–100dp where the next mandatory row does not fit in 2 lines: Week Large with 9 items, Checklist Square with long RU titles, and Today Square with 4 tasks at fs 1.3. Fix: the spec's last resort, a one-line ellipsis.

### Итерация 32 — 2026-12-11 — compose-expert round 3: S1 fixed with a red repro (2 cases in `DeskFitRowsLookaheadTest` fell with `LookaheadDelegate has not been measured yet`), Sp2 fixed, a one-line fallback for mandatory rows, hidden rows dropped from the semantics tree → 1188 tests, 1 red: `DeskTestTagsTest.largeTodayHasNoHeaderAdd`

- The red test passed before only on a phantom "Add for today" node: it was composed but never placed, and TalkBack still read it.
- A full Today Large had no visible add in R4 or in preview A.
- **Owner decision:** when the add row does not fit, Large shows the header "+", the same as Wide. The test contract changes on the owner's word.
- compose-expert round 4: the header "+", the updated test, and the Checklist Square all-done band at fs 2.0.

### Итерация 33 — 2026-12-11 — compose-expert round 4 + feature-expert Sp1 test + gate close → feature/home 1189/0, `DeskDerivationTest` 56/0, wasmJs + assembleDebug OK; committed `afabef95`; gate full READY WITH WARNINGS

**Today Large header "+".**
- The header and rows share one layout (`DeskHeadedRows`). The fit decides in measure: if the add row is not drawn, the header shows `desk_today_add`.
- There is exactly one add point per tile.

**Test contract, changed on the owner's word.** `DeskTestTagsTest.largeTodayHasNoHeaderAdd` became two tests:
- `largeTodayAddIsAlwaysReachableOnce`;
- `largeTodayWithRoomKeepsTheAddRowAndNoHeaderAdd`.

**Other changes.**
- Checklist all-done yields its disc, then its title lines (`DeskFirstFitHeight`).
- `TodayDoneStatus` no longer throws on an unbounded intrinsic width.
- Sp1 test: `projects_withoutDefaultFill_countTemplateLeavesAsOpen_andRankByThem`.

**Gate.**
- The review covered the task diff only.
- The gate's review mark did not advance (field `reviewedSha` in the session state of `~/.claude/skills/task-gate/scripts/gate-log.py`, source: its output this session), because the diff changed after the review.
- The APK was not installed: the owner did not answer the install question.

### Итерация 34 — 2026-12-21 — feature-expert: data for R6 tiles (day marks, "N left", per-day counts, open totals, the next item of Progress) → committed `37917b4d`, `a56968ce`

- The `origin/master` merge left two red `CaptureDockShoulderTest` cases. The probe hit the long header date, not a defect: the frame showed a correct dock. The fixture date is pinned (`e617ed5f`).

### Итерация 35 — 2026-12-21 — compose-expert: R6 tiles, gallery, onboarding mini desk → frames match the canvas; three `DeskTestTagsTest` cases still described R5; committed `3a167d68`

### Итерация 36 — 2026-12-21 — compose-expert polish after the frame review + two fixes by main → feature/home 1267/0, wasmJs and assembleDebug OK; committed `e2e024d6` (code) and `9f4e2a67` (tests)

- Progress Square ticks its next item in place. The idea comes from the from-scratch check of the same widget in Claude.
- "New round" never stands where the last tick was. A layout test covers 12 combinations.
- A lone Square takes the whole row past 1.15 font scale. Before, that rule started past 1.30, and a half row stayed empty on the owner's setting.
- Object drawing is in `DeskObjectDrawing.kt` as public `DrawScope` functions, shared with the launcher bitmaps.
- **Fixed by main:** "N more" counted the task on the reminder tile, against FEATURE_SPEC §4.2. The wrong rule came from the brief. A new case pins it.
- **Fixed by main:** every row circle names its item for a screen reader. Before, only Progress did.
- **Test contract, changed with the owner's R6 decision:** `checklistRowChecksAreTagged`, `largeTodayAddIsAlwaysReachableOnce`, `largeTodayWithRoomKeepsTheAddRowAndNoHeaderAdd`.
- Known and accepted: an empty Next reminder at 1.3 takes the full width and looks sparse.

### Итерация 37 — 2026-12-21 — android-platform-expert: R6 on the launcher widgets, then a second pass after the frame review → committed `c06fdb0b`, `301d44ec`

- All 7 kinds draw the R6 tile: native ground, text, rows and buttons. Only the objects (arc, clock, abacus, bricks, folders) are bitmaps, drawn by the functions of `DeskObjectDrawing.kt`.
- `DeskWidgetWeightTest` keeps the bitmaps of the worst case under half of the RemoteViews limit.
- Quick capture opens Analyze with Photo, PDF or Link already chosen. It uses an explicit intent to `MainActivity`, not a new deep link.
- **Second pass, found on frames at 1.3 scale:** overdue rows lead Today and can be ticked; the 3x2 Checklist fits two rows; a finished list shows its struck items; a missed reminder keeps its title; capture objects keep their proportions.

### Итерация 38 — 2026-12-21 — gate full 2.3b on the task diff `06afdded..301d44ec` (two reviewers, split by area): 11 spec findings, 1 triaged out → android-platform-expert (widgets), feature-expert and main (tiles) fixed the rest, red tests first; tiles committed `17b0936f`

- **Quick capture lost its screen on a cold start.** Splash ends in `replaceStack`, which wiped Analyze pushed before it. All widget taps now wait for the app shell, through the same `AppNavigator.awaitAppShell()` as the Telegram link.
- **The same tap ran again** after a rotation and after a return from Recents, and opened the file picker over a chosen photo. `DeskWidgetTap` opens each tap once and keeps an unopened one through a rotation.
- **Folders counted as tasks** on the launcher only: "6 of 10" against "6 of 9" in the app, and "Next" could offer a folder. The widgets now count with `leafItems`, as the tiles do.
- **The day arc lost today's open rings** past 24 marks. Done marks give way first, then overdue ones.
- **The reminder tile could hide the next item from Home:** Today Square draws one row, but its capacity still said two.
- Week ahead and Progress no longer look overdue; the Checklist widget shows an overdue row; "Done" is back on the narrow low reminder.
- **Triaged out:** Week ahead Large shows one agenda row. The approved canvas draws one.
- **Not fixed, older than this task:** `docs/backlog/2026-12-21-cold-start-taps-open-before-app-shell.md`.

### Итерация 39 — 2026-12-21 — emulator QA of R6, three passes → defects fixed; committed `420066e0`, `74aed3c2`, `d1fe5dc5`, `e3180d98`

Every defect that a test can reach got a red test first. The first pass found five:
- **The desk crashed** after a tick on the launcher Today widget. The item moves from pending to done, the total stays the same, and a stale compact slot read a row that was gone. The row count is now checked against the live list.
- **A rotation reset every screen.** Each shell called `NavDisplay` from its own branch, so a change of the window class dropped all `rememberSaveable` state. The nav host is now one movable content (`ShellHostedNav.kt`). This touches every screen and the web.
- **A tile could not be selected in Edit Home:** a disabled `clickable` still consumes the press.
- **A tick on a widget opened Gisti:** the invisible activity shared the app's task. It now has an empty `taskAffinity`.
- **Widgets ignored the language chosen in the app.** They now read it themselves.

The second pass confirmed those five and found four more:
- "Add a task" lost its draft on a rotation: the dock effect also runs on entry and closed the plate.
- Edit Home drew a Square full width past 1.15 font scale: the brief's Squares were left out of the pairing.
- The big preview in the gallery and in the export sheet blocked scrolling.
- The resize handle of a full-width tile sits in the system Back zone. It is excluded now. No test covers a system gesture; the third pass confirmed it on the emulator, from the handle's centre and from the very edge.

The third pass confirmed those four and found no crash. It left two small finds:
- The big sample in the gallery and in the export sheet kept live semantics, so a screen reader could tick a real task from the picture. Cleared in `0b61b07d`, red tests first.
- The picture in the system's "Add to home screen" dialog showed one line of words for every kind: with no `previewSize` in the request, Glance composes it at the provider's minimum. Fixed in `3b7af5cc`: it is composed at the size the launcher will place.

**Left as is, for the owner to know:**
- **The export sheet has no size choice any more** (owner, 2026-12-21). The launcher places a widget in the provider's `targetCellWidth/Height`, and a pin request has no field for a size, so the choice did nothing. The sheet draws the size that will land and says how to resize it.
- **A pinned widget may not land, and Gisti cannot tell.** Twice the emulator launcher queued the widget and never placed it, and dropped it on its restart. After the restart every pin landed. The success callback comes when the launcher accepts the request, so "On your home screen" can be wrong. The cause inside the old launcher process was not found, and there was no control pin from another app.
- The classic Checklist widget lets a folder be ticked like a task.
- Edit Home can order Squares differently from the desk, because the brief is packed apart.
- The iOS target does not compile (`AppLocale.ios.kt`). The file is the same on `master`.
- The web was compiled but not run in a browser, by the owner's word (2026-12-21): web support is paused until the move to JS. The rotation fix `74aed3c2` changes the web shell too, and a merge to `master` deploys it.

### Итерация 40 — 2026-12-21 — mobile-tester on the owner's Pixel 9 (with the owner's OK; Russian, font scale 1.3, 5-column launcher) → every scenario passed, no crash; two text defects fixed: compose-expert (tiles, `8eaa605f`), android-platform-expert (widgets, `d23793bb`)

Checked: a tick in Today and on the widget, the resize handle from the very edge, Undo, a rotation with typed text, and pins of Projects, Week ahead and Today. All three pins landed. The test list, the widgets and the settings were put back.

- **Widget text was too small to read.** The number and its word shared one size, so the long Russian word shrank both. The floors were also divided by the font scale, so "8sp" became 6 at 1.3. There is one floor now, `MIN_READABLE_SP` (11sp before the font scale); drawings give way to words. `DeskWidgetReadableTest` holds it for ru, en and hi at 1.0 and 1.3.
- **The Projects tile cut its phrase** ("30 отк…"): the folder stack kept its own width whatever the phrase needed. The phrase is measured first now. `DeskMainPhraseTest` covers the Small and Square tiles.
- **A font change cut the words of a placed widget** ("3 thin…", a clipped "Photo"), found on the emulator. The launcher redraws `sp` text at once, and the app composes the widget again only with its next update. `Label` now sends its size in dp through its own small layout (`6903fb8c`).
- **The first version of that fix broke widgets before Android 12:** `TextView.setGravity` is not a remotable method there, so the whole widget fails to load. Every widget test ran on sdk 34 and stayed green. The centering moved to XML, and `DeskWidgetApplyTest` applies every kind on sdk 30 and 34. Rule: before calling `RemoteViews.setInt` and its kin, check `@RemotableViewMethod` in the sources of the oldest supported version.
- **The "tick the circle" hint took the place of done rows** in Today Large; it yields first now (`4d9880ab`). A task shown on the reminder tile is left out of Today on purpose (FEATURE_SPEC §4.2), so Today can look one task short.
- **Today lost its rows when it was made smaller** (4x2 → 2x2, found on the emulator). A launcher applies an update to the views it already has, and Glance sets a padding or a size only where a modifier asks for one, so a reused view kept the old ones. Projects, Week ahead and Next reminder had the same fault. `Anew` (`DeskWidgetParts.kt`) puts the content under an id the launcher has not seen, so it is inflated anew. `DeskWidgetResizeTest` compares a resized or updated widget with a new one on sdk 30 and 34.
- **A tap on a task or a list opened the last screen**, not the list. The defect is older than this branch. `OpenChecklistAction` sent an intent without an action, and `MainActivity` dropped it. The tap goes through `DeskWidgetIntents` and `DeskWidgetTap` now; a deleted list gives a toast. `DeskWidgetChecklistTapTest` covers it.
- **Left as is, small:** after a change of the display size "6:30 …" instead of "6:30 AM"; at 1.3 in narrow widgets a red "2" instead of "2 overdue"; two cut phrases in empty Square widgets in Russian; "Widget added" when the Next reminder tile is hidden. Android 7–8, 10 and 12–13 were not run.
- **For the next change of a widget:** look at it in Russian at 1.3 in a 5-column cell (2x1 is about 126x81 dp).

### Итерация 41 — 2026-12-22 — feature-expert: a task keeps its date after its alarm and after a tick (`4f843cb7`); main: Russian strings (`a93c262b`)

- **A task's date is its data, the alarm is separate.** The old code wiped `reminderAt` when the alarm rang and all reminder fields on a tick. Now both stay. `applyItemCheck` (`ItemCheckAlarms.kt`) is the only tick for the Inbox, the desk, the list, a fill, the widget and the chat.
- **`hasActiveReminder` only says that reminder data is stored.** Whether it can still ring is `isReminderActive(now)`. The free limit, the Projects count and the folder bell use the second one; a new reader has to choose on purpose.
- **Nothing is written when a one-shot rings**, so `ReminderReceiver` redraws the widgets itself through `DeskWidgetAlarm.reminderFired()` (iteration 42; a separate signal of the widget sync did it before).
- **Changed contract, changed tests:** tests that expected a tick to clear the reminder now expect it to stay; a list's new round clears the reminder of done items only.
- **Tests:** `feature:checklist` 412, `feature:home` 1347, `composeApp` 858, no failures. Two runs of `composeApp` died in the JVM itself (its JIT compiler, on `android.icu.text.SimpleDateFormat`). The green run used `JAVA_TOOL_OPTIONS="-XX:CompileCommand=exclude,android/icu/text/SimpleDateFormat.<init>"`; the build files were not changed.
- **Known, not fixed:** the free limit can be passed by ticking a task, adding a reminder and unticking; a tick made in the widget is not marked for sync; a task moved out of the Inbox leaves its alarm on the old list; an untick on another device sets no alarm here until a reboot.

### Итерация 42 — 2026-12-22 — design-expert: live details spec (`b83aa3ca`); android-platform-expert: widgets (`0ca5dec9`, `4f0f69ff`); compose-expert: tiles (`5875ef4c`, `d1ddcc96`); mobile-tester: emulator → layout clean but for two reminder details, fixed in `4f0f69ff`

The owner asked to check that nothing overlaps, to make the clock and the day arc follow the time, and to add small details of the same kind. Spec: `docs/designs/home-desk-2026-11-27/R6-live-details-2026-12-22.md`.

- **The clock hands move without the app.** The launcher draws them (`AnalogClock`), so they need no updates. The sizes of the hands live in two places, `drawClockHands` and `res/drawable/desk_clock_*.xml`: change them together.
- **The sun, the sky and "today" need the app to wake up.** `DeskWidgetAlarm` redraws them every 15 minutes with an inexact alarm that does not wake the phone, and once after midnight. Right after midnight a widget can show yesterday for some minutes.
- **Widgets stayed on yesterday** although the alarm fired: while a Glance session lives, `update()` only reads its state again and does not call `provideGlance`. The time is part of the state now (`DeskWidgetMoment`). `DeskWidgetNewDayTest` runs real sessions over midnight, a clock change and a time zone.
- **From Android 12 a widget is built for its real cell**, not for the nearest step of the size table. This removed most of the overlaps and cut words.
- **The countdown shows only with the exact alarm permission.** `Chronometer` does not stop at zero, so an alarm that rings late would leave a negative time. Without the permission the widget says "today". Android 14+ does not grant it to new installs.
- **Changed contract, changed test:** the sun on "Tomorrow" used to stand at sunrise; tomorrow is a night sky now, so `DeskWidgetClockTest` expects no sun there, and `deskSunRestAt` is gone with its test.
- **Emulator check of `0ca5dec9`** (Android 16, Russian, 1.0 and 1.3): the hands, the sun, midnight with a live and a killed process, the time zone, a resize and a reboot passed. Two ANRs at the start of the process, both under a full CPU load (after the clock was set back and after the reboot); the system restarted the app and the widgets came back. Look at the start after a reboot on the real phone.

### Итерация 43 — 2026-12-22 — android-platform-expert: the live tick (`b97b3976`), the countdown after a clock change (`b27aab5d`), exact alarms (`9b52d642`); compose-expert: one source for Today (`0d28eaa4`); mobile-tester: emulator, two passes → composeApp 968/0, feature/home 1383/0, feature/checklist 412/0, wasmJs and assembleDebug OK; installed on the owner's Pixel 9

- **The tick lands under the finger** on the open rows of the Checklist and Today widgets, a real `CheckBox` from Android 12. The row leaves 900 ms after the last tap. Progress and the round button of Next reminder do not have it yet.
- **Diff review of the live details** (range `b83aa3ca..b97b3976`): Standards 0, Spec 2. The countdown froze when the clock was changed inside a live Glance session: fixed. The closing animation can play once more after a restart of the app: accepted, written in the spec.
- **The closing animation was skipped in 2 of 8 runs.** The open and the done tasks of the desk came from two Room queries, and `combine` let the moment between them through: the task was both open and done, or neither. The done tasks of a default fill now come from the same lists as the open ones (`completedTasks` in `DeskDerivation.kt`); the separate stream is read only for the additional fills. After the fix: 18 of 18.
- **Item reminders were never set anew outside a reboot.** `ExactAlarmPermissionReceiver` and the start of the app handled only the reminders of whole lists. So after the permission was granted the item alarms stayed inexact, and after it was taken away they were silent until a reboot. Older than the widgets. All three places now share the item part (`ReminderRescheduling.kt`).
- **The countdown asks about the alarm, not about the permission.** Android does not tell an app how its own alarm was set, so `ReminderScheduler` notes it in memory (`ExactItemAlarms`) and each start of the process fills it again.
- **Changed test set-up, not the asserts:** `DeskWidgetLiveTest` and `DeskWidgetNewDayTest` now set an exact alarm first, because the permission alone no longer starts the countdown.
- **Accepted limits:** the countdown can show "-00:01" for about 0.2 s before "Missed", because the redraw comes just after zero. When the permission is taken away Android kills the process, so a running countdown stands until the next start of it.

### Итерация 44 — 2026-12-22 — feature-expert: Today lists the reminder's task (`fea0f1ef`), a chat reminder sets its alarm (`f38d4494`); android-platform-expert: a passed repeat moves on (`7464a296`); main: the done-item cases → composeApp 984/0, feature/home 1390/0, feature/aichat 721/0, feature/checklist 412/0, wasmJs and assembleDebug OK; emulator check on 2026-12-23 passed

The owner's words: fix the chat alarm, and decide about Today ourselves.

- **Today shows every task of the day**, the one on the Next reminder tile too. "Rows + N more" adds up to "N left", and the tile no longer collapses when its only task is the reminder's.
- **A reminder set in the chat or the voice call was only a date in the database.** Now it sets the alarm, replaces the old one, refuses a time that has passed, and asks for the notification permission. "Move my reminders" moves tasks too, not only lists.
- **A done task and an open one with the same name:** the reminder goes to the open one. If only the done one matches, nothing changes: the answer says "already done", and before that it wiped the repeat of the task.
- **Diff review** (range `b97b3976` → working tree): Standards 0, Spec 5. Two fixed (the repeat, the done task). One cannot be reached from the chat: a move always goes to tomorrow. One is a comment in `ReminderPermission.kt`, one is in the backlog (`docs/backlog/2026-12-22-task-reminder-review-followups.md`).
- **A repeat fell silent for good if its time passed while it had no alarm** (the phone off, or the exact alarm permission taken away). Only a ring moved the date on. Older than this branch. Now every start of the app, the reboot and the permission change share `rescheduleAllReminders`, which moves a passed repeat to its first occurrence ahead.
- **The start and the ring of the same repeat can run at once.** Both take `repeatsLock`; the start leaves a repeat alone while the system still holds its alarm; the receiver ignores a second ring. The two race tests are green, but they were never seen red: before the fix they failed on the test set-up.
- **`DeskWidgetResizeTest` failed once under load**: it waited 30 ms for Glance. It now waits for Glance itself, through a hidden method, so a Glance update can break it with a clear error.
- **Emulator check, 2026-12-23** (Android 16, real clock): a daily repeat rings once with the process killed and moves to tomorrow; it survives a force-stop and the loss of the exact alarm permission across its time; a new time replaces the old alarm; Today and Next reminder show the same task at font scale 1.0 and 1.3, the counts add up. After the permission was taken away one late notification came, after the force-stop none. A missed occurrence counts too, so "after N times" probably loses one (not checked).
- **Check on the owner's Pixel 9, 2026-12-23** (the owner asked for it): a phrase in the AI chat set the reminder, the app asked for the notification permission, and with the process killed one notification came 2 s after the time. Turning on exact alarms made the waiting alarm exact at once. Found: the notification stays after its task is deleted. Older than this branch, in the backlog file above.
- **Before the release:** `RECURRING_RECOVERED` and `RECURRING_ENDED` can now come from any start of the process. Mark them Inactive in Amplitude, as the other background events.

### Итерация 45 — 2026-12-23 — design-expert: header variants; compose-expert: the header (`68c72faa`); android-platform-expert: gone notifications (`755e3941`), a moved repeat (`798666db`) → composeApp 993/0, feature/home 1426/0, feature/checklist 413/0, wasmJs and assembleDebug OK; installed on the owner's Pixel 9

The owner's words: the view switch as a one-line text "is not an option", rebuild the header so that switching is beautiful and convenient, and animate the switch itself.

- **Variant A, picked on a live prototype.** Row 1: date, credits, ⋮. Row 2: title and the switch. One header stands above both views; the switch, the titles and the pages are drawn from one motion (`HomeViewMotion`), so they cannot drift apart.
- **"Display options" moved from the bar into ⋮.** The menu did not open on the Inbox page: the state kept it shut there, because it used to hold only rename and delete. Pictures and tests with a made-up state did not show it; a test through the real `InboxViewModel` does. Rename and delete stay shut on the Inbox.
- **`V2CreditsChipTest` changed with the contract.** It looked for the display options icon in the bar. Now it goes the whole way: ⋮ after the chip, the menu, the item.
- **The switch answers the tap before the choice is saved.** In that moment the desk was visible, but "+ Add" only hid the navigation. `HomeViewHolder` now keeps the tap until the save is done and drops it if the save fails.
- **A notification leaves the shade when its task is deleted or done.** The app compares the shown notifications with the tables after each write (`GoneReminders.kt`), because several ways of deleting never cancel the alarm. Moving a task to another list also takes its notification down. Those shown by an older build stay.
- **A repeat moved on another device fell silent.** A mistake of `7464a296`: a date ahead was taken for a second ring, and the receiver left without setting an alarm. Seen red first, for a list and for a task.
- **Independent review** (the header, `755e3941`, `7464a296`): Standards 1, Spec 3. Fixed: the silent repeat, the lost tap, the dead `SetHomeView` path. Left: a notification can stay if the task is ticked in the same few milliseconds it rings.
- **Found, not fixed:** a one-shot reminder moved on another device rings at the old time (`docs/backlog/2026-12-22-task-reminder-review-followups.md`, item 14). While the desk loads, "Add widget" and "Home settings" in ⋮ do nothing visible, and the sheet comes up later; hiding them until then would do.

### Итерация 46 — 2026-12-23 — compose-expert, feature-expert, android-platform-expert, main: the switch without lag and the swipe (`31b64b0d`), Quick capture and the gallery (`8aa42f03`), reminders (`70e5050c`, `30e22319`) → composeApp 1025/0, feature/home 1516/0, feature/checklist 420/0, wasmJs and assembleDebug OK; installed on the owner's Pixel 9

The owner's words: the animation is great, but it lags on the tap; a swipe should lead from the widgets back to the list; the photo in the square Quick capture is stretched; the gallery hides the block that appears after a pick.

- **The lag was a page being built under its own animation.** The tap built the whole other view in the first frames. Both views now stay composed (`HomeViewHolder`), and the hidden one neither draws nor ticks. `HomePaneSwitcherTest` changed with this: the desk starts once, not on every visit.
- **The swipe works on the widgets only.** On the list a swipe belongs to the projects.
- **The Quick capture drawings had two scales**, one for each side of the tile. Now they have one, in the app and on the launcher.
- **Alarms follow the tables** (`FollowReminders.kt`). A sync writes dates and knows no alarms, so callers cannot be relied on. Only what differs from the last look is set or cancelled.
- **Overdue starts on the next local day everywhere.** Two cases of `DueLabelFormatterTest` pinned the old label and were changed.
- **Independent review** (two agents): nothing critical, the finds are fixed. What is left is in `docs/backlog/2026-12-22-task-reminder-review-followups.md`.
- **Measured on the Pixel 9 on 2026-12-24:** one long frame at a tap on the switch, about twenty before the change.

### Итерация 47 — 2026-12-23 — feature-expert, compose-expert, android-platform-expert, general-purpose, main: the AI widget (`84bffa55`, `4681fa0c`), the hints (`84bffa55`), the server is live (`5e9fcfc2`) → composeApp 1110/0, feature/home 1763/0, feature/checklist 422/0, wasmJs and assembleDebug OK; installed on the owner's Pixel 9

The owner's words: "let us build our own widget and the store frame right now", then "yes, deploy" for the server.

- **What it does:** the person describes a widget in words, the server returns a recipe (values from a fixed list, never code or a picture), the app fills it with its own data. Building costs 20 credits, a change in words 3. Credits are not returned if a built widget is thrown away (owner's decision), and are returned if the build failed or was cancelled before it was ready.
- **Two ways in** on the widgets screen: a place among the tiles and a line above the Gisti field. The finished widget can go to the phone's home screen.
- **Hints:** `switch`, `add`, `phone`, a line above the panel, one offer a day.
- **Deployed:** `desk_widget` (revision `desk-widget-00002-way`) and `get_credits_info` (new field `ai_widget_edit_cost`), a TTL on `ai_widget_requests`. Other functions were not touched. Server switch: `ai_widget_enabled` in `remote_config/current`.
- **Two defects only the live server showed.** Firestore answers `Aborted` when one person sends several requests at once: the commit now tries again. The usage line never reached Cloud Logging, because `LOG_EXECUTION_ID=true` leaves the root logger at WARNING: it is printed as one JSON line now.
- **A trap for the next build:** after a build was stopped for lack of memory, Kotlin failed with "FqNames can't be derived from DirtyData". It is a broken incremental cache, not the code: `-Pkotlin.incremental=false` once.
- **Not in the first version:** dictation, a "to the phone's screen" button right after "Keep", "the widget is ready" on other screens. On Android 7-8.1 the AI kind shows in the system widget list. The Hindi strings wait for a native speaker.

### Итерация 48 — 2026-12-23 — feature-expert, compose-expert, android-platform-expert, main: fixes after the diff review of the AI widget (`bca42bbc`) → composeApp 1114/0, feature/home 1778/0, assembleDebug and `:feature:home` wasmJs OK; installed on the owner's Pixel 9

- **A paid widget is not lost.** Create or Change sent while a cancel is on its way could charge again and replace the widget that came back. Now the widget that came back wins, and nothing new is sent (`DeskAiStudioController`).
- **The widget on the phone follows its tile** when another list is chosen on the tile. A list chosen on the phone holds until the tile changes (`DeskWidgetAiData`, `DeskWidgetSync`).
- **The words in Change survive a rotation**, and a counter shows from 270 characters of 300.
- **Red first:** the 17 new tests failed on the old code, each for its own defect: 6 in the controller, 4 for the rotation, 3 for the counter, 4 for the phone widget.
- **Left open:** `docs/backlog/2026-12-23-ai-widget-followups.md`. Checked on the Pixel 9 on 2026-12-24: rotation and cancel work.

### Итерация 49 — 2026-12-24 — general-purpose: the server credit fix (`b1e90471`, deployed); feature-expert: the free limit of 5; main: the even arc → feature/home 1782/0, composeApp 1114/0, feature/checklist 424/0, feature/paywall 115/0, feature/create 68/0, assembleDebug and wasmJs OK; installed on the owner's Pixel 9

- **One free reminder limit.** The task sheet, the list screen and the create screen locked at a literal 1 while the banner named 10; the chat read Remote Config. Now every screen asks `UserLimits?.canAddReminder()`, the chat compares with the same `freeReminderLimit()`, and the banner and the paywall table name the served number.
- **Deleted lists** that wait for a sync no longer count as repeats or weekly lists (`ChecklistDao`). Red first: both tests failed on the old queries.
- **Existing tests with a changed contract** ("one active reminder is the limit" became five): `ChecklistDetailReminderGateTest`, `ChecklistDetailItemReminderTest`, `ChecklistDetailItemDetailsSheetTest`, `CreateProjectReminderAndOptionsTest`. The new tests check two served values, 5 and 7.
- **Checked by hand on the Pixel 9:** the arc on the tile and in the launcher preview of the widget; the reminder sheet of a list opens unlocked. The locked sheet was seen only on a frame.
- **Diff review of the batch:** nothing blocking.
- **The Today arc** is half an ellipse with even steps of the angle (`SkyPath`): with even steps of the hour the line was too coarse at the horizon.
- **Reminder sheet frames recorded again.** A normal test run does not rewrite them: nine Russian frames still showed an English line that was translated earlier.

## Выводы
