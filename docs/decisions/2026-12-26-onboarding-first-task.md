---
title: "Onboarding: the first screen is the person's own task"
summary: "One screen with the real task field and three AI tiles, then three short questions about that task: when to remind, the morning plan, a deal; the Android dialog comes only after the deal, and a refusal leads to the widget."
date: 2026-12-26
type: decision
modules: [feature/onboarding, feature/capture, feature/splash, core/datastore, composeApp]
keywords: [onboarding, FirstTaskStep, OnboardingPathController, MorningSummary, notification permission, ai_welcome, CaptureHandoffRepository, ShellLaunch, feature:capture, SpokenWords]
project: Checklists
---

# Onboarding: the first screen is the person's own task

**Статус:** In Progress

Built on the branch `worktree-night-polish-2026-12-26` at the owner's request to redo the onboarding. The owner has not seen it yet:
this record becomes final with the confirmation of the branch.

## Context

The onboarding of 2026-11-17 (`docs/designs/onboarding-steps-2026-11-17/`) opened with a showcase and three modes: Write, Attach, Talk.
A newcomer had to choose a way of working before having anything to work on.

## Decision

1. **One screen, and it is the real input.** A question, ready examples and the same task field that is used every day. An
   example fills the field together with its time; nothing is saved without Send.
2. **The task is saved locally in one write**, before the first question. No sign-in, no network, no AI credits.
3. **The AI is in sight, not in a sheet.** Three tiles stand on the first screen: photo or file, a big goal, voice. The example shows
   how a note becomes tasks with dates; it writes nothing.
4. **Three questions follow, each about the person's own task:** when to remind, whether to send the plan in the morning, and
   "Do we have a deal?" with exactly the answers just given. A question that has nothing to ask is skipped; two "No need" end the path
   without a deal. After an AI list the deal speaks only about its tasks with a date, and a list without dates opens at once.
5. **The Android dialog comes after "Deal", once.** The time of the task is stored before it, the plan is turned on after it.
   "Without notifications" keeps the dates and takes the alarms off.
6. **Someone who refuses is offered the widget**, through the install's only widget offer.
7. **Home does not ask again** what was answered here, and asks as a card what was skipped.
8. **The typed text is never lost.** Skip and sign-in carry it to the Inbox field through `ShellLaunch.OpenCapture`;
   `CaptureHandoffRepository` keeps a copy on disk until the field has shown it.
9. **What the person came with wins over onboarding.** A template link and a text shared from another app end it.
10. **The terms are one quiet line** on the first screen. The deal is about what the app does, not a legal document.
11. **The task field lives in `:feature:capture`**, shared by onboarding and the Inbox. There is no second, thinner field.

"No paywall in onboarding" and the Remote Config key `onboarding` stay as they were. `flow_version` is 3.

## Alternatives

- **Keep the showcase and put the field after it.** Rejected: it delays the only step that matters.
- **Create a sample list for everyone.** Rejected: it is someone else's list, the person has to clean it up.
- **Ask for the reminder time before saving.** Rejected: the question is easier once the task is safe.
- **Ask for the permission on the first screen.** Rejected: there is nothing to be notified about yet, and a refusal is hard to undo.
- **Hold a finger or sign to agree.** Rejected: one tap says the same, and holding is hard for some people.

## Consequences

- The step counts of the earlier flows cannot be compared with this one.
- A killed app opens on Home once the first task is stored: the questions left open come there as a card.
- In Hindi the dates of the example are words; the reading of an AI list knows Russian and English dates only.
- The iOS source set was not built. Exact alarms are asked for later, when a time is set, not in onboarding.

Specification: [onboarding path](../designs/onboarding-best-2026-12-26/SPEC.md), which replaces section 3 of
[first minutes](../designs/first-minutes-2026-12-25/SPEC.md).
