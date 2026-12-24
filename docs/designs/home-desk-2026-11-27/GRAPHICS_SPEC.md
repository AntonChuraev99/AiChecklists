# Gisti graphic language: GRAPHICS_SPEC

Platform: Android (Compose plus Glance widgets). Light theme was checked. Source of truth: `build-final.js` with `lib.js`, `icons.js`, `data.js` and `illustrations.js`. Every coordinate in those files is drawn by hand. `lib.js` only does trigonometry: open-loop gaps, arc segments and the pen ribbon.

The language is a hybrid:
- **Icons** use the Ledger style.
- **The open loop** appears on the 8 brand glyphs only.
- **Data displays** use Ledger.
- **Illustrations** use Pencil Margin.
- Pebble is dropped.

Board: `board-final.png`. QA sheets: `qa/qa-24.png` (5× on the grid), `qa/qa-16.png` (8×), `qa/qa-sil16.png` and `qa/qa-pairs.png` (the confusable pairs at 16dp, outline and blob).

## 1. Rules

| Rule | Value |
|---|---|
| Grid | 24dp master: live area 2–22 with 2dp padding. **Own 16dp master** with live area 1.5–14.5, used for metadata and quiet headers. 20dp and 18dp reuse the 24 master; its 1.75 stroke renders as 1.46 and 1.31dp. |
| Stroke | 1.75 at 24, 1.5 at 16. One weight per glyph. **Dot tokens:** r 1 inside a frame, r 1.25 standalone (24). At 16: r 0.9 inside a frame, r 1.25 standalone. No other radii. |
| Caps and joins | Round and round. Arrowheads are open (two strokes). There are no filled triangles. |
| Radius | Outer radius 2.5 at 24 and 2 at 16. Inner radius 1–1.5 only on small sub-shapes. Corners are square only where the object is square (the fold of a page). |
| Angles | 0°, 45° and 90°. 60° is for the tick family only. **Written exceptions:** the voice-call handset follows the object; the share rails reuse the 30/60° tick family (Ledger nodes); the groceries basket taper follows the object. |
| Open loop | A 1.5dp visible pen-lift at the upper-right shoulder. On a rounded rect it sits on the right side just past the corner; on a circle or dome it sits at about 1–1:30. It appears **only** on inbox, today, ai (on the nib's shoulder), template, reminder, recurring, attachment and all-done. On recurring and attachment, the glyph's own free end is the loop; on all-done (g3) the pen-lift is the space between its two ticks. There is **no gap below 20dp**: the 16dp masters are closed. Never put it on a narrow pill (it reads as the letter C). |
| Fill = state | Outline means idle or open. A filled disc with a cut tick (`ItemCheck`) means done. The credits coin carries a solid stamped nib; the four-point sparkle is retired everywhere. A dot is at least 1.75 in diameter. Nothing else is filled. |
| Palette | Ink #24211C, ink2 #5B554C, primary #1565C0, cream #FFFDF9, sand #EFE9DF, plus amber #A86400 **only** for due soon or overdue. At most 3 at once. No gradients, no shadows. |

## 2. Icon inventory (53 at 24dp, 32 with a 16dp master)

| Group | File | Compose | 16dp master | Brand |
|---|---|---|---|---|
| Navigation | home | `GistiIcons.Home` | yes |  |
| Navigation | inbox | `GistiIcons.Inbox` | yes | open loop |
| Navigation | today | `GistiIcons.Today` | yes | open loop |
| Navigation | calendar | `GistiIcons.Calendar` | yes |  |
| Navigation | projects | `GistiIcons.Projects` | yes |  |
| Navigation | overview | `GistiIcons.Overview` | yes |  |
| Time and tasks | week | `GistiIcons.Week` | yes |  |
| Time and tasks | reminder | `GistiIcons.Reminder` | yes | open loop |
| Time and tasks | recurring | `GistiIcons.Recurring` | yes | open loop |
| Time and tasks | clock | `GistiIcons.Clock` | yes |  |
| Time and tasks | checklist | `GistiIcons.Checklist` | yes |  |
| Time and tasks | item-check | `GistiIcons.ItemCheck` | yes |  |
| Time and tasks | all-done | `GistiIcons.AllDone` | yes | open loop |
| Time and tasks | groceries | `GistiIcons.Groceries` | yes |  |
| Time and tasks | template | `GistiIcons.Template` | yes | open loop |
| Time and tasks | note | `GistiIcons.Note` | yes |  |
| Time and tasks | attachment | `GistiIcons.Attachment` | yes | open loop |
| Time and tasks | priority-flag | `GistiIcons.PriorityFlag` | yes |  |
| Capture | photo | `GistiIcons.Photo` | yes |  |
| Capture | pdf | `GistiIcons.Pdf` | yes |  |
| Capture | link | `GistiIcons.Link` | yes |  |
| Capture | mic | `GistiIcons.Mic` | yes |  |
| Capture | voice-call | `GistiIcons.VoiceCall` | — |  |
| Edit actions | add | `GistiIcons.Add` | yes |  |
| Edit actions | check | `GistiIcons.Check` | yes |  |
| Edit actions | undo | `GistiIcons.Undo` | — |  |
| Edit actions | edit | `GistiIcons.Edit` | — |  |
| Edit actions | resize | `GistiIcons.Resize` | — |  |
| Edit actions | drag-handle | `GistiIcons.DragHandle` | — |  |
| Edit actions | remove | `GistiIcons.Remove` | — |  |
| Edit actions | more | `GistiIcons.More` | yes |  |
| Edit actions | close | `GistiIcons.Close` | — |  |
| Edit actions | back | `GistiIcons.Back` | — |  |
| Edit actions | search | `GistiIcons.Search` | — |  |
| Edit actions | share | `GistiIcons.Share` | — |  |
| Edit actions | settings | `GistiIcons.Settings` | — |  |
| Desk | widget-gallery | `GistiIcons.WidgetGallery` | — |  |
| Desk | add-to-home-screen | `GistiIcons.AddToHomeScreen` | — |  |
| Desk | lock | `GistiIcons.Lock` | yes |  |
| Desk | ai | `GistiIcons.Ai` | yes | open loop |
| Desk | credits | `GistiIcons.Credits` | yes |  |
| Desk | premium | `GistiIcons.Premium` | — |  |
| Desk | sync | `GistiIcons.Sync` | yes |  |
| Supporting | chevron | `GistiIcons.Chevron` | — |  |
| Supporting | expand | `GistiIcons.Expand` | yes |  |
| Supporting | grid-view | `GistiIcons.GridView` | — |  |
| Supporting | list-view | `GistiIcons.ListView` | — |  |
| Supporting | keyboard | `GistiIcons.Keyboard` | — |  |
| Supporting | info | `GistiIcons.Info` | — |  |
| Supporting | warning | `GistiIcons.Warning` | — |  |
| Supporting | book | `GistiIcons.Book` | yes |  |
| Supporting | fitness | `GistiIcons.Fitness` | yes |  |
| Supporting | waveform | `GistiIcons.Waveform` | — |  |

**16dp silhouettes are distinct.** The confusable pairs are checked side by side in `qa/qa-pairs.png`:
- today (calendar + tick) / calendar (header + 4+2 dots) / week (seven day-ticks in a landscape row, no frame);
- recurring (rectangular loop, radius 2.5) / sync (circle, arrowheads on opposite diagonals);
- groceries (tapered basket, low handle) / lock (box with a tall shackle);
- pdf (solid folded corner + one bar) / template (clipboard + dot-dash rows);
- attachment (45° paperclip, wide channel, short return) / link (horizontal, two separated lobes);
- overview (bars on a baseline) / waveform (bars centred on a midline);
- ai (tick + nib spark) / all-done (open-loop ring + tick) / credits (edge-on coin).

Today and calendar intentionally share the two-ring calendar silhouette and differ by the inner mark. `GistiIcons.X` is the 24 master; `GistiIcons.Small.X` is the 16 master.

**Handoff to `@compose-expert`:**
- Convert `icons/24/*.svg` and `icons/16/*.svg` to `ImageVector` with `stroke = SolidColor(Color.Black)`. Tint via `Icon(tint)`.
- `ItemCheck` uses an SVG `<mask>` for the tick cut. At export, outline the stroke and subtract it (one path with `EvenOdd`), because `ImageVector` and `VectorDrawable` have no masks.
- `Attachment` uses a 45° group rotation, which `ImageVector` supports via `group(rotate)`.

## 3. Data-display kit (`data/`) and its Glance mapping

| Piece | File | Glance build |
|---|---|---|
| Progress ring, **N = 3–8** | `ring-N.svg`; `android/ring_N_k.xml` (39 files: every N and k) | `Box(center){ Image(R.drawable.ring_N_k, 88dp); Column{ Text(k, 26sp bold); Text("of N") } }`. A faint continuous sand track; done = arc (stroke 5, round) starting at 12 o'clock; open = a 2.5 point centred on its segment. **k = N draws a solid closed ring with the ink tick** (never dashed), and the count moves to the header text. Colours are resources (`gisti_widget_track_faint`, `gisti_widget_done`, `gisti_widget_track`, `gisti_widget_ink`), so night mode and dynamic colour resolve inside RemoteViews. |
| Compact bar (**N > 8** and all 1-row sizes) | `bar-compact.svg` | `Row(N×Box(weight 1, center){ done: Box(h 4dp, cornerRadius 2dp, bg primary); open: Box(4×4dp, cornerRadius 2dp, bg outline) })` beside a big count ("6 of 9"). No drawable. |
| Week rail | `week-rail.svg`, primitives in `rail-nodes.svg` | **No connector line.** `Column{ Row(7×Text count); Row(7×Box(weight 1, center){ Image(node_<size>_<state>) }); Row(7×Column{ Text(day); today: Box(12×2dp, cornerRadius 1dp, bg primary) }) }`. Size = load (8/10/12/15dp for 1/2/3–4/5+). Filled = all done; hollow ring = planned, nothing done; hollow ring with a centre point = partly done; 2dp point = nothing planned. **Today** = bold label plus a 2dp primary underline. An outer selection ring appears only on an interactive selection, never in a widget. |
| 4-week history | `history-dots.svg` | `Column(4×Row(7×Box(weight 1, center){ Image(dot_7dp | ring_6dp) }))`. **Two states only:** a solid primary dot = activity, a hollow 1dp hairline ring = empty. The future is blank. Columns align with the rail. |
| Due-soon node | `due-soon.svg` | `Row{ Image(rail_segment); Image(node_due tinted priorityIndicator); Text("10:30 · in 25 min", bold amber); Text(title) }`. Amber is never the only signal. |
| All-done mark | `all-done-mark.svg` | One VectorDrawable: a closed ring `@color/gisti_widget_done` + the pen tick (a filled path) `@color/gisti_widget_ink`. Static. |
| Assembled example | `example-week-widget.svg` | Rail + history + due node in a 2×2 Week body. |

Loading is never a partial arc: the op-log loader is three pulsing dots, so nothing in motion looks like the progress ring.

Rule: one hero datum per widget size. Meaning is always doubled by shape or text. Everything is a vector or a corner-radius Box, with no bitmaps.

## 4. Illustrations (`illustrations/`)

The Pencil Margin grammar:
- One ink line drawn with a broad-nib model: width follows stroke direction against a 40° nib, and the ends taper by pressure. There is no random jitter.
- Corners slow into fillets of radius 2.5.
- Closed outlines lift the pen at the upper right, the same open loop as the icons.
- The paper is flat sand shapes on the cream card. There is one blue accent, and nothing else.
- Line weight: 2.6/1.0 on the 48 grid (spots at 40dp) and 3.4/1.1 at 160dp. Thin detail is 1.7/0.7 and 2.2/0.8.
- **Thresholds only. There are 6 pieces:**

| Piece | File | Where |
|---|---|---|
| Onboarding categories (6 spots) | `onboarding-categories/{study,work,home,fitness,travel,routines}.svg` and the sheet | onb-q1 chips at 40dp. Each has one contour, one interior mark and one blue fill: bookmark, screen, fruit, plates, tag, mug. No seams, no steam. |
| Empty list | `empty-list.svg` | A sheet with one open row and the blue pen's nib poised above it. |
| All done | `all-done.svg` | Two ticked rows; the nib draws the last 60° tick in blue. No corner badge. |
| Out of credits | `out-of-credits.svg` | A squat inkwell (one contour, closed neck) with a low meniscus, and a dry pen with a blue nib resting against it. No refill promise, no crown, no sparkle. |
| Export to home screen | `export-to-home-screen.svg` (160×96) | A launcher grid, a press ripple on an empty cell, and a widget tile lifting out. |
| First reminder set | `first-reminder-set.svg` (160×96) | A still clock with ink hands at 9:00 and a small blue tick on its rim, in the pen-lift. No ringing marks. |

Lessons from drawing these:
- A lone blue disc at 40dp reads as a notification badge.
- An open neck sitting on a body reads as a handbag.
- A three-layer coin stack reads as a database.
- Seven equal tall ticks read as a barcode, so the ticks are kept short.

## 5. QA checklist (run before shipping any new glyph)

1. Draw on the grid. Check at 8× (`node qa.js`): stroke 1.75 or 1.5, round terminals, radius 2.5 or 2, only allowed angles, nothing outside the live area.
2. Check 1× next to a 14sp label (24) or a 12sp label (16) in ink, and tinted white on #1565C0.
3. Silhouette at 16dp (`qa/qa-sil16.png`): different from every other glyph in its family neighbourhood.
4. Ask "what else is this?": a face (holes plus a slot), a padlock (narrow handle on a box), the letter C (gap on a pill), a spinner (radial ticks), a person (stacked round top), Material copy (back-L card).
5. The open loop only on the 8 brand glyphs, and only at 20dp or larger.
6. Fill only for a state; dot radii only from the tokens.
7. Data: every part maps to a resource drawable or a Box. No colour-only meaning.

## 6. Prototype swap (done)

`graphics/final/patch-prototype.js` patches from the backup `prototype.src.r3-graphics.html`:
- It replaced 40 sprite symbols with the final 24 masters.
- It added 23 `-16` symbols and re-pointed the 31 `s16` usages to them.
- The op-log `.spin` arc is now three dots (voice-live).
- `svg.i` stroke changed from 2 to 1.75.
- It wrote the 6 `onb_cat_*.svg` and `export_manual.svg`. The R3 files are kept in `assets/vector/_r3/`.
- `node tools/build.cjs` re-rendered `frames/*` and `overview.png` with no clipped text.

System and launcher glyphs (status bar, dock apps, cloud-off) were left as they were.

**Open items:**
- DESIGN_SPEC §2 still lists Material Symbols. It should now point to `GistiIcons`.
- The "All clear" state in the `states` frame uses a success-green disc, but this kit's all-done mark is primary plus ink. The token decision is in DESIGN_SPEC §2, and I did not change it.
- The pen illustrations are hand-tuned at 40dp; check them on a real device at xxhdpi.

## Changelog g1 → g2 (g2-directive.md)

- **AI:** a 60° tick + pen-lift + a filled nib-spark diamond, inset to 4–20. The four-point sparkle is retired everywhere, including the credits chip in voice-live.
- **Credits:** one thick coin seen edge-on with the nib spark on its face. A three-layer stack was tried and read as a database.
- **Ring:** faint track, arcs from 12 o'clock, points centred; 100 % = solid closed ring + ink tick; N > 8 → compact bar (the Groceries 6/9 widget now uses the bar); Android set regenerated for N 3–8 (39 files).
- **Week rail:** no connector; filled vs hollow nodes; today = bold label + 2dp underline; no halo.
- **History:** solid dot vs hairline ring; no tints, the future is blank.
- **Icons:**
  - week = seven short ticks, shortened after a barcode read;
  - recurring radius 2.5;
  - sync arrowheads on opposite diagonals;
  - groceries is a tapered basket with a low handle;
  - pdf = solid fold + one bar;
  - attachment has a wider channel and a shorter return;
  - link is horizontal with separated lobes, so it is never the same 45° blob as the clip;
  - overview stands on a baseline;
  - add-to-home-screen = a phone with a 2×2 grid and a tile arriving. The cells are small squares, because two dots in the top row read as eyes;
  - inbox = an open-loop tray plus a dropping dot (no stock arrow);
  - settings knobs are hollow r 2.75 rings;
  - fitness has a 16dp master without the outer strokes;
  - checklist's third bullet is a ring;
  - all-done and item-check are r 8.5;
  - projects is 1dp taller;
  - home16 and book16 are inset by 0.5;
  - dot tokens are unified.
- **Illustrations:** all six redrawn per the directive (see §4).

## Changelog g2 → g3 (final narrow pass; it overrides §2–§4 where they differ)

**Icons**
- **all-done:** two stacked ticks from the checklist family, the second one shorter, with no circle. item-check keeps the filled circle, which carries the state.
- **week:** seven evenly spaced points (r 1) on one baseline. At 16dp they are 4 + 3 points over a baseline. Vertical strokes are left to waveform.
- **calendar16:** gains a row of three date dots, so it never equals today16.
- **pdf:** an inset fold stroke and two lines of different lengths. There is no filled dog-ear and no single bar.
- **ai:** a pen nib with its pen-lift and the short ledger stroke it just wrote. The diamond spark is retired.
- **credits:** a coin with the same nib stamped in it, solid.
- **premium:** a ledger tab with a 45° notch and one ink accent, replacing the crown.
- **widget-gallery:** three rectangles: one wide, one square, one tall.
- **add-to-home-screen:** a phone with one wide tile and the incoming arrow.
- **Ink density:** the mic has a narrower head and a stem only; voice-call has a shorter handset and one wave.
- **Dots:** every dot is at least 1.75 in diameter. Icons use r 1 and r 1.25 at 24dp, r 0.9 at 16dp. The ring's remaining dots are r 2.5 and the history ring is r 3.

**Data kit**
- **Ring:** the centre count is larger, at 32.
- **Week rail:** the labels are Mo–Su, in the same 34dp columns as the history. Zero shows as a dash ("–"), both for the count and the node. Today is underlined.
- **Due-soon:** the marker is a small amber bell (the reminder glyph at 16dp), and the next node after it is a point.

**Illustrations**
- **all-done:** a finished list with the blue pen lying flat beside it.
- **out-of-credits:** the credits coin drawn in pen line with a blue "0".
- **add-from-home-screen:** the widget card is seated in the phone's grid.
- **Daily routines:** a short repeating checklist beside a smaller blue cup.
- **Fitness:** a dumbbell with ink plates and one blue grip. A round kettlebell read as a padlock.
- **Blue and nibs:** every category spot has exactly one blue patch, and accents have rounded corners and round caps. There are two nib widths only per artboard: broad and fine (2.6/1.0 and 1.7/0.7 on the 48 grid, 3.4/1.1 and 2.2/0.8 at 160). Custom overrides are removed.

**QA:** `qa/qa-pairs.png` adds week/waveform, item-check/all-done/checklist and ai/credits/premium.
