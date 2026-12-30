---
paths:
  - "**/core/designsystem/**"
  - "**/*Screen.kt"
  - "**/*Sheet*.kt"
  - "**/*Dialog*.kt"
---

# Design System — "Soft & tactile" (warm paper bg, cream cards, brand blue)

Located in `core/designsystem/`. Always use design system components instead of raw Material3 when available (e.g. `AppSwitch` not `Switch`).

**Colors (`theme/Color.kt`, redesign B 2026-10-16):** brand blue `#2196F3` (accent/icon) with `primary` role `#1565C0`; light page `#F4EFE7` (warm sand), card `#FFFDF9`; dark page `#161412`, dark card `#221F1B`. Bottom chrome (nav bar, Ask Gisti plate, capture dock) is warm sand one step below the page: `AppSurface.bottomChrome()` = `surfaceContainerHighest` `#E4DCD0` / `surfaceContainerLow` `#221F1B`; the existing `bottomChromeSeam()` lines (capture dock, control-arm dock) stay, no new seam or shadow. The v2 AI-chat sheet is `AppSurface.chatSheet()` (`surface` / `surfaceContainerLow`) without a top hairline; user bubble `AppChatColors.userBubble()` — `docs/decisions/2026-10-18-chat-sheet-warm-palette.md`. Never hardcode a hex in a screen — read `MaterialTheme.colorScheme` / `GistiColors` / `AppSurface`; the source of truth is `Color.kt`, this line is only orientation.

**Grouped lists (B, lighter since 2026-12-26):** rows are segments of one rounded card (`Modifier.groupSegment(position)` + `GroupPosition`, `AppShapeTokens.Group` 24dp) with NO border and NO dividers; `Modifier.groupEdgePadding(position)` adds the air at the card's top and bottom. In a task list only today's tasks (or a list without sections) are on the card, the rest lies on the page: `groupSegment(position, color = Color.Transparent)`. The time stands at the end of the row; a task for another day shows a column of two lines there, the DAY over the hour ("Mon" / "06:09"; a bare "09:00" always means today), and below its title only the repeat or "Overdue". At a large font, or when the title gets too narrow, the whole due goes to one line below the title ("Mon, 06:09"). The nearest task has it in blue with "In 40 minutes" below its title. Tasks of past days are a group of their own on the page under "Overdue", without the word in each row and never counted in "N more today"; one missed earlier today stays in today's card and says "Overdue"; a bell appears only crossed out. Between the texts of two tasks stand at least 20dp (`GroupRowPaddingVertical`); when a title wraps, the checkbox and the time stand on its first line; a cut title ends with a whole word (`WordCutText`), and the star of an important task follows its last word (`TaskRow`, `GroupedRowText` / `TaskWhen` in `feature/home`). Round checkboxes (`AppRoundCheckbox`), section headers via `AppSectionHeader` without an icon. Do not wrap each row in its own outlined card.

**Design refresh (2026-12-24):** `GistiCloud` is Gisti's face, no sparkle on new AI surfaces. Page tabs are text + count + underline (`AppPageTabRow`), never pill chips or coloured dots. Colour goes on large surfaces only (`NextTaskCard`, widgets, tiles). An empty My day is one `StartActionRow` with a plus ("Add for today"), never a row with a checkbox that looks like a task; the empty Inbox and an empty project use `EmptyStart` instead (cloud, question, two ready examples), because "Add task" already stands in the plate. The Inbox header is one line (date, List / Widgets) with the page tabs below; the selected tab names the page, there is no "Inbox" headline. Above the list stands at most ONE `HintStrip`, chosen by `inboxStrip()`: never add a second card there, add a case to that order. "Notifications are off" waits for the first task with a time; the offer to remind names the task, and its time is never cut. Why: `docs/decisions/2026-12-24-design-refresh-cloud-one-page-chat.md`. Adding a task is "Add task" in the bottom plate (`PlateActionRow`, opens `QuickCaptureDock`), never a list row; the cloud beside it, with the word "Chat" under it, is the chat (hold it to speak), then the call; the word is whole or absent (large fonts), never cut; the rail and the drawer carry a cloud only when the plate is hidden. The shell draws the button on every tab; a screen with its own capture registers it with `PlateAddActionEffect`, otherwise the task goes to the Inbox. A project is drawn with `ProjectMark` (colour and emoji the user picked, no automatic dot), its progress with `SegmentedProgress`: `docs/decisions/2026-12-25-design-refresh-wave2-pinned-add-project-look.md`.

