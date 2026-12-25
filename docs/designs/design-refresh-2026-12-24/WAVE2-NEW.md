# Wave 2: four things the mock does not have

Platform: Android (Compose Multiplatform), light and dark. Surface mode: Operate, so familiar controls win over surprise. Contracts (`colorIndex`, `emoji`, pinned add bar) are in `WAVE2.md`; this file gives the exact look and behaviour. All colours are roles: `MaterialTheme.colorScheme.*`, `AppSurface.*`, `GistiColors.*`. New hex values exist only in section 1.1, for `GistiColors.kt`. Font: system. Radii: card and tile 24, sheet and plate 28, control = pill. Touch target of every control: 48 dp or more.

Shared motion rule: position and size on `AppMotion` spatial specs, colour and alpha on effects specs. `LocalReducedMotion`: final state at once.

## 1. Project colour and emoji
### 1.1 Palette: eight colours, two added at the end
Six hues leave no calm or cold choice next to blue, so two are added. Eight make two even rows of four. Order is storage: never reorder.

| Index | Name | solid | tint light / content light | tint dark / content dark | White on solid |
|---|---|---|---|---|---|
| 0-5 | green, blue, terracotta, violet, pink, amber | as today | as today | as today | as today |
| 6 | teal | `#0B5C63` | `#DFF1F2` / `#0E6068` | `#122E30` / `#7CCBD2` | 7.6:1 |
| 7 | slate | `#46515C` | `#E8EBEE` / `#47535F` | `#282D33` / `#B6C1CC` | 8.0:1 |

Content on its own tint: 6.2:1 or more light, 7.5:1 or more dark. Content colours as dots on the page: 5.0:1 or more in both themes.

**Trap:** `avatarTint`, `avatarContent` and `projectSolid` use `paletteIndex(key, list.size)`. With eight entries every project that has no choice would change colour. Automatic colours stay on the first six: `private const val AutoPaletteSize = 6`. Only a chosen index reaches 6 and 7. A chosen index outside the list wraps with `mod`, as `paletteTint` does now. A test pins `projectSolid(id)` for several ids to today's values.

New accessors: `projectSolid(id, colorIndex)`, `projectTint(id, colorIndex)`, `projectContent(id, colorIndex)`; `colorIndex ?: auto`.

### 1.2 `ProjectMark(colorIndex, emoji, autoKey, size, showAuto)` (new, `components/ProjectMark.kt`)
| Chosen | Drawn |
|---|---|
| emoji and colour | emoji on `projectTint` |
| emoji only | emoji on `AppSurface.recessed()` |
| colour only | plain `projectSolid` shape; in tabs and captions a 10 dp disc in `projectContent` |
| nothing | `showAuto = false`: no node, no gap. `showAuto = true`: the automatic solid |

Shape: circle below 40 dp, rounded square (radius = 30 % of size) from 40 dp. Emoji glyph = 56 % of size, set in dp (`toSp()` of a dp value), so fontScale does not push it out of the tile. Use the project's `rememberEmojiAwareText` path in `emoji/`. The mark is decorative: no semantics.

| Place | Size | `showAuto` | Details |
|---|---|---|---|
| Inbox tabs | 24 dp, colour only 10 dp | **false** | 8 dp before the title. The Inbox tab has no mark. Underline stays `onSurface` |
| Project card | 60 dp, r18 | true | No emoji: the open count (`titleLarge`, `onSolid`) stays in the solid tile. With emoji: the emoji takes the tile, the count moves to the end of the title line, `bodyLarge`, `onSurfaceVariant` |
| Card and header progress | - | true | `projectSolid` in light, `projectContent` in dark; track `outlineVariant` / `surfaceContainerHighest` |
| Project title | 48 dp, r14, 12 dp before the title | **false** | The tile is a button: opens the sheet. No choice: title starts at the 20 dp edge |
| Calendar, week bars | - | true | Bar in `projectContent` |
| Calendar, event card | fill `projectTint` | true | Emoji 14 dp before the project name in the caption |
| My day, caption under a task | emoji 14 dp or 8 dp disc | **false** | 6 dp gap |
| Next-task card | fill `projectSolid` | true | Emoji 14 dp before the project name |
| Task sheet, row "Project" | 24 dp, before the value | true | Inbox: the inbox glyph in `onSurfaceVariant` |
| Move picker, capture project chip | 24 dp | true | As above |

### 1.3 Sheet "Colour and emoji"
`AdaptiveSheetOrDialog`, scrollable, up to 88 % of the window, side padding 20 dp. Top to bottom:

