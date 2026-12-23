# AI widget on the Home desk — FEATURE_SPEC (v1)

**Status:** In Progress

Spec only, written 2026-12-23 from the code of branch `worktree-home-widgets-concepts`. The server function is written and not deployed; the shared contract is `firebase-functions/contracts/desk_ai_recipe_v1.{schema,cases}.json`. The look and the wording of screens belong to `DESIGN_SPEC.md` in this folder; both specs use the same narrow contract. How the two were settled is in §7.5. The desk itself is specified in `docs/designs/home-desk-2026-11-27/FEATURE_SPEC.md` ("desk spec" below).

A person describes a widget in words. The AI returns a **recipe**, never code and never data. The device evaluates the recipe over the person's own lists, so the widget stays live with no further AI calls.

**Settled by the owner:** credits are the only limit · build 20, edit 3 · the generator is Claude Haiku 5.5 on Vertex with one retry · failed builds are refunded, a finished one is not, kept or not · data comes only from the app, never from the internet · R6 look · export to the phone is free · everything stays in this branch.

## 1. The fork: component tree or narrow recipe

**Decision: the narrow recipe.** The AI picks what to measure, a colour, a drawn object, a source, a period and a short title. Layout, wording and drawing belong to the app.

| Criterion | `catalog_v1` (tree of 20 components) | Narrow recipe |
|---|---|---|
| Looks like R6 without hand work | No. R6 is one phrase, one object, one sheet. A free tree of Column / Row / Table / Kanban does not lead there, and it has no drawn objects | Yes. R6 is built into the renderer; the AI only fills slots |
| One code path for the tile and the phone widget | No renderer exists. Rings, charts, Kanban, Table and Tabs each need a second Glance projection | One evaluator feeds both, and one drawing function per object serves both. Layout stays two thin shells, Compose and Glance, with one geometry |
| All sizes | Every tree would have to survive every size | Two sizes, one geometry: Large is Square plus a sheet |
| Invalid answers | Many rules cannot be put in a JSON schema: ids, children, cycles, undeclared queries, depth, template scope | Almost every field is an enum the schema enforces. What remains is a handful of combinations (§3.3) |
| Work | A component renderer, a Glance projection and the contract port | One new tile, seven object drawings, one evaluator |

The invalid-answer row is reasoning, not a measurement. The eval set in §6.8 measures it before release.

**What the wishes become**

| Wish | Narrow recipe | `catalog_v1` |
|---|---|---|
| "How long until the trip" | `countdown` to a dated task or to the date in the wish; the sheet lists what is not packed | Not really: it has no countdown component |
| "Books I read this year" | `done`, this year, optional goal ("12 of 24") | Partly: its fields have no completion date |
| "Workouts this week" | `done`, this week, with a goal; the sheet shows the week | Partly, for the same reason |
| "What to buy" | `left`, with tickable rows | Yes |
| "Renovation progress" | `progress` of one list | Yes |
| "Three subjects side by side", a board, a table | **No.** One list or all lists, one measure | Yes |
| Weather, exchange rates, news, steps, calendar of another app | No, and we say so (§2.4) | No |

The cost of the choice is the second-to-last row: no dashboards. A later recipe version can add up to three sources without touching v1 tiles.

`core/genui` is not brought over. Two of its ideas are: a closed validator with typed violations, and one contract test shared by the server and the client.

## 2. States and events

### 2.1 Rules behind the matrix

1. **One draft at a time.** It is stored on the device, so it survives leaving the screen and process death.
2. **One request = one `request_id`.** It is created and saved **before** the network call together with the exact request body. A resend uses the same id and the same body.
3. **The server owns the money.** It charges, refunds and remembers the result by `request_id` (§6.3). The client never computes a refund.
4. **The wallet number never blocks the button.** A stale local zero must not lock out a user who has credits; the 402 decides. Same rule as the chat.
5. **Room first.** At `DESK_MAX_TILES` the build does not start: `HomeFull`, nothing charged.

### 2.2 States

| State | What the person has |
|---|---|
| **Closed** | The desk with the entry. The entry shows "building" or "ready" while a draft exists |
| **Input** | A text field, example chips, the price |
| **Building** | Honest progress, no percentage. Leaving is allowed |
| **NeedsDate** | The recipe is ready but for a date; the person picks it. No second AI call |
| **Draft** | The real tile with real data, not on the desk yet. Keep · Discard · Change with words · size |
| **Editing** | Draft or a kept tile with a words edit in flight. The previous version stays visible |
| **Cannot** | The wish is impossible. Reason + what is possible |
| **Failed** | Server, model or network failure |
| **NoCredits** | The existing out-of-credits banner |
| **Kept** | An ordinary desk tile |

### 2.3 Matrix

"—" = impossible, the control is not on screen in that state.

