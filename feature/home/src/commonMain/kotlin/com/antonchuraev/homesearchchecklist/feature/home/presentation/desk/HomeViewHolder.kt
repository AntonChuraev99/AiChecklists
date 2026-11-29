package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk

import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.HomeViewStartup
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeViewPrefsRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeViewResolveReason
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.coroutines.cancellation.CancellationException

/** Where a list ⇄ Home switch was made — `home_view_switched.entry`. */
enum class HomeViewSwitchEntry(val wire: String) {
    DeskHeader("desk_header"),
    InboxHeader("inbox_header"),
    Settings("settings"),
}

/**
 * The first tab of the v2 shell: Inbox list or the Home desk (FEATURE_SPEC §6). One per process, so
 * the shell, the desk and the Inbox header read one value.
 *
 * - [view] — the persisted choice; `null` until resolved this process (the shell shows the Inbox
 *   meanwhile, which is what every existing user gets anyway).
 * - [transientList] — "N more today" shows the Inbox WITHOUT persisting; back returns to the desk.
 *
 * @param deskSupported the platform gate. The desk ships on Android only in this branch (owner
 *   decision 13): elsewhere [view] is pinned to [HomeView.Inbox], nothing is written and no switch is
 *   offered, so the web keeps today's Home.
 */
class HomeViewHolder(
    private val prefs: HomeViewPrefsRepository,
    private val analytics: AnalyticsTracker,
    private val logger: AppLogger,
    val deskSupported: Boolean,
) : HomeViewStartup {

    private val _view = MutableStateFlow<HomeView?>(if (deskSupported) null else HomeView.Inbox)
    val view: StateFlow<HomeView?> = _view.asStateFlow()

    private val _transientList = MutableStateFlow(false)
    val transientList: StateFlow<Boolean> = _transientList.asStateFlow()

    override suspend fun resolveBeforeOnboarding(isOnboardingPassed: Boolean) {
        if (!deskSupported) return
        try {
            val resolution = prefs.resolveHomeView(isOnboardingPassed)
            val view = fromWire(resolution.view) ?: HomeView.Inbox
            _view.value = view
            if (resolution.reason != HomeViewResolveReason.Stored) {
                analytics.event(
                    AnalyticsEvents.Desk.HOME_VIEW_RESOLVED,
                    mapOf(
                        AnalyticsEvents.Desk.PARAM_VIEW to view.storageKey,
                        AnalyticsEvents.Desk.PARAM_REASON to when (resolution.reason) {
                            HomeViewResolveReason.NewInstall -> AnalyticsEvents.Desk.REASON_NEW_INSTALL
                            else -> AnalyticsEvents.Desk.REASON_EXISTING
                        },
                    ),
                )
            }
            analytics.setUserProperties(mapOf(USER_PROPERTY_HOME_VIEW to view.storageKey))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.error(TAG, "resolveHomeView failed — keeping the Inbox for this session: ${e.message}", e)
            _view.value = HomeView.Inbox
        }
    }

    /**
     * Reads the stored choice when the splash did not run in this process (a back stack restored after
     * process death lands straight on the tab). Absent = Inbox: the resolve is the splash's job.
     */
    suspend fun ensureLoaded() {
        if (_view.value != null) return
        val stored = try {
            prefs.getHomeView()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.error(TAG, "getHomeView failed — showing the Inbox: ${e.message}", e)
            null
        }
        if (_view.value == null) _view.value = stored?.let(::fromWire) ?: HomeView.Inbox
    }

    /**
     * Persists the switch, then applies it. A write that does not land does NOT switch the view
     * (the `NavExperimentResolver.setVariant` failure contract): returns false, already logged.
     */
    suspend fun switchTo(target: HomeView, entry: HomeViewSwitchEntry): Boolean {
        if (!deskSupported) return false
        val from = _view.value ?: HomeView.Inbox
        try {
            prefs.setHomeView(target.storageKey)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.error(TAG, "setHomeView(${target.storageKey}) failed — view unchanged: ${e.message}", e)
            return false
        }
        _view.value = target
        _transientList.value = false
        analytics.event(
            AnalyticsEvents.Desk.HOME_VIEW_SWITCHED,
            mapOf(
                AnalyticsEvents.Desk.PARAM_FROM to from.storageKey,
                AnalyticsEvents.Desk.PARAM_TO to target.storageKey,
                AnalyticsEvents.Desk.PARAM_ENTRY to entry.wire,
            ),
        )
        analytics.setUserProperties(mapOf(USER_PROPERTY_HOME_VIEW to target.storageKey))
        return true
    }

    /** "N more today": the Inbox list on top of the desk, not persisted. */
    fun openTransientList() {
        if (_view.value == HomeView.Desk) _transientList.value = true
    }

    fun closeTransientList() {
        _transientList.value = false
    }

    private fun fromWire(value: String): HomeView? = HomeView.entries.firstOrNull { it.storageKey == value }

    private companion object {
        const val TAG = "HomeView"
        const val USER_PROPERTY_HOME_VIEW = "home_view"
    }
}