1. Preview row: `ProjectMark` 64 dp, 16 dp gap, project name `titleLarge`, line `project_look_hint` `bodyMedium` `onSurfaceVariant`.
2. Heading "Colour" `titleMedium`, trailing text button "Remove" (only when a colour is chosen). Row height 48 dp.
3. Grid 4 x 2, gap 8 dp, each cell a 48 dp pill filled with the solid. Chosen: 24 dp check in `onSolid` and a 2 dp `onSurface` ring with a 2 dp gap.
4. Heading "Emoji" with the same "Remove".
5. Field "Your own, from the keyboard": 52 dp pill, `AppSurface.recessed()`, keyboard glyph. It keeps the LAST emoji grapheme typed (skin tones and ZWJ sequences whole) and closes the keyboard. Text without an emoji is not taken: supporting line `project_look_emoji_only` in `error`, polite live region. A chosen emoji that is not in the grid is shown at the start of this field.
6. Grid of 6 columns, cell 50 dp high, glyph 28 dp. Chosen: `primaryContainer` fill, 2 dp inner `primary` ring, r16.

Grid, in this order (all exist since Android 7, nothing newer): 🛒🥕🍳☕🎂🎁 🏠🛋️🔧🌱🐶🐱 👶💼💻📚🎓✏️ 💊🏃💪⚽🎮🎬 🎵✈️🎒🚗🏖️⛺ 📷💰🛠️❤️⭐🔥

A tap applies at once (`updateChecklistAppearance`); there is no Save. A second tap on the chosen cell removes it, like "Remove". Back, swipe down and tap outside close the sheet and keep the choice. Write failed: the previous mark comes back, snackbar `project_look_failed`, `AppLogger.error`.

Where it opens:
- **New project:** a 56 dp tile before the name field. Empty state: `recessed()` with a smiley glyph. The choice lives in the draft until Create.
- **Project menu:** row "Colour and emoji" right after Rename in the Inbox menu, right after Edit in the project screen's menu sheet.
- **Project title:** tap on the 48 dp tile, when there is one.
- **Long press** on a project tab and on a project card, with haptic `LongPress`. The Inbox tab has none. The menu is the visible path, long press is a shortcut.

A11y: colour cells are `Role.RadioButton` in a `selectableGroup`, named by colour ("Teal"). Emoji cells use the emoji as their label. Tabs and cards get the custom action "Colour and emoji". Tab name for TalkBack does not change. Motion: the preview tile cross-fades on the effects spec, nothing jumps.

## 2. One pinned way to add
### 2.1 Decision
The pill on the sand plate IS the add button. `AddTaskRow` leaves Inbox, My day and Calendar: two add rows above each other is the defect, and a second pinned bar would keep it. The words "Ask or add a task" become true: the tap opens one input, and after typing the user picks "add" or "Ask Gisti".

| Place | Pill leading | Pill label | Tap on the label |
|---|---|---|---|
| Inbox, My day, Calendar | mascot 40 dp, opens the chat (no keyboard) | `nav_ask_pill_label` | capture dock, cursor in the field |
| Project screen | "+" glyph on a 40 dp `recessed()` disc, part of the pill button | `nav_ask_pill_add_to` | capture dock for this project |
| Projects, Overview, Widgets view | mascot, opens the chat | `main_ask_gisti_placeholder` ("Message Gisti") | chat with the keyboard, as today |

Projects, Overview and Widgets have no capture target, so the label must not promise one. Microphone and call stay in the same place everywhere. If the label does not fit in one line (320 dp, fontScale 1.3), measure and use `nav_add_short`; the accessible name is always the full label.

### 2.2 At rest
- Plate: `AppSurface.bottomChrome()`, top corners 28 dp, as now. Pill 64 dp min, 12 dp from the plate top and sides, `bottomChromeRaised()`, 1 dp `controlOutline()`.
- **Project screen:** above the pill, on the plate itself, the line "Ask Gisti about this list": min 48 dp, no container, `tiny` mascot 32 dp, `labelLarge` `onSurface`, chevron 20 dp `onSurfaceVariant`. Order: 4 dp, line, pill, 12 dp, system navigation. It replaces the dashed `AppAiInviteRow` in the list and keeps its click, analytics and conditions. The mascot is in this line and not in the pill, so each action has one door.
- **The list ends above the plate.** On tabs this holds already (`weight(1f)`). On the project screen the resting plate leaves `CaptureDockOverlay` and takes its place in the layout; only the open dock stays an overlay. Bottom content padding of every list: 16 dp. Nothing scrolls under the plate; behind its shoulders is the page.
- The resting plate disappears while a list is in selection or reorder mode, as today.
- Empty screens keep `FirstRowCard`; it opens the same dock. The empty state's own "add" button is not drawn a second time.
- Analytics: `OnAddTaskRowClick` stays, `source = "pinned_bar"`. `CHAT_FAB_TAPPED` is not sent for this tap on the three capture tabs.

