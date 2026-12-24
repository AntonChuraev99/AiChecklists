# DESIGN_SPEC — Home header with a view switch people notice (2026-12-23)

- **Platform:** Android (Compose Multiplatform, commonMain). Web and iOS have no desk, so they get the same header without the switch.
- **Method:** native. **Surface mode:** Operate, with one authored motion moment: the switch.
- **Screen:** the first tab. It has two views: the list (`InboxHeader` in `InboxScreen.kt`) and the desk of tiles (`DeskHeader` and `HomeViewToggle` in `DeskChrome.kt`).
- **Owner request:** the switch looks like a one-line-high secondary setting. Rebuild the header so that switching is beautiful and clear, and animate the button itself. Tiles, widgets and the bottom panel stay as they are.
- **Replaces** the recommendation of `docs/designs/inbox-header-2026-12-10/DESIGN_SPEC.md` (a single small icon). Its control inventory and traps still apply.
- **Status:** the owner picked **variant A** on 2026-12-23, on the live prototype. New names below are proposals; none of them exists in code yet (не проверено).
- **Prototype:** `<scratchpad>/cw/header2/index.html`, frames in `<scratchpad>/cw/header2/shots/`. Throwaway, not published from `docs/`.

## Variants

| id | Construction | Good | Cost |
|---|---|---|---|
| **A — opening pill (recommended)** | On the title row, right. The open view shows glyph + word, the other one is a bare glyph | Names the current view, keeps a large title, adds no extra row of controls | Long project names are cut sooner. Display options moves into ⋮. The desk's tiles start about 46dp lower, the list about 13dp |
| B — wide switch | Its own full-width row, two labelled halves | The clearest and the largest target. Display options stays visible | The list starts about 73dp lower, the desk about 64dp. In the list, two rows of selectors sit close together (view, project) |
| C — two miniatures | Two small pictures of the screens, first on row 1, left | The liveliest motion. The title gets the full width | No words. The desk starts about 54dp lower, the list about 21dp. Display options moves into ⋮. "Get credits" is shortened on narrower screens |

**Why A:** it is noticeable, reads without guessing, and does not add a row of buttons.

**Credits chip on the desk: yes, in all three.** Without it, a person whose Home is the desk has no way to the paywall from this tab.

## Shared by all variants

1. **One header, one switch.** The header is lifted out of `AnimatedContent` in `HomePaneSwitcher` and drawn once above both panes. The switch never moves on screen, because there is only one of it. `LocalHomeViewToggleEnteringFrom` is no longer needed.
2. **⋮ is always there, in the same place.** List menu: Display options, then (project pages only) a divider, Open project, Rename, Delete project. In B, Display options stays an icon and the system Inbox menu needs an item, so it repeats Display options. Desk menu: unchanged.
3. **P0 closed: nothing leaves the screen.** The title no longer shares a row with the credits chip. Row 1 yields in this order: the date gets shorter → the date moves to the count line → (B and C only) the chip uses the short label. The chip and ⋮ are never squeezed.
4. **Label of the second view:** "Widgets" instead of "Home". The tab, the list and the desk are all "home", so that word does not tell the views apart. The ⋮ menu already says "Add widget".
5. **Scroll:** as today. The list header is fixed, the desk header scrolls away with the tiles (header `translationY` = −desk scroll, clamped to its height). A user switch to the desk starts at the top, so the switch cannot slide from under the finger.
6. **Not shown** (as today): the switch on the borrowed transient list and where the desk is unsupported; the title then takes its width. The whole header gives way to `DeskEditTopBar` in Edit Home.

## A — structure

```
HomeHeader  Column(fillMaxWidth)
├─ Row 1  height 48 · padding start 20, end SpacingXs · CenterVertically
│   ├─ HeaderDate        weight(1f)
│   ├─ CreditsToolbarAction(source)
│   └─ ⋮  IconButton 48
├─ Row 2  height 48 · padding start 20, end ScreenPaddingHorizontal · CenterVertically
│   ├─ Title             weight(1f) · end gap 10
│   └─ HomeViewSwitch    height 48
└─ (list pane) count line · then AppPageChipRow
   (desk pane) 10dp gap · then DeskGrid
```

