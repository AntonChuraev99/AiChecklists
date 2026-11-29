# Home Desktop & AI widgets — concepts (v2, 2026-11-27)

**Статус:** Planned

v2 after four critiques: product, design, a contrarian strategist, and Codex as an independent model. v1 had 5 concepts;
two were folded into others and two new ones came from the critique.

Branch `worktree-home-widgets-concepts`. Nothing is built yet.

## Inputs

- **Owner idea:** a view switcher top-right on the home screen → a "desktop" like the iOS/Android home screen with
  widgets. A standard widget catalog the user adds. Beautiful onboarding. AI creates visual widgets through chat and
  voice.
- **Interview (2026-11-27):**
  - Goals: all four — D1 return, wow, heavy-user convenience, monetization.
  - The desk **replaces** the canvas experiment (`worktree-main-nav-experiment`); its `core/genui` contract is reused.
  - The level of AI freedom is open.
  - Android + system widgets.
  - Edit by hand, chat **and** voice. The desk changes **live** while the user talks.
  - Standard widgets are free, AI builds spend credits, Free users get a limited number of AI builds.
  - First run: a desk assembled from 1–2 questions.
  - Styles: Warm B / Bento / Material You / Nothing.
- **Owner addition (same day):** any widget the user built with AI can be **exported to the phone's home screen**.
- **Owner on generators:** AI generation should run on Claude (Vertex credits); compare it with Gemini and Codex.
  The asset bake-off is below.

## Evidence that shapes everything (from project memory, readouts 10-20 and 11-23)

- Day-1 return by action is the weakest point of the funnel. <!-- docs-leak-scan: reviewed — qualitative, figures stay in gitignored readouts -->
- New users do not add items of their own: what they have comes from onboarding seeds.
- The "Talk" onboarding mode does not get picked.
- Notification permission is often off, so a push alone does not reach the user.
- The core gap is that **new users have no data of their own**. A beautiful desk over seeded templates repeats the
  starter card that already failed. A desk only helps D1 if it produces (a) the user's own first item and (b) an
  **external** trigger: a system widget on the launcher, or a reminder with notification permission.
- Fewer than 5% of users change settings (Spool, 2011). A desk hidden behind a switcher would be seen by almost no one. <!-- docs-leak-scan: reviewed — public 2011 industry study, not Gisti data -->

## What already exists (do not rebuild)

| Asset | Where | State |
|---|---|---|
| Widget contract `catalog_v1` | canvas branch `core/genui/api` | 20 components (A2UI-style), sources `checklist / inbox / all_checklists / reminders`, on-device `queries`, validator, JSON Schema + contract test, 6 presets |
| Compose renderer for the tree | — | **missing**. Option: Google `androidx.a2ui.compose` (alpha) behind our own `WidgetSpec → Composable` interface |
| Agent ops + undo per turn | canvas branch `CanvasOp`, `UndoTurnUseCase`, CF `canvas_chat_agent` | works for board objects; free-text generator not implemented |
| Glance widget | master `composeApp/androidMain/widget/` | one pinned checklist, tick items, WorkManager refresh |
| Nav variants | `NavVariant` (Classic / V2 / Canvas) | the switch point for a new home view |
| Top-right slot | `InboxScreen.kt` `InboxHeader` actions (credits + Tune + More) | crowded — use an icon segment or a "Home ▾" title switch |

**Gaps shared by every concept:**

- `desk_v1`: placements, size classes, one deterministic packing algorithm used by both hand and voice edits, and an
  op log for undo.
- `checkedAt` on fill items: without it there are no streaks, history or "this week" trends.

## Requirement: any widget → the phone's home screen (owner, 2026-11-27)

- **Pin flow:**
  - "Add to home screen" calls `requestPinAppWidget`, with rendered RemoteViews passed in `EXTRA_APPWIDGET_PREVIEW`.
    Without it, every AI widget would look the same in the system dialog — verify on Pixel and Samsung.
  - Show "On your home screen" only on the success callback.
  - When `isRequestPinAppWidgetSupported()` is false, show an instruction sheet instead.
