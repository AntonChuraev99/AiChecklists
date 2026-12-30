package com.antonchuraev.homesearchchecklist.feature.home.presentation.hints

import androidx.lifecycle.viewModelScope
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.AppViewModel
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeHintRecord
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeOffer
import com.antonchuraev.homesearchchecklist.core.datastore.api.WidgetOfferGate
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomeView
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

/**
 * Shows at most one hint per opening of the app ([HomeLaunchSession]) and keeps the books of [HomeHintJournal].
 * What to show is [decideHomeHint]'s; this class only waits, asks and counts.
 *
 * @param onHome the Home tab is on top of the navigation. Not taken from the composition: a rotation tears that
 *   down, and the row has to stay.
 */
class HomeHintViewModel(
    private val journal: HomeHintJournal,
    private val session: HomeLaunchSession,
    private val facts: HomeHintFactsSource,
    private val widgetOffer: WidgetOfferGate,
    private val analytics: AnalyticsTracker,
    private val logger: AppLogger,
    private val nowMs: () -> Long,
    onHome: Flow<Boolean>,
) : AppViewModel<HomeHintState, HomeHintIntent, HomeHintEffect>() {

    private val _state = MutableStateFlow(HomeHintState())
    override val screenState: StateFlow<HomeHintState> = _state.asStateFlow()

    private val _effects = Channel<HomeHintEffect>(Channel.BUFFERED)
    val effects: Flow<HomeHintEffect> = _effects.receiveAsFlow()

    private val scene = MutableStateFlow(HomeHintScene())
    private var shown: Shown? = null
    private var countdown: Job? = null

    /** One appearance. [counted] = its day, event and claims are written, or being written. */
    private class Shown(val hint: HomeHintUi, val record: HomeHintRecord, val visit: Int, var counted: Boolean = false)

    /** Everything that is true before the wait; any change of it starts the wait anew. */
    private data class Moment(val onHome: Boolean, val scene: HomeHintScene, val visit: HomeVisit)

    init {
        val moments = combine(onHome, scene, session.visit) { home, now, visit -> Moment(home, now, visit) }.distinctUntilChanged()
        viewModelScope.launch { moments.collect { endWhenOver(it) } }
        viewModelScope.launch {
            moments.collectLatest { moment ->
                val view = moment.waitingView() ?: return@collectLatest
                delay(HOME_HINT_QUIET_MILLIS)
                try {
                    offer(moment, view)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    logger.error(TAG, "no hint, its inputs failed: ${e.message}", e)
                }
            }
        }
    }

    /** The view to wait on, null = this moment cannot lead to a hint, so nothing is read for it. */
    private fun Moment.waitingView(): HomeView? = scene.view.takeIf {
        journal.enabled && onHome && scene.active && scene.ready && !scene.engaged && !scene.message && scene.roomy &&
            !visit.external && !visit.touched && !visit.hintSpent
    }

    private suspend fun offer(moment: Moment, view: HomeView) {
        val record = journal.record()
        val today = journal.today()
        // Most openings end here, before the lists are read.
        if (homeHintOrder(record, today).all { record.isOver(it) }) return
        val now = facts.read(nowMs())
        val id = decideHomeHint(
            HomeHintInput(
                record = record,
                offers = journal.offers.first(),
                today = today,
                view = view,
                openedByUser = !moment.visit.external,
                touched = moment.visit.touched,
                spent = moment.visit.hintSpent,
                homeReady = moment.scene.ready,
                screenFree = !moment.scene.engaged && !moment.scene.message,
                roomForRow = moment.scene.roomy,
                nothingUrgent = now.nothingUrgent,
                freeList = now.freeList,
                canPinToday = now.canPinToday,
                widgetOfferTaken = now.widgetOfferTaken,
            ),
        ) ?: return
        val hint = HomeHintUi(id, view, showId = nowMs())
        shown = Shown(hint, record, moment.visit.index)
        _state.value = HomeHintState(hint)
        // Last: it changes the moment, which cancels this very wait.
        session.onHintSpent()
    }

    private fun endWhenOver(moment: Moment) {
        val current = shown ?: return
        val left = !moment.onHome || moment.scene.engaged || moment.visit.external || moment.visit.index != current.visit
        // The view is unknown for a moment after a rotation.
        val switched = moment.scene.view != null && moment.scene.view != current.hint.view
        if (left || switched) end()
    }

    private fun end() {
        countdown?.cancel()
        countdown = null
        shown = null
        _state.value = HomeHintState()
    }

    override fun onIntent(intent: HomeHintIntent) {
        when (intent) {
            is HomeHintIntent.SceneChanged -> scene.value = intent.scene
            is HomeHintEvent.OnScreen -> onScreen(intent.onScreen)
            HomeHintEvent.Action -> onAction()
            HomeHintEvent.Dismiss -> onDismiss()
        }
    }

    private fun onScreen(onScreen: Boolean) {
        countdown?.cancel()
        countdown = null
        val current = shown ?: return
        if (!onScreen || current.counted) return
        countdown = viewModelScope.launch {
            delay(HOME_HINT_COUNT_MILLIS)
            current.counted = true
            // On its own: leaving Home now must not leave the books half written.
            viewModelScope.launch { countShow(current) }
        }
    }

    /** Something else took the day or the widget offer in these seconds: the hint gives way, uncounted. */
    private suspend fun countShow(current: Shown) {
        if (!journal.claim(HomeOffer.Hint) || !claimWidgetOffer(current)) {
            if (shown === current) end()
            return
        }
        reportShown(current)
    }

    private suspend fun reportShown(current: Shown) {
        journal.shown(current.hint.id)
        analytics.event(AnalyticsEvents.HomeHint.SHOWN, params(current))
    }

    /** `phone` is the one widget offer of this install. Its second day is still that same offer. */
    private suspend fun claimWidgetOffer(current: Shown): Boolean =
        current.hint.id != HomeHintId.Phone || current.record.daysOf(HomeHintId.Phone.key).isNotEmpty() || widgetOffer.tryClaim()

    private fun onAction() {
        val current = shown ?: return logger.warning(TAG, "action of a hint that is already gone")
        end()
        // The user asked for it: it happens whatever the books say.
        _effects.trySend(
            when (current.hint.id) {
                HomeHintId.Switch -> HomeHintEffect.SwitchTo(if (current.hint.view == HomeView.Desk) HomeView.Inbox else HomeView.Desk)
                HomeHintId.Add -> HomeHintEffect.OpenGallery
                HomeHintId.Phone -> HomeHintEffect.ExportToday
                HomeHintId.Cloud -> HomeHintEffect.OpenChat
            },
        )
        viewModelScope.launch {
            countAnswered(current)
            journal.tapped()
            analytics.event(AnalyticsEvents.HomeHint.TAPPED, params(current))
        }
    }

    private fun onDismiss() {
        val current = shown ?: return logger.warning(TAG, "× of a hint that is already gone")
        end()
        viewModelScope.launch {
            countAnswered(current)
            journal.closed(current.hint.id)
            analytics.event(AnalyticsEvents.HomeHint.DISMISSED, params(current))
        }
    }

    /** An answer before the three seconds is a show too. */
    private suspend fun countAnswered(current: Shown) {
        if (current.counted) return
        current.counted = true
        journal.mark(HomeOffer.Hint)
        claimWidgetOffer(current)
        reportShown(current)
    }

    private fun params(current: Shown): Map<String, Any> = mapOf(
        AnalyticsEvents.HomeHint.PARAM_HINT to current.hint.id.key,
        AnalyticsEvents.HomeHint.PARAM_VIEW to current.hint.view.storageKey,
        AnalyticsEvents.HomeHint.PARAM_GROUP to current.record.group?.key.orEmpty(),
        AnalyticsEvents.HomeHint.PARAM_DAY_NUMBER to (current.record.daysOf(current.hint.id.key) + journal.today()).size,
    )

    private companion object {
        const val TAG = "HomeHints"
    }
}