| | List | Desk |
|---|---|---|
| Date (row 1) | "Среда, 23 дек." → "Ср, 23 дек." → "23 дек." → moves to the count line | "Среда" → "Ср" |
| Title (row 2) | Page name | "23 дек." |
| Count line | "6 задач", or "Ср, 23 дек. · 6 задач" when row 1 has no room | none |

Pick the date form by measuring (`TextMeasurer`) against the width that is really left, not by a font-scale threshold. Never an ellipsis in a date.

### Components and tokens

| Element | Component | Tokens | States |
|---|---|---|---|
| Date | `Text` | `bodyMedium` Medium, `onSurfaceVariant` | forms above |
| Credits | `CreditsToolbarAction`, unchanged | as today | count · "Get More Credits" · PRO |
| ⋮ | M3 `IconButton` + `DropdownMenu`, as today | `onSurfaceVariant`; Delete `error` | closed / open |
| Title | `BasicText` with `TextAutoSize`, 1 line | `headlineLarge`, down to 0.8×, then ellipsis; `onSurface` | `heading()` |
| Switch track | custom, drawn | `surfaceContainerHighest`, full pill, 48 high | — |
| Switch thumb | custom, drawn | `onSurface`, full pill, 40 high, inset 4 | rest / travelling |
| Open label | `Text` | `labelLarge`, `surfaceContainerLowest`, font scale capped at 1.3 (`CappedFontScale`) | rolls with the thumb |
| Open glyph, list | drawn | `surfaceContainerLowest` | three rows |
| Open glyph, desk | drawn | `AppTilePalette.Blue.mark`, `Amber.mark`, `Green.mark` | wide tile + two halves |
| Resting glyph | drawn | `onSurfaceVariant` | static |

Dark theme: the same roles. The thumb turns light there, so the three tile pieces take the `ground` colour of the same palettes instead of `mark`.

The ink thumb is the same "selected" sign as the selected project chip. Blue stays for actions, so the switch does not compete with "Get More Credits". Contrast: label 15.8:1, resting glyph 5.4:1, thumb on track 11.8:1.

### Switch geometry (dp)

- `C` = 48: the closed side. `E` = 12 + 24 (glyph) + 8 + widest of the two labels + 14: the open side. Total = `E + C + 8`, so it is **constant** and nothing beside it moves.
- If the title would get less than 116dp, the labels are dropped and `E` = 48. This is a measured rule; it happens at 320dp and at 360dp with the largest fonts.
- Hit areas: the open side `E`, the closed side `C + 4` = 52 wide. Both are 48 high.
- Glyph box 24 × 20. List: three rows (dot 4, bar 17 × 3) at y 1.5 / 8.5 / 15.5. Desk: tile 24 × 9 on top, two tiles 11 × 9 below, radius 3. Row 1 becomes the wide tile, rows 2 and 3 become the halves: the same layout as the desk itself.
- The resting glyphs are painted on the track and never move. The opaque thumb covers and uncovers them. The moving glyph rides above the thumb.

## Motion (A)

Five `Animatable<Float>`, each 0 (list) … 1 (desk), one target. Everything on screen is computed from their values, so a tap in mid-flight only changes the target: value and velocity carry on.

| Part | Spring (damping / stiffness) | What it does |
|---|---|---|
| Leading thumb edge | 0.80 / 430 | goes first |
| Trailing thumb edge | 0.80 / 190 | follows, so the thumb stretches, then closes up |
| Glyph pieces, first → last | 0.76 / 380, 290, 220 | row → tile: position, size, radius, colour. Each hops 4dp at the middle. Order is reversed on the way back |

`p` = mean of the two edges.

| Time | Seen |
|---|---|
| 0 ms | Tap. Ripple. The leading edge starts |
| ~60 ms | The thumb is stretched, the old word has gone, the rows are folding |
| ~110 ms | Tiles take their colours; the new word rises from below; the new page is coming in |
| ~170 ms | The new page is readable |
| ~240 ms | The thumb has closed up |
| ~450 ms | Fully at rest |

