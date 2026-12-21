# DESIGN_SPEC — Gisti Home Desk, round R3 (final polish)

- **Platform:** Android (Compose Multiplatform 1.12, Material 3) plus Glance 1.2 home-screen widgets. Light theme only.
- **Method:** native. This round evolves the Claude mockup the owner picked; the layout, widget set, voice sheet and onboarding cards stay recognisable.
- **Rounds:** R2 applied `r2-directive.md`; R3 applies `r3-directive.md` (polish only).
- **Surfaces covered:**
  - `DeskScreen`, called **Home** in the UI;
  - the widget catalog and the AI widget shell;
  - voice live-edit;
  - the gallery;
  - export plus Glance;
  - onboarding: Q1 categories → Q2 "one thing to do" → Home.
- **Files:**
  - `prototype.html`, built from `prototype.src.html` with `tools/build.cjs` (не проверено — gitignored design folder `docs/designs/home-desk-2026-11-27/` of the main checkout);
  - 15 frames in `frames/<id>.png` at 2×;
  - `overview.png`, a contact sheet of the key frames at 1×;
  - fonts are Segoe UI, which is wider than Roboto, so every fit is conservative.
- **Naming:** **"Home"** is the in-app surface; **"home screen"** is only the Android launcher.
- **Persona data, repeated in every frame:**
  - **Priya.** Thu Nov 27, 10:05 AM, 80 credits.
    - Today: 7 items, 3 done, 4 left. Header "4 things left today".
    - Today shows Submit lab report (Biology, 2:00 PM, flag), Pick up dry cleaning (Errands, 6:00 PM) and "2 more today". The two hidden items are Call the dentist and Unit 6 flashcards.
    - Next reminder: Call the dentist, 10:30 AM, in 25 min, Monthly, "Ask about the crown".
    - Groceries 6/9, "Shopping Saturday".
    - Projects: 3 (Apartment move, 7 open).
    - Study: Biology 8/11 · Calculus 5/11 · Spanish 9/10. Next up: Unit 6 flashcards (8:00 PM), Problem set 7 (Fri).
    - Gym · Push / Pull: Mon, Wed, Fri at 7:00 AM.
    - An AI build uses 20 credits, so 80 → 60.
  - **Maya.** New user, 7:12 PM.
    - Q1 picks: Study & exams + Home & groceries.
    - Own item: "Return library books", reminder tomorrow at 9:00 AM.
    - Starter lists from her picks: Groceries 0/8 and Exam prep 0/6 (Make a study schedule +5).

## R6 — colour tiles (owner-approved 2026-12-21) — OVERRIDES R5, R4, §1.1–1.2 and §3 where they conflict

Full spec: `R6-colour-tiles-proposal-2026-12-21.md` in this folder: tile rule, palette, sizes, states, Glance notes.
- One saturated ground fills the tile. White tiles, icon plates and tile borders are gone.
- Quiet label → one large phrase → one object that carries data → one cream sheet → one main action.
- Row unit 100 / 116 / 132dp instead of 88 / 104 / 120.
- The desk title is the date.
- Launcher widgets use the same fixed colours.

**As built (2026-12-21), where it differs from the canvas:**
- Today Wide has a round "+" beside the arc: one row has no foot for the add.
- The nearest open task wears the sun's colour on the arc. Its row circle takes the same colour on the blue field only; on paper the contrast is under 3:1.
- Progress Square has a "Next" row with a circle that ticks the item in place.
- "New round" is the last row of a finished Checklist, and stands above the abacus in Progress, so it never lands under the finger that ticked the last item.
- A Week day with more than four tasks shows "+N" above its bricks.
- Times keep the leading zero ("07:00").
- "N left" counts every open task of the day; "N more" skips the one on the reminder tile (FEATURE_SPEC §4.2).
- Past 1.15 font scale a lone Square takes the whole row.
- The widget gallery stays a sheet, and its board samples are hidden until a catalogue exists.

**Launcher widgets, where they differ from the tiles in the app:**
- Times are absolute. "In 25 min" would go stale between updates.
- Overdue rows lead Today, with a red ring and a date.
- There is no "+" that adds an item: a widget has no text field. A tap on the ground opens the screen.
- A done item cannot be un-ticked from the launcher.
- Colours are fixed and ignore the wallpaper.
- A one-row strip has no room for the word "Missed" or for a long title. A missed time sits on the red plaque instead; TalkBack still says "Missed".
- Text follows the language chosen in the app, not the phone's language. The launcher's own widget list and the loading frame stay in the phone's language.
- Next reminder picks from the same candidates as the desk tile (a missed one leads). The desk skips a task its Today tile already shows; the widget does not, because it can stand on a launcher page without Today.
- A tick is saved in place and does not open the app.

## R5 — tile fit and header grammar (owner-approved 2026-12-11, variant A) — OVERRIDES R4 and §3 where they conflict

Full spec: `R5-tiles-proposal-2026-12-11.md` in this folder. It changes tiles only; the palette and white tiles of R4 stay.
- Every tile has the icon plate, except Quick capture and Week.
- Content is top-aligned.
- Spare height fills with a ladder of real rows.
- Row height grows with the grid row.
- Titles wrap to 2 lines before they ellipsize.
- When space runs out, elements give way in one fixed order.
- An action slot appears in empty and all-done states.
- Week dots take list colours.
- Projects Large gets bars.

## R4 — colour and readability refresh (owner-approved 2026-12-07) — OVERRIDES §2 and §3 where they conflict

**Why.** The owner reviewed milestone B on the device: "everything blends into one mass and is unreadable", and the desk lost the life of the Claude mockup. Root cause: the R2/R3 pass "remove the AI feel" stripped all colour together with the glows. §2 made every icon `onSurfaceVariant`, every selection and progress fill blue, and allowed no tinted plates or coloured chips. The goal of R4 is not "one colour per widget". It refreshes the whole desk with coloured accents **inside** the tiles and fixes the hierarchy.

**Reference.** A Claude Design canvas titled "Gisti Home Deck — виджеты" holds two artboards. "Main" is the whole desk on a 390dp phone. "Sizes" shows the Small, Square and Wide sizes, the AI summary and the launcher widgets. The canvas is private, and its link lives in project memory. The owner approved it on 2026-12-07 with "да так лучше".

**Still banned:** glows, sparkles on tiles, rainbow and wash gradients, shadows on tiles.

### R4.1 Surfaces and separation
| Role | Light value | Replaces |
|---|---|---|
| Page ground | `#F1ECE4`, warmer and darker than the old ground, so tiles separate | `AppSurface.ground()` value |
| Tile | `#FFFFFF` + 1dp border `#DDD6CA` | `outlineVariant` border, too faint |
| Tile radius | Today 24, other tiles 20 | 28 / 16 |
| Dividers inside a tile | `#EFEAE2` | — |
| Bottom chrome | `#E4DED3`; the ask field is white with a `#D2CBBE` border | — |