- **Second entry:** the launcher's own widget picker → a configure activity that lists the desk widgets with previews.
- **One generic receiver** (`GistiAiWidgetReceiver`): `appWidgetId → widgetId` in DataStore. It evaluates the spec's
  queries on device, so the widget stays live with no AI call.
  - When the source widget is deleted: show "Removed from Gisti · Choose another".
  - Re-link in `onRestored`.
- **Projection `catalog_v1` → Glance:**

  | catalog_v1 | Home screen | Phase |
  |---|---|---|
  | Column / Row / Card / Text / Icon / Divider / Badge | native | v1b |
  | List / ItemRow / CheckBox | native list; ticks through the existing `ToggleItemActivity`, optimistic | v1b |
  | ProgressBar | native | v1b |
  | Button(prompt) | "Ask Gisti ↗", opens chat with the prompt | v1b |
  | ProgressRing / BarChart / Timeline | bitmap; labels stay native text; re-render on theme/dynamic-color change; per-update bitmap budget | v2 |
  | Kanban → grouped list · Table → stacked rows | native | v2 |
  | Tabs | first tab + header chip that cycles tabs | v2 |

  Until v2, a widget that needs a v2 projection exports as an "Open in Gisti" tile. The validator emits a
  Glance-compatibility report at build time.
- **Export sheet:** two thumbnails side by side — "In Gisti" and "On home screen" — the second is a real RemoteViews
  render, with size chips. Three labels:
  - nothing, when the widget is identical;
  - one neutral line, when it is simplified;
  - "Tabs switch with a tap", when interaction is reduced.
- **Look:** theme colors come through `GlanceTheme`; radius and font are system ones. "Match wallpaper" on API 31+.
  Nothing keeps its colors but loses the dot font ("Home screen widgets use the system font"). No Bento gradient on
  the launcher. The AI sparkle stays in the header.
- **Sizes:** `SizeMode.Responsive` breakpoints in **dp**, not cells — "4×2" differs on 4- and 5-column launchers.
- **Freshness:**
  - Show absolute times ("9:30"), not countdowns. Passive updates are throttled.
  - Explicit `updateAll` runs on data change.
- **Price:** **export is free**. It is the only D1 trigger that needs no notification permission.
- **Measurement blocker:** a tick on a system widget never reaches Amplitude, because Amplitude does not initialize in
  background processes (`docs/todos/2026-07-29-…`). Log widget ticks server-side, or defer them to the next app
  start. Fix this **before** shipping, or the main lever is unmeasurable.

## The five concepts (v2)

Folded: **Smart Stack** became the ordering rule of the Today tile. **Instrument Panel** became a Premium theme in
concept 5. **Recipes:** gallery presets moved into concept 1 at zero credits; sharing is v2.

### 1. Home Deck — the owner's idea, refined (recommended product)

- **Pitch:** your phone's home screen inside Gisti — a widget deck you arrange by hand or by talking. AI builds
  widgets for you, and any widget can go to your real home screen.
- **Layout:** 4 columns with sizes 2×1 / 2×2 / 4×1 / 4×2. One scrolling page in v1.
  - A custom `Layout` with cell packing; `LazyVerticalGrid` can't do mixed sizes.
  - At font scale ≥ 1.3, a 2×1 becomes 4×1.
  - Every standard widget has a non-empty state ("All clear" + capture), so nothing is ever an empty rectangle.
- **Empty slot hints:** a gap in the grid shows a dashed "Next reminder fits here · tap to add". The desk is never
  empty, and the catalog explains itself without a gallery.
- **Edit mode:**
  - Entered by long-press or "Edit desk" in the menu. Long-press alone conflicts with ticking items inside tiles.
  - The tile lifts, with corner handles and dashed slots. Not the iOS wiggle, which feels foreign on Android.
  - Accessibility actions: Move / Resize / Remove (WCAG 2.5.7). Reduced motion turns the animation off.
