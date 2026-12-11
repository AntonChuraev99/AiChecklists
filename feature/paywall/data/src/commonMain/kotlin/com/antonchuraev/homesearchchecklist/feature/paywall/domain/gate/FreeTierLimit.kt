package com.antonchuraev.homesearchchecklist.feature.paywall.domain.gate

import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.RemoteConfigDefaults
import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.RemoteConfigKeys
import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.RemoteConfigProvider

/**
 * THE comparison behind every free-tier quota: premium is never gated, a free user may add one more
 * while the current count is still below the ceiling.
 *
 * Written once on purpose. Each quota used to carry its own `!isPremium && count >= LIMIT` in one or
 * more ViewModels, and a gate copy-pasted into several call sites drifts — fixing one leaves the
 * others wrong (`ToolCallDispatcherImpl.freeChecklistCeilingReached`, 2026-08-10). [UserLimits]
 * predicates and the `*LimitGate` classes all route through here, so the React web app (through the
 * `:shared` facade) and Android evaluate the same rule.
 */
fun isWithinFreeLimit(isPremium: Boolean, currentCount: Int, freeLimit: Int): Boolean =
    isPremium || currentCount < freeLimit

// ── Remote Config reads: one function per key, so the key/default pair is written once ──────────
// Public so the web facade in `:shared` reads the same key/default pairs as the screens and gates.

fun RemoteConfigProvider.freeChecklistLimit(): Int =
    getLong(RemoteConfigKeys.MAX_CHECKLISTS_FREE, RemoteConfigDefaults.MAX_CHECKLISTS_FREE).toInt()

fun RemoteConfigProvider.freeFillLimit(): Int =
    getLong(RemoteConfigKeys.MAX_FILLS_FREE, RemoteConfigDefaults.MAX_FILLS_FREE).toInt()

fun RemoteConfigProvider.freeWeeklyChecklistLimit(): Int =
    getLong(RemoteConfigKeys.MAX_WEEKLY_CHECKLISTS_FREE, RemoteConfigDefaults.MAX_WEEKLY_CHECKLISTS_FREE).toInt()

fun RemoteConfigProvider.freeRecurringReminderLimit(): Int =
    getLong(RemoteConfigKeys.MAX_RECURRING_REMINDERS_FREE, RemoteConfigDefaults.MAX_RECURRING_REMINDERS_FREE).toInt()

fun RemoteConfigProvider.freeAttachmentLimitPerItem(): Int =
    getLong(RemoteConfigKeys.MAX_ATTACHMENTS_PER_ITEM_FREE, RemoteConfigDefaults.MAX_ATTACHMENTS_PER_ITEM_FREE).toInt()
