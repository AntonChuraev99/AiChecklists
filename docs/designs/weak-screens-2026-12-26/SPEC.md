# Weak screens, second round: design spec

Date: 2026-12-26. Status: design ready, nothing is in the code yet. Not seen by the owner.
Based on the [audit](../lighter-screens-2026-12-25/AUDIT-REST.md) and the principles of
[lighter screens](../lighter-screens-2026-12-25/SPEC.md). Progress: [night polish](../../archive/night-polish-2026-12-26.md).

Android, Compose Multiplatform. The surface is a working tool, so familiar patterns win over novelty.
Out of scope: Premium, the paywall, subscription status, onboarding, the React web app.
Boards (html and png) stay outside the repository; the names are given per screen. **Where a board and
`.claude/rules/designsystem.md` disagree, the code rule wins.**

## 1. Order of work and files

Each row can go to a different person. Only `strings.xml` is shared: section 12 lists every new string, so let one
person add them all first (en, ru, hi), then start the rows in parallel.

| # | Screen | Files | Depends on | Size |
|---|---|---|---|---|
| 0 | Strings | `core/designsystem/.../values{,-ru,-hi}/strings.xml` | - | S |
| 1 | Reminder sheet | `feature/checklist/.../ui/reminder/{ReminderSheet,ReminderDeliveryRow,ReminderDeliveryRowUi,ReminderSheetState}.kt` | 0; bug B1 below | M |
| 2 | Make a list | `feature/analyze/.../presentation/{AnalyzeScreen,AnalyzeSourcePicker,AnalyzeJobStatus,AnalyzeScreenContract,AnalyzeFailureMessages,VoiceRecordingCard}.kt` and its ViewModel; `core/filepicker/api` for the merged File row | 0 | M |
| 3 | Templates, preview | `feature/create/.../templates/*`, `feature/create/.../preview/*` | 0 | M |
| 4 | My week | `feature/home/.../detail/weekly/*`, `feature/home/.../detail/ChecklistDetailScreen.kt` | 0 | M |
| 5 | Telegram | `composeApp/.../telegram/{TelegramScreen,TelegramScreenContract}.kt` | 0 | S |
| 6 | Claude and other apps | `composeApp/.../mcp/McpScreen.kt` | 0 | S |
| 7 | Call summary | `feature/voicecall/.../VoiceCallFullState.kt`, `components/VoiceActionRow.kt` | 0 | S |
| 8 | Chat sheets, "Which list?" | `feature/aichat/impl/.../components/{ChatSettingsSheet,AiChatPricingHelpSheet,ChatPricingRow,AiChoiceResponse,ChoiceTiles}.kt` | 0 | S |
| 9 | Fills | `feature/home/.../fill/FillDetailScreen.kt`, `feature/home/.../fills/FillsListScreen.kt` and contracts | 0 | M |

Rows 4 and 9 are in one module but touch different files. Rows 5 and 6 fit one person.
Suggested order if one person does everything: 1, 2, 5, 6, 8, 7, 3, 9, 4.

**B1, a likely bug, found by reading the code and not reproduced.** `firstRepeatTriggerAt(timeOfDay, now, tz)` in
`feature/checklist/data/.../RepeatFirstTrigger.kt` takes no rule. "Weekdays", or "every week on Monday and Thursday", set on a
Friday evening would first fire on Saturday. Callers: `ReminderCoordinator`, `DraftDue`, `ChecklistDetailViewModel`.
The new line "First one: ..." makes this visible, so write a failing test and fix it before screen 1.

## 2. Shared rules for all nine

- **One light group per screen** for the main thing (`groupSegment`, 24 dp corners, no borders, no dividers). Everything else is
  plain rows on the page or on the sheet.
- **One solid button.** `AppButton` / `AppButtonTonal` / `AppButtonText` / `AppButtonDestructive`, 48 dp, `AppShapes` button corner.
  No `AppGradientButton` and no sparkle; the assistant is always `GistiCloud`.
