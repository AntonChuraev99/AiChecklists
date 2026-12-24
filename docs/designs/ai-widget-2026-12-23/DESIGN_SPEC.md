# DESIGN_SPEC: your own widget, built with AI

**Date:** 2026-12-23
**Status:** the entry is chosen (owner, 2026-12-23): E1 and E3 together, §2. §15 is answered too.
**Replaces:** `home-desk-2026-11-27/DESIGN_SPEC.md` §4 (AI widget shell) and the "Build with AI" row of §5.3. Those were written before R6.
**Follows:** `home-desk-2026-11-27/R6-colour-tiles-proposal-2026-12-21.md` (one ground, one phrase, one object that carries data, one cream sheet), `home-header-2026-12-23/DESIGN_SPEC.md` (variant A of the switch).
**Behaviour contract:** `FEATURE_SPEC.md` in this folder, by the feature owner. Names there: `countdown · done · progress · left · active_days`. Where the two differ in behaviour, that file wins.

- Platform: Android (Compose Multiplatform) and the phone's home screen (Glance). Web is out of scope.
- Method: native.
- Screen: the desk ("Widgets" view of the Home tab).
- Surface mode: Operate. One moment is allowed to be expressive: the tile putting itself together.

---

## 1. The idea in five lines

1. Two ways in: a row above Ask Gisti, "Create your own widget", and an empty place at the end of the desk, "Your own widget".
2. The user says what to see. Examples are real tiles; a tap puts their words into the field.
3. **The widget is built in that very place on the desk**, not on a separate screen. The shapes keep arranging themselves into different objects while the AI works.
4. The answer arrives: colour floods the tile, the shapes become the object, and the object fills with the user's own data, piece by piece.
5. The draft already stands among the other tiles. A bar at the bottom asks: keep, change or discard.

The model never draws. It picks from closed sets (§4). Everything visible is drawn by the app, so an AI widget cannot look worse than a built-in one.

## 2. Entry

**Chosen by the owner on 2026-12-23: E1 and E3 together.** Both open the same Describe sheet. The loose paper shapes did not read as "a widget"; pictures replace them.

**Row above Ask Gisti (E3, as chosen).** Not a chip but a full row, so that it is clear that AI makes the widget:

- Inside the bottom plate, above the field. Widgets view only, never in the List view.
- Picture 52dp · title `labelLarge` semibold "Create your own widget" · line `bodySmall` `onSurfaceVariant` "Describe it, AI builds it" · a chevron. The whole row is one button, at least 60dp high; no fill of its own.
- Picture: a pink speech bubble with two lines, a yellow spark, a blue widget with a ring and a tick growing out of it. Words become a widget.
- Hidden in Edit Home and while a build, a question, a failure or a draft is on the desk, and when own widgets are not available (`aiWidgetAvailable`).
- **The plate is taller now.** The snackbar, the pin offer, the hint and the bottom padding of the desk take the plate's measured height, not a constant. The prototype covered the row with "Widget added" before this rule.

**Place on the desk (E1).** As below, with a picture instead of the shapes, height of the cell minus 16dp. The picture, chosen by the owner: three finished widgets as a fan with a green plus.

**Pictures** were made with an image generator and are flat: a few solid shapes from the tile palette. Ship them as vectors redrawn from those pictures, not as bitmaps: they stay sharp at every size and have no background to cut out. No words in them.

The variants as they were offered:


| Id | What | For | Against |
|---|---|---|---|
| **E1, recommended** | "A place on the desk": the last cell, 4 columns × 1 row, a dashed outline with no fill, loose paper shapes at the end | It is quiet (no ground colour), says what it does, and the result is born in it. No permanent chrome | Below the fold on a long desk. The home hint (`home-hints-2026-12-23`) and the gallery card cover that |
| E2 | A dark round-square "+" over the tiles, bottom end | Always under the thumb; one button for ready-made and own widgets | Permanently covers a tile's corner and competes with the voice button under it |
| E3 | "+ New widget" chip above the Ask Gisti field | Always visible, next to the same assistant | Makes the bottom plate one row taller every day for a rare action |