- **Word:** old alpha `1 − 3p`, new `2.2p − 1.2`, 24dp vertical roll. Its x follows the last glyph piece, so pieces never cross the word.
- **Title and date:** crossfade with a 10dp rise; old alpha `1 − 2.4p`, new `1.9p − 0.75`.
- **Panes:** the same `p`. Old alpha `1 − 1.9p`, new `1.9p − 0.5`, 36dp horizontal shift, desk from the end side. This replaces the separate transition spec, so button and page cannot drift apart. The transient list keeps its plain crossfade.
- **Thumb** is clamped to the track: the overshoot shows as a slight squeeze at the end, never outside.
- **Reduced motion** (`LocalReducedMotion`): `snapTo` for all five, then one 120 ms fade (`AppMotion.ReducedMotionMillis`) of the glyph and the page.
- These springs are softer than `AppMotion.spatialDefault`, which finishes before the folding can be seen. Add them to `AppMotion` as one named group (`viewSwitch…`), not as literals in the screen.
- **Haptics:** none. The change is large and visible.

## States

| State | Header |
|---|---|
| Loading | Row 1 full. List title falls back to "Inbox", no count. The switch works |
| Error | As Loading |
| Empty | List "0 tasks"; desk unchanged |
| Success | As in the frames |
| 0 credits | The chip shows "Get More Credits"; only the date yields |
| Saving the choice failed | The switch returns to the old view with the same motion, plus the existing `desk_msg_save_failed` snackbar |

## Copy

| Key | EN | RU | HI |
|---|---|---|---|
| `desk_view_list` | List | Список | सूची |
| `desk_view_home` (value changes) | Widgets | Виджеты | विजेट (needs review) |
| `home_header_day_month` (new) | Dec 23 | 23 дек. | 23 दिस |

B and C also need a short zero-credits label for narrow screens: Credits / Кредиты / क्रेडिट. Its spoken label stays "Get More Credits". Everything else is reused.

## Flow

- Switch → existing callbacks `onShowDesk()` and `DeskIntent.SetHomeView(HomeView.Inbox)`. No new destination. Back does not undo it: it leaves the app as today. On the transient list Back returns to the desk, as today.
- Tapping the open side does nothing (already selected).
- Display options → closes the menu, opens the existing sheet. Back closes the sheet.
- Credits → existing paywall route. Back returns to the same view. New source value `v2_desk_credits_chip`; do not rename existing ones.

## Accessibility

- The group is a `selectableGroup` labelled "View"; each side is `Role.RadioButton` with `selected` and its word, also when the word is not drawn.
- Selection is not colour alone: the thumb, the word and the glyph shape all change.
- Desk title is spoken as the full date plus the existing "things left today" headline.
- Order: date → credits → ⋮ → title → switch → content.
- RTL: mirror the whole switch, including glyph x.

## Adaptive

- 412dp at 1.3, Russian, 0 credits: everything fits, full date, both words possible.
- 360dp at 1.5: glyph-only switch, date on the count line at 0 credits, chip and ⋮ whole.
- Medium and wider: the list header keeps `adaptiveContentWidth`, the desk its own cap. The header width follows the shown pane; do not stretch the switch.

## Test tags

Keep all three names and meanings: `desk_view_toggle_list`, `desk_view_toggle_home` (both always present, the open one selected) and `desk_more_options` (desk ⋮ only; the list ⋮ must not carry it).

- `DeskTestTagsTest` looks for the switch inside the desk. Once the header is shared, it has to compose the shared header. That changes an existing test: tell the owner, do not weaken the assertion.
- `HomeViewHeaderVisualReportTest` calls `DeskHeader` directly and needs the new entry point.
- Device flows (`desk-home-smoke.sh`, `desk-reverify.sh`, `desk-checklist-tile-tick.sh`, `_analyze-common.sh`) read the CHECKED state of `desk_view_toggle_home`; it stays valid. `_analyze-common.sh` relies on the desk having no credits node: that stops being true.
- `desk-home-smoke.sh` expects `desk_more_options` to disappear on scroll: it holds only if the desk header still scrolls away.

## B and C — enough to extend after the pick

