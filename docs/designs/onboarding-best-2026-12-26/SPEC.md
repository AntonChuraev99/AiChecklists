# Onboarding: your first task, two questions, one agreement

- **Platform:** Android (Compose Multiplatform). **Method:** native, HTML mocks at 360 × 800. **Mode:** Operate, with one warm moment (the agreement).
- **Builds on:** [First minutes](../first-minutes-2026-12-25/SPEC.md). Where the two differ, this one wins. "No paywall in onboarding" stays.
- **Status:** ready for implementation. Mocks are binaries and stay out of git; frame names are given in brackets, for example [02].

## 1. The idea

The person writes down one task of their own, answers two one-tap questions, and Gisti repeats the answers back as an agreement. Only the tap on "Deal" opens the Android notification dialog, once, for both reasons.

**The through-line: their own task travels.** It is typed on screen 1, gets a time on screen 2, stands in the sample notification on screen 3, in the agreement on screen 4, in the widget on screen 5, and is waiting in Inbox at the end. The cloud sits on whatever holds the task, at one fixed height, so the four steps read as one place where only the object under the cloud changes.

| # | Screen | Shown when | Frame |
|---|---|---|---|
| 0 | Splash | always | 01 |
| 1 | What do you want to remember? | onboarding is on | 02, 03, 04 |
| 1a | Example: a note becomes tasks | "Example" was tapped | 05, 06 |
| 2 | When should I remind you? | the task has no time | 07 |
| 3 | Send your plan at 8:00? | after 2, or after 1 when the time was already set, or after an AI result | 08, 09 |
| 4 | Do we have a deal? | at least one of the two answers was not "No need" | 10, 11, 12 |
| 5 | Widget instead of notifications | notifications were refused | 13 |
| | Inbox with the task | the end | 14 |

Skip on screen 1 goes straight to Inbox: no questions, no agreement.

## 2. The common stage of screens 2–4

```
status bar
top bar 48     [Back]      three segments      [Skip]
title          headlineLarge, centred; optional line under it, bodyLarge, onSurfaceVariant
cloud 120      its lower edge overlaps the object by 9 dp, centred
object         top edge at the same y on every step, 16 dp side margins
(free space)
answers        pinned to the bottom, 16 dp margins
```

- At 360 × 800 the object starts at y = 286 dp. Implement it as a fixed title zone, not as a hard-coded y: the zone is tall enough for a title and two lines, the title is centred in it. When a title needs more, the zone grows and the object moves down.
- The three segments are 88 dp wide, 4 dp high, `primary` for done and current, `outlineVariant` for the rest. One node for TalkBack: `onboarding_progress_a11y`. If a step is skipped, its segment is already filled; the number never changes in the middle of the path.
- Primary button 56 dp (`AppButton`). Text buttons at least 48 dp high. Two secondary answers share one row only if each fits on one line, otherwise they stack.
- Content scrolls when it does not fit; the buttons stay pinned with a hairline above them (`outlineVariant`).

## 3. Screens

### 0. Splash [01]

Cloud 168 dp (picture side), "Gisti" in `displaySmall` under it, on `background`. No spinner. "Getting ready..." appears only after 1.5 s, together with the Think pose. The cloud then moves to its place on screen 1 (`spatialSlow`), the name fades out (`effectsFast`). Android 12 and newer draw a system splash before ours: check that its icon and background colour do not flash a second, different logo.

### 1. What do you want to remember? [02]

Top to bottom at 360 × 800 with the keyboard open:

| Zone | Height | Content |
|---|---|---|
| Top bar | 48 | "I have an account", "Skip" |
| Head | 76 | cloud beside the question (`titleLarge`) and the promise (`bodyLarge`) |
| AI row | 32 + 112 | label `labelLarge` left, link "Example" right; three tiles 8 dp apart |
| Terms | 32 | `bodySmall`, `onSurfaceVariant`, two links in `primary` |
| Dock | 124 | field 56 dp and the rail |

**AI tiles.** `AppShapeTokens.Group`, white `labelLarge` text at the bottom, a small picture at the top. Each is a button to a step that exists today.

