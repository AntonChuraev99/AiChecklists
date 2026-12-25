---
title: "Reminder limit: one count for every gate"
date: 2026-12-24
type: pattern
status: implemented
modules: [feature:checklist, feature:home, feature:create, composeApp]
keywords: [countRemindersUnderFreeLimit, canAddReminder, isReminderActive, additional fill, FollowReminders, free limit]
---

# Reminder limit: one count for every gate

## What was wrong

A free user could hold more reminders than the limit allows. There were three ways:

1. Tasks of additional fills were not counted. The counter read default fills only.
2. Repeats of whole lists had a count of their own, compared with the same ceiling. Together the two counts let twice the limit through.
3. A one-off date that came due while the phone was off stays stored. The gate saw "this list has a date" and let the user move it. The count sees only dates ahead. So each such list gave one more place.

Tasks of additional fills also lost their alarms after a reboot, because re-arming read default fills only.

## The rule now

- Every gate compares `ChecklistRepository.countRemindersUnderFreeLimit()` with the limit from Remote Config. `countActiveReminders()` and `countActiveRepeatSchedules()` are its two halves. Neither is a gate alone.
- "This one already has a place" must mean the same as in the count: `item.isReminderActive(now)` for a task, `hasDateAhead()` for the date of a list, a rule with a next date for its repeat. A check for `reminderAt != null` is not enough.
- Reminders above the limit that already exist keep ringing and can be edited or removed. Only a new one is refused.
- A count that cannot be read lets the user through on the screens, and the error is logged.
- What a form holds and has not saved yet is added by hand (`alreadyStaged` in `CreateChecklistViewModel`).

## When you add a way to set a reminder

Use the common count, and test with two different limits from Remote Config, so that a number in the code cannot pass. Ways that still skip the limit are items 19 and 20 of `docs/backlog/2026-12-22-task-reminder-review-followups.md`.

## Not checked

A real reboot of a phone with a reminder in an additional fill. The queries and the scheduling are covered by tests in `feature:checklist` and `composeApp`.
