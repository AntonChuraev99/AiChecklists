---
title: "Design refresh: cloud, text tabs, next task, one-page chat"
summary: "Refresh on top of redesign B: a cloud as Gisti's face, text tabs instead of page chips, a next-task card, one-page AI chat, designed empty screens."
date: 2026-12-24
type: decision
modules: [core/designsystem, feature/home, feature/aichat, composeApp]
keywords: [redesign, GistiCloud, AppPageTabRow, next-task, my-day, empty-state, ask-pill, chat-page]
project: Checklists
---

# Design refresh: cloud, text tabs, next task, one-page chat

**Статус:** Done

Refines `2026-10-16-redesign-b-soft-tactile.md`: palette, grouped lists and bottom navigation stay.

## Context

The owner asked for an updated look built on the current app, with retention and daily use as the goal, and turned
down details that read as generic AI styling: coloured dots next to projects, pill chips for tabs, the sparkle tile,
a chat that opens as a small card with grey examples.

## Decision

1. **Cloud instead of the sparkle.** `GistiCloud` is Gisti's face in the Ask pill, the chat and the credits chip.
   Five moods; it moves only on the chat start screen and while thinking, and stays still under reduced motion.
2. **Project tabs are text, count and underline** (`AppPageTabRow`). This replaces the page chips of 2026-10-16.
3. **Ask pill = cloud, text, mic, call.** The attach "+" lives in the chat composer. Text opens the chat with the
   keyboard, the cloud opens it without. A project screen has the same line; there the text adds an item to it.
4. **Next-task card.** The nearest task of today, up to an hour late, leaves its section and becomes a solid card
   on Inbox, the project page and My day. My day can now complete a task and move a one-off task by an hour.
5. **The v2 chat is one page.** It opens full height from every entry and closes in one step. The control arm
   keeps its half-height dock.
6. **An empty screen starts with its first row**, then faster ways to fill it. Examples only prefill the capture
   dock, nothing is saved until the user adds it.

## Consequences

- "1 hour later" is not offered for recurring tasks: the reminder model can only shift the whole series.
- There is no "new chat" and no history list: the app keeps one conversation. Clearing it stays in chat settings.
- An empty project offers voice and "let Gisti write the list", not a photo: the app cannot add a file's items to an
  existing list yet (`docs/backlog/2026-12-24-file-into-existing-project.md`).
- A call started from a project does not know which project it came from.
- The system font stays: Cyrillic and Devanagari coverage of the prototype's font was not confirmed.
- The server feature catalog still uses the old label of the bottom line; update it together with the release.