**One of each (2026-12-26):** everything done is always `AllDoneCard` ("You finished everything" and a count below); the Calendar says the same words in one line, without a second cloud. The Projects tab is one card of rows with one number each. A day of the calendar has one mark however many tasks it holds, and the week is the same circles at every width (a wide window adds arrows). The header of a project has Back and the menu only. On a wide window a page that stands over the bottom plate takes `Modifier.plateContentWidth()`, the plate's own measure, so their edges meet. A button that moves a task names the time it moves to ("Move to 09:40"), counted by the function that moves it. A repeat in the capture strip reads as a rule with its hour ("Saturdays 10:00"), see `resolveRepeatWithTimeLabel`. A link or a row is an action ("Add a list from a photo or file"), not a statement. `AppTextField` puts the caret after a text the app sets; a new field over a plain String must do the same.

**Capture dock, task card, project sheet (2026-12-26):** `QuickCaptureDock` is a field plus ONE line, never a third row. Where the task goes is a mark at the start of the field (`fieldLeading`, `CaptureProjectLead`). On the line "when" is one pill of segments (Today or, after noon, Tonight; Tomorrow; calendar), the star and the Gisti cloud are two circles at the far end; all of it fits 360dp at font scale 1.3 without scrolling, so do not add a chip there: a new way to fill the field goes to `CaptureGistiSheet`, which the cloud opens; the typed text goes to the chat only by the sheet's own row, never by the tap on the cloud. The project screen has the same line; it has no sources, so over an empty field its cloud opens the chat at once. A date and a repeat replace each other on this line; only the classic layout keeps both. With a date chosen both quick days leave, so the calendar stays in sight. The calendar closes by its own chip or Back: Send is the only blue button. The microphone stands in Send's place while the field is empty. In `ItemDetailsSheet` a filled chip is a set value and an outlined one is an offer; the day tiles are Today / Tomorrow / Other date. In the project sheet (`OverflowMenuSheet`, Inbox and detail) a new setting goes to its "List view" page: "This project only" holds the project's own keys, "All lists in Inbox" the shared display options; do not merge the two.

**Sheets:** use `AdaptiveSheetOrDialog` or `AppModalBottomSheet` (`containers/`), never the raw Material `ModalBottomSheet`: it does not scroll its content and jumps after a fling. The container scrolls by itself; pass `scrollable = false` only for a lazy list or for buttons pinned under a scrolling part, and scroll that part yourself. Why: `docs/solutions/ui-improvements/bottom-sheet-scroll-and-fling-jump-2026-12-25.md`.

**Spacing (`theme/Dimens.kt`):** `AppDimens` — `SpacingXs` 4dp, `SpacingSm` 8dp, `SpacingMd` 12dp, `SpacingLg` 16dp, `SpacingXl` 24dp, `SpacingXxl` 32dp.

**Spacing density — keep stacked layouts compact (UI-review check).** When stacking title → subtitle → options/chips → action inside a sheet / dialog / form, default to **tight** inter-element gaps: `SpacingSm`–`SpacingMd` between adjacent elements. Reserve `SpacingXl`/`SpacingXxl` for genuine **section** breaks, not routine element-to-element gaps — over-spacing reads sparse/unpolished. Chips (and any `minimumInteractiveComponentSize` control) already carry ~16dp phantom vertical air per 48dp touch target, so `FlowRow` `verticalArrangement` = `0`–`SpacingXs`, never `SpacingSm+`. **When building or reviewing such a layout, flag any adjacent (non-section) gap ≥ `SpacingXl` as too loose and tighten it.** Precedent: post-cancel reason-picker (`PostCancelReasonSheet`, 2026-07-01) shipped with 24/16/32dp gaps → felt airy; tightened to 12/8/16 + 0 row-gap.

**Component naming:**
- Wrapping a single Material3 widget → `App` + widget name in `components/` (`AppButton`, `AppSwitch`, `AppTextField`).
- Layout container → `App` + name in `containers/` (`AppScaffold`).
- Composing multiple widgets into a reusable pattern → descriptive name in `components/` (`EmptyState`, `AddItemInputField`).
- Feature illustration → descriptive name in `illustrations/` (`CreateViaAiIllustration`).

**Components:** `AppButton`/`AppButtonSecondary`/`AppButtonText`/`AppButtonDestructive`; `AppCard` (flat tonal container, 1px `outlineVariant` hairline, no shadow, `AppShapes.medium` 16dp); `AppSwitch` (visible unchecked track = outlineVariant); `AppTextField` (outlined + keyboard options); `EmptyState`; `AddItemInputField`; `AppScaffold` (auto-handles system insets).

