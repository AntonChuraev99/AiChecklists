package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk

import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.HomeViewStartup
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeViewPrefsRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeViewResolveReason
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.CaptureDay
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.CaptureRequest
import com.antonchuraev.homesearchchecklist.feature.home.presentation.hints.HomeHintId
import com.antonchuraev.homesearchchecklist.feature.home.presentation.hints.HomeHintJournal
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.coroutines.cancellation.CancellationException

/** Where a list ⇄ Home switch was made — `home_view_switched.entry`. */
enum class HomeViewSwitchEntry(val wire: String) {
    DeskHeader("desk_header"),
    InboxHeader("inbox_header"),

    /** A horizontal swipe on the desk, back to the list. */
    DeskSwipe("desk_swipe"),

    /** "All tasks as a list" under the desk's header: BACK returns to the desk. */
    DeskLine("desk_line"),

    /** BACK on the list opened by [DeskLine]. */
    Back("back"),
    Settings("settings"),

    /** The button of the hint about the views. */
    Hint("hint"),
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
 * @param hints told the install's group and every switch; null = no hints wired.
 */
class HomeViewHolder(
    private val prefs: HomeViewPrefsRepository,
    private val analytics: AnalyticsTracker,
    private val logger: AppLogger,
    val deskSupported: Boolean,
    private val hints: HomeHintJournal? = null,
) : HomeViewStartup {

    private val _view = MutableStateFlow<HomeView?>(if (deskSupported) null else HomeView.Inbox)
    val view: StateFlow<HomeView?> = _view.asStateFlow()

    private val _transientList = MutableStateFlow(false)
    val transientList: StateFlow<Boolean> = _transientList.asStateFlow()

    private val _backReturnsToDesk = MutableStateFlow(false)

    /**
     * The list was opened from the desk's line: BACK goes back to the desk. Unlike [transientList] the
     * list is the stored view, with its own header switch; any other switch ends this.
     */
    val backReturnsToDesk: StateFlow<Boolean> = _backReturnsToDesk.asStateFlow()

    private val openedPages = mutableSetOf<HomeView>()

    /**
     * Both pages have been on screen in this process, so building either again starts nothing new, whatever
     * [homePagesWithData] says. The stored view cannot tell this: the first launch writes it too, not only
     * the user's switch.
     */
    val bothPagesOpened: Boolean get() = openedPages.size == HomeView.entries.size

    /** [page] is on screen; the borrowed list counts as the Inbox. A switch alone is not an opening. */
    fun onPageOpened(page: HomeView) {
        openedPages += page
    }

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
            hints?.fixGroup(newInstall = resolution.reason == HomeViewResolveReason.NewInstall)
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
        val own = ++lastWrite
        writing = target
        afterWrite = null
        var open: (() -> Unit)? = null
        try {
            prefs.setHomeView(target.storageKey)
            if (own == lastWrite) open = afterWrite
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.error(TAG, "setHomeView(${target.storageKey}) failed — view unchanged: ${e.message}", e)
            return false
        } finally {
            // A write that failed or was cancelled takes the desk's waiting tap with it.
            if (own == lastWrite) {
                writing = null
                afterWrite = null
            }
        }
        _view.value = target
        _backReturnsToDesk.value = entry == HomeViewSwitchEntry.DeskLine && target == HomeView.Inbox
        closeTransientList()
        analytics.event(
            AnalyticsEvents.Desk.HOME_VIEW_SWITCHED,
            mapOf(
                AnalyticsEvents.Desk.PARAM_FROM to from.storageKey,
                AnalyticsEvents.Desk.PARAM_TO to target.storageKey,
                AnalyticsEvents.Desk.PARAM_ENTRY to entry.wire,
            ),
        )
        analytics.setUserProperties(mapOf(USER_PROPERTY_HOME_VIEW to target.storageKey))
        open?.invoke()
        if (from != target) hints?.done(HomeHintId.Switch)
        return true
    }