- **Standard catalog (free, v1):**
  - **Today**, with the Smart-Stack rule: ordered by time of day, recomputed on open.
  - Next reminder, with an absolute time.
  - Checklist (the current Glance widget, re-skinned).
  - Progress ring.
  - Week ahead.
  - Quick capture: photo / PDF / link / voice, with 48dp targets.
  - Projects.
  - Gallery presets ("Exam prep", "Groceries board", …), 0 credits.
  - No credits tile: credits already live in the header.
- **AI freedom: middle.** The AI composes from `catalog_v1` within validator limits, plus desk ops.
- **Voice (v2, after the voice path is fixed and used):**
  - **Layout ops apply instantly** (move / resize / remove / rebind), with one Undo per utterance. They are free and
    reversible.
  - **Only AI builds are drafts.**
  - **Choreography:**
    1. The desk compacts so all tiles show number + title above the sheet.
    2. A clause is underlined when heard.
    3. ① appears on the phrase and on the tile when the op lands, in one AI color.
    4. A new widget goes outline → title + source chip → skeleton → data, with honest steps ("Reading Gym…").
    5. At most one relayout per 600 ms. Nothing moves under the user's finger.
    6. On release, the desk un-compacts and shows "3 changes · Undo all".
- **"Tell Gisti about this tile"** in edit mode: the command arrives with its target resolved, so there is less
  ambiguity and fewer validator failures.
- **Onboarding** replaces step 2 of the current `ai_welcome`, so it is not longer than today:
  1. Q1 "What do you want to keep on top of?" — compact cards, sticky CTA, voice only on hold.
  2. Q2 "When should I nudge you?" — chips. An explainer comes before the system notification dialog. Declining
     still continues.
  3. Assembly runs **on device** in ≤ 1.5 s, with no credits and no "AI thinking".
  4. Tiles land with one-line reasons. Seeded items are marked **"Example"** and are removable in one tap.
  5. **First own item inside the flow:** "Add one thing you need to do today" (type or say it). It lands in Today
     live. This is the D1 mechanism.
  6. A pin offer for Today appears **after the first tick**, not during onboarding.
- **Export:** any desk widget, including AI-built, goes to the home screen (see the requirement above).
- **Cost:** v1 is M — desk, standard catalog, onboarding, standard export. Then v1b: renderer, AI build, native-subset
  export.

### 2. Say it → it's on your phone (Glance-first, new)

- **Pitch:** no extra screen to learn. The user's real launcher is the desk. A "Widget studio" sheet shows a live
  preview over the user's wallpaper. "Show my gym plan in the mornings and what's due today" → the AI configures a
  widget → "Add to home screen".
- **Why:** the launcher is seen dozens of times a day — the only surface that brings people back without a push. It
  reuses the existing Glance code.
- **Limits:**
  - Glance fidelity (see the projection table).
  - Less "wow inside the app".
  - The owner's in-app desk idea is not delivered by itself.
- **Cost:** S–M. Best as **step 0** — ship the Today pin offer and the studio first, then the in-app desk.

### 3. The answer is the interface (new)

- **Pitch:** personalization grows out of use, not settings. Any chat answer can come back as a live card:
  "Plan my hiking trip Saturday" → countdown + packing list + "Remind me Fri 8 PM" + **Pin**. Pinned cards become
  desk tiles or system widgets.
- **Why:** value comes on the first touch, and the card's date gives a natural reason to open the app tomorrow. It
  uses the existing `chat_agent` + the `catalog_v1` renderer (needed anyway), with no new pricing — the chat turn is
  already charged.
- **Risk:** the chat is used by very few new users, so this works as a channel into concept 1, not a replacement. <!-- docs-leak-scan: reviewed — qualitative, no figure -->
- **Cost:** M.

### 4. Morning Brief — a fixed slot that changes daily

- **Pitch:** the top of the desk is a fixed "Today's brief" slot — one hero tile + two small ones, re-composed each
  morning by **on-device rules** (due, next reminder, carry-over). It is free and offline. The rest of the desk stays
  put, so muscle memory holds. When there is nothing to show, it says "Free day".
