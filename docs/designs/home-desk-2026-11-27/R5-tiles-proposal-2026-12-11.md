# R5 — desk tiles (design-expert, 2026-12-11) — owner-approved, variant A

This is a delta to `DESIGN_SPEC.md` § R4. It covers tiles only. The header, ground, switch, bottom chrome, grid and packing (§1) do not change.

**The owner picked variant A (white tiles) as is on 2026-12-11** («давай а»). Variant B (tile tint plus a new token) is rejected. A keeps two deliberate trade-offs:
- the list chip drops out of a Today row when it does not fit whole;
- progress fills take the list's accent instead of always green.

## R4 audit (from the R4 frames)

**P1 — header grammar is inconsistent.** Today, Reminder and Progress Square have the icon plate. Checklist, Projects, Progress Small, Week and narrow Today Square do not: `plateAccent()` returns null for three kinds in `DeskTiles.kt`.

**P1 — truncation at 375 · fs 1.3.**
- Square rows: "Submit la…".
- Projects meta.
- Reminder Wide: both the title and the note.

**P1 — empty bands over 24dp.**
- Today Large with one task at fs 1.3: about 140dp.
- Progress and Projects when a stored Small renders as Wide: content is centred vertically.
- Empty Reminder at fs 2.0.
- Empty Week Large: the 56dp disc.
- Checklist Square.

**P1 — left hit zone below 48dp.** In a narrow Square, 30% of the width (the 30/70 split, source: `.claude/rules/ui-card-patterns.md`) is about 40dp (approximately).

**P2.**
- Week dots are all blue; R4.4 asks for list colours.
- Projects squares at 10dp are weak.
- The Today 40×4 bar barely reads.
- Peach text on peach tint is about 4.25:1.

## Rules for every tile

1. **Icon plate on every tile,** except Quick capture (its buttons carry the colour) and Week (the strip is the header).
   - Today: Blue.
   - Reminder: Peach.
   - Checklist and Progress: the list accent, `accentFor(key)`.
   - Projects: Amber, folder icon.
   - The plate is the first thing to drop when space runs out (`DeskQuietHeader` already does this).
2. **Content is top-aligned, never centred vertically.** The Week strip is the only exception. Spare height fills with a ladder of real rows, in this order:
   1. pending rows;
   2. rows done today (struck through);
   3. one "Tomorrow" row;
   4. "+ Add for today".
3. **Row height grows with the grid row:** `max(48dp, R×6/11)`, which gives 48, 57 and 65dp for R = 88, 104 and 120.
4. **Rows in a narrow tile** (Square, or any tile at fs > 1.3):
   - the title wraps to 2 lines before it ellipsizes;
   - the meta line goes under the title;
   - the list name and "· N left" drop out whole, never truncated;
   - the overflow row may preview the next task only if it fits whole.
5. **Yield order:**
   1. plate;
   2. status chip;
   3. ladder fillers;
   4. note;
   5. next-task hint;
   6. rows, down to one;
   7. as a last resort, one line with an ellipsis.

## Per widget

**Today.**
- Owner decision, 2026-12-11. When the "+ Add for today" row does not fit, Large shows the round header "+", the same as Wide. Adding for today is always reachable. Before, a full Large tile had no visible add at all; only a phantom node in the semantics tree remained.
- Square at fs > 1.15: the counter moves into the overflow row ("2/9 · 5 more").
- Large at fs > 1.3: two-line rows (time · list).
- All done / free day: a 40dp green disc with the text on one line.

**Reminder.**
- Wide: a 2-line title drops the note.
- Square: the note takes the spare height and yields first.
- Empty: an "+ Add" action slot, right on Wide and at the bottom on Square.

**Checklist / Progress.**
- Plate in the list colour.
- Narrow Square: 2 rows and "2/9 · +5". The fill-name footer yields before the rows.
- All done: a "New round" slot.

**Projects.**
- Small: header, project name, "7 open · 2 more".
- Wide from Small: compact rows and "+ N more".
- Narrow Square: the name in 2 lines above "7 open".
- Large: a 4dp progress bar in the project colour under each project.
- Empty: "+ New".

**Week.**
- Dots in list colours, at most 3 per day.
- The Large agenda rows carry list chips.
- Empty: one meta line and "+ Add a task", no disc.
- Day labels and numerals scale at most ×1.3; if a day name does not fit its column, use 1–2 letters.

**Quick capture.**
- Square is always a 2+1 grid: Photo | PDF on top, Link full width.
- Wide at fs > 1.3: 56dp buttons with the icon above the label.

## Action slot (new, custom on tokens)

- Modelled on the Reminder Done button: `AppDeskShapes.Control`, accent tint, accent text.
- Shown only in empty and all-done states. It never appears on task rows, because of the 30/70 rule.
- `contentDescription` names the object: "Add reminder", "Start a new round of Groceries".

## New strings (EN/RU, literal apostrophes)

| EN | RU |
|---|---|
| Add | Добавить |
| New round | Новый круг |
| New | Новый |
| Add a task | Добавить задачу |
| Add for today | Добавить на сегодня |
| Tomorrow | Завтра |
| N more | ещё N |

## Accessibility

- Left hit zone is `max(30%, 48dp)`.
- Plates are decorative.
- Week reads one phrase per day: "Fri 28, 2 tasks".

## Known gaps in the preview

- fs 2.0: Today Large in A still leaves an empty band; the ladder did not fill it.
- 375 · fs 1.3: a lone Next reminder Square leaves a hole beside it. That is packing, outside this scope.

**P2s left:**
- Projects Wide at 360 · fs 2.0.
- A 40dp band in Quick capture Square at fs 1.3.
- Today Large with long RU titles at fs 1.3 (single-line rows).
- Reminder Square RU title ellipsis.

## Handoff → `@compose-expert`

Files:
- `DeskTiles.kt`;
- `DeskTileParts.kt`;
- `DeskTileTokens.kt`, for B only.

Order:
1. `plateAccent()` for every kind.
2. Row height by R.
3. `FitColumn` ladder and yield order.
4. Wrap rules.
5. Action slot and empty states.
6. Projects Large bars.
7. Week dot colours and the scale cap.
8. Quick capture 2+1.

Traps:
1. Fit by measurement (`SubcomposeLayout` / `onTextLayout`), not by fontScale thresholds.
2. The action slot is the only extra hit zone, and only in the empty and all-done states.
3. A stored Small renders as Wide at fs > 1.15, so the ladder must use the rendered size.

Screenshot matrix:
- widths 360, 375 and 412;
- fontScale 1.0, 1.3, 1.5 and 2.0;
- light theme only;
- data: empty, all done, overdue, long RU titles, 9+ tasks, a stored Small at fs > 1.15, a lone Square at fs > 1.3.
