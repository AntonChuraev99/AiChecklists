---
title: "Play in-app review at three first-time milestones"
summary: "The native Play review card is requested once per milestone (first item, first AI answer on chat exit, first voice call), one per session, through the CSAT launcher."
date: 2026-12-11
type: decision
modules: [composeApp, core/common/api, feature/aichat]
keywords: [in-app review, play review, rating, milestone, csat, review prompt, ai_chat_closed]
project: Checklists
---

# Play in-app review at three first-time milestones

**Суть:** besides CSAT "Love it", `MilestoneReviewTrigger` (`composeApp/.../csat/MilestoneReviewTrigger.kt`) requests the Play review card once per `ReviewMilestone`: the first item the user adds, the first answered AI chat turn (fired on `ai_chat_closed`, never over the answer), and the first voice call with at least one turn. It listens to the analytics bus and sends through `CsatViewModel.requestMilestoneReview`, so there is still exactly one `InAppReviewLauncher`.

## Проблема / Контекст

Ratings came only from CSAT "Love it", which needs the survey's scored eligibility first, so few users ever reached the Play card. The owner asked (2026-12-11) to ask for a rating at early value moments to collect more ratings.

## Решение

- Signals are existing analytics events: `item_added_quick` / `weekly_item_added` / `inbox_quick_added`, `ai_chat_response_received` (answered outcomes only arm the moment), `voice_call_ended` with `turns >= 1`. New: `ai_chat_closed` (`source = dock | screen`, emitted from `App.kt`), `review_prompt_requested` / `review_prompt_completed` with `trigger`.
- Each milestone has a persisted done flag, written when the request is sent. At most one milestone request per process; a second moment in the same session stays armed for a later one.
- A request waiting out its delay is cancelled by `ai_chat_opened`, `paywall_shown` or `csat_shown`, so the card never covers those surfaces.
- Milestone completion logs `review_prompt_completed` only: no `csat_review_completed`, no thanks snackbar. A "Love it" tap while a milestone launch is outstanding does not send a second request — the one launch closes both.

## Почему именно так

- **Owner decisions:** once per install; the AI moment waits for chat exit so the card does not hide the answer.
- **One launcher:** concurrent Play calls already caused double completions (comment on `_reviewRequests` in `CsatViewModel.kt`).
- **One per session:** Play's quota is opaque; a second request minutes later would likely show nothing and burn the moment.
- **Accepted trade-off:** an early request spends the quota, so a later CSAT "Love it" may show no card; a launch that never reached Play (no Activity, web) still marks its moment.