| Event | Input | Building | NeedsDate | Draft | Editing | Cannot / Failed | NoCredits |
|---|---|---|---|---|---|---|---|
| Open from the entry | stays, text kept | opens Building | opens NeedsDate | opens the Draft, **not** a blank Input | opens Editing | opens the same state | opens Input with the text |
| Create, text valid | save job → Building | — | — | — | — | — | new try, a new id |
| Create, text empty | "Say what the widget should show" under the field | — | — | — | — | — | same |
| Create, text over 300 characters | cannot be typed past the limit; a counter shows near it. A paste is cut and a message says so | — | — | — | — | — | — |
| Create twice, fast | the second tap is dropped synchronously by the saved job; the UI is already Building | — | — | — | — | the same latch on Retry | the same latch |
| Desk full | `HomeFull`, nothing sent | — | — | on Keep: `HomeFull`, the draft stays | same | — | — |
| Result: widget | — | → Draft | — | — | → Draft with the new version | — | — |
| Result: the date is missing | — | → NeedsDate | — | — | → NeedsDate, the old version kept | — | — |
| Result: no such list | — | → Draft at zero with a proposed list name. The person may choose an existing list instead | — | — | same | — | — |
| Result: impossible | — | → Cannot, refunded | — | — | → Draft with the old version + the reason, refunded | — | — |
| Server or model error | — | → Failed, "20 credits returned" only if the server said so | — | — | old version + message | — | — |
| No network when sending | — | → Failed(Offline). The id is **kept**, because the server may have received it | — | — | old version + message, id kept | Retry resends the **same** id | — |
| Connection lost while waiting | — | resend with the same id, backoff, 2 tries → Failed(Offline), id kept | — | — | same | same | — |
| 402 `insufficient_credits` | — | → NoCredits, text kept | — | — | old version + banner | — | stays |
| 402 `no_user` | — | register the device user, resend once with the same id; again no user → Failed | — | — | same | — | — |
| Pick a date | — | — | → Draft | — | — | — | — |
| Pick another list | — | — | — | re-evaluated, free, local | — | — | — |
| Keep with a proposed new list | — | — | — | the list is created through the ordinary creation path, then the tile is bound to it. Checklist limit reached → the existing limit surface, nothing is created, the draft stays, and an existing list can be chosen | — | — | — |
| Keep | — | — | — | tile added, snackbar with Undo, scroll to it → Kept | disabled until the edit ends | — | — |
| Keep twice, fast | — | — | — | one tile: the draft is consumed in the same transaction as the insert | — | — | — |
| Discard | clears the text, closes | "Cancel": sends `discard` → Closed. The message says the credits are back only when the answer does. The answer says `already_done` → the state of that answer (Draft, NeedsDate or Cannot) instead of an empty place | as Draft | local, no server call, no credits return: the draft goes away → Closed + snackbar with **Undo** for a few seconds, which brings it back whole | cancels the edit, back to the old version; the edit fee is not returned. `already_done` → Draft with the new version | clears, closes | clears, closes |
| Discard offline | — | → Closed; the `discard` call is queued and retried on the next app start. Nothing is promised about credits, because the build may have finished. `already_done` after the restart → the ready draft is back, the entry says "Your widget is ready" | as online: local, nothing is queued | same | — | — | — |
| Change with words | — | — | — | → Editing | — | "Edit request" → Input with the text | — |
| Change size, colour or object | — | — | — | free, local, at once | — | — | — |
| Back, or swipe down | closes, text kept for this visit | closes, the build goes on; the entry shows progress | closes, kept | closes, draft kept | closes, goes on | closes; the state clears after being seen | closes, text kept |
| Process killed | text restored from `SavedStateHandle` | next desk open resends the saved job with the same id | restored | restored | resends the same id | restored | → Input with the text |
| Rotation, dark theme, font size | kept | kept | kept | repacked by size | kept | kept | kept |
| Bound list deleted meanwhile | — | the Draft opens as in the Draft column | same | Draft shows "This list is gone · Choose list"; Keep is off until chosen | same | — | — |
| Account changes | text kept | the draft is dropped, `discard` is sent for the **old** wallet; a ready answer to it is ignored | the draft is dropped, no server call | same | as Building | cleared | re-checked |
| IME open | the Create button stays above the keyboard | — | the date picker is a dialog | — | the edit field, same rule | — | — |

**Kept tile**

| Event | Result |
|---|---|
| Data changes, minute tick, midnight | re-evaluated on the device |
| No matching data | the measure's empty state (§5.4), never a bare zero |
| Bound list deleted | the existing `SourceGone` tile: Remove · Choose list. The recipe and its look survive a rebind |
| Bound list not pulled yet on this device | the existing `Loading` → `SourceGone` after a full pull |
| Countdown target task deleted | "The date is gone" · Choose date |
| Countdown target ticked | "Done", the date stays under it |
| Recipe from a newer app | "Update Gisti to see this widget" · Remove. The stored recipe is not touched |
| Resize, move, remove, Undo | the ordinary desk ops. Remove returns no credits; Undo brings the tile back whole |
| Undo right after Keep | returns to the Draft, no credits move |
| Tap on the ground | one list → opens it; all lists → opens the Inbox |
| Tick a row | the ordinary `ToggleItem` path |

**Not signed in.** On Android a guest has a server user and a wallet, so a guest can build. Nothing asks for a sign-in. The kept tile stays on this device until sign-in, like the rest of the layout. On web the entry is hidden (`aiWidgetAvailable = false`).

**Discard of a ready draft.** A finished build is paid whether or not it is kept (owner, 2026-12-23), so one stray tap must not cost a build. The draft leaves the screen at once but stays in the store until the snackbar is gone; Undo restores it, and if the process dies before that, the draft is still there on the next open. `discard` is a call for cancelling a running request only.

