# Night polish: a lighter, friendlier Gisti

**Статус:** Done

## Task

Overnight autonomous run asked for by the owner on 2026-12-25: study the best apps, rework the current design, keep the core idea
(checklists and everyday tasks with AI), iterate until the usage limit. Added the same evening: store strategy and screenshots,
vertical videos for ads, test copies of Cloud Functions.

Owner's answers:

- Base: the refreshed design, merged into master the same evening (#108).
- Simplify boldly, bottom plate variant A, no function is removed.
- Android only. The web follows after the owner's review.
- Check on the emulator, never on the owner's phone.
- Onboarding is reworked too (said later the same evening). This lifts the 2026-11-17 decision about two steps with a showcase; "no
  paywall in onboarding" stays. Goal: a newcomer writes down a task of their own in under a minute and knows the app will remind them.

Limits: no push, no merge, no store publishing, no ad launch. Up to 5 USD in total for the whole task (owner, 2026-12-25), see Spending. Functions are deployed only as separate copies with test names; the live
ones are not overwritten.

## Order of work

1. [Lighter screens](../designs/lighter-screens-2026-12-25/SPEC.md), all six steps.
2. Research of reference apps and first-session retention, turned into a ranked list.
3. Walk through the app on the emulator as a new user and as a regular one.
4. Improvements from 2 and 3, one commit each.
5. Store strategy, listing draft, screenshots on the new design, vertical videos.
6. Assistant's feature list, test copies of the functions.
7. Review, full test run, report with pictures.

The design branch landed in master (#108, `901b4e0b`); this branch starts from that commit.


## Quality loop (owner, 2026-12-25: several passes on every important part, very high quality, not one pass and on)

Every screen, and later every store picture and video, goes through rounds:

1. **Build.** The author compares each frame with the board and fixes until it matches.
2. **Fresh critic.** Another agent that did not write the code sees only the frames, the board and the user's goal, not the author's
   explanations. It plays two people: someone who opened the app for the first time, and someone who opens it every morning.
3. **Fix.** Every confirmed finding is fixed at its cause, then new frames.
4. **Repeat** from 2, as many times as it takes. There is no planned number of rounds and no screen is ever "closed" (owner,
   2026-12-25: iterate as many times as you want, the goal is a perfect app). The next round goes to the weakest part of the app at that
   moment, so a screen that passed earlier comes back once the others have overtaken it.
5. **Live pass** on the emulator: motion, touch, keyboard, back, real text. What pictures cannot show is judged here, and the findings
   go back to step 3.

The critic scores 1 to 5: what to do is clear in three seconds; one main action; hierarchy; spacing and alignment; words; feel of a tap
and motion; large font and long text; dark theme is not broken. 4 on every line is the floor for a commit, not the finish.

If three rounds in a row repeat the same finding, the idea of the screen is wrong: go back to the design, not to the paddings.

| Part | Round | Scores below the bar | State |
|---|---|---|---|
| Task row, groups | critic 1 | edge cases 3: day away from its time, narrow title at font 1.3 | fixes given to the author |
| Empty Inbox | critic 1 | calm 3, quality 3: another grid than a real task | fixes given to the author |
| Bottom plate | critic 1 | none on a phone; tablet rail 2 for fidelity | rail fixes given to the author |
| Inbox header, hint strip | critic 2 | one main action 3, spacing 3, words 3, large font 3 | nine fixes done, fresh critic after step 4 |
| New task | critic 1 | large font 3 | fixes given |
| Task card | critic 1 | hierarchy 3, words 3, large font 3 | fixes given; the weakest part now |
| Project sheet | critic 1 | words 3, large font 3 | fixes given |
| First minutes, mocks | critic 1, author 4 | second day still looks different from the list: coloured tiles against rows | goes to code; the rest of it is the first question to the owner |

## Log iteracii

- 2026-12-25: branch created, boards rendered, first wave started.
- 2026-12-25, marketing-expert: store strategy, listing draft (two variants), screenshot plan, four video concepts -> done. The files
  live in the untracked `docs/marketing/` of this worktree: copy them to the main checkout before the worktree is removed.
- 2026-12-25, product-expert: research of reference apps and of the first session -> done. The figures live in the untracked
  `docs/reports/night-research-2026-12-25.md` of this worktree. Conclusion: a newcomer puts nothing of their own into the app and has no
  reason to come back, so after the lighter screens the work goes to the first five minutes and to tomorrow. Order: event marks, "when to
  remind" right after a task without a date, morning summary on for new users, input opened after Skip, several pasted lines become several
  tasks, Done and Later on a reminder, repeat chips, "what about tomorrow" when all is done, widget offer, shortcuts, share, tap feedback.
- 2026-12-25, google-play-console-expert, read only: baseline of the store page, subscriptions, tracks, live listing -> done, figures in the
  untracked store strategy. The live description is still the July text; the trial exists. For the owner to look at in the Console: the
  exact rating and the review state of 1.28.0, the API and earlier notes disagree on both.
- 2026-12-25, design-expert as a fresh critic of the screens outside the boards -> done,
  [AUDIT-REST](../designs/lighter-screens-2026-12-25/AUDIT-REST.md). Weakest: repeat in the reminder sheet, chat settings, templates,
  Telegram, subscription status. The live call, voice input and the task draft are the reference and stay as they are.
- 2026-12-25, design-expert: onboarding and the first minutes -> done, three rounds of mocks,
  [SPEC](../designs/first-minutes-2026-12-25/SPEC.md). One screen that is the real input, the time is asked after the task is saved, one
  slot for questions. Taken as the spec says: the first task opens in the list while the widget desk stays the default later; the morning
  summary is offered once, never switched on silently. Both are questions for the owner. My own remark: one word for a task everywhere,
  the field says "New item" in one place and "Add task" in another.
- 2026-12-25, android-platform-expert: actions on the reminder notification, in a separate copy, comes back as a patch -> started.
- 2026-12-25, general-purpose: answers of the assistant on real phrases, on closed test copies of the functions -> started.
- 2026-12-25, compose-expert: common task row and the one-row bottom plate -> done, `277b2410`, three rounds by the author. Open: old
  checks of the previous plate (next commit), the mic is missing from the capture dock until step 4.
- 2026-12-25, compose-expert (new): old checks, then step 3, the Inbox header and one hint strip -> started.
- 2026-12-25, design-expert as a fresh critic: frames of steps 1-2 and the mocks of the first minutes -> started.
- 2026-12-25, the fresh critic -> done: findings on the code and on the first minutes went to the authors. The weakest: the second
  day. The owner's decision that a new install opens the desk stays, so the desk itself must read as a continuation of the first task.
- 2026-12-25, android-platform-expert: Done, In 1 hour, Tomorrow on the reminder, with undo -> done as a patch, 28 new checks, the build
  passes, not run on an emulator. Waits for the shared build to be free.
- 2026-12-25, knowledge-scout: a ticked repeating task never rings again until it is unticked by hand; nobody decided that -> a defect.
- 2026-12-25, core-expert: a repeating task comes back on its next day after a tick, on top of the patch above -> started.
- 2026-12-26, design-expert, round 4 of the first minutes -> done. The desk on the second day starts with the same rows as the list, the
  question has "Another time", a refusal is not argued with, typed text survives Skip and sign-in, limits are counted after the tick.
  Found on the way: a task without a date is not shown on the desk at all, so slice 12 (the desk) ships together with onboarding.
  One word everywhere: task / задача / टास्क.
- 2026-12-26, general-purpose: one vocabulary for the interface in EN, RU and HI -> done as a script with replacements, checked against
  the live files. Applied once the header work is out of `strings.xml`, as two commits: strings, then the tests that quote them. Held for
  the owner: "fill" becoming "copy" and the verbs on subscription buttons, because the paywall uses the same words and is out of scope.
  Also for the owner: a checklist and a project are the same thing to a person. Hindi needs a native reader.
- 2026-12-26, general-purpose: answers of the assistant -> done on closed copies, live functions untouched. Dates now come from the user's
  clock, requests the app can't carry out in one step go to the agent, no more "nothing for today" when it can't see dates. The test
  copies and every throwaway user are deleted. Texts of the new instructions move to the private prompts file before the commit.
  For the owner before a deploy: a reply costs more credits on average, because more of them reach the agent; my advice is not to charge
  for the classifier when it hands over. Deploy `chat_agent`, `classify_chat_intent` and `voice_session` together, and copy
  `prompts_private.py` of this worktree to the main checkout first, or the old prompts go out.
- 2026-12-26, main: the prompt texts of the assistant moved out of the public code, committed. Six test modules called the live functions;
  they are skipped now unless `GISTI_LIVE_TESTS=1` is set. Found the hard way: one of them was started by mistake during the check. It
  reused an old test account, created no user, and no request reached the model.
- 2026-12-26, main, look at the Inbox header frames: calmer, the hint is one thin strip. Back to the author: a shorter button on the strip
  about notifications, one size for the four labels at 320 dp with a large font.
- 2026-12-26, started in separate copies: a repeating task that comes back after a tick; the client side of the assistant (a list that is
  not found goes to the agent, a new task without a list goes to the Inbox, an exact list name wins).
- 2026-12-26, core-expert: a ticked repeating task comes back on its next day -> written, NOT in this branch, waits for the owner.
  Today a tick silences the repeat for good: the tick drops the alarm and nothing sets the next one. The fix is a new rule for the phone,
  the web, the bot, MCP and the server at once, and it needs deploys. Four existing tests state the old rule on purpose
  (`active_onlyWhileItCanStillRing`, `countActiveReminders_countsOnlyWhatCanStillRing`, `observeRemindersInRangeWithDone_addsDoneTasks_...`,
  `putBack_ofARemovedTask_...`), so the rule is the owner's to change. Two effects to decide on: repeats ticked long ago come back and
  ring after the update, and the tick history is erased when a task reopens. Still open in the code: auto-delete in
  `ChecklistDetailViewModel` removes a repeating task. Not run on an emulator.
  The patch lies outside git, `docs/reports/patches/repeat-after-tick.patch` of this worktree, and applies on top of the notification one.
- 2026-12-26, to check in the full run: `DeskWidgetTickTest` passes alone and fails after `DeskWidgetNewDayTest`, probably a time zone that
  leaks from one test to the other. Not checked on the base.
- 2026-12-26, compose-expert: Inbox header, hint strip, empty pages, tablet side bar, notes of critic 1 -> committed, code and old checks
  apart. The credits chip left the header of the Inbox and of the desk, as in the approved mocks, so the way to the paywall from the first
  screen is gone: a question for the owner.
- 2026-12-26, design-expert, fresh critic of that step -> the weakest place is the strip: it does not say which task it is about. Taken:
  the task in the strip, one short Russian line, no strip on an empty page, a link instead of the old block under the first task, the
  circle on the first line of a long name, a fade on the left of the tabs, wide examples on a tablet, the softer question of the mock.
  Not taken: the hour on the right for other days, critic 1 asked for the opposite. The frame of a pressed row equals the plain one, so it
  proves nothing: to be fixed or removed.
- 2026-12-26, android-platform-expert: buttons of the notification -> merged here, the build and the tests of notifications pass. Not run
  on an emulator.
- 2026-12-26, main: the vocabulary applied to six string files, ten missing Hindi strings added; the tests that quote them are next.
- 2026-12-26, main: vocabulary committed. The run of five modules failed only where a check quotes an old word; those checks, the device
  scripts and one web check got the new words. Checks of absence ("the loader is gone") stay green after a rename whatever happens, so
  they were searched for by hand. Open: on the screen of analysis the title and the button now both say "Make a list", so the device
  script may hit the title; look at it on the emulator.
- 2026-12-26, main: the chat says a message costs 0-3 credits, while the classifier and the assistant together take 4. Goes to the owner
  together with the question about the price of a message.
- 2026-12-26, compose-expert: nine notes of critic 2 given. feature-expert: first run by a gallery link given, in its own worktree.
- 2026-12-26, compose-expert: nine notes of critic 2 -> done and committed, code and old checks apart. Still weak: at 320 dp with the
  largest font two tasks are visible, the header and the plate take almost half of the screen.
- 2026-12-26, compose-expert: step 4 given (new task with the microphone, task card, project sheet). First item: the ViewModel counts the
  hidden "I can't remind you" strip as shown, so its event is wrong and the Telegram strip never comes.
- 2026-12-26, main: the first run of the renamed checks died of the 3 GB heap of the Kotlin daemon while three builds were going; not one
  test ran, and the result folder still held the green files of an earlier run. Look at the time of a result file before counting it.
- 2026-12-26, feature-expert: first run by a gallery link -> cause found by reading: the app opens the list without waiting for the splash,
  the splash then replaces the stack. Being written in a second worktree, the first one was removed as unchanged. Question for the owner: a
  link creates a sixth free list, the limit is not checked there.
- 2026-12-26, feature-expert: first run by a gallery link -> done and committed, `561b9cd3`. The splash waits up to 5 s for the list, counts
  onboarding as completed and opens the list over the shell; a link replayed from Recents is ignored. The red test came first. Not run on
  a device: check a cold start by the link, Back, and a second start from Recents (there must be no second list).
- 2026-12-26, main, reading the chat patch: a list nobody has goes to the agent before anything is shown or written, a new task without
  a list goes to the Inbox and the reply names it, an exact name wins.
- 2026-12-26, feature-expert: the chat patch -> committed, `cf9f8299`, all chat tests pass. One old check held the baseline of the closed
  `nav_v2_arm` experiment and now expects the opposite, in its own commit: name it in the report. With two lists or more the app still
  asks "which list" for a new task without one. Left: the Inbox can't be named by its name, `telegram-bot` and `chat_quality_eval.py`
  keep the old rules. The code is shared with the web and goes out there with a merge. On the emulator: "add potatoes to shopping" with a
  list called Groceries; a task without a list with 0, 1 and 2 lists and from an open list; the same with an empty wallet.
- 2026-12-26, feature-expert: slice 12 of the first minutes, the desk on the second day, given in a separate worktree. It goes before
  the new onboarding, because without it the first task without a date disappears from view the next morning.
- 2026-12-26, compose-expert: step 4, new task, task card, project sheet -> committed, `3a6ec372` and `a8b5e047`. Main changed one word:
  the row that deletes completed tasks says "Delete", not "Clear". Open: deleting completed tasks has no undo; dictation closed before
  its words arrive puts them into the next dock, even over another list; system Back on "List view" closes the whole sheet; the same
  grey tick instead of an empty circle in `DebugScreen`. On the emulator: dictation, "Remind" from the Inbox sheet, the keyboard around
  the calendar, `FolderFlowTest`.
- 2026-12-26: a fresh critic of step 4 and the new onboarding (slices 5 and 6, a separate worktree) -> started.
- 2026-12-26, design-expert, fresh critic of step 4 -> the task card is below the bar: the reminder of a repeating task reads as plain
  text, with no way to turn it off or see the next date. Also: the project is gone while the calendar is open, two blue buttons there, no
  microphone on a project's own screen, a chosen date pushes the rest out at 320 dp. Fifteen fixes given to compose-expert, step 5
  (projects, My day, calendar, project screen) follows in the same hands. Not taken: another word for "Fill", it waits for the owner with
  the rest of that vocabulary. New ideas for later: a date without a time, sub-tasks in the task card, the header of the Inbox that
  scrolls away with a large font.
- 2026-12-26, compose-expert, fixes of the step 4 critic -> all fifteen points handled (`c7e2f5d8`, `a3ce0fc5`). Red test first for dictation:
  words said for one list landed in the next one. One finding was wrong: the project screen already had its microphone, only the test
  picture lacked it. Not seen on a device: the message about kept words, "Undo" after "Delete completed".
- 2026-12-26, feature-expert, desk of the second day (slice 12) -> `0a9a0672`, `3a55209d`. Root cause: `deskDayBuckets` put a task without
  a date in no day; the launcher widget shares the rule and is fixed by it. Checked after the merge: 958 home tests green;
  `DeskWidgetNewDayTest` failed once next to other builds (it waits 15 seconds for the launcher) and is green on its own;
  `DeskWidgetResizeTest` has NOT been run, it needs a quiet machine. Weak: with a large font at 320 dp three tasks show as one row under
  an empty sky, next round.
- 2026-12-26, design-expert -> mocks for the weak screens of the audit started (`docs/designs/weak-screens-2026-12-26/`).
- 2026-12-26, design-expert -> spec and 13 boards for nine weak screens, looked at by the main agent and accepted. The recommended answers
  to its questions 1 to 3 (a tap on the text of a fill opens the note, my week starts with today, one "File" row) will be built and
  named in the report, they are easy to turn back. The rest waits for the owner.
- 2026-12-26, core-expert -> started: a repeat on chosen days may ring first on a wrong day (`firstRepeatTriggerAt` does not know the
  rule). By the code only so far, a failing test comes first.
- 2026-12-26, onboarding, first look at the pictures by the main agent -> one question, three ready examples, one field. Sent back: a
  broken line at the edge of the plate, a stray spinner beside "Skip", "Mum" against "Mom" elsewhere. Next, in this order: merge the
  repeat fix and the onboarding, a fresh critic on the onboarding, then the weak screens starting with the reminder.
- 2026-12-26, compose-expert, step 5 (projects, my day, calendar, project) -> `2a8d0a4d`, `6ea794a8`. Looked at by the main agent on
  360 and 320 dp: calmer, nothing is cut. "N more today" counts the rows under it, so the removed check of the old counter is right.
- 2026-12-26, repeat on chosen days -> the bug was real, ten new checks failed before the fix. `f754fcaa`, `75f59593`; the text parser had
  its own copy of the mistake. Repeats saved earlier may ring once more on a wrong day. Next: smart add may set a one-time reminder
  and a repeat for the same minute (by the code, not reproduced).
- 2026-12-26, fresh critic of step 5 and the onboarding -> 12 findings, all accepted. The worst three tell a wrong time: "In an hour"
  counts from the due time, tasks of past days are counted as today's, a weekly example turns into a chip that reads as one day.
  Weakest screen now: my day with overdue tasks.
- 2026-12-26, onboarding merged into the branch by hand, eight conflicts; the store of dictated words moved to `:feature:capture`
  together with the dictation. Five modules, the Inbox and the shell checks are green, the debug APK builds. Not seen on an emulator.
- 2026-12-26, first live look at the new onboarding on an emulator -> an example, its time, Send, the list, a restart and Skip with a text all
  work. Found: the cursor stands before a text that was put in for the person (sent to the author of the critic's fixes), "I can't remind
  you" is the first thing said after the first task (the next slice replaces it), the photo and file link reads as a statement.
- 2026-12-26, compose-expert, reminder sheet (weak screens, row 1) -> every one-time option shows its exact time before the tap, rare
  settings are on a second page. Pictures accepted by the main agent. Patch not merged yet. Fixed on the way: "Every day" in the sheet of
  a task looked chosen, and Save silently did nothing.
- 2026-12-26, smart add "weekdays at 9" in a list -> by the code it arms two alarms for one minute. Goes with slices 3 and 4 (evening at
  19:00, "When should I remind you?"), feature-expert, a failing test first.
- 2026-12-26, mobile-tester, first full live pass on an Android 16 emulator -> onboarding, notification buttons (also after `am kill`),
  weekday repeats, deleting done tasks with undo, the widget desk, rotation and font 2.0 work; no crash seen. Found: a template link opened
  while the app is alive makes duplicates (one list per living Activity, `MainActivity` has the default launch mode); the language chosen
  in the system settings is erased on launch; reminders set in the Inbox may come up to an hour late, because the exact alarm permission is
  asked for only on a project screen. The first two went to android-platform-expert, the third waits for the question slot. The tester
  removed a Gisti build with another signature from the emulator, its local data is gone.
- 2026-12-26, compose-expert, the second critic's twelve points and two finds of the live pass -> merged (`2c2b4458`, `79bf5de4`). Times
  stand in one column, overdue tasks are apart, the caret stands after a text put in for the person. On a wide window the calendar shows
  the chosen day instead of a 30-day ribbon. Left: Projects and Inbox are still 720 dp wide, the plate is 640.
- 2026-12-26, reminder sheet -> merged (`5701a280`), its tests and the ones around it are green, the app builds. Not seen on a device.
- 2026-12-26, started: "Make a list" (feature/analyze) and Overview, Telegram, Claude, morning and evening (composeApp), compose-expert,
  one worktree each.
- 2026-12-26, the owner saw the screenshot report and left the six open questions to me ("decide yourself"). Decided:
  1. A ticked repeating task comes back on its next day (the ready patch goes in). A repeat ticked before 2026-12-26T00:00Z, or
     without a time, stays done, so the update does not wake up everything ever ticked; the date does not move. One rule for the phone, the web, the bot, MCP and the server.
  2. The classifier's credit is returned when the assistant answers or the phrase was not understood, so a chat reply costs 0 to 3, as the
     app says. The answer carries `credits_charged`. Written and tested offline, not deployed.
  3. A new install starts on the list, not on the widget desk: the desk does not show a task due tomorrow, and a newcomer could lose the
     first one. The switch and a stored choice work as before.
  4. The cloud in the bottom plate has to say that it is the chat. Goes with the chat screens, chosen by pictures.
  5. A template link respects the Free list limit through `ChecklistLimitGate`; a list already made from that link still opens.
  6. The credits counter returns to the Inbox header in a compact form: without it the tab has no way to the subscription screen.
  Deploys, push and merge still wait for the owner's word.
- 2026-12-26, compose-expert, Overview, Telegram, Claude, evening -> merged (`3def138b`, `31ab15ba`). Overview fits one phone screen, a
  failed sync offers to try again, the evening screen has one value per task. Morning was left as it is. Not seen on a device. Left: on a
  wide window the titles of Telegram and Claude stand left of their content (`AppScaffold`), `AppLargeHeader` is used by tests only.
- 2026-12-26, build trap: `--max-workers=2` compiled `feature:home` and `composeApp` in one Kotlin daemon and it ran out of heap ("GC
  overhead limit"). One heavy module per call, and read the log for BUILD FAILED: a command that ends with `tail` exits with 0.
- 2026-12-26, "Make a list" -> merged (`054bacf5`, `13f5470d`). Left: the title stands left of the content on a wide window (`AppScaffold`,
  the same on Telegram and Claude), the old `AnalyzeSourcePicker` has no user but its tests.
- 2026-12-26, feature-expert, slices 3 and 4: "When should I remind you?", evening at 19:00, no second alarm from smart add -> merged.
  Tests of six modules green. Left: My day does not ask, leaving the tab before the permission window loses the request, on the web a
  repeat set by hand may keep the old date.
- 2026-12-26, merge trap: slices 3 and 4 removed a string that the new Telegram screen uses; each branch was green alone. After every merge
  build the app before the tests.
- 2026-12-26, the owner asked for a build on the phone: installed over the old one, data kept.
- 2026-12-26, repeats, decision 1 corrected: not "more than 14 days ago" but a fixed date. A sliding limit would silence a live daily task
  again as soon as an old tick came back by sync. Ticks made before 2026-12-26 stay done, any later tick always returns.
- **Dec 26, afternoon.** The owner asked to finish what is started and take nothing new; the hourly run is off. Store screenshots and vertical videos stay as plans.
- **Web build repaired** (`866059fe`): an English string skipped a placeholder number and the projects page used a removed string, so a merge would have failed the web deploy. A full web check is now part of the final run.
- **Chat merged** (`a31503a3`, `6afd558f`): start, answer, settings, credits, list picker, and the word "Chat" under the cloud. Checked: debug build, chat, design system and navigation tests, web types and tests. Not yet checked live. Golden images of `feature/home` that show the plate still need a new shot.
- **Added as must-do:** reminders up to an hour late (the exact-alarm request is shown only on the project screen), tails of "When to remind?", small defects from the live pass.
- **Credits counter is back in the Inbox** (`b9dbd7c9`, `12d79951`): it had left the header with the lighter design, and the balance was visible only after opening the chat. An old test pinned its absence and was changed in its own commit.
- **Repeats merged** (`64738cf7`, `bc3bb5d2`): a ticked repeat comes back on its next day in the app, the bot, MCP and the functions. Known limit: a task ticked by the bot or MCP without a time does not come back until it is unticked. Deploy order: bot and MCP, functions, merge (it publishes the web), app.
- **Links, language and shared text** (`845ceb2f`, `b46f245d`, `12cf56c9`): one link makes one list, the free limit of lists now covers links too, on a cold start Premium is checked once more, with a short wait, before the paywall. New event `gallery_deeplink_reopened`; opened = created + reopened + failed. A list made from a link before this update, or on another device, is not recognised.
- **Reminder tails merged** (`b2d1e34d`, `be7ba4ed`): one exact-time request for the whole app, the honest "up to an hour late", My day asks when to remind, a tab change keeps the answer, the date leaves the title, "Move to" can create a project, done tasks stay under their day, a repeat set on the web replaces the date. The new project form and reminders set through chat do not ask for exact time.
- **Checks of the merged branch:** debug build; home 676 selected tests, onboarding 269, capture 146, checklist 67, paywall data 137, shared 163, app 844 selected, shared for the web, web types and 202 web tests, all green. The full run comes after the review fixes.
- **Memory:** builds of several agents at once stopped each other. A queue script now lets one build of this branch run at a time; a build that waited for memory for hours took two minutes alone.
- **Dec 26, evening: live pass and full review of the diff.** No crash and no lost feature. The confirmed defects were split into five parts, each fixed with a failing test first.
- **Chat fixes merged** (`f82ad8c5`, `683020cd`): a reply never costs more than 3 credits on the normal path, a phrase with two tasks goes to the assistant, the app sends the names of its lists. Needs the new functions deployed before the app; with the old server the chat answers "list not found".
- **Launch fixes merged** (`34c8ffcb`, `e949d044`): a tap on a notification survives a cold start, a rotation and an unfinished first run; the text typed on the first screen waits in the Inbox field; "Create with AI" on the templates screen opens the chat.
- **Task fixes merged** (`7fd69fdf`, `22314470`): a repeat keeps its day when the reminder is switched off and on, a title keeps a date that belongs to it, "Delete completed" counts only what it removes.
- **Test trap:** all `feature/home` tests in one JVM run out of heap in the screenshot classes and more than half of the classes never start. Run them in groups and compare the list of classes with the reports, a green tail proves nothing.
- **Second opinion on the whole branch (Fable).** Close to ready, not ready. Taken now: a promise to remind while notifications are off, "in 1 hour" at 1:59, a wrong claim about what the chat sends to the server, mixed words in the chat. Still to check: a minified build and an update over the published version with data.
- **Limit and fill texts merged** (`8bea65cc`, `2fa70501`), **honest promises merged** (`8fa1c5e9`, `06f25cba`): the task card says that a reminder will not arrive while notifications are off, hours go to the nearest one, the chat settings tell what is sent to the server. **Chat card merged** (`17e2e74a`, `8eacc311`): one rule cuts the date from a title everywhere. All parts of the review are in; not yet seen on a device.
- **Second pass of Fable, on the work itself.** Its main point: the AI became a button at the side. Taken: the AI is visible on the first screen, the example shows dates. Waiting for the owner: AI inside the "Add task" field, a calmer second day, a cleaner screen for a new person.
- **Dec 26, evening: new work from the owner.** Onboarding on the level of the best apps, with an agreement with the person; "Send your plan at 8:00?" in it; "What about tomorrow?" after the last task of the day; a widget for those who refused notifications. The path was planned by Fable, the spec is `docs/designs/onboarding-best-2026-12-26/SPEC.md`.
- **Decisions on the path:** the morning plan counts tasks without a time, or the agreement would be broken on the first morning; the agreement and the plan ship in one release; one tap, no holding and no signature; the example saves nothing; after an AI list the agreement speaks only about tasks with a date; the terms are one quiet line on the first screen; no paywall.
- **Code of the path started** in three parts: first screen with the example, morning plan, "What about tomorrow?" with the plan card. The questions, the agreement and the widget follow the first part.
- **Update from 1.27.0 checked on the emulator** (minified build over real data): tasks, lists, notes, ticks, language and the widget survive, onboarding does not return, no crash. Known and kept: a repeat ticked in 1.27.0 stays ticked, the old version stored no time of the tick.
- **Repeat in the task card.** "Remind me" off in the Inbox erased the repeat (the Inbox rebuilt the sheet state by hand and lost `pausedSeries`); it now takes `ItemSheetState.toUi` like the other hosts. A new repeat starts on the task's own date and time instead of tomorrow 09:00, and the calendar lists nothing before its first day. The "I will remind you" line leaves with the tick.
- **Still open:** a monthly repeat of the 31st becomes the 28th after February, and so does February 29 (as before; the rule needs a field for its day). The repeat of a whole list and the repeat set while creating a task start the old way.
- **Morning plan** counts Inbox tasks without a date, replaces the nudge of the same day, stays silent when the day's only task rings within two hours. Its sample for the onboarding is written by the same function.
- **"What about tomorrow?"** on the card of a finished day, once a day. **"Send your plan at 08:00?"** as a card on Home, once per install, when tomorrow has two tasks.
- After an AI list without a single date the onboarding asks neither about the plan nor for a deal: the plan would have nothing to say about that list.
- The grouped run of `feature/home` tests had missed 38 test files; the groups now cover them.
- **First screen merged** (`5d388251`, `26794e8e`): three tiles beside the task field, the example reads a note into eight tasks and saves nothing, dates named inside an AI list become reminders within the free limit. The old checks of the sample list went away with the list itself. `flow_version` is 3.
- **Checked on the merged branch:** onboarding, analyze, splash, the desk, `composeApp`, `:shared` for the web, the web app, functions (live ones skipped), bot and MCP, all green. Being checked on the emulator now. The three questions, the agreement and the widget are in work.
- **Found while reading the example:** it promises three dates in every language, but the real reading knew neither "January 15" nor any Hindi. Goes into the next part: either the reading learns them or the example stops promising.
- **Dec 27: the path is in** (`703be5e2`, `7b8d7cc4`): "When should I remind you?", "Send your plan at 8:00?", the deal in the person's own words, one Android dialog, the widget after a refusal. Why: `docs/decisions/2026-12-26-onboarding-first-task.md`.
- **One splash instead of two** (`b8d5fcdf`): the system splash of Android 12+ shows the same cloud at the same place. Seen on Android 16 only. The first start after the update is light even when the app's theme is dark.
- **Defects of the live pass fixed** (`5d9400ce`): the plan about tasks without a date opens the Inbox; a typed date outranks the suggested day of the Calendar; the day of one task no longer takes the hour of another; task rows speak to a screen reader; the credits counter keeps its inset.
- **One name:** "Plan for the day" in Overview, in the question and in the deal. The question keeps the owner's words, "Send your plan at 8:00?".
- **Second review** (two independent readers, the whole diff since the first one): six findings, all fixed. Not read again: `themes.xml`, `OnboardingOverlays.kt`, two files of sample data.
- **Fixed after it** (`04f821ee`, `0c7bbd1c`, `4c0e3dfd`): "Tomorrow, call mum at 19:00" keeps its hour; a task with a time asks for the notification permission on Home when the plan question was skipped or the process died; the first task loses the date words from its name; the plan notification and the Today widget open "My day" of the real day after a night in the background.
- **Checked live again on Android 16:** all of these hold, no crash. Three more found and fixed after that pass: "My day" was empty while the notification spoke of tasks left from yesterday; a daily task showed as overdue before its first day; "January 1 at 10:00" was set for today.
- **Left as it is:** BACK on the Inbox does nothing (a decision of the summer, the owner is asked); a task on the Today widget opens its list; a light splash when only the app's theme is dark.
- **Closed on December 27** (`d55b5318`): the last three defects are fixed and seen live, on the debug and on the minified build, Android 16, no crash and no ANR. Every module's tests are green on the final code, the web's too. Nothing is pushed, merged or deployed: the owner decides.
- **Owner's comments on the live screens** (December 27, nine of them; the rule behind them: remove what is not needed first, then set apart what stays). Done: every group of tasks lies on its own white card, done ones too; tasks without a date in "My day" lost the "Inbox" caption and got a round plus instead of a worded button; the project menu lost its hint line. Seen on snapshots at 360 dp, font scale 1.0 and 1.3; not on a device. The full `feature:home` test run needs a 4 GB test heap, with the default one it ends in `OutOfMemoryError`.
- **Start of the chat, same comments:** the mascot stands above the heading at any font scale (it was hidden from 1.3 up, the owner's own setting), the asks are one white card with the first one in blue, the blue slab and all arrows are gone. Which ask leads is unchanged and is a question for the owner.
- **Same comments, third part:** no credits chip on the Inbox list (the owner's choice: only there; widgets, Calendar, Projects, Overview and the chat keep it); the task card reads like a row of the list, check first and the note under the name; every extra row of the reminder sheets has a glyph and at most one short line; the actions of the "Projects" header stay at the right edge in large letters. `HomeHeaderTest` pinned the chip on the list, its expectation follows the owner's decision. While the name is edited the check is shown but off: a tick closes the card and would drop the typed text.
- **My day shows every overdue task:** it used the three-day list of the morning notification, so an older open task was missing and the page could say "You finished everything" over it. The notification, the morning card and the evening wrap-up keep three days, so their number can be smaller than the page's. A long overdue card shows three rows and a line that opens the rest.
- **New task, the owner's comment 5.1:** the strip had eleven equal white chips. Now the project is a mark at the start of the field, "when" is one pill, the star and the Gisti cloud are circles at the far end; the four sources are in the sheet the cloud opens over an empty field. The price: nothing on the screen says a photo or a file is behind the cloud. The fallback is variant B of the design spec, a second line with words, 48 dp taller. `InboxAiSourceRowTest` looked for the sources in the dock and now looks in the sheet.
- **Six defects from the emulator pass, each with a failing test first:** "today" with no hour jumped to tomorrow 09:00; the full-screen switch was lost without Save; its Android 14 permission was asked on the list screen only (`FullScreenAsk` is now one for the app); a cancelled chat plan sent one more request and could end in an error; the new project form kept the last name; a date of another year had no year. Three tests pinned the old behaviour and were changed in a commit of their own: `ProjectReminderFormsTest`, `ChatSessionControllerTest`, `ChatViewModelTest`.
- **Review of the diff, two defects fixed** (`7ab746b7`, `5653cb97`): the balance after a cancelled chat plan was not stored, and the full-screen ask came up under the reminder sheet.
- **Live pass on the emulator, Android 16, Russian, 360 dp, font scale 1.3.** Five of the six fixes above hold; the cancelled chat plan is covered by tests only, it needs a paid request. Fixed after it (`15c4bf98`): the Gisti cloud sent the typed text to the chat at once, now it always opens its sheet and only the row "Ask Gisti about this text" sends; the full-screen ask had no heading on a phone; the label over the onboarding tiles lost its last word; time and project had no dot between them. `InboxCaptureGistiTest.withText_theCloudAsksAtOnce` pinned the old way and left in a commit of its own (`f290c22f`), three new tests took its place.
- **The onboarding label is "Or hand it to me"** (the owner agreed): one line at 1.3 in all three languages, and the promise under the question is back over the keyboard on the owner's 360x808 phone. In English at 1.3 the question itself takes two lines, and the promise still gives way there.
- **The project screen has the Inbox line too** (the owner agreed): the "when" pill, the star and the cloud instead of eight chips. "In 1 hour" and Repeat are in the reminder sheet the calendar opens, the paperclip is at the start of the field. A date and a repeat replace each other in this dock, the classic layout keeps both. Repeat opened from the Once tab asks the free limit. A chosen answer has no calendar glyph on any screen with this line: "Every day, 09:00" pushed the cloud off a 360 dp screen. At 320 dp with 1.3, or at 1.5 with a repeat, the line still scrolls.
- **Second live pass, the same emulator:** the project dock works by hand (repeat and "In 1 hour" through the calendar, date and repeat replacing each other, the cloud's sheet, the paperclip, the keyboard coming back), the text survives cloud, Photo and back on the Inbox, no crash and no paid request. Seen and left: in the chat with the keyboard up the card of asks is cut by the input; "Repeat every week" on a new project's card looks disabled. Both are settled on December 30, below.
- **Dec 30, the tails of the second live pass**, on the owner's word to finish the branch:
  - "This evening" typed after 19:00 went to tomorrow without a word; it now stays today, an hour ahead (`6a6fcd2d`). A stated hour that has passed still means tomorrow.
  - The widget desk, the calendar's day header and the "I will remind you" snackbar show the year of a date in another year (`b0649890`).
  - "Repeat every week" was never disabled: the outlined button's label is grey by default in Material 3. It is blue now (`a4c666f5`). The same grey label is left on the other secondary buttons, a question for the owner.
  - The card of asks in the chat is not cut, it scrolls to its last row over the keyboard; a test pins it (`afa65ad9`).
  - The pictures of the example (`onboarding_56` to `59`, `62`) never depended on the day of the run, as this log used to say: their date is fixed, and they were behind since dates got a year. Taking them again showed a real defect, a word cut in two at font scale 1.5; the date now goes under the title (`74667194`).
- **Dec 30, review of what was not reviewed yet** (the project's Inbox line and the fixes above). Fixed: "every day at 9" typed in a project with a date picked by hand rang twice while only the date was shown; the day headers of the Calendar had no year; "evening" stayed in the title when it stood before "today". Left on purpose: over an empty field the project's cloud opens the chat at once, there are no sources to offer there.
- **Known and written down:** a repeat typed in a project skips the Free limit ([backlog](../backlog/2026-12-30-typed-repeat-skips-free-limit.md)); Hindi date words are not parsed ([backlog](../backlog/2026-12-30-hindi-date-words-not-parsed.md)); a monthly repeat of the 31st becomes the 28th ([backlog](../backlog/2026-12-30-monthly-repeat-loses-the-31st.md)).
- **Dec 30, the server part is live**, on the owner's word and before the merge: the bot, MCP and seven functions. Compatibility with the store version was checked against its release commit. The checks after the deploy passed; the new revision of `on_checklist_written_tg` was not seen firing yet.
- **Dec 30, the lag** the owner saw on the Inbox (a change of tabs, a tick). What was behind it:
  - A tick waited for the database, and one write sent every list through every screen again, once more after the upload. Now the tick shows at once and an equal list is not sent again (`838d10c4`, `afcd1f84`); the same on the desk, My day, the Calendar and the project screen.
  - The lists were parsed on the main thread by every reader; now off it (`838d10c4`).
  - The page of a tab was built inside the slide the tap starts; now the neighbours are built beforehand, when the screen is quiet (`558f56ef`).
- **Lost edits found on the way, fixed:** two quick ticks overwrote each other (`afcd1f84`); an edit made while a list was uploading was marked as sent and never went out (`939f0b80`); a note, a name or a date saved in the same moment as a tick erased it. Ticks, the task sheet and the project screen now write one after another (`FillWrites`), and [the rest of the writes](../backlog/2026-12-30-some-writes-of-a-list-skip-the-shared-queue.md) are still to join them.
- **Dec 30, review of the lag fixes.** Fixed: deleting an attached file held that queue until the cloud answered, so without a network ticks were shown and not saved; a deletion cut short by leaving the screen stayed in the template, and the task came back with the next save of the edit screen.
- **Dec 30, the release build on a phone.** All sections, the chat, the desk, a project and a launcher widget (add, tick, open the app) work, no crashes. Frames were smooth on most screens, but there is no measurement from before the changes to compare with. The baseline profile is still the one of November 4.
- **Found there and fixed** (`733e1de0`): an unticked task stayed struck through until its screen was left. `textDecoration = null` means "not set", so the reused text paint kept the line; every such row now passes `TextDecoration.None`.
- **Written down, not fixed:** a list whose deletion failed in the cloud comes back ([backlog](../backlog/2026-12-30-failed-cloud-delete-brings-list-back.md)); a tick on a widget waits for the next edit to sync ([backlog](../backlog/2026-12-30-widget-tick-waits-for-the-next-edit-to-sync.md)).
- **Released on 2026-12-30:** merged as #109, the fix above as #110; 1.29.0 (98) went to Google Play as a staged rollout, 1.28.0 stays for the rest. Still open: watch Crashlytics, raise the rollout with the owner's yes.

## Machine

- The memory is shared with other work of the owner. One build at a time in this branch; the emulator runs only when no build does.
- Before a build or the emulator: a snapshot of memory. Only our own processes and daemons without a single client are stopped, never
  those of other projects.

## Spending

Cap: 5 USD for the whole task. Subscriptions come first; an estimate goes into the table before the call, the real sum after it.
Stop at 4 USD and leave the rest unspent, because cloud bills arrive late.

| When | What for | Estimate, USD | Spent, USD |
|---|---|---|---|
| 12-25 23:28 | Quality check of the assistant: closed `night_*` copies, Gemini calls | up to 1.00 | at most 0.74 by tokens; builds not checked, expected inside the free tier |
