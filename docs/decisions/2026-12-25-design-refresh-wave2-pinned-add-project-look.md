---
title: "Design refresh, wave 2: pinned add line, project look, carry-over, mascot"
summary: "A pinned button adds a task above the Ask line, the user picks a project's colour and emoji, overdue tasks move all or nothing within the free limit, the mascot is a cloud with a tick tuft."
date: 2026-12-25
type: decision
modules: [core/designsystem, feature/home, feature/checklist, feature/aichat, feature/analyze, feature/voicecall, composeApp]
keywords: [redesign, pinned bar, QuickCaptureDock, ProjectMark, ProjectLookSheet, CarryOverUseCase, weekdayForNewTask, mascot]
project: Checklists
---

# Design refresh, wave 2: pinned add line, project look, carry-over, mascot

**Статус:** Done

Continues [the first wave](2026-12-24-design-refresh-cloud-one-page-chat.md). Premium is out of scope: the owner redesigns it separately.

## Context

The owner reviewed screenshots of the first wave. The "add" row scrolled away or was covered by tasks, projects were hard to tell
apart, the chat start was one grey block, and many mock screens were not in the code.

## Decision

1. **Adding a task is pinned to the bottom, never a list row, and has its own button.** "Add task" (`PinnedAddTask`) sits above the
   Ask line on Inbox and Calendar and opens `QuickCaptureDock`; a page whose first row already adds (empty Inbox, empty My day)
   hides it. The Ask line is the chat on every tab. For one build the line itself opened the capture dock on Inbox and Calendar:
   the owner rejected it the same day, because one line with two meanings hid the chat. A project screen has the same plate with
   "Ask Gisti about this list" above it. This replaces point 3 of the first wave.
2. **Colour and emoji of a project are the user's choice** (`ProjectLookSheet`), and `ProjectMark` draws them. There is no
   automatic colour dot in the tabs: the owner rejected it as generic. Storage has three states (chosen, unknown, taken off),
   see `ProjectAppearanceColumns.kt`, so a client without the fields cannot erase a choice.
3. **Moving overdue tasks is all or nothing.** `CarryOverUseCase.fitsReminderLimit` counts the places first. If they do not fit
   the free limit, nothing moves and the paywall opens; the notification says so in its text.
4. **A new task in a weekly project always gets a weekday** through `Checklist.weekdayForNewTask`. Without one the task is saved
   but no day shows it.
5. **A photo, PDF, link or voice note opens a review first.** Nothing is saved until the user confirms the items and the project.
6. **The mascot is a cloud with a tick for a tuft**, picked by the owner from four drawings. Only the bitmaps behind `GistiCloud`
   changed, the moods and the API stay.

## Consequences

- Adding from a photo takes one more step than before.
- The mock's live dictation text, progress steps, follow-up hints and tasks without a time are not built: the app has no data for
  them.
- Known gaps: `docs/backlog/2026-12-25-project-colour-and-weekday-leftovers.md`.
