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

## Ветка и merge — решение владельца (2026-11-29)

- **All Home Deck work continues in this one branch**, `worktree-home-widgets-concepts` (worktree `.claude/worktrees/home-widgets-concepts`). Do not open a new branch or worktree per step.
- **Do not push, open a PR or merge** after each step. Step 0 (`631a715a`) was gate-checked and deliberately left unmerged. Merge only when the owner says so. A merge to `master` deploys the web to prod through CI.
- Each step still goes through `/task-gate` and gets committed in the branch.
- Before starting a session: `git fetch origin master` and `git merge origin/master` if the branch fell behind, then rebuild.

## Технический план

Order from DESIGN_SPEC §13:

0. ✅ **Step 0 — prerequisites a–f** (`631a715a`): bottom-chrome override contract, `ItemDetailsSheet` lift, `OutOfCreditsBanner` → designsystem + `Inline`, `AppProgressRing(completeColor)`, `deskTodaySummary`, `GistiGlanceColors`.
1. **`@feature-expert` Mode: SPEC** — placements, packing (§1.3 incl. the 2 s ghost hold), brief rules (§3.8), evening rule, `UiState` with the voice transcript kept apart from placements and tile tags, per-op undo, desk persistence (Room tables `desk_tile` + `desk_state`, migration 19 → 20, global flags in DataStore; see FEATURE_SPEC §5 — the design's working name "desk_v1" was dropped), Home default for new installs vs a switch for existing users, analytics events. It must close the carry-over list from Step 0 first (owner questions go to the owner). <!-- docs-leak-scan: reviewed — no figure, "2 s" is an animation hold -->

2. **`@compose-expert`** — desk, tiles × sizes, overlays (anchored menu, tags as Layout overlay children, anchored voice sheet), edit mode, gallery, export, onboarding mini-Home, the §12 screenshot matrix.
3. **`@android-platform-expert`** — Glance receivers (110-wide classes), pin flow, configure activity, dynamic + static colours (`GistiGlanceColors`), image checkboxes, tick logging.
4. **`@feature-expert` IMPLEMENT / REVIEW**.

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

Decided by the main agent, technical:
- With the hero on Tomorrow, the overflow row uses its own string "%d more tomorrow".
- The desk's bottom padding is its own 16dp only. The shell content slot already ends above the plate, so "plate height + 16dp" would reserve the plate twice.
- Glance `track` under dynamic colour and the storage for the "Match wallpaper" setting go into the SPEC's persistence section. The colour rule is implemented in step 3.

## Лог итераций

### Итерация 1 — 2026-11-29 — Step 0 (feature-expert, compose-expert, android-platform-expert, mobile-tester) → committed `631a715a`, gate READY WITH WARNINGS, emulator PASS

Details: `docs/archive/home-deck-step0-prerequisites-2026-11-29.md`.

### Итерация 2 — 2026-11-29 — feature-expert Mode: SPEC → `docs/designs/home-desk-2026-11-27/FEATURE_SPEC.md` + contract (`DeskLayoutModel.kt`, `DeskScreenContract.kt`, `DeskExportContract.kt`, `DeskLayoutModelTest`) → compile OK, desk tests green (Layout 3/3, TodaySummary 17/17)

Findings that change the plan. (1) `completedAt` needs no Room migration, because items ride in `itemsJson`; the only v1 migration is 19 → 20 for `desk_tile`. (2) Checking an item clears its reminder (`InboxViewModel.kt:1252`, `ChecklistDetailViewModel.kt:1042`, verified by the main agent), so Step 0's `done`/`total` count 0 done in prod, and its tests use checked items with a due date the app never produces. (3) The spec's de-dup rule contradicts its own frames, so the SPEC picked the rule that reproduces both. (4) Onboarding cannot see `feature/home`, so the evening constant moves to `core/common/api` and the Q1 choice reaches the desk through DataStore. Five owner questions were opened; the answers are items 5–9 above.

### Итерация 3 — 2026-11-29 — feature-expert Mode: SPEC (amend for owner answers 5–9) → FEATURE_SPEC §5.1/§5.4 layout sync, §9.1 virtual examples, §10.1 shared widget offer, step 5 voice; `DeskSyncData.kt` contract → compile OK, desk tests green, leak scan clean, no new owner questions

Sync design: one Firestore doc `users/{firebaseUid}/desk/main` with `tilesJson`, last write wins on the doc's `updatedAt`, and a PENDING_UPLOAD guard like `mergeRemoteChecklist`. A signed-in guest reconciles in three cases: no server layout, an untouched seed, or a hand-edited layout (server wins, with Undo). A `match /desk/{deskId}` rules block must be deployed before any build that syncs. `home_view` is deliberately not synced. Open for step 5: a `chat_agent` turn costs credits, but the design promises free move/resize/remove.

### Итерация 4 — 2026-11-29 — gate 2.3b review (5 spec findings, all confirmed) → feature-expert fixed 1–4, main fixed 5 → compile OK, desk tests green, leak scan clean

(1) One overflow formula: `rows.size + overflowCount = overdue + hero-day pending`. (2) §4.1 now reads two streams: pending from default fills for the rows, and checked items with `completedAt` from all fills for "done today". (3) Only pending overdue stays out of `done`/`total`; a checked item counts by `completedAt` whatever its origin. (4) `desk_tile.raw_json` keeps the full cloud JSON of each tile and push overlays known fields on it, so unknown fields survive an older client; the doc is written with a merge-set. (5) DESIGN_SPEC §1.4 and Q2 now say 8 PM.

## Выводы
