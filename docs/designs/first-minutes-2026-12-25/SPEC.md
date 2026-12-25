# First minutes: the first task, the reminder, and a reason to open Gisti tomorrow

- **Platform:** Android (Compose Multiplatform). The web follows later from the same strings and rules.
- **Method:** native, three rounds of HTML mocks. **Mode:** Operate (a working tool), one friendly moment at the start and one when the day is done.
- **Builds on:** [Lighter screens](../lighter-screens-2026-12-25/SPEC.md). Replaces the two-step onboarding of 2026-11-17; "no paywall in onboarding" stays.
- **Status:** ready for implementation. The owner's questions are in section 15; each has a default, so nothing waits for them.

## 1. The idea

A newcomer should put one task of their own into the app and get one time from it, in under a minute. Everything that does not lead there leaves the first screen.

Three decisions carry the design:

1. **Onboarding is one screen and it is the real input.** The same dock the person will use every day, already open. Nothing to learn and throw away.
2. **The time is asked after the task is saved, not before.** The task is safe, so the question is small: two times and "No need".
3. **One place for questions.** A single slot directly above the bottom surface. Never two questions at once, never a dialog.

Rejected: a showcase before the input (it delays the person's own task), a sample list made for them (someone else's tasks), tips written into Inbox as tasks (the person has to clean up after us).

### The path

| # | Moment | What the person sees | Mock |
|---|---|---|---|
| 1 | Launch | Question, three examples, open input | `1-path` 1 |
| 2 | Typing | The date rail appears under the field | `1-path` 2 |
| 3 | Added | The real Inbox with their task, "When should I remind you?" | `1-path` 3 |
| 4 | Taps "Today 19:00" | The Android permission dialog, as an answer to their own tap | `1-path` 4 |
| 5 | Allowed | The task moves to Today with its time, "Undo" | `1-path` 5 |
| 6 | Evening | A notification with Done, In 1 hour, Tomorrow | `1-path` 6 |
| 7 | Done | "All done for today", "What about tomorrow?" | `1-path` 7, 8 |
| 8 | Two tasks for tomorrow | "Send the day's tasks in the morning?" | `1-path` 9 |
| 9 | Morning | One summary | `1-path` 10 |

## 2. Components

| Element | Existing component to extend | Roles and tokens | States |
|---|---|---|---|
| First screen | `WelcomeOnboardingScreen`, new step `FirstTask` instead of `Showcase` | `background`, `headlineSmall`, `bodyLarge` / `onSurfaceVariant` | keyboard, no keyboard, short window, large font, signing in |
| Mascot | `GistiCloud` (idle; happy when all is done) | 72 dp with the keyboard, 136 dp without | static under reduced motion |
| Example rows | `Modifier.groupSegment`, `AppSectionHeader` | `AppShapeTokens.Group`, `AppTextStyles.taskTitle`, `rowTime` | normal, pressed |
| Input | `QuickCaptureDock`, `CaptureActionRow` | `AppSurface.bottomChrome()` | empty, text, several lines, recording |
| Question row | new `CaptureQuestionCard`, grown out of `ReminderAskCard` | card surface, `AppShapeTokens.Group`; title `titleMedium`, caption `bodyMedium` | section 4 |
| Answer tile | part of the question row | `surfaceContainer` tile from the lighter-screens tile; primary answer `primary` / `onPrimary` | normal, pressed, disabled while saving |
| "How to start" and repeats | `AdaptiveSheetOrDialog`, `StartActionRow`, `AppRoundCheckbox`, `AppButton` | sheet surface | sections 3 and 7 |
| Confirmation | the existing snackbar host | inverse surface | with Undo |
| Widget offer | the hint strip of `HomeHintSlot` | `primaryContainer` | one row |
| All done | `AllDoneCard` in `MyDayBody.kt` | card surface | tomorrow empty, tomorrow has tasks |

No new colours, radii or type sizes. `surfaceContainer` for the tile must be the same role the lighter-screens tiles ended up with; if it differs in code, follow the code.

## 3. Onboarding: the `FirstTask` step

Mocks: `1-path` 1–2, `2-first-screen`, `8-stress`.

### Layout, 360 × 780 with the keyboard

```
status bar
top bar 48        [I have an account]                [Skip]
content (top aligned, scrolls, 16 dp side padding)
  cloud 72 | question, 2 lines | one line under it
  "For example"                      section header
  group: 3 rows, min 48 dp           text left, time right
  "Start with a photo, file or chat" text button, 48 dp
dock (above the keyboard)
  field 56 dp, mic; when there is text: send + date rail 56 dp
```

