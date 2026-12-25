# UX audit: the screens SPEC.md does not cover

Date: 2026-12-25. Audit only, no code was changed. The principles used as the yardstick are in [SPEC.md](SPEC.md):
the main thing on a light card without borders, the exception instead of the norm, one main action and one blue
accent per screen, one hint at most, frequent actions in one tap.

Out of scope: Inbox, My day, calendar, projects, task card, chat layout, Overview, wrap up (all in SPEC.md),
onboarding (designed separately), Paywall.

## How to read this

- Every screen is judged as two people: someone who opens it for the first time, and someone who uses the app daily.
- Scores are 1 to 5. **3s** clear in three seconds, **1A** one main action, **Hi** hierarchy, **Sp** spacing and grid,
  **Tx** texts, **Lf** large font. A dash means it was not seen or does not apply.
- **By code** means no screenshot existed. Those scores are estimates from the layout code, the large-font score most of all.
- Size: **S** up to half a day, **M** one or two days, **L** more.
- Patterns from other apps are quoted from general knowledge; they were not re-checked for this audit.

## Ranking, weakest first

Ordered by the average score; close calls go to the screen people meet more often.

| # | Screen | 3s | 1A | Hi | Sp | Tx | Lf | Evidence |
|---|---|---|---|---|---|---|---|---|
| 1 | Reminder sheet, Repeat tab | 2 | 2 | 2 | 2 | 3 | 3 | screenshot |
| 2 | Chat settings and "how credits work" sheets | 3 | 2 | 3 | 3 | 1 | - | screenshot |
| 3 | Templates | 3 | 2 | 2 | 3 | 3 | 2 | by code |
| 4 | Telegram, connected and waiting | 3 | 2 | 2 | 3 | 3 | 2 | screenshot |
| 5 | Subscription status | 3 | 1 | 3 | 3 | 2 | 3 | by code |
| 6 | MCP connection | 2 | 3 | 3 | 3 | 2 | - | screenshot |
| 7 | Analyze, choosing a source | 2 | 3 | 2 | 3 | 2 | 4 | screenshot |
| 8 | Call summary | 4 | 2 | 2 | 3 | 3 | 2 | screenshot |
| 9 | Fills list | 2 | 3 | 3 | 3 | 2 | 3 | by code |
| 10 | Updates feed | 3 | 2 | 2 | 3 | 3 | 3 | by code |
| 11 | Weekly list | 3 | 2 | 3 | 2 | 4 | - | screenshot |
| 12 | Fill detail | 3 | 3 | 3 | 2 | 3 | 3 | by code |
| 13 | Template preview | 4 | 4 | 3 | 2 | 3 | 3 | by code |
| 14 | Splash | 3 | - | 3 | 4 | 2 | 4 | by code |
| 15 | Folder dialogs on a wide window | 4 | 4 | 3 | 2 | 3 | - | screenshot |
| 16 | Share | 4 | 3 | 3 | 3 | 3 | 4 | by code |
| 17 | Add to checklist picker | 3 | 4 | 3 | 3 | 3 | 4 | by code |
| 18 | Chat card "Which list?" | 3 | 4 | 3 | 4 | 2 | 4 | screenshot |
| 19 | Reminder sheet, Once tab | 4 | 4 | 3 | 3 | 3 | 4 | screenshot |
| 20 | Telegram, not connected | 4 | 5 | 4 | 4 | 3 | 2 | screenshot |
| 21 | Analyze, waiting and failed | 4 | 4 | 4 | 4 | 3 | 4 | screenshot |
| 22 | Create project, new layout | 4 | 4 | 4 | 4 | 4 | - | by code |
| 23 | Reminder sheet after the first list | 5 | 5 | 4 | 4 | 5 | 2 | screenshot |
| 24 | Analyze, reviewing the result | 5 | 5 | 4 | 3 | 5 | 3 | screenshot |
| 25 | Chat cards: create, batch | 4 | 5 | 4 | 4 | 4 | - | screenshot |
| 26 | Settings | 5 | - | 4 | 4 | 4 | 4 | by code |
| 27 | Rating survey | 5 | 5 | 4 | 4 | 4 | - | by code |
| 28 | Call in progress | 5 | 5 | 4 | 3 | 5 | 5 | screenshot |
| 29 | Voice input card | 5 | 5 | 4 | 4 | 5 | - | screenshot |
| 30 | Chat card "draft task" | 5 | 4 | 5 | 5 | 5 | - | screenshot |
| 31 | Microphone permission in a call | 5 | 5 | 5 | 5 | 5 | 5 | screenshot |