| Tile | Ground (`AppTilePalette`) | Picture | Opens |
|---|---|---|---|
| Photo or file | Peach | a crop of the existing sample note, tilted 5° | `Attach` |
| A big goal | Green | steps with a flag | `Write` |
| By voice | Lilac | a sound wave | `Talk` |

**Examples live in the dock's rail while the field is empty:** the word "For example", then suggestion chips "Call Mum 19:00", "Pay the internet bill, tomorrow", "Water the plants, Saturdays". The rail scrolls sideways. With the first letter the same rail turns into the due chips, so the dock never changes its height. A chip does what an example row does today: fills the field and sets the time structurally.

**Typed text** [03]. The recognised words get a `primaryContainer` highlight, the chip shows the resolved time, the cloud goes Listen and gives one short Happy nod (500 ms) when a time is recognised. Nothing else on the page moves.

**Long text** [04]. When the text looks like several tasks, the AI tiles leave and a band appears in the dock above the field: tiny cloud, "Split into tasks" (`titleMedium`), "AI breakdown. Free ones left: N" (`bodySmall`), chevron; `primaryContainer`, `AppShapeTokens` 20 dp, at least 60 dp high, the whole band is the button.
- It looks like several tasks when: three or more parts separated by commas, semicolons, line breaks or "and", or more than 80 characters. A pure function with tests. <!-- docs-leak-scan: reviewed — text length threshold, not a metric -->
- Send stays the only solid button: the text can always be saved as one task.
- N = balance divided by the price of one analysis, rounded down, from the same source the wallet uses. Not loaded: show the line without the number. Zero: "No free AI breakdowns left"; the band stays and leads to the existing out-of-credits message. Premium: only "AI breakdown".
- Pasted lines keep their own existing question ("5 lines here"); the band is not shown together with it.

**Terms.** One quiet line, two inline links to `TERMS_OF_USE_URL` and `PRIVACY_POLICY_URL`. The constants live in `feature/paywall/data/PaywallConfig.kt`, a module onboarding does not depend on: move them to a shared place or pass them in, do not copy the addresses.

**Without the keyboard** the cloud is 136 dp above the question and the tiles show their captions ("A note, a receipt, a screenshot" and so on), tile height as needed.

**What leaves when it is tight, in this order:** tile captions, the cloud, the promise line, then the three tiles collapse into one row (section 9). The question, one way to the AI, the terms and the field always stay.

### 1a. The example [05, 06]

A demonstration. It writes nothing to the database, costs no credits and needs no network.

1. The note fills the top (328 × 268 dp, `Group` shape). Under it, cloud Think and "Reading the note…".
2. A line of the note is highlighted (`AppTilePalette.Sun`, 38%), its tasks slide out into the card below, 120 ms apart. The struck-out line is highlighted and produces nothing. The newest row has a `primaryContainer` ground while it is the newest.
3. After the last line the note shrinks into a thumbnail at the top right, the rows close up, the cloud turns Happy: "The note became 8 tasks, three with a date". The buttons fade in.

| Line in the note | Rows | Time |
|---|---|---|
| call mom re: Sunday | Call Mum about Sunday | none: the note has no time and we do not invent one |
| milk, eggs, bread | Milk · Eggs · Bread | |
| dentist Tue 3pm | Dentist | nearest Tuesday, 15:00 |
| pay electricity before 15th | Pay the electricity | the next 15th |
| library books! | Return the library books | |
| gym (struck out) | nothing | |
| yoga Thu | Yoga | nearest Thursday |

Dates are computed from today and written with the app's formatter. A tap anywhere shows the result at once. "Try with my own photo" opens `Attach`; "Write a task" returns to screen 1 with the cursor in the field.

**Honesty condition.** The real analysis must also turn "dentist Tue 3pm" into a dated item: run every item's text through `SmartDateParserImpl` after the AI answers. If that is not done, the example must lose its dates or be removed.

### 2. When should I remind you? [07]

- The object is a card with their task: ring, text (`titleLarge`, up to three lines), and an empty dashed place on the right where the time will land.
- 48 dp below it two tiles, 148 dp high: day (`titleMedium`), time (`displaySmall`), the day arc with the sun where that hour is. Evening uses `BlueEvening`, morning `Blue`. The two times come from the existing choice logic in `CaptureQuestionHolder`; "In 1 hour" shows the words on top and the clock time below.
- "Other time" (tonal button) opens the existing picker. "No need" is a text button.
- On a tap: haptic, the time flies from the tile into the dashed place (`spatialDefault`), 350 ms pause, next screen. The time is saved before anything else happens.
- Closing the picker without a choice returns here and is not a refusal.