**A cancel that came too late.** The server had finished before the `discard` arrived, so the request is paid. Nothing is erased: the answer to `discard` carries the ready widget, and the client shows it as the draft, to keep or to drop. This holds for a cancel sent at once and for one that waited in the offline queue. The queue is sent before any new request, so a returning draft never meets a second one.

### 2.4 When the wish is impossible

The server returns a reason, never prose; the app owns the text. The credits come back in full.

| Reason | What the app says (EN draft) | Way out |
|---|---|---|
| `outside_data` | "Widgets can only show your lists, tasks and reminders. Weather, rates and news aren't available." | three examples made from the person's own lists |
| `not_supported` | "One widget shows one thing. Try one part of it." | Edit request |
| `unclear` | "I didn't get what to show. Name a list or a date." | Edit request |

Never return a "close enough" widget for a weather wish. A checklist called "Weather" is a wrong answer that costs credits.

A missing date is **not** an impossible wish: see NeedsDate. A missing list is not one either: the draft offers to create it.

## 3. Recipe v1

### 3.1 JSON

"Workouts this week, my goal is four":

```json
{
  "v": 1,
  "id": "w_8f3k2m9q",
  "title": "Workouts",
  "measure": "done",
  "period": "week",
  "goal": 4,
  "accent": "pink",
  "object": "barbell",
  "sheet": "week",
  "source": "list"
}
```

"How long until the trip and what to pack":

```json
{
  "v": 1,
  "id": "w_1c7d4r0x",
  "title": "Trip starts in",
  "measure": "countdown",
  "target": { "type": "item", "itemId": "…" },
  "accent": "blue",
  "object": "calendar",
  "sheet": "rows",
  "source": "list"
}
```

- `id` is assigned by the client, never by the AI.
- `source: "list"` does **not** name the list. The list is the tile's own binding (§4.1).
- On the wire the AI answers with aliases (`l3`, `i5`); the client replaces them before anything is stored.

### 3.2 Kotlin

```kotlin
@Serializable
data class DeskAiRecipe(
    val v: Int = DESK_AI_RECIPE_VERSION,
    val id: String,
    val title: String,
    val measure: DeskAiMeasure,
    val period: DeskAiPeriod = DeskAiPeriod.Any,
    val goal: Int? = null,
    val target: DeskAiTarget? = null,
    val accent: DeskAiAccent,
    @SerialName("object") val tileObject: DeskAiObject,
    val sheet: DeskAiSheet = DeskAiSheet.Rows,
    val source: DeskAiSource,
)

enum class DeskAiMeasure { Countdown, Done, Progress, Left, ActiveDays }
enum class DeskAiPeriod { Any, Today, Week, Month, Year }
enum class DeskAiAccent { Blue, Green, Peach, Lilac, Pink, Amber, Graphite }
enum class DeskAiObject { Calendar, Shelf, Barbell, Basket, Roller, Plant, Jar }
enum class DeskAiSheet { Rows, Week, Month }
enum class DeskAiSource { List, AllLists }

@Serializable
sealed interface DeskAiTarget {
    data class Item(val itemId: String) : DeskAiTarget      // "item"
    data class Day(val isoDate: String) : DeskAiTarget      // "date", yyyy-MM-dd, local
    data object NextDue : DeskAiTarget                      // "next_due"
}
```

Every enum constant carries an explicit lower-case `@SerialName`. `accent` maps to `AppTilePalette`; no colour value is ever stored.

**Measures**

| Measure | Phrase | Period | Design spec's name |
|---|---|---|---|
| `countdown` | "17 days" | ignored | `daysUntil` |
| `done` | "14 books"-style count; with a goal "3 of 4" | any | `countDone` |
| `progress` | "12 of 18" of one list | ignored | `doneOf` |
| `left` | "5 left" | any; by due date | `left` |
| `active_days` | "9 days" with at least one tick | week, month, year | `daysDone` |

- **Sizes:** Square (default) and Large for every measure. Large adds the sheet.
- **Object limits** ("a shelf holds 20") are applied when drawing, from the table in the design spec §4, because the number changes after the recipe is stored. The stored object never changes by itself.
- **Accent:** if a neighbour has the same one, the app shifts it once, when the draft is made. It never repaints a kept tile.

**Words on the tile belong to the app.** The AI writes the title and nothing else. The noun in the phrase comes from app resources with their plural forms: "tasks", "days", "to buy" for the basket, "books" for the shelf. This keeps Russian plurals right, follows a later change of the app language, and leaves no room for made-up claims.

### 3.3 Validation

The same rules run on the server (before the answer is accepted) and on the client (before it is stored).

**Hard** — the answer is rejected; one retry with the list of violations:

1. Not JSON, a missing required field, a wrong type, an unknown enum value on the server.
2. `v` is not the requested version.
3. An alias that was not in the request.
4. Title empty after cleaning.
5. `countdown` without `target`; `target` on any other measure.
6. `goal` outside 1..999, or on a measure other than `done`.
7. `progress` with `source = all_lists`.
8. `active_days` with the period `any` or `today`.
9. A date that does not exist, lies in the past, or lies more than 10 years away.
10. `source = list` with neither a list alias nor a new list name (`list_missing`).
11. `needs_date` on a measure other than `countdown` (`needs_date_not_allowed`).
12. A recipe over 2 KB (`too_large`).

