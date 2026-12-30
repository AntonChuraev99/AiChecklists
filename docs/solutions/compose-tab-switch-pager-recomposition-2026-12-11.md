---
title: "Tab switch and Inbox pager jank: Nav3 crossfade, root reads of the back stack, chip colour recomposition"
summary: "Nav3's default long crossfade keeps two tab screens drawing; a back-stack read in the App() body recomposes the root on every switch; animated chip colours recompose per frame. Per-entry transition metadata, derivedStateOf + a ReadScope, draw-phase colour reads."
date: 2026-12-11
type: pattern
modules: [composeApp, feature/home, core/designsystem]
keywords: [performance, jank, navigation3, transitionSpec, derivedStateOf, ReadScope, pager, perfetto]
project: Checklists
---

# Tab switch and Inbox pager jank

> Объём: 470 слов — таблица замеров A/B под нагрузкой хоста нужна, чтобы следующий замер не читал gfxinfo.

**Суть:** a v2 tab tap ran Navigation 3's default crossfade (700 ms, источник: `javap -c` of `NavDisplayKt__NavDisplay_androidKt`, navigation3-ui 1.2.0) and recomposed the whole `App()` root, because the body read `navigator.backStack`. Inbox chips recomposed on every frame of their colour animation.

## Проблема / Контекст

Lag on tab switch, Inbox pager switch, checklist scroll. A composition trace (temporary `runtime-tracing` build) showed `App()`, `V2NavigationShell` and four `rememberFilePickerLauncher` re-running per tab tap, and `PageChipItem` recomposing 203 times in 16 swipes (источник: Perfetto `diag-*` traces, session scratchpad). Previous round: [compose-jank-v2-dock-layout-and-baseline-profile-2026-11-04.md](compose-jank-v2-dock-layout-and-baseline-profile-2026-11-04.md).

## Решение

1. **Tab transitions per entry.** `V2TabFadeThroughMetadata` (`App.kt`) = `NavDisplay.transitionSpec { v2TabFadeThrough() } + NavDisplay.popTransitionSpec { v2TabFadeThrough() }`; out `V2_TAB_FADE_OUT_MS` = 90, then in `V2_TAB_FADE_IN_MS` = 210. Nav3 takes a push's spec from the target scene and a pop's from the initial one (scene metadata = its last entry's), so the tab entries carry it and other pushes keep the default.
2. **No back-stack read in the `App()` body.** Each value is `by remember(navigator) { derivedStateOf { … } }`, consumed inside `ReadScope { }` — a private non-inline `@Composable` with its own restart scope. `derivedStateOf` read in the body still invalidates the body when its value changes.
3. **Pager.** `currentPage` read only in a `snapshotFlow` effect and in `InboxPageChipRow`; `PageChipItem` reads animated colours in the draw phase (`drawBehind`, `ColorFilter.tint`, `BasicText(color = { … })`).
4. **Rows.** `contentType` on all Inbox / detail items; remembered `dueLabelSpec`, `asWholeUrl`, counts; `hazeSource` only when `chatDockContent != null`.

## Почему именно так

A bare `beyondViewportPageCount = 1` stays rejected: it composes three task lists on every Inbox open.

**Reconsidered 2026-12-30.** With 0 the target page was composed inside the slide that the tap starts, and a far tab composed the pages between as well; the owner saw it as lag. The pager's own prefetch starts only with a scroll (источник: foundation 1.13.0 sources, `PagerState`), so it cannot help a tap. Now the count is 1, but a neighbour's slot is an empty box until `PagesAhead` fills it: one page at a time, once nothing moves and nobody touches the pages. The first frame still builds one page, at most three stay built, a far tab slides in from the next slot. A page out of sight is out of the semantics, its lifecycle stops at CREATED, and it ignores the minute clock. Guard: `InboxPagesReadyTest`. Effect on a device: (не проверено).

Under host load gfxinfo jank % is noise: identical builds gave 0.69 % and 24.95 % on scroll (источник: `ab.log`, `before1` vs `before2`). Compare trace counts on alternating installs (before → after → before → after; источник: trace_processor q9/q10, session scratchpad — `trace_processor` is the Perfetto CLI, not in this repo):

| Metric | before | after |
|---|---|---|
| tabs: frames per tap | 46–49 | 24–30 |
| pager: `Compose:recompose` passes | 928 / 690 | 432 / 432 |
| pager: `Recomposer:recompose` ms | 240 / 307 | 72 / 155 |

Tab frames with own CPU > 16 ms stayed 14–15 (источник: q10 `own_gt_16ms`): first composition of a new tab is untouched; next lever — a regenerated Baseline Profile.

## Связанные файлы

- `composeApp/src/commonMain/kotlin/com/antonchuraev/homesearchchecklist/App.kt`
- `core/designsystem/src/commonMain/kotlin/com/antonchuraev/homesearchchecklist/desingsystem/components/AppPageChipRow.kt`
- `feature/home/src/commonMain/kotlin/com/antonchuraev/homesearchchecklist/feature/home/presentation/inbox/InboxScreen.kt`
- `feature/home/src/commonMain/kotlin/com/antonchuraev/homesearchchecklist/feature/home/presentation/components/PagesAhead.kt`
- Task log: `docs/archive/perf-tabs-pager-scroll-2026-12-11.md` (переезжает из `docs/active/` в этой задаче)