### 3. Send your plan at 8:00? [08, 09]

- The object is a morning: `Blue` sky, the sun on the horizon, the large time, and the sample notification below the horizon. Drawn with the palette, no bitmap.
- The sample uses the same templates as the real summary and the person's own task:
  - with a time [08]: "Call Mum at 7:00 PM" / "1 task for today"
  - without a time [09]: "Buy batteries" / "1 task without a time"
  - after an AI list: its first dated item, as in the timed sample. With no dates the screen is skipped: the summary counts undated tasks from Inbox only, so it would stay silent about this list. A long list (packing, shopping) must not open every morning. The question comes later as the card of section 8.
- It is a sample of the form, not a promise for tomorrow: a task set for today at 19:00 will be over by then. TalkBack says "Sample notification", and nothing on the screen says "tomorrow".
- The notification drops in from above by 24 dp (`spatialDefault`), once.
- "Yes, at 8:00" is primary; "Other time" opens the picker from `MorningSummarySheet` and changes the time in the title, the sky, the sample and the button; "No need" is text.
- The answer is stored here. The summary is switched on only after "Deal" and permission.
- If the summary is already on (a reinstall), skip the screen.
- The sample comes from `MorningSummarySample` (`core:datastore:api`, bound on Android only: `getOrNull()`), the same function that writes the notification.

### 4. Do we have a deal? [10, 11, 12]

A short letter from the cloud, not a list of points. One sheet of paper (`surfaceContainerLowest` or whatever the card role is, 28 dp shape), text 20/28 medium, the person's own values in `primary` bold inside the sentences.

> You write it down: in words, a photo or by voice.
> I remind you: **"Call Mum", today at 7:00 PM**.
> And I send your plan for the day, **every morning at 8:00**.
> *No tasks, no message. Change your mind, turn it off in Overview.*

- Build each sentence as one string with a placeholder and style the placeholder's span. Never glue sentences from pieces: word order differs in Hindi.
- A sentence whose answer was "No need" is not shown. The first and the last line are always shown.
- After an AI list the second sentence speaks only about the tasks that have a date, because only they will ring. Frame [12] still shows the earlier wording ("8 tasks, three with a date"); the table in section 6 wins. With no dated items the sentence is not shown. If the list has no dates, there is nothing to agree on: open the list.
- A long task name: at most two lines, then an ellipsis inside the quotes.
- Under the paper, right above the button: "Next, Android will ask to allow notifications." It is hidden when the dialog will not appear (permission granted, or Android 12 and older).

**The signature moment** [11], after the tap on "Deal":

| Time | What | Spec |
|---|---|---|
| 0 ms | Haptic `Confirm`; the button gets a check, the other answers fade | `effectsFast` |
| 0–320 | The cloud turns Happy and hops 6 dp off the paper, a flat shadow stays under it | `spatialDefault` |
| 0–140 | The title changes to "Deal!" | `effectsFast` cross-fade |
| 120, 240 | The person's values, one after another: from `primary` to `onSurface` with a golden underline drawn left to right | 180 ms each |
| 300–480 | The seal, the golden tick from the cloud's own tuft, lands on the lower right corner: scale 1.4 → 1, tilt −8° | `spatialFast` |
| 600 | The Android dialog opens, or the next screen | |

A single tap. No holding, no drawing, no confetti. The seal is a small new vector in `core/designsystem`; it is decoration and has no description.

| Result | What happens |
|---|---|
| Allowed, or no dialog needed | the task's alarm is set, the summary is on, go to Inbox |
| "Don't allow" or the dialog was swiped away | the time stays on the task without a notification, the summary stays off, go to screen 5 |
| "Without notifications" | no dialog, go to screen 5 |
| Notifications blocked in the system settings | the dialog cannot open; go to screen 5 with "Open settings" |
| Returned from the settings with permission | switch everything on as if "Deal" had succeeded, go to Inbox |
| "Skip" | as "Without notifications", but without screen 5 |