With any variant the gallery ("Add a widget") gets a card **above the grid** with the same shapes and words: same component, same action.

E1 details:
- Rendered by the desk, not stored as a placement. It is always last, cannot be dragged, resized or exported, and is absent in Edit Home.
- Hidden while a build, a question, a failure or a draft occupies its place. **At most one of these exists at a time.**
- While it is hidden the gallery card reads "Finish your draft" and scrolls to it.
- Empty desk: the existing `EmptyState` stays; E1 is drawn under it.

## 3. Structure

```
Desk (existing vertical scroll, header scrolls with it)
└ DeskGrid
  ├ user tiles                                alpha 0.42 while a draft or a question is open
  ├ AI place: one of                          4 columns; the draft may be 2 columns
  │  ├ Entry           4×1, dashed
  │  ├ Building        4×2, graphite ground
  │  ├ Question / Failed / Can't              4×2, graphite ground, same template
  │  └ Draft           Square 2×2 or Large 4×2, its own ground
  └ bottom padding = height of the bottom slot + 16dp

Bottom slot
├ Entry → the row "Create your own widget", Ask Gisti, navigation
├ Building, Question, Failed, Can't → Ask Gisti plate and navigation, no row
└ Draft → BottomChromeOverrideEffect(BottomChrome.Replace(DraftBar))

Sheets
├ Describe  → AdaptiveSheetOrDialog, modal
└ Change    → bottom panel in the DraftBar's slot, no scrim: the tile above it changes live
```

**Rule that makes it readable: colour means data.** Graphite is every state without data (building, question, failure). The tile takes a colour only together with the data.

### Tile anatomy (one geometry for both sizes)

| Part | Square (2×2) | Large (4×2) |
|---|---|---|
| Ground | full tile | full tile |
| Label, `bodyMedium`, `soft` | top start, padding 15/12 | same place, same width as in Square |
| Phrase, `headlineMedium` bold, `Ink` | under the label, one line | same |
| Object | under the phrase to the foot, padding 15/12 | same place and size as in Square |
| Cream sheet (`Paper`, `AppDeskShapes.Inset`) | none | the other half, inset 10dp |

Large does not stretch Square: it adds the sheet. So Square ↔ Large moves nothing the user has already seen.

Every sheet has one of three forms:
- **rows**: up to 3 open items, 48dp each, round checkbox + one line, then "N more";
- **week**: seven marks (done = filled, ahead = dashed) + one row for today;
- **month**: a dot per day + one row for today.

## 4. The contract the design needs (narrow)

One widget = **ground + object + data + form**. Closed sets only; no layout, no free colour, no free drawing.

| Field | Values | Who decides |
|---|---|---|
| `label` | ≤ 14 characters asked from the model, one line, ellipsis | model |
| `phrase` | a template with a number and a noun, chosen by the measure. Plural forms come from app resources, never from the model | app |
| `ground` | the 7 `AppTilePalette` sets | model proposes; the app shifts it if the neighbour tile has the same one |
| `object` | `calendar · shelf · barbell · basket · roller · plant · jar` | model proposes; the app checks the limits below |
| `source` | id of one of the user's lists, or "create list <name>" | model, checked against real ids |
| `measure` | `daysUntil(date) · countDone(period) · doneOf(total) · left · daysDone(month)` | model |
| `form` | `rows · week · month` | derived from the measure, the model may override rows ↔ none |

Limits, checked in the app (a miss falls back to the next column, never to an error):

| Object | Reads as | Works for | Falls back to |
|---|---|---|---|
| `calendar` | date on a tear-off sheet | `daysUntil` | none, it is the only one for a date |
| `shelf` | one book per done item | 1–20 | `jar` |
| `barbell` | one plate per session, dashed = ahead | total 2–6 | `roller` |
| `basket` | one thing per item bought | done 1–7 shown, more stay at 7 | `roller` |
| `roller` | painted share of a wall | any `doneOf(total)` | none |
| `plant` | one leaf per day | 1–12, more: the plant stays full and the phrase counts | `jar` |
| `jar` | one ball per item, the general one | 8–30; above 30 it stays full | `roller` if there is a total |

