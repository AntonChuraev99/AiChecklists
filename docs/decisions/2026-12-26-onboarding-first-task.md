---
title: "Onboarding: the first screen is the person's own task"
summary: "One screen with a question, three examples and the real task field replaces the showcase with three modes; every other start moved to a sheet; the text is never lost on the way out."
date: 2026-12-26
type: decision
modules: [feature/onboarding, feature/capture, feature/splash, core/datastore, composeApp]
keywords: [onboarding, FirstTaskStep, ai_welcome, CaptureHandoffRepository, ShellLaunch, feature:capture, SpokenWords]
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

1. **One screen, and it is the real input.** A question, three ready examples and the same task field that is used every day. An
   example fills the field together with its time; nothing is saved without Send.
2. **The task is saved locally in one write** and the Inbox list opens with it. No sign-in, no network, no AI credits.
3. **No way in is removed.** Write, Attach, Talk, the call and the sample stand in the sheet "Start with a photo, file or chat".
4. **The typed text is never lost.** Skip and sign-in carry it to the Inbox field through `ShellLaunch.OpenCapture`;
   `CaptureHandoffRepository` keeps a copy on disk until the field has shown it.
5. **What the person came with wins over onboarding.** A template link and a text shared from another app end it.
6. **The task field lives in `:feature:capture`**, shared by onboarding and the Inbox. There is no second, thinner field.

"No paywall in onboarding" and the Remote Config key `onboarding` stay as they were. `flow_version` tells the two flows apart.

## Alternatives

- **Keep the showcase and put the field after it.** Rejected: it delays the only step that matters.
- **Create a sample list for everyone.** Rejected: it is someone else's list, the person has to clean it up.
- **Ask for the reminder time before saving.** Rejected: the question is easier once the task is safe. The question itself is the next
  slice of the specification and is not built yet.

## Consequences

- The step counts of the old flow cannot be compared with the new one.
- The typed text does not travel into the sample and into the person's own file.
- Not seen on a device yet; the iOS source set was not built.

Specification: [first minutes](../designs/first-minutes-2026-12-25/SPEC.md), section 3.