- Content is **top aligned**, so nothing moves when the rail appears. The dock may cover the link while text is being typed; the content scrolls.
- The field takes focus after the screen has settled (about 300 ms). With TalkBack on, focus stays on the heading and the keyboard does not open by itself.
- The rail is hidden while the field is empty.
- No progress bar: there is one step.
- System Back first hides the keyboard, then leaves the app. Typed text survives rotation and process death (`KEY_INPUT`).

### Examples

A tap puts the text into the field **and** sets the time chip, structurally (`withPreset` / `withRepeat`), not through the parser: the parser has no Hindi and no "tonight". Only the send button saves. Tapping another example replaces the text only if the field is empty or still holds an untouched example.

After 18:30 the first example becomes "Tomorrow 19:00".

### "Start with a photo, file or chat"

A sheet with four rows. Every way in that exists today keeps its place:

| Today | Now |
|---|---|
| Own file, photo, link | Row 1, opens the existing `AttachStep` |
| Goal with AI, idea chips, plain list | Row 2, opens the existing `WriteStep` |
| Chat, call, starters | Row 3, opens the existing `TalkStep` |
| Sample note without AI or credits | Row 4, runs the sample at once; also stays inside `AttachStep` |
| Voice | The mic in the field, and row 3 |
| Skip | Top bar |

Back from any of these returns to `FirstTask` with the text kept.

`WriteStep`, "save as a plain list": today the typed text becomes the list title and our tips become its items. Change it: several typed lines become the items; one line becomes the title of an empty list.

### Finishing

| Way out | What happens | `seed` |
|---|---|---|
| Send | Task saved locally, onboarding completed, Inbox list with the task in view | `first_task` (new) |
| Send, several lines | The choice from section 6, then the same | `first_task` |
| File, goal, sample, chat, call | As today | as today |
| Skip | Empty Inbox, section 8 | `skip` |
| Signed in | Section below | `signin` (new) |
| Template link | The created list | `deeplink` (new) |

Onboarding is removed from the back stack. `completeOnboardingUseCase` runs before navigation, as today; if it fails, log it and still navigate.

The task must land on the **list**. New installs open on the widget desk, where a single task is a small tile. Use the existing transient list (`HomeViewHolder.openTransientList`): the desk stays the default for later launches, Back from the list goes to it. See question 1 in section 15. <!-- docs-leak-scan: reviewed — section number, not a metric -->

If saving fails: stay, keep the text, snackbar "Couldn't save. Try again." and `AppLogger.error`.

### Other ways in

| Case | Behaviour |
|---|---|
| Does not want to type | Tap an example, or Skip. The empty Inbox does not repeat the question |
| No network | `FirstTask` is fully local. Sign-in and AI rows say what is wrong, the field keeps working |
| Reinstalled | "I have an account" opens Google sign-in. While it runs: the button shows progress, the field stays usable. Lists found: go to Inbox. No lists: stay, snackbar "Signed in. No lists yet." Cancelled: nothing changes. Text typed before signing in is kept |
| Opened by a template link | No onboarding. The list opens, onboarding counts as completed |
| Shared text or file from another app | Same rule: finish the shared action, count onboarding as completed |
| Remote Config `onboarding` = `none` | Straight to Inbox; the input opens once, section 8 |

Risk to check first: a template link and the splash can navigate at the same time today. The splash must look for a pending link before it decides to open onboarding.

## 4. "When should I remind you?"

Mocks: `3-remind-row`, `1-path` 3, `2-first-screen` 4–5.

One card, 12 dp from the edges, 10 dp above the surface under it: in the dock's `aboveInput` while the dock is open, above the bottom plate when it is closed. Title, one caption line with the task name (ellipsis), three answers in a row, 52 dp high, 8 dp apart. Total about 128 dp. The list gets the same bottom padding, so its last row stays reachable.

### Which question

Only one is shown. The first that applies wins:

| Order | When | Title | Answers |
|---|---|---|---|
| 1 | Several lines in the field | section 6 | |
| 2 | Task saved with a time, notifications not allowed yet | "Remind you today at 19:00?" caption "Android will ask about notifications." | Remind me · No need |
| 3 | The person refused, and a task has a time | "The reminder won't arrive" caption "Gisti notifications are off in Android." | Turn on · Not now |
| 4 | Task saved without a date | "When should I remind you?" caption: task name | two times · No need |
| 5 | Tomorrow has two tasks or more | section 9 | 8:00 · No need |