`jar` with fewer than 8 looks empty: do not offer or choose it.

Existing objects (notebook, abacus, clock, day arc, week bricks, folders) stay with the built-in kinds. They are the next to join the set when an AI widget needs them.

### Drawing: rounded rectangles only

Every object is a list of **rounded rectangles** `(x, y, w, h, rx, ry, rotation, fill, stroke?, dashed?)`, an ellipse being one with `rx = w/2, ry = h/2`. One pure function per object, `(size, data, colors) → List<shape>`, next to `DeskObjectDrawing.kt`:
- the app draws the list on a `Canvas`;
- the launcher widget draws the same list into its bitmap;
- motion is interpolation between two lists by index (§9). This is what makes the build moment possible without any art.

Text on an object exists only on the calendar (month, day): drawn by `TextMeasurer` in the app and as part of the bitmap in the launcher.

Geometry in a box `W × H` (about 155 × 112dp at font scale 1.0; `H` grows with the row unit). `c` = the ground's colours.

| Object | Shapes, back to front |
|---|---|
| `calendar` | width `min(W,122)` centred; back sheet `dim` 6dp narrower each side, 6dp lower · `Paper` sheet radius 12 · band `mark`, height `min(28, 0.27H)` · two white rings 8×19 at 24 % and 76 % · day `0.46H` bold and month 14 in `onPaper` |
| `shelf` | one board for ≤ 9 books, two above: 5dp `soft` · spines radius 3, widths cycling 13 10 15 11 12 14 10 13 12 11, heights 70–100 % of the shelf, colours cycling `mark · Paper · dim · soft · Sun` · the last book leans 13° when there is room · zero: four dashed spines |
| `barbell` | bar 8dp `soft` across · plates alternate right/left from the centre outwards, width ≤ 20, heights 94 %, 74 %, 54 % of `H`; done `mark`/`Paper`, ahead `box` with a dashed `dim` line · two collars `dim` |
| `basket` | handle ring 92 wide, 5dp `soft` · up to 7 goods standing behind the rim (ball, carton, loaf) · three slats 136 / 126 / 114 wide, the top one `mark`, the rest `dim` |
| `roller` | wall `box` radius 10, height `min(66, 0.62H)` · painted part `mark`, width = share × (W − 46) + 8 · roller 18 wide `Paper` at its edge · frame 6dp `soft` · handle 16 wide `Sun` |
| `plant` | pot `Paper` 48 × `min(32, 0.3H)`, rim `Sun` · stem 4dp `soft` · leaves are ellipses 38 × 15 rotated ±26°, lower ones wider, the two newest `mark` |
| `jar` | glass 108 wide radius 20, `box` with a 3dp `soft` line, lid `soft` · balls 15dp, six in a row |

All values are design units of the drawing, like the rest of `DeskObjectDrawing.kt`, not layout spacing.

## 5. The six examples

They are the example strip of the describe sheet and the acceptance set of this spec. Frame: `ex-ru.png`, `ex-en.png`, `ex-15.png`.

| Wish | Ground | Object | Label / phrase | Sheet in Large |
|---|---|---|---|---|
| Days until my trip and what to pack | blue | calendar, the departure date | Trip starts in / 17 days | rows: what is not packed yet |
| How many books I read this year | lilac | shelf | Books this year / 14 books | rows: the next ones |
| My workouts this week | pink | barbell | Workouts / 3 of 4 | week + today's session |
| What is left to buy | peach | basket | Groceries / 5 to buy | rows, ticked right there |
| How the renovation goes and what is next | amber | roller | Renovation / 12 of 18 | rows: next steps |
| Days I exercised this month | green | plant | Exercise, Dec / 9 days | month + "Today" |