### 5. Widget instead of notifications [13]

- The object is a piece of a home screen: a flat calm ground, the real widget view with their task, blank round icons. Reuse `TodayWidgetPreview` from `AddWidgetSheet.kt`; the icons are circles, never other companies' logos.
- "Add widget" calls `DeskWidgetPinner.requestPin`. Unsupported launcher: the existing manual sheet. Android does not report a refusal, so any return from the system sheet leads to Inbox.
- "Open settings" is a tonal button between the two others, only when notifications are blocked.
- Uses the install's only offer: `WidgetOfferGate.tryClaim()` must succeed, otherwise go straight to Inbox. Also skip it when a widget is already placed.
- No reproach in words or in the cloud's face: the pose is Idle.

### Inbox [14]

The person's task in the list, the existing snackbar "I'll remind you today at 7:00 PM · Change". After two "No need": "Saved without a reminder". After an AI branch: the created list opens, as today.

## 4. Back and Skip

| Screen | Back | Skip |
|---|---|---|
| 1 | hides the keyboard, then leaves the app | Inbox with the field open and the text kept |
| 1a | screen 1 | as on 1 |
| 2 | Inbox: the task is saved, an empty field would look like a loss | Inbox; the existing card asks about the time later |
| 3 | screen 2, or the AI result, or Inbox if neither was shown | Inbox; the question may come once as a card |
| 4 | screen 3 | Inbox, notifications stay off |
| 5 | Inbox | there is no Skip, "Not now" does the same |

Steps replace each other inside `WelcomeOnboardingScreen` (`OnboardingStep`), they are not routes. The final navigation clears onboarding from the back stack, as today. Predictive back moves between steps with the same transition reversed.

## 5. Components

| Element | Existing piece | Tokens | States |
|---|---|---|---|
| Field and rail | `QuickCaptureDock`, `CaptureDockOverlay`, `CaptureChips` | `AppSurface.bottomChrome()` | empty with examples, typed, long, recording, saving, error |
| Cloud | `GistiCloud` | sizes 76, 120, 136, 168 | idle, listen, think, happy |
| AI tile | new `OnboardingWayTile`, grown out of the start sheet rows | `AppTilePalette`, `Group` | normal, pressed, disabled while saving |
| Compact AI row | `StartActionRow` and the existing `StartSheetContent` | card surface | one row, opens the sheet |
| Split band | new `SplitIntoTasksBand` | `primaryContainer` / `onPrimaryContainer` | with a number, without, none left |
| Example rows | `AppRoundCheckbox` drawn as decoration, `groupSegment` | `bodyLarge`, `labelLarge` in `primary` | newest, settled |
| Step stage | new `OnboardingStage(title, line, mood, object, answers)` | section 2 | normal, large font, landscape |
| Time tile | new, on the arc drawing of `DeskTodayTile` | `Blue`, `BlueEvening` | normal, pressed, chosen |
| Morning panel | new `MorningPlanPanel` | `Blue`, `Sun` | with a time, without a time |
| Agreement | new `AgreementLetter` | card, `primary`, `Sun` for the underline | asked, agreed |
| Widget scene | `TodayWidgetPreview` | `AppTilePalette` | normal, blocked |
| Buttons | `AppButton` | | normal, disabled while the permission dialog is open |

No new colours, radii or text sizes. The underline and the home-screen ground have no token of their own; the closest are `Sun` at 50% and `secondaryContainer`. If they look wrong, ask before adding a hex value.

## 6. Words

EN, RU and HI go to `core/designsystem` strings with literal apostrophes. Reuse a key when the text is the same. Clock times follow the device format. Hindi needs a native check.

