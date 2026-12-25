# Design refresh, wave 2: every mock screen in the app

**Статус:** Done

## Task

The owner checked the first wave and found that many mock screens never reached the code (calendar, project, settings, the AI
call and others). Wave 2 moves every board, except the Premium screen, which the owner handles separately. New requests from the canvas
comments ride along: project colour and emoji, one pinned way to add a task, a readable chat start, a better composer.

Plan and contracts: [WAVE2.md](../designs/design-refresh-2026-12-24/WAVE2.md). First wave:
[archive](../archive/design-refresh-2026-12-24.md).

## Order of work

1. Data (project colour, emoji, moving yesterday's leftovers), call screen, mascot and shared components, design of the new parts.
2. Morning notification, photo and voice capture, projects and project screen, calendar and My day, Overview, chat, task card.
3. Inbox cards, empty permission states, screenshots, gate.

## Found along the way, not fixed here

- `CalendarViewModel.formatDayLabel` reads the UTC midnight of a day in the local zone, so west of UTC the classic layout's day
  header names the day before. The label is also always English. Older than this branch; the new week view does not use it.

## Log iteracii

- 2026-12-25: board-by-board table written; the first four work streams started.
- 2026-12-25, design-expert: spec of the new parts (WAVE2-NEW.md) -> done.
- 2026-12-25, feature-expert: AI call screen and its summary -> done. Left: Undo after the call, reminder time on the card.
- 2026-12-25, compose-expert: mascot, project marks, look sheet, icons, segmented progress -> done.
- 2026-12-25, feature-expert: photo, PDF, link and voice open a review screen before anything is saved -> done; the
  recorder now reports loudness, so the voice card can draw a wave (movement not checked on a phone).
- 2026-12-25, core-expert: project colour and emoji in Room, sync and repository, `CarryOverUseCase`, shared
  `ItemReminderWriter` -> done. Left: drop the old writer copy in `feature/home`.
- 2026-12-25: a full `:composeApp:testAndroidHostTest` run ran out of memory on the pinned capture shots and blocked the build
  queue. Agents now run only their own tests; the full run happens once at the end.
- 2026-12-25, feature-expert: Projects list and project screen (segmented progress, pinned plate, colour and emoji) -> done.
- 2026-12-25, android-platform-expert: morning summary notification with Move all, Undo and Open today -> done, unit tests only.
  At release: mark `push_action_tapped` as Inactive in Amplitude, like the other background push events.
- 2026-12-25, feature-expert: chat start, composer, Stop, offline and out-of-credits states, task card while typing -> done.
  No data for live dictation text, progress steps and follow-up hints, so they are left out.
- 2026-12-25, feature-expert: Undo and reminder time after the call, reminder goes to the exact new item -> started.
- 2026-12-25, feature-expert: Overview, settings, morning summary sheet, widget sheet -> done. The voice speed row waits for the
  call screen to store the speed (handed to the call agent).
- 2026-12-25, feature-expert: Calendar week and agenda, My day, evening wrap-up, night screen -> done. Left out: tasks without a
  time (a reminder always has one) and adding to a past empty day.
- 2026-12-25, feature-expert: one pinned way to add a task (pill -> dock with project, date, Ask Gisti), carried-over card,
  reminder question, notifications-off card, look of a project in the create form -> done. Four older tests followed the removed
  add row; the owner asked for that change.
- 2026-12-25, feature-expert: task card with one-tap dates, repeat and project -> done.
- 2026-12-25, feature-expert: the task card is wired into Inbox, Calendar, My day, the desk and the project screen; a check from the
  card writes to the list that owns the task -> done. The desk host has no picture and no test for its check and switch.
- 2026-12-25, feature-expert: undo after a call, reminder time on the call card, voice speed kept between calls, and two fixes in the
  chat tool dispatcher (reminder by fill item id; undo of an added item cancels its alarm) -> done, red tests first.
- 2026-12-25, main: checked the older screenshot goldens against HEAD; the pixel-identical ones are restored, the rest show the new design.
- 2026-12-25, feature-expert: a question from Gisti is plain text with large answer tiles (board ChatAsk) -> done. The input stays hidden
  while a question is open, as before; the mock shows it.
- 2026-12-25, core-expert: `origin/master` merged (one reminder limit, the web on React with the shared Kotlin store) -> done. Stop and
  "Save as a task" now live in `ChatSessionController`; `ItemReminderWriter` only adds analytics to `ReminderCoordinator`; web tokens
  accept eight project colours. Web UI keeps its offline text under a key of its own (`web_error_offline`).
- 2026-12-25, main: the owner picked mascot 2, the cloud with a tick for a tuft; the bitmaps behind `GistiCloud` are replaced.
- 2026-12-25, review of the whole branch (two readers): four defects confirmed in the code and sent to feature-expert -> started:
  items added from a photo to a weekly project have no weekday and stay invisible; a date dismissed in the chat draft also
  switches off the date of the next draft; the next-task card in Inbox ignores the chosen project colour; moving overdue tasks
  skips the free reminder limit.
  At release: add the morning summary and the project colour and emoji to the feature list the assistant reads (rule ai-chat), then redeploy the functions.
- 2026-12-25, feature-expert: the four review defects fixed, red tests first -> done. The weekday rule is one function
  (`Checklist.weekdayForNewTask`), also used by the chat, the call and My day; the carry-over limit is one function
  (`CarryOverUseCase.fitsReminderLimit`), all or nothing. Left for later, older than this branch: "Share" into a weekly list
  (`AddToChecklistPickerViewModel`) has the same weekday gap. Desk tiles and launcher widgets still colour a project by its id,
  not by the chosen colour.
- 2026-12-25, main: `origin/master` merged again, now without wasmJs and the Compose web app. The emoji font wrapper went with it;
  only `lastEmoji` stays (`LastEmoji.kt`). All recorded screens are pixel-identical after the merge.

## Выводы

Every board of the mock except Premium is in the app, with the mascot the owner picked. Decisions:
[ADR](../decisions/2026-12-25-design-refresh-wave2-pinned-add-project-look.md).

Checked by unit tests and screenshots only. Not checked on a phone: the whole second wave, "Stop" in the middle of an answer
followed by a new question, the morning summary for a Premium user with the app unloaded, and the evening screen at the free limit
(paywall, then back).

At release:

1. Update the name of the bottom line, and add the morning summary and the project colour and emoji to both feature lists the
   assistant reads (rule ai-chat), then redeploy the functions.
2. Mark `push_action_tapped` as Inactive in Amplitude.
3. Show the new Hindi strings to a native speaker.

Leftovers: [backlog](../backlog/2026-12-25-project-colour-and-weekday-leftovers.md).