### R4.2 Accent palette — reuse the design system's avatar tint/ink pairs, no new brand colours
| Accent | Ink (icon, fill) | Text on white (AA) | Used for |
|---|---|---|---|
| Blue | `#1565C0` (`primary`) | `#1565C0` | Today, primary action, today in Week, the selected segment |
| Peach | `#E8833A` | `#B4561A` | Next reminder, the "Errands" chip, the priority flag |
| Green | `#2E9E5B` (`success`) | `#1F7A45` | checklist progress, done tick, Link capture |
| Lilac | `#7E5BD0` | `#6B46C1` | habit / recurring widget, the "Study" chip |
| Pink | `#D24B7E` | `#B83268` | the "Home" chip, PDF capture, a checklist accent |
| Amber | `#D9A21E` | `#8A6100` | Voice capture, the "due today" badge |

- **Tint = ink mixed with white at 16%** (`mix(ink, white, 0.16)`). It is used for icon plates, chip backgrounds, ring tracks, capture buttons and the tonal Done. One token for the share, not a dozen hard-coded pastels; the canvas's "Цветность" slider is this share.
- **Overdue:** the checkbox ring and the meta line use `error` (`#B3261E` text, `#C0392B` ring).
- Colour is never the only signal: every chip carries text, and every ring carries a number.

### R4.3 Tile anatomy (replaces the §3 "quiet tile")
- **Header:** a 32dp **icon plate** (radius 10, accent tint, accent-ink icon 18) · title **15sp SemiBold** (Today: 36dp plate, **18sp Bold**) · spacer · **one** status element in accent text or as a chip.
- **Hero value:** one per tile, big and Bold. Reminder time 34sp; ring centre 22sp; Wide reminder time 26sp.
- **Rows:** title 16sp Medium; meta 13sp `#5A5560`; time 14sp SemiBold, tabular, right-aligned. List chips are 12sp SemiBold pills with tint background and accent text.
- **Progress:** a ring (96dp in Square, 64dp in the AI summary, stroke 10/7, round caps, tint track) or a bar (6–8dp, tint track) in the widget's accent. Never grey.
- **Fill rule from §3 stays:** no empty band > 24dp.

### R4.4 Per-widget accents
- **Today:** blue. Overdue row first, list chips in their accents, struck-through done row with a green filled tick, and a blue "+ Add for today".
- **Next reminder:** peach. A solid peach chip "in 25 min" (white text), big time, the repeat line, and a tonal peach Done.
- **Progress:** green ring "6/9" + "67%".
- **Habit / recurring:** lilac. Day circles: done = filled lilac with a tick, today = lilac ring on tint, planned = tint, rest = dashed outline. A streak line, and "Next: Wed · 7:00".
- **Quick capture:** four tinted buttons, Photo blue · PDF pink · Link green · Voice amber.
- **Week ahead:** today is a blue disc; up to two dots per day in the accents of the lists that day.
- **Projects:** a coloured 10dp square per project + a 4dp bar in that colour.
- **Checklist:** the list's accent on the count and the ticked boxes.
- **AI summary (v1b):** a tinted plate + source line + an amber "2 due today" chip + one ring per source list in different accents.

### R4.5 Launcher (Glance)
- The tile is cream `#FBF8F3`, **not** the system lilac. It uses the same plates, chips, bars and big values as in the app.
- Material You dynamic colour does not repaint the accents.

### R4.6 What §2 rules this drops
- "Icons `onSurfaceVariant`" → icons are accent ink on a tint plate in tile headers. Elsewhere (nav, menus) they stay `onSurfaceVariant`.
- "Selection = blue … progress fills" → progress fills take the widget's accent.
- "Quiet tile header `labelMedium` onSurfaceVariant" → header 15sp SemiBold `onSurface`.
- "Tonal blue for reminder Done" → tonal **peach**.

## Changelog R3 → R3.1 (owner answers + accepted Codex R3 fixes)

| Item | Change | Frames |
|---|---|---|
| Owner: plate | Mic + call waveform stay as the shell has them | — |
| Owner: Glance colour | Dynamic colour from the wallpaper by default; warm B `ColorProviders` as the fallback. The export preview shows device-derived colours with the line "Colours follow your wallpaper, as on your home screen." | export, launcher |
| Owner: examples | **One Example tile per picked category, always below the user's own item** | desk-new |
| Owner: illustrations | **Vector.** Hand-authored SVGs in `assets/vector/` (`onb_cat_{study,work,home,fitness,travel,routines}.svg`, `export_manual.svg`): warm ink line `#24211C`, B fills (`#FFFDF9`, `#EFE9DF`, `#E4DCD0`), ≤ 1 blue accent, no text. Ship as **SVG → ImageVector via composeResources** (`composeResources/drawable/*.xml` vector drawables, or `.svg` converted at build). Raster A1/A4 are reference only | onb-q1, export-manual |
| QA-1 | desk-new: own item appears **once**, in the Tomorrow hero with its 9:00 AM reminder. Next reminder **collapses** when its only reminder is already in the hero; with another reminder it shows that one | desk-new |
| QA-2 | Op log: explicit outcome + explicit action text button — "Gym widget · building" + **Cancel**; "Reminder · in Gym" + **Undo**; "Study this week · now Wide" / "Was Large" + **Undo**. No bare ✕. Tile tag "③ Now Wide" | voice-live, no-credits |
| QA-3 | Credits: sheet chip "Uses 20 credits · 60 left after"; after Keep a toast "20 credits used · 60 left" | voice-live, ai-build |
| QA-4 | Exactly one sparkle per screen, only on the Build-with-AI entry or the credits chip. The tile-menu "Built with AI …" line and source lines are plain text | tile-menu |
| QA-5 | Edit mode: the Morning brief row carries a **"🔒 Fixed"** label; empty-slot copy "Drop a small widget here" (or "…wide…"), shown **only while dragging** (no hint slots in the resting edit frame) | desk-edit |
| QA-6 | Bottom content padding = plate height + 16dp; new frame `desk-active-end` shows the last card fully above the Ask Gisti dock. At scroll-top a card under the dock is ordinary scrolling | desk-active-end |

## Changelog R2 → R3 (numbers refer to `r3-directive.md`)