### 2.3 Open: `QuickCaptureDock`, extended
Same component, same overlay host, same scrim (45 %), same focus code: the field takes focus on mount, the keyboard rises with the dock. No second tap.

1. **Card** (`AppSurface.card()`, r24, 2 dp `primary` ring in focus): text field, star "Important" at the end; hairline; due rail. Recognised words in the text are tinted `primaryContainer` / `onPrimaryContainer` and repeated as the first chip of the rail with a cross that drops the date. Nothing changes in the rail's logic.
2. **Action row** (new, 8 dp under the card, 48 dp):
   - start: project chip: `ProjectMark` 24 dp, name `labelLarge` with ellipsis, chevron 18 dp, min width 72 dp. Tap opens `InboxMoveProjectPicker`; the draft stays, the keyboard comes back after the choice. Default: the open page in the Inbox, the system Inbox in My day and Calendar. Remembered while the dock is open.
   - on the project screen this place holds the existing attach button; the project is fixed and named in the placeholder.
   - end: "Ask Gisti" (mascot 28 dp and text, `bottomChromeRaised()` pill, 48 dp), then the add disc: 48 dp `primary`, arrow up 24 dp `onPrimary`. Blank text: disc `onSurface` 12 % with glyph 38 %, not clickable. Keyboard Done = add.
   - under 340 dp or fontScale 1.3 and more "Ask Gisti" is the mascot alone, with the same accessible name.
3. **Sources**, only while the field is blank: one scrolling 48 dp row, "Or a list from" `bodyMedium` and then the four existing pills Photo, File, Link, Voice. With text or an open planner the row folds (`CollapsibleSourceRow`). It replaces the two-line section, so the dock grows by one row only.