- **Delivery:** first through the **pinned Today system widget**, which re-composes too. A "Your day is ready" push
  comes only once notification opt-in grows.
- "Mid-way" and "progress today" need `checkedAt`; "carry over" does not.
- **Style:** the only place Bento's gradient is allowed — on one hero tile.
- **Cost:** S on top of concept 1.

### 5. Scenes — AI restyles the app (new)

- **Pitch:** visual personalization without layout work. "Make it feel like a grid notebook" / "calm beige" /
  "night instrument" → the AI returns **design tokens** within a validator: color, type pairing, density, card shape,
  background. Inbox, desk and system widgets re-theme live while the user talks.
- **Themes:**
  - Warm B (default).
  - Material You "Match wallpaper" (native to Glance).
  - Nothing mono as a Premium theme: dot numerals for metrics only, red is not used for errors.
- **Why:** the cheapest wow; it cannot break layout; it is shareable ("scene link").
- **Cost:** S–M; the design system already has theming.
- **Risk:** global tokens move every screen, so the Roborazzi goldens must be re-recorded.

## Recommendation

**Build order:**

- **Step 0 — validate cheaply (≈1 week, before any desk code):**
  - Add "Put Today on your home screen" to the current flow, after the first tick (existing Glance widget).
  - A fake door "Build a widget with AI — 20 credits" in the `+` sheet.
  - Five interviews with a 15-second video prototype of concepts 1, 2 and 5 (Remotion pipeline exists).
- **v1:**
  - Concept 1 desk + standard catalog + on-device onboarding with first-own-item.
  - Concept 4 brief slot.
  - Standard export.
- **v1b:** the `catalog_v1` renderer → AI build (text/chat) + AI-widget export (native subset) + concept 3 pinned cards.
- **v2:** per-clause voice ops, bitmap/Tabs projections, concept 5 scenes, recipe sharing, brief push, history widgets
  after `checkedAt`.

**Success criteria (no A/B — traffic is too low):**

- Primary: D1 return by action for real new users on the desk build, compared with the 2-week cohort before release. <!-- docs-leak-scan: reviewed — metric definition, no figure -->
  Decide once the cohort is large enough to separate the outcomes; the sample size lives in the local, gitignored
  product notes.
- Leading signals: pinned a system widget · granted notifications · added an own item on D0.
- Guardrails:
  - no new FATAL/ANR in desk code;
  - validator failure under 20% of builds;
  - p95 build cost under $0.005 (server token log);
  - Analyze/chat starts do not drop.
- Instrumentation is needed first: `desk_viewed`, `widget_added(origin)`, `widget_pinned_system`,
  `ai_widget_build(result, model, tokens, credits)`, `desk_op(input)`, plus server-side widget ticks.

## Unit economics (block to paste into `docs/unit-economics.md` once the owner confirms)

Prices:

| Model | Price per 1M tokens (in / out) | Source |
|---|---|---|
| Claude Haiku 5.5 | $0.10 / $0.50 | Anthropic, 2026-11-20 |
| Claude Sonnet 5.5 | $2 / $10 | Anthropic, 2026-11-20 |
| Gemini 3.5 Flash-Lite | $0.30 / $2.50, thinking billed as output | aistudio.google.com/docs/pricing, checked 2026-11-27 (product critique) |

Vertex partner pricing may differ — re-check when routing through Vertex.

**Break-even per credit, Premium worst case:** $1.69 net / (300 credits × 30 days) ≈ $0.000188.

| Model | Minimum credits per build |
|---|---|
| Sonnet | ≥ 144 |
| Gemini 3.5 Flash-Lite | ≥ 30 |
| Haiku | ≥ 8 (≥ 15 with one retry) |

