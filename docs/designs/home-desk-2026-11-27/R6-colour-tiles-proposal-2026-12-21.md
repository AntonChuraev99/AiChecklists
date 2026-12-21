# R6 proposal — colour tiles (2026-12-21)

**Status: proposal, waiting for the owner's decision. Not implemented.** Until it is accepted, `DESIGN_SPEC.md` § R5 (white tiles) stays in force. If accepted, R6 replaces the R4/R5 tile surface.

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

## Open questions for the owner

1. Row unit 100 instead of 88? Recommended.
2. Date as the desk title instead of "4 things left today"? Recommended: the Today tile already says it.
3. Fixed colours on the launcher instead of wallpaper tinting? Recommended; the export copy that promises tinting must go.
4. Today Wide/Square: one task plus the day arc instead of up to two rows in Square?

Not checked: fontScale 2.0, dark theme, Russian strings on Large and Wide. Known: at fontScale 1.3 a long Russian title is cut after two lines in Today Square and ellipsized in the 4×2 launcher widget.