Cases 2 and 3 replace `ReminderAskCard`; case 4 replaces the activation sheet for a single task. The sheet stays for whole lists.

### Times

| Local time | First | Second |
|---|---|---|
| 0:00–4:59 | Today 9:00 | Today 19:00 |
| 5:00–18:29 | Today 19:00 | Tomorrow 9:00 |
| 18:30–21:29 | In 1 hour (shows the clock time) | Tomorrow 9:00 |
| 21:30–23:59 | Morning (tomorrow, 9:00) | Evening (tomorrow, 19:00) |

The times are recomputed at the tap. If the chosen time has passed, use the next one and say it in the confirmation. The clock format follows the device.

**Evening is 19:00 everywhere.** Today it is 18:00 in the dock, 19:00 in the parser and 20:00 in the activation sheet. The two others move to 19:00. Existing tests pin 18:00: this is a contract change, so the tests change in their own commit, named as such. <!-- docs-leak-scan: reviewed — clock times, not a metric -->

### Behaviour

- **Does not block the next task.** The question appears while the field is empty and the rail is hidden. The first typed letter removes the question and brings the rail back. This is not a refusal. If the dock closes with no answer, the question about the last added task appears above the plate.
- **A new task replaces the question.** It is always about the last one.
- **Answer.** Without permission the tap opens the system dialog at once. Allowed: time saved, task moves to Today or Tomorrow, snackbar "I'll remind you today at 19:00 · Undo". Refused: the time is still saved, the row shows the crossed bell, question 3 appears once.
- **The dialog was swiped away.** Treat it as refused for now; the system state is unchanged, so the next answer may ask again. "Turn on" opens the dialog when the system still allows it, otherwise the settings.
- **"No need".** The question is quiet until the app is started again. After two such answers it never comes back by itself; the date rail and the task sheet still set the time. Three questions left without an answer count as one "No need".
- **Reminder limit reached.** The question is not shown, and it does not turn into an offer to pay. Count through `countRemindersUnderFreeLimit()` and the Remote Config value, never a number in code.
- **Reminder can't be scheduled.** Reuse `activation_sheet_reminder_failed`; the task stays without a time.
- **Leaves** when the task is ticked, deleted or gets a date elsewhere, and when another tab opens. While it is visible, the hint strip at the top is not.
- **Guest and offline.** Same; it is all local.

## 5. What a refusal looks like later

A task with a time and no permission keeps its crossed bell (`task_reminder_off`). Question 3 is shown at most once a day and stops after two "Not now". There is no banner at the top as well.

## 6. Several lines become several tasks

Mock: `4-many-lines`. Runs without AI and without the network.

- Two or more non-empty lines, pasted or typed: the question slot asks "5 lines here" with **Add 5 tasks** and **As one task**. The send button hides, so there is one main action. The rail hides too.
- Lines are cleaned of `-`, `*`, `•`, `1.`, `1)`, `[ ]`. A line marked `[x]` or `✓` is added already done. A line with only a marker is skipped. Dates inside a line are recognised per line, as in single input. Order is kept.
- **As one task** joins the lines with spaces, up to the usual length limit; it does not cut silently.
- After adding: "5 tasks added · Undo", 10 s. Undo removes all of them in one write and returns the text to the field.
- **Not all fit in the list:** "30 lines, room for 12", caption "The other 18 stay in the field.", button "Add 12".
- **More dates than free reminders:** all tasks are added; those over the limit keep their words and have no reminder. Snackbar: "5 tasks added, 2 with a reminder".
- No reminder question after a batch.
- Write the template and the fill together in one write, not one per line.

## 7. Everyday things that repeat

Mock: `5-repeating`. Rows instead of pills: a pill cannot hold both the thing and its schedule.

A sheet "What repeats?" with checkable rows, 56 dp, text above, schedule below, and one pinned button "Add 2 tasks" (disabled at zero).

| Row | Schedule |
|---|---|
| Water the plants | Saturdays, 10:00 |
| Take out the bins | Tuesdays, 19:00 |
| Take medicine | every day, 9:00 |
| Call parents | Sundays, 12:00 |
| Pay the internet bill | 1st of the month, 9:00 |
| Stretch for 10 minutes | every day, 8:00 |