- The plant counts days done and never loses leaves: no streaks, nothing to break.
- **The habit example needs a tick history.** Today a repeating item stores only its last tick, so "exercise every day" as one item would show one leaf. Until that exists, leave it out of the strip and show the other five; the same limit applies to workouts kept as one repeating item.
- The calendar shows the **date**, the phrase shows the days. On the launcher the date stays true even if the system updates the widget late.
- Order in the strip: examples whose topic matches one of the user's lists come first (a local word match, no request).

## 6. Flow, with Back

| Step | How it appears | Back |
|---|---|---|
| Desk → Describe | modal sheet | closes the sheet; the words stay until the app is closed or a widget is kept |
| Describe → Building | the sheet closes, the desk scrolls to the place | Building is not a screen: Back leaves the desk as usual, the build goes on |
| Building → Draft | in place; if the user is on another screen, a snackbar "Your widget is ready · Show" | from the draft: leaves the desk, **the draft stays** with its place, its bar returns with the desk |
| Building → Cancel | text button on the tile | none |
| Draft → Change | the panel replaces the draft bar | returns to the draft bar |
| Change → Rebuild | the panel closes, **the old tile stays as it was**, the bar says "Changing the widget" with Cancel | leaves the desk, the edit goes on |
| Draft → Keep | the bar leaves, the Ask Gisti plate returns, snackbar "Widget added · To home screen" | none |
| Draft → Discard | the tile leaves, the entry returns, snackbar "Widget removed · Undo" | none |
| Question → date | system date picker (M3 `DatePickerDialog`) → Building | closes the picker, the question stays |
| Failed / Can't → Edit | Describe with the same words | closes the sheet, the tile stays |
| Kept tile → "Change widget" | a new line in the tile menu, opens the Change panel | closes the panel |

No confirmation dialogs. **Discard of a finished draft does not return the credits** (owner, 2026-12-23), so a stray tap must not cost them: the snackbar brings the same draft back with Undo, and the words stay in the field. A build cancelled before its answer, a failed build and "can't" do return them. The price of a words edit is not returned; Cancel during an edit brings the old version back.

"To home screen" appears only if exporting this widget is supported. Otherwise the snackbar has no action.

## 7. Components

| Element | Component | Tokens | States |
|---|---|---|---|
| Entry E1 | new `DeskAiEntry` | dashed line `outline` at 75 %, 2dp, `AppDeskShapes.Tile`; title `titleMedium` semibold; line `bodyMedium` `onSurfaceVariant`; shapes: the 7 paper colours (§8) | rest, pressed (ripple clipped to the shape), hidden |
| Describe sheet | `AdaptiveSheetOrDialog` | sheet's own | input, empty-field error, offline, no credits, keyboard open |
| Field | `AppTextField`, 2–4 lines, trailing mic | as is | rest, focused, error with a line under it |
| Dictation | `SpeechInput` (`core:voice:api`), words land in the field and wait for the main button | mic icon in a full-size touch target | hidden when recognition is not available; listening: the icon in `primary`, the field shows partial words; denied: existing `chat_mic_permission_denied` |
| Example | the real tile at Square size, scaled 0.6, `InertCover` | selected: 3dp gap + 3dp `onSurface` line | rest, selected |
| Main button | `AppButton`, full width | | enabled always; an empty field answers with the error line |
| No credits | after the server's 402, in the place of the price and the button: line + `AppButton` "Get More Credits" (`credits_get_more`) → paywall. The state comes from the shared rule of `OutOfCreditsBanner` | | |
| Building / Question / Failed / Can't | new `DeskAiStatusTile`, one template | graphite set; title `titleLarge` bold `Ink`; line `bodyMedium` `soft`; main button `Paper` with `onPaper` text; second one text only; close icon `mark` | |
| Draft and kept tile | new `DeskAiTile` | §3 | data, zero, source deleted |
| Draft bar | new `DeskDraftBar` in the slot of `DeskEditBar` | `AppSurface.bottomChrome()`, `AppShapeTokens.SheetTop` | |
| Size | two options in one recessed track; the existing names `desk_size_square`, `desk_size_large` with a small silhouette | selected: `AppSurface.card()` + 2dp `onSurface` line | |
| Keep / Change / Discard | `AppButton` / `AppButtonTonal` / `AppButtonText` | | |
| Change panel | new `DeskAiChangePanel` | `AppSurface.card()`; ground swatches 36 in 48 targets; object thumbnails | |
| Snackbar | `DeskSnackbarHost` | as is | |

