---
title: "Strings with no Russian translation"
date: 2026-12-21
type: backlog
status: resolved
resolved: 2026-12-22
severity: low
effort: S
modules: [core:designsystem]
keywords: [values-ru, localization, detail_empty_title, attachment, chat_error]
project: Checklists
---

# Strings with no Russian translation

**Статус:** Done

**Resolved 2026-12-22**, on the owner's word. All 99 visible strings and the 9 notification strings in `composeApp/src/androidMain/res` were added (`a93c262b`). Four `debug_*` strings stay in English.

**Found:** 2026-12-21, on a phone set to Russian: the empty checklist screen reads "No tasks yet", "Add task". Older than the Home desk: the same keys are missing on `master`.

## What is missing

`core/designsystem/src/commonMain/composeResources/values-ru/strings.xml` lacks 103 keys that `values/strings.xml` has. By prefix:

- the empty checklist and its attachments: `detail_empty_*`, `detail_add_task_fab`, `attachment_*`;
- folders: `folder_*`, `folders_*`, `move_*`;
- Calendar and Today error and empty states: `calendar_*`, `today_error_*`;
- chat errors: `chat_error_*`, `chat_retry`;
- promos and nudges: `widget_promo_*`, `recurring_nudge_*`, `drawer_promo_*`, `activation_*`.

`debug_*` keys are for debug screens and can stay in English.

## Before starting

The project adds Russian only on the owner's request. List the keys again first: the set changes with every feature.
