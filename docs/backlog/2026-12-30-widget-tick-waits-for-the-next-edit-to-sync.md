---
title: "A tick on a launcher widget does not start a sync"
date: 2026-12-30
type: backlog
status: ready
severity: medium
effort: S
why_not_now: older than the night polish; read in the code only, not reproduced on a device
modules: [composeApp/androidMain/widget]
keywords: [widget, WidgetRepository, toggleItem, PENDING_UPLOAD, touchForSync, sync, tick]
project: gisti-ai-checklists
---

# A tick on a launcher widget does not start a sync

`WidgetRepository.toggleItem` writes the fill straight through `fillDao.insert(updatedFill)`: no `PENDING_UPLOAD`, no new `updatedAt`, no
touch of the parent list. `ChecklistRepositoryImpl.updateFill` does all three. So the tick is on the phone only, until something else
in the same list is edited, and the web, the bot and MCP keep showing the task as open.

Reproduce first (signed in, tick on the widget, look at the web), then write through the repository or do the same three things in one
transaction. A tick on the widget also skips the shared queue of ticks (`ItemCheckWriter`), so check a tick in the app at the same moment.