- Ways in: the empty Inbox, and the repeat choice in the date sheet. Not a permanent block in the list.
- Nothing is ticked beforehand.
- **Limit.** A repeat needs a reminder. When no free one is left, the next row does not tick, the line above the button says "1 reminder left out of 5." with the link "Remove the limit" (opens the paywall only by tap). At zero left all rows are disabled and the line says "All 5 reminders are in use."
- Permission is asked after "Add", with question 2.
- Rows that already exist in Inbox (same text and repeat) show "Added" and cannot be ticked twice.
- Undo removes the whole batch.

## 8. Skip and the empty Inbox

Mock: `2-first-screen` 6. The person has just refused the question, so it is not asked again a second later.

- Empty Inbox: cloud 112 dp, "Your tasks will be here", "Write the first one with the button below.", and two rows: "Things that repeat", "Photo, file or link".
- **The input opens by itself once per install:** on the next launch if Inbox is still empty; at once if onboarding was off (`none`) or Skip was pressed inside Write, Attach or Talk, where the input was never seen. New `ShellLaunch.OpenCapture`, latch saved before opening.
- No tips are written into Inbox any more. Remove `appendTipsToInboxFailOpen` from Skip, Chat and Call; people who already have tips keep them.

## 9. Tomorrow

### All done

Mocks: `1-path` 7–8, `7-return` 2. `AllDoneCard` gets one row, 56 dp:

- Tomorrow is empty: caption "Done: 3", row **What about tomorrow?**
- Tomorrow has tasks: caption "Tomorrow: Drop off the jacket, 9:00", row **Add for tomorrow**

Both open the dock with Tomorrow 9:00 already set (`CaptureRequest`). In the Inbox the same card takes the place of the Today section when its last task is ticked. It is shown until the end of the day, or until the person adds something for today. It is not shown if nothing was done today. No confetti, no streaks.

### The morning summary

Mocks: `1-path` 9–10, `6-notifications` 7–8.

- Asked once, in the question slot: "Send the day's tasks in the morning?", "If there is nothing to do, I won't write.", **At 8:00** · No need. Condition: two tasks or more for tomorrow, summary off, notifications allowed. "No need" is final; the switch stays in settings.
- Text rules and actions of the existing summary stay: first task with its time, then the second; "Move all N" when something is left from yesterday; an empty day sends nothing.
- **New rule:** if the day has one task and that task has its own reminder within two hours of the summary, the summary is not sent. Two notifications about one thing are noise.
- Time changes in the existing settings row.

## 10. Reminder notification

Mock: `6-notifications`. Android allows up to three actions and asks not to repeat the tap on the notification.

| Case | Title | Text | Actions |
|---|---|---|---|
| Task | the task | list name | Done · In 1 hour · Tomorrow |
| Repeating task | the task | list, repeat | Done · In 1 hour |
| Whole list | list name | "6 of 10 left" | In 1 hour · Tomorrow |

Today the title is the list name; the task must come first.

- **Done** ticks through `ItemCheckWriter`, stops the alarm, replaces the notification with "Done: Call Mum" and **Put back**. It closes itself after 15 s (`setTimeoutAfter`), makes no sound (`setOnlyAlertOnce`).
- **In 1 hour** moves the reminder, "I'll remind you at 20:00" and **Undo**, 15 s. For a repeating task only this occurrence moves. If the hour crosses midnight, the text names the day.
- **Tomorrow** is tomorrow at 9:00 and the confirmation says so.
- The snoozed reminder replaces the existing one, so it does not use up another free reminder.
- **Failed:** "Couldn't mark the task", "Open Gisti and try again." Never silent.
- **Already ticked or deleted elsewhere:** the notification just closes.
- Two quick taps: the first wins, the second does nothing.
- Private on the lock screen when the system hides content: `VISIBILITY_PRIVATE` with the public version "Reminder".
- `FullScreenReminderActivity` gets the same actions as buttons, 56 dp, next to Dismiss and Open, which stay.
- Work runs from the receiver with `goAsync` or a worker and survives a dead process.

## 11. Widget offer

Mock: `7-return` 1. One 56 dp row in the hint strip: "Widget with your tasks" · **Add** · close.