**No AI chip, no sparkle, no glow** on any of these. The credits chip in the header keeps its icon; it is the only one on the screen.

## 8. Tokens

- Tile grounds and roles: `AppTilePalette` (`ground, box, dim, mark, soft, onPaper, tick`), `Paper`, `Sun`, `Ink`.
- Paper shapes of the entry and of the build, in this order: `Paper`, `Sun`, then the `mark` of blue, pink, green, lilac, peach. Nothing new is needed.
- Shapes: `AppDeskShapes.Tile / Inset`, `AppShapeTokens.SheetTop`.
- Spacing: `AppDimens`; the row unit and gutter are the desk's (`deskRowUnit`, `DeskGutter`).
- Motion: `AppMotion`. No token exists for the shape loop; it is described in §9 and belongs next to the tile motion.
- Dark theme: the grounds are the same in both themes (R6); the sheet, bar and entry take their roles.

## 9. Motion

**Building.** Seven paper shapes. Each composition holds about 0.9 s and turns into the next in about 0.6 s: loose → shelf → plant → roller → calendar → barbell → shelf… Each shape starts 45 ms after the previous one, with a slight overshoot. Step words change on a timer: "Reading your lists" → "Choosing an object" → "Putting it together". **The last one stays until the answer comes.** No percentages, no bar, no "almost done".

**Reveal.** Total about 1.1 s, starts from wherever the shapes are at that moment:

| ms | What |
|---|---|
| 0–560 | the ground colour floods from the centre of the object |
| 0–740 | the seven shapes become the first seven shapes of the real object |
| 300–610 | label, then phrase: fade + 8dp rise |
| from 380 | the rest of the object arrives piece by piece, one per real item, all within about 600 ms (books land on the shelf) |
| 560–940 | the cream sheet slides in from the end edge |
| at the last piece | one light confirm haptic |

The draft bar comes up together with the flood.

**Change panel.** Ground: 200 ms colour change. Object: shapes of the old one become the new one, 560 ms. Size: the width animates 320 ms, the object does not move.

**Tick on the sheet.** The object gets its piece the same way (a new book lands), so the user sees that the picture counts.

**Leaving the screen** stops the loop; coming back shows the current state without replaying it. The reveal plays once, only if the desk is visible.

**Reduced motion** (`LocalReducedMotion`): the building tile shows one still composition (the shelf) and the step words; the draft appears by a 120 ms crossfade; no loop is composed at all.

## 10. States