**The pattern.** The strong screens each ask one question and answer it (31, 30, 29, 28, 24). The weak ones do two jobs at
once: sell and serve (Telegram, Subscription status, Updates), or show every setting at full weight (Reminder, Templates).

## Ten fixes with the best "user notices / cost" ratio

Each block touches its own files. They all may add strings to `core/designsystem` `strings.xml` (en, ru, hi), which is
the one shared file: append in separate places, or let one person merge the strings.

### 1. Reminder sheet: stop ticking what is not chosen, show real times (S, then M)

Files: `feature/checklist/.../ui/reminder/ReminderSheet.kt`, `ReminderDeliveryRow.kt`.

- **S, do it first.** `RepeatTypeOption` draws `Icons.Outlined.CheckCircle` for an option that is *not* selected
  (line 778), so all eight repeat options look ticked. Use an empty ring, or the standard radio.
- **S.** Presets say "Tomorrow morning" without the hour. Put it at the right edge: "Tomorrow morning ... 9:00",
  "Tomorrow evening ... 18:00", "In 1 hour ... 15:20". The hours already exist in `OnceTabContent`. The sheet shown after
  the first list already does this; Todoist and Google Tasks do the same.
- **M.** Put the presets in one borderless group instead of one outlined card each. Pin Save under the scrolling part.
  Hide "Ends: Never" and "Reset ticks" under "More" until they differ from the default.
- **S.** "Where all reminders go" is an app-wide setting in the middle of one task's choice. Show one grey line at the
  bottom ("Arrives on this phone. Change"), and keep the expanded choice behind it.

### 2. Analyze: give the "not enough credits" state a way out (S)

File: `feature/analyze/.../presentation/AnalyzeScreen.kt` (around lines 307-330).

- Today: a dead grey button and a red line "Get more to continue" with nothing to tap. The failed state of the same
  screen does offer an upgrade (`AnalyzeJobIntent.OnUpgradeClick`, line 251).
- Replace the disabled button with an enabled "Get more credits" that opens the same place.
- The dock shows the price and the balance as two bare numbers. Name both: "Costs 20 credits, you have 60".

### 3. Analyze: say what the person will get (M)

Files: `feature/analyze/.../presentation/AnalyzeSourcePicker.kt`, `AnalyzeScreen.kt` (after fix 2, same owner).

- "AI Analysis", "Choose a source", "Analyze" describe the machine. Use "Make a list from...", then "Make a list".
- Replace six equal outlined pills with rows that carry a benefit: "Photo: a recipe, a note, a whiteboard",
  "File: PDF, Word, text", "Link", "Text", "Voice". PDF and File become one row; both formats stay supported.
- After choosing: a thumbnail or file name with "Replace". Now the word "photo" appears twice, the picture never does,
  and the row still says "Choose".
- Waiting: the mascot is enough, drop the spinner next to it. "Reading your photo" beats "Analyzing your content".

### 4. MCP: from a poster to two steps (S-M)

File: `composeApp/.../mcp/McpScreen.kt`.

- The gradient sparkle tile (`HeroSparkleTile`, line 196), the gradient button (line 173) and the icon tiles are exactly
  the generic AI look the refresh removes. The title "Gisti MCP" means nothing to most people.
- Title "Claude and other apps". One sentence. Then "1. Copy the address" with the address and a copy button, then
  "2. Paste it into your app's connectors". The address now sits below the main button although copying it is the task.
- Move the long guide link to the end as text.

### 5. Telegram: separate "connect" from "connected" (S-M)

File: `composeApp/.../telegram/TelegramScreen.kt`.

- **Connected:** no hero, no benefits. Account row, where reminders go, "Open the bot", red text "Disconnect". A returning
  person comes for the reminder choice, which now sits under a sales pitch and a second logo.
- **Waiting for confirmation:** steps first. In Russian at a 1.5 font on a narrow phone, "Open the bot, tap Start" is
  below the first screen at the only moment it matters.
- **Not connected:** keep, but drop the benefits that repeat the paragraph above.

### 6. Weekly list: bring it into the redesign (M)

Files: `feature/home/.../detail/ChecklistDetailScreen.kt` (square checkboxes at lines 2981, 3890, 3957; sparkle at 1335
and 3794), `detail/weekly/WeeklyChecklistDetailContent.kt`.