**System insets (edge-to-edge) — MANDATORY.** Screens **with** `AppScaffold`: automatic via `WindowInsets`, nothing to do. Screens **without** `AppScaffold` (`WelcomeOnboardingScreen`, `PaywallScreen`, `SplashScreen`) MUST add:

```kotlin
Column(
    modifier = Modifier
        .fillMaxSize()
        .background(MaterialTheme.colorScheme.background)
        .statusBarsPadding()
        .navigationBarsPadding()
        .padding(horizontal = AppDimens.ScreenPaddingHorizontal)
)
```

Per-item actions go in `ItemDetailsSheet`, not on the card — see `.claude/rules/ui-card-patterns.md`. Adaptive top bars (`AppScaffold` Compact vs Medium) — see `.claude/rules/adaptive-navigation.md`.

## Haze backdrop blur (glass chat dock) — ⛔ pin 1.7.2, NOT 2.0-alpha

The `GistiGlassChatDock` (`components/gisti/GistiChatDock.kt`) is the shared frosted-glass overlay (MainScreen + ChecklistDetailScreen). Blur via **`haze` 1.x** (currently `1.7.3`, the last 1.x) (`gradle/libs.versions.toml`, single `dev.chrisbanes.haze:haze` module).

- **NEVER bump haze to `2.0.0-alpha*`.** That alpha (separate `haze-blur` module, `blurEffect{}` DSL, `HazeColorEffect`) **does not render the backdrop** — only a flat tint draws. This cost a whole session (2026-06-07): symptom looked like a layout bug but the root was the alpha version. Web search will suggest the 2.0 `blurEffect{}` shape — ignore it.
- Working API (proven in prod swapfaceandroid): `Modifier.clip(shape).hazeEffect(state, style = HazeStyle(blurRadius = 16.dp, backgroundColor = surface, tint = HazeTint(color.copy(alpha = 0.6f))))`. `hazeSource` on the scrolling content, `hazeEffect` on the dock — **siblings in one Box**, one shared `rememberHazeState()`. Never wrap the effect node in `AnimatedVisibility`/`Surface` (kills sampling). No top hairline (reads dark on white).
- Bottom dock that must blur the navbar zone: use `AppScaffold(contentExtendsBehindNavBar = true)` so content goes edge-to-edge and the dock's blur covers the navbar (else: double navbar inset + an un-blurred strip). The dock owns its `navigationBarsPadding()`; pass `bottomPadding` for the gap above it (8dp on MainScreen).
- Verify blur actually renders with the Roborazzi high-contrast detector (`androidHostTest/.../ChecklistDockGlassScreenshotTest.kt`) — stripes smeared = works. Full write-up: `docs/solutions/features/blur-under-chat-dock-haze-1.7.2-downgrade-2026-06-07.md`.

## Scrim / dimming overlay z-order — the nav-bar strip stays dock-white

A full-screen scrim/dim over a dock screen (e.g. item-create mode dimming everything except the create dock) MUST **not** dim the bottom system-nav strip. That strip is the `windowInsetsBottomHeight(WindowInsets.navigationBars).background(gistiDockColor())` sibling Box painted at the screen bottom — it is **visually part of the dock** (same `gistiDockColor()`), so the system-nav zone must read as one continuous surface with the dock, bright, never dimmed.

**Draw order inside the anchor `Box` (later = on top):**

```
[hazeSource list content]  →  [content scrim]  →  [nav-bar strip]  →  [GistiGlassChatDock]
```

- The scrim goes AFTER the list (so the list dims) but BEFORE the nav-bar strip AND the dock (so both draw on top and stay bright).
- Same rule for the top-bar scrim: it is a sibling ABOVE `AppScaffold` in a root Box (dims the status bar + pinned app bar); both scrims share ONE `scrimAlpha` (`animateFloatAsState`) so they fade in lockstep with no seam.
- Dock keeps touch priority automatically (drawn last). The scrim's tap-to-dismiss (`animateTo(Peek)`) sits below it.

**Check when adding/reviewing a scrim:** if the bottom gesture/nav zone goes grey/black while the dock is bright, the nav-bar strip is drawn BEFORE the scrim — move it after. Precedent: the item-create scrim (2026-07-06) first shipped with the strip drawn before the scrim → the bottom system nav dimmed dark; user reported "нижняя системная навигация должна быть белой". Fixed by reordering strip after the content scrim.