- **Row:** 16 dp side padding, 52 dp minimum, `bodyLarge` title, `bodyMedium` + `onSurfaceVariant` for the grey line, a value at
  the right edge in the same grey. The tick stands on the **first line** of a wrapped title.
- **Ticks:** `AppRoundCheckbox` everywhere, also for single choice inside a group. Single choice must have `Role.RadioButton` and
  the group `selectableGroup()`: the picture is a circle, the meaning is a radio.
- **Section headers:** `AppSectionHeader` without an icon. **Tabs:** `AppPageTabRow`.
- **Sheets:** `AdaptiveSheetOrDialog` / `AppModalBottomSheet` on `AppSurface.modal()`. If a button is pinned, `scrollable = false`
  on the sheet and the content scrolls inside.
- **Colour roles only:** `primary`, `primaryContainer`, `onSurface`, `onSurfaceVariant`, `error`, the overdue text colour of
  `AppDueChip`. No literals. Spacing from `AppDimens` (8, 12, 16, 24).
- **Red** is for things that cannot be undone or that switch something off, always last on the screen.
- **Time** is bare: `09:00`, no icon in front of it.
- **Motion:** existing sheet and screen transitions. "Other" in the reminder and the past days in My week open with
  `AnimatedVisibility` from the theme's motion; with animations off they appear at once.
- **Wide window (600 dp and more):** sheets become dialogs as now; page content is capped at the width the app already uses;
  the Fills grid stays.

## 3. Reminder sheet

Boards: `1-reminder`, `1-reminder-320-ru`.

**Main decision:** every option says when it will ring; rare settings move to a second page of the same sheet.

Structure, **Once**: title "Reminder" (`titleLarge`), under it "Now: today at 18:00" only if one is set → `AppPageTabRow` Once / Repeat →
one group: In 1 hour `15:20`, Tonight `18:00`, Tomorrow morning `09:00`, Tomorrow evening `18:00`, Pick date and time `›` → plain rows:
Full-screen reminder (switch, task level only), Add to Google Calendar, "Arrives on this phone" + "Change", Remove reminder (red,
only if set). A tap on a time saves and closes, as now.

Structure, **Repeat**: one group of five: Every day, Weekdays, Every week, Every month, Other → Time of day (chip) → More with a
one-line summary `›` → pinned: "First one: tomorrow at 09:00" and Save. "Other" opens in place: Every `− 2 +`, unit chips, and for weeks
seven day circles (40 dp seen, 48 dp touched).

**More** (second page, arrow in the header): Ends: Never / On date / After a number of times; Reset checkboxes each time; Full-screen;
Google Calendar; Arrives on.

| Before | Now |
|---|---|
| Once / Repeat tabs | Same place, `AppPageTabRow` |
| Presets in outlined cards, no hour | One group, the hour at the right |
| Pick date and time | Last row of the group |
| Eight repeat options | Four rows plus Other. "Every 2 weeks", "Every 3 months", "Every year" = Other with the number and unit; if one is already saved, Other is ticked and says so in its grey line |
| Custom: interval, unit, weekdays | Inside Other, opens in place |
| Time of day | Row with a chip |
| Ends | More › Ends |
| Reset checkboxes + explanation | More, same words |
| Full-screen + explanation | Once: a row. Repeat: in More. Still hidden on list level |
| Add to Google Calendar | Once: a row. Repeat: in More |
| "Where all reminders go", its options and caption "For every reminder, not just this one." | "Arrives on this phone / in Telegram / on the phone and in Telegram" + Change, opens the same three options with the same caption. The "Get reminders in Telegram" offer stays for people without Telegram |
| Save that scrolls away | Pinned |
| Remove reminder, Remove repeat | Red, last row |
| Limit poster with a padlock | Two sentences: first the free way out, then Pro |
| Requests for exact alarms, notifications, full-screen access | Unchanged |

States: *nothing set* no "Now" line; *set* the chosen row has a blue tick and blue time, a custom date shows in "Pick date and time";
*Tonight* hidden after 18:00; *saving the channel* small progress instead of "Change"; *channel error* red line
`reminder_channel_save_failed_short` under it; *limit* reads the number from Remote Config, "Close" and, if one is set, "Remove reminder".
Save is disabled only when Other is set to weeks and no day is chosen.