| Action | Credits | Model | Est. cost |
|---|---|---|---|
| Hand arrange, standard widget, gallery preset, onboarding desk, export to home screen | 0 | none / on-device | 0 |
| AI widget build (≈6k in / 1.5k out, thinking off) | 20 | **Claude Haiku 5.5** on Vertex, 1 retry on validator failure | $0.0014–0.0028 |
| AI widget edit / voice-or-chat desk turn | 3 | Haiku 5.5 | ≈$0.0005 |

Rules:

- Charge at generation. Auto-refund on validator failure. One free Discard per session; Keep/Discard never refunds
  otherwise.
- No Sonnet escalation in v1: even ~11% escalations makes the worst case negative.
- Prompt caching is not counted: the TTL is 5 minutes and traffic is too low to hit the cache.
- **The generator is Claude Haiku via Vertex credits.** This matches the owner's "Claude on credits". Gemini Flash-Lite
  is 4× costlier per build here, despite older notes.

## Owner choices (design picker, round 1, 2026-11-27)

- **Concept:** 1 · Home Deck as the v1 base.
- **Default desk style:** warm Redesign B. Other styles stay as themes.
- **Assets:** Claude SVG (vector → `ImageVector`, themeable) for in-app illustrations.

## Graphic language (2026-11-27, owner delegated the pick: "choose the best, mix")

Built from the research on crafted icon systems — SF Symbols, Material Symbols, Phosphor, Things, Linear, Headspace,
Gentler Streak — and three hand-drawn SVG directions.

The pick is a mix:

- **Icons = Ledger.** A quiet 1.75dp outline on a 24dp grid with round caps and joins. Corner radius 2.5. Angles are
  0 / 45 / 90°, plus 30° for the tick family only.
- **The "open loop" signature from Pencil Margin** — a 1.5dp pen-lift gap — appears on **8 brand glyphs only**:
  Inbox, Today, AI, Templates, Reminder, Recurring, Attachment, All-done.
- **Data displays = Ledger:**
  - progress is one ring of arcs (done) and dots (open) — never Apple-style concentric rings;
  - the week is a rail with nodes sized by load;
  - history is a dot grid;
  - due soon is an amber node.
  - Everything is built from tintable vector primitives, so it ports 1:1 to Glance.
- **Illustrations = Pencil Margin.** One gestural fountain-pen line over flat cream/sand paper shapes, with one blue
  accent. Used at ≤ 6 threshold moments only: first run, empty list, all done, out of credits, export to home screen,
  streak milestone.
- **Pebble is rejected** — the heaviest silhouettes and the closest to the generic clay/AI look.

## Owner decisions (2026-11-27, after the picker)

1. **The desk is the default home for new installs.** Existing users keep Inbox and get the desk through the <!-- docs-leak-scan: reviewed — product decision, no figure -->
   top-right switcher.
2. **Free limit = the credit wallet itself.** An AI widget costs 20 credits, so a Free user gets at most 5 builds,
   shared with chat and Analyze. There is no separate counter; ADR 2026-11-26 (credits-only) stands.
3. **No step-0 validation.** Build v1 directly.
4. **Generator = Claude Haiku 5.5 on Vertex** (GCP credits), no Sonnet escalation in v1. The Vertex project still
   has to be set up, and the Google credit has to be confirmed to cover Claude (Billing → Reports, Credits column).

## Visual reference: the Claude mockup (owner: "take from this")

Source: `bakeoff/claude/mockup.html`; a copy lives in `docs/designs/home-desk-2026-11-27/` of the main checkout,
which is gitignored and keeps binaries and HTML out of the public repo.

**Desk screen — adopt:**

- Header: date + greeting ("Good morning, <first name>") with an icon-only `[≡ | ▦]` segment top-right.
- **Today** 4×2:
  - "3 of 7" with a thin progress bar;
  - rows with a trailing time, a priority flag and a project chip ("Errands");
  - done rows struck through.
- **Next reminder** 2×2:
  - in-app countdown chip "in 25 min", large absolute time "10:30" and the repeat rule ("Monthly");
  - one-tap Done.
  - On the Glance export, only the absolute time is shown, because passive updates are throttled.
