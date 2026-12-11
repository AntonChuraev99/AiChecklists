# Milestone-triggered Play in-app review

**Статус:** Done
**Дата старта:** 2026-12-11
**Start SHA:** a4854899
**Project:** Checklists
**Тип:** feature
**Затронутые модули:** composeApp (csat), core/common/api (AnalyticsEvents), feature/aichat (chat exit signal)

## Цель (продуктовая)

Collect more Google Play ratings. Request the native in-app review card at three value moments, not only via the CSAT "Love it" path:
- first checklist item the user adds;
- first AI chat answer — the card is requested when the user leaves the chat, not over the answer being read;
- first voice call with the AI that had at least one answered turn.

Owner decisions (2026-12-11): each moment fires once in the user's lifetime; the AI moment waits for chat exit.

## Технический план

- New trigger class in `composeApp/.../csat/` observing the existing analytics bus (same pattern as `CsatManager.startObserving`) — no edits inside the item / voice-call features.
- Per-moment "done" flag in `AppDatastore`, set when the request is sent; at most one milestone request per app session, so a second moment in the same session stays armed instead of being burnt against Play's quota.
- One launcher only: milestone requests go through `CsatViewModel`'s existing review channel; the VM remembers which kind is pending. Milestone completion shows no thanks snackbar and logs its own event.
- Analytics: `review_prompt_requested` / `review_prompt_completed` with `trigger`.
- Accepted risk: an early milestone request spends the Play quota, so a later CSAT "Love it" may show no card.

## Лог итераций

### Итерация 1 — 2026-12-11 — feature-expert: `MilestoneReviewTrigger` + `CsatViewModel` milestone path + `ai_chat_closed` (dock + screen, emitted from App.kt) → composeApp host tests and aichat host tests green, wasmJs compile + `:androidApp:assembleDebug` (Gradle task) build. Deviations from plan: AI moment arms on every answered outcome (`ChatViewModel.ANSWERED_OUTCOMES`); a pending request is cancelled by `ai_chat_opened` / `paywall_shown` / `csat_shown` during its delay (the out-of-credits CTA leaves the chat straight into the paywall).

### Итерация 2 — 2026-12-11 — main (review fix): diff review found a second Play call when "Love it" is tapped after the launcher already took a milestone request → red test `loveItAfterLauncherTookMilestoneRequest_sendsNoSecondRequest`, Love-it branch skips `trySend` while `pendingMilestone != null` → CSAT suites green.

## Выводы

- Shipped as planned; decision record: `docs/decisions/2026-12-11-milestone-in-app-review-prompt.md`.
- Not verified on a device: the Play card does not render in debug/sideloaded builds, so the real card is checkable only on an internal-testing track; debug proves only the `review_prompt_requested` / `review_prompt_completed` / `ai_chat_closed` events in logcat.
- Left open (reviewer's optional notes, not fixed): the CSAT auto-show can still appear a few seconds after a milestone card; no platform gate, so web also emits `review_prompt_requested` with `not_shown`.
