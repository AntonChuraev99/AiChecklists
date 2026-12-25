---
title: "Telegram Stars: an old invoice can still be paid after a relink"
date: 2026-12-24
type: backlog
status: ready
severity: low
effort: S
why_not_now: needs an invoice left unpaid and a relink to another Google account in between
modules: [telegram-bot]
keywords: [pre_checkout_query, premium_status, other_account_until_ms, invoice]
project: Checklists
---

# Telegram Stars: an old invoice can still be paid after a relink

`/premium` asks the server before it makes an invoice, so it does not sell to an account that has Premium, or from a Telegram account that already pays for another Google account. The `pre_checkout_query` step does not ask `premium_status`. An invoice made earlier in the chat can still be paid after the link changed, and Premium goes to the account linked at that moment.

A fix: call `premium_status` in the pre-checkout step and refuse unless the screen is `offer`. Telegram waits 10 seconds for this answer, so decide what to do when the server is slow. Refusing is the safe choice: nothing is charged.

Also left: a used link of another Telegram account, opened during an outage, can still lead to an offer for the account linked here (`resolveAccount` in `telegram-bot/src/start.ts`). The offer names the Google account, so the user can see it.