    /**
     * The view being written right now. The Home tab shows it at the tap ([HomeViewPick]), so the desk
     * can be used before [view] says so; what it asked to open waits in [afterWrite].
     */
    private var writing: HomeView? = null
    private var afterWrite: (() -> Unit)? = null
    private var lastWrite = 0

    /** Runs [open] over the desk: now, or once the switch to it is saved. Dropped when the list is shown. */
    private fun overDesk(open: () -> Unit) {
        if ((writing ?: _view.value) != HomeView.Desk) return
        if (writing != null) afterWrite = open else open()
    }

    /**
     * The transient list exists only to carry the Inbox's capture dock for a desk add flow
     * ("+ Add for today", "Set a reminder"): closing that dock ends it. Null = no borrow (the list
     * is "N more today", or not transient at all); false = waiting for the dock to open; true = open.
     */
    private var captureDockSeenOpen: Boolean? = null

    private val _captureDay = MutableStateFlow<CaptureDay?>(null)

    /**
     * The day the current desk add flow is FOR ("+ Add for today / tomorrow"), for the Inbox dock to
     * pre-select. Lives exactly as long as the borrowed list: null outside a desk add flow, and null for
     * a plain add (the Inbox list tile's "+ Add an item" forces no date).
     */
    val captureDay: StateFlow<CaptureDay?> = _captureDay.asStateFlow()

    private val _captureRequest = MutableStateFlow<CaptureRequest?>(null)
    private var lastCaptureFlowId = 0L

    /**
     * [captureDay] plus a flow id minted on every START of a desk add flow — what the Inbox dock
     * dedupes by. The day alone is not enough: this is a state, not an event, so the flow's end (null)
     * between two "+ Add for today" can be missed (the next flow starts before it is collected, or the
     * Home tab is out of composition). The second Today would then look like the first one still
     * running, and the chip would not be seeded again.
     */
    val captureRequest: StateFlow<CaptureRequest?> = _captureRequest.asStateFlow()

    /** "N more today": the Inbox list on top of the desk, not persisted. Back ends it. */
    fun openTransientList() = overDesk {
        _transientList.value = true
        captureDockSeenOpen = null
        setCaptureDay(null)
    }

    fun closeTransientList() {
        _transientList.value = false
        captureDockSeenOpen = null
        setCaptureDay(null)
    }

    private fun setCaptureDay(day: CaptureDay?) {
        _captureDay.value = day
        _captureRequest.value = day?.let { CaptureRequest(it, ++lastCaptureFlowId) }
    }

    /**
     * A desk add flow borrows the Inbox's capture dock (INTERIM: the desk owns no input surface yet).
     * Same transient list as "N more today" — not persisted, Back returns to the desk — plus: the
     * dock closing (dismiss, Back, tap outside, the Inbox's own guard) returns to the desk.
     *
     * @param dockAlreadyOpen the host's dock flag at the tap. It is shared with the Calendar tab, so
     *   it can already be up; then there is no open transition to wait for.
     * @param day the day the item is FOR ([captureDay]); null = a plain add, no date.
     * @param onOpened the list is up: raise the dock. Never called without it — the dock lives in that
     *   list, and its flag alone would only hide the navigation.
     */
    fun openTransientCapture(dockAlreadyOpen: Boolean, day: CaptureDay? = null, onOpened: () -> Unit = {}) = overDesk {
        _transientList.value = true
        captureDockSeenOpen = dockAlreadyOpen
        setCaptureDay(day)
        onOpened()
    }

    /** The host's capture-dock flag, on every change (and on first composition). */
    fun onCaptureDockChanged(open: Boolean) {
        val seenOpen = captureDockSeenOpen ?: return
        when {
            open -> captureDockSeenOpen = true
            seenOpen -> closeTransientList()
        }
    }

    private fun fromWire(value: String): HomeView? = HomeView.entries.firstOrNull { it.storageKey == value }

    private companion object {
        const val TAG = "HomeView"
        const val USER_PROPERTY_HOME_VIEW = "home_view"
    }
}