**B.** Row 1 (52): date `headlineMedium` SemiBold with `TextAutoSize`, credits, ⋮. Row 2: switch, full width minus 16 on each side, height 56, track `surfaceContainerHighest` radius 20, thumb `surfaceContainerLowest` radius 16 with a soft shadow, two equal halves, glyph 1.15× + `titleMedium`. Below, in the list pane only: title, count, Tune icon. Desk pieces use `ground` colours of Blue, Peach, Green. Pieces fly across the whole switch with a 7dp hop; both open words fade out while they cross. Date in row 1 is the same in both views, so it does not animate.

**C.** Row 1 (60): two miniatures 58 × 48, gap 8, start 16; credits; ⋮. Row 2 (44): title, full width. Count line: "Ср, 23 дек. · 6 задач". Resting miniature: `surfaceContainerHighest`, glyph `outline` (3.5:1). Open one: `surfaceContainerLowest`, 3dp `primary` frame, which stretches like the thumb in A. Pieces hop 9dp and take the `ground` colours of Blue, Amber, Peach; each row's checkbox ring becomes a detail of its tile (the first one, the sun). Hit areas 62 × 52. Words exist only for screen readers.

## Checked

- Playwright, Chromium, Roboto. Font enlargement follows Android's non-linear table for 1.3 and 1.5 (source: AOSP `FontScaleConverterFactory`, from memory; it matches the measured title in the device frame).
- Frames: both views at 1.0 and 1.3, 0 credits at 1.3; motion at seven moments forward and five back; 360dp at 1.5, 375dp and 320dp at 1.3, a long project name, the open menu.
- Script: no header control outside the frame and no overlap in any frame. The only cut text is the long project name in A, by design. The switch top is the same in every state of a variant.
- Interruption: three reversals within 80–140 ms, no jump in the thumb position.
- Fixed on the way: glyph pieces crossed the word (A, B); the date vanished at 360dp / 1.5 / 0 credits (A); resting miniatures were too pale (C); the motion ended before the folding could be seen.
- **Not checked:** a real device or Compose rendering, frame rate, TalkBack, dark theme, Hindi, font 2.0, PRO chip.

## Critique

Scores 0–4 for visibility, match, control, consistency, prevention, recognition, flexibility, minimalism: today 2·3·3·2·2·2·2·2 = 18/32; A 4·3·3·4·3·3·3·3 = 26; B 4·4·3·3·3·4·3·2 = 26; C 4·3·3·3·3·2·3·3 = 24. No open P0 or P1.

- P2 (A): a long project name is cut; the full name stays in semantics and in the project page.
- P2 (B): two selector rows close together in the list.
- P2 (C): no visible words.
- P3 (A): "List" leaves slack inside the thumb, the price of a constant width.

## Handoff — A

- **`@feature-expert`:** the desk credits source and its wiring; lifting title, count and menu state out of `InboxScreen` to the shared header; desk scroll reset on a user switch. `OnListMenuOpen` has no page guard in the reducer, so ⋮ on the system Inbox needs no change there.
- **`@compose-expert`:** everything drawn.
- **Files:** `HomeTabRoute.kt` (`HomePaneSwitcher`), `DeskChrome.kt`, `DeskScreen.kt`, `InboxScreen.kt`, `Motion.kt`, `CreditsToolbarAction.kt`, `strings.xml` × 3. Reuse `CreditsToolbarAction`, `CappedFontScale`, `AppPageChipRow`, both existing menus.
- **Order:** switch alone with a settable progress and still frames at p = 0, 0.25, 0.5, 0.75, 1 → shared header in both views → panes driven by the same progress → menus and chip → strings and tags.
- **Traps:** (1) read the animated values in the draw or layer phase only, otherwise both panes recompose every frame; (2) hold the five values above `AnimatedContent`, or an interrupted switch restarts them; (3) keep the desk's `SaveableStateProvider` behaviour, both panes must still never compose the desk twice.
- **Screenshot matrix:** 320 / 360 / 412dp × 1.0 / 1.3 / 1.5 / 2.0; RU, EN, HI; 80 / 0 / PRO; long project name; Loading, Error; ⋮ open; one dark frame. Pass: no header node beyond the edge, switch top equal in both views.

## Reference frame

`<scratchpad>/cw/header2/shots/A-states.png`; motion: `A-motion.png`, `A-motion-back.png`.