| State | What the user sees |
|---|---|
| Empty field, tapped "Build" | red line under the field: "Say what to show, or pick an example." Focus goes to the field |
| No credits (the server answered 402) | words and examples stay; "Needs 20 credits, you have 0"; the main button becomes "Get More Credits"; under it "Ready-made widgets are free" → gallery. Never a request counter |
| The local balance is below the price | only the line changes: "Needs 20 credits, you have 12". **The button still tries:** the number on the device may be old, the server decides |
| Offline before sending | "You're offline. Your words are saved, no credits used." The button reads "Try again" |
| Building | §9. A long wait (over 12 s) adds one line: "Still working, you can use the app." |
| Failed | graphite tile: "Couldn't build it" / "20 credits are back, your words are saved." / Try again · Edit. The credits line appears **only when the server's answer says so** |
| Connection lost during the build | graphite tile: "No connection" / "I'll check when you're online. Your words are saved." / Try again · Edit. The build may have finished on the server, so nothing is said about credits |
| Can't: outside data (weather, rates, news) | "That isn't in your lists" / "I only use data from your lists. 20 credits are back." / Edit request |
| Can't: too much for one widget | "One widget shows one thing" / "Try one part of it. 20 credits are back." / Edit request |
| Can't: not clear | "I didn't get what to show" / "Name a list or a date. 20 credits are back." / Edit request |
| Changing with words | the old tile stays, the bar: "Changing the widget" / "The old one stays for now." / Cancel. A failure keeps the old tile and says so in a snackbar |
| One detail is missing | one question, one button: "When is the trip?" / "The Trip list has no date." / Pick a date. Never two questions |
| The list does not exist | the draft at zero: dashed books, "None yet", sheet "Your books will show here"; the bar says "I'll create a Books list". Keep creates it. Then the sheet has one button, "Add". The bar's line is tappable: "Choose another list", free |
| The list is there, nothing done yet | the same zero object, the sheet shows the open items |
| Source deleted later | as the built-in Checklist tile: one phrase + "Choose list" · "Remove" |
| All done | full object, phrase "All 9 done"; the sheet offers what the built-in tile offers |
| Large list | the object stops at its limit (§4), the phrase always has the true number |
| Same wish twice | allowed; the ground differs from the neighbour |

Price line: "20 credits, 60 left after". Both numbers come from the credits provider, never from a constant.

## 11. Copy

Strings go to `strings.xml` in all three languages. HI needs a native check. "20" is `%1$d`.

| Key idea | EN | RU | HI |
|---|---|---|---|
| Entry title, sheet title | Your own widget | Свой виджет | अपना विजेट |
| Entry line | Describe it in words | Опишите словами | शब्दों में बताएं |
| Row title | Create your own widget | Создать свой виджет | अपना विजेट बनाएं |
| Row line | Describe it, AI builds it | Опишите, ИИ соберёт | आप बताएं, AI बनाएगा |
| Sheet line | I'll use data from your lists. | Данные возьму из ваших списков. | डेटा आपकी सूचियों से लूँगा। |
| Placeholder | For example: how many books I read | Например: сколько книг я прочитал | जैसे: मैंने कितनी किताबें पढ़ीं |
| Empty error | Say what to show, or pick an example. | Напишите, что показать, или выберите пример. | लिखें कि क्या दिखाना है, या उदाहरण चुनें। |
| Price | %1$d credits, %2$d left after | %1$d кредитов, останется %2$d | %1$d क्रेडिट, बाद में %2$d बचेंगे |
| Main button | Build widget | Собрать виджет | विजेट बनाएं |
| No credits | Needs %1$d credits, you have %2$d | Нужно %1$d кредитов, у вас %2$d | %1$d क्रेडिट चाहिए, आपके पास %2$d हैं |
| Free way out | Ready-made widgets are free | Готовые виджеты бесплатно | तैयार विजेट मुफ़्त हैं |
| Offline | You're offline. Your words are saved, no credits used. | Нет сети. Текст сохранён, кредиты на месте. | इंटरनेट नहीं है। आपका टेक्स्ट सेव है, क्रेडिट नहीं कटे। |
| Steps | Reading your lists · Choosing an object · Putting it together | Смотрю ваши списки · Подбираю предмет · Собираю | आपकी सूचियाँ देख रहा हूँ · चित्र चुन रहा हूँ · बना रहा हूँ |
| Failed | Couldn't build it / %1$d credits are back, your words are saved. | Не получилось собрать / %1$d кредитов вернулись, текст сохранён. | नहीं बन सका / %1$d क्रेडिट वापस आ गए, टेक्स्ट सेव है। |
| Can't | That isn't in your lists / I only use data from your lists. | Такого в списках нет / Беру данные только из ваших списков. | यह आपकी सूचियों में नहीं है / मैं सिर्फ़ आपकी सूचियों का डेटा लेता हूँ। |
| Draft question | Keep this widget? | Оставить виджет? | यह विजेट रखें? |
| Draft source | From your %1$s list | По списку «%1$s» | «%1$s» सूची से |
| New list | I'll create a %1$s list | Создам список «%1$s» | «%1$s» सूची बना दूँगा |
| Buttons | Keep · Change · Discard | Оставить · Изменить · Убрать | रखें · बदलें · हटाएं |
| Change title | What to change? | Что изменить? | क्या बदलना है? |
| Change hint | Change instantly | Меняются сразу | तुरंत बदलता है |
| Change price | %1$d credits, %2$d left after | %1$d кредита, останется %2$d | %1$d क्रेडिट, बाद में %2$d बचेंगे |
| Changing | Changing the widget / The old one stays for now. | Меняю виджет / Пока стоит прежний. | विजेट बदल रहा हूँ / अभी पुराना ही रहेगा। |
| Lost connection | No connection / I'll check when you're online. Your words are saved. | Нет сети / Проверю, когда сеть появится. Текст сохранён. | इंटरनेट नहीं है / ऑनलाइन होते ही देखूँगा। आपका टेक्स्ट सेव है। |
| Rebuild | Rebuild | Пересобрать | फिर से बनाएं |
| Kept | Widget added / To home screen | Виджет добавлен / На телефон | विजेट जुड़ गया / होम स्क्रीन पर |
| Discarded | Widget removed · Undo | Виджет убран · Вернуть | विजेट हटाया गया · वापस लाएं |
| Build cancelled | %1$d credits are back | %1$d кредитов вернулись | %1$d क्रेडिट वापस आ गए |
| Ready elsewhere | Your widget is ready / Show | Виджет готов / Показать | आपका विजेट तैयार है / दिखाएं |

