---
title: "Unticking a task does not bring its reminder back"
date: 2026-12-21
type: backlog
status: ready
severity: medium
effort: M
why_not_now: changes behaviour outside the R6 widgets task; the owner was asked and has not answered yet
modules: [feature:home, feature:checklist, composeApp]
keywords: [withReminderCleared, ItemCheckWriter, untick, reminder lost, Today]
project: Checklists
---

# Unticking a task does not bring its reminder back

**Found:** 2026-12-21, on a phone, during the Home desk check. Older than the desk: the same rule is on `master`.

## What happens

Tick a task that has a reminder, then untick it. The reminder is gone, and the task leaves Today, because it has no date any more. One accidental tap loses the time and the repeat rule.

## Why

Ticking cancels the alarm and wipes the reminder fields in the same write (`withReminderCleared()`), so nothing is left to restore from. Two places do this:

- `feature/home/src/commonMain/kotlin/com/antonchuraev/homesearchchecklist/feature/home/presentation/itemsheet/ItemCheckWriter.kt` (Inbox and the desk);
- `feature/home/src/commonMain/kotlin/com/antonchuraev/homesearchchecklist/feature/home/presentation/detail/ChecklistDetailViewModel.kt` (the checklist screen).

The launcher widget has its own tick path. Check it too.

## Direction, not decided

Keep the reminder on the ticked task and treat "ticked" as "not due", or keep the old values beside it and write them back on untick. The second needs a rule for a time that has passed meanwhile. Either way the alarm has to be armed again, and every reader of `hasActiveReminder` checked.

The owner was asked on 2026-12-21 and has not answered yet.