Back: from More to Repeat with everything kept; from Repeat or Once closes the sheet; swipe down closes from any page.

Watch out: the sheet is used from the list, from a task and in onboarding; take screenshots of all three. The number in Other stays
editable by keyboard. "First one" comes from the same function that sets the alarm, never from a second calculation.

## 4. Make a list (photo, file, link, text, voice)

Boards: `2-create-from`, `2-create-from-320-ru`.

**Main decision:** choosing is one tap that opens the picker itself, and lack of credits has a way out.

Structure: title "Make a list" → "1 list on the way" `›` only while a job runs → group of five rows with an icon and what it is good for
→ "Costs 20 credits. You have 60." After choosing: the preview of what was given → "Choose something else" → pinned cost line and
"Make a list". Text and link show a focused field, voice shows the recorder, all on the same page.

| Before | Now |
|---|---|
| Six outlined pills, then a second tap on "Choose" | Five rows, one tap |
| PDF and text file apart | One row "File, PDF or text". Formats do not change (PDF and plain text; Word is not supported and is not promised) |
| "Choose a source" | The title and the grey lines say it |
| Change source | "Choose something else" returns to the list, the input is kept until something new is chosen |
| Two bare numbers, price and balance | One sentence |
| Dead button when credits are short | "A new list costs 20 credits. You have 8." and a working "Get more credits" |
| Spinner next to the cloud | The cloud alone, "Reading your photo" (file, page, text, recording) |
| "Large files can take up to a minute" | Replaces the grey line after 15 seconds, as now |
| Leave hint, Continue in background, notification rationale | Same words, pinned |
| Waiting for a connection | Same words, sleeping cloud, Cancel |
| Failed: message and OK | "Couldn't make a list", the same message per cause, "Try again" with the input kept, "Choose something else" |
| Running jobs, up to three at once | The top row and the existing hint |
| Voice: permission, blocked, too short, playback, delete | Unchanged, inside the page |
| "Fill via AI" mode with "For checklist: ..." | Same page, title "Fill via AI", the checklist name as a grey line under it |

Not enough credits: **Free** → "Get more credits" opens the existing paywall route. **Premium** → no offer:
`chat_out_of_credits_premium_title` and `credits_refill_info`. **Guest** → the existing sign-in route. The price and the balance come from
the config and the wallet, never from literals. The user can still open the page and look; the button replaces "Make a list".

Navigation: a system picker is one-shot, cancelling it changes nothing. Back from a chosen input goes to the list of sources, from
the list leaves the screen, from waiting leaves and the job goes on.

For the developer: the merged row needs a `FilePickerType` that accepts both mime types, then the kind is decided from the result. If this
turns out bigger than expected, ship two rows, "PDF" and "Text file"; the design holds. `OnUpgradeClick` works only from the failed
state today and must also work while editing.

## 5. Templates and preview

Boards: `3-templates`, `3-templates-320-ru`.

**Main decision:** a list you can search instead of fifteen sideways strips.

Structure: search field, always visible → chips All + categories → group: "Create with AI, Say what you need" (cloud) and "My week, Tasks by
day, Monday to Sunday" → sections by category, each row a name and "18 items". Preview: name, description, one group with ticks, "Add
item" at its end, pinned "Make a list, 16 items".

| Before | Now |
|---|---|
| Sideways strips per category | Sections in one column; the chip shows one category |
| Search behind an icon | Field on top |
| Coloured cards with an icon and 36 colour literals | Text rows |
| "Tap to use", number badge | "18 items" at the right; at font scale 1.5 and up only the number, the full text stays for TalkBack |
| Description on the card | In the preview |
| Create with AI, My Week buttons | First group |
| "Become Pro to Unlock More" on the weekly button | The row stays in place with a lock: "1 weekly list on the free plan"; a tap opens the same paywall |
| No results | "No template for this" and "Create with AI" that carries the typed words |
| Preview: a square and an X per item | A tick means "goes into the list"; tapping it off replaces X and can be tapped back |
| Add item | Last row of the group |
| "Create checklist (16 items)" | "Make a list, 16 items" (`analyze_review_make_list`), disabled at zero |

