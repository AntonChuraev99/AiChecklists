# Design refresh 2026-12-24: implementation spec

Pictures: `shots/*.png` next to this file (390 dp wide, @2x, local only). Exact numbers: `source/Main.dc.html`,
`source/Cloud.dc.html`. Paths below are relative to `.../homesearchchecklist/`.

The refresh sits ON TOP of the shipped "Soft & tactile" design. When a picture and shipped behaviour disagree,
behaviour wins: no gesture, animation guard, a11y rule or analytics event may be lost.

## Deliberate differences from the pictures

- **Font:** the system font stays. No font file is added.
- **Search icon** in the header: not drawn, the app has no search.
- **List / Widgets switch (`HomeViewSwitch`):** untouched (owner).
- **Bottom plate tone and shape:** the sand plate with the pill and four tabs stays (earlier owner decision).
  Only the contents of the pill change.
- **"Earlier" conversations and "new chat":** the app keeps one conversation. No fake history. "Clear chat" stays
  where it is.
- **Colours:** existing roles only (`MaterialTheme.colorScheme`, `AppSurface`, `GistiColors`). New roles are listed below.

## 1. Foundation (`core/designsystem`, `composeApp/navigation/V2NavigationShell.kt`)

### GistiCloud (new, `components/gisti/GistiCloud.kt`)
`GistiCloud(modifier, width: Dp, mood: GistiCloudMood = Idle, color = primary, faceColor = onPrimary, animated: Boolean = false)`.
Canvas, viewBox 64x48, height = width * 0.75. Decorative: no semantics of its own.

- Body: `M9 46A9 9 0 018.700 28A13.600 13.600 0 0126.900 17.800A16.300 16.300 0 1159 24.300A12.200 12.200 0 0152.700 46Z`
- Eyes: circles at (24,32) and (44,32), r 2.9; r 3.6 when width < 44dp. Think: cy 30. Listen: r + 0.6.
- Lines: stroke 2.5 (3.2 when width < 44dp), round caps.
  - Idle `M30 35.5C31.8 38.6 36.2 38.6 38 35.5`; small `M29.5 35.5C31.5 39 36.5 39 38.5 35.5`
  - Listen `M32 37.5C33 38.6 35 38.6 36 37.5`
  - Think `M32.5 37.2H37`
  - Happy (no round eyes) `M20.5 32.5C22 29 26 29 27.5 32.5M40.5 32.5C42 29 46 29 47.5 32.5M29.5 36C31.5 40 36.5 40 38.5 36`
  - Sleep (no round eyes) `M20.5 31.5C22 34.5 26 34.5 27.5 31.5M40.5 31.5C42 34.5 46 34.5 47.5 31.5M32 38.3C33 39 35 39 36 38.3`
- Motion only when `animated`: blink every 5 s (Idle), breathe 1.1 s (Listen) / 4 s (Sleep), eyes left-right 1.6 s (Think).
  Read in the draw phase. No motion under `LocalReducedMotion`. Paths are parsed once.
- Every place that shows `SparkleTile` as Gisti's face shows the cloud instead: Ask pill, chat header, chat empty state,
  message avatar, glass dock, `InboxConvertIllustration`. `AppCreditsChip`: the sparkle glyph becomes a small cloud.
  `AutoAwesome` as an icon of a feature in a list (paywall, templates, analyze, updates) stays.

### AppPageTabRow (replaces `AppPageChipRow`; keep every behaviour in that file's KDoc)
Text tabs: title `titleMedium` w500 and an optional count in `bodyMedium`. Selected: `onSurface` + a 3dp rounded underline as
wide as the tab content, growing from its centre (280 ms, draw phase; instant under reduced motion). Unselected:
`onSurfaceVariant`, no underline. Row 48dp min, gap 24dp, starts at 20dp, packed from the start (not centred). No dot, no
icon, no pill, no border. Title max 180dp with ellipsis. `Role.Tab`, `selected`, `selectableGroup`, auto-centre on selection stay.
Model: `PageTab(title: String, count: Int? = null)`. Hidden for a single page.

### NextTaskCard (new, `components/NextTaskCard.kt`)
Large coloured card, radius 24dp, text white. Primitives in, no domain types.
- `NextTaskCardCompact(title, timeText, containerColor, onClick, onDone, doneDescription)`: bell + time line, title
  `titleLarge` up to 2 lines, 52dp white round button with a check in the card colour.
- `NextTaskCardFull(title, projectName, relativeText, timeText, containerColor, onClick, onDone, onLater)`: project and
  relative time on top, title `headlineSmall`, then "Done" (white pill), "1 hour later" (white 18% pill), large time at the end.
  At fontScale >= 1.3 or 320dp the time drops to its own line. Overdue: `relativeText` says so, colour does not change.
- Colour comes from `GistiColors.projectSolid(checklistId)` / inbox. New role: deep project fills, white text >= 4.5:1:
  blue #0B4F9E (inbox and palette 1), green #14663A, terracotta #9A3F0B, violet #54309C, matching the existing 4-colour palette
  order of `avatarContent`. Same values in dark.

### FirstRowCard, ActionRow (new, `components/EmptySheet.kt`)
- `FirstRowCard(placeholder, onClick)`: card with an empty round check, a thin `primary` cursor bar (blinks 1 s, static under
  reduced motion) and the placeholder. The whole card is one button; it opens the existing capture dock.
- `StartActionRow(icon, text, onClick, position: GroupPosition, supporting: String? = null)`: 56dp min row of a grouped card.

