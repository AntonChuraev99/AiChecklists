# Change the widgets screen by voice

**Status:** open · **Created:** 2026-12-24 · **Spec:** `docs/designs/home-desk-2026-11-27/FEATURE_SPEC.md`, step 5 and §10

## What the owner decided

On 2026-11-29 the voice was to ship before the first release of the widgets screen. On 2026-12-24 the owner moved it out: 1.28 goes without it, the voice comes later.

## State

- Nothing is built. Every entry is hidden: `voiceEditAvailable = false` (tile menu, edit bar, accessibility action).
- A person can already describe a widget in words and get it built (the AI widget), but cannot say "move Today to the top" or "remove Projects".

## To do

1. Choose the approach. The recommended one: tools for the desk on the existing `chat_agent`, so the chat and the voice call share them.
2. Every change goes through `DeskPacker.pack`, like a change by hand, and has its own Undo.
3. Turn on `voiceEditAvailable` and check the three hidden entries.
4. Dictation in the description of an AI widget belongs here too (see `docs/backlog/2026-12-23-ai-widget-followups.md`).