States: *loading* skeleton rows under a working search field; *no templates at all* existing texts; *creating* progress in the button;
*project limit* existing route. Back closes the search text first, then the screen. In the preview Back drops the changes without a
question, as now.

Template and category names are English in the data in every language. This is a known, separate task.

## 6. My week

Board: `4-weekly`.

**Main decision:** today is the only card; what is late stands above it, past days fold into one line at the bottom.

Order: Overdue → today (card) → the following days → "Monday to Thursday, 4 done" `⌄`. Nothing has to scroll to today any more.

| Before | Now |
|---|---|
| Overdue section | Same rule (unticked tasks of past days), the day name at the right |
| Seven days from Monday, auto-scroll to today | Today first, then the coming days, past days folded. Folded days keep everything: rows, ticks, adding |
| Bordered card per task, square tick | Plain rows, round tick |
| "+" and "Add for Wednesday" in every day | Today has the field, the other days have "+" (48 dp) that opens the same field in that day; Enter keeps it open for the next one |
| Empty day as a block | One grey line with "+" |
| Sparkle in the header | Cloud, `detail_ask_about_list` |
| Bell and share in the header | First two rows of ⋮ |
| Tap a task | Task sheet, unchanged |
| Long press, Move to day | Unchanged, also as a TalkBack action |

The fold line says "Monday" when only one day has passed, and does not exist on Monday. It counts ticked tasks; unticked ones are in Overdue.
It is closed on every opening. The time of a task stands at the right as everywhere.
Title: the list's own name, "My week" by default.

Watch out: keep one `LazyColumn` with stable keys, a task must not jump between sections while its tick animates: move it after the
animation, as Inbox does. When a field opens near the bottom, bring it above the keyboard.

## 7. Telegram

Boards: `5-telegram`, `5-telegram-320-ru`.

**Main decision:** three different screens instead of one poster with three endings.

| Before | Now |
|---|---|
| Logo, title, paragraph on every state | Only while not connected |
| Four benefits, two repeat the paragraph | "Note, photo or voice" moves into the paragraph; left: tick lists in the chat, reminders as messages |
| "One account, everything syncs" | In the paragraph: "on the same account as the app" |
| Connect + "Opens Telegram. Tap Start in the bot to finish." | Same button pinned, the hint on the page above it |
| Signed out: title, body, Sign in | Same place and words, instead of Connect |
| Waiting: steps under the poster | Title, "We'll update this screen once you're connected.", two steps, Open Telegram, Check again |
| "Not connected yet..." after a check | Same text under the steps, announced politely |
| Connected: name, date | First row |
| Reminders with three options | Group "Where all reminders go", same options |
| Open bot | Pinned button |
| Disconnect, dialog with two sentences | Red row under the group; the same dialog, red button |
| Saving, save error, network, server and account errors, loading | Same texts; errors keep the page and add Try again |

Logo: `TelegramLogo` as in the code, never redrawn. Back always leaves the screen; the link attempt goes on.
At font scale 1.5 the page scrolls and only the button is pinned; the hint scrolls with the page.

## 8. Claude and other apps

Board: `6-claude-and-apps`.

**Main decision:** three numbered steps, and the address is the action.

| Before | Now |
|---|---|
| Gradient tile with a sparkle, large title | Gone, the bar title says it |
| Hero text and four benefits | One paragraph: read, create, tick off, works while Gisti is closed, shows up on all devices |
| Gradient "Connection guide" | Text link at the end, same address |
| Address card, tap to copy | Step 1, the whole address and "Copy address"; tapping the address also copies |
| "Requires signing in with Google" | Step 3, with the reason: the same account |
| Snackbar "Copied" | Same |
| - | Step 2 says where to paste: "In Claude: Settings, Connectors, Add custom connector." (the words of our own guide page) |

