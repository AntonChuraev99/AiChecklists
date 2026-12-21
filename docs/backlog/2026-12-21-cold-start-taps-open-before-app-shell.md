---
title: "Android: reminder, text-selection and analysis taps open before the app shell on a cold start"
date: 2026-12-21
type: backlog
status: ready
severity: medium
effort: S
why_not_now: older than the R6 task and outside it; found by reading the code; one emulator run with a reminder did not reproduce it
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

**Checked once (2026-12-21, emulator, Android 16):** the app was closed, a reminder notification was tapped, the
checklist opened and stayed. The wipe is a race with the splash, so one good run does not rule it out.

**Same area, also not reproduced:** `FullScreenReminderActivity` starts with NEW_TASK and has no `taskAffinity` of its
own. Closing it may leave the app on screen, as widget ticks did before `taskAffinity=""` on `ToggleItemActivity`.

**To do**
- Reproduce first, on a slow device: close the app fully, tap a reminder, and see whether the checklist stays open.
  Do the same with text selection and the analysis notification; they were not tried.
- If it does not, send these launches through the same wait and the same "open once" rule. Do not write a second mechanism.
