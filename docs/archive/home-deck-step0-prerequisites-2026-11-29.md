# Home Deck — Step 0 prerequisites (a–f)

**Статус:** Done
**Дата старта:** 2026-11-29
**Start SHA:** fbebc15e
**Project:** Checklists
**Тип:** refactor
**Затронутые модули:** composeApp (navigation shell, widget), feature/home, feature/aichat/impl, core/designsystem

## Цель (продуктовая)

Prepare the ground for Home Deck (the widget desk that becomes the default Home for new installs) without changing anything users see today. Every reusable piece the desk needs is lifted out of its current owner, so the desk reuses v1 components instead of writing thinner twins. Spec: `docs/designs/home-desk-2026-11-27/DESIGN_SPEC.md` §13 Handoff; concept doc: `docs/brainstorms/2026-11-27-home-desktop-widgets-concepts.md`.

Owner decisions (2026-11-29): Step 0 ships as one PR; v1 covers standard (free) widgets only; AI widgets, the `core/genui` lift and the generator come later; the specs ride in this PR.

## Технический план

- (a) Shell contract `bottomChromeOverride`: a hosted screen can replace or hide the shell's bottom plate and read its height (today `V2SplitNavigationBar` is private). With no override the shell renders exactly as before. — @feature-expert
- (b) Lift `ItemDetailsSheet` + `ItemDetailsSheetRow` out of `ChecklistDetailScreen.kt` into their own file in feature/home, as a pure move. — @feature-expert
- (c) Move `OutOfCreditsBanner` + `OutOfCreditsBannerState` to core/designsystem; add `style = Inline` (one row, "Premium" CTA). Chat wiring (`ctaIntent`, `analyticsVariant`) stays in feature/aichat. — @compose-expert
- (d) `AppProgressRing(completeColor)`, default unchanged; existing baselines are the before/after proof. — @compose-expert
- (e) Desk Today summary / headline as a pure function (§1.4 headline + evening rule, §3.1 counts). — @feature-expert
- (f) `GistiGlanceColors`: static Glance `ColorProviders` from the warm B palette, mirrored from `Color.kt` by a parity test. — @android-platform-expert

Out of scope: the desk screen itself, widget catalog, Glance receivers, AI widgets.

## Лог итераций

### Итерация 1 — 2026-11-29 — android-platform-expert: (f) `GistiGlanceColors` (core `glance` `colorProviders`, all 27 roles from `LightColorScheme`/`DarkColorScheme`, separate `track`) + `GistiGlanceColorsTest` → 4/4 green, `./gradlew androidApp:assembleDebug` OK

Spec §5.4 "background `#FFFDF9`" is the card colour (`surfaceContainerLowest`), not the app `background` (`#F4EFE7`); the widget background maps to the card colour (dark: `surfaceContainerLow`, as `AppSurface.card()`). `track` `#EFE9DF` = `surfaceContainer`, outside `ColorProviders` (Glance has no such role). `glance-material3` not added: it would need a new dependency and copies roles 1:1, so the background could not be the card colour. Open for the widget phase: a dynamic-colour rule for `track`; the "Match wallpaper" setting is not stored yet.

### Итерация 2 — 2026-11-29 — compose-expert: (d) `AppProgressRing(completeColor)` + (c) banner → `core/designsystem/.../components/credits/`, `OutOfCreditsBannerStyle.Inline(subject, cost, balance)` → designsystem 207 / aichat 714 / dock 11 verify green, every existing golden unchanged, 14 new goldens

Inline: the caller passes the localised subject and the numbers from `CreditsConfigProvider`; the component owns the wording (plurals, "Premium" not "Pro"). Free → Premium CTA through the same `onCtaClick`; Premium → refill info, no CTA; Guest → sign-in. `OutOfCreditsBannerCard` and `shakeOffsetDp` became public, because the existing chat tests call them and could only take import changes. `ctaIntent` / `analyticsVariant` stay in feature/aichat (`OutOfCreditsBannerCta.kt`, `OutOfCreditsBannerAnalytics.kt`). Risk for the desk layout: at fontScale 1.5 a long subject grows the row to 2–3 lines plus a button row.