| # | Change | Frames |
|---|---|---|
| Arb-1 | Voice tile tags carry **number + outcome** ("① New", "③ Smaller"). They appear with a 1dp `aiStart` outline pulse and fade after 2 s. They are drawn as overlay children of the desk `Layout`, positioned from tile bounds and not clipped by the tile. The lasting mapping lives in the transcript and the op log | voice-live, no-credits |
| Arb-2 | Illustrations reduced to one language: **A2 dropped**; **A3 replaced** by a vector "done" state (48dp `success` disc with a white check + "All clear"). A1 is kept at 85% opacity on cards (checked at 1×) and A4 is kept. Raster appears only in onboarding Q1 and the export-manual sheet | onb-q2, states, onb-q1 |
| Arb-3 | "Glowing input bar" — verified: the plate has no glow (1dp `outline` ring, flat chrome). No change | — |
| Arb-4 | Plate mic + call waveform belong to the shell (`AskGistiBar`) — kept, owner question in §14 | — |
| 1 | desk-new: the Next-reminder tile shows the own reminder ("Tomorrow · Return library books · 9:00 AM" + "Change time"). Home shows exactly the Q1 promises (Groceries ← Home & groceries, Exam prep ← Study & exams) beside the own item. The Tomorrow hero has **one** add row. The snackbar sits in reserved bottom space and never covers tiles | desk-new |
| 2 | Q1: content raised (the kicker is gone); the abstract diagram is replaced by a **mini preview of the actual widgets** (named mini tiles, update per tap); copy "Pick up to three, or skip." | onb-q1 |
| 3 | Q2: CTA "Add and remind me"; chips Today / Tomorrow / **No reminder** + time chip; the preview uses the same mini-Home component and fills the band | onb-q2 |
| 4 | **One filled-blue button per screen.** Secondary actions are tonal (`primaryContainer`) or outlined: edit "Change by voice" and "Add widget" are tonal. **Selection = blue everywhere**: Week-ahead today disc and the AI-draft M/W/F discs are `primary` | all |
| 5 | Radius hierarchy is visible at 1×: Today → `AppShapeTokens.HeaderCard` 28dp (was 24); other tiles 16dp. desk-active rhythm broken up: Today shows pending rows first + "2 more today"; **the reminder leads row 2**; Groceries and Projects become compact **Small** summaries stacked beside it | desk-active, tile-menu |
| 6 | Reminder Done = a **40dp tonal button "✓ Done"** under the time block (it was a 48dp disc). On the launcher it is an outlined pill, never the heaviest element | desk-active, states, launcher |
| 7 | Voice: caption "Changes apply after each phrase"; **hold-to-talk only** (Done removed; Type kept); credits chip "Uses 20 credits · 60 left after"; reminder op "Reminder · in Gym"; out of credits "Gym widget needs 20 credits" / "You have 0" + **"Premium"** | voice-live, no-credits |
| 8 | Edit Home: also in the header overflow ⋮; the Morning brief collapses to **one locked row**; sections "Morning brief" / "Your widgets"; a 48dp ⋮ on every tile in edit mode (opens the anchored tile menu); the resize handle is **centred on the tile corner** (outer half in the page padding), its 48dp target clamped to the window | desk-edit, tile-menu (desk-edit-lower removed) |
| 9 | Gallery: free widgets first; the AI entry is a compact row at the end; one size vocabulary (silhouette + Small / Square / Wide / Large) shared with the resize menu; the selection drives the real preview; presets fully visible (2 cards + "See all"); button **"Add"** | gallery |
| 10 | AI build: one honest **Building** state (title + source chip in fixed positions, skeleton bars mirroring the final layout, "Reading Gym…") replaces the 3 staged steps; the draft CTA is **"Keep widget"** | ai-build |
| 11 | Launcher: a normal launcher — system clock/weather, app icons, dock, search — with **two** Gisti widgets (Today Large, Next reminder Square). Reminder widget: time, then "Monthly" on one line under it, title, note, outlined Done (no empty band). Warm fallback = static `ColorProviders` built from the B palette (§5.4) | launcher |
| 12 | font-150: scrolled to the end; the last card sits fully above the plate (bottom content padding = plate height + 16dp); nav labels may wrap; no clipping | font-150 |
| 13 | Groceries divider inset 16dp; duplicate "3 left" dropped (Groceries keeps "6/9"); op-log spinner and ✓ share one 24dp trailing slot; `animateBounds` (CMP 1.12) with no fallback; `AppProgressRing(completeColor)` is its own build step with a screenshot of the checklist-detail ring | desk-new, voice, §6, §13 |
| 14 | Copy: "Tell Gisti about this tile" → **"Change by voice"**; AI row → "Describe a widget using your lists."; first-run hint "Tick the circle when it's done."; sweep in §8 | all |

<details><summary>Changelog R1 → R2 (summary)</summary>

- **Assets:** A1–A4 integrated.
- **Header:** date + state.
- **AI pill:** removed from tiles; the AI mark moved to the menu/detail.
- **Copy:** no first-person; no credit talk in onboarding.
- **Tiles:** Today strong / others quiet; Study rings → bars.
- **Inputs:** Quick capture Photo/PDF/Link (one mic); Today meta = list name + 64dp time slot.
- **Onboarding:** Q2 merged own item + reminder; no assembly screen.
- **Voice:** op log with per-row undo; ops per completed clause; ghost of the old size.
- **AI build:** source stays visible.
- **Out of credits:** outcome first.
- **Export / launcher:** silhouettes; Glance dynamic colour, image checkboxes, themed icon.
- **Compose contracts:** shell `bottomChromeOverride`; anchored voice sheet; in-window menu; one handle; content-swap compact mode; 30/70 hit zones; corrected API names.

</details>

---

## 1. Layout grid

### 1.1 Cell maths (Compact, < 600dp)

- Page padding: 16dp.
- Gutter: `SpacingSm` 8dp.
- Columns: 4.
- Row unit R = **88dp** at fontScale ≤ 1.15.

| Window | col | Small 2×1 | Square 2×2 | Wide 4×1 | Large 4×2 |
|---|---|---|---|---|---|
| 360dp | 76 | 160×88 | 160×184 | 328×88 | 328×184 |
| 412dp | 89 | 186×88 | 186×184 | 380×88 | 380×184 |

- **Size names in the UI:** Small / Square / Wide / Large, always with a silhouette.
- **Medium / Expanded (≥ 600dp):** same 4 columns; content capped at 560dp and centred.

### 1.2 fontScale

| fontScale | R | Rules |
|---|---|---|
| ≤ 1.15 | 88 | — |
| ≤ 1.30 | 104 | Small → Wide (render-time; the stored size is kept) |
| > 1.30 | 120 | Small → Wide; orphan rule (a Square with no Square neighbour → Large); Today rows two-line at 76dp, 2 rows + "N more today"; big number capped at 1.3×; Quick-capture labels wrap inside the button and are never icon-only; the Study AI tile shows its list with a one-line "Biology 8/11 · Calculus 5/11 · Spanish 9/10" summary instead of bars; headline ≤ 2 lines; nav labels may wrap to 2 lines; **bottom content padding = plate height + 16dp** |

### 1.3 Packing (one pure function for hand, voice and onboarding)

- **Algorithm:** first-fit, row-major, in list order. A later tile may fill an earlier hole; an earlier tile never moves for it.
- **Brief:** positions 0–2.
- **Holes:**
  - a 2-wide hole no later tile fits → hint slot (edit mode, desk-new);
  - at fontScale > 1.3 → orphan rule instead.
- **Resizing:** freed space stays reserved for 2 s (the ghost), then the pack closes up — this is what makes a resize visible.
- **Tests:** deterministic, covered by `commonTest` with 2 widths × 2 fontScales.

### 1.4 Screen structure and header