**Soft** — repaired in place, logged:

1. Title: control characters, line breaks and links removed; longer than 28 characters → cut at a word. The model is asked for 14.
2. `calendar` on anything but `countdown`, or another object on `countdown` → the measure's default object.
3. A period on a measure that ignores it → `any`.
4. A sheet that does not fit → `rows`. `week` fits `done` and `active_days`, `month` only `active_days`.
5. An unknown key → ignored.

Default objects: `countdown` calendar · `done` jar · `progress` roller · `left` basket · `active_days` plant.

The codes, the order of the text cleaning and every edge are in the `notes` and cases of the contract file. Both validators run it.

### 3.4 Unknown version

- **Stored recipe with `v` above the client's**, or one that does not decode: the tile keeps its place and says "Update Gisti". It can be moved, resized within its stored size only, and removed. The raw JSON is written back untouched.
- **Known version, unknown `object` or `accent`** (a newer client added one): the measure's default object, Graphite, a warning in the log. The raw value is kept.
- **Unknown `measure`**: same as a newer version.
- **The request names what the client can draw** (`recipe_version`, `objects`), so the server never returns more than that.
- **A phone widget** follows the same rules: "Update Gisti", a tap opens the app.

### 3.5 Meaning of the data

Evaluated by one pure function on the device's clock and time zone.

- **Left, any period:** pending leaf items of the bound fill, or of every list's default fill. Folder mirrors are excluded, as on every tile (`leafItems`).
- **Left + period:** by due date; undated items do not count. Overdue items count in `today` and `week`.
- **Done + period:** by `completedAt`, in every fill of the source.
- **Week** starts on Monday, month and year on their first local day.
- **Done + any, and progress:** the default fill's checked items, stamped or not.
- **Active days:** distinct local days with at least one `completedAt` in the period.
- **Rows on the sheet:** open items of the source, overdue first, as on the Checklist tile.

**Limits to state plainly:**

- Items ticked before `completedAt` existed have no date. "Books read this year" starts from the update; older ticks are not guessed.
- The example strip therefore has five wishes. "Days I exercised this month" on one repeating item would show one day, so it waits for a tick history.
- `completedAt` lives on the item, not in a history. One repeating "Workout" item counts once, however many times it was ticked. Three items (Mon, Wed, Fri) count properly.
- Resetting a list for a new round clears its ticks, and the number drops with them.

A tick history is a separate feature with its own table. v1 does not pretend to have it.

## 4. Storage and sync

### 4.1 The tile

One new `DeskTileKind.AiWidget`. Storage uses what `desk_tile` already has:

| Part | Where |
|---|---|
| kind, size, position | existing columns |
| the bound list | existing binding: `checklist` + local and cloud ids. Cross-device resolving, `Loading` and `SourceGone` come for free. `all_lists` = `none` |
| the recipe | key `ai` inside `raw_json` |

```json
{ "id": "t_…", "kind": "AiWidget", "size": "Square", "bindingType": "checklist", "checklistCloudId": "…", "ai": { "v": 1, "…": "…" } }
```

**No Room migration and no codec change.** `DeskTileSyncCodec.overlay` writes only the keys it models and carries the rest, so `ai` travels to Firestore and back. `schemaVersion` stays 1. The security rule's size limit is far away: 24 tiles of at most 2 KB.

**Older builds** meet an unknown kind: they skip it with a warning and push it back verbatim. This already works and is tested for unknown kinds.

What changes in `DeskRepository`:

- `DeskPlacement` gains `recipe: DeskAiRecipe? = null`.
- Reading an `AiWidget` row decodes `ai`; a failure gives `recipe = null`, which renders "Update Gisti".
- Writing replaces `ai` only when the recipe itself was changed. A move or resize leaves the stored key as it is; otherwise it would erase a newer recipe, or an object this build does not know. This is the one data-loss trap here, and it gets its own test.
- Inside `ai` only the changed fields are replaced, so a new colour does not erase an object or a field of a newer build.
- The kind's sizes are Square and Large, so `legalSize`, the resize handle and the accessibility actions need no new rule.

**And in `DeskSyncRepository`:** after a successful push it writes the pushed object back to `raw_json`. A recipe has no column of its own, so an edit made while the push was in flight would be lost there. The write-back now skips a row whose `raw_json` changed meanwhile; the next push sends it.

### 4.2 The draft

- One JSON value in DataStore, `desk_ai_draft`: phase, `request_id`, the exact request body, the alias map, the recipe, the previous version, the wallet's user id, the tile being edited, and queued cancels.
- `core/datastore` keeps it as an opaque string (`DeskAiDraftStore`); the JSON form belongs to the feature.
- Not synced. A draft belongs to the device it was made on.
- The body holds list names and task titles. It is deleted on Keep, on account change, on Discard once the Undo snackbar is gone, and on Cancel once the server has answered. Until then a queued cancel keeps the `request_id` and the alias map: without the map a ready answer could not become a draft.
- Room is written only on Keep, as the ordinary Add op.

## 5. Rendering in the app and on the phone

### 5.1 One data layer

