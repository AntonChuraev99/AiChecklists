---
title: "Bottom sheets: the end is out of reach, and the sheet jumps after a fling"
summary: "Material's ModalBottomSheet neither scrolls its content nor checks where it stands before it settles a leftover fling. AppModalBottomSheet does both for every sheet."
date: 2026-12-25
type: solution
modules: [core/designsystem, feature/home, feature/checklist, feature/aichat, composeApp]
keywords: [ModalBottomSheet, AdaptiveSheetOrDialog, AppModalBottomSheet, verticalScroll, onPostFling, fling, sheet jump]
project: Checklists
---

# Bottom sheets: the end is out of reach, and the sheet jumps after a fling

**Статус:** Done

## Symptoms

1. In a low window, with a large font or in landscape, the last rows of a sheet are missing and cannot be scrolled to
   (project menu without "Delete checklist", notification sheet without its buttons).
2. A quick fling that reaches the first or the last row throws the whole sheet off its place and back.

## Causes

1. `ModalBottomSheet` and the text slot of `AlertDialog` do not scroll. A plain `Column` gives the rows that do not fit a height of 0.
2. material3 1.4.0, its `SheetDefaults.kt` (источник: library sources): `ConsumeSwipeWithinBottomSheetBoundsNestedScrollConnection.onPostFling` hands the leftover
   velocity to `SheetState.settle` without a look at the offset. The spring starts at its own target with that velocity, so the
   sheet swings out and returns.

## Solution

`AppModalBottomSheet` wraps the Material sheet, and `AdaptiveSheetOrDialog` uses it:

- the content scrolls by itself; `scrollable = false` is for a lazy list or for buttons pinned under a scrolling part;
- `SheetFlingGuard` consumes the leftover velocity only while the sheet rests at its expanded place. A sheet the finger has pulled
  down is off that place, so closing by a swipe stays Material's.

A nested scroll of its own inside a scrolling container normally crashes on an infinite height. The container measures the content
with a very tall but finite height, so older sheets keep working while they are moved over.

`EveningScreens.kt` still uses the raw sheet on purpose: its gestures are off, so there is no fling to settle.

## Checks

`AdaptiveSheetScrollTest` (red on the old container, both causes), `SheetReachabilityTest`, `AppSheetReachabilityTest`.
When material3 is upgraded, try the test without `SheetFlingGuard`: the library may have fixed the second cause (not checked).
