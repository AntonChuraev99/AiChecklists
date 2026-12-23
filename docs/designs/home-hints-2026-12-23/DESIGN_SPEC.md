# DESIGN_SPEC: hints when the app opens

**Date:** 2026-12-23
**Status:** the format is chosen (owner, 2026-12-23): H1, the row above the bottom plate.
**Related:** `home-header-2026-12-23/DESIGN_SPEC.md` (the switch), `ai-widget-2026-12-23/DESIGN_SPEC.md` (own widget), the Telegram banner rules in `TelegramPromoRules.kt`, the one-per-install widget offer in `WidgetOfferGate`.

- Platform: Android (Compose Multiplatform). Not on the web.
- Method: native.
- Screen: the Home tab, both views (List and Widgets).
- Surface mode: Operate. A hint is a guest here; the user came with a task.

---

## 1. What it is for

Point the user at four things, one at a time:

| Id | Leads to | The button does |
|---|---|---|
| `switch` | changing the view | switches the view right away, with the header's animation |
| `add` | adding a tile | opens "Add a widget" |
| `phone` | a widget on the phone's home screen | opens the existing export of Today |
| `ai` | describing an own widget | opens the describe sheet |

The `ai` hint is **not built in the first version**: the row "Create your own widget" above Ask Gisti is always there in the Widgets view and says the same (`ai-widget-2026-12-23/DESIGN_SPEC.md` §2). The hint would stand right on top of it.

A hint **does the thing**, it does not explain where the button is. Whoever taps it has already learnt.

## 2. Three formats

| Id | What | For | Against |
|---|---|---|---|
| **H1, chosen** | A row above the bottom plate: small picture, one line, one text button, a close icon. For `switch` the switch itself opens slightly and closes once | The place already belongs to short messages (the snackbar, the pin offer). Nothing moves, the header and the first tasks stay free, the same in both views | The eye gets to the switch only by its motion |
| H2 | A dark bubble with a tail at the control | Exact address | Covers tasks. Someone with a task has to close it first. Needs re-aiming on scroll, rotation and font change |
| H3 | A cream tile at the top | Calm, in the style of the desk | Pushes everything down: the usual place of tasks moves, a tap may land on the wrong thing |

Not offered: a tour of several screens and a start dialog. Both stand between the user and the task.

## 3. When a hint may appear

All of these must be true:

1. The app was opened from its icon or from recents after 30 minutes or more away. Not from a notification, a phone widget, a share or a link.
2. Home is on screen, its data has loaded, no error.
3. 1200 ms passed after that **without a touch**. Any touch or scroll before: no hint in this session.
4. Nothing is overdue, and nothing is due within the next hour.
5. No hint and no other offer was shown today (§5).
6. No sheet, dialog, keyboard, snackbar, edit mode, voice call, widget build or draft is on screen.

A hint that is on screen:
- goes away with × , with its button, or when the user leaves Home;
- goes away by itself when the user opens the Ask Gisti field or starts any sheet;
- does **not** go away on scroll and has no timer: a row that vanishes while being read is worse than one that waits;
- does not come back in the same session.

## 4. Who sees what

"New" means installed with the Widgets view already in the app. Everybody else is "long-time". The group is fixed once and does not change.

| Order | New | Long-time |
|---|---|---|
| 1 | `add` | `switch` |
| 2 | `phone` | `phone` |
| 3 | `ai` | `ai` |
| 4 | `switch` | `add` |

- **New:** starts on Widgets, right after the onboarding. The first day has no hints: the onboarding has just led them by the hand. The first hint is on the second day of use at the earliest. Their own list on the desk is the first real step; the plain list comes last, because they already have a view that works.
- **Long-time:** starts on List and may not know that Widgets exist, so `switch` is first. It is shown in the List view only. `add`, `phone` and `ai` are shown in the Widgets view only, so nobody hears about tiles before seeing them.

A hint is skipped, without being counted, when it makes no sense now:

| Id | Skipped when |
|---|---|
| `switch` | the user is not in the view it speaks about |
| `add` | the desk has no free list to offer |
| `phone` | the launcher cannot take a widget, or a Gisti widget is already on it |
| `ai` | the known balance is below the price of a build, no connection, or own widgets are not available (`aiWidgetAvailable`) |

