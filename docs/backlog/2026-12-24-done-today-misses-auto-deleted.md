---
title: "\"Done today\" does not count tasks that were deleted on completion"
date: 2026-12-24
type: backlog
status: ready
severity: low
effort: M
why_not_now: needs a stored log of completions, the design refresh changes no data
modules: [feature/checklist, feature/home]
keywords: [autoDeleteCompleted, observeItemsCompletedSince, my-day, all-done, completed-items]
project: gisti-ai-checklists
---

# "Done today" does not count tasks that were deleted on completion

`observeItemsCompletedSince` reads ticked rows that still exist. A list with `autoDeleteCompleted` removes the row on
tick, so the row never reaches the count.

**What the user sees:** every task of today was in such a list and all are done, but My day shows the empty day
("Add something for today") instead of "All done". With a mix of lists the number is lower than the real one. Any other
place that reads the same count has the same gap.

**Fix:** keep a small local log of completions (item id, list id, time) written by `ItemCheckWriter`, and count from it.
