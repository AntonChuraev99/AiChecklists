package com.antonchuraev.homesearchchecklist.feature.home.presentation.hints

import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeHintGroup
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeHintRecord
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeOfferDay
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomeView

/** Shown on this many different days without × or being done: gone for good. */
const val HOME_HINT_MAX_DAYS = 2

/** This many × in a row: all hints are gone for good. */
const val HOME_HINT_MAX_DISMISS_STREAK = 2

/** Home stands ready and untouched for this long before a hint appears. */
const val HOME_HINT_QUIET_MILLIS = 1200L

/** A row this long on screen counts as shown. */
const val HOME_HINT_COUNT_MILLIS = 3000L

/** Something due this soon: the user has better things to look at. */
const val HOME_HINT_DUE_SOON_MILLIS = 60 * 60 * 1000L

/** A lower window, in dp, has no room for the row. */
const val HOME_HINT_MIN_WINDOW_HEIGHT = 480

/**
 * Inputs of the hint rule (DESIGN_SPEC home-hints-2026-12-23 §3–5). The 1200 ms themselves are the caller's: it asks
 * only after them.
 *
 * @property openedByUser from the icon or from recents, not from a notification, a phone widget, a share or a link.
 * @property touched the user has touched the screen since the app was opened.
 * @property spent a hint already appeared since the app was opened.
 * @property homeReady Home is on screen with its data: no loading, no error, no empty desk.
 * @property screenFree no sheet, dialog, keyboard, snackbar, edit mode, call, widget build or draft.
 * @property roomForRow the window is at least [HOME_HINT_MIN_WINDOW_HEIGHT] high.
 * @property nothingUrgent nothing overdue, nothing due within [HOME_HINT_DUE_SOON_MILLIS].
 * @property freeList the desk could take one more list as a tile.
 * @property canPinToday the launcher takes widgets, the desk has a Today tile and no Gisti widget is on the phone yet.
 * @property widgetOfferTaken the one widget offer of this install is used up, by whoever took it.
 */
data class HomeHintInput(
    val record: HomeHintRecord,
    val offers: HomeOfferDay,
    val today: Long,
    val view: HomeView,
    val openedByUser: Boolean,
    val touched: Boolean,
    val spent: Boolean,
    val homeReady: Boolean,
    val screenFree: Boolean,
    val roomForRow: Boolean,
    val nothingUrgent: Boolean,
    val freeList: Boolean,
    val canPinToday: Boolean,
    val widgetOfferTaken: Boolean,
)

/** The hint to show now, null = none. */
fun decideHomeHint(input: HomeHintInput): HomeHintId? = with(input) {
    when {
        !openedByUser || touched || spent -> null
        !homeReady || !screenFree || !roomForRow -> null
        !nothingUrgent -> null
        offers.on(today).isNotEmpty() -> null
        else -> homeHintOrder(record, today).firstOrNull { !record.isOver(it) && makesSense(it) }
    }
}

/** The user's hints in their order; none before the group is known, on a new user's first day and after two ×. */
fun homeHintOrder(record: HomeHintRecord, today: Long): List<HomeHintId> = when {
    record.dismissStreak >= HOME_HINT_MAX_DISMISS_STREAK -> emptyList()
    // No hint about the views for a new user: the desk says it with its "All tasks as a list" line.
    record.group == HomeHintGroup.New && today > (record.groupDay ?: today) -> listOf(HomeHintId.Add, HomeHintId.Phone)
    record.group == HomeHintGroup.LongTime -> 
        listOf(HomeHintId.Cloud, HomeHintId.Switch, HomeHintId.Phone, HomeHintId.Add)
    else -> emptyList()
}

/** The cloud is news of one update: said once. */
private val HomeHintId.maxDays: Int get() = if (this == HomeHintId.Cloud) 1 else HOME_HINT_MAX_DAYS

/** Never again: done, closed, or seen on enough days. */
fun HomeHintRecord.isOver(id: HomeHintId): Boolean =
    id.key in done || id.key in closed || daysOf(id.key).size >= id.maxDays

/** False = skipped now, without being counted; the next one in the order takes its place. */
private fun HomeHintInput.makesSense(id: HomeHintId): Boolean = when (id) {
    HomeHintId.Switch -> view == if (record.group == HomeHintGroup.New) HomeView.Desk else HomeView.Inbox
    HomeHintId.Add -> view == HomeView.Desk && freeList
    // The plate with the cloud stands under both views.
    HomeHintId.Cloud -> true
    // Its own first show takes the offer, so with a day behind it the offer is its own.
    HomeHintId.Phone -> view == HomeView.Desk && canPinToday && (!widgetOfferTaken || record.daysOf(id.key).isNotEmpty())
}
