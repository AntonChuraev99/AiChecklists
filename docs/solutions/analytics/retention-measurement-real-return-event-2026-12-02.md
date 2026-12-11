# Measuring real retention in Amplitude: return = a foreground event, not `_active`

**Date:** 2026-12-02 · **Category:** analytics / measurement
**Figures:** none here by design (public repo). The measured baseline, benchmarks and targets live in the gitignored `docs/reports/retention-real-baseline-2026-12-02.md` (local-only, absent from git by design).

## Problem

Retention built on Amplitude's default "any active event" (`_active`) counted people who never opened the app. Two independent sources made a user "active" on a day they did not use Gisti:

1. **Background events.** Push delivery, push permission state, comeback scheduling, recurring-reminder firing and install attribution are sent through `AnalyticsTracker.eventOutOfSession`. Out-of-session stops them from minting a `session_start`, but Amplitude still treats every event not flagged *Inactive* as user activity.
2. **Phantom sessions from old app versions.** `[Amplitude] Start Session` is itself an *active* event. Installs that never updated past the versions that predate the out-of-session fix (1.20.0 and earlier) still wake a background process, open a session and send nothing else. A user can show a session on a day without seeing a single screen.

## What was done

- The background event names were marked **Inactive** in Amplitude (Data → Events → Activity: Inactive, category "Background (inactive)"). The flag is per event name, lives outside the code and applies retroactively — every `_active`/DAU/retention series before 2026-12-02 is not comparable with one after it.
- The KDoc of `AnalyticsTracker.eventOutOfSession` now says every new name sent through it must be marked Inactive too.
- Retention is cross-checked against events that only fire with a visible UI.

## How to measure retention now

- **Start event:** `_new` (New User), segment `platform = Android` and `device_type is not (none)` (strips emulators and test devices; Amplitude user property, источник: Amplitude project taxonomy).
- **Return event:** `screen_view`. Cross-check with `nav_shell_shown` (shell mounted, `App.kt`) and `app_update_check_started` (foreground update check, `AppUpdateController`). These three come from unrelated code paths; when they agree on the same returner count, that count is real. `_active` and `session_start` disagree with them upward — do not use either as the return event.
- **Prefer unbounded ("on day N or later") over N-day ("exactly day N")** while the cohort is a few hundred users: exact-day cells for D7/D30 rest on one or two people and move on noise. Use N-day only for D1.
- **Benchmarks are N-day "opened the app on day N"** (AppsFlyer / Adjust definitions). Compare like with like; an unbounded figure is always ≥ the N-day one.
- **Denominator caveat:** some `_new` users never see a screen on D0 (users created by a background process, installs never opened). Report retention with and without them.

## Raw chart definition (MCP / API)

The typed retention model returns an unreadable CSV; the raw definition needs these fields or it fails (источник: Amplitude MCP `query_amplitude_data` raw definition, verified by working charts in this session — not repo identifiers):

```json
{"type": "retention", "view": "bracket",
 "params": {
  "range": "Last 90 Days",
  "metric": "retention",
  "retentionMethod": "nday | rolling",
  "nthTimeLookbackWindow": 365,
  "startEvent": {"event_type": "_new"},
  "retentionEvents": [{"event_type": "screen_view"}],
  "countGroup": {"name": "User", "is_computed": false}, "interval": 1}}
```

At most two `retentionEvents` per chart.

## Pitfalls

- Marking events Inactive fixes `_active` only partially: `session_start` stays active and phantom sessions keep coming from old installs until they update or churn.
- `RecoverRecurringRemindersUseCase` (`feature/checklist`) sends `recurring_reminder_recovered` / `recurring_reminder_ended` through plain `event()` from `BootCompletedReceiver`, so a reboot can still open a session. Not fixed in this change.
- A new background event name added later re-opens the inflation silently unless it is marked Inactive in Amplitude.
- Reports that quote `_active`/DAU before 2026-12-02 (the daily Telegram routine, older metric snapshots) are inflated and must not be compared with new ones.