- When: the second day or later, the person has at least one open task, has ticked something, no question is on screen, the launcher supports pinning, no widget is placed.
- Once per install, through the existing `WidgetOfferGate`; closing it is final. It takes the day's only hint (`HomeHintJournal`).
- Not on the first day: the reminder question comes first, and hints are off that day already.
- **Add** calls `DeskWidgetPinner.requestPin`; Android shows its own preview. No confirmation is shown until the widget is really placed.
- In `WidgetPromoSheet` replace the third line: "A daily nudge to keep the streak going" promises something the widget does not do. New text: "Add a task without opening the app", only if the placed widget has that button; otherwise remove the line.

## 12. Ticking a task

Mock: `7-return` 3. Extends `AppRoundCheckbox` and `TaskRow`.

| Time | What | Spec |
|---|---|---|
| 0 ms | Haptic `Confirm`, in the same frame as the tap | |
| 0–140 | The ring fills | `effectsFast` |
| 0–260 | Scale 1 → 1.12 → 1 | `spatialFast` |
| 60–240 | The check is drawn along its path | `spatialFastTween`, 180 ms |
| 60–280 | Text fades to `onSurfaceVariant` and is struck through | `effectsDefault` |
| 600 | The row leaves, the list closes up | `spatialDefault` |

- Undo of a tick: no haptic, colour back in 140 ms.
- A second tap before 600 ms cancels the exit. Several quick ticks: each row has its own timer; the list closes up once, after the last.
- **Reduced motion:** colour change in 120 ms, no scale, no drawing, the row disappears without sliding. The haptic stays: it follows the system vibration setting.
- No sound. Last task of the day: the same feedback, then the all-done card fades in for 220 ms with the happy cloud.
- The tick is written at once, not after the animation.

Other motion:

| Element | Motion |
|---|---|
| Question appears | height and fade, `spatialDefault` + `effectsDefault`, 200 ms after the task is in the list |
| Question leaves | 140 ms fade, height `spatialFast` |
| Task moves to Today | `animateItem` with `spatialDefault` |
| Dock grows for several lines | `animateContentSize(spatialFastAs())` |
| Onboarding → list | the dock stays in place, content cross-fades 220 ms |

Under reduced motion all of these are a 120 ms fade.

## 13. Words

Strings go to `core/designsystem` in EN, RU and HI, with literal apostrophes. Reuse existing keys where the text is the same. Hindi needs a native check before release.

