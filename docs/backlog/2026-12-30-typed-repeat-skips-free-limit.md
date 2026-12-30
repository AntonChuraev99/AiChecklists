---
title: "A repeat typed in a project is set without asking the Free limit"
date: 2026-12-30
type: backlog
status: ready
severity: medium
effort: S
why_not_now: older than the night polish; what a person sees at the limit is the owner's choice
modules: [feature/home]
keywords: [free limit, reminders, canAddReminder, addItemWithParse, typed repeat, Inbox]
project: gisti-ai-checklists
---

# A repeat typed in a project is set without asking the Free limit

`ChecklistDetailViewModel.addItemWithParse` sets the repeat it reads from the words ("water the plants every day at 9") without
`canAddReminder`. The limit is asked only when the repeat sheet is opened. Found by the review of 2026-12-30.

The Inbox does not set a typed repeat at all and leaves its words in the title, so the two screens also differ in what the same words
do. Decide both together: either the typed repeat works everywhere and asks the limit, or it works nowhere.