The address wraps after `https://` and is never cut. No loading or error state: the page is static. The guide opens through
`safeOpenUri`, as now.

## 9. After the call

Board: `7-call-summary`.

**Main decision:** each row is a name, what happened to it, and Undo in one fixed column.

| Before | Now |
|---|---|
| Yellow marks New, New list, +5, Updated, Fri 20:00 | Grey line under the name: "New task, Fri 20:00", "New list", "Added 5 items", "Updated" |
| Chevron | Gone, the whole row opens the thing; the label "Open ... The call will end" stays |
| Undo that moves from row to row | Right column, 48 dp high |
| Undoing, Undone, Couldn't undo + Try again, Already removed | Same words, in the same row |
| "4 changes, all from what you said." | Off the screen, stays as the announcement for TalkBack |
| Done, Ask in chat, Call again as three buttons | Done is solid, the other two are text next to each other; one under another at font scale 1.5 |
| "2:46 of free calls left" | Same place |
| Nothing was created | Same sentence plus one example to say next time |
| Call dropped | "Call back" is the solid button, Done is text |
| Free minutes are over: gradient button | Solid "Try Premium", Close; what was made stays on the screen with Undo |
| Today's minutes are over | Same text with the time, Done, Ask in chat |

Existing words for the grey line: `voice_call_mark_new_list`, `voice_call_mark_updated`, `voice_call_action_kind_items_added`. Only "New
task" is new.

The page stays navy: it is still the call. The cloud is happy when something was made, calm when not, asleep at the limit.
More than five rows scroll between the header and the buttons. Back equals Done.

## 10. Chat settings, credits, "Which list?"

Board: `8-chat`.

**Main decision:** the price is a number at the right edge, and what is sent to the server stays next to the switch that sends it.

| Before | Now |
|---|---|
| Credit balance, Get more | Group on top. "Get more" only on Free |
| Deep thinking + full explanation | Same row. **`chat_settings_deep_thinking_subtitle` is shown whole and unchanged, with the sentence about checklist names and recently added items.** Give it the full width under the title and the switch |
| Response language | Row with the value, same subtitles |
| Default list for chat + Ask me every time | Row, only when a default is set |
| What Gisti can do | Row `›` |
| Clear chat history | Red, last, same confirmation |
| Credits sheet: intro, "reads every message in the cloud", two prices, note about cancelling | All four stay; prices become a column |
| Get more outlined, Got it solid | Get more credits solid, Got it text. On Premium only Got it |
| "Which list?" and the thing as a separate row | One thing: "Which list for “eggs”?". Several things: "Which list?" and the row as now |
| "Showing 5 of 12" | Same text |
| Tiles with a bare number | One group: `ProjectMark`, name, "12 items"; when two names are equal the date stays under the name |
| Remember my choice, Cancel | Under the group |

States: *choosing* the tapped row shows progress, the others are disabled; *done* the card folds to the existing result line;
*balance unknown* the row shows a skeleton, not zero. Sheets close with Back; "What Gisti can do" and the language list return to settings.

## 11. A fill and the list of fills

Board: `9-fills`. The word "Fill" is not renamed here, it waits for the owner.

**Main decision:** a fill looks and works like any other list; managing it goes into ⋮.

| Before | Now |
|---|---|
| Pencil in the bar that opens an edit mode with one field | ⋮ › Rename, a dialog with the name. The same check for an empty name |
| Bin in the bar | ⋮ › Delete, red. Not offered for the main fill, as now |
| Bordered card per item, tap anywhere ticks | One group. The circle ticks (48 dp), the text opens the note |
| Note icon on every row | A grey line under the item when there is a note |
| Note dialog | A sheet with the item's name, field, Save. An empty field removes the note |
| Links in text and notes | Unchanged |
| Progress | `SegmentedProgress` and "3 of 7"; from 20 items a plain bar |
| Complete badge | Happy cloud, "All done", "Everything is ticked" |
| Blue confirm in "Delete Fill?" | `AppButtonDestructive` |
| Not found | Same text with a Back button |
| Fills list: cards with a bin | "Main" on the card, the others as rows, "3 of 7" at the right; delete by long press and inside the fill |
| Name of the checklist | Under the title, with the number of items |
| Grid on wide windows | Kept |