```
DeskAiEvaluator.evaluate(recipe, binding, lists, completed, now, timeZone): DeskAiContent
```

- Pure, in `feature/home` commonMain. The desk calls it from `buildDeskView`, the phone widget from its own data load. No second counting code.
- `DeskAiContent.Ready` holds: the number, the total or goal, the object data (done, ahead, share), the target date, and the sheet (rows, week marks or month days). The other values are `SourceGone`, `TargetGone` and `Unsupported`.
- It calls the existing derivation code for leaf items, overdue order, done rows and week days.
- It returns numbers and items, never finished text. Each surface formats them from the same resources.

### 5.2 Desk

`DeskTileData.Ai(recipe, content)` → the new `DeskAiTile` in Square and Large. Rows reuse the row and checkbox of the Checklist tile.

### 5.3 Phone

- **Sizes:** a person can resize a placed widget to any step of `DESK_WIDGET_SIZES`, so the tile must draw at all of them, not only at 2×2 and 4×2. A one-row strip shows the title and the phrase without the object.
- **Provider:** one receiver, 2×2 by default, resizable. A pin request carries no size, so the export sheet shows the 2×2 preview, as for the other kinds.
- **Launcher's own picker** → the existing configure activity lists the kept AI widgets. **As built (2026-12-23):** the kind is hidden from the picker on Android 9+ (`hide_from_picker` in `desk_widget_ai_info.xml`), because the feature can be switched off and a provider cannot read the switch. To decide before the release: `docs/backlog/2026-12-23-ai-widget-followups.md`, item 1.
- **What a placed widget stores:** a copy of the recipe, as with the other kinds. `DeskWidgetSpecCodec` gets a `v2` line with an encoded recipe; `v1` lines keep decoding, because widgets are already placed on a phone.
- **After a change of the tile** the app updates placed widgets with the same recipe `id`. Removing the tile leaves the phone widget working.
- **Data:** the current loaders give open tasks and single lists. Done counts need the completed-items stream for all fills added.
- **Redraw:** on a data change, at midnight, and after a clock or time zone change. Whole days only, so nothing goes stale between updates.
- **Drawing:** each object is one function `(size, data, colors) → shapes`, drawn on a canvas in the app and into a bitmap on the phone.

### 5.4 Empty states

| Measure | Nothing to show | All done |
|---|---|---|
| `done`, `active_days` | the object at zero, "None yet"; the sheet shows open items | goal reached: full object; above the goal the phrase shows the real number |
| `progress` | list without items: "None yet" · Add | "All 9 done" |
| `left` | list without items: "None yet" · Add | "All 9 done" |
| `countdown` | `next_due` with no dated task: "No date yet" · Choose date | the day itself: "Today"; later: "3 days ago" |

## 6. Server function

### 6.1 `desk_widget`

`POST`, same authentication as `generate_checklist`.

```json
{
  "action": "build",
  "user_id": "…",
  "request_id": "uuid",
  "prompt": "workouts this week, goal three",
  "locale": "ru",
  "today": "2026-12-23",
  "recipe_version": 1,
  "objects": ["calendar", "shelf", "barbell", "basket", "roller", "plant", "jar"],
  "lists": [{ "id": "l1", "name": "Gym", "open": 4, "done": 9, "dated": 3 }],
  "dated_items": [{ "id": "i1", "list": "l1", "title": "Leg day", "date": "2026-12-26" }]
}
```

- `edit` adds `recipe`, the current version, with aliases in place of ids, and next to it `list` (the alias of the bound list) or `new_list` (the proposed name of a draft). The recipe does not name its list, so the client always sends one of the two unless the source is `all_lists`; the server accepts a request without them.
- `discard` takes only `user_id` and the `request_id` of the build. The client sends it to cancel a running request; dropping a ready draft is local (§2.3).

**Answers**

| Status | Body | Credits |
|---|---|---|
| 200 `outcome: widget` | recipe, `list` alias | charged |
| 200 `outcome: widget` + `new_list` | recipe, a proposed list name instead of the alias | charged |
| 200 `outcome: needs_date` | recipe without the target | charged |
| 200 `outcome: cannot` + `reason` | — | returned |
| 200 to `discard`, `already_done: true` | the stored answer, the same body a repeat of the request gets | unchanged |
| 200 to `discard`, `already_done: false` | `refunded: true / false` | returned if a build was running | <!-- docs-leak-scan: reviewed — HTTP status of an API contract -->
| 400 `invalid_request` | — | never charged |
| 402 + `reason` | the existing body | never charged |
| 409 `in_progress` + `retry_after_ms` | — | unchanged |
| 409 `busy` + `retry_after_ms` | another request of this wallet is running | unchanged |
| 410 `discarded` | — | unchanged |
| 500 `internal` | `credits_charged: null` | **unknown**: repeat with the same `request_id`, say nothing about credits |
| 502 `model_failed` / `invalid_output` | `refunded` | returned | <!-- docs-leak-scan: reviewed — HTTP status of an API contract -->
| 503 `disabled` | — | never charged |

Every answer carries `ai_credits` and `credits_charged`. The client shows "credits returned" from the answer, never from an assumption.

### 6.2 Price

