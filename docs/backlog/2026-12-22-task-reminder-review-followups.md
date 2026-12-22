---
title: "Task reminders: small finds from the review"
date: 2026-12-22
type: backlog
status: ready
severity: medium
effort: M
why_not_now: narrow cases, most older than the fix; the owner wanted the build on the phone first
modules: [composeApp, feature:checklist, feature:home, feature:aichat, firebase-functions]
keywords: [isReminderActive, afterRoundReset, BootCompletedReceiver, ReminderSheet, openChecklist, repeat]
project: Checklists
---

# Task reminders: small finds from the review

Found by reading the code of `4f843cb7` and `bdc7f4ae` on 2026-12-22. None was reproduced on a device.

## Worth taking first

1. **A task's repeat dies if the phone was off when it was due** (older). `BootCompletedReceiver.kt` sets only future times, and nothing moves a past `repeatNextAt` of a task on. The task never rings again. `afterRepeatPassed` already computes the next time.
2. **A new round of a list removes the repeat of a done task.** `afterRoundReset` in `ItemReminderState.kt` clears every reminder field of a ticked item. That is right for a past date and wrong for a repeat or a date still ahead. Keeping them means setting the alarm again.
3. **A widget of a named fill opens the default fill** (`bdc7f4ae`). `DeskWidgetIntents.openChecklist` does not pass the fill id. The desk opens the fill screen in this case.

## Small

4. The Inbox files a task under Overdue as soon as its time passes. Home waits for the next day. One rule should serve both.
5. A free user at the limit cannot remove a repeat that has no next date: `ReminderSheet.kt` shows "Remove" only when `currentReminder` is set.
6. A reminder set on a done task is saved, but the row still says there is none, and the alarm stays silent.
7. The chat tells the model that a task "has reminder" for a past date too (`ChatViewModel.kt`), so it may refuse a move that is now allowed. Use `isReminderActive`.
8. Two taps on the same task in a widget stack two copies of the list screen.
9. Ticking and unticking within minutes of the due time can send one extra Telegram message, because the server entry is built anew. The occurrence count of a repeat can restart in the same way.
10. `handleItemRepeat` reads the fill and writes it back, so a tick made in between can be lost (older).

## Not a defect

"Next reminder" keeps today's missed task first until it is ticked. The spec asks for it (`docs/designs/home-desk-2026-11-27/FEATURE_SPEC.md`, Candidate R).
