---
title: "A task leaves Today once its reminder has fired"
date: 2026-12-22
type: backlog
status: resolved
resolved: 2026-12-22
severity: high
effort: M
modules: [composeApp, feature:checklist, feature:home]
keywords: [ReminderReceiver, withReminderAt, overdue, one-shot reminder, Today]
project: Checklists
---

# A task leaves Today once its reminder has fired

**Статус:** Done

**Resolved 2026-12-22**, on the owner's word. The date stays on the task after the alarm (`4f843cb7`). `ItemReminderState.kt` decides what happens to the reminder fields; times that have passed are never armed again. A whole-list reminder still clears its own field, because it is not a task date.

**Found:** 2026-12-22, on the emulator, while checking the launcher widgets. Older than the desk: the same code is on `master`.

## What happens

Give an open task a one-time reminder for today at 18:00. When it fires, the task loses its date and leaves Today, on the Home tile and in the widget. The next day it is not overdue either. Seen with two Inbox tasks: "Today 18:00" before the clock was moved forward, no date after.

So a task that was missed is the one the app stops showing. "Overdue" is left for tasks whose reminder did not fire on this device.

## Why

`handleItemOneShot` in `composeApp/src/androidMain/kotlin/com/antonchuraev/homesearchchecklist/notification/ReminderReceiver.kt` writes `withReminderAt(null)`, so that the alarm is not set again after a reboot. The same field is the due date that Today and "overdue" read (`isDeskOverdue`). The whole-list reminder (`clearFiredReminder`) and a repeat that has ended clear theirs too.

## Direction, not decided

Keep the date and stop the second alarm another way: when alarms are set again after a reboot, skip the times that have passed. Check first what else reads the date: sync, the Telegram reminders, and the free reminder limit.

Related: `docs/archive/untick-does-not-restore-reminder-2026-12-21.md`, the same field wiped by a tick.
