---
title: "Android: reminder, text-selection and analysis taps open before the app shell on a cold start"
date: 2026-12-21
type: backlog
status: ready
severity: medium
effort: S
why_not_now: older than the R6 task and outside it; found by reading the code, not reproduced
modules: [composeApp]
keywords: [cold start, splash, replaceStack, awaitAppShell, pendingChecklistId, ACTION_PROCESS_TEXT, onSaveInstanceState]
project: Checklists
---

# Cold-start taps open their screen before the app shell is up

In `MainActivity.kt` three launches navigate as soon as the composition starts: a reminder or push tap
(`pendingChecklistId`), text sent from the selection toolbar (`pendingProcessText`), and an
analysis-ready notification (`pendingAnalysisJobId`). At that moment the stack may still be `[Splash]`, and the splash ends in
`navigateToMainScreen(clearBackStack = true)`, which replaces the stack. The opened screen can be wiped.

The first two also have no guard against a second run after a rotation.

Desk widget taps had both defects. They were fixed on 2026-12-21 with `DeskWidgetTap` and
`AppNavigator.awaitAppShell()`; `DeskWidgetTapTest` pins the behaviour.

**To do**
- Reproduce first: close the app fully, tap a reminder, and see whether the checklist stays open.
- If it does not, send these launches through the same wait and the same "open once" rule. Do not write a second mechanism.