## 5. When it stops

- **Did it without us:** switched, added, exported or built. That hint is never shown.
- **×:** that hint is gone for good.
- **Two × in a row:** all hints are gone for good. The user has told us.
- **Shown on two different days without × or a tap:** gone for good. A "show" counts from 3 seconds on screen.
- So the worst case is eight appearances in a lifetime, and in practice up to four.
- There is no "show hints again" setting. The same four things stay reachable by their own controls.

### Living with the others

One offer per day on Home, across all of them. Order when several are ready:

1. notification permission banner
2. the reminder opt-in after the first checklist
3. rating window (Play review, CSAT)
4. the desk's pin offer after the first tick, the widget promo sheet
5. Telegram banner
6. hints

- Hints always give way. A visible Telegram banner means no hint: two cards on one screen is a noticeboard.
- `phone` **is** the one widget offer of this install: it goes through `WidgetOfferGate.tryClaim()`. If the pin offer or the promo sheet has been shown already, the hint is retired. If the hint claims it, those two will not appear.
- The credits banner in the chat is not on Home and is not affected.

## 6. Structure (H1)

```
Reserved bottom slot (the place of DeskSnackbarHost and DeskPinOffer)
└ Row   min 64dp, card, 16dp corners, hairline; 16dp from the sides, 12dp above the plate
  ├ picture 48dp
  ├ column, weight 1
  │  ├ text, up to 2 lines (3 from font scale 1.5)
  │  └ text button, start-aligned with the text
  └ close, 48dp
```

- Order in the slot: snackbar, then pin offer, then hint. When a snackbar comes, the hint waits and returns after it.
- The row stands 12dp above the plate's **measured** height: in the Widgets view the plate is taller, it holds the entry of the AI widget.
- The page's bottom padding grows by the row's height, as it does for the snackbar, so the last tile or task can always be scrolled above it.
- List view: the same component in the same place above the plate. The List has no such slot for a card today, only for the snackbar.

## 7. Components

| Element | Component | Tokens | States |
|---|---|---|---|
| Row | new `HomeHint`, grown from `DeskPinOffer`; the pin offer then uses it too | `AppSurface.card()`, `outlineVariant` 1dp, `shapes.medium` | shown, leaving |
| Text | `Text` | `bodyMedium`, weight Medium, `onSurface` | |
| Action | `AppButtonText` | `primary` | |
| Close | `IconButton`, `Icons.Outlined.Close` | `onSurfaceVariant` | |
| Picture | new `HomeHintArt`, four drawings on `Canvas` | grounds of `AppTilePalette`, `onSurfaceVariant` for list lines | static |
| Switch nod | `HomeViewMotion`, a new one-shot | | plays once per show |

Pictures: `switch`, four grey lines next to three coloured tiles · `add`, three tiles and a dashed fourth with a plus · `phone`, a phone with one big tile · `ai`, the loose paper shapes of the "Your own widget" entry.

## 8. Tokens

Colour roles, `AppTilePalette`, `AppDimens`, `AppMotion` as named above. Nothing new. No blue frame, no "New" badge, no dot on controls.

## 9. States

| State | What happens |
|---|---|
| Loading, error, empty desk | no hint. The empty desk already has its own words and button |
| Shown | §6 |
| Action | the row leaves, the action starts at once |
| × | the row leaves, no message about it |
| Action failed (the launcher refuses) | the existing export messages; the hint counts as done |
| Rotation, font or language change | the row stays, the nod does not replay |

## 10. Copy

Up to 45 characters, one thought, no "Did you know", no "Tip".

| Id | EN | RU | HI |
|---|---|---|---|
| `switch`, from List | The same day as tiles | Тот же день плитками, с картинками | वही दिन, टाइलों में |
| button | Show me | Показать | दिखाएं |
| `switch`, from Widgets | There's a plain list too, use the switch above | Есть и простой список, переключатель сверху | सादी सूची भी है, ऊपर का स्विच देखें |
| button | Show me | Показать | दिखाएं |
| `add` | Any of your lists can be a tile | Любой ваш список может стать плиткой | आपकी कोई भी सूची टाइल बन सकती है |
| button | Choose | Выбрать | चुनें |
| `phone` | See Today without opening the app | «Сегодня» видно и без приложения | ऐप खोले बिना «आज» देखें |
| button | Add to home screen | Вынести на экран | होम स्क्रीन पर जोड़ें |
| `ai` | Describe a widget, Gisti builds it | Опишите виджет словами, Gisti соберёт | विजेट बताएं, Gisti बनाएगा |
| button | Try it | Попробовать | आज़माएं |
| close | Hide this hint | Скрыть подсказку | यह सुझाव छिपाएं |

