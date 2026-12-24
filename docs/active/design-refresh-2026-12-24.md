# Design refresh: Inbox, Calendar, dock, AI chat

**Статус:** In Progress

Owner request (2026-12-24): refresh the design on top of the current one, not from scratch, then implement it.
Prototype and design system live in Claude Design (private links in project memory). Local reference for
implementers, not tracked: `docs/designs/design-refresh-2026-12-24/shots/*.png` (390x844 dp boards) and
`docs/designs/design-refresh-2026-12-24/source/Main.dc.html` (exact sizes, colours, copy, motion).

## Owner decisions

- Inbox stays the home screen. My day and Calendar share the Calendar tab. Navigation stays at the bottom.
- A cloud replaces the sparkle as Gisti's face and is the entry to the AI chat.
- The AI call button sits in the bottom line.
- No coloured dots next to projects and no pill chips for project tabs: plain text tabs with a count and an underline.
- The List / Widgets switch stays exactly as it looks in the shipped app.
- Input and AI chat are one conversation screen, not a small card with grey examples.
- Every main screen has a designed empty state.

## Rules that follow

1. Colour lives on large surfaces only (next-task card, widgets, project tiles, calendar blocks). Never as a dot or a side stripe.
2. The yellow marker `#FFE14D` marks only what Gisti recognised or changed.
3. One bottom line everywhere: cloud, text, mic, blue call button. Inside a project it stays, the tabs go away.
4. An empty screen is a clean sheet: the first row with a circle and a cursor, then faster ways to start.
5. Round check = task done. Square check = row selected in a list Gisti proposes.
6. Reuse v1/v2 components (`ItemDetailsSheet`, widgets, chat result cards); restyle, do not write thinner twins.

## Scope of this branch

Android + shared Compose code. wasm web is out (paused by the owner until the React move). No new server
endpoints, no prompt changes, no changes to limits or credits.

## Лог итераций

- 2026-12-24: prototype accepted by the owner ("not bad overall, finish it and move to implementation").