| Where | EN | RU | HI |
|---|---|---|---|
| 1 question | What do you want to remember? | О чём не хочется забыть? | क्या याद रखना है? |
| 1 promise | Write it down and I'll remind you. | Запишите, а я напомню. | लिख दीजिए, Gisti याद दिलाएगा। |
| 1 field | New task | Новая задача | नया टास्क |
| 1 rail | For example | Например | जैसे |
| 1 AI label | Or hand it to me, I'll sort it out | Или отдайте мне, разберу сам | या मुझे दे दीजिए, मैं सँभाल लूँगा |
| 1 link, short | Example | Пример | उदाहरण |
| 1 link, spoken | Show an example | Показать на примере | उदाहरण देखें |
| Tile 1 / caption | Photo or file / A note, a receipt, a screenshot | Фото или файл / Записка, чек, скриншот | फ़ोटो या फ़ाइल / नोट, रसीद, स्क्रीनशॉट |
| Tile 2 / caption | A big goal / I'll break it into steps | Большая цель / Разобью на шаги | बड़ा लक्ष्य / छोटे कदमों में बँटेगा |
| Tile 3 / caption | By voice / Tell me, I'll write it down | Голосом / Расскажите, я запишу | बोलकर / आप बताइए, मैं लिख लूँगा |
| 1 terms | By continuing, you agree to the Terms and Privacy Policy. | Продолжая, вы принимаете Условия и Политику конфиденциальности. | आगे बढ़कर आप शर्तें और निजता नीति स्वीकार करते हैं। |
| Band | Split into tasks | Разобрать на задачи | टास्क में बाँटें |
| Band line | AI breakdown. Free ones left: %d | Разбор с ИИ. Бесплатных осталось: %d | AI से। मुफ़्त बचे: %d |
| Band, none | No free AI breakdowns left | Бесплатных разборов не осталось | मुफ़्त AI बँटवारा नहीं बचा |
| 1a reading | Reading the note… | Читаю записку… | नोट पढ़ रहा हूँ… |
| 1a result | The note became 8 tasks, three with a date | Из записки вышло 8 задач, три со сроком | नोट से 8 टास्क बने, तीन में तारीख है |
| 1a buttons | Try with my own photo / Write a task | Сфотографировать свою / Записать задачу | अपनी फ़ोटो से करें / टास्क लिखें |
| 1a row 1 | Call Mum about Sunday | Позвонить маме про воскресенье | रविवार के बारे में माँ को फ़ोन |
| 1a rows 2–4 | Milk / Eggs / Bread | Молоко / Яйца / Хлеб | दूध / अंडे / ब्रेड |
| 1a rows 5–8 | Dentist / Pay the electricity / Return the library books / Yoga | Стоматолог / Оплатить электричество / Вернуть книги в библиотеку / Йога | दाँतों के डॉक्टर / बिजली का बिल भरना / लाइब्रेरी की किताबें लौटाना / योग |
| 2 title | When should I remind you? | Когда напомнить? | कब याद दिलाऊँ? |
| 2, 3 answers | Other time / No need | Другое время / Не надо | दूसरा समय / ज़रूरत नहीं |
| 3 title | Send your plan at %s? | Присылать план в %s? | %s बजे दिन का प्लान भेजूँ? |
| 3 line | One notification in the morning. No tasks, no message. | Одно уведомление утром. Задач нет, не пишу. | सुबह एक सूचना। टास्क न हों तो कुछ नहीं आएगा। |
| 3 yes | Yes, at %s | Да, в %s | हाँ, %s बजे |
| 3 sample, untimed | %d task without a time (plural) | %d задача без времени (plural) | %d टास्क, बिना समय के |
| 4 title | Do we have a deal? | Договорились? | पक्का? |
| 4 title, after | Deal! | Договорились! | पक्का! |
| 4 you | You write it down: in words, a photo or by voice. | Вы записываете: словом, фото или голосом. | आप लिखेंगे: शब्दों में, फ़ोटो से या बोलकर। |
| 4 task | I remind you: "%1$s", %2$s. | Я напоминаю: «%1$s», %2$s. | मैं याद दिलाऊँगा: “%1$s”, %2$s। |
| 4 list | I remind you of the tasks with a date: %2$d in the list "%1$s". | Я напоминаю о задачах со сроком: в списке «%1$s» их %2$d. | मैं तारीख वाले टास्क याद दिलाऊँगा: सूची “%1$s” में %2$d। |
| 4 plan | And I send your plan for the day, every morning at %s. | И присылаю план на день, каждое утро в %s. | और दिन का प्लान भेजूँगा, हर सुबह %s बजे। |
| 4 plan, alone | I send your plan for the day, every morning at %s. | Я присылаю план на день, каждое утро в %s. | मैं दिन का प्लान भेजूँगा, हर सुबह %s बजे। |
| 4 promise | No tasks, no message. Change your mind, turn it off in Overview. | Задач нет, не пишу. Передумаете, выключите в «Обзоре». | टास्क न हों तो कुछ नहीं आएगा। मन बदले तो “ओवरव्यू” में बंद कर दें। |
| 4 next | Next, Android will ask to allow notifications. | Сейчас Android спросит разрешение на уведомления. | अब Android सूचनाओं की अनुमति माँगेगा। |
| 4 buttons | Deal / Without notifications | Договорились / Без уведомлений | पक्का / सूचनाओं के बिना |
| 5 title | Then I'll put your tasks on your home screen | Тогда положу задачи на экран телефона | तो टास्क आपकी होम स्क्रीन पर रख दूँगा |
| 5 line | No notifications. You see your tasks whenever you pick up your phone. | Без уведомлений. Задачи видно, когда берёте телефон. | सूचनाएँ नहीं। फ़ोन उठाते ही टास्क दिखेंगे। |
| 5 buttons | Add widget / Open settings / Not now | Добавить виджет / Открыть настройки / Не сейчас | विजेट जोड़ें / सेटिंग खोलें / अभी नहीं |
| Two refusals | Saved without a reminder | Сохранено без напоминания | बिना रिमाइंडर के सेव हुआ |

