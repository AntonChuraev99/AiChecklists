package com.antonchuraev.homesearchchecklist.core.navigation.api

import kotlinx.coroutines.flow.StateFlow

/**
 * Something the app shell must do once it is on screen, requested by a feature that cannot reach the
 * shell itself — the chat dock and the voice call live in App.kt, not behind a route.
 *
 * First requester: the onboarding's "Chat" and "Call" exits, which navigate to the main screen and
 * then need the dock opened (with an unsent prefill) or the call started on top of it.
 */
sealed interface ShellLaunch {
    /**
     * Open the AI chat. Null [prefill] opens the chat's normal empty state.
     *
     * [autoSend] = false: [prefill] goes into the composer and is NOT sent (the user confirms it there).
     * [autoSend] = true: [prefill] is sent at once through the chat's regular send path (credits, the
     * out-of-credits reply, analytics) — for a requester whose own screen already had a Send the user
     * pressed (onboarding Talk, owner decision 2026-11-17), where a second confirm would be the defect.
     * Ignored when [prefill] is null.
     */
    data class OpenChat(val prefill: String? = null, val autoSend: Boolean = false) : ShellLaunch

    /** Start the voice call through the same entry as the Ask-pill call button. */
    data object StartVoiceCall : ShellLaunch

    /**
     * Show the Inbox list, over the desk too: Back returns to the desk, and the next launch opens the
     * person's own view. [signedInLists] != null also says how many lists the sign-in brought.
     */
    data class OpenInbox(
        val signedInLists: Int? = null,
        /** A tap outside the app (notification, widget): the list comes up from whatever screen is open. */
        val fromOutside: Boolean = false,
    ) : ShellLaunch

    /**
     * The plan of the day, asked for outside the app (the morning notification, the Today widget): "My day" of the
     * Calendar tab from whatever screen is open. The classic layout has its own Today screen.
     */
    data object OpenMyDay : ShellLaunch

    /**
     * Open the task field over the Inbox with [text] and its time already in it. The request stays
     * pending until the field shows the text: until then it is the only place that text lives in.
     *
     * [due] is the wire form of the draft's chips (`TaskDraft.chipsToWire`), null = none is on.
     *
     * [overDesk] = the field that opens by itself: it is dropped when something else is on screen, and
     * closing it returns to the desk. Otherwise the request waits for the Inbox.
     */
    data class OpenCapture(
        val text: String = "",
        val due: String? = null,
        val overDesk: Boolean = false,
        val signedInLists: Int? = null,
    ) : ShellLaunch
}

/**
 * A sticky one-slot mailbox between a feature and the app shell.
 *
 * Sticky (a StateFlow), not a replay-0 event like [AppNavEvent]: the request is made in the same
 * frame as the navigation that mounts the shell, so a one-shot event would be emitted before the
 * shell's collector exists and be lost. The shell consumes the value once it has acted on it.
 *
 * A separate interface rather than more [AppNavigator] members so the ~27 hand-written navigator
 * fakes in feature tests stay untouched. In-memory only: after process death nothing is pending
 * (the text of an [ShellLaunch.OpenCapture] is also on disk, and the splash asks again for it),
 * and the user simply lands on the main screen (onboarding is already complete by then).
 */
interface ShellLaunchRequests {
    val pending: StateFlow<ShellLaunch?>

    /** Replaces any pending request (last writer wins — only one exit can happen). */
    fun request(launch: ShellLaunch)

    /** Clears [launch] if it is still the pending one; a newer request is left in place. */
    fun consume(launch: ShellLaunch)
}