- Round checkboxes and one group per day, as in every other list. Now each task is its own bordered card with a square
  box, so about three tasks fit on a screen.
- Each day offers "+" *and* a ghost "Add for Wednesday" field. Keep one.
- Replace the sparkle in the header with the cloud.

### 7. Templates: find instead of scroll (M)

Files: `feature/create/.../templates/TemplatesScreen.kt`, `preview/TemplatePreviewScreen.kt`.

- Fifteen horizontal carousels hide most templates off-screen. Show the search field at once, then category chips and a
  vertical list: emoji, name, "12 tasks". Notion and Todoist template galleries both lead with search and categories.
- Remove "Tap to use" from every card and the bare number badge.
- The pinned "My Week" button turns into "Become Pro to Unlock More" without saying what is locked. Make it a normal row,
  "My Week", with a lock and "One weekly list on the free plan".
- Remove the 36 hard-coded colours; the light tiles will glare in the dark theme.
- Preview: reuse the look of the Analyze review (tap a row to leave it out) instead of bordered cards with a fake checkbox
  and an X.

### 8. Call summary: one row, one weight (S-M)

Files: `feature/voicecall/.../presentation/VoiceCallFullState.kt`, `components/VoiceActionRow.kt`.

- Yellow "New" / "Updated" badges, a chevron and "Undo" compete in each row, and the badge column jumps between rows with
  and without "Undo". Use a name with a grey line below ("New, Fri 20:00") and a fixed column for "Undo".
- "All from what you said" is filler. Drop it.
- Three buttons compete. Keep "Done" solid; make "Ask in chat" and "Call again" text buttons.
- If nothing was created, give an example: "Try: add milk and bread to Shopping".
- The free-limit state uses a gradient button (line 369). Use the solid one.

### 9. Chat sheets: remove the internal language (S)

Files: `feature/aichat/impl/.../components/ChatSettingsSheet.kt`, `AiChatPricingHelpSheet.kt`, and the "which list" card.

- Deep Thinking says queries "skip the local router". That is engineering language, and it is out of date: the local
  router is disconnected. Use "Smarter answers. Each reply costs 3 credits." **Keep the sentence about which list data is
  sent**: it is a privacy disclosure.
- The pricing sheet says "when you tap Apply", but the button is called something else. Use the real label.
- "Get more" is outlined above a solid "Got it". Swap the weights.
- "Which list?" shows bare numbers. Write "12 tasks" and add the project's mark (`ProjectMark`).

### 10. Three small screens that look unfinished (S each, independent)

- `feature/paywall/.../SubscriptionStatusScreen.kt`: the only button is "Back to Home", a copy of the back arrow. Replace it
  with "Manage subscription" that opens the store's subscription page. A search of the Kotlin and XML sources found no such
  link anywhere in the app. The daily credit cap is a literal on line 208; read it from the config. "12:00 CET" should be
  the person's local time.
- `feature/updatefeed/.../UpdateFeedScreen.kt`: an upgrade banner comes before the news, and every release is expanded.
  News first, only the latest release open, a date next to the version, the banner last.
- `feature/splash/.../SplashScreen.kt`: a stock checklist icon, a spinner and "Getting things ready...". Show the cloud on
  the page colour and nothing else, so launch and first screen feel like one app.

### Just below the line

| Fix | Files | Size |
|---|---|---|
| The reminder sheet after the first list hides its options at a 2.0 font: only half of the first one is visible. Scroll the whole sheet | `composeApp/.../activation/ActivationReminderSheet.kt` | S |
| Wide-window dialogs are darker than sheets: `AlertDialog` gets no `containerColor` | `core/designsystem/.../containers/AdaptiveSheetOrDialog.kt` | S |
| Confirming a deletion is a blue button. Use `AppButtonDestructive` | `fill/FillDetailScreen.kt`, `fills/FillsListScreen.kt` | S |
| Fill detail: round checkboxes in one group, the note as a grey line instead of an icon on each row | `fill/FillDetailScreen.kt` | M |
| "All Fills" is an internal word. "Earlier runs" or "Copies", and say it the same way everywhere | strings, `fills/FillsListScreen.kt` | S |
| Share takes a full screen and three taps. A sheet with "As text" and "As PDF" that opens the system share at once | `feature/sharing/.../ShareScreen.kt` | M |
| The picker does not show the text being added, and "Create new" is under all the lists. Text on top, "Create new" first | `picker/AddToChecklistPickerScreen.kt` | S |
| Create-list card: "and 2 more" cannot be opened, so people approve tasks they have not seen | chat create card | S |
| Analyze review: borders and dividers off, a smaller photo strip on narrow phones, so more than one task is visible | `preview/AnalyzeReviewScreen.kt` | S-M |

