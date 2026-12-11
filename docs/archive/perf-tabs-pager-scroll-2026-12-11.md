# Perf audit — tab switch, Inbox pager, checklist scroll

**Статус:** Done
**Дата старта:** 2026-12-11
**Start SHA:** a485489943d379a09ab0673dd4d532501855e69b
**Project:** Checklists
**Тип:** refactor
**Затронутые модули:** composeApp, feature/home, core/designsystem

## Цель (продуктовая)

The owner feels lag when switching bottom tabs, when switching checklists on the Inbox screen and when scrolling inside a checklist. Find the causes with a profiler on the emulator and remove them. Previous round of the same class of work: `docs/archive/perf-compose-recomposition-2026-11-04.md`.

## Технический план

Measured on the emulator (Pixel_9 AVD, API 36) with the `benchmarkRelease` build type (R8, profileable, speed-profile compiled), scripted adb scenarios (tabs / pager / scroll) with Perfetto + `dumpsys gfxinfo`, and a throw-away build with `androidx.compose.runtime:runtime-tracing` for composable names (dependency reverted, not committed).

1. Tab switch (@compose-expert): Navigation 3 default 700 ms crossfade (источник: `javap -c`, итерация 0) → short fade-through for tab↔tab only; stop `App()` root recomposing on every back-stack change.
2. Inbox pager + checklist scroll (@compose-expert): no `currentPage` read in `InboxContent` composition, skippable chip row, neighbour page pre-composed, `contentType`, remembered per-row computations, `hazeSource` only with a consumer.
3. Measure after with the same scenarios.

## Лог итераций

### Итерация 0 — 2026-12-11 — main: baseline + traces → roots located
Baseline gfxinfo: tabs janky 6.32%, p99 69 ms; pager 5.92%, p99 38 ms; scroll 4.17%, p99 48 ms (источник: `dumpsys gfxinfo com.antonchuraev.aichecklists` after `measure.py before`, scratchpad). Main-thread CPU frames >16 ms: tabs 18 (max 183 ms), pager 1, scroll 4 (источник: trace_processor q4 over the `before-*` traces). Nav3 `navigation3-ui` 1.2.0 default transition is `fadeIn(tween(700))` / `fadeOut(tween(700))` (источник: `javap -c` of `NavDisplayKt__NavDisplay_androidKt`). Owner's Pixel 9 runs a DEBUGGABLE 1.26.0 build (источник: `dumpsys package`), so part of the lag felt on the phone is debug-build overhead.

### Итерация 1 — 2026-12-11 — compose-expert: tab fade-through via entry metadata + back-stack reads moved into `derivedStateOf` / `ReadScope` → compiles (android + wasmJs), not yet measured
Nav3 1.2.0 treats `[Inbox, Calendar] → [Inbox, Projects]` as a push (target scene `TransitionKey`), a pop uses the initial scene's `PopTransitionKey`; a scene's metadata = its last entry's metadata (источник: agent's `javap` of navigation3-ui 1.2.0). Calendar gets the fade-through only when `navVariant == V2`.

### Итерация 2 — 2026-12-11 — compose-expert: Inbox pager + detail rows → compiles, host tests + Roborazzi verify green, not yet measured
`currentPage` read moved to `snapshotFlow` + a private `InboxPageChipRow`; `PageChipItem` colours read in draw (M3 `Surface(onClick)` spelled out, goldens pixel-identical); `contentType` on all Inbox / detail items; remembered `dueLabelSpec`, `asWholeUrl`, counts; `hazeSource` only when `chatDockContent != null`. Skipped by design: `beyondViewportPageCount = 1` (would compose three task lists on every Inbox open — the expensive tab-switch frame), remembering `formatItemReminderLabel` / `isReminderMissed` (read "now", no ticking value on the screen).

### Итерация 3 — 2026-12-11 — main: after measurement → invalid, A/B blocked by host memory
First "after" run came out worse in all three scenarios incl. the barely touched scroll (scroll run 44 s vs 32 s) while the host sat at CPU 97 % / 337 MB free RAM with another session's Gradle build running (источник: `Win32_Processor` LoadPercentage, `Win32_OperatingSystem` FreePhysicalMemory) — discarded. Built a baseline APK from the start SHA (diff saved as a patch, re-applied) for a back-to-back before/after A/B; the emulator and the A/B script were reaped by Claude Code for low memory before the run started. **Итог итерации:** fixes compiled and host-tested, the speed-up is not yet measured.

### Итерация 4 — 2026-12-11 — main: A/B before/after (alternating, same emulator, fresh install each) → pager and tab animation confirmed, root-recomposition gain not visible
Host CPU 71–100 % during all four runs (источник: `ab.log`, `Win32_Processor` LoadPercentage), so gfxinfo jank % swung 0.7 %↔25 % between identical builds and is NOT used. Load-independent trace metrics (источник: trace_processor q9/q10 over `before1/after2/before2/after1-*` traces): tabs — frames per tap 46–49 → 24–30, scenario frames 569 → 307; `Recomposer:recompose` time 380 → 404 ms (unchanged). Pager — `Compose:recompose` passes 928 → 432 (clean pair) and 690 → 432 (loaded pair), `Recomposer:recompose` 240 → 72 ms and 307 → 155 ms. Scroll — `Recomposer:recompose` 222 → 187 ms, frames with own main-thread CPU >16 ms 3 → 3. Tab frames with own CPU >16 ms stay 14–15: the first composition of a new tab (F2) is not addressed by these fixes.

## Выводы

- Tab switch: the felt lag was mostly Nav3's 700 ms crossfade drawing two full tab screens; per-entry fade-through halved the frames per tap (46–49 → 24–30, источник: q9). The `derivedStateOf` / `ReadScope` move of back-stack reads did not show up in the trace: `Compose:recompose` per tap stayed 17–28 → 19–29 and `Recomposer:recompose` 380 → 404 ms (источник: q9/q10) — the new tab's own first composition dominates.
- Inbox pager: the clear win — recompose passes 928 → 432, `Recomposer:recompose` 240 → 72 ms (источник: q10, clean pair).
- Checklist scroll: small gain (222 → 187 ms recompose time, источник: q10); the scroll is GPU-bound on the emulator.
- Measuring on an emulator while the host is busy: gfxinfo jank % is noise; use trace counts on alternating installs. Reusable write-up: `docs/solutions/compose-tab-switch-pager-recomposition-2026-12-11.md`.
- Not done, offered to the owner: regenerate the Baseline Profile with tab, pager and checklist-detail journeys (the first composition of a tab is the remaining long frame, источник: q10 `own_gt_16ms`); the owner's Pixel 9 runs a debug build, which is slower than the Play release.
