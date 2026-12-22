---
title: "A reminder set in the AI chat never rings"
date: 2026-12-22
type: backlog
status: ready
severity: high
effort: S
why_not_now: found while fixing the lost task date; outside that request, waits for the owner's word
modules: [composeApp]
keywords: [set_item_reminder, ToolCallDispatcherImpl, scheduleItemReminder, AI chat, alarm]
project: Checklists
---

# A reminder set in the AI chat never rings

**Found:** 2026-12-22, by reading the code. Older than the Home desk. Not reproduced on a device yet.

## What happens

Ask the chat to remind you about a task. It answers that the reminder is set, and the task shows the time, but no alarm is set on the phone. The alarm appears only after a reboot, when `BootCompletedReceiver` sets the future ones again.

## Why

`handleSetItemReminder` in `composeApp/src/commonMain/kotlin/com/antonchuraev/homesearchchecklist/aichat/ToolCallDispatcherImpl.kt` saves `withReminderAt(...)` and never calls the scheduler. `ActivationReminderApplier.kt` does the same write and then calls `scheduleItemReminder`.

## Direction

The dispatcher has a `ChecklistReminderScheduler` since 2026-12-22, so call `scheduleItemReminder` after the write. Check `MoveAllReminders` and the voice call too: they use the same dispatcher. Write a red test first. Confirm the exact-alarm permission is asked for on this path.
