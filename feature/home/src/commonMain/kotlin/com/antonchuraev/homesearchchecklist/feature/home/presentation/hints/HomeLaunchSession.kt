package com.antonchuraev.homesearchchecklist.feature.home.presentation.hints

import com.antonchuraev.homesearchchecklist.feature.home.presentation.notifications.ForegroundSessionState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * One opening of the app: a process start, or a return after 30 minutes or more away.
 *
 * @property external something else than the user's icon or recents brought the app up.
 * @property touched the user has touched the screen since.
 * @property hintSpent this opening has had its hint.
 */
data class HomeVisit(val index: Int, val external: Boolean = false, val touched: Boolean = false, val hintSpent: Boolean = false)

/**
 * How the app was opened, for the Home hints. One per process, fed on the main thread: the lifecycle by App.kt, the
 * launch intents and touches by the Android activity.
 */
class HomeLaunchSession(private val nowMs: () -> Long) {

    private var foreground = ForegroundSessionState(index = 0, backgroundedAtMs = null)
    private var externalAtForeground = false
    private var focusSeenIn = -1
    private val _visit = MutableStateFlow(HomeVisit(index = 0))
    val visit: StateFlow<HomeVisit> = _visit.asStateFlow()

    fun onForeground() {
        foreground = foreground.onForeground(nowMs())
        val external = externalAtForeground
        externalAtForeground = false
        _visit.update { old ->
            val current = if (old.index == foreground.index) old else HomeVisit(foreground.index)
            if (external) current.copy(external = true) else current
        }
    }

    fun onBackground() {
        foreground = foreground.onBackground(nowMs())
    }

    /** A notification, a phone widget, a share or a link. Its intent may arrive before or after [onForeground]. */
    fun onExternalLaunch() {
        if (foreground.backgroundedAtMs != null) externalAtForeground = true else _visit.update { it.copy(external = true) }
    }

    fun onUserTouch() = _visit.update { it.copy(touched = true) }

    /** A screen reader or a switch moved its focus. The first one of a visit is placed by the system, not by the user. */
    fun onAccessibilityFocus() {
        val index = _visit.value.index
        if (focusSeenIn == index) onUserTouch() else focusSeenIn = index
    }

    fun onHintSpent() = _visit.update { it.copy(hintSpent = true) }
}
