---
title: "Unticking a task does not bring its reminder back"
date: 2026-12-21
type: backlog
status: resolved
resolved: 2026-12-22
severity: medium
effort: M
modules: [feature:home, feature:checklist, composeApp]
keywords: [withReminderCleared, ItemCheckWriter, untick, reminder lost, Today]
project: Checklists
---

# Unticking a task does not bring its reminder back

**Статус:** Done

**Resolved 2026-12-22**, on the owner's word. A tick keeps the reminder and cancels the alarms, an untick arms them again (`4f843cb7`). Every surface that ticks calls `applyItemCheck` in `ItemCheckAlarms.kt`. A repeat whose time passed while the task was ticked moves to its next occurrence.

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
