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

1. Fixed in `7464a296`: a task's repeat died if the phone was off when it was due.
2. **A new round of a list removes the repeat of a done task.** `afterRoundReset` in `ItemReminderState.kt` clears every reminder field of a ticked item. That is right for a past date and wrong for a repeat or a date still ahead. Keeping them means setting the alarm again.
3. **A widget of a named fill opens the default fill** (`bdc7f4ae`). `DeskWidgetIntents.openChecklist` does not pass the fill id. The desk opens the fill screen in this case.

4. **"Move my reminders" in the chat always means today to tomorrow** (older). The client ignores the days the person names, and it counts the day in UTC, so far from UTC the early hours belong to the wrong day. The confirm card shows the dates. Places: `ChatClassifierApiServiceImpl.kt` (`ChatIntent.MoveReminders`) and `ChatViewModel.kt` (`buildToolCall`). It matters more since tasks move too, not only lists.
5. **The notification of a task stays after the task is deleted or done** (older, seen on a real phone on 2026-12-23). Nothing in the app removes it: `cancelItemReminder` and `cancelItemRepeat` in `ReminderScheduler.kt` take away only the alarm. The id to cancel is the one `showItemNotification` posts with, `itemReminderRequestCode(fillId, itemId)`. The notification of a whole list has the same gap.

## Small

6. The Inbox files a task under Overdue as soon as its time passes. Home waits for the next day. One rule should serve both.
7. A free user at the limit cannot remove a repeat that has no next date: `ReminderSheet.kt` shows "Remove" only when `currentReminder` is set.
8. A reminder set on a done task is saved, but the row still says there is none, and the alarm stays silent.
9. The chat tells the model that a task "has reminder" for a past date too (`ChatViewModel.kt`), so it may refuse a move that is now allowed. Use `isReminderActive`.
10. Two taps on the same task in a widget stack two copies of the list screen.
11. Ticking and unticking within minutes of the due time can send one extra Telegram message, because the server entry is built anew. The occurrence count of a repeat can restart in the same way.
12. `handleItemRepeat` reads the fill and writes it back, so a tick made in between can be lost (older).

13. The chat does not check the free limit of reminders, and after a permanent refusal of notifications it says nothing: that needs a new line of copy.
14. A cold start for an app function that moves a task's reminder can set the old time again: the start may have read the task just before the change (`ReminderRescheduling.kt`). A window of milliseconds. The dispatcher would have to share the lock of the start and the receiver.

## Not a defect

"Next reminder" keeps today's missed task first until it is ticked. The spec asks for it (`docs/designs/home-desk-2026-11-27/FEATURE_SPEC.md`, Candidate R).
