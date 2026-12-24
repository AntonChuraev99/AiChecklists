package com.antonchuraev.homesearchchecklist.core.remoteconfig.api

/** How many checklists a free user may have. */
fun RemoteConfigProvider.freeChecklistLimit(): Int =
    getLong(RemoteConfigKeys.MAX_CHECKLISTS_FREE, RemoteConfigDefaults.MAX_CHECKLISTS_FREE).toInt()

/** How many fills a free user may have per checklist. */
fun RemoteConfigProvider.freeFillLimit(): Int =
    getLong(RemoteConfigKeys.MAX_FILLS_FREE, RemoteConfigDefaults.MAX_FILLS_FREE).toInt()

/**
 * How many reminders a free user may have at once. The only reader of
 * [RemoteConfigKeys.MAX_RECURRING_REMINDERS_FREE]: the screens, the AI chat and the paywall must
 * name and enforce the same number.
 */
fun RemoteConfigProvider.freeReminderLimit(): Int = getLong(
    RemoteConfigKeys.MAX_RECURRING_REMINDERS_FREE,
    RemoteConfigDefaults.MAX_RECURRING_REMINDERS_FREE,
).toInt()