```
Shell content slot
└─ Box (root: content, TileMenuOverlay, VoiceSheet)
   ├─ Column(verticalScroll)                       // ≤ 24 tiles, not Lazy
   │   ├─ DeskHeader  padding 16/0/4/12
   │   │   ├─ Row(height 48): date "Thu, Nov 27" (bodyMedium·Medium, onSurfaceVariant, weight 1)
   │   │   │                  DeskViewToggle (tonal segment 48) · Overflow ⋮ (48): Edit Home / Add widget / Home settings
   │   │   └─ State headline (headlineMedium, 1 line; 2 lines max at fontScale > 1.3)
   │   ├─ DeskGrid (custom Layout + overlay tags)
   │   └─ bottom padding: plate height + 16dp (+ snackbar height + 8 while a snackbar shows)
   ├─ TileMenuOverlay (anchored to a tile)
   └─ VoiceSheet (anchored, non-modal)
Bottom: shell plate; replaced via bottomChromeOverride (edit bar; hidden while voice is up)
```

**Headline rule** (undone items due today):

| Situation | Headline |
|---|---|
| Items left today | "%d things left today" / "1 thing left today" |
| All done | "All done today" |
| After 8 PM with nothing left today and ≥ 1 undone item tomorrow (owner decision 2026-11-29; was 6 PM) | Tomorrow's count, e.g. "1 thing tomorrow" |
| Nothing at all | "Nothing planned" |

The evening rule also switches the Today hero to **Tomorrow** (status "Today is clear").

---

## 2. Tokens

