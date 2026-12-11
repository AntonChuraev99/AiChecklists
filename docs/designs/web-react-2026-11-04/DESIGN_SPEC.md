# DESIGN_SPEC — Gisti web, React + SSR redesign (round 1, for owner comments)

- **Platform:** Web — React + Tailwind 4; public zone server-rendered (Node SSR), app zone SPA.
- **Method:** claude-design canvas, 10 artboards (`Main`, `Gallery`, `Template`, `TemplateMobile`, `Pricing`, `AppInbox`, `AppProject`, `AppChat`, `AppCreate`, `AppMobile`) + `gisti-tokens.css`.
- **Design system:** Gisti (`g-*` classes from the DS `components/bundle.css`), colour values from `core/designsystem/.../theme/Color.kt`.
- **Scope:** layout, components, tokens, states, keyboard and a11y, SEO page anatomy. Data layer (shared KMP library) is out of scope.

> **Scope change (owner, 2026-11-04):** the public pages (landing, gallery, category, template, `/hi/`)
> already exist, are designed and live — they are NOT redesigned. Sections 1 "Public", 3.1, 6.1–6.5 and 9,
> items (2)–(4) of the §12 handoff order, and every SSR mention (title, Platform line, §0 principle 2) are kept only
> as a record of round 1: the app is a client-rendered SPA with no SSR. The canvas now holds the app
> boards only. `Pricing` (6.6) stays as the in-app Upgrade screen. The implementation order is the
> Phase 3 plan in `docs/active/web-react-migration-2026-11-04.md`.

## 0. Principles

1. **Built for the web, not ported from the phone.** Wide screens get a left sidebar, side panels, hover and focus states, keyboard shortcuts, real links and URL-addressable views. Mobile web (< 640) keeps the app patterns that genuinely fit (bottom plate with Ask pill + tabs).
2. **Two zones, one identity.** The public zone (indexable, SSR) and the app zone (SPA) share tokens, logo, type and components. Only the public zone may get a display face (D2).
3. **No feature is lost.** Every v2 surface (Inbox sections with counts, Calendar, Projects, fills, folders, completed section, item details, chat with in-bubble actions, Create with AI with 6 sources, paywall, sharing, MCP, Google sign-in) has a web home below. Overview (mobile tab) becomes the sidebar itself on wide screens.
4. **Content first, chrome quiet.** Depth comes from tone, not shadow. One brand blue. One AI-gradient element per view.

### 0.1 Palette source: code over the DS artifact

The DS artifact (`tokens.json`, synced 2026-10-16) still carries the pre-B cream palette (page `#FBFAF8`, white cards). The shipped app (`Color.kt`, redesign B) is warm sand: page `#F4EFE7`, card `#FFFDF9`, hairline `#E6DED1`, ink `#24211C`; dark page `#161412`, card `#221F1B`. `gisti-tokens.css` follows **Color.kt**, so Android and web look like one product. Token *names* follow the DS. The DS artifact needs a re-sync (separate task). Owner check: **D1**.

## 1. IA and URL map

### Public (apex `gisti-ai.com`, SSR, indexable; Hindi mirror under `/hi/…`)

| URL | Page | Notes |
|---|---|---|
| `/` · `/hi/` | Landing | H1 = slogan + "AI checklist app" in the eyebrow/title tag |
| `/checklists/` | Gallery hub | 15 categories, featured, search |
| `/checklists/{category}/` | Category | 3–9 templates each, intro, FAQ |
| `/checklists/{category}/{slug}/` | Template page | Keep the **trailing slash**, as in today's canonicals. Redirect the slash-less form with a 301 (never 307) |
| `/pricing/` · `/hi/pricing/` | Pricing | New page (today: `/#pricing`). Same component as the in-app upgrade dialog |
| `/mcp/` | Use in Claude | Exists; restyle only |
| `?q=` on `/checklists/` | Search results | `noindex,follow`. Filters the 81 templates server-side, so it works without JS |

Legal stays on `gisti-app.web.app/privacy-policy` and `/terms` (do not create `/privacy`).

### App (`app.gisti-ai.com`, SPA, `noindex`)

| Route | View | Right slot / overlay |
|---|---|---|
| `/inbox` | Inbox (Overdue / Today / Upcoming / Anytime, counts) | — |
| `/today` | Today across all lists | — |
| `/calendar?view=week\|month&date=YYYY-MM-DD` | Calendar (tasks with `reminderAt`) | — |
| `/projects` | All projects grid | — |
| `/p/{listId}` · `/p/{listId}/fill/{fillId}` | Project detail (template vs fill) | — |
| `…/t/{taskId}` (suffix on any list view) | Same view | Item details panel open |
| `/templates` · `/templates/{slug}` | In-app templates, preview | `?use=1` creates the list right away |
| `/chat` · `/chat/{threadId}` | Full-screen chat (compact); on ≥ 1024 it redirects to the last view with the chat panel open | Chat panel |
| `/create?source=photo\|pdf\|file\|link\|text\|voice` | Create with AI dialog over the current view | Modal dialog |
| `/upgrade` (`?upgrade=<source>`) | Upgrade dialog: plan comparison + two ways to pay outside the browser (Google Play, Telegram Stars), §6.6 | Modal dialog; full screen on compact |
| `/settings` · `/settings/account` · `/settings/mcp` · `/settings/notifications` | Settings | — |
| `/updates` | Updates feed | — |
| `/signin` | Google sign-in | — |

Compatibility: the gallery deep link `/?g=create&template={slug}&utm_*` keeps working and redirects to `/templates/{slug}?use=1` without losing the `utm_*` params.

## 2. Breakpoints and grid

| Name | Width | Public | App |
|---|---|---|---|
| compact | < 640 | 1 column, gutter 16, burger menu | Top bar + bottom plate (Ask pill + 4 tabs), details and chat as full-height sheets |
| medium | 640–1023 | 8 columns, gutter 24, burger menu | Rail 72 + main. Right slot = overlay drawer 400 with scrim |
| expanded | 1024–1439 | 12 columns, container 1200, gutter 24, side margins 32 | Sidebar 248 + main + docked right slot 400 (no scrim) | <!-- docs-leak-scan: reviewed — layout px, not a metric -->
| wide | ≥ 1440 | as expanded, container stays 1200 | Right slot 440. Main content stays capped at 760 |

- Grid: `grid-template-columns: repeat(12, minmax(0,1fr))`, column gap 24 (`space-xl`), row gap 16–24.
- Text measure: body copy ≤ 68ch. A wide screen widens the layout, never the line length.
- Inside the app, main content is capped at 760 and centred in the main column (Todoist-like), so 1440 shows list + panel without stretched rows.

## 3. Shells

### 3.1 Public shell
- **Header 64**, page tone. A 1px `outline-variant` hairline appears once scrolled. Sticky, `scroll-padding-top: 80`.
  Left: logo (launcher asset, 32) + "Gisti" wordmark. Centre: Templates · How it works · Pricing · Use in Claude.
  Right: language switch `EN | हिन्दी` (links with `hreflang`, `aria-current` on the active one) · Log in (text button) · **Open web app** (primary).
  Below 1024 the centre links and Log in fold into a disclosure panel (`<button aria-expanded>`; native `<details>` as the no-JS fallback). The language switch and the primary button stay in the bar.