HI needs a native check.

## 11. Flow, with Back

The row is not a destination: Back ignores it and leaves the app as usual. After the button, Back does what the opened thing does: closes the gallery, the describe sheet or the system dialog and returns to Home without the hint. After `switch`, Back works as if the user had pressed the switch.

## 12. Motion

- In: fade + 12dp rise, `effectsDefault` and `spatialDefault`. Out: fade, `effectsFast`. Nothing else on the page moves.
- **The switch nods once,** 300 ms after the row has settled: the dark thumb goes 24 % of the way to the other view and returns, 900 ms, one sine. The list lines begin to turn into tiles and fold back. The page does not move with it. A touch on the switch cancels the nod and wins.
- 24 % is a measured choice: at 42 % the word on the switch disappears and the control reads as broken.
- Reduced motion: the row fades in 120 ms, no nod.
- No haptics, no sound.

## 13. Accessibility

- The row is announced once, politely, when it appears; focus is **not** moved to it.
- Order: text, action, close. The picture is not read.
- Close has its own name ("Hide this hint"); targets are 48dp.
- With TalkBack or Switch Access on, rule 3 of §3 (no touch) cannot be measured by touches: any focus move counts as a touch.
- Contrast: text `onSurface` on card, action `primary` on card, both above 4.5:1.

## 14. Adaptive

- 360dp at font scale 1.5: text takes 3 lines, the row is about 145dp high, the header and the first tile stay fully visible (`hint-narrow.png`).
- Window height under 480dp (landscape): no hint.
- Medium and expanded: the row is capped by the desk's content width and centred; in the List view by the list's width.

## 15. Checked

Prototype: the section "Hints" of the page made for the own-widget task (session scratchpad, `ai-widget/index.html`); frames `hint-H1`, `hint-H2`, `hint-H3`, `hint-narrow`, `hint-en`, `nod`.

Seen and fixed: "behind this button" had no meaning in a row that points at nothing (now "the switch above"); the phone picture read as a calculator; the nod at 42 % hid the word on the switch. No clipped text, no control outside the frame, in RU 1.3, EN 1.0 and RU 1.5 at 360.

**Not checked:** a device, Compose, TalkBack, dark, Hindi, font scale 2.0; the rules of §3–5 are written, not simulated.

### Critique
- Nielsen heuristics: 34 of 40. Weakest: the row does not show where the control lives for `add` and `phone`; the button makes up for it.
- Left, P2: H1 covers the lower part of the second row of tiles until it is closed or the page is scrolled.
- Left, P3: a user who always comes with something overdue never sees hints. This is intended.
- Anti-slop count: accents 1, emoji 0, gradients 0, badges 0.

## 16. Screenshot matrix

412 × 915, 360 × 780, landscape 780 × 360 (no hint) · font 1.0, 1.3, 1.5, 2.0 · light and dark · RU, EN, HI · both views · hint + snackbar arriving · Medium width.

The rules are pure logic and need unit tests: one per condition of §3, the two orders of §4, every stop of §5, the shared day limit, and `WidgetOfferGate` in both directions.

## 17. Handoff

- **`@feature-expert`:** a pure `decideHomeHint(input)` in the shape of `decideTelegramPromo`; storage of the group, shown days, closed and done ids (`HintsRepository` holds this kind of flag today); the shared "one offer today" mark; the launch source; analytics.
- **`@compose-expert`:** `HomeHint`, `HomeHintArt`, the slot in both views, the nod in `HomeViewMotion`.
- Traps:
  1. count a show when the row has been visible 3 seconds with the screen resumed, not when the state says "show";
  2. the widget promo sheet is evaluated at app open in `App.kt`, before Home has settled: the day limit must be checked there too, otherwise the sheet covers a hint;
  3. mark `done` from the action itself (the real switch, the real pin result), not from the hint's button.
