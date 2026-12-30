# Lighter screens — design spec

Status: the owner picked plate A and approved the mocks on 2026-12-25. All six steps are in the code of the branch, not merged yet.
Progress and critic rounds: [night polish](../../archive/night-polish-2026-12-26.md). Task: [backlog entry](../../backlog/2026-12-25-lighter-screens.md).

Mock: page "Проще: посмотреть и выбрать" on <https://claude.ai/artifact/XosPfvfCTG5gbrXr41np38>, 17 boards "now → lighter".
Starting point: git tag `design-working-2026-12-25` and the [design refresh](../design-refresh-2026-12-24/SPEC.md).
Premium and the paywall are out of scope.

Why: the owner found the refreshed screens overloaded and too complex.

## Principles

1. **Only the main thing sits on a light card.** Today's tasks are on a card, the rest lies on the background. No borders and no
   lines between rows.
2. **Show the exception, not the norm.** No "No" and "Never" rows, no bell next to every time.
3. **One main action and one blue accent per screen.** Exception: the morning strip has its own blue button.
4. **At most one hint above the list, one row high.**
5. **Frequent actions take one tap, rare ones sit one level deeper** in a place with a name.

## Bottom plate — pick A or B

Now 216 dp of a 780 dp screen. Both variants take 126 dp.

| | A (recommended) | B |
|---|---|---|
| Row 1 | "Add task", then the cloud and the call | Chat line "Message Gisti" and the call |
| Row 2 | Four tabs with labels | Four tabs and a blue plus in the middle |
| For | The main action is written in words; same plate on every tab | The chat is written in words |
| Against | The cloud has no label | The plus has no label; at 320 dp the tab labels run into each other |

- The microphone leaves the plate for the chat line and the new-task field (one more tap). The call stays one tap away.
- A on Projects and Overview: the task goes to Inbox, the project is changed with a chip in the field.
- A on a project screen: the same row without tabs, 74 dp. The task goes to this project; the cloud opens a chat about this list.
- The cloud in A needs a `contentDescription` and one hint after the update.
- Plate colour stays `AppSurface.bottomChrome()`. The selected tab uses `primaryContainer`, so only the plus is solid blue.

## Screens and where things go

Size: S under a day, M one to three days, L more. Estimated from the amount of change, the code was not explored.

| Screen | Before → after | Moved or removed | Size |
|---|---|---|---|
| Inbox | Header 3 rows → 2; three kinds of dividers → 1 | Title → tab; tab counters → Projects; credits → chat and Overview; ⋮ → end of the tab row, always visible; bell → task card, crossed bell when the reminder is off | M |
| Project page in Inbox | Same header; done tasks folded below | ⋮ opens the project sheet with "Open project" | S |
| Morning | Card with three buttons → a 68 dp strip with one | "Choose" → tap on the text; close → "Hide until tomorrow" in the sheet. One strip at a time: notifications off → left from yesterday → offer to remind → Telegram | M |
| Empty Inbox | Three blocks, seven rows → a question, two examples, one link | Photo, file, link → "Already have it in a photo or a file" | S |
| My day | First task starts at 64 dp instead of 180; three sections → 2 | "3 left" → "4 more today"; date → Inbox and Calendar; project of a row → task card; overdue goes first in the shared list | M |
| Calendar | Up to four coloured bars per day → one mark; coloured cards → the shared task row | Number of tasks → list of the day; year → month picker; done tasks folded | M |
| Projects | Up to six details in a row → 3: mark, name, left | Next task, progress, reminders → project screen; two "New project" → one | S |
| Project | Four buttons on top → 2; bottom two rows → 1 | Share and bell → ⋮; when a reminder is set, its time shows under the title | M |
| Project sheet | Eight equal rows → header, three tiles, three rows | Edit, colour, emoji → sheet header; folders, separate completed, auto-delete, sorting → "List view" | L |
| Task card | Seven rows under the date → one row, four chips, Delete | A filled chip shows its value, an empty one is an outline; "Open project" and folder → project chip | M |
| New task | Nine elements → 7 | Tonight, weekend → date picker; Ask Gisti, photo → end of the chip row; microphone replaces Send while the field is empty | M |
| Chat start | Four zones, 14 buttons → 2 zones, 8 buttons | Gear → "80 credits ⌄"; photo, file, link → plus | M |
| Chat answer | Number circles and header icon are gone; deletion is red and starts with a verb | Price of a message → "credits ⌄"; copy and rate → only under the last answer, long press on older ones | S |
| Overview | Plan card 202 → 72 dp; seven rows, no scrolling | Language, theme, voice → Settings; rate, feedback, support, policy, version → "Help and feedback"; sync and sign out → account circle | M |
| Rest for tomorrow | Three buttons per task → one value, "Tomorrow" by default | Tap on a row: Tomorrow, Someday, Delete | S |

Dark theme uses the same roles; buttons on the plate are one step lighter than the plate.

## Open questions for the owner

- The cloud without a label (A).
- The microphone one tap further.
- Inbox without a title and counters.
- The calendar without project colours. A softer option: colour only the mark under the day.
- Share and the project bell inside ⋮.
- Language and theme in Settings, "Rate the app" in "Help and feedback" (one tap further, so fewer people may rate).
- The Telegram promo is seen less often.

## States

- Loading: placeholder rows, header and plate at once. Error: snackbar with Retry, the list from the database stays.
- Send is hidden while the field is empty. "New project" at the limit opens the current paywall.
- A guest sees "Sign in" in place of the account circle and keeps the sign-in card under the plan. A sync error is a row above the plan.
- Undo stays for a completed task, a chat action and the end of the day.

## Sizes and accessibility

- Touch targets 48 dp everywhere, also where the visible chip is 40–44 dp.
- "Add task" shortens to "Add" at 320 dp and from font scale 1.5.
- From font scale 1.5 the strip button, the plan button and the sheet tiles wrap to a new line.
- At font scale 2.0 the task card must scroll and the "My day / Calendar" row scrolls sideways.
- A tablet was not drawn: limit the plate width, keep the rail, show the project sheet as a dialog, as now.

## Order of work

1. Shared task row and `groupSegment` without borders and lines.
2. The plate.
3. Inbox header and one `HintStrip` instead of the current cards.
4. Task card, new task, project sheet.
5. Projects, My day, Calendar.
6. Chat, Overview, rest for tomorrow.

Watch out:

- `ItemDetailsSheet` and `groupSegment` are shared: one edit, screenshots of every screen that uses them.
- The plate changes height, so measure the bottom inset of a list, do not hardcode it.
- Keep ⋮ outside the scrolling tab row, with a fade at the edge.
- The project sheet and the Inbox display options read different settings; compare them row by row.
- Extend the existing components, do not write thinner twins (`CLAUDE.md`, "Reuse the v1 surface").
