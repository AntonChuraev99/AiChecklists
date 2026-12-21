# R6 — colour tiles (2026-12-21)

**Status: approved by the owner on 2026-12-21.** R6 replaces the R4/R5 tile surface, header grammar and row unit. What R5 decided about behaviour stays: titles wrap before they ellipsize, one fixed give-way order, action slots in empty and all-done states.

**Why.** The owner likes the widgets in the Claude mobile app (beta, 2026-12-14) and asked to move the Gisti widgets in that direction. The report and the canvas are private artifacts; their links are in project memory.

**Boundary.** Only the direction is taken, from what is visible in the app. The palette, objects and layouts are our own. Do not copy code, palettes or text from the `android-widget-builder` skill into this repo: its licence forbids derivative works.

## The tile rule

1. One saturated ground fills the whole tile; neighbouring tiles differ in hue.
2. Quiet label → one large phrase with a noun ("4 left", "20 open") → one object.
3. The object carries data. No decoration.
4. One cream sheet (`#FFF4E1`) with dark text marks where to act.
5. One main action. Flat: no shadow, glow or gradient.
6. A larger size adds a layer of information; it does not stretch the smaller one.

| Tile | Accent | Object → what it encodes |
|---|---|---|
| Today | blue | sun arc → time of day; ring = open, dot = done, sun = now |
| Next reminder | peach | clock face → sector = time left |
| Checklist | the list's accent | ring notebook → open items |
| Progress | the list's accent | abacus → one bead per item; Small above 12 items = solid bar |
| Week ahead | lilac | blocks → one per item, a column per day |
| Quick capture | graphite | photo, sheet, link; the only tile without a number |
| Projects | amber | folders → filled share = done |

## Colours

| Accent | ground | box | dim | mark | soft | onPaper | tick |
|---|---|---|---|---|---|---|---|
| blue | `#004C9A` | `#003A78` | `#5CA0F8` | `#9DC7FE` | `#CCE0FA` | `#132741` | `#0A59AD` |
| green | `#0F5B30` | `#024621` | `#67AE7D` | `#7BEDA1` | `#CAE7D1` | `#0D2E19` | `#1F6B3D` |
| peach | `#923B01` | `#752D00` | `#F48B5A` | `#FFC1A5` | `#F7D6C8` | `#3C1D0E` | `#943C02` |
| lilac | `#543098` | `#421783` | `#A587F9` | `#C7B8FE` | `#DFD9F8` | `#28213F` | `#633FAE` |
| pink | `#871C49` | `#6F0037` | `#EA769D` | `#FEB1C7` | `#F7D3DC` | `#3C1A25` | `#9A2957` |
| amber | `#573B06` | `#412A01` | `#B08F5F` | `#FEBD53` | `#EEDBC0` | `#352201` | `#745422` |
| graphite | `#33302A` | `#47433B` | `#8C857A` | `#F2E6D2` | `#DDD5C8` | `#2A2620` | `#4A453C` |

Shared: phrase `#FFFFFF`, sheet line `#EBDCC2`, sun `#FFC24B`, overdue `#A11D16` on `#FFDCD2`, folders `#F7AE36` / `#FFE3AE`. Text contrast inside tiles is at least 5.41:1.

## Sizes

- Row unit 100dp instead of 88 (Small/Wide 100 high, Square/Large 208); 116 at fontScale 1.3.
- On the owner's 5-column launcher a 4×2 widget is **270×180dp**, not ~374×204. Design and test the launcher export at that size.

## Rules learned from a live Claude widget on the device

- Open items always come first. In a 270×180 cell the live widget showed only one row, and it was already ticked off.
- A text button never shares a row edge to edge with the sheet: the Russian label overlapped it. Use a round "+" when tight.
- Empty state is one phrase plus one button, not a zero and "empty" together.
- Worth building: "+" opens an input sheet over the home screen without launching the app.

## Glance

- Native: grounds, sheet, rows, checkboxes, buttons, text. Keep text as real `Text`.
- Pre-rendered bitmap per size: arc, clock, abacus, blocks, folders. No tap on a single part of a bitmap.
- The sun, the sector and "in 25 min" go stale between updates; show the absolute time.

## Decisions (owner, 2026-12-21)

1. Colour tiles replace the white R4/R5 tiles.
2. Row unit 100dp (Regular), 116dp (Large, fontScale ≤ 1.3). Huge: 132dp, to be confirmed on screenshots.
3. The desk title is the date. The state headline ("4 things left today") stays only as the header's spoken description.
4. Launcher colours are fixed. The export copy that promises wallpaper colours goes.
5. Left to us: Today Square and Wide show the day arc and **one** task, the nearest one. The full list is in Large.

Kept from before R6: one item is on Home once. If the Next reminder tile owns an item, Today does not repeat it as a row, but its ring is on the arc and it is counted in "N left".

## States

| Tile | First day | All done | Overdue or missed |
|---|---|---|---|
| Today | "Plan today", rising sun, "+ Add a task" | "All clear", setting sun, "+ Add for today" | "N overdue", coral rings on the arc, the overdue row on a cream sheet |
| Next reminder | "Set a time", dashed clock, "+ Add" | the next one ("9:00 · tomorrow"), "Change" | "Missed" chip, coral sector, "Done" |
| Checklist | "Start here", blank pad with "+ First item" | "All 9 done", "New round" as the first row, then done rows | "N overdue", red ring and date on the row |
| Progress | "9 to go", all beads right, "Start with: Milk" | "All 9 done", "New round" | never: progress has no deadline |
| Week ahead | "Free week", "+ Plan a day" | "Quiet week", "Next: Dec 29" | never: Today holds overdue items |
| Projects | "First project", dashed folder, "+ New" | "All done", "2 projects finished" | never |
| Shared | loading: `box` blocks after 150 ms · error: "Couldn't load / Your items are safe / Try again" on the tile's own ground · deleted list: graphite, "This list is gone", "Choose list" | | |

Dark theme: the same tiles. The grounds are already deep; only the page behind them changes.

Not checked: fontScale 2.0, dark theme, Russian strings on Large and Wide. Known: at fontScale 1.3 a long Russian title is cut after two lines in Today Square and ellipsized in the 4×2 launcher widget.

## Cross-check: the same six kinds made from scratch in Claude (2026-12-21)

Six prompts gave data and actions only, no colours or shapes. Each result was shot in four sizes; one was then changed by a message.

- **Style confirmed.** Every result came out as one saturated field, one large number and one flat shape that carries data. Week ahead matched R6 almost exactly (stacked cubes per day).
- **Kept as in R6:** the day arc (it shows "now", hour tiles do not), the clock face, the three capture objects, the folders.
- **Adopted, after the R6 layout lands:**
  1. Progress Square: the "Next" row ticks the item in place. Needs the item and fill ids in the tile data.
  2. When a list is complete, "New round" does not sit where the tick was, so a second tap cannot start a round by accident.
  3. Today: the mark of the nearest task on the arc takes the accent of its row.
- **Not covered:** updates on a real launcher; ticking was tried on the in-chat preview only.