| Where | EN | RU | HI |
|---|---|---|---|
| Question | What do you want to remember? | О чём не хочется забыть? | क्या याद रखना है? |
| Line under it | Write it down and I'll remind you. | Запишите, а я напомню. | लिख दीजिए, Gisti याद दिलाएगा। |
| Top bar | I have an account / Skip | Уже есть аккаунт / Пропустить | मेरा अकाउंट है / छोड़ें |
| Field label | New task | Новое дело | नया काम |
| Examples header | For example | Например | जैसे |
| Example 1 | Call Mum | Позвонить маме | माँ को फ़ोन करना |
| Example 2 | Pay the internet bill | Оплатить интернет | इंटरनेट का बिल भरना |
| Example 3 | Water the plants / Saturdays | Полить цветы / По субботам | पौधों को पानी देना / हर शनिवार |
| Link | Start with a photo, file or chat | Начать с фото, файла или разговора | फ़ोटो, फ़ाइल या बातचीत से शुरू करें |
| Sheet | How do you want to start? | С чего начать? | कैसे शुरू करें? |
| Row 1 | Photo, file or link / I'll turn it into a list | Фото, файл или ссылка / Превращу в список | फ़ोटो, फ़ाइल या लिंक / सूची बन जाएगी |
| Row 2 | A big goal / I'll break it into steps | Большая цель / Разобью на шаги | बड़ा लक्ष्य / छोटे कदमों में बँटेगा |
| Row 3 | Talk to Gisti / By text or voice | Поговорить с Gisti / Текстом или голосом | Gisti से बात करें / लिखकर या बोलकर |
| Row 4 | Show an example / How a note becomes a list | Показать пример / Как записка становится списком | उदाहरण देखें / नोट से सूची कैसे बनती है |
| Signed in, empty | Signed in. No lists yet. | Вы вошли. Списков пока нет. | साइन इन हो गया। अभी कोई सूची नहीं है। |
| Sign-in offline | No internet. You can sign in later. | Нет сети. Войти можно позже. | इंटरनेट नहीं है। बाद में साइन इन करें। |
| Save failed | Couldn't save. Try again. | Не удалось сохранить. Попробуйте ещё раз. | सेव नहीं हुआ। फिर से कोशिश करें। |
| When | When should I remind you? | Когда напомнить? | कब याद दिलाऊँ? |
| Times | Today / Tomorrow / In 1 hour / Morning / Evening | Сегодня / Завтра / Через час / Утром / Вечером | आज / कल / 1 घंटे में / सुबह / शाम |
| Under Morning, Evening | tomorrow, 9:00 AM | завтра, 9:00 | कल, 9:00 |
| Refuse | No need | Не надо | ज़रूरत नहीं |
| Time is set | Remind you today at 7:00 PM? | Напомнить сегодня в 19:00? | आज शाम 7:00 बजे याद दिलाऊँ? |
| Its caption | Android will ask about notifications. | Android спросит про уведомления. | Android सूचनाओं की अनुमति माँगेगा। |
| Refused | The reminder won't arrive | Напоминание не придёт | रिमाइंडर नहीं आएगा |
| Its caption | Gisti notifications are off in Android. | Уведомления Gisti выключены в Android. | Android में Gisti की सूचनाएं बंद हैं। |
| Confirmation | I'll remind you today at 7:00 PM | Напомню сегодня в 19:00 | आज शाम 7:00 बजे याद दिलाऊँगा |
| Lines | 5 lines here (plural) | Здесь 5 строк (plural) | यहाँ 5 पंक्तियाँ हैं |
| | Add 5 tasks / As one task | Добавить 5 дел / Одним делом | 5 काम जोड़ें / एक ही काम |
| | 30 lines, room for 12 / The other 18 stay in the field. | Здесь 30 строк, поместятся 12 / Остальные 18 останутся в поле. | 30 पंक्तियाँ, जगह 12 की / बाकी 18 यहीं रहेंगी। |
| | 5 tasks added | Добавлено дел: 5 | 5 काम जोड़े गए |
| | 5 tasks added, 2 with a reminder | Добавлено дел: 5, с напоминанием: 2 | 5 काम जोड़े गए, 2 में रिमाइंडर |
| Repeats | What repeats? / Tick them, change the time later. | Что повторяется? / Отметьте, а срок поменяете потом. | क्या दोहराता है? / चुन लें, समय बाद में बदलें। |
| Limit | 1 reminder left out of 5. / Remove the limit | Свободно одно напоминание из 5. / Снять лимит | 5 में से 1 रिमाइंडर बचा है। / सीमा हटाएँ |
| Empty Inbox | Your tasks will be here / Write the first one with the button below. | Здесь будут ваши дела / Запишите первое кнопкой внизу. | आपके काम यहाँ होंगे / नीचे के बटन से पहला काम लिखें। |
| | Things that repeat | Повторяющиеся дела | दोहराने वाले काम |
| All done | All done for today / Done: 3 | На сегодня всё / Сделано: 3 | आज के सब काम पूरे / पूरे हुए: 3 |
| | What about tomorrow? / Add for tomorrow | Что на завтра? / Добавить на завтра | कल क्या करना है? / कल के लिए जोड़ें |
| Morning | Send the day's tasks in the morning? / If there is nothing to do, I won't write. / At 8:00 | Присылать утром дела на день? / Если дел нет, ничего не пришлю. / В 8:00 | सुबह दिन के काम भेजूँ? / काम न हों तो कुछ नहीं आएगा। / 8:00 बजे |
| Notification | Done / In 1 hour / Tomorrow | Готово / Через час / Завтра | हो गया / 1 घंटे में / कल |
| | Done: Call Mum / Put back | Сделано: Позвонить маме / Вернуть | पूरा: माँ को फ़ोन / वापस लाएँ |
| | I'll remind you at 8:00 PM | Напомню в 20:00 | रात 8:00 बजे याद दिलाऊँगा |
| | Couldn't mark the task / Open Gisti and try again. | Не удалось отметить дело / Откройте Gisti и попробуйте ещё раз. | काम पूरा नहीं दिखा सके / Gisti खोलकर फिर कोशिश करें। |
| Widget | Widget with your tasks / Add | Виджет с делами / Добавить | कामों वाला विजेट / जोड़ें |

The first example must be the same thing in the three languages, but the relation may be localised ("Mum" or "Mom" by region).

## 14. Accessibility and adaptive behaviour