If the owner says no to "text opens the note" (question 1), a tap anywhere keeps ticking and a row without a note gets a quiet note
icon. Everything else stands.
Back from the note sheet drops unsaved text, as the dialog does now.

## 12. New strings

Existing keys are named in the sections above and are not repeated. Hindi was written without a native speaker: have it checked.

| Key | EN | RU | HI |
|---|---|---|---|
| `reminder_now` | Now: %1$s | Сейчас: %1$s | अभी: %1$s |
| `reminder_tonight` | Tonight | Сегодня вечером | आज शाम |
| `reminder_repeat_other` | Other | Другое | अन्य |
| `reminder_more` | More | Ещё | और |
| `reminder_more_summary_never` | Never ends | Не заканчивается | कभी खत्म नहीं |
| `reminder_more_summary_keep` | Ticks stay as they are | Отметки остаются | टिक वैसे ही रहेंगे |
| `reminder_more_summary_reset` | Ticks are cleared each time | Отметки снимаются каждый раз | हर बार टिक हटेंगे |
| `reminder_ends_after_times` | After a number of times | После нескольких раз | कुछ बार के बाद |
| `reminder_first_one` | First one: %1$s | Первое: %1$s | पहला: %1$s |
| `reminder_arrives_phone` | Arrives on this phone | Придёт на этот телефон | इस फ़ोन पर आएगा |
| `reminder_arrives_telegram` | Arrives in Telegram | Придёт в Telegram | Telegram में आएगा |
| `reminder_arrives_both` | Arrives here and in Telegram | Придёт сюда и в Telegram | यहां और Telegram में आएगा |
| `reminder_change` | Change | Изменить | बदलें |
| `reminder_limit_message` (plural) | You have %1$d active reminders. That is the most on the free plan. | У вас %1$d активных напоминаний. Это максимум на бесплатном плане. | आपके %1$d एक्टिव रिमाइंडर हैं। फ्री प्लान में इतने ही हो सकते हैं। |
| `reminder_limit_hint` | Finish or remove one to make room. Pro has no limit. | Завершите или удалите одно, чтобы освободить место. В Pro ограничения нет. | जगह बनाने के लिए एक पूरा करें या हटाएं। Pro में कोई सीमा नहीं। |
| `analyze_source_photo_hint` | A note, a recipe, a whiteboard | Записка или рецепт | नोट, रेसिपी या बोर्ड |
| `analyze_source_file_hint` | PDF or text | PDF или текст | PDF या टेक्स्ट |
| `analyze_source_link_hint` | An article or a recipe | Статья или рецепт | आर्टिकल या रेसिपी |
| `analyze_source_text_hint` | Type or paste it | Напишите или вставьте | लिखें या पेस्ट करें |
| `analyze_source_voice_hint` | Say everything you need | Скажите всё, что нужно | जो चाहिए, सब बोल दें |
| `analyze_cost_and_balance` | Costs %1$d credits. You have %2$d. | Стоит %1$d кредитов. У вас %2$d. | %1$d क्रेडिट लगेंगे। आपके पास %2$d हैं। |
| `analyze_cost_too_high` | A new list costs %1$d credits. You have %2$d. | Новый список стоит %1$d кредитов. У вас %2$d. | नई सूची के %1$d क्रेडिट लगते हैं। आपके पास %2$d हैं। |
| `analyze_choose_other` | Choose something else | Выбрать другое | कुछ और चुनें |
| `analyze_reading_photo` | Reading your photo | Читаем ваше фото | आपकी फ़ोटो पढ़ रहे हैं |
| `analyze_reading_file` | Reading your file | Читаем ваш файл | आपकी फ़ाइल पढ़ रहे हैं |
| `analyze_reading_page` | Reading the page | Читаем страницу | पेज पढ़ रहे हैं |
| `analyze_reading_text` | Reading your text | Читаем ваш текст | आपका टेक्स्ट पढ़ रहे हैं |
| `analyze_reading_voice` | Listening to your recording | Слушаем вашу запись | आपकी रिकॉर्डिंग सुन रहे हैं |
| `templates_ai_hint` | Say what you need | Скажите, что нужно | बताएं क्या चाहिए |
| `templates_week_hint` | Tasks by day, Monday to Sunday | Дела по дням, с понедельника по воскресенье | दिन के हिसाब से टास्क, सोमवार से रविवार |
| `templates_week_limit` (plural) | %1$d weekly list on the free plan | На бесплатном плане %1$d недельный список | फ्री प्लान में %1$d साप्ताहिक सूची |
| `templates_none_title` | No template for this | Такого шаблона нет | ऐसा टेम्पलेट नहीं है |
| `templates_none_body` | Gisti can write a list about “%1$s” for you. | Gisti может составить список «%1$s» за вас. | Gisti आपके लिए “%1$s” पर सूची बना सकता है। |
| `template_preview_hint` | Tap anything you want to leave out. | Снимите отметку с лишнего. | जो नहीं चाहिए, उस पर टैप करें। |
| `weekly_today` | %1$s, today | %1$s, сегодня | %1$s, आज |
| `weekly_add_for_today` | Add for today | Добавить на сегодня | आज के लिए जोड़ें |
| `weekly_past_days` | %1$s to %2$s | %1$s – %2$s | %1$s से %2$s |
| `weekly_past_done` | %1$s, %2$d done | %1$s, готово: %2$d | %1$s, %2$d पूरे |
| `telegram_benefit_reminders` | Get reminders as messages | Получайте напоминания сообщениями | रिमाइंडर मैसेज में पाएं |
| `mcp_intro` | Read, create and tick off your checklists by chatting in Claude, even while Gisti is closed. Changes show up on all your devices. | Читайте, создавайте и отмечайте чек-листы прямо в чате Claude, даже когда Gisti закрыт. Изменения видны на всех ваших устройствах. | Claude में चैट करके अपनी चेकलिस्ट पढ़ें, बनाएं और टिक करें, तब भी जब Gisti बंद हो। बदलाव आपके सभी डिवाइस पर दिखेंगे। |
| `mcp_step_copy` | Copy the address | Скопируйте адрес | पता कॉपी करें |
| `mcp_copy_button` | Copy address | Скопировать адрес | पता कॉपी करें |
| `mcp_step_paste` | Paste it in your app | Вставьте его в своём приложении | इसे अपने ऐप में पेस्ट करें |
| `mcp_step_paste_hint` | In Claude: Settings, Connectors, Add custom connector. | В Claude: Settings, Connectors, Add custom connector. | Claude में: Settings, Connectors, Add custom connector. |
| `mcp_step_signin` | Sign in with Google | Войдите через Google | Google से साइन इन करें |
| `mcp_step_signin_hint` | The same account as here, so your lists are the same. | Тот же аккаунт, что и здесь, тогда и списки те же. | वही अकाउंट जो यहां है, ताकि सूचियां वही रहें। |
| `voice_call_mark_new_task` | New task | Новая задача | नया टास्क |
| `voice_call_nothing_example` | Next time you can say “Add milk and bread to Shopping”. | В следующий раз скажите: «Добавь молоко и хлеб в Покупки». | अगली बार कहें: “खरीदारी में दूध और ब्रेड जोड़ो”। |
| `chat_settings_balance` (plural) | %1$d credits left | Осталось кредитов: %1$d | %1$d क्रेडिट बचे हैं |
| `chat_pricing_quick` | Quick requests | Простые просьбы | छोटे काम |
| `chat_pricing_questions` | Questions and plans | Вопросы и планы | सवाल और प्लान |
| `chat_pricing_cost` (plural) | %1$d credits | %1$d кредита | %1$d क्रेडिट |
| `chat_choice_which_list_for` | Which list for “%1$s”? | В какой список «%1$s»? | “%1$s” किस सूची में? |
| `fill_rename_title` | Rename | Переименовать | नाम बदलें |