Use the real tab name for "Overview" in every language. The number words in "8 tasks, three with a date" are fixed text of the example.

## 7. States

| State | Behaviour |
|---|---|
| Loading | Only the splash and the AI steps wait. Screens 2–5 are local and never show a loader |
| Saving the task fails | Stay on screen 1, keep the text, "Couldn't save. Try again.", `AppLogger.error` |
| Saving a time or an answer fails | Stay, the tile returns to normal, the same snackbar |
| Double tap | The first tap wins; answers are disabled until the step changes |
| Offline | Screens 1–5 and the example work. AI steps keep their existing two ways out. Sign-in says "No internet. You can sign in later." |
| Rotation | Step, text, answers and the end of the example survive (`SavedStateHandle`) |
| Process death after the task was saved | Onboarding counts as completed, open Inbox. Unanswered questions come as cards |
| Signed in from screen 1 | No questions, home |
| Opened by a link, or onboarding is off | No path. The questions come as cards |
| Reminder limit already used (returning user) | Screen 2 is skipped, the agreement speaks only about the plan |
| Consent window (EEA, UK) | Over screen 1 as today. The keyboard must not open under it: autofocus waits until it is closed |

## 8. After onboarding: keeping the word

**The plan at 8:00.**
- Open tasks without a date from Inbox count too. Timed and untimed: "1 task for today, and 2 more without a time" / «На сегодня 1 задача, и ещё 2 без времени» / «आज 1 टास्क, और 2 बिना समय के». Only untimed: the title is the task, the text is "1 task without a time"; two or more: "Buy batteries, and 2 more" / «Купить батарейки и ещё 2» / «बैटरी खरीदना, और 2».
- One message in the morning. If the summary goes out, the day-one comeback notification does not. Today the order is the opposite.
- An empty day sends nothing, on the first morning as well.
- Existing rule kept: a single task with its own reminder within two hours of the summary cancels the summary.
- No text says "exactly": without the exact-alarm permission it may come later.
- Outside onboarding the question is a card with the same words, once, when tomorrow has two tasks or more, the summary is off and notifications are allowed.
- When the summary is on, "Good night" shows "Tomorrow starts at 8:00: …" instead of the switch.

**What about tomorrow?** `AllDoneCard` gets one row, at least 56 dp: "What about tomorrow?" with "Add for tomorrow" under it and a plus. It opens the dock with Tomorrow 9:00 set; the keyboard does not open before the tap. After the first task: "Tomorrow: 1 task" with "Add more". Once a day; the evening screens then only inform.

**The widget.** After screen 5 the other three offers stay silent (one gate). The quiet strip in Inbox remains.

## 9. Accessibility and adaptive