- **Footer**, 4 columns: brand + one-line description with the disambiguation ("Gisti is an AI checklist app — not GitHub Gist") · Product · Popular templates (6 categories) · Legal. Under them: language switch, ©, and the trademark line "Google Play and the Google Play logo are trademarks of Google LLC."

### 3.2 App shell (expanded / wide)
```
Row (flex-wrap)
├ Sidebar 248  nav-chrome tone (= bottom-chrome sand), full height, own scroll
│  ├ logo + workspace/account menu (avatar, name, chevron)
│  ├ nav: Inbox (count) · Today (count) · Calendar · Templates      — 40px rows, radius-sm, active = primary-container + primary text
│  ├ "Projects" header + [+] (new list) → project rows: avatar tile 24 (pastel tint + monogram) · name · open count
│  ├ spacer
│  ├ Updates (dot when unread) · Settings
│  └ plan card (Free: "3 of 5 lists" meter · Upgrade link) — Premium: hidden
├ Main (flex 999 1 560, min-width 0)
│  ├ Top bar 56: search field "Search or ask…  ⌘K" (max 480) · spacer · credits chip · Ask Gisti button (SparkleTile = the view's gradient) · New list [+]
│  └ content ≤ 760 centred
└ Right slot 400 (440 ≥ 1440): surface-card, 1px docked seam on its left edge, own scroll
     holds ONE of: Item details | Chat. Details opened from a chat reply stack over the chat with a Back control.
```
- The sidebar uses the bottom-chrome tone on purpose. It is the web counterpart of the mobile bottom plate (the "navigation chrome"), so both platforms share one chrome colour. Owner check: **D3**.
- **Chat on desktop = docked right panel, with ⌘K as the quick entry.** Why not a palette-only chat: replies carry multi-step proposals with action chips, and their result shows up in the list (a new project in the sidebar, a reminder chip on a row). The user has to see the conversation and the list side by side. A palette closes on blur and loses that. ⌘K stays the fast door: it searches tasks, lists and templates, and its last row is "Ask Gisti: ‹typed text›", which sends the message into the panel.
- The panel's open state is per viewer (localStorage), so it reopens where the user left it.