Changed on purpose:

- `telegram_hero_body`: EN "Send the Gisti bot a note, a photo or your voice and get a checklist, on the same account as the app." / RU
  "Отправьте боту Gisti заметку, фото или голос и получите чек-лист в том же аккаунте." / HI "Gisti बॉट को नोट, फ़ोटो या वॉइस भेजें और
  उसी अकाउंट में चेकलिस्ट पाएं।" It takes over the removed first benefit.
- `weekly_add_for_day`: RU "Добавить для Понедельник" is broken grammar. Now used only as the label of "+": "Добавить: %1$s".
- `weekly_mode_title`: "My week", sentence case.
- `analyze_source_text_file_short` already says "File" and serves the merged row.

Write apostrophes as they are, no backslash. Russian and Hindi plurals need all their forms; the table shows the main one. Remove a key only
after a search shows nobody else uses it: `reminder_channel_*` and `telegram_reminders_*` are shared.

## 13. Accessibility, narrow phones, large font

- Touch targets 48 dp, also for the day circles, Undo, "Change" and "+".
- At 320 dp and font scale 1.5: names wrap, times and numbers never do; the day circles wrap 4 + 3; the photo preview gives up height before
  the button does; pinned hints longer than two lines move onto the page.
- At 2.0 every sheet scrolls, only the main button is pinned.
- Announce politely: reading started, list ready, not connected yet, Undone, Couldn't undo.
- Chosen, expanded and collapsed are states, not words in the label. The fold line in My week and "Change" expose expand and collapse.
- "+" says "Add for Saturday", a template row says the whole "18 items".
- Do not signal by colour alone: overdue has its header and day name, the chosen time has a tick.

