# Design refresh, wave 2: every mock screen in the app

Owner, 2026-12-25: the first wave left many mock screens out of the code. Wave 2 moves all of them. `SPEC.md` (wave 1) stays
valid; where the two disagree, this file wins. Pictures: `shots/<Board>.png` (390 dp wide, @2x, local only).

**Out of scope (owner, 2026-12-25): the Premium screen (board `Pro`).** `feature/paywall` is not edited. Buttons that lead to
Premium open the existing paywall through the existing route.

Rules for every stage: no function, gesture, a11y rule, analytics event or limit is lost. Limits come from Remote Config.
Strings only in `strings.xml` (EN, RU, HI, literal apostrophes). Colours only from the theme. No fake data: a line the app cannot
fill from real data is not drawn.

## Board by board

| Board | Where | What to do |
|---|---|---|
| Main, MyDay, AllDone, EmptyInbox, EmptyProject, EmptyDay, EmptyLists, Empty, Widgets, EmptyWidgets, Launcher | Home, launcher | In the app already (wave 1 and 1.28.0). Changes: pinned add bar, project marks |
| Calendar | `home/calendar` | New week view on compact width. The week grid stays for wide screens |
| Lists | `home/projects` | New cards |
| ListOpen | `home/detail` | New header, progress and one list; pinned add bar |
| TaskSheet, Compose | `home/itemsheet` | New task card with due tiles |
| Profile, Guest | `composeApp/navigation/OverviewScreen` | Large title, sync line, plan card, grouped rows |
| Call | `feature/voicecall` | Dark blue call screen with the mascot, large captions, action cards |
| Answer | `feature/voicecall` summary | "Call ended" with what changed, undo where the app can undo |
| Voice | dictation | Scrim, live text with marked dates, mascot, one confirm button |
| Scan | `feature/analyze` result | Item chips, duplicates crossed out, "Add N to <project>" |
| Morning | Inbox | "N things stayed from yesterday": Move to today / Choose |
| WrapUp, Night | My day, evening | "Move what's left": Tomorrow / Someday / Drop; then "Good night" |
| Push | `retention` digest | One morning notification with "Move all" and "Open today"; time chosen in Overview |
| Perm, First | Inbox after the first dated task | Ask before the system dialog, only when the permission is missing |
| Denied | Inbox | "Notifications are off": Open settings / Add widget |
| AddWidget | Overview, Denied | Sheet with a preview; uses the existing `DeskWidgetPinner` |
| Offline, NoCredits | chat | The question is kept, "Try again" / "Save as a task"; adding a task stays free |
| ChatNew, Chat, ChatThink, ChatAsk, ChatList, ChatMonday, Typing | chat | Wave 1, plus the new start screen, the new composer and the free "Add" card while typing |
| RussianLarge | all | Acceptance size: 320 RU, fontScale 1.3 |
| Pro | paywall | **Not now (owner)** |

## Contract: project colour and emoji

- `Checklist.colorIndex: Int? = null` (index in the project palette), `Checklist.emoji: String? = null` (one emoji). Both optional and
  independent. `null` means "the user did not choose".
- Stored in Room, synced (Android `toMap` and `toChecklistSyncData`, wasm actual), kept when an older client writes a document without
  the fields.
- `ChecklistRepository.updateChecklistAppearance(checklistId: Long, colorIndex: Int?, emoji: String?)`.
- `TodayReminderInfo` carries `colorIndex` and `emoji` of its project.
- Drawing: tabs show a mark ONLY when the user chose one (automatic dots in tabs were rejected by the owner). Cards, calendar and the
  project screen fall back to the stable colour by id.

## Contract: pinned add bar

One component for Inbox, My day, Calendar and the project screen. It never lies over the list: the list ends above it. On the
project screen the line "Ask Gisti about this list" is pinned together with it. Details: `WAVE2-NEW.md`.

## Mascot

The owner chose variant 2 on 2026-12-25: a blue cloud with a golden tick for a tuft. Bitmap poses `idle, listen, think, happy, sleep`
and `tiny` for sizes up to 40 dp, behind the `GistiCloud` API. Variant 1 (the cloud holds the tick) was the working choice until then.