### 3.3 App shell (medium / compact)
- **Medium:** rail 72 (icon + 12px label, tooltip with shortcut) holding Ask (sparkle) · Inbox · Today · Calendar · Projects · Templates · then Updates · Settings at the bottom. The right slot becomes an overlay drawer 400 over a 32% scrim; Esc and a scrim click close it.
- **Compact (< 640):** top bar 56 (title, search icon, avatar) + **bottom plate** in warm sand `bottom-chrome` (#E4DCD0 / #221F1B), 28px top corners, no extra shadow: Ask pill (`+` attach · "Ask Gisti or add a task" · mic · call) above 4 tabs **Inbox · Calendar · Projects · Overview** (the v2 set). Details and Create open as full-height sheets, and chat opens as a full-screen sheet without a top hairline (ADR 2026-10-18). The plate pads `env(safe-area-inset-bottom)`.

## 4. Tokens (`gisti-tokens.css`)

- Names follow the DS (`--surface`, `--surface-card`, `--primary`, `--space-*`, `--radius-*`, `--font-sans`…), so `bundle.css` works unchanged. Values come from Color.kt (see 0.1).
- **Theme switch:** `:root` = light; `[data-theme="dark"]` = dark; `@media (prefers-color-scheme: dark)` applies dark to `:root:not([data-theme="light"])`. The app adds a Settings choice: System / Light / Dark.
- **Web additions (new tokens):** `--container-max 1200`, `--content-max 760`, `--measure 68ch`, `--sidebar-w 248`, `--rail-w 72`, `--panel-w 400`, `--panel-w-wide 440`, `--header-h 64`, `--topbar-h 56`; state layers `--state-hover` (on-surface 6%), `--state-pressed` (10%), `--state-selected` (= primary-container); `--focus-ring` (2px primary, offset 2); `--ease-spatial`, `--ease-slow`, `--dur-fast/default/slow`; `--nav-chrome` (= bottom-chrome); `--user-bubble` / `--on-user-bubble`; `--font-display` (D2).
- **Tailwind 4 seed:** `@theme inline { --color-surface: var(--surface); --color-primary: var(--primary); … --radius-md: var(--radius-md); --spacing: 4px; }`. Components use semantic classes (`bg-surface-card`, `text-on-surface-variant`, `rounded-button`) and never raw hex.
- Spacing stays compact: element gaps 8–12, 24+ only for section breaks. Marketing sections use `space-xxxl` (48) and a new **`--space-section` 96** (no DS token exists; the nearest is `space-xxxl` 48. Proposed as a web-only token for public section rhythm).

## 5. Component inventory

**Reused from the DS (`g-*` → React):** `g-btn` (+primary/secondary/destructive/text) → `Button` · `g-card` → `Card` · `g-field` → `TextField` · `g-switch` → `Switch` · `g-avatar` → `ListAvatar` · `g-list-card` + `g-progress` → `ListCard`, `Progress` · `g-today` → `TodaySummary` · `g-sparkle` + `g-ai-grad` → `SparkleTile` · `g-ask` / `g-dock-pill` → `AskPill` · `g-chip` / `g-chip-sel-*` → `PromptChip`, `SelectChip` · `g-grad-btn` → `GradientButton` · `g-dock` → `BottomPlate` · `g-empty` → `EmptyState`.

**New web components:**

| Component | Use | Notes |
|---|---|---|
| `SiteHeader`, `SiteFooter`, `LangSwitch` | public | links with `hreflang`; switch keeps the same page |
| `Breadcrumbs` | public | `<nav aria-label="Breadcrumb"><ol>`, mirrors BreadcrumbList |
| `TemplateCard`, `CategoryTile` | gallery | whole card is one `<a>`; icon tile uses avatar tints by category |
| `ChecklistPreview` | template page | real `<ul>`; each `<li>` = `<label><input type=checkbox>` + text + optional note; ticks saved in the browser |
| `UseTemplateAside` | template page | primary CTA, "Tailor with AI" field, Play badge, facts line |
| `FaqList` | public | native `<details>` |
| `PlayBadge` | public | official PNG **stored in the repo** (today's page hotlinks `play.google.com` — fix). Fixed height 56 (desktop) / 48 (mobile), width by ratio; no recolour, crop, rounding or shadow; the clear space built into the PNG is kept. Source: play.google.com/intl/en_us/badges/ (re-check the guidelines before ship) |
| `GoogleSignInButton` | `/signin`, header | official Google Identity button, per developers.google.com/identity/branding-guidelines; never a home-made "Continue with Google" |
| `PlanCard`, `PlanTable` | pricing + upgrade dialog | one component, two hosts |
| `AppSidebar`, `AppRail`, `AppTopBar`, `BottomPlate` | app shell | per breakpoint |
| `CommandPalette` | ⌘K | combobox + listbox; groups Tasks / Lists / Templates / Ask Gisti |
| `SectionHeader` | Inbox | title + open-task count chip (owner decision 1) |
| `TaskRow` | lists | round checkbox (own 40px target) + title button that opens details; read-only meta: priority bar 3px, reminder chip, repeat glyph, list chip, star, attachment count |
| `InlineAddTask` | lists | "+ Add task" row → inline composer (Enter adds and stays open, Esc closes) |
| `FolderGroup`, `CompletedSection` | project | disclosure buttons, `aria-expanded` |
| `FillSwitcher` | project | menu button: template · fills list · "Start a new fill" |
| `SidePanel` | details / chat | `role="complementary"` when docked, `role="dialog"` with focus trap when overlaid |
| `ItemDetails` | panel | lifts v1 ItemDetailsSheet field-for-field (§6.8) |
| `ChatThread`, `ChatBubble`, `ActionChips`, `ChatComposer` | chat | the actions live inside the reply bubble; the escape option is a ghost chip in the same row |
| `CreateWithAiDialog`, `SourceList` | create | vertical source tabs on ≥ 1024, pills on compact |
| `Toast` | global | bottom-left on desktop (clear of the right panel), above the plate on compact; carries Undo |

## 6. Per-screen anatomy

### 6.1 Landing `/` (board `Main`)
1. Header.
2. **Hero** (12 columns, 6 | 6). Left: eyebrow "AI checklist app for Android and the web" → H1 "Turn anything into a checklist" → lead "Just tell Gisti…" → [Open web app] (primary) + Play badge → facts line "Free to start · No card needed · Not affiliated with GitHub Gist". Right: a live HTML mock of the product (not a screenshot): Ask pill with a typed request → the reply bubble with the generated list and its action chips. The mock's SparkleTile is the section's one gradient element.
3. **Six ways in**: Photo · PDF · File · Link · Text · Voice. Six cards on a 6-column grid (3×2 on medium, 2×3 on compact), icon + name + one-line example.
4. **How it works**: 3 steps — Tell Gisti → Review the list → Tick it off and get reminded.
5. **Feature bento** (12-column grid, mixed spans): the AI chat that does the work (reply with chips) · Inbox with Today/Upcoming · Reminders and repeats · Ready-made templates · Android and web in sync · Use in Claude (MCP).
6. **Template teaser**: category chips (links) + 6 template cards → "Browse all 81 templates".
7. **Pricing summary**: Free vs Premium $1.99/mo → link to `/pricing/`.
8. **FAQ** (what Gisti is, the GitHub Gist question, free plan, iPhone (use the web app), languages, Claude).
9. Closing CTA band + footer.

### 6.2 Gallery hub `/checklists/` (board `Gallery`)
Breadcrumbs → H1 "Free checklist templates you can tailor with AI" → lead → **search** (`<form role="search" method="get">`, works without JS) → **15 category tiles** (5×3; 3 columns on medium, 2 on compact; icon tile + name + count) → **Featured templates** (3 columns of `TemplateCard`: title, card description, item count, category) → **"Can't find yours? Just tell Gisti"** card (the page's one gradient element: a gradient button that opens the app's chat with the typed text) → FAQ → footer. JSON-LD: `CollectionPage` + `ItemList` of categories + `BreadcrumbList`.

### 6.3 Category `/checklists/{category}/` (no board; same parts)
Breadcrumbs → H1 "{Category} checklists" (e.g. "Travel and packing checklists") → intro ≤ 68ch → template grid (all templates in the category) → "Other categories" chips → category FAQ. JSON-LD `ItemList` of templates.

### 6.4 Template page `/checklists/{cat}/{slug}/` (board `Template`, 1440)
```
Breadcrumbs: Home › Checklists › Travel & Packing › Business Trip Checklist
Grid 12: article (cols 1–8)  |  aside (cols 9–12, sticky top = header + 24 on ≥ 1024)
article:
  H1 (display-small 30/38 → display-medium 36/44 at ≥ 1024) · intro (body-large, ≤ 68ch, internal link to the category)
  byline: "Curated by the Gisti team · Updated July 2026" + facts row (18 items · Travel & Packing)
  toolbar: progress "0 of 18 ticked" · [Copy list] [Print] [Share]  (text buttons with icons)
  ChecklistPreview (real <ul>, notes under items, ticks saved in this browser)
  "How to use this checklist" — 3 numbered steps (HowTo)
  FAQ (3 <details>, first one open)
aside: UseTemplateAside card — "Use this template" (primary, block) · "Tailor it with AI" field + gradient button
       (the page's one gradient element) · Play badge · facts line · "More in Travel & Packing" (4 links)
Related checklists (4 TemplateCards, full width)
```
- 768–1023: the aside moves under the H1 as a horizontal card. < 768: see 6.5.
- The CTA link to the app keeps `rel="nofollow"` (the app is disallowed in robots.txt).

### 6.5 Template page, phone (board `TemplateMobile`, 390)
Compact header (logo, `हिन्दी`, Open) → back link "‹ Travel & Packing" (the full trail stays in JSON-LD and a visually hidden `<ol>`) → H1 → intro → byline → toolbar (Copy, Share) → list → Tailor-with-AI card → Play badge → How to use → FAQ → Related as a link list → footer. A **sticky bottom bar** (`surface-docked` + `docked-seam`, not the app's sand chrome, because this is a web page, not app chrome) holds "Use this template" full width and pads the safe area.

### 6.6 In-app Upgrade dialog `/upgrade` (reworked 2026-12-11 for D5 + Telegram Stars)

> **Out of scope:** the public `/pricing/` page (board `Pricing`, round 1). The public zone is not redesigned
> (scope change at the top). The board's checkout copy ("Start 3-day free trial", "Restore purchases", <!-- docs-leak-scan: reviewed — quoted button copy, not a metric -->
> "you'll see yours at checkout") assumed a browser checkout and must not be lifted into the app.


**Decision this section implements.** D5 (owner, 2026-11-18): no payment in the browser. Since ADR
`docs/decisions/2026-11-19-telegram-stars-second-billing-channel.md` there are two ways to pay, both outside
the browser, both landing on the same Google account: **Google Play** (Android app, RevenueCat, 3-day trial)
and **Telegram Stars** (bot `@gisti_app_bot`, 30-day subscription, no trial). The dialog compares the plans <!-- docs-leak-scan: reviewed — published product terms -->
and hands the user to one of them. It never takes a payment, never shows a price it cannot back, and never
says "Restore purchases" (there is nothing to restore in a browser).

- **Surface mode:** Operate. It is a utility dialog inside working UI, not a sales page: one table, two
  routes, no hero, no gradient, no testimonials. The view's AI-gradient element is not used here.
- **Reuses:** `AppDialog` (`web/src/app/overlays/AppDialog.tsx`), `PlayBadge` and `GoogleSignInButton` (§5),
  the Telegram logo paths from `core/designsystem/.../components/TelegramLogo.kt` (official `#2AABEE` circle,
  never tinted), the Telegram link API the Compose app already uses (`telegram_account`:
  `create_token`, `status`, `claim`), and the v1 web route `WebInstallAppScreen` (Play URL constant).
  **Dropped from v1:** the "iOS — Coming soon" card. It had no action, and the Telegram route now serves
  iPhone and desktop users, which was the only reason that card existed.

#### 6.6.1 Entry points and `source`

`/upgrade` takes a `source` (search param `?upgrade=<source>`, masked URL stays `/upgrade`). It drives the
context line and analytics. Today `?upgrade=1` carries no source; this is a contract change.

| Entry point | `source` | Context line (Free state) |
|---|---|---|
| Sidebar / rail plan card "Upgrade" | `plan_card` | none (the card already shows usage) |
| Inline notice at the checklist limit | `limit_checklists` | `web_upgrade_context_checklists` |
| Inline notice at the fill limit | `limit_fills` | `web_upgrade_context_fills` |
| Inline notice at the recurring-reminder limit | `limit_reminders` | `web_upgrade_context_reminders` |
| Inline notice at the weekly limit | `limit_weekly` | `web_upgrade_context_weekly` |
| Item details "Upgrade for unlimited" (attachments) | `limit_attachments` | `web_upgrade_context_attachments` |
| Chat out-of-credits banner, **Free** variant only | `insufficient_credits` | `web_upgrade_context_credits` |
| Settings → Account → "Plan" row | `settings` | none |

- `item_limit` (items per checklist) is the same on both plans. It never opens Upgrade.
- The chat banner's **Premium** variant shows the refill time and no upsell; the **Guest** variant runs
  Google sign-in, not Upgrade (`.claude/rules/ai-chat.md`). A signed-in Premium user never sees a limit
  notice or the plan card, so for them the only way in is Settings → Plan, or a typed `/upgrade`.
- Every number in a context line comes from `UsageDto` + `LimitsDto`, never a constant.

#### 6.6.2 Anatomy — Free, signed in (the main state)

```
AppDialog  max-w 720 · surface-modal · radius-xl 28 · p-6 (24) · gap-4 (16) · own vertical scroll
├ Header row (flex, justify-between, items-start, gap-4)
│  ├ Dialog.Title "Upgrade to Premium" (text-title-large)
│  └ Close ✕ (existing AppDialog close, 40 hit area)
├ Context line (text-body-large, on-surface-variant; numbers in on-surface 600) — only for limit/credits sources
├ Compare table  <table> · surface-card · 1px outline-variant · radius-group 24 · overflow hidden
│  ├ <caption> visually hidden "Free and Premium compared"
│  ├ thead (surface-recessed, label-large, on-surface-variant): "Feature" | "Free" + chip "Your plan" | "Premium" (primary)
│  └ 7 rows, th scope=row (body-medium) | value (right-aligned, tabular) | Premium value (600, on-surface)
│      Checklists · Fills per checklist · Recurring reminders · Weekly checklists · Attachments per task · Calendar · AI credits
│      The Premium column cells (and its header) sit on primary-container mixed 45% into surface-card.
├ Section "Choose how to pay"
│  ├ h3 (text-title-medium)  + sub (body-medium, on-surface-variant) "One Premium for the web, Android and Telegram, on ‹email›."
│  │    ‹email› in on-surface, overflow-wrap:anywhere
│  └ Route grid  grid-cols-2 gap-3 (12) on ≥ 640, one column below; order: Google Play, then Telegram
│     ├ RouteCard "Google Play"  surface-card · 1px outline-variant · radius-lg 20 · p-4 · flex-col gap-2
│     │  ├ h4 "Google Play" (title-medium)
│     │  ├ p strong (body-medium, on-surface): price line
│     │  ├ p (body-medium, on-surface-variant): trial + same-account line
│     │  └ CTA slot (mt-auto, pt-2): PlayBadge link, height 48, left-aligned
│     └ RouteCard "Telegram Stars"
│        ├ h4: TelegramLogo 24 + "Telegram Stars"
│        ├ p strong: "Pay in the Gisti bot from any phone or computer."
│        ├ p: terms line (renewal, no trial) [+ Stars price line when config is loaded, §6.6.6 Q2]
│        └ CTA slot: secondary Button (outline, primary text) with TelegramLogo 24 + "Pay with Telegram Stars",
│           hug width (self-start), min-height 48 · below it a hint (body-small, on-surface-variant)
├ Disclosure "Already paid?" (border-top outline-variant; text button + chevron, aria-expanded) → panel §6.6.4
└ Legal row (label-medium links, primary): Terms of Use · Privacy Policy
```

- The two route cards are equal on purpose: this is a real two-way choice, not a primary and a fallback.
  The CTAs are similar in size (badge 48 tall, button 48 tall, both hugging, both left-aligned) so neither
  wins by size. The Telegram button is **not** full width. A full-width button next to a 162-px badge made
  Telegram read as the main path in the first render (fixed).
- **Compact (< 640):** `AppDialog` gets a `fullOnCompact` variant: `inset 0`, no radius, height `100dvh`,
  padding `0 16px 24px`, and the header row is sticky (`surface-modal` background, 12 top / 8 bottom).
  Table cells go to `px 12`, values may wrap (`white-space: normal`), the Premium column keeps `min-width 88`,
  and the "Your plan" chip is hidden (the context line or the Free column already says it).
  The route cards stack, Google Play first. The safe-area inset pads the bottom.
- **Medium / expanded / wide:** the same 720 dialog. At 1440×900 the whole Free state fits without
  scrolling. At 1024×768 the Play badge is the last thing above the fold, and the rest scrolls inside the dialog.

#### 6.6.3 Route behaviour (each CTA is a real link)

**Google Play** — `<a href target="_blank" rel="noopener noreferrer">` wrapping the official badge `<img alt="Get it on Google Play">`.
- URL: `https://play.google.com/store/apps/details?id=com.antonchuraev.aichecklists` (the constant behind
  `GISTI_GOOGLE_PLAY_URL` in `WebInstallAppScreen.kt`), plus the install referrer in the same shape as the gallery
  and bot links: `&referrer=utm_source%3Dweb_app%26utm_medium%3Dupgrade%26utm_campaign%3D<source>`.
- On an Android browser the URL opens the Play app. On a desktop it opens the Play web listing.
- After the click, the card's hint becomes a status line (`role="status"`): "Finish on your Android phone. Premium
  turns on here once Gisti on Android is signed in with this Google account." The badge stays.
- Badge rules (Google partner marketing hub, checked 2026-12-11): the official artwork, **stored in the repo**
  (no hotlink), one dimension set (height 48, width by ratio; above the 28-px digital minimum), clear space of a
  quarter of the badge height on every side (the card's 16 padding + 8 top gap cover it), no recolour, crop or
  restyle, and the **localized badge for `hi` and `ru`**. The trademark line "Google Play and the Google Play logo
  are trademarks of Google LLC." goes once in the app (Settings → About), not in the dialog. If the downloaded
  file has its clear space baked into the canvas, keep it and size by the visible mark, as §5 `PlayBadge` already says.

**Telegram Stars** — also an `<a target="_blank" rel="noopener noreferrer">` styled as the secondary button,
never `window.open` after an `await` (popup blockers; same trap as the Compose Telegram screen spec, pitfall 1).
- **Not linked** (`telegram_account status` → `linked: false`): when the dialog opens, prefetch a token with
  `create_token`, and refresh it when under 60 s of its 600 s remain. The `href` is the returned `deep_link`
  (`https://t.me/gisti_app_bot?start=<token>`). The bot links the account on Start. Hint: "Opens the Gisti bot.
  Tap Start, then send /premium."
- **Linked:** `href = https://t.me/gisti_app_bot` (`TelegramConfig.BOT_URL`). Hint: "Opens the Gisti bot.
  Send /premium there."
- **Token not ready or failed / status unknown:** `href` falls back to the plain bot URL. The bot answers an
  unlinked user with its login prompt, which sends a `https://app.gisti-ai.com/?tg_link=<token>` link back to the
  web, and the web claims it after Google sign-in. Nothing blocks the click.
- After the click, the hint becomes a status line: "Finish paying in Telegram. Premium turns on here by itself."
  plus a text button "Open Telegram again" (same `href`).
- A payment made **before** the link exists is parked server-side (`unassigned`) and applied on the next link
  (`claim` returns `premium_applied`). Nothing is lost if the user pays first and links later.

**How Premium reaches the web (both routes).** The web never reads RevenueCat. It sees one flag: `is_premium` on
the credit doc `users/{credit_user_id}`, which both routes write (RevenueCat webhook / `restore_credits_after_purchase`
for Play; `apply_payment` for Telegram). The web already listens to that doc live (`UserCreditsSync.observeCreditsDoc`
→ `SessionDto.isPremium`). So while the dialog is open, `isPremium` flipping to `true` switches it to the
**Paid** state (§6.6.4) with no user action. Two conditions:
1. The web is **signed in with Google**. An anonymous web session has no readable credit doc, so neither route can
   reach it (hence the Signed-out state below).
2. **Play only:** Gisti on Android must be signed in with the same Google account. A purchase made on an anonymous
   Android install stays on that device's doc until the user signs in there (`convergeUserIdToCanonical`).
   The "Already paid?" panel says this in plain words.

On `visibilitychange` → visible while the dialog is open, call `refreshPlan()` once (the user is back from Play or
Telegram, and the listener may have been cut by a sleeping tab).

#### 6.6.4 States

| State | When | What the user sees |
|---|---|---|
| **Loading** | session not resolved yet | Title, context line, table with 7 skeleton rows (plate shape). The route section is hidden. No price skeleton is needed: the only price shown is a static, labelled US list price |
| **Signed out** | `session.kind === 'anonymous'`, or signed in but the Google link failed (`telegram_account` → 409 `no_account`) | Table (Free column without "Your plan" — an anonymous user also has the Free limits) → section "Sign in to get Premium" + body + official `GoogleSignInButton` → hint "Then pay on Google Play or with Telegram Stars." No route cards: both routes need the account first. After sign-in the dialog stays open and re-renders as Free or Premium. Cancelled sign-in: nothing changes. Popup blocked: inline `error` text under the button, "Allow pop-ups for app.gisti-ai.com, then try again." |
| **Free** | signed in, `isPremium === false` | §6.6.2 |
| **Free — waiting** | after either CTA was clicked in this dialog session | That card's hint is replaced by its status line (`role="status"`). Both CTAs stay usable |
| **Paid** | `isPremium` turned `true` while the dialog was open | Content cross-fades to: title "Welcome to Premium" · confirmation block (success-container circle with a check + "Premium is on" + "On ‹email› — here, on Android and in Telegram.") · primary **Done** (closes the dialog; the action the user was blocked on is NOT replayed automatically). Announced through the same `role="status"` |
| **Premium** | dialog opened by a Premium user (Settings → Plan, or a typed URL) | Title "Gisti Premium" · confirmation block "You have Premium" + email line · section "Manage your subscription" / "Change or cancel it where you paid." · grouped plate with two link rows (56 tall, external icon): "Google Play subscriptions" / "If you subscribed on Android" → `https://play.google.com/store/account/subscriptions` (the all-subscriptions page; the per-subscription link needs `sku=<productId>&package=…`, which the web does not know — developer.android.com "About subscriptions", checked 2026-12-11); "Gisti bot in Telegram" / "If you paid with Stars: send /premium" → `https://t.me/gisti_app_bot` · **Done**. No table, no upsell. When the contract learns the premium source (§6.6.6 Q3), show only the matching row |
| **Already paid?** (panel, any signed-in Free state) | user expands the disclosure | "Premium shows up here within a minute of paying. If it hasn't:" · bullet "Paid on Google Play: open Gisti on Android and sign in with this Google account." · bullet "Paid in Telegram: send /start to the Gisti bot and connect this Google account." · text button **Check again** → `refreshPlan()`; while running it shows a spinner and the label "Checking…"; result in `role="status"`: Premium → Paid state; still Free → "Still on Free. Check that you paid with this Google account." |
| **Offline** | `navigator.onLine === false` / store `offline` | Route links stay live (they leave the app). Sign in and Check again are disabled with the reason "You're offline." under them |
| **Config partial** | credits config not loaded | AI credits row reads "Limited" / "Refilled daily" with no number; other rows from `LimitsDto`. Limits not loaded → skeleton rows, never constants |

#### 6.6.5 Copy (EN; keys go in `core/designsystem/.../composeResources/values/strings.xml`, the web i18n is generated from it)

Reused keys: `limit_upgrade` "Upgrade to Premium" (title) · `paywall_terms` "Terms of Use" · `paywall_privacy` "Privacy Policy" ·
`web_dialog_close` (close label) · `telegram_open_failed` is not needed (a link cannot fail to open).

| Key | EN |
|---|---|
| `web_upgrade_context_checklists` | You've used %1$d of %2$d checklists on the Free plan. |
| `web_upgrade_context_fills` | This checklist has %1$d of %2$d fills on the Free plan. |
| `web_upgrade_context_reminders` | You've set %1$d of %2$d recurring reminders on the Free plan. |
| `web_upgrade_context_weekly` | You have %1$d of %2$d weekly checklists on the Free plan. |
| `web_upgrade_context_attachments` | This task has %1$d of %2$d attachments on the Free plan. |
| `web_upgrade_context_credits` | You've used your free AI credits. |
| `web_upgrade_table_caption` | Free and Premium compared |
| `web_upgrade_col_feature` | Feature |
| `web_upgrade_col_free` | Free |
| `web_upgrade_col_premium` | Premium |
| `web_upgrade_your_plan` | Your plan |
| `web_upgrade_row_checklists` | Checklists |
| `web_upgrade_row_fills` | Fills per checklist |
| `web_upgrade_row_reminders` | Recurring reminders |
| `web_upgrade_row_weekly` | Weekly checklists |
| `web_upgrade_row_attachments` | Attachments per task |
| `web_upgrade_row_calendar` | Calendar |
| `web_upgrade_row_credits` | AI credits |
| `web_upgrade_value_unlimited` | Unlimited |
| `web_upgrade_value_included` | Included |
| `web_upgrade_value_not_included` | Not included *(screen-reader text of the "—" cell)* |
| `web_upgrade_credits_free` | %1$d to start |
| `web_upgrade_credits_free_unknown` | Limited |
| `web_upgrade_credits_premium` | Refills to %1$d every day |
| `web_upgrade_credits_premium_unknown` | Refilled daily |
| `web_upgrade_pay_title` | Choose how to pay |
| `web_upgrade_pay_sub` | One Premium for the web, Android and Telegram, on %1$s. |
| `web_upgrade_play_title` | Google Play |
| `web_upgrade_play_price` | $1.99 a month in the US. Google Play shows your local price before you pay. |
| `web_upgrade_play_terms` | New subscribers get 3 days free. Sign in to Gisti on Android with the same Google account. | <!-- docs-leak-scan: reviewed — UI copy, not a metric -->
| `web_upgrade_play_badge_alt` | Get it on Google Play |
| `web_upgrade_play_waiting` | Finish on your Android phone. Premium turns on here once Gisti on Android is signed in with this Google account. |
| `web_upgrade_tg_title` | Telegram Stars |
| `web_upgrade_tg_lead` | Pay in the Gisti bot from any phone or computer. |
| `web_upgrade_tg_terms` | A 30-day subscription that renews until you cancel it in Telegram. No free trial. |
| `web_upgrade_tg_price` | %1$d Stars for 30 days *(only when the price is loaded, Q2)* |
| `web_upgrade_tg_cta` | Pay with Telegram Stars |
| `web_upgrade_tg_cta_a11y` | Pay with Telegram Stars (opens Telegram) |
| `web_upgrade_tg_hint_not_linked` | Opens the Gisti bot. Tap Start, then send /premium. |
| `web_upgrade_tg_hint_linked` | Opens the Gisti bot. Send /premium there. |
| `web_upgrade_tg_waiting` | Finish paying in Telegram. Premium turns on here by itself. |
| `web_upgrade_tg_open_again` | Open Telegram again |
| `web_upgrade_new_tab` | (opens in a new tab) *(visually hidden suffix of the Play link)* |
| `web_upgrade_signin_title` | Sign in to get Premium |
| `web_upgrade_signin_body` | Premium belongs to your Google account, so it works here, on Android and in Telegram. |
| `web_upgrade_signin_then` | Then pay on Google Play or with Telegram Stars. |
| `web_upgrade_signin_popup_blocked` | Allow pop-ups for app.gisti-ai.com, then try again. |
| `web_upgrade_paid_toggle` | Already paid? |
| `web_upgrade_paid_lead` | Premium shows up here within a minute of paying. If it hasn't: |
| `web_upgrade_paid_play` | Paid on Google Play: open Gisti on Android and sign in with this Google account. |
| `web_upgrade_paid_tg` | Paid in Telegram: send /start to the Gisti bot and connect this Google account. |
| `web_upgrade_check_again` | Check again |
| `web_upgrade_checking` | Checking… |
| `web_upgrade_still_free` | Still on Free. Check that you paid with this Google account. |
| `web_upgrade_offline` | You're offline. |
| `web_upgrade_premium_title` | Gisti Premium |
| `web_upgrade_premium_have` | You have Premium |
| `web_upgrade_premium_where` | On %1$s — here, on Android and in Telegram. |
| `web_upgrade_manage_title` | Manage your subscription |
| `web_upgrade_manage_sub` | Change or cancel it where you paid. |
| `web_upgrade_manage_play` | Google Play subscriptions |
| `web_upgrade_manage_play_sub` | If you subscribed on Android |
| `web_upgrade_manage_tg` | Gisti bot in Telegram |
| `web_upgrade_manage_tg_sub` | If you paid with Stars: send /premium |
| `web_upgrade_paid_title` | Welcome to Premium |
| `web_upgrade_paid_on` | Premium is on |
| `web_upgrade_done` | Done |

- Apostrophes literal (`You've`), never `\'` (project rule). RU/HI translations are a separate localization pass.
- `$1.99` and "3 days" are static, product-owned copy (the published US list price and the Play trial). They are
  labelled as US price and Play-only. The web cannot read the Play price for the user's country, so it says where
  the real one appears instead of guessing. Change them only together with the Play listing.
- `/premium` and `/start` stay literal (bot commands; not translated).

#### 6.6.6 Open questions for the owner (with recommendations)

- **Q1 — the bot does not open the offer after a link.** `/start <token>` links and then prints the help text
  (`telegram-bot/src/chat.ts` `cmdStart`). The user must type `/premium` themselves, so the dialog hint says so.
  → **Recommend** a token purpose: `create_token {purpose: "premium"}`, and the bot follows a successful link
  from such a token with the `/premium` view. Small bot + CF change; the hint then shortens to "Tap Start".
- **Q2 — show the Stars price on the web?** It lives in Firestore `remote_config/current.telegram_premium_price_stars`.
  → **Recommend yes, when loaded** ("100 Stars for 30 days" — the number comes from config; hidden if not loaded).
  Stars have no fixed local-currency price, so the web never converts them to dollars. <!-- docs-leak-scan: reviewed — the published default Stars price from the ADR, not sales data -->
- **Q3 — the web cannot tell where Premium came from.** `SessionDto` has only `isPremium`; `premium_status`
  (which knows `source: store | telegram` and the until-date) is bot-internal. → **Recommend** adding
  `premium_source` and `telegram_premium_until_ms` to the app-facing `telegram_account status` (or the credit-doc
  snapshot). Until then the Premium state shows both "manage" rows.
- **Q4 — route order.** Fixed (Play first: trial, store trust) or by device (Telegram first on iPhone and
  desktops without Android)? → **Recommend fixed** for this round, then decide on `upgrade_*_click` data.

#### 6.6.7 Data contract gaps (blockers for the code expert, not design questions)

The React contract (`web/src/data/contract.ts`) cannot drive this dialog yet:
1. No Telegram link API: needs `subscribeTelegramLink()` (`linked`, `username`) and `createTelegramLinkToken()`
   (`deepLink`, `expiresInSec`), backed by `TelegramAccountApiService` in `feature/user` (already used by wasmJs).
2. No `?tg_link=<token>` handling in the React app (`legacyDeepLink.ts` covers only `?g=create`). Without it the
   bot's "sign in" link — the Telegram fallback path above — lands on the web and does nothing.
3. No `refreshPlan()` for Check again (backed by `UserDataRepository.syncWithServer()`).
4. Credits numbers: `LimitsDto.aiDailyLimitPremium` is the removed daily-request limit. The table needs the
   credits config (`premium_daily_credits_cap`, start credits from `get_credits_info`) instead.
5. `/upgrade` needs a `source` (§6.6.1).

#### 6.6.8 Accessibility

- `role="dialog"` + `aria-modal` + `aria-labelledby` = the title (Base UI). On open, focus goes to the title (§8);
  on close, back to the control that opened it. Esc and the scrim close it; on compact the ✕ in the sticky header does.
- The table is a real `<table>` with a visually hidden `<caption>`, `th scope="col"` / `scope="row"`. The Premium
  column is marked by its header text and weight, not by tint alone. The "—" cell carries visually hidden "Not included".
- Both CTAs are links (`<a>`), because they navigate away. The Play link's accessible name is the badge `alt` plus a
  hidden "(opens in a new tab)"; the Telegram link uses `web_upgrade_tg_cta_a11y`. The Telegram logo is `aria-hidden`.
- Waiting lines, the Check again result and the Paid switch go through one `role="status"` region per dialog.
- "Already paid?" is a `<button aria-expanded aria-controls>`.
- Targets: Telegram button and badge 48 tall; text buttons 40 on pointer devices and 48 on compact; the manage rows 56.
- Contrast: body text `on-surface-variant` on `surface-card` / `surface-modal` passes 4.5:1 in both themes;
  `primary` on the 45% `primary-container` tint passes for the "Premium" header (checked on the render, light).
- Reflow: at 320 CSS px and at 200% zoom (1440 → 720) nothing scrolls sideways; the long-email case wraps
  (`overflow-wrap: anywhere`).

#### 6.6.9 Motion

Dialog open and close per §10. Free → Paid: content cross-fade 220 ms, no scale, no confetti. Waiting line: no
spinner (the outcome arrives by itself); Check again: an inline spinner on the button only. Reduced motion: instant swap.

#### 6.6.10 Verification and handoff

- **Prototype frames** (throwaway HTML on the canvas tokens `gisti-tokens.css`, rendered with Playwright Chromium,
  reviewed by eye), kept next to this spec (git-ignored PNGs) in `docs/designs/web-react-2026-11-04/upgrade-dialog/`:
  `free-1440-light`, `free-1440-dark`, `free-1024-tgwaiting`, `free-720-zoom200`, `free-390-light-full`,
  `free-390-dark-full`, `free-320-open-long`, `signedout-1440`, `signedout-390`, `premium-1440`,
  `premium-390-dark`, `paid-1024`. The Play badge there is a dashed placeholder of the right size, not the artwork.
- **Fixed after the first render:** the compare table ran off the right edge at 390 and 320 (Premium column cut);
  a long email and the repeated email in "Already paid?" broke the width at 320; the full-width Telegram button
  out-weighed the Play badge; the Free state scrolled at 1440×900 (row padding 10 → 8).
- **Playwright matrix for `@react-ui-expert`** (`screenshot-driven-ui`, store fakes per state): states Loading,
  Signed out, Free (each `source`), Free-waiting (Play, Telegram), Already-paid open, Check-again still-free,
  Paid, Premium, Offline · widths 320, 390, 768, 1024×768, 1440×900 · light + dark · zoom 200% · `lang=hi` and `ru`
  (localized badge, longer strings) · data: a 60-character email, a 4-digit credits cap, limits served as unusual
  values (e.g. 7 / 9) so a hard-coded 5 shows up.
- **Handoff → `@react-ui-expert`:** `web/src/app/overlays/UpgradeDialog.tsx` (replace the placeholder);
  `AppDialog` gains the `fullOnCompact` variant; new `PlayBadge` (official PNGs per locale under `web/public/`),
  `TelegramLogo` (paths from `TelegramLogo.kt`), `GoogleSignInButton` if not built yet. Data and routing first
  (§6.6.7), by whoever owns the shared JS facade. Pitfalls: (1) open Telegram through an `<a href>` whose href is
  already set, never `window.open` after an `await`; (2) every number from `LimitsDto` / credits config;
  (3) do not link `/upgrade` from the Android app: Google Play anti-steering forbids pointing Play users at the
  Telegram payment route (ADR 2026-11-19).

### 6.7 App — Inbox (board `AppInbox`)
Shell §3.2, no right panel. Content ≤ 760:
H1 "Inbox" + subtitle "11 open tasks" + [Display] menu (sort, group, show completed) → `InlineAddTask` ("Add a task", hint `Q`) → four **sections**, each `SectionHeader` (title + count chip) over ONE grouped plate (radius 24, inset dividers, the B group anatomy): Overdue (header text in `error`) · Today · Upcoming · Anytime. Rows are `TaskRow` with read-only meta only. Hover = `--state-hover`. Clicking a row opens the details panel; the checkbox completes the task with an Undo toast.

### 6.8 App — Project + item details (board `AppProject`)
- Header: avatar tile 40 + H1 list name + progress (`g-progress`, "7 of 18 done") + `FillSwitcher` ("Delhi · Nov 11 ▾") + [Share] (Text / PDF menu) + [⋯] (rename, colour, separate completed, delete).
- Body: folders as disclosure groups (Documents · Tech · Clothes), each a grouped plate. `InlineAddTask` at the end of each folder and of the list. **Completed (7)** is a separate collapsed section (separateCompleted = true by default).
- **Item details panel** (400, docked, URL `…/t/{taskId}`), mirroring v1 ItemDetailsSheet field-for-field: header (list breadcrumb "Business Trip › Tech" · ✕ with Esc hint) → round checkbox + title (inline-editable, title-large) → Note (multi-line field) → **Reminder** row (date + time, mono-time) → **Repeat** row ("Doesn't repeat" ▾) → **Priority** (star toggle "Starred" + priority bar colour) → **Attachments** ("2 of 3 · Free" counter, thumbnails 64, [+ Add], drop zone on desktop; at the limit: "Upgrade for unlimited") → **Move to project** (list picker) → divider → "Ask Gisti about this task" (text button, opens chat with context) → **Delete task** (destructive text button, confirm with Undo toast). Footer meta: "Created Nov 2 · Edited 2 h ago" (`text-faint`).
- The selected row gets the `--state-selected` fill and a 2px primary leading edge.

### 6.9 App — AI chat (board `AppChat`)
Right panel 440 (wide): header (SparkleTile = gradient element · "Gisti" · thread menu · New chat · ✕) → thread (`aria-live="polite"` on new assistant turns) → **user bubble** `#D6E4F7` / dark `primary-container` → **assistant bubble** (raised card + `outline-variant`): type tile + prompt, object rows (list preview, "+9 more"), divider, then **ActionChips in the bubble**: Primary "Create checklist" · Default "Add to Inbox instead" · Default "Edit list" · Ghost "Cancel" in the same row (tap = execute; the chosen chip spins, the others dim to 38%). Post-action turn: "Done — …" + chips Undo (ghost) · Open checklist. Feedback row (thumbs) on the latest answer → composer: credits chip · input pill "Message Gisti" (focus = 2px primary) · attach · mic · call (primary circle) · send. `↵` sends, `Shift+↵` adds a new line (D6, owner 2026-11-18).
The main column stays live: the created list appears in the sidebar with a "New" tag.

### 6.10 App — Create with AI (board `AppCreate`)
Modal dialog 760 (radius-xl 28, `surface-modal`, 32% scrim), title "Create with AI" + subtitle → **two columns**: left `SourceList` 220 (vertical tabs: Photo · PDF · File · Link · Text · Voice, icon + label + format hint, `role="tablist" aria-orientation="vertical"`) | right editor for the chosen source (Link: URL field + "What should Gisti focus on?" optional field; Photo/PDF/File: drop zone + Browse; Text: textarea; Voice: record button + live transcript) → destination ("New checklist" | "Add to Inbox" segmented) → cost line "Uses 20 AI credits · 80 left" → footer: Cancel (text) · **Create checklist** (gradient button = the one gradient element). < 1024: one column, the six sources become pills (2 rows of 3).

### 6.11 Mobile app (board `AppMobile`, 390×844)
Top bar (Inbox, search, avatar) → capture row → sections with counts → bottom plate in sand: Ask pill (`+`, label, mic, call) above Inbox · Calendar · Projects · Overview (active = primary pill). It mirrors Android redesign B one-to-one, so a user moving between phone app and mobile web sees one product.

## 7. States

| Surface | Loading | Empty | Error | Offline |
|---|---|---|---|---|
| Public pages | SSR, no loading state; images reserve their size (no layout shift) | — | 404 page: search + categories | static, cached by the CDN |
| Gallery search | instant (server filter) | "No templates match ‘…’" + "Just tell Gisti" card | — | — |
| Template ticks | — | "0 of 18 ticked" | storage blocked → ticks still work, nothing is saved, no warning shown | works |
| Inbox / lists | skeleton rows in the plate shape (3 per section) | Inbox zero: EmptyState "You're all caught up" + Add task + "Ask Gisti to plan your day" | inline `error-container` block + Retry | top banner "You're offline — changes will sync when you're back"; edits queue |
| Item details | panel skeleton | — | "Couldn't save" toast + Retry; the field keeps its value | edits queue |
| Chat | typing bubble | greeting + 4 starter rows | in-bubble Retry · out of credits → in-bubble "Become Pro" (primary) | composer disabled with the reason shown |
| Create with AI | button spinner + "Reading your link…" status (`aria-live`) | — | inline field error (bad URL, unsupported file, too large) | button disabled + reason |
| Upgrade | limits table: skeleton rows; credits cells without a number until the credits config loads (never a made-up number) | — | Telegram token or status failed → the Telegram button falls back to the plain bot link, no error block | payment links stay live (they leave the app); Sign in and Check again disabled with "You're offline" |
| Free limits | — | — | at a limit: inline notice at the point of action + Upgrade link (never a silent no-op) | — |

## 8. Keyboard and a11y

| Key | Action |
|---|---|
| ⌘K / Ctrl K | Command palette (search + "Ask Gisti: …") |
| Q | Quick add task in the current list |
| A | Open / focus the Ask Gisti panel |
| G then I / T / C / P | Go to Inbox / Today / Calendar / Projects |
| J K or ↑ ↓ | Move between tasks |
| Enter | Open task details |
| X | Complete the focused task (Undo toast) |
| Esc | Close the topmost panel, dialog or palette |
| ? | Shortcut sheet |

- Single-key shortcuts only fire when focus is not in a text field, and Settings has a switch to turn them off (WCAG 2.1.4).
- Landmarks: `header`, `nav` (sidebar labelled "Main"), `main`, `aside` (panel). A skip link "Skip to content" comes first.
- Focus: opening the panel or a dialog moves focus to its heading; closing returns focus to the row or button that opened it. Overlay drawers and dialogs trap focus; the docked panel does not.
- The `TaskRow` checkbox is a real checkbox labelled with the task title; the title is a button "Open details: ‹title›". Meta chips are text, not controls.
- Contrast: text 4.5:1 and non-text 3:1 in both themes. Known gap carried from the DS: the white label on the AI gradient is 3.12:1. **Web fix:** the gradient button label is set at 18px Bold (counts as large text, 3:1 floor), and the gradient start for button fills is pinned to `primary` `#1565C0` → `ai-end` (D7).
- Touch targets ≥ 48 on compact; on pointer devices ≥ 32 visual with ≥ 40 hit area (WCAG 2.2 target size 24 minimum is met).
- `prefers-reduced-motion`: panels and dialogs appear without the slide; fades drop to 120 ms.

## 9. SEO page anatomy (public)

- **Head:** `<title>` = `metaTitle` from the JSON ("Business Trip Packing Checklist (Work Travel) | Gisti"); description = `metaDescription`; canonical with a trailing slash; `hreflang` en / hi / x-default; OG/Twitter; `theme-color` follows the theme.
- **Body order (crawlable without JS):** breadcrumbs → H1 (the long-tail query, e.g. "Business Trip Checklist") → intro with an internal link to the category → the list as a real `<ul>` with notes → HowTo steps → FAQ → related links. One H1 per page; H2 per block.
- **JSON-LD `@graph`:** WebPage · BreadcrumbList · ItemList (the items) · FAQPage · HowTo · WebSite · Organization (`sameAs`: Play listing, web app). Note: Google no longer shows HowTo rich results and limits FAQ rich results to a few site types. Keep both blocks for AI answer engines (GEO) and parity, but don't count on SERP features from them.
- **Brand disambiguation:** the visible copy says "Gisti — the AI checklist app" in the hero, the template aside and the footer, and the FAQ answers "Is Gisti related to GitHub Gist? No."
- **Language:** `/hi/` pages have `lang="hi"`, Devanagari H1, and `--font-sans` with Noto Sans Devanagari early in the stack.
- **Performance:** public pages ship no framework JS for reading. Hydrated islands only: ticks, copy/share, the tailor field, the menu. LCP element = the H1 text.

## 10. Motion
Panel open: translateX(16px → 0) + fade, 320 ms `cubic-bezier(0.2,0,0,1)`. Dialog: scale 0.96 → 1 + fade, 220 ms. Row complete: checkbox fill 140 ms, then the row collapses 320 ms after a 600 ms hold (time for Undo). Toast: slide up 220 ms. Effects never bounce. Reduced motion: no translate or scale.

## 11. Open decisions for the owner

> **Resolved (owner, 2026-11-18):** D1, D3, D4, D6, D7 accepted as recommended below; **D5 = Android-only** (no web checkout), against the recommendation. D2 and D8 concern the public zone and the app location, which are out of scope (see the scope change at the top).

- **D1 Palette:** web uses the shipped sand palette (Color.kt) / the older cream-white palette from the DS artifact. → **Sand** (one product across Android and web; re-sync the DS artifact after).
- **D2 Display face (public zone only):** system-ui as in the app / **Eczar** 600–800 (display serif, Latin + Devanagari, Google Fonts) for H1–H2 / Poppins 600 (geometric, Latin + Devanagari). → **Eczar for H1/H2 on public pages**, with system-ui everywhere else. SSR HTML removes the reflow argument behind "no bundled font", the face gives the marketing pages a voice the app doesn't need, and Devanagari is covered. Toggle `eczarDisplay` on the `Main` board.
- **D3 Sidebar tone:** chrome sand (same as the mobile bottom plate) / page tone with a hairline. → **Chrome sand.**
- **D4 Chat entry on desktop:** docked right panel + ⌘K door / command palette only / full page `/chat`. → **Docked panel + ⌘K.**
- **D5 Web checkout:** web billing (RevenueCat Web Billing or Stripe) so the upgrade completes in the browser / "Upgrade in the Android app" only (QR + Play link). → **Web billing**: web users who never install the Android app otherwise have no way to pay. Needs `@product-expert` on price parity.
- **D6 Enter in chat:** Enter sends, Shift+Enter adds a new line / ⌘Enter sends. → **Enter sends** (chat convention); Create-with-AI text fields use ⌘Enter.
- **D7 Gradient button contrast:** 18px Bold label (large text) / darker gradient start `#1565C0` / both. → **Both.**
- **D8 App location:** keep `app.gisti-ai.com` / move it to `gisti-ai.com/app`. → **Keep the subdomain** (robots, auth domain and cookies already set; no SEO value in the app).

## 12. Verification, reference, screenshot matrix, handoff

- **Verification:** not rendered in round 1. The brief forbids rendering and screenshots (the main agent publishes the canvas). The owner's canvas review is the first visual check. Before round 2, render every board at 390 / 768 / 1024 / 1440 + dark.
- **Reference frame:** none yet in raster form. The canvas boards are the reference; export PNGs after owner sign-off.
- **Screenshot matrix for the code expert (`screenshot-driven-ui`, Playwright):** widths 360, 390, 768, 1024, 1280, 1440, 1920 · light + dark · browser zoom 200% · `lang=hi`. Fragile data to test: the longest template title ("New Employee Onboarding Checklist", the hi version of "Wedding Planning Checklist"), a template with 20+ items and long notes, a project with 0 tasks and one with 200, an Inbox section with 99+ open tasks (count chip width), a 60-character task title in the row and the panel, 3 of 3 attachments, a chat reply with 6 chips plus Cancel, Create with AI with a 300-character URL, a 4-digit credits number, the sidebar with 30 projects (scroll).
- **Handoff → `@react-ui-expert`:** order: (1) `gisti-tokens.css` → Tailwind 4 `@theme` + theme switch; (2) public shell + Template page (the SEO core, all 81 × 2 languages from `data/checklists/*.json`); (3) Gallery hub + category; (4) Landing + Pricing; (5) app shell (sidebar/rail/plate) + Inbox; (6) project + details panel; (7) chat panel + ⌘K; (8) Create with AI + upgrade dialog. Behaviour and state (routes, panel stack, offline queue, credits) → `@feature-expert`-equivalent for web / main agent; billing → D5 first.
- **Pitfalls:** (a) the details panel and the chat share ONE right slot — opening a second docked panel squeezes main below 560 on 1280; (b) the Play badge must be a file in the repo, not a hotlink; (c) keep trailing-slash canonicals byte-identical to today, or indexed URLs reset.