- Every target is at least 48 dp; answers 52, notification buttons are the system's.
- Contrast, measured on the tokens: caption on a tile 6.1 light, 7.9 dark; link on the page 5.0 and 10.5; main button 5.7 and 9.8; limit line 8.3 and 7.9; checkbox ring 4.7.
- The question card is a polite live region: title and caption are read once, focus is not taken from the field. Answers read "Remind today at 19:00, Call Mum".
- An example row reads "Call Mum, today at 19:00. Puts it into the field".
- TalkBack and Switch Access: the question does not leave because of time, and the task row does not leave until focus moves on.
- The haptic is never the only signal.

| Window | Change |
|---|---|
| Height under 700 dp with the keyboard | No cloud; as many examples as fit, at least one |
| 320 dp | "Add task" becomes "Add"; three answers still fit |
| Font 1.3 and more | The time goes under the example text; no cloud with the keyboard |
| Font 1.5 and more | Answers in a column, 56 dp each, day and time on one line. With the dock open the question waits until it closes |
| Landscape | No keyboard by itself; content in two columns: question left, examples right |
| 600 dp and wider | Content up to 560 dp, centred; the question card up to 480 dp; sheets become dialogs |

Dark theme uses the same roles; the question card inside the dock has the dock's own tone, the tiles separate it.

## 15. For the owner

1. **List or widgets for a new install.** The spec lands the first task on the list and leaves the widget desk as the default for later launches. Recommendation: make the list the default until there are a few tasks; an almost empty desk explains little. It changes an earlier decision, so it is not in the slices.
2. **Morning summary on by default.** The spec asks. Turning it on silently for everyone who allowed notifications is one line, but it sends something the person did not request.
3. **Skip.** The brief asked to open the input once after Skip. On the new first screen the input is already open, so it opens on the next launch instead.

## 16. Analytics

`variant` stays `ai_welcome`; add `flow_version = 2` to every `onboarding_*` event so the two flows are not mixed.

| Event | Change |
|---|---|
| `onboarding_step_viewed`, `_step_completed` | `step = first_task`, index 1, count 2. `write`, `attach`, `talk` keep index 2. `showcase` is no longer sent |
| `onboarding_mode_selected` | Sent from the sheet: `write`, `attach`, `talk` |
| `onboarding_sample_used` | `origin = start_sheet` added |
| `onboarding_chip_tapped` | Also for examples: `example_call`, `example_bill`, `example_plants` |
| `onboarding_completed` | New seeds `first_task`, `signin`, `deeplink`; `has_time` added |
| `onboarding_started`, `_vm_created`, `_skipped`, `_rc_resolved`, `_ai_error_shown`, `_fallback_action`, `_voice_recorded`, `_starter_tapped`, `_chat_tapped`, `_call_tapped` | unchanged |
| new `onboarding_start_sheet_opened`, `onboarding_signin_result` | `result` |
| new `question_shown`, `question_answered` | `kind`, `answer`, `surface` (dock, plate) |
| new `lines_split` | `lines`, `added`, `result` (split, one, undo) |
| new `everyday_added` | `count` |
| new `reminder_action` | `action`, `target`. Fires in the background: mark it inactive in Amplitude, or it will look like a visit |

Never send task text. Existing notification-permission events keep their names; add a source for the question card.

## 17. Order of work

Slices are independent unless noted. One commit each. Paths are under each module's `com/antonchuraev/homesearchchecklist`.

| # | Slice | Who | Files | Needs |
|---|---|---|---|---|
| 1 | Notification actions | `@android-platform-expert` | `composeApp/androidMain/notification/ReminderReceiver.kt`, `FullScreenReminderActivity.kt`, new action receiver, manifest; `ItemCheckWriter`, `ItemReminderWriter` as they are | |
| 2 | Ticking | `@compose-expert` | `AppRoundCheckbox.kt`, `components/TaskRow.kt` | both files are being edited now: after that work lands |
| 3 | One evening, "tonight" in the lexicon | `@core-expert` | `create/TaskDraft.kt`, activation options, `EnDateLexicon.kt`; tests in a separate commit | |
| 4 | Question row | `@feature-expert`, then `@compose-expert` | `inbox/ReminderAskController.kt`, `InboxMorningCards.kt`, `InboxViewModel.kt`, `InboxScreen.kt`, `activation/*` | 3 |
| 5 | Onboarding `FirstTask` | `@feature-expert`, then `@compose-expert` | `feature/onboarding/.../welcome/*`, `SplashViewModel.kt`, `ShellLaunch.kt`, `App.kt`, `AnalyticsEvents.kt` | 4 for the full path; works without it |
| 6 | Skip, empty Inbox, input once | `@feature-expert` | `components/EmptyStart.kt`, `ShellLaunch.kt`, `App.kt` | 5 |
| 7 | Several lines | `@feature-expert` | new pure `LineSplitter` with tests, `InboxViewModel.addTask`, the slot of 4 | 4 |
| 8 | Repeats sheet | `@feature-expert`, then `@compose-expert` | new sheet, `EmptyStart.kt`, `ReminderLimitGate` | 6 for the way in |
| 9 | All done, tomorrow | `@compose-expert` | `today/MyDayBody.kt`, `InboxScreen.kt` | |
| 10 | Morning question and the one-task rule | `@feature-expert` | slot of 4, `retention/MorningSummary.kt` | 4 |
| 11 | Widget offer | `@feature-expert` | `hints/HomeHintRules.kt`, `WidgetPromoSheet` text | |

