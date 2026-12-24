package com.antonchuraev.homesearchchecklist.core.datastore.api

/** Who the user is to the Home hints. Fixed once per install. [key] is stored. */
enum class HomeHintGroup(val key: String) {
    /** Installed with the Widgets view already in the app. */
    New("new"),
    LongTime("long_time"),
}

/**
 * What is remembered about the Home hints on this device. Hints are named by their stable string ids.
 *
 * @property groupDay the local epoch day [group] was fixed on.
 * @property shownDays the days a hint was on screen long enough to count.
 * @property done what a hint speaks about was done, with or without it.
 * @property dismissStreak closed by × one after another, with no hint's button tapped in between.
 */
data class HomeHintRecord(
    val group: HomeHintGroup? = null,
    val groupDay: Long? = null,
    val shownDays: Map<String, Set<Long>> = emptyMap(),
    val closed: Set<String> = emptySet(),
    val done: Set<String> = emptySet(),
    val dismissStreak: Int = 0,
) {
    fun daysOf(hint: String): Set<Long> = shownDays[hint].orEmpty()

    /** Only the first call counts. */
    fun withGroup(group: HomeHintGroup, day: Long): HomeHintRecord =
        if (this.group != null) this else copy(group = group, groupDay = day)

    fun afterShown(hint: String, day: Long): HomeHintRecord = copy(shownDays = shownDays + (hint to daysOf(hint) + day))

    fun afterClosed(hint: String): HomeHintRecord = copy(closed = closed + hint, dismissStreak = dismissStreak + 1)

    fun afterTapped(): HomeHintRecord = copy(dismissStreak = 0)

    fun afterDone(hint: String): HomeHintRecord = copy(done = done + hint)
}

/** Everything that offers the user something on Home by itself. [key] is stored. */
enum class HomeOffer(val key: String) {
    NotificationsBanner("notifications_banner"),
    ReminderOptIn("reminder_opt_in"),
    Rating("rating"),

    /** The desk's pin offer and the widget promo sheet. */
    WidgetOffer("widget_offer"),
    Telegram("telegram"),
    Hint("hint"),
}

/** The offers of the last day that had any: one kind per day (DESIGN_SPEC home-hints-2026-12-23 §5). */
data class HomeOfferDay(val day: Long? = null, val offers: Set<HomeOffer> = emptySet()) {
    fun on(today: Long): Set<HomeOffer> = if (day == today) offers else emptySet()

    /** Nothing yet today, or [offer] itself already: what is on screen does not leave because of its own mark. */
    fun allows(offer: HomeOffer, today: Long): Boolean = on(today).let { it.isEmpty() || offer in it }

    fun after(offer: HomeOffer, today: Long): HomeOfferDay = HomeOfferDay(today, on(today) + offer)
}