No text on these screens is written by the model except the tile's label. "кредитов" is a plural resource.

## 12. Accessibility

- Entry: one button, "Your own widget. Describe it in words." The row above Ask Gisti: one button, "Create your own widget. Describe it, AI builds it." Pictures are not read.
- Examples: buttons named by their wish text, `selected` state. The tile's inner semantics are cleared.
- Building tile: one node, "Building your widget", indeterminate progress, **no live region for the steps**. The result is announced once: "Draft ready. Books this year, 14 books."
- Focus after the reveal moves to "Keep this widget?". After Keep or Discard it returns to the tile or the entry.
- Draft tile: "label, phrase", then the rows. The object has no description of its own: the phrase already says it.
- Size, ground and object are radio groups; grounds are named (Blue, Green, Orange, Purple, Pink, Brown, Dark).
- Contrast: phrase and label on every ground are the R6 pairs (label not below 4.5:1). Dashed "ahead" shapes repeat what the phrase says.
- Targets: every control is 48dp or more; swatches are 36 inside 48.
- Bold text and high contrast settings: text uses the theme's styles only, nothing is drawn as an image except the launcher bitmap.

## 13. Adaptive and font scale

- 360dp wide at font scale 1.5: the describe sheet fits a 780dp phone with examples; with the keyboard open the examples leave and the field, the price and the button stay above it.
- Height too small for that (landscape, 2.0): the sheet scrolls, the button stays pinned.
- Label and phrase are one line. The label ends in an ellipsis; the phrase first drops the noun ("14 books" → "14"), the full text stays in semantics.
- Status tile: title up to 2 lines, line up to 3, then the tile grows by the row unit.
- Medium and expanded: the desk is capped in width as today; Describe is a dialog through `AdaptiveSheetOrDialog`; the draft bar is the inline bar at the foot of the column, like `DeskEditBar`.

### On the phone's home screen
- Same tile: ground, texts, sheet, checkboxes and rows are native; the object is one bitmap per size.
- No building, draft or question states there: only a kept widget can be exported.
- Tap on the object or phrase opens the source list; a checkbox works in place.
- `daysUntil` needs an update at local midnight. The date on the calendar is right even without it.

## 14. Checked