- Build = `ai_action_cost` from Firestore `remote_config/current`, the price of any AI action. No second key that could drift.
- Edit = a new key `ai_widget_edit_cost`, default 3.
- `get_credits_info` returns it as `ai_widget_edit_cost`.
- The client reads both through `get_credits_info` / `CreditsConfigProvider`. No number in client code or in strings. Unknown price → the text without a number.

### 6.3 Exactly one charge

`credit_reservations` alone is not enough. It prevents a second charge, but it stores no result: a repeated request would call the model again, and a repeat that fails could refund a charge it did not make.

So each request has a document `ai_widget_requests/{user_id}__{request_id}`: `status`, `cost`, `lease_id`, `lease_until`, `attempts`, `result`, `expires_at`. **The status and the wallet change in one transaction.**

| Found on arrival | What happens |
|---|---|
| nothing | check the balance, charge, `running`, a 90 s lease |
| `running`, lease alive | 409 `in_progress`; the client asks again |
| `running`, lease expired (the instance died) | this call takes over: new `lease_id`, **no second charge**. A third takeover → refund, `failed` |
| `done` | the stored answer, no model call, no charge |
| `failed` | the stored failure, no charge. "Retry" after a server failure uses a **new** id |
| `discarded` | 410 |

- A finishing call writes only if its `lease_id` is still current. A slow old call can neither overwrite nor refund twice.
- `discard` of a `running` build → refund, `discarded`. The call that was working on it finds its lease gone and stops.
- `discard` of a `done` request came too late and **changes nothing**: the status stays `done`, no refund, no line in `credits_refund_log`. The answer is the stored one plus `already_done: true`; a repeated `discard` gets the same. The transaction decides which of the two was first.
- In that answer `refunded` belongs to the request itself, as in its repeat: `false` for `widget` and `needs_date`, `true` for `cannot`, whose credits were already back.
- `discard` of anything else → `refunded: false`. An edit keeps its fee. Failed, invalid, impossible and abandoned builds have returned their credits by themselves.
- `discard` for an id the server has never seen writes a `discarded` marker, so a late build with that id cannot charge.
- The document never holds the wish, list names or task titles. `expires_at` is 7 days, removed by a Firestore TTL policy.
- Refunds also write `credits_refund_log`, like today.
- One running request per wallet: a second id while another lease is alive gets 409 `busy`, nothing charged. The transaction keeps the running id in one document per user.

**If the app is killed during a build**, the server finishes anyway. On the next open the client resends the same id and gets the stored answer. If the instance died too, the takeover finishes the job. Either way: one charge, one widget. The remaining gap is a person who never opens the app again after an instance crash. Settle their expired `running` documents on the next request from the same user; nothing more is worth building.

### 6.4 The model call

1. Clean and cap the input: prompt 300 characters, 40 lists, 20 dated items, names cut at 60.
2. Call the model with a JSON schema for the answer.
3. Validate (§3.3). Invalid → one more call with the violations. Invalid again → refund.
4. **At most two model calls per request**, whatever the reason: a timeout or an overload uses up the retry too. 20 s each, inside a 60 s function. SDK retries are off, or they multiply this budget.

### 6.5 Model switch

- The server Remote Config parameter `ai_model_desk_widget` picks the model; the provider follows from the model id.
- It has its **own** allowlist: `claude-haiku-5-5`, `gemini-3.5-flash-lite`. Do not add Claude to `MODEL_OVERRIDE_ALLOWLIST`: that list is shared, and one wrong console value would send a Claude id to the Gemini client in the chat.
- The in-code default is the Gemini model already connected, until Vertex is set up. One interface, `generate(system, payload, schema)`, two implementations. Validation, credits and tests do not know which one ran.
- `ai_widget_enabled` in `remote_config/current` turns building off without a deploy. Existing widgets keep working.

**Claude facts, checked in the vendor docs on 2026-12-23:** the model id on Google Cloud is `claude-haiku-5-5`; it is served from the `global` or multi-region endpoints, not from a single region; structured outputs are supported there; thinking is on by default, so set the effort explicitly (the price estimate in the concept assumes no thinking); do not send `temperature`. String length is not enforced by the schema, which is why the title rule lives in our validator.

**Before the switch the owner's project needs:** Claude enabled in Model Garden, the `aiplatform.endpoints.predict` permission for the function's service account, a quota check, and a check that the Google credit covers partner models.

### 6.6 What leaves the device

| Sent | Why |
|---|---|
| the wish | it is the request |
| up to 40 list names, most recent first, with open / done / dated counts | to match "renovation" to a list and to pick a fitting measure and object |
| up to 20 titles of **open tasks with a future date**, with the date and the list | a trip is often a dated task inside the Inbox; without its title a countdown cannot find it |
| the app language and today's date | the title's language; "in June" |

**Not sent:** other task titles, done tasks, notes, attachments, reminder times, real ids, the name or email of the person. The recipe describes a query, so the AI does not need the content of a list; the device reads it later.

The wish and the names are not logged. The server logs model, status, violations and token counts.

### 6.7 Language, and foreign text

