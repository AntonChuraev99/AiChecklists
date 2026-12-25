package com.antonchuraev.homesearchchecklist.feature.home.presentation.hints

import androidx.compose.runtime.Immutable
import com.antonchuraev.homesearchchecklist.core.common.api.Intent
import com.antonchuraev.homesearchchecklist.core.common.api.SideEffect
import com.antonchuraev.homesearchchecklist.core.common.api.State
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomeView

// Contract between the hints' logic and their row (DESIGN_SPEC home-hints-2026-12-23 §6).
//
// Drawing: `HomeHeaderHost.hint` is the hint to draw, null = none. Both pages get the host; a page draws it only
// when `hint.view` is its own view and `HomeHeaderHost.messageShown` is false (a snackbar takes the slot, the hint
// comes back after it). Events go to `HomeHeaderHost.onHint`.

/** [key] is stored and reported to analytics: never rename. */
enum class HomeHintId(val key: String) {
    Switch("switch"),
    Add("add"),
    Phone("phone"),

    /** The cloud on the bottom plate is the chat now: for those who knew the app without it. */
    Cloud("cloud"),
}

/**
 * @property view the page the hint speaks about. [HomeHintId.Switch] has a text of its own for each.
 * @property showId one per appearance. The nod and the spoken announcement belong to it: it is the same after a
 *   rotation, so a saved "already played for showId" keeps them from repeating.
 */
@Immutable
data class HomeHintUi(val id: HomeHintId, val view: HomeView, val showId: Long)

data class HomeHintState(val hint: HomeHintUi? = null) : State

sealed interface HomeHintIntent : Intent {
    /** What the Home tab looks like now. Sent by the tab, not by the row. */
    data class SceneChanged(val scene: HomeHintScene) : HomeHintIntent
}

/** What the row reports. */
sealed interface HomeHintEvent : HomeHintIntent {
    /**
     * The row is composed, not covered by a snackbar and the page is RESUMED, or no longer so. Three seconds of
     * `true` make a show, so send `false` on pause and on disposal
     * (`LifecycleResumeEffect(hint.showId) { …true…; onPauseOrDispose { …false… } }`).
     */
    data class OnScreen(val onScreen: Boolean) : HomeHintEvent

    /** The text button. The row is gone at once; the logic does the rest. */
    data object Action : HomeHintEvent

    /** The close icon. */
    data object Dismiss : HomeHintEvent
}

/** What the Home tab does after the button. Not for the row. */
sealed interface HomeHintEffect : SideEffect {
    data class SwitchTo(val view: HomeView) : HomeHintEffect
    data object OpenGallery : HomeHintEffect
    data object ExportToday : HomeHintEffect
    data object OpenChat : HomeHintEffect
}

/**
 * The Home tab as the hints see it.
 *
 * @property active RESUMED, and no other window (a sheet, a system dialog) holds the focus.
 * @property view the page on screen, null until the stored choice is known.
 * @property ready its data is on screen: no loading, no error, no empty desk.
 * @property engaged the user is in the middle of something, or another card is in the hint's way.
 * @property message a snackbar is up. It only delays a hint and hides a shown one for a while.
 * @property roomy the window is at least [HOME_HINT_MIN_WINDOW_HEIGHT] high.
 */
data class HomeHintScene(
    val active: Boolean = false,
    val view: HomeView? = null,
    val ready: Boolean = false,
    val engaged: Boolean = false,
    val message: Boolean = false,
    val roomy: Boolean = true,
)