### Итерация 3 — 2026-11-29 — feature-expert: (a) `BottomChrome {Hidden; Replace}` + `BottomChromeOverrideState` (stack, last wins, `plateHeight`) wired into `V2NavigationShell` · (b) `ItemDetailsSheet` → `presentation/itemsheet/` (pure move, checked line-by-line by the main agent) · (e) `deskTodaySummary` + `deskDayBuckets` on the Inbox due rule → 26 new tests green, navigation verify 145/145 unchanged

Decisions to carry into the feature SPEC: 18:00 counts as evening; the evening switch needs ≥ 1 undone item tomorrow; `done`/`total` always count today; overdue items from earlier days are outside Today; Medium/Expanded ignore the override (the desk needs an inline edit bar there). The spec's "bottom padding = plate height + 16dp" would reserve the plate twice — the shell content slot already ends at the plate top, so the desk needs only its own 16dp gap. The contract first landed in feature/home; the main agent sent it to core/designsystem (a shell-wide mechanism must not live in a feature). Pre-existing red, unrelated: `CaptureDockShoulderTest` — `inboxCaptureDock_shortWindow_light_dockIsBrightAndShoulderIsTheDimmedPage` and `inboxCaptureDock_shortWindow_dark_dockIsBrightAndShoulderIsTheDimmedPage` — fail on clean `fbebc15e` too.

### Итерация 4 — 2026-11-29 — compose-expert: bottom-chrome contract moved feature/home → `core/designsystem/.../desingsystem/chrome/` (+ `commonTest` `libs.kotlin.test` in `core/designsystem/build.gradle.kts`) → 9/9 green, navigation verify unchanged

### Итерация 5 — 2026-11-29 — mobile-tester: emulator Pixel_9, v2 plate · ItemDetailsSheet (detail + Inbox) · header ring · chat banner → PASS; flow `tests/device-flows/step0-regression.sh` green twice

The banner itself was not seen live: the emulator wallet holds credits, and draining it would cost server AI calls. It is covered by the JVM goldens.

## Выводы

All six prerequisites are in, with no user-visible change: every existing golden verified unchanged (designsystem, aichat, composeApp navigation and chat dock), and the emulator pass found no regression.

**Carry into the desk feature SPEC** (the gate review surfaced the first two; nothing here is implemented):
- §3.1 "the last one completed stays struck through for 1 h" is not in `deskTodaySummary` — done items are never rows. It cannot be built yet: the item model has no completion timestamp (source: gate Spec review, search of `feature/checklist/src/commonMain/.../domain/model`). The SPEC must either add that field (Room migration + sync) or drop the rule.
- With the hero on Tomorrow, `overflowCount` counts tomorrow's items, while the spec copy says "%d more today" — the UI needs a separate string.
- The rules decided in iteration 3 (18:00 is evening, overdue items outside Today, `done`/`total` always today) still need the owner's confirmation in the SPEC.
- The shell override is Compact-only; on Medium/Expanded the desk edit bar must render inside the screen.
- "Bottom padding = plate height + 16dp" in the spec would reserve the plate twice — the desk adds only its own 16dp.
- Glance: `track` needs a rule for dynamic colour; the "Match wallpaper" setting is not stored yet.

**Unrelated reds found on the way:**
- `CaptureDockShoulderTest` (2 tests) fails on clean master.
- `wasmJsTest` fails project-wide in the Compose plugin's wasmJs UI-test configuration check (источник: `./gradlew :core:designsystem:wasmJsTest` and `:feature:home:wasmJsTest` output, 2026-11-29), because the wasmJs targets declare no `binaries.executable()` (CMP-4906). CI runs neither.