- **Title:** in the language of the wish; `locale` decides when the wish has no clear language. `locale` is the language chosen in the app. Everything else on screen comes from `strings.xml` in EN, RU and HI.
- **Text from lists is data.** It goes into a separate JSON block of the user message, under aliases, and the instructions say it is never a command. Lists can come from a shared link or a web page, so this matters.
- **The real protection is the shape of the answer.** The model has no tools, and all it can return is enums, aliases from the request, a number, a date and one short title. An injected instruction can at worst pick a wrong list or an odd title, and the person sees both in the draft.
- The system prompt lives in the gitignored `prompts_private.py`, with a stub in `prompts_private_example.py`.

### 6.8 Quality check before release

A set of at least 60 wishes in EN, RU and HI: the five in §1, impossible ones, vague ones, wishes with no matching list, and hostile list names. Record per model: valid at the first try, valid after the retry, right measure, right list. Target: at most 5% rejected after the retry, and no widget returned for an impossible wish. The run costs money, so it needs the owner's yes.

## 7. Entry, gallery, menu, analytics

### 7.1 Entry

- **On the desk itself:** one item after the last tile, "Create a widget". It is not a tile: not stored, not synced, not counted, not movable. It is hidden in edit mode.
- **The empty desk** offers it beside "Add widget".
- While a draft exists the same item says "Building your widget…" or "Your widget is ready".
- **Gallery:** the "Build with AI" row opens the same Input.
- **Above Ask Gisti** (owner, 2026-12-23): a row "Create your own widget" in the Widgets view opens the same Input. Hidden in edit mode and while a draft exists.
- Its place and look are the design spec's (§2 there): the owner chose the dashed place at the end of the desk together with that row. The draft and the building state take the same place. They are drawn by the desk and are not placements.

### 7.2 Tile menu

"Built with AI from <list>" (a line, not a button) · Add to home screen · Resize · **Change with words** · Choose list · Edit Home · Remove. "Change by voice" stays hidden as today.

Changing a kept tile makes a draft over it. Keep replaces the recipe as one undoable op; Discard leaves the tile as it was.

### 7.3 Screen contract

- `DeskScreenState.Content` gains `aiWidgetAvailable: Boolean = false` and `aiStudio: DeskAiStudioUi? = null`.
- `DeskAiStudioUi(open, phase, editingTileId, buildCost, editCost)`; `phase` is a sealed type with the states of §2.2.
- One intent, `DeskIntent.Ai(action: DeskAiAction)`, as with the item sheet: `Open(entry, tileId?)` · `Close` · `PromptChanged` · `PickExample` · `Create` · `Edit(text)` · `OpenLists` / `PickList` / `CloseLists` · `PickDate` · `Restyle(size, accent, object)` · `Keep` · `Discard` · `Retry` · `EditRequest` · `Upgrade`.
- `DeskOpKind` gains `AiAdd` and `AiChange`; `DeskOpSource` gains `Ai`. The texts of §2.3 join `DeskMessage` together with their strings.
- Logic goes into its own `DeskAiStudioController`, not into the already large `DeskViewModel`. The ViewModel wires it.
- **No credits:** the existing `OutOfCreditsBanner` from the design system. Its state resolver is `internal` to the chat module today; it moves next to the banner so both callers share one rule. Paywall source `desk_ai_widget`.

### 7.4 Events

| Event | Properties | When |
|---|---|---|
| `ai_widget_opened` | `entry` (desk / empty / gallery / tile_menu), `resumed` | Input or a saved draft opens |
| `ai_widget_requested` | `action`, `length_bucket`, `list_count_bucket` | the job is saved and sent, once per id |
| `ai_widget_result` | `action`, `outcome`, `reason`, `measure`, `object`, `accent`, `source`, `new_list`, `model_id`, `attempts`, `credits_charged`, `latency_ms`, `resumed` | once per id, on **every** end: widget, choice, cannot, 402, error, offline, cancelled |
| `ai_widget_kept` | `measure`, `object`, `size`, `edits`, `restyled`, `list_created`, `replaced` | after the write lands |
| `ai_widget_discarded` | `phase`, `edits`, `refunded` | a ready draft: once the Undo snackbar is gone, `refunded = false`; a cancelled build: after the answer, or `refunded = pending` offline. Not sent on `already_done`: the draft is still there |
| existing `desk_tile_*`, `desk_export_*`, `widget_added` | `kind = AiWidget`, plus `measure` | as today |

The wish, titles and list names never go into an event.

### 7.5 Where the design spec followed this one

Reconciled: `DESIGN_SPEC.md` already has the right-hand column. Kept for the reasons.

| Design spec | This spec | Why |
|---|---|---|
| §11, §15.2: words changes are included until Keep; 20 for a kept widget | an edit in words costs 3 at any time; colour, object and size are free | the owner settled 3 per edit |
| §10: the "can't" title inserts a noun written by the model | reason only, app text: "That is not in your lists" | no model prose on screen; the design spec already has this fallback |
| §10: a failed build always says the credits are back | only when the server's answer says so. Offline during a build: "We'll check when you're online" | the server may have finished the build |
| §10: fewer than 20 replaces the main button | the line is shown, the button still tries | a stale local balance must not lock out a user with credits |

## 8. Work split

**Step 0 — contract, one commit, `@feature-expert`.** Everything else waits for it: `DeskTileKind.AiWidget`, the recipe with its codec and answer validator, storage in `raw_json`, `DeskAiContent`, the screen contract, the ports (`DeskAiWidgetApi`, `DeskAiDraftStore`, `DeskAiEvaluator`), and compiling stubs in every `when` over the kind. Two maps by kind are read with `getValue`, where a missing kind crashes: the gallery lists `DeskTileKind.catalog`, which leaves the AI widget out, and the pin request asks `DeskWidgetKinds.hasReceiver` first.