"Ask Gisti" closes the dock and opens the chat: with text it sends the text as one message (the chat's normal route and price) with the project as context; without text it opens the chat with the keyboard. The dock's draft is cleared only after the message is in the chat. Hidden while files are staged for a task.

After an add: the field clears, the dock stays, the new row appears in the list behind the scrim. The project chip stays, the date returns to the screen's default. All of today's capture stays: Smart-Add, presets, planner, repeat, important, attachments (project screen), sources, limits and their messages.

Back: first closes the planner or picker, then the keyboard and dock together, then leaves the screen. The draft text survives closing, as today. Tap outside: the existing `detectCaptureDockDismissTap`. Chat from the dock: Back returns to the tab with the dock closed.

States: loading project list: chip shows the name it has, no spinner. Add failed: text comes back into the field, snackbar with the reason. Limit reached: existing limit message.

### 2.4 Wide screens (rail, 600 dp and more)
The same plate at the bottom of the content pane, over its full width, without tabs; pill, dock card and action row are centred, max 640 dp. The "+" and the chat button leave the rail and the drawer: the bar does both on every tab. In two panes the bar belongs to the list pane, the project bar to the detail pane; only one dock can be open.

A11y: the pill group is read first (`traversalIndex` as now): "Open the chat with Gisti", "Ask or add a task", "Voice input", "Voice call". Dock order: field, important, rail, project, ask, add, sources. Project chip: "Project: Groceries. Change". Motion: no morph from pill to dock (a deliberate earlier decision); the plate leaves as the dock enters.

## 3. Chat start
Order on the screen: header, headline with mascot, **one** main card, up to four quiet chips, sources. No list of rows.

1. Headline (`headlineMedium`, w600, balanced) at the 20 dp edge, existing texts. Mascot `idle` 104 dp at the end; it stands on the card, overlapping it by 14 dp.
2. **Main card:** `GistiColors.inboxSolid`, r24, min 104 dp, padding 20 dp. Title `titleLarge` and reason `bodyMedium` in `onSolid`; 44 dp `onSolid` disc with an arrow in `inboxSolid`. The whole card is one button. The first match wins:

| Data | Title | Reason |
|---|---|---|
| `leftToday > 0` | `chat_start_plan` | next timed task: `chat_start_next`; no time known: no second line |
| `leftToday == 0`, `undated > 0`, chat over the Inbox | `chat_prompt_triage_inbox` | `chat_start_wait_reason` |
| `undated > 0` elsewhere | `chat_start_wait` | `chat_start_wait_reason` |
| otherwise, or no summary yet | `chat_start_list` | `chat_start_list_reason` |

3. **Chips**, 12 dp below: the other actions, without the one on the card: Find what can wait, Triage inbox (over the Inbox only), Write a list for me, Remind me. Text only, 44 dp body in a 48 dp target, `recessed()`, `bodyLarge` `onSurface`, wrap, gap 8 dp. No icons, no reasons.
4. **Sources**, heading `empty_have_title`, four equal tiles in one row: Photo, File, Link, Voice (`analyze_source_*` short labels). Tile: min 72 dp, r20, no fill, 1 dp `outlineVariant`, glyph 24 dp over `labelMedium`. Photo and Link do what the rows do now; File opens the PDF picker; Voice starts dictation in the composer. The group is pushed to the bottom when there is room, 20 dp under the chips when there is not.

"New list" moves into the plus sheet (section 4). Same actions as now: card and chips prefill the composer and never send; triage is the host's one-tap turn.

States: summary loading: neutral `chat_empty_title` and the "write a list" card, no skeleton; when data arrives the card cross-fades once. No credits: banner as now, one white `StartActionRow` "New list"; card, chips and sources go. Offline: the start stays, sending keeps the question (board Offline). Keyboard up: mascot and sources leave, headline, card and chips scroll above the composer. fontScale 1.3 and more: no mascot. Wide: column max 640 dp.

A11y: headline is a heading; card is read as "Fit everything into today. Next: Pick up the parcel, 17:00, button". Motion: on first opening the mascot settles onto the card (translate 12 dp, spatial default); nothing else moves.

## 4. Chat composer
Why it looked cheap: four icon styles in one row (outlined picture, thin clip, filled microphone, filled phone), loose at different optical sizes. Public coverage of Gemini (9to5Google, May and October 2025) and ChatGPT (Android Authority, January 2026) shows the shared answer: one plus that opens a sheet, a microphone in its own circle, one accented voice or send button. We take the principle and keep our plate, colours and phone.

### 4.1 Layout
White card (`AppChatColors.raised()`), r28, 12 dp from the sides, 1 dp `contentOutline()`; focus: 2 dp `primary`. Field: `bodyLarge`, padding 20 / 16 / 20 / 8 dp, 1 to 4 lines, then it scrolls inside. Tool row under it: plus at the start; microphone and main button at the end.

All three are **40 dp discs in 48 dp targets**, visible gap 8 dp, 8 dp from the card edge: 20 + 8 = 28, so the discs are concentric with the corner. Plus and microphone: `recessed()` (dark: `surfaceContainerHighest`), glyph 22 dp `onSurface`. Main: `primary`, glyph `onPrimary`. The Ask pill keeps its 48 dp call disc, with the same new glyphs.

| State | Field | Start | Microphone | Main button |
|---|---|---|---|---|
| Empty | hint `onSurfaceVariant` | plus | microphone | **call** (no calls on the platform: send, disabled) |
| Text or files | text; files as 56 dp thumbnails, r14, above it | plus | microphone (adds to the text) | **send** |
| Recording | live transcript when there is one, else `chat_recording` | cross = cancel | level bars and time | **check** = finish, the text goes into the field |
| Transcribing | existing status, live region | disabled | progress ring 24 dp | disabled |
| Answer on the way | `chat_working`, field stays editable | plus | disabled | **stop** |
| Disabled | - | glyph 38 % | glyph 38 % | `onSurface` 12 %, glyph 38 % |

- Microphone: a tap starts, check or cross ends. Press and hold with drag-up cancel keeps working as it does now. Level bars: 3 dp wide, gap 4 dp, 6 to 28 dp high, `primary`; under reduced motion a still row, the time still runs.
- Stop is **new behaviour**: `ChatViewModel` has no cancel today. `OnStopAnswer` stops waiting; the user's message stays; changes that were already made stay and show the existing undo card. Until this exists the main button is a disabled send with the progress ring, not a stop that does nothing.
- Main button change: glyph cross-fade on the effects spec, disc does not move or resize. The slot never jumps between call, send, check and stop.
- fontScale 2: discs and glyphs keep their size, the field grows. Back closes the keyboard first, then the chat.

### 4.2 Glyphs
One family, `ImageVector` 24 x 24, no fill, stroke 2.0 (`onSurface` or `onPrimary`), round caps and joins. Put them in `components/gisti/GistiIcons.kt`; the pill, dock, chat composer and source tiles all use them.

| Name | Path |
|---|---|
| Plus | `M12 5V19M5 12H19` |
| Mic | `M12 3.5A3 3 0 0 1 15 6.5V11.5A3 3 0 0 1 9 11.5V6.5A3 3 0 0 1 12 3.5ZM5.5 11.5A6.5 6.5 0 0 0 18.5 11.5M12 18V21` |
| Call | `M5 4H9L10.5 8.5L8 10.5A12 12 0 0 0 13.5 16L15.5 13.5L20 15V19A1.5 1.5 0 0 1 18.4 20.5A15.5 15.5 0 0 1 3.5 5.6A1.5 1.5 0 0 1 5 4Z` |
| Send | `M12 19.5V5M5.5 11.5L12 5L18.5 11.5` |
| Check / Close | `M5 12.5L9.5 17L19 7.5` / `M6 6L18 18M18 6L6 18` |
| Stop | filled square 12 x 12 at (6, 6), corner 3, no stroke |
| Photo | `M6.5 4.5H17.5A2 2 0 0 1 19.5 6.5V17.5A2 2 0 0 1 17.5 19.5H6.5A2 2 0 0 1 4.5 17.5V6.5A2 2 0 0 1 6.5 4.5ZM9 9.2H9.01M5 16.5L9 12.5L12 15.5L15.5 11.5L19.5 16` |
| File | `M13.5 3.5H7A1.5 1.5 0 0 0 5.5 5V19A1.5 1.5 0 0 0 7 20.5H17A1.5 1.5 0 0 0 18.5 19V8.5ZM13.5 3.5V8.5H18.5M9 13H15M9 16.5H13` |
| Link | `M10 14A4 4 0 0 0 15.7 14L18.7 11A4 4 0 0 0 13 5.3L12 6.3M14 10A4 4 0 0 0 8.3 10L5.3 13A4 4 0 0 0 11 18.7L12 17.7` |
| Text / Audio | `M5 7H19M5 12H19M5 17H13` / `M5 10V14M8.5 7V17M12 4.5V19.5M15.5 7V17M19 10V14` |

### 4.3 Plus sheet (`ChatAttachmentSourceSheet`, restyled)
Title "Add to the message" `titleLarge`. Row of four tiles as in section 3 with `AppSurface.card()` fill: Photo, PDF, Text file, Audio (the four existing sources). Below, two 64 dp rows: "Paste a link" (`onLink`, or its prefill) and "New list" / "By hand, no credits" (`onNewList`; no row without the action). A tap closes the sheet, then opens the system picker. Back closes the sheet; the text stays. Labels at fontScale 1.3 on 320 dp fit; longer ones wrap to two lines, the tiles grow together.

## 5. Mascot in these places
Decorative everywhere (the control beside it has the name). Never on a coloured mark or inside a list row. One large mascot per screen.

| Place | Pose | Size | Motion |
|---|---|---|---|
| Ask pill, "Ask Gisti", project line, credits chip | `tiny` | 40, 28, 32, 24 dp | none |
| Chat start | `idle` | 104 dp | settles once; blink every 5 s if a blink frame exists |
| Recording (large dictation screen) / waiting for the answer | `listen` / `think` | 120 / 32 dp | scale 1.00 to 1.03 / still image with the status text |
| Morning summary sheet, All done | `happy` | 72, 120 dp | none |
| Good night | `sleep` | 120 dp | none |

## 6. Morning summary time
Overview row: bell, "Morning summary", value "8:00" or "Off". Opens a sheet: title, one explaining line, `happy` mascot 72 dp; `AppSwitch` row "Send it"; four tiles 56 dp, r20, gap 8 dp: 7:00, 8:00, 9:00, Other. Chosen: `primary` / `onPrimary`, others `recessed()`. "Other" opens the existing time picker and then shows that time. Under 340 dp or from fontScale 1.3 the tiles are 2 x 2. Time format follows the system. Applied at once; Back keeps it. Switch off: tiles stay readable but `onSurfaceVariant`; a tap on a tile turns the summary on. No notification permission: turning on runs the Perm flow first, and a refusal returns the switch to off with the Denied text. The line promises "Nothing due, nothing sent", so the worker must skip an empty day.

## 7. New strings
| key | EN | RU | HI |
|---|---|---|---|
| `nav_add_short` | New task | Новое дело | नया टास्क |
| `capture_ask_gisti` | Ask Gisti | Спросить | Gisti से पूछें |
| `capture_ask_gisti_a11y` | Ask Gisti about this text | Спросить Gisti об этом | इसके बारे में Gisti से पूछें |
| `capture_project_a11y` | Project: %1$s. Change | Проект: %1$s. Изменить | प्रोजेक्ट: %1$s. बदलें |
| `capture_sources_inline` | Or a list from | Или список из | या इनसे सूची |
| `project_look_title` | Colour and emoji | Цвет и смайлик | रंग और इमोजी |
| `project_look_hint` | Shows in tabs, cards and the calendar | Видно во вкладках, карточках и календаре | टैब, कार्ड और कैलेंडर में दिखता है |
| `project_look_colour` / `project_look_emoji` | Colour / Emoji | Цвет / Смайлик | रंग / इमोजी |
| `project_look_remove` | Remove | Убрать | हटाएँ |
| `project_look_own` | Your own, from the keyboard | Свой, с клавиатуры | अपना, कीबोर्ड से |
| `project_look_emoji_only` | Pick an emoji on the keyboard | Выберите смайлик на клавиатуре | कीबोर्ड पर कोई इमोजी चुनें |
| `project_look_failed` | Couldn't save the look. Try again | Не удалось сохранить. Попробуйте ещё раз | सेव नहीं हुआ। फिर कोशिश करें |
| `project_colour_0` ... `_7` | Green, Blue, Terracotta, Violet, Pink, Amber, Teal, Slate | Зелёный, Синий, Терракотовый, Фиолетовый, Розовый, Янтарный, Бирюзовый, Серый | हरा, नीला, टेराकोटा, बैंगनी, गुलाबी, एम्बर, फ़िरोज़ी, स्लेटी |
| `chat_start_next` | Next: %1$s, %2$s | Дальше: %1$s, %2$s | अगला: %1$s, %2$s |
| `chat_plus_description` | Add a photo, file or link | Добавить фото, файл или ссылку | फ़ोटो, फ़ाइल या लिंक जोड़ें |
| `chat_plus_title` | Add to the message | Добавить к сообщению | मैसेज में जोड़ें |
| `chat_plus_link` / `_reason` | Paste a link / Gisti turns the page into a list | Вставить ссылку / Gisti соберёт список со страницы | लिंक पेस्ट करें / Gisti पेज से सूची बनाएगा |
| `chat_plus_new_list_reason` | By hand, no credits | Вручную, без кредитов | खुद बनाएँ, बिना क्रेडिट |
| `chat_recording` / `chat_working` | Listening… / Gisti is working… | Слушаю… / Gisti думает… | सुन रहा हूँ… / Gisti काम कर रहा है… |
| `chat_record_cancel` / `chat_record_finish` / `chat_stop` | Cancel recording / Finish recording / Stop | Отменить запись / Закончить запись / Остановить | रिकॉर्डिंग रद्द करें / रिकॉर्डिंग पूरी करें / रोकें |
| `morning_summary` / `morning_summary_on` | Morning summary / Send it | Утренняя сводка / Присылать | सुबह का सारांश / भेजें |
| `morning_summary_hint` | One notification with your tasks for the day. Nothing due, nothing sent. | Одно уведомление с делами на день. Дел нет, уведомления нет. | दिन के टास्क की एक सूचना। कुछ न हो तो सूचना नहीं। |
| `morning_summary_off` / `morning_summary_other` | Off / Other | Выкл. / Другое | बंद / अन्य |

## 8. Acceptance
Frames: 360 light and dark, 320 RU fontScale 1.3, 412 HI, 360 fontScale 2.0, 840 rail. Check on each: 40 tasks in every list, the last row fully visible above the plate; a project name of 60 characters; emoji with ZWJ and a skin tone; colour only, emoji only, both, none; dock with keyboard at 320 x 568; a prefilled four-line message; no credits. Build order: palette and `ProjectMark` with its test; glyph set; pill labels and dock action row; the three tabs and the project plate; sheet; chat start; composer and plus sheet; summary sheet. Handoff: `@compose-expert` for sections 1 to 4 and 6; `@feature-expert` for `chat_start_next` data, dock-to-chat handoff, `OnStopAnswer`, appearance intents and the summary time.
