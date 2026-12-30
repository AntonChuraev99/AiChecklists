---
title: "A monthly repeat of the 31st becomes the 28th after February"
date: 2026-12-30
type: backlog
status: ready
severity: medium
effort: M
why_not_now: the rule needs a field for its own day, which means the model, the sync, the server and the bot at once
modules: [feature/checklist/data, firebase-functions, telegram-bot, mcp-server]
keywords: [monthly repeat, 31st, February 29, ReminderRepeatRule, reminder_schedule]
project: gisti-ai-checklists
---

# A monthly repeat of the 31st becomes the 28th after February

The next date is counted from the previous one. After a short month the shorter day stays for good: the 31st turns into the 28th, and a
yearly repeat of February 29 turns into February 28. The behaviour is older than the night polish, which only found it (2026-12-26).

What it takes: the day the person chose has to be stored in `ReminderRepeatRule`, and every place that counts the next date has to read
it: the app and the web (shared Kotlin), `firebase-functions/reminder_schedule.py`, the bot and MCP. Rules saved earlier have no such
day and keep counting from the last date.