Start with 1, 3 and 4: they help everyone who already uses the app.

Traps:

1. The question card lives inside the dock's own node, above the field. Do not add a second surface with `imePadding`: the dock already owns the keyboard insets.
2. The dock and the plate show the same question state from the ViewModel, not two copies.
3. A task is a template item and a fill item. Adding, undoing and ticking from a notification must write both, in one write.

### Screenshots to take

360 × 780, 320 × 640, 412 × 915, 840 × 1280 · light, dark · font 1.0, 1.5, 2.0 · EN, RU, HI. States: each question of section 4, each time window, a 90-character task, 30 pasted lines, limit at 1 and at 0, sign-in running.

## 18. Check and critique

Mocks are in the session scratchpad (`first-minutes/final`), not in the repository: `1-path`, `2-first-screen`, `3-remind-row`, `4-many-lines`, `5-repeating`, `6-notifications`, `7-return`, `8-stress`.

**Round 1 → 2:** content jumped at the first letter, now top aligned · a plus on examples promised an instant save, replaced by "For example" · the task name wrapped the question to two lines, now a caption · two blue buttons for several lines, send hides · Skip led to the same question, now a different screen · a summary and a reminder about one task an hour apart, new rule · repeats over the limit would have been added without a reminder, now they do not tick · "by phone" read as a phone call, now "by voice".
**Round 2 → 3:** the link was squeezed at font 1.5 and on 320 × 640, examples now fit by height · widget text wrapped · long English and Hindi checked at 320.

Heuristics (Nielsen, 0–4): status 4 · real-world words 4 · control and undo 4 · consistency 3 · error prevention 4 · recognition 4 · efficiency 3 · minimalism 4 · error recovery 3 · help 3. Total 36 of 40. This is the author's own score; a fresh critic has not looked yet.

No open P0 or P1. Left open:

- P2: the question is far from the only task in an almost empty list. Kept near the thumb on purpose; the caption ties them. Watch it on a device.
- P2: "Saturdays" in the example does not show 10:00 until it is tapped.
- P3: the sign-in message covers the link for a few seconds.

Not checked: real keyboard and permission dialog, the haptic, motion on a device, TalkBack, Hindi by a native reader. HTML mocks cannot show them.

## 19. References

- [Todoist Quick Add](https://www.todoist.com/help/articles/use-task-quick-add-in-todoist-va4Lhpzz): one field, several pasted lines become several tasks.
- [Todoist reminders](https://www.todoist.com/help/articles/introduction-to-reminders) and [Google Tasks notifications](https://support.google.com/tasks/answer/13486720): acting from the notification.
- [Microsoft To Do, My Day](https://support.microsoft.com/en-us/ToDo/my-day-and-suggestions): the day starts from a short choice.
- [Things, This Evening](https://culturedcode.com/things/features/): evening as one clear moment.
- [Any.do Moment](https://support.any.do/moment/): planning as a small ritual; taken as a question, not as a full-screen mode.
- [Complaints about the completion sound in Microsoft To Do](https://techcommunity.microsoft.com/discussions/to-do/microsoft-to-do-problems-with-the-bell-sound/2264104): why there is no sound.
- [Superlist reviews](https://www.producthunt.com/products/superlist/reviews): pasting lines is missed when it is absent.
- [Android: notification permission](https://developer.android.com/develop/ui/views/notifications/notification-permission): ask in context, after the person's action.
- [Android: notifications](https://developer.android.com/develop/ui/views/notifications/build-notification): up to three actions.