- **Checklist progress** 2×2: ring "67%" + "6/9 · 3 left" + fill context ("Fill #4 · for Saturday").
- **Quick capture** 2×1 "New checklist from": camera / PDF / link / mic. Targets must be ≥ 48dp (design
  critique).
- **AI widget** 4×2 "Study this week" with an **AI** chip:
  - three progress rings per checklist;
  - a "Due today" list with a "2 due today" badge.
- **Drop:** the "80 credits · 4 AI builds left" tile. Credits already live in the header; the design critique flagged
  the duplication.

**Voice sheet — adopt:**

- A "Changes apply as you speak" caption and a "Live edit" chip. This matches the rule that layout ops apply
  instantly.
- The transcript underlines each clause, and the clause carries a numbered badge ①②③.
- The same number sits on the changed tile: "① New · from your voice", "③ Resized". An AI-built tile gets a soft
  glow outline.
- Numbers carry the meaning. Per-clause tint stays secondary, for accessibility — the design critique asked for one
  AI color.
- A credits chip at the top of the sheet: "20 credits · 60 left". It appears only when an AI build is in the
  utterance.
- An op log under the transcript: "Building widget · Gym · Push/Pull" with a spinner, then ✓ for each op.

**Onboarding — adopt:**

- A top progress bar + "Skip".
- "Gisti · building your home screen".
- "What do you want to keep on top of?" with "Pick up to three…" and a 2-column grid of tactile cards (icon + label
  + check): Study & exams, Work & projects, Home & groceries, Fitness, Travel & packing, Daily routines.
- A **live preview** mini-grid that fills as cards are picked, with a caption listing the widgets ("Today, Next
  reminder, Study this week, Groceries").
- A hint of the next question: "Next: when should I nudge you?".
- Then add the first-own-item step from the concept above.

## Decisions for the owner (asked and answered — kept for the record)

1. **Desk as the default home for new installs** (product critique: behind a switcher ≈ nobody sees it), or behind <!-- docs-leak-scan: reviewed — product decision, no figure -->
   the switcher with Inbox as the default?
2. **Free limit:** a separate cap "N AI widgets ever" re-opens the credits-only ADR 2026-11-26. The alternative is the
   wallet itself — 100 credits = at most 5 builds, shared with chat and Analyze.
3. **Step 0 validation** before writing desk code — yes or no?
4. **Generator = Claude Haiku 5.5 on Vertex** — confirm. The Vertex project still needs setup, plus a check that the
   Google credit covers Claude.

## Generator bake-off (assets) — 2026-11-27

The same three asset prompts (onboarding hero, promo banner, 4-style board) went to:

- Codex — gpt-image, ChatGPT subscription;
- Claude — hand-authored SVG, rendered via Playwright;
- Gemini — `gemini-3-pro-image` through the `gemini-generate` skill, after the owner enabled billing. Three images
  cost $0.44 in total.

| Asset | Codex (raster) | Claude (SVG) | Gemini (raster) |
|---|---|---|---|
| A hero | clean, static, empty top third | tells the "AI snaps tiles in" story — **better** | the best sparkle trail; composition broken (the "3" tile is cut off, a stray empty card) |
| B banner | outline style, reads at distance | closer to product, low contrast — tie | clear story; off-brief: a music player instead of a reminder, an iPhone frame, text in the image |
| C style board | stronger for marketing, perfect dot-matrix | real components and theme backgrounds — better as a build reference | solid four styles; added captions the brief did not ask for |

**Owner verdict (picker, round 1): Claude SVG** for in-app illustrations. Codex is the free path for marketing
raster. Gemini is paid and the least faithful to the brief.

- **Takeaway:** Claude SVG is production-usable: it converts to `ImageVector`, is themeable, and has crisp text. Codex
  raster wins on marketing polish.
- Whole-screen concepts from both models (`bakeoff/*/concepts.md`) converged on the same pick: a warm-B bento deck.
  Both `widget.json` outputs validated against `catalog_v1.schema.json` with 0 errors.