Prototype: one self-contained HTML page in the session's scratchpad (`ai-widget/index.html`), frames in `ai-widget/shots/`. Not in the repository: docs are published as text only. Everything needed to build is in this file.

| Frames | What was looked at |
|---|---|
| `flow`, `bad` | all 14 states, RU, 412, font 1.3 |
| `flow-en1` | EN, font 1.0 |
| `narrow`, `narrow-bad` | RU, 360, font 1.5, with a keyboard block |
| `build`, `reveal` | 6 + 7 moments of the motion |
| `entry`, `entry-narrow` | three entries |
| `ex-ru`, `ex-en`, `ex-15` | six widgets, two sizes |

Automatic checks on every frame: no control outside the phone, no button text cut, no sheet content cut. A scripted walk (entry → example → build → square → other ground → other object → keep) passed. The page loads nothing from the network. It has no sideways scroll at both phone widths.

Found on the frames and fixed: three buttons wrapped on the failure tile (now two and a close icon); the snackbar action ran over the edge at 360 × 1.5; an almost empty jar for "3 of 4" (hence the minimum of 8); a dead "Add book" button in a draft whose list does not exist yet; the basket's handle showed below the basket.

**Not checked:** a real device, Compose rendering, TalkBack, dark theme, Hindi, font scale 2.0, the launcher bitmap, a real AI answer.

### Critique
- Nielsen heuristics: 35 of 40. Weakest: discoverability of the entry on a long desk, and no history of discarded drafts.
- Fixed P0/P1: listed above.
- Left, P2: colour names and object choice are not explained in words; the seven objects cover countable things well and anything else only through the jar or the roller.
- Left, P3: neighbours at 42 % keep their pictures recognisable but their text is not readable while a draft is open. This is intended.
- Anti-slop count: accent colours for action 1; emoji 0; gradients 0; glows 0; sparkles added 0.

## 15. Decisions for the owner

1. ~~Entry~~: answered, E1 and E3 (§2), the fan with a plus on the desk.
2. Does Discard return the 20 credits of a finished build that was not kept? **Answered on 2026-12-23: no.** Only a build that gave nothing returns them. Settled earlier and drawn that way: a words edit costs 3 before and after "Keep"; ground, object and size are free.

## 16. Screenshot matrix for the build

412 × 915 and 360 × 780 · font 1.0, 1.3, 1.5, 2.0 · light and dark · RU, EN, HI · every state of §10 · every object at its minimum, its limit and one above it · label of 14 and of 40 characters · three-digit counts · list name of 60 characters · right-to-left.

Goldens for motion: the still moments 0, 200, 520, 1100 ms of the reveal, driven by a test clock.

## 17. Handoff

- **`@feature-expert` first:** step 0 of `FEATURE_SPEC.md` §8.
- **Not drawn yet:** the launcher sizes other than Square and Large. Rule for them: one row = label and phrase, the object at the end edge when the width is 180dp or more; taller than two rows = the same tile with more rows on the sheet.
- **`@compose-expert`:**
  1. shape type + seven object functions + previews of §5, next to `DeskObjectDrawing.kt`;
  2. `DeskAiTile` in two sizes, `DeskAiStatusTile`;
  3. `DeskAiEntry`, the describe sheet, the gallery card;
  4. `DeskDraftBar`, `DeskAiChangePanel`;
  5. the build loop and the reveal, last: everything must work without them (that is the reduced-motion path).
- Reuse: `AdaptiveSheetOrDialog`, `AppTextField`, `AppButton*`, `DeskSnackbarHost`, `BottomChromeOverrideEffect`, `CappedFontScale`, `InertCover`, `SpeechInput`, the row and checkbox of the existing Checklist tile.
- Traps:
  1. the shape loop must be read in the draw phase only; recomposing the desk on every frame would be visible in scrolling;
  2. interpolate by index over lists of different length: the extra shapes of the longer list appear or fade, they are never stretched from a neighbour;
  3. the place of the build must scroll into view above the bottom slot **after** the slot has changed its height.