- Targets at least 48 dp. The two terms links are inline text, so give each a custom accessibility action, and keep 12 dp of free space around the line.
- Contrast on the tokens: secondary text on the page and on the dock, white on all three tiles, and `primary` on the paper are above 4.5:1.
- TalkBack: no autofocus, focus starts on the title. The example announces only its result, once. The agreement is read as one text; after the tap "Deal!" is a polite announcement and the dialog waits for 600 ms as for everyone. The cloud, the seal, the arcs and the blank icons have no description. The sample notification reads "Sample notification: …".
- The colour of the person's values is not the only sign: they are also bold.
- **Reduced motion:** every change is a 120 ms fade; the example opens on its result; the agreement shows its final state at once; the haptic stays. `LocalReducedMotion` is always `false` today (`Theme.kt`): connect it to the system animation scale before slice 2, or none of this works.

| Window | Change |
|---|---|
| Font 1.3 and more, or under 700 dp high with the keyboard | No cloud on screen 1; tiles without captions |
| Font 1.5 | Screen 1 [15]: no promise line, the three tiles become one row with three small icons, "Or hand it to me, I'll sort it out" and a chevron; it opens the existing sheet with all four ways, the example included. Screens 2–4 [16, 17]: no cloud, left-aligned title, no sky on screen 3, all answers stacked, the text scrolls under pinned buttons |
| Font 2.0 | As 1.5; "Next, Android will ask…" moves into the scrolling text |
| 320 dp | Tiles keep three in a row, the label may take two lines; time tiles stay in a pair |
| Landscape phone | Screen 1 in two columns as today. Screens 2–5: cloud and object left, title and answers right |
| 600 dp and wider | Content up to 480 dp, centred; the dock as today |
| Dark theme | The same roles. The paper is the dark card, the underline is `Sun` at 35% |

## 10. Motion between steps

| Element | Motion |
|---|---|
| Step to step | The object and the title fade and shift 24 dp in the direction of travel, `spatialDefault` + `effectsDefault`. The cloud, the top bar and the progress stay in place; the cloud only changes its pose |
| Screen 1 to 2 | The dock goes down with the keyboard; the typed text moves from the field into the card (shared element, `spatialSlow`) |
| Progress | The segment fills left to right, `effectsDefault` |
| AI tiles leave, band appears | fade `effectsFast`, height `spatialFast` |
| Screen 5 to Inbox | cross-fade `effectsDefault` |

If the shared element costs more than a day, ship the cross-fade: the path does not depend on it.

## 11. Analytics

`flow_version = 3` on every `onboarding_*` event. Never send the task's text or the list's name.

| Event | Properties |
|---|---|
| `onboarding_step_viewed`, `_step_completed` | `step` = first_task, example, when, morning, pact, widget; `has_time` on first_task |
| `onboarding_mode_selected` | `mode`, new `source` = tile, sheet, band, example |
| `onboarding_sample_used`, new `onboarding_sample_next` | `origin`; `choice` = own_photo, write |
| `question_shown`, `question_answered` | `kind` = when, morning, tomorrow; new `surface` = onboarding, my_day; `answer` |
| new `onboarding_pact_shown` | `has_task_time`, `has_morning`, `seed` |
| new `onboarding_pact_accepted` | |
| new `onboarding_pact_declined` | `how` = button, skip |
| Existing permission result | source `onboarding_pact` |
| `widget_promo_shown`, `_accepted`, `_dismissed` | new `variant` = onboarding_refused |
| `onboarding_completed` | `seed`, `has_time`, `has_morning` |

## 12. What goes away

Check for references first.

- The sheet stays only as the compact way in; the blue link "Start with a photo, file or chat" is replaced by the tiles.
- The card "For example" with rows: its content moves into the rail.
- `insertSample()` and finishing onboarding through the example.
- The old icon and the spinner on the splash.
- `deskseed/MiniHome.kt`, `deskseed/DeskSeedSteps.kt`, `DeskSeedScreenshotMatrixTest`; strings `onb_q1_*`, `onb_q2_*`.

All ways to start that exist today remain: write, photo, file, link, goal, chat, call, voice, example, account, skip.

## 13. Order of work

Paths are under each module's `com/antonchuraev/homesearchchecklist`. Slices 2 and 3 go out in one release: an agreement that is not kept is worse than none.