### Ask pill (`AskGistiBar`, style `ChromePill`)
Leading cloud 40dp in a 48dp+ target (`onCloudClick`, own button, "Open the chat with Gisti") replaces "+"; label; mic;
call button 48dp `primary` disc with a phone glyph (`Icons.Filled.Call`). The label ellipsizes in one row. `GistiCallButton` is shared
with the chat composer, so both change together. The attach entry moves into the chat composer, which already has it.

### Strings (EN, RU, HI, added in this stage for all stages)
| key | EN |
|---|---|
| `nav_ask_pill_label` (value changes) | Ask or add a task |
| `nav_ask_pill_cloud_description` | Open the chat with Gisti |
| `nav_ask_pill_add_to` | Add to %1$s |
| `my_day_tab` | My day |
| `my_day_left` (plural) | %1$d left |
| `my_day_all_done` | All done |
| `my_day_done_today` (plural) | %1$d task(s) done today |
| `next_task_done` | Done |
| `next_task_later` | 1 hour later |
| `next_task_in_minutes` | In %1$d min |
| `next_task_time_in_minutes` | %1$s, in %2$d min |
| `next_task_mark_done` | Mark "%1$s" as done |
| `next_task_moved` | Moved to %1$s |
| `empty_first_row` | What don't you want to forget? |
| `empty_first_item` | Add the first item |
| `empty_first_today` | Add something for today |
| `empty_try_title` | Try one of these |
| `empty_try_1` / `_2` / `_3` | Call mum tonight / Buy milk and eggs / Gym tomorrow at 18:00 |
| `empty_have_title` | Already have it somewhere? |
| `empty_have_photo` | Photo of a paper list |
| `empty_have_file` | PDF or file |
| `empty_have_link` | Link to a page |
| `empty_have_voice` | Say it out loud |
| `empty_ask_gisti_list` | Let Gisti write the list |
| `chat_start_left` (plural) | %1$d left today. Where do we start? |
| `chat_start_clear` | Nothing due today. What's on your mind? |
| `chat_start_plan` | Fit everything into today |
| `chat_start_wait` | Find what can wait |
| `chat_start_wait_reason` (plural) | %1$d task(s) have no date |
| `chat_start_list` | Write a list for me |
| `chat_start_list_reason` | A trip, a dinner, a move |
| `chat_composer_hint` | Ask or add a task |

RU uses natural wording, not word-for-word; Hindi follows the tone of the file. Apostrophes are literal.

## 2. Home (`feature/home`)
- **Inbox:** `AppPageTabRow` with open counts; compact next-task card as the first list item after the banners, Inbox page and
  project pages alike, then the sections. The card shows the nearest open task with a time today, from one hour ago onwards.
  That task is NOT repeated in the sections below. No such task: no card. Tap opens `ItemDetailsSheet`; check completes it through the
  same intent as the row, with the same undo and rail behaviour. The count line under the header goes away unless it carries the date.
- **Calendar tab:** see how Today and Calendar are switched now; the switch becomes `AppPageTabRow` ("My day", "Calendar").
  Title: "%d left" or "All done". Full next-task card on My day. "1 hour later" moves the reminder by one hour through the existing reminder
  path (never a second writer) and shows "Moved to 18:00".
- **All done:** happy cloud + "6 tasks done today". No confetti, no coloured plate.
- **Empty Inbox:** `FirstRowCard`, "Try one of these" (tap puts the text into the capture dock, does not save silently), "Already have it
  somewhere?" with photo, file, link, voice (all four existing sources stay).
- **Empty project page and empty project screen:** "Add the first item", "Let Gisti write the list" (opens chat with the project
  context), photo, voice.
- **Empty My day:** "Add something for today", then up to 4 undated open tasks with a "Today" button if the data is already
  available to the ViewModel.
- **Project screen:** bottom line = cloud, "Add to Groceries", mic, call. Every function of the current bottom area stays reachable.

## 3. Chat (`feature/aichat`, `composeApp` overlay)
- One full conversation screen on the page background: a tap on the pill or the cloud opens it at full height, not a half-height card.
  Pill text tap: keyboard up. Cloud tap: no keyboard.
- Header: collapse chevron, spacer, cloud + credits, existing settings entry.
- Start: cloud 84dp (animated), headline from real data (`chat_start_left` / `chat_start_clear`), three `StartActionRow`s with a reason.
  Tap prefills the composer, as today. At fontScale >= 1.3 the cloud steps aside.
- Composer: white card r28, field on the first line, second line: photo, attach, mic, and one blue button (call when empty, arrow when
  there is text).
- Messages: Gisti's answers have no bubble and no avatar per message; the user's message keeps `userBubble`. Copy, thumbs up and down only under the
  last answer. Choice cards, plan preview, undo, out-of-credits banner and memory toggle keep their logic and get the same card
  style (white, r24, round/square checks per the rules).
- Thinking: small animated cloud (Think) + the existing status text.
- Not in this change: free "Add" preview while typing, step-by-step tool log, follow-up chips. They need new data from the agent or a local parser.

## Acceptance for every stage
- Roborazzi frames looked at by the author: 360 light, 360 dark, 320 RU fontScale 1.3, 412 HI. Nothing clipped, nothing under the bars.
- Existing logic tests are not weakened. Golden PNGs of changed components are re-recorded, unrelated ones are not touched.
- No string literals, no new hex outside `theme/`.
