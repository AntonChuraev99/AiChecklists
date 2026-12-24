# DESIGN_SPEC — Home header: one pattern for the List and the desk (2026-12-10)

- **Platform:** Android (Compose Multiplatform, commonMain; Material 3 + "Soft & tactile" design system). The web and iOS get the same header without the view button (no desk there, owner decision 13).
- **Method:** native.
- **Screen / component:** the header of the first tab (Home). It has two views: the Inbox list (`InboxHeader` in `feature/home/src/commonMain/kotlin/com/antonchuraev/homesearchchecklist/feature/home/presentation/inbox/InboxScreen.kt`) and the desk (`DeskHeader` in `feature/home/src/commonMain/kotlin/com/antonchuraev/homesearchchecklist/feature/home/presentation/desk/ui/DeskChrome.kt`).
- **New names are proposals.** The spec introduces several new names, and none of them exist in code yet (не проверено — the code is written after the owner picks a variant):
  - composables `HomeHeader`, `HeaderDate`, `HomeViewButton`, `HomeOverflow`, `HomeHeaderUtilityRow`;
  - `CreditsChipSource.V2_DESK` / `v2_desk_credits_chip`;
  - strings `home_view_show_desk`, `home_view_show_list`, `home_header_date_min`.

  `PlainTooltip` is the Material 3 API (источник: androidx.compose.material3). `scrollWidth` / `clientWidth` are the DOM properties the prototype measured with (источник: board.html in the scratchpad). The 1.0× / 1.3× / 1.5× values are font scales, and the 112dp segment width was measured on the prototype (приблизительно).
- **Surface mode:** Operate. Rarely used controls get less room, and the page name gets more. Stock Material patterns, no new visual language.
- **Owner request (2026-12-10):** the list Home header carries the credits count, the view switch and the checklist settings. That is too many controls, and it is not convenient.
- **Input:** no FEATURE_SPEC. This is a layout change of existing controls. States come from the existing `InboxScreenState` (Loading / Error / Content) and `DeskScreenState` (Loading / Error / Content).

---

## 0. Control inventory (current build)

| # | Control | Where | What it does | Use | Must keep |
|---|---|---|---|---|---|
| 1 | Date line ("Thursday, Dec 10") | Inbox, above the title | Read-only | glance | yes (can shorten) |
| 2 | Page title (Inbox / project name) + open count ("6 tasks") | Inbox | Names the pager page. One line, ellipsis (owner decision 2026-11-16) | every visit | yes |
| 3 | Credits chip `CreditsToolbarAction` (`AppCreditsChip`) | Inbox, Calendar, Projects, Overview. **Not on the desk** | Balance, "Get More Credits" at zero, or "PRO n". A tap opens the paywall (source `v2_inbox_credits_chip`) or subscription status | glanced often, tapped rarely. It is the Home tab's paywall door (owner, 2026-08-13: «не могу найти где пейвол открыть с главного экрана») | **yes, visible on Home.** Do not move it into a menu |
| 4 | View switch `HomeViewToggle` (List / Home segment, 112 × 48dp) | Inbox and desk headers, only where the desk is supported | Switches Home between the list and the desk. The choice persists | rare (set once, survives a cold start) | yes |
| 5 | Display options (Tune icon) | Inbox | Opens `InboxDisplayOptionsSheet`: layout, completed tasks, sort | rare | yes |
| 6 | ⋮ "Project actions" | Inbox, project pages only | Menu: Open project, Rename, Delete project | occasional | yes |
| 7 | Desk ⋮ "More options" | Desk | Menu: Edit Home, Add widget, Home settings | occasional | yes |
| 8 | Desk headline ("4 things left today") | Desk | Read-only state line | every visit | yes |

**Measured on the prototype (Roboto, 375dp, project page "Groceries"):**
- At 1.0× with 80 credits, the trailing group takes 58 + 112 + 48 + 48 = 266dp. "Groceries" gets 85dp and shows as "Groc…".
- At 1.3× with 0 credits, the chip says "Get More Credits" and is 167dp wide. The trailing group (375dp) is wider than the 355dp row. The title gets **0dp**, the subtitle wraps one word per line, and **⋮ is pushed off the screen**, so Rename and Delete cannot be reached. This is the owner's own setup (375dp, 1.3×), and the zero-credit state is common for Free accounts. **P0.**
- Both Homes have different anatomies. On the desk the switch sits on the date row and the headline has its own row. On the Inbox it sits in the title row next to three other controls. The desk has no credits chip at all: with the desk selected, the Home tab has no paywall door, and new installs default to the desk. **P1.**

