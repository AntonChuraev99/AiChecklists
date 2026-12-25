---
title: "Leftovers of the design refresh: weekday on Share, project colour in widgets"
date: 2026-12-25
type: backlog
status: open
severity: medium
effort: S
why_not_now: older than the design refresh or outside its screens
modules: [feature/home, shared, composeApp]
keywords: [weekdayForNewTask, AddToChecklistPickerViewModel, GistiWebStore, project colour, widget]
project: gisti-ai-checklists
---

# Leftovers of the design refresh

1. **"Share" into a weekly list hides the item.** `AddToChecklistPickerViewModel.kt` creates the item without a weekday, so no day
   shows it. Use `Checklist.weekdayForNewTask`, like the other entry points. A few lines plus a red test.
2. **The React app has the same gap.** `addTask` in `GistiWebStore.kt` sets no weekday, and `moveTask` writes only the fill.
3. **Desk tiles and launcher widgets ignore the chosen project colour.** They still colour a project by its id.