| # | Slice | Who | Files | Accepted when |
|---|---|---|---|---|
| 1 | First screen, example, splash | `@feature-expert`, then `@compose-expert` | `feature/onboarding/.../welcome/FirstTaskStep.kt`, `OnboardingContract.kt`, `WelcomeOnboardingViewModel.kt`, `components/*`; `feature/splash/.../SplashScreen.kt`; item dates in `feature/analyze` | At 360 × 800, font 1.0, keyboard open: question, AI row, terms and field are all visible without scrolling. At 1.5 nothing is cut. After the example there are no new lists and the balance is the same. A real note with "Tue 15:00" gives a dated item. Both links open |
| 2 | Three steps and the agreement | `@feature-expert`, then `@compose-expert` | `OnboardingContract.kt`, `WelcomeOnboardingViewModel.kt`, new `welcome/steps/*`; `question/CaptureQuestionHolder.kt`; `core/designsystem` theme for reduced motion; `AnalyticsEvents.kt` | The dialog opens only after "Deal" and at most once. Two "No need": no agreement. The time is saved before the dialog. After "Don't allow" the task keeps its time and the summary is off. Rotation and process death lose neither the task nor the answers |
| 3 | Keeping the word | `@android-platform-expert`, `@feature-expert` for the card | `composeApp/src/androidMain/.../retention/MorningSummary.kt`, `MorningSummaryText.kt`, `RetentionPushScheduler.kt`; `feature/home/.../today/EveningScreens.kt` | Tests with two different summary times: an undated task is in the text; an empty day sends nothing; on a summary morning the comeback notification is not sent; the card is shown once |
| 4 | What about tomorrow? | `@feature-expert` | `feature/home/.../components/AllDoneCard.kt`, `today/EveningScreens.kt` | Appears after the last task of the day is ticked, once a day; creates a task for tomorrow 9:00; that evening nothing asks about tomorrow again |
| 5 | Widget for those who refused | `@feature-expert`, then `@compose-expert` | new step; `composeApp/.../navigation/AddWidgetSheet.kt`; `desk/DeskWidgetPinner.kt`; `WidgetOfferGate.kt` | Only after a refusal and once per install; an unsupported launcher gets the manual sheet; other offers stay silent |

### Traps

1. **The question holder has its own dialog.** `insertFirstTask()` calls `reminderQuestion.onTaskSaved(...)`, which raises the Inbox question or the permission dialog by itself. In the new path it must be held back until the agreement, and must not ask again in Inbox what was answered here.
2. **Insets.** `CaptureDockOverlay` owns the keyboard insets on screen 1. Do not add `imePadding`.
3. **Modules.** `DeskWidgetPinner` is in `feature:home`, `TodayWidgetPreview` in `composeApp`; onboarding depends on neither. Pass them in as a slot and an interface, do not add a dependency on `feature:home`.
4. **`AppTilePalette` is fixed colour**, the same in both themes. The text on it is white, not `onSurface`.
5. **The cloud's picture is larger than its box.** Do not clip it, or the tick loses its tip.

## 14. Check

- Drawn: 360 × 800, light, RU, font 1.0 for all frames and 1.5 for 02, 08 and 10. Every frame was opened and corrected over four rounds.
- **Not drawn:** dark theme, EN and HI, font 2.0, 320 dp, landscape. They are in the matrix for the implementation.
- Corrected on the way: examples moved into the rail because title, tiles, terms and dock did not fit together with them; the agreement changed from a two-part list to a letter because the list read as a settings form; the morning panel lost the arc that ran under the notification; the object moved up 14 dp so the list version of the agreement does not touch the line under it.
- Variants that were drawn and rejected: AI row as a mosaic with a "note → rows" miniature (its text was too small to read on a phone, and it made the photo look like the main way); agreement as a list with ticks.
- Open, not blocking: on screen 1 three saturated tiles are the loudest thing on the page. If the first task gets started less often, make the tiles neutral before touching their number.

**Screenshot matrix for the implementation:** 320, 360 × 640, 360 × 800, 411 × 914, landscape, 600 dp; light and dark; font 1.0, 1.3, 1.5, 2.0; EN, RU, HI. Data: a task name of 100 characters and of one word without spaces, an emoji, 12-hour clock, evening after 21:30, an AI list with 1 task and with no dates, summary at a non-default time, blocked notifications. <!-- docs-leak-scan: reviewed — test matrix, not metrics -->