## Screen notes not covered above

- **Reminder sheet, Once tab.** Clear, but three kinds of things look the same: a time, an app-wide setting, an export.
- **Analyze, failed.** Running out of credits is shown as an alarm. Use the calm cloud and "You are out of credits". "OK" does
  not say where it leads; "Back" does.
- **Create project.** Good order: name first, options folded. When the limit is reached, the banner and the locked button
  say the same thing; keep the button and put the reason above it.
- **Settings.** Already in the new language. Theme and language are always open although people set them once; fold each
  into one row with its value before more settings move in here.
- **Folder dialogs.** The title and the rows start at different left edges; "Home (top level)" could be "No folder".
- **Call in progress.** Do not redesign. Two details: the red dot next to the timer reads as "recording", and the speed icon
  has no visible label. The mascot is left-aligned above centred controls; that follows the call board, so treat it as a
  choice, not a defect.
- **Draft task, voice input, microphone permission.** Leave alone; use them as the reference for the rest.
- **Rating survey.** Good. "Submit" breaks the copy rule; use "Send".

## The same element, drawn differently

| Element | Variants today | Make it |
|---|---|---|
| Main button | 48dp rounded (Analyze, Telegram, reminder); 60dp pill (review); 40dp pill (chat cards); gradient (MCP, call limit); white (call) | One solid blue shape and height. A compact size inside chat cards; white only on the dark call screen. No gradient |
| Secondary button | Blue outline with grey label (looks disabled); blue text; tonal; "Cancel" at the left under a full-width button | Tonal for a real alternative, text for a way out. "Cancel" always in the same place |
| Header | Centred title with a blue chevron (Analyze, Telegram, MCP); large left title (Settings, mocks); black arrow (chat, project); round X (review); left title (create) | Large left title and one back arrow. X only for something that can be discarded |
| List row | One group with dividers; a bordered card per row (Fill detail, picker, weekly, template preview); no card; borderless group (mocks) | Borderless group everywhere |
| Tick and choice | Round; square; grey tick meaning "off"; square placeholder; radio | Round for tasks, radio for one of many, switch for on/off |
| Sheet and dialog | Cream sheet, darker dialog; titles left or centred | One colour, title left |
| Sign of AI | Cloud; sparkle (MCP, Templates, weekly, credits banner and others); gradient | Cloud only |
| Delete | Red outlined button; red text row; red icon in a header or on every row; blue confirmation | Red text in a menu or at the end of a screen, red confirmation |
| Upgrade wording | "Get Pro", "Become Pro", "Become Pro to Unlock More", "Go Premium", "Get Premium", "Try Premium", "Upgrade to Premium" | One plan name and one verb. "Premium" is already the most used |
| Object names | checklist / list / project / fill; items / tasks / things | "Project" and "task" in the new layout |
| Hint | Outlined button in a card (notifications); text link with a logo (Telegram) | The one-row hint from SPEC.md |

The cheapest order is buttons, tick and dialog colour first (shared components, visible on many screens), then headers and rows
screen by screen together with the fixes above.

## Suggested split between developers

Independent streams, no shared Kotlin files:

1. `feature/checklist` reminder: fix 1
2. `feature/analyze`: fixes 2 and 3, review polish
3. `composeApp` integrations: fixes 4 and 5, reminder sheet after the first list
4. `feature/home`: fix 6, fill screens, picker
5. `feature/create`: fix 7
6. `feature/voicecall`: fix 8
7. `feature/aichat`: fix 9
8. Subscription status, updates, splash, share: fix 10
9. `core/designsystem`: dialog colour and buttons. Start here or finish here, not in parallel: it changes everyone's
   screenshots

If time allows only one evening: the tick in fix 1, all of fix 2, all of fix 9, and the dialog colour.

## Limits of this audit

- Screenshots came from the existing test images, so they show fixed states and not live behaviour, motion or real data. They
  were not re-rendered, so an image may lag behind the code.
- Screens marked "by code" need a real picture before anyone starts work, at a narrow width and a large font first.
- The dark theme was not judged, except where a colour is hard-coded.
- "Manage subscription" was searched for in Kotlin and XML by its usual names and address. A link built in another way would
  not have been found.