---

## Variants

The owner picks. Frames are in the scratchpad (throwaway HTML prototype, Roboto, values from `Color.kt` / `Type.kt`):

| id | What changes | Frames | Recommendation |
|---|---|---|---|
| current | Baseline: red dashed outline = text cut or control pushed off-screen | `<scratchpad>\inbox-header-design\ihd-00-current.png` | — |
| **A — utility row** | Both Homes: **row 1 = date · credits · one view icon · one ⋮**. Display options moves into ⋮. The page title or headline gets a full-width row 2 | `…\inbox-header-design\ihd-A-utility-row.png`, edge cases `…\inbox-header-design\ihd-A-edge-cases.png` | **Recommended** |
| B — heading tabs | Row 1 = date · credits · ⋮. "Home  List" heading tabs take the title's place. The page name or desk headline becomes the line under them | `…\inbox-header-design\ihd-B-heading-tabs.png` | no |
| C — one menu | Row 1 = date · credits · ⋮. The view switch becomes the top "View" group inside ⋮ | `…\inbox-header-design\ihd-C-one-menu.png` | no |

(`…` = `<scratchpad>`: the design session's temporary folder. The frames are not published from `docs/`, because binaries stay out of the repo. The main agent hands them to the owner through `design-picker`.)

**Why A**
- **Fewer controls.** It has 4 tap targets per header instead of 5 (Inbox) and adds no new ones.
- **The title gets its own row.** "Groceries" is never crushed. Long names still ellipsize on one line (owner decision 2026-11-16).
- **Both Homes share one row 1, and the desk gains the paywall door.**
- **The segment cannot survive a 0-credit header, but the icon can.**
  - At 320dp, 1.3×, RU, the row has 288dp. "Получить кредиты" (188) + segment (112) + ⋮ (48) = 348dp, which overflows.
  - With a 48dp icon the row needs 188 + 4 + 48 + 48 = 288dp and fits exactly. The date steps down to nothing (see the date ladder).
- **The toggle reads the same in both views.** One button, always in the same slot, always showing the other view's glyph. This is the Google Keep list ⇄ grid convention.

**Why not B**
- It puts two rows of tabs on top of each other: "Home | List", then the project chips "Inbox · Groceries · Trip". Users have to work out which row switches what (P1).
- It demotes the page name to a 14sp line, although `AppPageChipRow` relies on "the full title is in the page headline above".
- It demotes the desk headline the same way.
- On web/iOS, where there is no desk, the header changes its anatomy entirely.
- It is the tallest header: 130dp at 1.0×, against 112dp for A.

**Why not C**
- Switching views takes two taps, and the desk becomes invisible to people on the list. The desk is the epic's flagship, so discoverability matters.
- The Inbox ⋮ on a project page grows to 6 items in 3 groups.
- The header is cleanest, but cleanliness is paid for by hiding the mode.

**Rejected without a frame**
- *Credits moved into ⋮, the Overview tab or the Ask Gisti plate.* The chip is the Home tab's paywall door, and burying it would re-create the 2026-08-13 defect. The Ask plate and nav bar are bottom chrome: those decisions are closed (redesign B ADR `docs/decisions/2026-10-16-redesign-b-soft-tactile.md`; bottom-chrome items closed by the owner 2026-11-19). Chat already shows credits inside its input (same ADR).
- *A shorter "Get credits" label only on Home.* `credits_get_more` is shared by four tabs and chat. A Home-only label splits one component into two vocabularies, and A fits without it.

---

## 1. Structure (variant A)

```
HomeHeader (shared by InboxHeader and DeskHeader)
Column(fillMaxWidth, adaptiveContentWidth on the Inbox as today)
├─ Row 1 "utility row": Row(fillMaxWidth, heightIn(min = 48.dp), verticalAlignment = CenterVertically)
│     padding(start = AppDimens.ScreenPaddingHorizontal, end = AppDimens.SpacingXs)
│   ├─ HeaderDate: weight(1f), the ladder in §1.1, never an ellipsis
│   ├─ CreditsToolbarAction(source)            // Inbox: V2_INBOX · desk: NEW V2_DESK
│   ├─ Spacer(AppDimens.SpacingXs)
│   ├─ HomeViewButton (48dp IconButton)       // only when the desk is supported (onShowDesk / onShowList non-null)
│   └─ HomeOverflow ⋮ (48dp IconButton + DropdownMenu)
└─ Row 2 "title"
    ├─ Inbox: Column(padding(start = ScreenPaddingHorizontal, end = SpacingMd))
    │     Title: headlineLarge, onSurface, maxLines 1, Ellipsis, semantics { heading() }
    │     Subtitle: bodyMedium, onSurfaceVariant ("6 tasks", open tasks only, as today)
    │     bottom padding SpacingSm
    └─ Desk: headline as today (headlineMedium SemiBold, 1 line; 2 lines at fontScale > 1.3), padding end SpacingMd, bottom SpacingMd
```

Below the header nothing changes: Inbox → `AppPageChipRow` → pager; desk → `DeskGrid`. The Inbox header stays fixed above the pager. The desk header still scrolls with the tiles.

### 1.1 Date ladder (row 1)

- Take the first form that fits the width `weight(1f)` leaves:
  1. `"Thu, Dec 10"`: the desk's existing short form (`deskHeaderDate`). It replaces the Inbox's long "Thursday, Dec 10", so both Homes show one format.
  2. `"Dec 10"`: month + day, from a new string.
  3. Nothing: an empty slot, so the trailing group stays right-aligned.
- Never an ellipsis: "Thu, De…" reads as broken.
- Measured:
  - 375dp at 1.3× with 0 credits → form 2.
  - 320dp RU at 1.3× with 0 credits → form 3.
  - Every other frame → form 1.

---

## 2. Components

| Element | Project component | Tokens | States |
|---|---|---|---|
| Header date | `Text` (existing date formatting; ladder picks the form) | `bodyMedium` + `FontWeight.Medium`, `onSurfaceVariant` | form 1 / 2 / hidden by width |
| Credits | `CreditsToolbarAction` → `AppCreditsChip`, **unchanged** | `primaryContainer` / `onPrimaryContainer`, CTA `primary` / `onPrimary`, pill | count · "Get More Credits" · "PRO n". Present in Loading and Error too (as today on the Inbox) |
| View button | M3 `IconButton` (48dp), icon 24dp | icon `onSurfaceVariant`, pressed state = M3 ripple | Inbox: `Icons.Outlined.GridView` → shows the desk · desk: `Icons.AutoMirrored.Outlined.List` → shows the list. Hidden when the desk is unsupported |
| Overflow | M3 `IconButton` + `DropdownMenu` / `DropdownMenuItem` (same calls as `InboxToolbarActions` / `DeskOverflowMenu` today) | icon `onSurfaceVariant`; destructive item `error` text + icon | Inbox: shown only with content (as today). Desk: shown in every state (as today) |
| Inbox title / subtitle | existing `InboxHeader` texts | `headlineLarge` / `bodyMedium` | as today |
| Desk headline | existing `DeskHeader` text | `headlineMedium` SemiBold | as today |

**Merged Inbox ⋮ menu (order):**
1. **Display options** (`Icons.Outlined.Tune`) → `OnDisplayOptionsClick`, which opens the existing sheet. It is always present and always first, so it keeps its place on every page.
2. Divider (`outlineVariant`), only on project pages.
3. Open project (`OpenInNew`) → `OnOpenCurrentChecklist`.
4. Rename (`Edit`) → `OnRenameChecklistClick`.
5. Delete project (`Delete`, `error`) → `OnDeleteChecklistClick`.

On the system Inbox page the menu has one item, Display options. This keeps one meaning for ⋮ on every page, instead of showing Tune on one page and ⋮ on the next.

**Desk ⋮ menu:** unchanged (Edit Home, Add widget, Home settings).

**What moves where (nothing removed):**
- Tune → first item of ⋮.
- The 112dp segment → a 48dp icon button in the same row slot on both Homes.
- Credits → also on the desk.
- The Inbox date → row 1, short form.
- The Inbox title → its own row.

## 3. Tokens

- **Colour (roles only):**
  - page `background`;
  - date and icons `onSurfaceVariant`;
  - title `onSurface`;
  - credits chip roles as in `AppCreditsChip`;
  - menu: M3 `DropdownMenu` defaults, as the two menus use today;
  - Delete: `colorScheme.error`.
- **No new colour, no hex.**
- **Type:** `bodyMedium` Medium (date) · `headlineLarge` (Inbox title) · `headlineMedium` SemiBold (desk headline) · `bodyMedium` (subtitle) · `labelMedium` (chip, inside the component).
- **Spacing:** `AppDimens.ScreenPaddingHorizontal` start, `SpacingXs` end and between the chip and the view button, `SpacingSm` / `SpacingMd` below row 2.
- **Size:** 48dp rows and buttons (existing literals in both headers; there is no `AppDimens` token for 48, the nearest is M3 `minimumInteractiveComponentSize`).

## 4. States

| State | Inbox (list) | Desk |
|---|---|---|
| Loading | Row 1: date · credits · view button (no ⋮, it needs content, as today). Row 2: the fallback title "Inbox", no subtitle. Skeleton below | Row 1: date · credits · view button · ⋮ (Add widget, Home settings; Edit Home absent, as today). No headline. Skeleton tiles |
| Error | Row 1 as in Loading. Row 2 "Inbox". `InboxErrorState` below | Row 1 as in Loading. `EmptyState` error below |
| Empty | Row 1 full. Title "Inbox", subtitle "0 tasks". Empty-start card | Row 1 full. Headline "Nothing planned". Desk empty state |
| Content | Row 1 full. Page title + open count | Row 1 full. State headline |
| 0 credits | Chip shows "Get More Credits". Date drops to "Dec 10", or to nothing on narrow windows | same |
| Premium | Chip shows "PRO n" (116dp at 1.5×). Fits with the full date at 375dp | same |
| Transient list ("N more today" / desk add flow) | Same header. The view button (grid) returns to the desk, as the List segment did. Back also returns (unchanged `HomeViewHolder` logic) | — |
| Web / iOS | No view button. Row 1 = date · credits · ⋮ | n/a |

## 5. Copy

New strings in `core/designsystem` `strings.xml` (EN / RU / HI). Write them literally, no `\'`.

| Key (suggested) | EN | RU | HI (localization review) |
|---|---|---|---|
| `home_view_show_desk` (a11y label + tooltip of the Inbox's view button) | Switch to Home | Показать главную | होम दिखाएँ |
| `home_view_show_list` (desk's view button) | Switch to list | Показать список | सूची दिखाएँ |
| `home_header_date_min` (ladder form 2) | `%1$s %2$d` → "Dec 10" | `%2$d %1$s` → "10 дек." | follow `inbox_header_date`'s HI order |

Reused strings:
- `desk_overflow_a11y` "More options": the content description of **both** ⋮ buttons. It replaces `inbox_list_actions` "Project actions" on the Inbox, because the menu is no longer only project actions.
- `inbox_display_options`, `inbox_open_project_action`, `checklist_rename`, `inbox_project_delete`, the desk overflow strings, and `credits_*`: all unchanged.
- `desk_view_toggle_a11y` / `desk_view_list` / `desk_view_home` become unused once the segment goes. Delete them only if no other caller remains (grep first).

## 6. Flow

- View button tap → existing callbacks: Inbox `onShowDesk()`, desk `onIntent(DeskIntent.SetHomeView(HomeView.Inbox))`.
- Analytics `HomeViewSwitchEntry` keeps its values. Rename none (wire values).
- Inbox ⋮ tap → `OnListMenuOpen`. ⋮ now exists on the system Inbox page too, so the ViewModel must accept `OnListMenuOpen` there. Today the button is hidden by `showListMenu = !isInbox`; check that the reducer does not guard it.
- "Display options" → dismiss the menu, then `OnDisplayOptionsClick`. **Owner: `@feature-expert`**, if the reducer needs the menu closed in the same intent.
- Desk credits chip → `CreditsToolbarAction(source = CreditsChipSource.V2_DESK)`. This is a **new** wire value `"v2_desk_credits_chip"`: add it, never rename an existing one. Pass it like the other four in `App.kt` / `HomeTabRoute`. **Owner: `@feature-expert`.**

## 7. Accessibility

- **Touch targets:** every control is ≥ 48dp. The chip sits in a 48dp row; its visual height is 28dp, as on the other tabs today.
- **View button:**
  - `Role.Button`, with a label that names the action ("Switch to Home" / "Switch to list"), not the state.
  - The radio-group semantics of the old segment go away because there is no group any more.
  - Add an M3 `TooltipBox` + `PlainTooltip` with the same text on long press, so a sighted user can check an icon they do not recognise. This is optional if the project has no tooltip use yet; the content description is mandatory.
- **Title:** stays `heading()`. The full name stays in its semantics when it is ellipsized.
- **Focus / TalkBack order:** date → credits → view → ⋮ → title → subtitle.
  - The title is the heading but comes after row 1. This matches the desk today and the reading order on screen.
  - If TalkBack users should land on the heading first, use `traversalIndex`. That is a compose-expert call; no change is required.
- **Contrast:** all roles are existing measured pairs (`onSurfaceVariant` on page ≥ 5.78:1, `Color.kt` header comment). The chip is unchanged.

## 8. Adaptive

- **Compact:** as specified.
- **Medium / Expanded:**
  - The Inbox header keeps `adaptiveContentWidth` (720dp cap).
  - The same two rows apply. Keep the icon there too, not the segment: one control per meaning across window sizes.
  - The desk column is capped by its own 560dp layout.
- **Font scale:**
  - Row 1 never wraps. The date ladder absorbs the pressure.
  - Row 2 Inbox title: 1 line. Desk headline: 2 lines above 1.3×, as today.
- **Header height cost:** the Inbox header grows by about 16dp at 1.0× (96 → 112dp measured), because the title now has its own row.
  - This is accepted in exchange for a title that is never crushed.
  - The desk header height does not change (98dp).

## 9. Motion

None new. The menu and the sheet use M3 defaults. The view switch keeps today's transition between the two Homes, whatever `HomeTabRoute` does.

---

## Проверка

- **Prototype:** throwaway HTML `<scratchpad>\inbox-header-design\board.html`.
  - Roboto (Google Fonts), values from `Color.kt` / `Type.kt`. fontScale is simulated by scaling sp only, so icons and dp do not scale.
  - Rendered with Playwright at CSS scale.
- **Measured:** every frame was checked by script for text cut (`scrollWidth > clientWidth`) and for controls right of the frame edge.
- **Frames (all opened and looked at):**
  - `…\inbox-header-design\ihd-00-current.png`:
    - the current build reproduces the defect. At 1.0× the title shows "Groc…".
    - At 1.3× with 0 credits the title is 0dp wide, "6 / tasks" wraps, and ⋮ sits off-screen.
    - At 1.3× with 80 credits the title shows "Gr…".
  - `…\inbox-header-design\ihd-A-utility-row.png`:
    - no cut at 1.0× or 1.3×, with 80 or 0 credits;
    - desk row 1 matches the Inbox;
    - the merged menu is readable at 1.3×.
  - `…\inbox-header-design\ihd-A-edge-cases.png`:
    - 320dp RU 1.3× with 0 credits on the Inbox and the desk: the date drops, nothing else is cut.
    - 375dp 1.5× PRO with a long project name: the title ellipsizes on one line, by design.
    - Dark 1.3× with 0 credits on a one-page Inbox: no chips row, no cut.
  - `…\inbox-header-design\ihd-B-heading-tabs.png` and `…\inbox-header-design\ihd-C-one-menu.png`: no cut. The B and C findings are in "Variants".
- **Fixed during the cycle:**
  - the date in A first ellipsized ("Thu, De…") at 1.3× with 0 credits, so the date ladder (§1.1) was added;
  - mock-only artefacts: row dividers and caption alignment.
- **Not proven by these frames:** real Compose rendering. The compose-expert's screenshot matrix is the proof (see "Screenshot matrix").

## Критика

- **Nielsen** (0–4; error recovery and help are n/a):
  - Current: 20/32 (visibility 3 · match 3 · control 3 · consistency 2 · prevention 3 · recognition 3 · flexibility 2 · minimalist 1).
  - A: 25/32 (3 · 3 · 3 · 4 · 3 · 3 · 3 · 3).
- **Cognitive load:**
  - Current fails 3 of 8: 5 equal-weight targets at one point, a crushed title, two ways in to "settings".
  - A fails 1 of 8: an icon whose meaning has to be learned once.
- **Fixed P0/P1 (by choosing A):**
  - P0: the 0-credit header pushes ⋮ off-screen and crushes the title to 0dp.
  - P1: the title is ellipsized at the default font scale.
  - P1: the desk Home has no paywall door.
  - P1: the two Homes have different header anatomies.
- **Remaining P2/P3:**
  - P2: an icon-only view switch explains itself less than the labelled segment did. Mitigated by the action label and the tooltip. If the owner disagrees, B is the explicit alternative.
  - P3: the one-item ⋮ on the system Inbox page adds a tap to reach Display options, which is a rarely used setting.
  - P3: the date disappears at 320dp, 1.3× with 0 credits (by design, never ellipsized).
  - P3: the Inbox header is about 16dp taller.
- **Edge data (break-ui):** 0 credits EN/RU · PRO · 1.5× · 320dp · long project name · one-page Inbox · dark. Results are in "Проверка", and nothing is open.

## Эталон

`<scratchpad>\inbox-header-design\ihd-A-utility-row.png` (scratchpad: copy it next to the compose-expert's goldens if it must outlive the session; binaries are not published from `docs/`).

## Скриншот-матрица (for the compose-expert)

- **Inbox header:**
  - widths 320 / 375 / 412dp × fontScale 1.0 / 1.3 / 1.5;
  - credits 80 / 0 (CTA) / PRO, in EN and RU;
  - project page with a long name, and a one-page Inbox;
  - ⋮ menu open on a project page;
  - Loading and Error;
  - one dark frame.
- **Desk header:** the same widths and scales, with 0 credits in RU at 320dp.
- **Pass criterion:** no node of row 1 extends past the header's right edge, and the title is never ellipsized below "Groceries" at 375dp, 1.3×.

## Для код-эксперта (handoff)

- **Target agents:**
  - `@compose-expert`: layout, both headers, screenshots.
  - `@feature-expert`: the new `CreditsChipSource.V2_DESK` and its wiring, and the reducer check that `OnListMenuOpen` / `OnDisplayOptionsClick` are allowed on the system Inbox page.
- **Files:**
  - `feature/home/.../presentation/inbox/InboxScreen.kt`: `InboxHeader`, `InboxToolbarActions`.
  - `feature/home/src/commonMain/kotlin/com/antonchuraev/homesearchchecklist/feature/home/presentation/desk/ui/DeskChrome.kt`: `DeskHeader`, `HomeViewToggle` → `HomeViewButton`, `DeskOverflowMenu`.
  - `feature/paywall/src/commonMain/kotlin/com/antonchuraev/homesearchchecklist/feature/paywall/presentation/components/CreditsToolbarAction.kt`: the new source constant.
  - `strings.xml` × 3.
- **Reuse:** `CreditsToolbarAction`, `AppCreditsChip`, M3 `IconButton` / `DropdownMenu` as the two menus use them today, `deskHeaderDate`.
  - Prefer one shared row-1 composable (`HomeHeaderUtilityRow(date, creditsSource, viewButton, overflow)`) in `desk/ui/` or a shared `home/ui/` file, so the two Homes cannot drift again.
- **Order:**
  1. Shared row 1 with the date ladder.
  2. Inbox: move the title to row 2 and merge Tune into ⋮.
  3. Desk: row 1 with the credits chip.
  4. Remove the segment.
  5. Screenshot matrix.
- **Traps:**
  1. **The date ladder must be measured, not guessed.** Choose the form from the width `weight(1f)` actually gives, with a `TextMeasurer` against the incoming constraints. Neither a font-scale threshold nor a frame-late `onTextLayout` swap works: one is wrong on narrow windows, the other flickers.
  2. **Test tags are a contract:**
     - `tests/device-flows/desk-home-smoke.sh`, `_analyze-common.sh` and `DeskTestTagsTest` find the view by `desk_view_toggle_home` / `desk_view_toggle_list`. `_analyze-common.sh` also reads the CHECKED state of the home segment and assumes "no credits node" on the desk.
     - Keep the tag on the button by its *target*: the Inbox's button keeps `desk_view_toggle_home`, the desk's keeps `desk_view_toggle_list`. Keep `desk_more_options` on the desk ⋮.
     - Detect the current view by which tag exists, not by CHECKED.
     - This changes the scripts and `DeskTestTagsTest` (it asserts both tags on the desk). That is a spec change of an existing test, so name it to the owner. It is not a silent edit.
  3. ⋮ on the system Inbox page is new. Its `DropdownMenu` must anchor on its own `Box`, as `InboxToolbarActions` does today, or the popup opens at the bar's top-start.

## Open questions for the owner

1. Should the desk carry the credits chip? The recommendation is yes, because with the desk as the new default Home, today's build has no paywall door on the Home tab. The desk design deliberately had no sparkle; the chip would be its only one.
2. Is an icon-only view switch acceptable (A), or do you want the labelled tabs of B? The trade-off: B makes two rows of tabs on the list.
