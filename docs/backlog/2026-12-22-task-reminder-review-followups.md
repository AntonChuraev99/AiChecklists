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

**2026-12-23:** everything the app alone can fix is fixed in `70e5050c` and `30e22319`. Left: the server halves of 4 and 10. **2026-12-24:** the owner answered 12 (five free reminders everywhere) and 15 (deleted lists do not count); both are done.

## Worth taking first

1. Fixed in `7464a296`: a task's repeat died if the phone was off when it was due.
2. Fixed in `70e5050c`. **A new round of a list removes the repeat of a done task.** `afterRoundReset` in `ItemReminderState.kt` clears every reminder field of a ticked item. That is right for a past date and wrong for a repeat or a date still ahead. Keeping them means setting the alarm again.
3. Fixed in `70e5050c`. **A widget of a named fill opens the default fill** (`bdc7f4ae`). `DeskWidgetIntents.openChecklist` does not pass the fill id. The desk opens the fill screen in this case.

4. The day is local now (`70e5050c`); the named days still need `classify_chat_intent` on the server. **"Move my reminders" in the chat always means today to tomorrow** (older). The client ignores the days the person names, and it counts the day in UTC, so far from UTC the early hours belong to the wrong day. The confirm card shows the dates. Places: `ChatClassifierApiServiceImpl.kt` (`ChatIntent.MoveReminders`) and `ChatViewModel.kt` (`buildToolCall`). It matters more since tasks move too, not only lists.

14. Fixed in `70e5050c`: the alarms follow the tables (`FollowReminders.kt`). **A one-shot reminder moved on another device rings at the old time and is silent at the new one** (older, found on 2026-12-23 by reading the code). A sync writes the new date but sets no alarm, and `handleOneShot` and `handleItemOneShot` in `ReminderReceiver.kt` do not compare the date with the time of the ring. For a list it is worse: `clearFiredReminder` also removes the new date from the local database, so the next start of the process cannot set the alarm either. A folder's reminder is cleared in the same way. Repeats have a check for this (`ReminderRescheduling.kt`). A fix for all four kinds would be to set the alarms anew after a sync that changed a date.

## Small

5. Fixed in `70e5050c`. The Inbox files a task under Overdue as soon as its time passes. Home waits for the next day. One rule should serve both.
6. Fixed in `70e5050c`. A free user at the limit cannot remove a repeat that has no next date: `ReminderSheet.kt` shows "Remove" only when `currentReminder` is set.
7. Fixed in `70e5050c`. A reminder set on a done task is saved, but the row still says there is none, and the alarm stays silent.
8. Fixed in `70e5050c`. The chat tells the model that a task "has reminder" for a past date too (`ChatViewModel.kt`), so it may refuse a move that is now allowed. Use `isReminderActive`.
9. Fixed in `70e5050c`. Two taps on the same task in a widget stack two copies of the list screen.
10. Open, server (`reminder_schedule.py`, `telegram_reminders.py`). Ticking and unticking within minutes of the due time can send one extra Telegram message, because the server entry is built anew. The occurrence count of a repeat can restart in the same way.
11. Fixed in `70e5050c`. `handleItemRepeat` reads the fill and writes it back, so a tick made in between can be lost (older).

12. Fixed in `70e5050c`; since 2026-12-24 the chat and the reminder sheets share one free limit of 5. The chat does not check the free limit of reminders, and after a permanent refusal of notifications it says nothing: that needs a new line of copy.
13. Fixed in `70e5050c`. A cold start for an app function that moves a task's reminder can set the old time again: the start may have read the task just before the change (`ReminderRescheduling.kt`). A window of milliseconds. The dispatcher would have to share the lock of the start and the receiver.

## Found on 2026-12-23, not fixed

15. Fixed on 2026-12-24. Deleted lists that wait for a sync still counted in two free limits: repeats (`countActiveRepeatSchedules`) and weekly lists (`getWeeklyChecklistCount`). The reminder limit had the same mistake and is fixed.
16. Moving reminders in the chat does not check the free limit. Left on purpose: a move adds no reminder.
17. Fixed on 2026-12-24 (owner's decision). A reminder on a task of an additional fill was outside the free limit and lost its alarm after a reboot: the counters and `FollowReminders.kt` read default fills only.
18. Fixed on 2026-12-24 (owner's decision). Repeats of whole lists had a count of their own against the same ceiling. Every gate now uses `countRemindersUnderFreeLimit()`. Reminders above the limit that already exist keep ringing and can be edited; only a new one is refused.
19. Open. Some ways to add a reminder still skip the free limit: a date or "every day" recognized in the typed text, the date chips of the bottom input bar, and the sheet that offers a reminder after the first task.
20. Open, server (`default_fill_items` in `reminder_schedule.py`). Telegram reminders read the default fill only, so a task of an additional fill rings on the phone and not in Telegram.

## Found on 2026-12-24, not fixed

17. **A reminder on a task of an additional fill is outside the limit and is not set anew.** The Home desk and the web can put a reminder on such a task, but `countActiveReminders` and `getAllItemRemindersForRescheduling` (`ChecklistRepositoryImpl.kt`) read only the default fills. So it takes no free place, and after a reboot its alarm is not armed again. Found by reading the code, not reproduced on a device. Counting all fills would take places away from people who already have such reminders: the owner's call.
18. **Repeats of whole lists have their own count against the same ceiling** (`countActiveRepeatSchedules`), so a free user can hold five of them and five task reminders. Already so in 1.28.0.

## Not a defect

"Next reminder" keeps today's missed task first until it is ticked. The spec asks for it (`docs/designs/home-desk-2026-11-27/FEATURE_SPEC.md`, Candidate R).
