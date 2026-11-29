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
1. **`@feature-expert` Mode: SPEC** — placements, packing (§1.3 incl. the 2 s ghost hold), brief rules (§3.8), evening rule, `UiState` with the voice transcript kept apart from placements and tile tags, per-op undo, desk persistence (Room vs DataStore — per-entity data belongs in Room; the spec's working name is "desk_v1" (не проверено — a name proposed by the spec, not in code yet)), Home default for new installs vs a switch for existing users, analytics events. It must close the carry-over list from Step 0 first (owner questions go to the owner). <!-- docs-leak-scan: reviewed — no figure, "2 s" is an animation hold -->

2. **`@compose-expert`** — desk, tiles × sizes, overlays (anchored menu, tags as Layout overlay children, anchored voice sheet), edit mode, gallery, export, onboarding mini-Home, the §12 screenshot matrix.
3. **`@android-platform-expert`** — Glance receivers (110-wide classes), pin flow, configure activity, dynamic + static colours (`GistiGlanceColors`), image checkboxes, tick logging.
4. **`@feature-expert` IMPLEMENT / REVIEW**.

Then emulator pass (`/install-emulator` + `/mcp-mobile-test`) — the owner asked for a hands-on run after every code + design step.

Out of v1: AI widgets (§4), `core/genui` (lives only in the unmergeable `worktree-main-nav-experiment`), the Haiku/Vertex generator, voice live-edit ops that need AI.

## Лог итераций

### Итерация 1 — 2026-11-29 — Step 0 (feature-expert, compose-expert, android-platform-expert, mobile-tester) → committed `631a715a`, gate READY WITH WARNINGS, emulator PASS

Details: `docs/archive/home-deck-step0-prerequisites-2026-11-29.md`.

## Выводы
