package com.antonchuraev.homesearchchecklist.navigation

import androidx.navigation3.runtime.NavKey
import com.antonchuraev.homesearchchecklist.core.navigation.api.AppNavRoute

/** Leaves the Inbox root alone on the v2 stack: every tab stands one entry above it. */
internal fun MutableList<NavKey>.trimToInboxRoot() {
    val inboxIdx = indexOfFirst { it is AppNavRoute.Inbox }
    if (inboxIdx < 0) {
        // Recovery branch for a stack whose v2 root was displaced. popToRootThenPush now collapses to
        // whichever top-level route the stack already has, so the ordinary create/deep-link paths keep
        // Inbox — but a stack seeded before that (process death restoring an older back stack,
        // navigateToMainScreen(clearBackStack = true)) can still arrive here. Re-root in place rather
        // than trimming to a foreign [0], which would leave "Inbox" selected while Main is on screen.
        this[0] = AppNavRoute.Inbox
    }
    while (size > maxOf(inboxIdx, 0) + 1) removeAt(size - 1)
}

/** The Calendar tab from whatever is open; Back from it leads to the Inbox, as after a tap on the tab. */
internal fun MutableList<NavKey>.showCalendarTab() {
    trimToInboxRoot()
    add(AppNavRoute.Calendar)
}