Screenshots to take for every screen: 360 dp EN light, 320 dp RU at 1.5, 360 dp dark, 360 dp at 2.0. Data that breaks layouts: a 60-letter
name without spaces, 0 and 100 items, a task with an address and a link, eight categories in Russian, a Telegram account without a
username, 12 rows after a call, two lists with the same name.

## 14. Check of the boards

Rendered as HTML at 360 dp, English, light, and for screens 1, 2, 3 and 5 also at 320 dp, Russian, font 1.5. All were opened and looked at.

Fixed after looking: duplicated quick chips under "Other"; the same suitcase on most template rows; a black chosen chip next to a blue
button; "Your photo, Replace" that repeated "Choose something else"; a pinned Telegram hint that covered the benefits in Russian; Disconnect
as strong as Open bot; "Ask in chat" in two different places after a call; prices without the word "credits"; the address broken in the
middle of its name.

Left as is:

- **P2** The Repeat tab is the busiest of the nine even now. If five rows feel like too many, "Every month" can move into Other.
- **P2** The call summary keeps a large empty navy area when little was made. Accepted: buttons stay under the thumb.
- **P3** "Copy the address" above "Copy address" repeats itself; the step needs a name and the button needs a verb.
- **P3** RU has "Составить список" and "Создать список, 16 пунктов" for the same action. Pick one when touching the strings.
- Not checked: dark theme, font 2.0, Hindi and wide windows were not drawn; a running app was not used.

Already done in this branch, do not repeat: the ring instead of a false tick in Repeat, "Make a list" in place of "Analyze", the plain words
about credits and Deep thinking.

## 15. Questions for the owner

1. **A fill:** may a tap on the text open the note, with only the circle ticking? It matches the other lists, but changes a habit.
   Recommended: yes.
2. **My week:** today first and past days folded, or keep Monday to Sunday? Recommended: today first.
3. **File:** one row for PDF and text? Recommended: yes.
4. **Chat price:** the sheet says 0 to 3 credits. By the code a question can take 1 for reading and 3 for the answer. Fix the text or
   the charge?
5. **"Pro" or "Premium":** both words are in use, also on these screens. The boards keep what each screen says today.
6. **"Fill":** still waiting for a new word.
7. **Template names** are English also when the app is in Russian or Hindi. Translate the library?
