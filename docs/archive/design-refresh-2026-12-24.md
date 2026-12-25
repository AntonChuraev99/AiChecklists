# Design refresh: Inbox, Calendar, dock, AI chat

**Статус:** Done

Owner request (2026-12-24): refresh the design on top of the current one, not from scratch, then implement it.
Prototype and design system live in Claude Design (private links in project memory). Local reference for
implementers, not tracked: `docs/designs/design-refresh-2026-12-24/shots/*.png` (390x844 dp boards) and
`docs/designs/design-refresh-2026-12-24/source/Main.dc.html` (exact sizes, colours, copy, motion).

## Owner decisions

- Inbox stays the home screen. My day and Calendar share the Calendar tab. Navigation stays at the bottom.
- A cloud replaces the sparkle as Gisti's face and is the entry to the AI chat.
- The AI call button sits in the bottom line.
- No coloured dots next to projects and no pill chips for project tabs: plain text tabs with a count and an underline.
- The List / Widgets switch stays exactly as it looks in the shipped app.
- Input and AI chat are one conversation screen, not a small card with grey examples.
- Every main screen has a designed empty state.

## Rules that follow

1. Colour lives on large surfaces only (next-task card, widgets, project tiles, calendar blocks). Never as a dot or a side stripe.
2. The yellow marker `#FFE14D` marks only what Gisti recognised or changed.
3. One bottom line everywhere: cloud, text, mic, blue call button. Inside a project it stays, the tabs go away.
4. An empty screen is a clean sheet: the first row with a circle and a cursor, then faster ways to start.
5. Round check = task done. Square check = row selected in a list Gisti proposes.
6. Reuse v1/v2 components (`ItemDetailsSheet`, widgets, chat result cards); restyle, do not write thinner twins.

## Scope of this branch

Android + shared Compose code. wasm web is out (paused by the owner until the React move). No new server
endpoints, no prompt changes, no changes to limits or credits.

## Выводы

- Built as planned; the decision record is `docs/decisions/2026-12-24-design-refresh-cloud-one-page-chat.md`.
- When a dock becomes a page, list every parameter the dock received: the context label was lost silently, no test failed.
- An entry that "opens the same thing" still differs by keyboard, list and analytics source. Pass them explicitly.
- Every count of tasks must leave out folder rows; the rule now lives in three places (Inbox, My day, chat start).
- Checked by tests and screenshots, plus a clean start of the debug APK in a simulator. Gestures, keyboard motion and
  voice need a phone.
- With the release: update the bottom line's name in the server feature catalog and redeploy the functions that read it.

## Лог итераций

### Итерация 1 - 2026-12-24 - compose-expert: foundation (cloud, page tabs, next-task card, empty-sheet blocks, Ask pill) -> done, `971458df`

- The attach "+" left the Ask pill; it stays in the chat composer. Analytics no longer gets `source = pill_attach`.
- Palette has six project fills, not four: rose and amber were added.
- Release follow-up: the server feature catalog still names the bar "Ask Gisti or add a task". Update the wording and
  redeploy the functions that read it together with the release.

### Итерация 2 - 2026-12-24 - feature-expert: Inbox, My day, project page and empty screens -> done

- `NextTask.kt` picks the task, `MyDay.kt` plans the day, `ItemReminderWriter.kt` is the one reminder write shared by
  the item sheet and My day. The classic Today screen keeps its own look.
- Two empty-page tests of `InboxAddTaskRowTest` were replaced: the first row is now the only way to add on an empty page.
- The proposal to wire the project's "Photo" row to Analyze was wrong: that path only ticks existing items, so an empty
  project would have been charged for nothing. The row was dropped, see the backlog entry linked below.

### Итерация 3 - 2026-12-24 - compose-expert: AI chat as one page -> done

- `ChatComposerCard` is the composer, `ChatStartSummary` feeds the start screen with real counts, credits moved to the header.
- "Fit everything into today" and "Find what can wait" only fill the composer; sent unchanged they go to the agent.

### Итерация 4 - 2026-12-24 - main agent: joined Home and chat in `App.kt` -> done

- An empty project opens the chat with that project as its context, by voice or with a ready request.
- "Today" on an undated task stays today even after 23:00 (`keepWithinToday`).
- `InboxEmptyStartReportTest` looks for the first row on an empty page and for the "Add task" row on a filled one; the
  contract (one add control, above the bottom line) did not change.
- Not built: photo into an existing project, `docs/backlog/2026-12-24-file-into-existing-project.md`.

### Итерация 5 - 2026-12-24 - compose-expert: diff review findings -> done

- The chat page names the list it is about, above the composer (`chat_about_list`). The label had been lost with the dock.
- The project's cloud opens the chat without the keyboard and reports `source = detail_cloud`.
- The start screen no longer counts folders as tasks; regression test `foldersCountNowhere`.
- Not fixed: `docs/backlog/2026-12-24-done-today-misses-auto-deleted.md`.

### Start

- 2026-12-24: prototype accepted by the owner ("not bad overall, finish it and move to implementation").