| Role | Token |
|---|---|
| Page | `AppSurface.ground()` |
| Tile | `AppSurface.card()` + 1dp `outlineVariant` |
| Recessed (tracks, in-tile buttons, skeleton, segment track) | `AppSurface.recessed()` |
| Sheets | `AppSurface.modal()` |
| Voice sheet, edit bar, plate | `AppSurface.bottomChrome()`; raised items `bottomChromeRaised()` |
| Ink / secondary | `onSurface` / `onSurfaceVariant` |
| **Filled blue (`primary`)** | **one** primary button per screen (+ the shell's tab pill and call disc, §14) |
| **Tonal blue (`primaryContainer`/`onPrimaryContainer`)** | secondary actions: reminder Done, "Change by voice", edit "Add widget" |
| **Selection = blue** | checked boxes, selected chips / silhouettes / segment, Week-ahead today, scheduled days, selected tile border + handle, progress fills |
| AI (`GistiColors.aiStart`) | build / draft border, voice badges ①②③ + tile tags, ghost, the one sparkle |
| Priority | `Flag` in `priorityIndicator` (Glance: `onSurfaceVariant`) |
| Overdue / missed / error | `error` |
| Done / completion | `GistiColors.success` (All-clear disc, All-done ring, op ✓) |

**Type:** headline `headlineMedium`; hero title `titleMedium`; quiet tile header `labelMedium` onSurfaceVariant; reminder title `titleMedium`; rows `bodyMedium`; meta `bodySmall`; status `labelMedium`; size labels `labelSmall`. The big number is `displaySmall` capped at 1.3, at most one per tile. All digits tabular.

**Shape:**

| Element | Radius |
|---|---|
| Today | `AppShapeTokens.HeaderCard` 28 |
| Other tiles | `AppShapes.medium` 16 |
| Compact voice tiles, in-tile buttons, menu | 12 |
| Buttons | `AppShapeTokens.Button` 14 |
| Sheets | `SheetTop` 28 |

**Spacing:** 4dp rhythm. Tile padding: 16 horizontal, 12 top, 12 bottom (4 when the tile ends in a 48dp row).

**Elevation:** none, no shadows. Lift = 2dp `primary` border + scale 1.02. Menu = 1dp `outline` border.

**Sparkle budget:** ≤ 1 per screen, never on a tile.

| Screen | The one sparkle |
|---|---|
| Gallery | AI row |
| Voice | credits chip |
| Tile menu | none (plain text, R3.1) |
| Desk, launcher, no-credits, onboarding | none |

**Icons:** the custom set `GistiIcons.*` (see `GRAPHICS_SPEC.md`: Ledger outline 1.75dp, own 16dp master, the open-loop signature on 8 brand glyphs), `onSurfaceVariant`, at three sizes: 16 (quiet header), 20 (hero header, buttons), 24 (tabs). It replaces Material Symbols across the desk.
- `EventAvailable` Today · `NotificationsNone` reminder · `Checklist` · `MenuBook` · `FolderOpen` · `Add`
- `PhotoCamera` / `Description` / `Link` · `CalendarToday` · `Flag` · `Repeat` · `OpenInFull` · `Lock` · `MoreVert`
- `Close` · `Keyboard` · `Check`

---

## 3. Widget catalog (standard, free)

**Anatomy.**
- **Quiet tile:**
  - header = icon 16 · title `labelMedium` onSurfaceVariant · spacer · **one** status element;
  - body `weight(1f)`;
  - optional footer action row (48dp, divider inset 16dp).
- **Hero (Today only):** icon 20 + `titleMedium` title, 28dp corners.
- **Fill rule:** no empty band > 24dp.

**Common states** (frame `states`): empty (copy + one action row); loading (skeleton, only after 150 ms); error ("Couldn't load" / "Your items are safe." / "Try again", `AppLogger.error`); overdue (status and meta in `error`).

### 3.1 Today — Large · Wide · Square
- **Header:** "Today" + "3 of 7 done" + 40×4 `AppLinearProgressIndicator(trackColor = AppSurface.recessed())`.
- **Rows** (pending first, by time; untimed last):
  - 48dp each: `AppRoundCheckbox`, title (1 line);
  - optional `Flag` 16;
  - list name (`bodySmall`, ellipsize, max 96dp);
  - 64dp right-aligned tabular time.
- **Overflow row:** "%d more today" with a chevron → Inbox list at Today.
- **Done items:** hidden in the tile (they appear in the count); the last one completed stays struck through for 1 h.
- **Hit zones (30/70):** left 30% = toggle (`Role.Checkbox`, `toggleableState`, optimistic); right 70% = `ItemDetailsSheet`. No long-press on rows.
- **De-dup:** an item appears on Home **once**. If Today/Tomorrow lists it, Next reminder shows the next *other* reminder or collapses; otherwise Next reminder shows it and Today omits it.
- **Evening:** §1.4.
- **Empty:** "All clear" + "7 of 7 done" with the vector done disc (48dp `success`, white `Check`), or "Free day" when nothing was due; footer "Add for today".
- **Desk-new hero:** own item row, one add row, the first-run hint "Tick the circle when it's done." (`bodySmall`, shown until the first tick).

### 3.2 Next reminder — Square · Small · Wide
- **Square:**
  - header: bell 16 + "In 25 min · Monthly" (`labelMedium` onSurface; "Tomorrow", "Missed · Daily" in `error`);
  - title `titleMedium` (2 lines max);
  - note `bodySmall` (1 line, ellipsized);
  - spacer;
  - big time "10:30" + "AM";
  - **Done** = 40dp tonal button (`primaryContainer`, `Check` 18 + "Done", 48dp target, "Mark <title> done"), left-aligned under the time, shown only when the reminder is due today.
- **Not due today:** footer row "Change time" instead of Done (desk-new).
- **Small:** bell · title · time.
- **Wide:** bell · title · note · time · Done.
- **Empty:** "Nothing coming up" / "Set one and it shows here." / "Add reminder".

### 3.3 Checklist — Square · Large
- Header name + "0/8".
- Unchecked rows.
- Footer row (divider inset 16): Example → "Example" · AppButtonText "Remove" (onSurfaceVariant); a fill → "Shopping Saturday".
- **All done:** 56dp `success` ring + check · "All 9 done" / fill name · "Start a new round".

### 3.4 Progress — Small · Square
- **Small (Groceries in desk-active):** header "Groceries" + "6/9" · "Shopping Saturday" · 4dp bar.
- **Square:** `AppProgressRing` 72dp with its own label ("6/9", `labelLarge` Bold, hidden ≥ 1.3) · fill name.

### 3.5 Week ahead — Wide · Large
- 7 columns; the today disc is `primary` with a white numeral; up to 3 dots.
- **Targets:** per-day only when `width / 7 ≥ 48dp` (412 and up). Otherwise the whole tile → Calendar, with custom a11y actions "Open Monday 24" … per day.

### 3.6 Quick capture — Wide · Square
- Quiet header "New checklist from" + 3 buttons: Photo · PDF · Link (40/48dp, recessed).
- No Voice: the only mic is in the plate.

### 3.7 Projects — Small · Square · Large
- **Small:** header "Projects" + count · top project name (`bodyMedium`) · "7 open · 2 more projects".
- **Square:** 3 rows.
- **Empty:** "No projects yet" / "Group lists that belong together." / "New project".

### 3.8 Morning brief (positions 0–2)
- **Composition:** hero = Today; small A = Next reminder (Square); small B = the next rule hit.
- **Recompose:** on the first open after 04:00 and on cold opens, never while visible.
- **Rule ladder (no duplicates):**
  1. next reminder within 24 h;
  2. carry-over;
  3. fill in progress;
  4. checklists from the onboarding picks (Example);
  5. the Next-reminder empty hint.
- **Editing:**
  - Brief tiles can be resized, not moved.
  - Packing fills the hole beside a Small brief tile with the next Small user tile (Projects in desk-active).
  - The brief can be switched off in Home settings.

### 3.9 Presets (gallery, free)
Cards name the widgets they add ("Exam prep — Checklist · Progress · Week ahead"). Two are fully visible; "See all" opens the list.

### 3.10 Hint slot
- Dashed `outline` @ 70%, 16dp: "Drop a small widget here" / "Drop a wide widget here".
- R3.1: shown **only while dragging** in edit mode (never at rest, never at fontScale > 1.3).

---

## 4. AI widget shell (v1b)

- **Container:** the quiet tile.
- **Provenance:** the source line ("From Biology · Calculus · Spanish"), or the source chip during the build/draft; **no AI chip on tiles**. The AI mark lives in the tile menu's first line (plain `bodySmall` text "Built with AI from your … lists", no sparkle — R3.1) and in the detail screen.

| State | Visual (title and source chip in the same positions in every state) |
|---|---|
| **Building** | 1.5dp `aiStart` border; title `titleMedium`; "From Gym" chip; **skeleton bars mirroring the final layout** (a 20dp day-row bar + 2 text-line bars); "⟳ Reading Gym…" (honest step text, no %) |
| **Draft** | Data; border stays `aiStart`; chip stays; footer "Discard" (onSurfaceVariant) · **"Keep widget"** (primary text) |
| Kept | Border → `outlineVariant`; chip → source line; snackbar "Gym · Push / Pull added" |
| **Couldn't build** | "Couldn't build this. 20 credits returned." + "Edit request" · "Retry" |
| **Source deleted** | "The Gym list is gone, so there is nothing to show." + "Remove" · "Choose list" |

**Credits:** charged at start; refunded on failure; **Discard always refunds**; Keep commits.

---

## 5. Screens

### 5.1 Home — `desk-active` (412), `desk-new` (360), `tile-menu`

- **desk-active:**
  - Today Large (2 pending + "2 more today");
  - row 2: **Next reminder Square** | Groceries Small over Projects Small;
  - Quick capture Wide;
  - Study Large (AI);
  - Week ahead Wide (below the fold).
- **desk-new** (lands straight from Q2):
  - hero "Tomorrow" (own item with `primaryContainer` row tint, fading via `tween(2000, AppMotion.EffectsEasing)`; "Add for tomorrow"; first-run hint);
  - the own item appears **once** (here); Next reminder **collapses** because its only reminder is already in the hero;
  - one Example tile per picked category **below** the own item: Groceries Square | Exam prep Square (0/6: Past papers, Flashcards), footer "Example · Remove";
  - Quick capture Wide;
  - snackbar "Added · reminder tomorrow 9:00 AM" + Undo in the **reserved bottom space** (the content padding grows while it shows).
- **desk-active-end:** the same desk scrolled to the end; bottom content padding = plate height + 16dp, so Week ahead clears the Ask Gisti dock.
- **Entry motion:** tiles stagger in at 80 ms steps, ≤ 600 ms.

| State | Behaviour |
|---|---|
| First frame | From the saved `desk_v1` placements |
| Loading (> 150 ms) | Skeleton per tile |
| Empty | `EmptyState` "Nothing on Home yet" / "Add a widget or start from a preset." + "Add widget" |
| Corrupt `desk_v1` | Default layout + "Home reset to default" + Undo |

- **Pin offer:** after the first tick in Today, "Put Today on your home screen?" + "Add". Once per install.
- **Header:** view toggle (list ⇄ Home, persisted; new installs default to Home) + overflow ⋮.
- **Long-press (`tile-menu`):**
  - The tile lifts; a menu **anchored to the tile's top-end corner** (flips below if there is no room). It is an in-window overlay: card, 1dp `outline`, 12dp corners, 48dp items. One `detectDragGesturesAfterLongPress` per tile; dragging > 8dp closes the menu and moves the tile.
  - Items: [AI: "Built with AI from …"] · Add to home screen · Resize (current size name) · Change by voice · Edit Home · — · Remove from Home.

### 5.2 Edit Home — `desk-edit`

- **Entry:** header overflow ⋮, the tile menu, or long-press + drag.
- **Top bar:** "Edit Home" / "Drag to move · drag the corner to resize" · filled **Done** (the screen's one primary).
- **Sections:**
  - "Morning brief" — one locked row (group, 56dp): `Lock` · "Today · Next reminder · Groceries" / "Rearranges each morning". Tap → Home settings.
  - "Your widgets".
- **Tiles in edit mode:**
  - each has a 48dp ⋮ (opens the anchored tile menu);
  - tap selects; the selected tile gets a 2dp `primary` border + scale 1.02;
  - **one resize handle centred on the bottom-end corner** (24dp `primary` disc, `OpenInFull` 14, 2dp `ground` ring); its outer half sits in the page padding; the 48dp target is clamped to the window and never covers content;
  - dragging snaps through legal sizes.
- **Hint slots + "Empty row · drop a wide widget here"** are visible.
- **Edit bar:**
  - tile selected → AppButtonSecondary "Remove" + **tonal** "Change by voice";
  - nothing selected → **tonal** "Add widget".

### 5.3 Gallery — `gallery`

`ModalBottomSheet` (`modal()`):
1. "Add a widget".
2. **Widgets first.** The chosen widget expands:
   - description;
   - **live preview at the selected size** (it updates on selection);
   - silhouettes (Large / Wide / Square / Small as supported);
   - filled **"Add"**.
3. Other widgets: collapsed rows with their size names.
4. Presets · free: 2 full cards + "See all".
5. **Build with AI**, a compact row at the end: sparkle · "Build with AI" / "Describe a widget using your lists." · "20 credits" (or "20 credits · you have 8") · chevron. Never disabled.

### 5.4 Export — `export`, `export-manual`, `launcher`

- **Sheet:**
  - "Add to home screen" / "<title> · on your phone's home screen";
  - a RemoteViews preview at launcher scale on a wallpaper well, in system colours;
  - no size choice (owner, 2026-12-21): a pin request carries no size, the launcher places the widget at its provider's size, which is the kind's default. The preview is drawn at that size, with "Hold it on your home screen to resize" under it;
  - filled "Add to home screen";
  - "Free · updates when your lists change".
- **Projection note:** none if identical; one neutral `Info` line if simplified; "Tabs switch with a tap"; "Shows as an Open in Gisti tile for now".
- **Pin flow:** `requestPinAppWidget(..., EXTRA_APPWIDGET_PREVIEW)`. The success callback → "On your home screen".
- **Unsupported launcher → `export-manual`:** A4 160×96 · "Add it from your home screen" · "This phone's launcher can't add widgets from an app." · 3 numbered steps · "Got it".
- **Launcher picker door:** configure activity.

**Glance (`launcher`):**
- **Colour:**
  - Default `GlanceTheme(colors = DynamicColors / ColorProviders(dynamic))` on API 31+.
  - **Warm fallback** (< 31, or "Match wallpaper" off) = **static `ColorProviders`** from the B palette: background `#FFFDF9`, onBackground `#24211C`, secondary text `#5B554C`, primary `#1565C0`, primaryContainer `#E3F2FD`, track `#EFE9DF`, outline `#7A7266`. Defined once in `GistiGlanceColors.kt` and mirrored from `Color.kt` by a unit test, never hand-picked per widget.
- **Shape:** system radius (shape drawable below 31). No hairlines.
- **Checkboxes:** two-state image + `actionRunCallback`.
- **Priority:** `Flag`.
- **Today Large:** row count from `LocalSize` (≥ 180dp → 2 rows + "N more today"; 110–179 → 2 rows); all rows 48dp, the same height as in other list widgets.
- **Next reminder:** "10:30 AM" (big) → "↻ Monthly" (one line) → title → note → **outlined "✓ Done" pill** (`CircleIconButton` fallback below Glance 1.1). Not a filled disc.
- **Data:** rings → bars; no sparkle; proportional digits.
- **App icon:** themed, from the real `ic_launcher_monochrome`.
- **Breakpoints (dp):** Small ≥ 110×40 · Square ≥ 110×110 · Wide ≥ 250×40 · Large ≥ 250×110.
- **Frame:** Gisti widgets sit beside system content (clock/weather, icons, dock, search) — two widgets, not a second dashboard.

### 5.5 Voice live edit — `voice-live`

- **Host:** non-modal anchored sheet (`bottomChrome`, no scrim). The plate is hidden via `bottomChromeOverride`.
- **Header:** "Home" + "Changes apply after each phrase".
- **Compact desk** (content swap):
  - row unit 32; 1-row tiles 32, 2-row tiles 72;
  - 12dp corners;
  - icon 18 · title · one value if it fits;
  - non-interactive while listening.
- **Tile feedback:** a changed tile gets a 1dp `aiStart` outline pulse + **tag "① New" / "③ Smaller"** (card, 1dp `aiStart`, 16dp badge + `labelSmall`), drawn as an overlay of the desk Layout. Both fade after 2 s. A resize also leaves a dashed `aiStart` ghost of the freed space for 2 s.
- **Sheet:**
  - "Listening" + level meter;
  - credits chip "Uses 20 credits · 60 left after" (only with a build in the utterance; the screen's one sparkle);
  - transcript: parsed clause = 2dp `aiStart` underline + badge; heard tail = dotted underline; ops apply **per completed phrase**.
- **Op log** (source of truth, `liveRegion` polite). Each 56dp row:
  - badge;
  - title (`titleSmall`) / detail (`bodySmall`): "Gym widget / Reading Gym…", "Reminder · in Gym / Mon, Wed, Fri · 7:00 AM", "Study this week / Smaller";
  - **one 24dp status slot** (spinner → ✓ `success`);
  - an explicit text button (R3.1): **Cancel** for an in-flight build (refunds), **Undo** for a landed op; outcomes read "Gym widget · building", "Study this week · now Wide" / "Was Large".
- **Controls:** Type (48, raised) · mic 56 `primary`, **hold to talk**, "Release to finish". No Done button.
- **Release:** un-compact (`animateBounds`); snackbar "3 changes · Undo all".
- **States:** mic denied; offline ("Voice needs internet. You can still type moves."); ambiguous ("Which list?" + chips); failure (row "Couldn't build this. 20 credits returned." + Retry).

### 5.6 No credits — `no-credits`

- **Order:**
  1. The free op leads: ① "Study this week / Made smaller" ✓ ✕.
  2. The paid clause: muted ② + solid onSurfaceVariant underline.
  3. Row "Gym widget needs 20 credits" / "You have 0" + AppButtonText **"Premium"** → paywall.
  4. "Moving, resizing and removing are always free."
- **Implementation:** `OutOfCreditsBanner(style = Inline)` — the same state and paywall source as chat, one row. No chip, no banner card. The 402 costs 0.
- **Copy rules:** say "Premium", never "Pro", in this row. Numbers come from `CreditsConfigProvider`.

### 5.7 Onboarding — Showcase (existing) → Q1 → Q2 → Home

**Q1 (`onb-q1`):**
- back · 2-step progress · Skip;
- "What do you want to keep on top of?" / "Pick up to three, or skip.";
- 2×3 cards (72dp, A1 40dp at 85% opacity, check);
- "Your Home will start with" + **mini Home**: named mini tiles (Today, Next reminder, one tile per pick), 28dp rows, 4dp gaps, updating per tap (`spatialDefault`);
- "Continue" (0 picks → default Home).

**Q2 (`onb-q2`):**
- "One thing to do" / "It goes on Home. A reminder is optional.";
- `AppTextField` "Task";
- verb chips "Call…", "Buy…", "Pay…", "Book…" (insert the verb, keep the cursor);
- "Remind me": `FilterChip`s Today / Tomorrow (default after 8 PM — owner decision 2026-11-29, one evening constant with the desk) / No reminder, then the time chip "9:00 AM ▾" (shown only when a day is chosen);
- the notification explainer appears only after a time is set;
- "On Home" mini Home with the item in the hero;
- filled **"Add and remind me"** (it reads "Add" when No reminder is picked).
- **Validation:** empty → "Type one thing, or tap Skip."
- **Skip:** creates nothing.
- **After Add:** `POST_NOTIFICATIONS` (API 33+) → Home (`desk-new`).

---

## 6. Motion (`AppMotion`; reduced motion: spatial snaps, effects 120 ms, no infinite transitions)

| Moment | Spec |
|---|---|
| Tile press | scale 0.98 `spatialFast` |
| Long-press lift + menu | scale 1.02 `spatialFast`; menu `effectsDefault` |
| Drag repack | `spatialDefault` after 120 ms on a stable target |
| Resize | `spatialDefaultTween()`; ghost holds 2 s, then the pack closes (`spatialDefault`) |
| Compact voice mode | content swap; placement via **`Modifier.animateBounds` in a `LookaheadScope` (CMP 1.12)** — no fallback, no animated row height |
| Voice tag + outline pulse | in `effectsDefault`, hold 2000 ms, out `effectsSlow` |
| Building → Draft | skeleton shimmer `effectsSlow`; data crossfade `effectsDefault` |
| Landing after Q2 | per tile 80 ms stagger, scale 0.96 → 1 `spatialDefault` + alpha; ≤ 600 ms |
| Own-item row tint | `tween(2000, easing = AppMotion.EffectsEasing)` |
| Mini Home (Q1/Q2) | tile add/remove `spatialDefault` |

---

## 7. Accessibility

- **Targets ≥ 48dp:**
  - rows (30/70); Done (40 visual / 48 target);
  - segment; overflow ⋮; tile ⋮ in edit mode;
  - capture buttons; silhouettes;
  - resize handle (48 target, clamped to the window);
  - op ✕; the Type and mic buttons;
  - Week ahead per §3.5.
- **Tile custom actions (WCAG 2.5.7):** Move up / Move down / Move to end · Resize to (legal sizes) · Remove from Home · Add to home screen · Change by voice. Brief tiles: Resize + "Turn off morning brief".
- **Labels:**
  - toggle = "View" radio group;
  - Done = "Mark <title> done";
  - rows = `Role.Checkbox` + state;
  - AI tiles: "<title>, built with AI from <sources>";
  - badges and tags "Change 3: Study this week made smaller"; muted "Change 2 not done: needs 20 credits, you have 0";
  - ✕ "Undo change N" / "Cancel change N".
- **Live regions (polite):** op log, build step, snackbars, the Q1 limit helper.
- **Not by colour alone:** words carry overdue / AI / done; numbers carry change identity.
- **Order:** the shell's Ask pill first, then header → brief → your widgets → hints.
- **Contrast:** `onSurfaceVariant` ≥ 5.78:1 on page/card; `primary` 5.02:1 on page; `onPrimaryContainer` on `primaryContainer` ≥ 15:1; badge white on `aiStart` 4.67:1.

---

## 8. Copy (EN; keys in `core/designsystem` `strings.xml`; literal apostrophes)

Changed or added in R3 (everything else as in R2):

| Key | Text |
|---|---|
| desk_menu_voice / desk_edit_voice | Change by voice |
| desk_overflow_edit / _add / _settings | Edit Home · Add widget · Home settings |
| desk_today_more | %1$d more today |
| desk_today_first_hint | Tick the circle when it's done. |
| desk_reminder_status | %1$s · %2$s (e.g. "In 25 min · Monthly") |
| desk_reminder_done / _change_time | Done · Change time |
| desk_projects_small_sub | %1$d open · %2$d more projects |
| desk_edit_brief_row / _brief_sub | %1$s (widget names joined by " · ") · Rearranges each morning |
| desk_edit_hint_small | Small fits here |
| desk_gallery_add | Add |
| desk_gallery_ai_body | Describe a widget using your lists. |
| desk_gallery_presets_all | See all |
| desk_ai_keep | Keep widget |
| desk_voice_caption | Changes apply after each phrase |
| desk_voice_credits | Uses %1$d · %2$d left |
| desk_voice_reminder_in | Reminder · in %1$s |
| desk_voice_needs / _have / _premium | %1$s needs %2$d credits · You have %1$d · Premium |
| desk_voice_tag | %1$s (outcome word after the number badge: New, Smaller, Bigger, Moved, Removed) |
| desk_state_all_clear | All clear |
| onb_q1_title / _body / _preview | What do you want to keep on top of? · Pick up to three, or skip. · Your Home will start with |
| onb_q2_body / _none / _cta / _cta_no_reminder | It goes on Home. A reminder is optional. · No reminder · Add and remind me · Add |

**Removed:**
- onb_q1_kicker ("Set up Home");
- desk_voice_done;
- the R2 "Get Pro" in the voice row;
- "Tell Gisti about this tile";
- "Describe it. Built from your lists.".

**Sweep result:** no first-person copy, no "AI-powered/smart/magic", no exclamation marks, no credit talk in onboarding.

---

## 9. Assets

| id | Where | dp | Status |
|---|---|---|---|
| A1 `onb_cat_*` (6) | onb-q1 cards | 40×40 | **vector** `assets/vector/onb_cat_*.svg` (R3.1) |
| A2 bell | — | — | **dropped** (pushed the field down) |
| A3 all-clear | — | — | **replaced** by a vector done disc |
| A4 export scene | export-manual top | 160×96 | **vector** `assets/vector/export_manual.svg` (R3.1) (не проверено — gitignored design folder of the main checkout) |

- **Production:** re-export A1/A4 with a real alpha matte (the prototype keys the sand background out, `tools/prep_assets.py` (не проверено — gitignored design folder of the main checkout)), or trace them to vector — the owner's earlier preference was "SVG → ImageVector" (§14).
- **Raster scope:** raster appears only in Q1 and export-manual.

---

## 10. Проверка (5b, R3 pass) + self-QA

- **Render:** 15 frames + `overview.png` rendered with Playwright (installed Chrome). I opened every PNG; the clip audit reports **none**.
- **Fixed during this pass:**
  1. desk-new Groceries header read as "Groceries Example". The status is now "0/8", and "Example · Remove" moved to the footer.
  2. Q2: the time chip sat between the day chips. Order is now Today / Tomorrow / No reminder, with the time chip after them.
  3. A ~90dp band under the Q2 preview. The mini Home is taller (28dp rows, Square tiles 2 rows).
  4. font-150 Study had a 60dp band under its list. Added the one-line subject summary.

**Self-QA checklist:**

| Check | Result |
|---|---|
| Targets ≥ 48dp | ✓ every control listed in §7; the compact voice tiles are not interactive |
| No clipped text | ✓ audit "none"; ellipsis only where specified (note 1 line, list name 96dp) |
| One filled primary per screen | ✓ desk: none of its own (shell plate excepted, §14) · edit: Done · gallery: Add · export: Add to home screen · export-manual: Got it · Q1: Continue · Q2: Add and remind me · voice / no-credits: mic · ai-build: none (text buttons) |
| Numbers consistent | ✓ 3 of 7 done ↔ 4 left ↔ 2 shown + "2 more today" · 10:30 AM, in 25 min, Monthly · Groceries 6/9 · Study 8/11, 5/11, 9/10 · 20 credits, 60 left (80 before), "you have 0" in no-credits · Maya 9:00 AM tomorrow everywhere |
| No gradients / glows | ✓ none; the voice mic ring is a flat 6dp 16%-alpha outline (pressed state), not a glow |
| Sparkles ≤ 1 per screen, never on a tile | ✓ gallery 1, voice 1, tile-menu 1, all others 0 |
| Radius hierarchy visible at 1× | ✓ 28 vs 16 (`overview.png`) |
| Selection = blue | ✓ checkboxes, chips, silhouettes, today disc, M/W/F, selected tile, segment |

**Not checked:** dark theme (out of scope), a real Roboto render, RU/HI lengths, Medium/Expanded widths, motion, assets at @3x on device.

## 11. Эталон

All files are in `scratchpad/design/frames/` (2×):
- `desk-new.png`
- `desk-active.png`
- `tile-menu.png`
- `desk-edit.png`
- `gallery.png`
- `voice-live.png`
- `ai-build.png`
- `export.png`
- `export-manual.png`
- `launcher.png`
- `onb-q1.png`
- `onb-q2.png`
- `no-credits.png`
- `font-150.png`
- `states.png`

Contact sheet: `scratchpad/design/overview.png` (1×) (не проверено — a design-session scratchpad, copied to the gitignored design folder of the main checkout). R3.1 adds `desk-active-end.png` (scrolled to the end).

`desk-edit-lower` was removed in R3: edit mode now fits on one screen.

## 12. Скриншот-матрица (Roborazzi)

- **Sizes:** 360×800, 412×915, 600×960.
- **Glance:** 110×40 / 110×110 / 250×40 / 250×110 / 320×180, in dynamic colour (light and dark wallpapers) and in the static B `ColorProviders`.
- **fontScale:** 1.0 / 1.3 / 1.5 / 2.0, including the **scrolled-to-end** state (last card above the plate).
- **Theme:** light, plus one dark smoke frame.

**Edge data:**

| Case | Value |
|---|---|
| Longest task | "Pick up dry cleaning before the store closes at six" |
| Longest list name | "Apartment move — paperwork" |
| Big count | "128 of 130 done" / "126 more today" |
| Long reminder title | 3 lines |
| Projects | 12 |
| Empty Home | all tiles removed |
| Credits | "you have 0" / Premium 300 |
| Locale | `ru` ("Изменить голосом", "4 дела на сегодня"), `hi` |
| Evening | 18:01 |
| Op log | 1 / 3 / 6 ops |
| Q1 picks | 0 / 2 / 3 |
| Q2 | No reminder |

## 13. Handoff

**Step 0** — ✅ done 2026-11-29 in one PR (owner's call); details, decisions and the SPEC carry-over list in `docs/archive/home-deck-step0-prerequisites-2026-11-29.md`:
- (a) shell contract → `BottomChrome` / `BottomChromeOverrideState` / `BottomChromeOverrideEffect` in `core/designsystem/.../desingsystem/chrome/BottomChromeOverride.kt`, provided by `V2NavigationShell`. Note: the content slot already ends at the plate top, so the desk adds only its own 16dp gap, not "plate height + 16dp"; Medium/Expanded ignore the override;
- (b) `ItemDetailsSheet` → `feature/home/.../presentation/itemsheet/ItemDetailsSheet.kt` (`internal`);
- (c) `OutOfCreditsBanner` + `OutOfCreditsBannerState` → `core/designsystem/.../components/credits/`, `OutOfCreditsBannerStyle.Inline(subject, cost, balance)`;
- (d) **`AppProgressRing(completeColor)`**, default `tertiary` unchanged (existing goldens verified unchanged);
- (e) `deskTodaySummary` / `deskDayBuckets` in `feature/home/.../presentation/desk/DeskTodaySummary.kt` (`TodaySummaryCard` itself is unused in production);
- (f) `GistiGlanceColors` (`composeApp/src/androidMain/.../widget/ui/`) — static palette from `Color.kt` + parity test; the spec's background `#FFFDF9` is the card colour, `track` sits outside `ColorProviders`.

**Order:**
1. `@feature-expert` SPEC: placements, packing (§1.3, incl. the 2 s ghost hold), brief rules, evening rule, `UiState` with **`transcript` apart from `placements` / `tileTags`**, per-op undo, analytics.
2. `@compose-expert`: desk, tiles × sizes, overlays (anchored menu, tags as Layout overlay children, anchored voice sheet), edit mode, gallery, export, onboarding with the mini Home component, the §12 matrix.
3. `@android-platform-expert`: Glance receivers (110-wide classes), pin flow, configure activity, dynamic + static colours, image checkboxes, tick logging.
4. `@feature-expert` IMPLEMENT / REVIEW.

**Reuse:**
- `AskGistiBar(style = AskGistiBarStyle.ChromePill)`
- `AppCardDefaults`
- `AppProgressRing` (+ `completeColor`)
- `AppLinearProgressIndicator(trackColor = recessed)`
- `AppRoundCheckbox` (visual; the row owns semantics)
- `AppSkeletonLine`
- `AppDueChip`
- `ItemDetailsSheet`
- `DueRailRow` / `DuePlannerPanel` (Change time / Add reminder)
- `AppSourceIcon` / `SourceRow`
- `AppCreditsChip` (voice chip; its sparkle is the one)
- `OutOfCreditsBanner(Inline)`
- `EmptyState`
- `AppButton*` (+ a tonal variant if missing — check `AppButtonSecondary` first)
- `AppTextField`
- `AppSwitch`
- `AdaptiveSheetOrDialog`
- `rememberHeadlineOnOneLineFit`
- `TemplatesRepositoryImpl`
- `ToggleItemActivity`

**Traps:**
1. Tags and the resize handle overflow the tile bounds → draw them as overlay children of the desk Layout, not inside a clipped tile.
2. The long-press belongs to the tile; the menu is an in-window overlay (not a `Popup`); rows carry no `onLongClick`.
3. Glance: without `EXTRA_APPWIDGET_PREVIEW` every widget looks identical in the pin dialog — verify on Pixel and Samsung. `CheckBox` is square → images. `cornerRadius` works on API 31+ only.

## 14. Rejected / resolved (R3.1)

**Resolved by the owner (R3.1):**
- **Plate voice controls:** keep as they are.
- **Glance:** dynamic colour by default, warm B fallback.
- **Example tiles:** one per picked category, below the own item.
- **Illustrations:** vector (`assets/vector/*.svg` → ImageVector via composeResources).

The text below is the R3 record.

## 14a. Rejected / open as of R3 (record)

- **Rejected — F22 "flat full-colour app icon" (R2).** Out of desk scope; icon v5 is pinned. The launcher uses themed icons from the real monochrome layer.
- **Open — voice controls in the plate.** The shell's `AskGistiBar` shows a mic *and* a blue call waveform, so the desk has two voice affordances plus a blue filled disc. Unifying them is a shell change, outside the desk. Recommendation: one "talk" control in the plate.
- **Open — raster A1/A4 vs vector tracing.** Tracing keeps them themeable and matches the earlier "SVG → ImageVector" choice.
- **Open — Glance default.** Dynamic colour vs the warm brand palette on the launcher.
- **Open — two Example tiles on desk-new** (R3 must-fix 1: show what Q1 promised) vs R2's "max one example". Both are removable in one tap; the owner decides whether starter lists should be marked "Example" at all.