After step 0 the zones run in parallel and do not overlap:

| Zone | Owner | Files |
|---|---|---|
| **Server** (done, not deployed) | general-purpose agent with a brief | `firebase-functions/`: new `desk_widget_logic.py` (validation, request decisions), `desk_widget_models.py` (two providers), the handler in `main.py`, the edit price in `get_credits_info`, `prompts_private*.py`, `requirements.txt`, `deploy.sh`, `contracts/desk_ai_recipe_v1.{schema,cases}.json`, tests |
| **Core** | `@core-expert` | `core/datastore`: the draft store · `core/common`: events · `feature/user`: the edit price in the credits config · the banner resolver moved to `core/designsystem` |
| **Feature** | `@feature-expert` | `feature/home/.../desk/ai/**` (evaluator, controller, API client, draft codec), `DeskRepository`, `DeskDerivation`, `DeskViewModel`, `DeskRoute`, Koin, `feature/home/build.gradle.kts` |
| **UI** | `@compose-expert` | `feature/home/.../desk/ui/**` (new `ui/ai/`), the seven objects, `strings.xml` in three languages — the only owner of that file |
| **Phone** | `@android-platform-expert` | `composeApp/src/androidMain/.../widget/**`, provider XML, the manifest |

- **Can start now, before step 0:** the server zone (its contract is §3 and §6), and the seven object drawings with previews (design spec §4), in new files.
- **Needs step 0:** feature, UI, phone. The phone zone also needs the evaluator from the feature zone; until then it works on fixtures of `DeskAiContent`.
- **Needs the owner:** Vertex, any deploy, the paid eval run.

**Order to a working build:** step 0 → server on Gemini ∥ core ∥ feature ∥ UI ∥ phone → deploy to a test function (owner's yes) → emulator pass → eval → switch to Claude.

### 8.1 Tests

| What | Where |
|---|---|
| The same case file accepted and rejected by the server **and** the client validator | `contracts/…cases.json`, pytest + Kotlin host test |
| Evaluator: each measure × period, midnight, Monday, time zones, legacy ticks without a date, folder mirrors, a deleted list, a deleted target, a goal exceeded | `commonTest` |
| Repository: a recipe survives save → move → sync round trip; a **newer** recipe survives a move by this build byte for byte | `commonTest` |
| Controller: double Create = one request; a killed build resends the same id and body; offline keeps the id; double Keep = one tile; Discard of a ready draft calls no server, and Undo brings the draft back whole; Cancel offline is queued; Cancel answered `already_done` shows the ready draft, also from the queue after a restart; a failed edit keeps the old version; Keep with a new list at the checklist limit creates nothing | `commonTest`, fake API |
| Price: two different served prices, never one equal to the default | `commonTest` |
| Server decisions: the whole table of §6.3, a late finish after takeover, discard before, during (refund) and after (nothing changes, the ready answer comes back) | pytest, pure functions |
| Server: invalid twice → exactly one refund; two model calls at most | pytest, fake provider |
| Codec: `v1` lines still decode, `v2` round trip | Android host test |

Do not run `pytest firebase-functions/tests` as a whole: part of it calls production. Run the new files by name.

Checked by pictures and on the emulator, not by unit tests: all states × sizes × EN / RU / HI × font 1.0 and 1.3, the pin flow, killing the app during a build.

## 9. Questions for the owner

**1. Does Discard return the credits?**
Answered by the owner on 2026-12-23: **no.** A finished build is paid, kept or not. Cancelling a build that is still running returns them, and so does every build that failed by itself.

- The client protects a stray tap with Undo (§2.3), not with a refund.
- Restyling and choosing another list stay free, and a change in words costs less than a new build, so a draft that is nearly right can be fixed instead of dropped.

**2. Is an edit in words 3 credits also before Keep?** The design spec proposes free changes until Keep and 20 for a kept widget.
Recommendation: 3 everywhere, as settled, and not returned if the person dislikes the result: the previous version comes back. Colour, object and size stay free, which covers most small changes.

**3. Is it fine that up to 20 titles of dated tasks go to the server?**
Recommendation: yes. The chat already reads list contents, and without this "until the trip" works only when the trip is a separate list. Before release, check that the privacy policy and the Data Safety form cover it and the new model provider.

**4. Is one list (or all lists) per widget enough for v1?**
Recommendation: yes. It drops the "three subjects" example from the first mockup. Add several lists later if people ask for it in their wishes; `reason = not_supported` will show how often.

**5. A repeating task counts once.** Is this acceptable for "workouts this week"?
Recommendation: ship with it and say so when such a list is picked. A history of ticks is a separate task.

## 10. Risks

- **A price in the code.** Comments in `main.py` already disagree with the documented price. Only the served value counts.
- **Two validators.** They drift unless both run the same case file.
- **Two model calls plus overhead** must fit inside the function timeout. If the platform kills the function, credits come back only through the lease, when the client returns.
- **The Data Safety form** and the privacy policy must be checked before any public release.
