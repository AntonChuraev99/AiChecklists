---
title: "Add items from a photo or a file to an existing project"
date: 2026-12-24
type: backlog
status: resolved
resolved: 2026-12-25
severity: medium
effort: M
why_not_now: needs a new path in Analyze and in the chat, outside the scope of the design refresh
modules: [feature/analyze, feature/aichat, feature/home]
keywords: [analyze, applyToDefaultFill, empty-project, photo, attachments]
project: gisti-ai-checklists
---

# Add items from a photo or a file to an existing project

> **Resolved 2026-12-25** (design refresh, wave 2): a photo, PDF, link or voice note opens a review screen first, and its button adds
> the checked items to a project the user picks. Not covered: a "Photo" row on an empty project.

The prototype of the design refresh had a "Photo" row on an empty project. It was left out, because neither path can do it:

- Analyze opened for a project (`applyToDefaultFill`) only sets check marks on items that already exist. An empty project
  would spend credits and stay empty.
- The chat turns a file into a new list, not into items of the open one.

## To do

1. Let Analyze append the recognised items to a given project, with a preview before saving.
2. Bring back the "Photo" row in `EmptyStart.kt`, next to voice and "let Gisti write the list".
