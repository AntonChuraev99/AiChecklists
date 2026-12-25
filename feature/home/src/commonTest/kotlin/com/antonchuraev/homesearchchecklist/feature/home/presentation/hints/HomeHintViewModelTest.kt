package com.antonchuraev.homesearchchecklist.feature.home.presentation.hints

import androidx.lifecycle.viewModelScope
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.datastore.api.HintsRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeHintGroup
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeHintRecord
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeOffer
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeOfferDay
import com.antonchuraev.homesearchchecklist.core.datastore.api.WidgetOfferGate
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomeView
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.RecordingAnalytics
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.RecordingLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.TimeZone
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The waits and the books around the rule: 1200 ms, 3 seconds, one offer per day, one widget offer per install. */
@OptIn(ExperimentalCoroutinesApi::class)
class HomeHintViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)
    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private val desk = HomeHintScene(active = true, view = HomeView.Desk, ready = true)

    @Test
    fun appearsAfterTheQuietTime_notBefore() = test {
        scene(desk)
        advanceTimeBy(HOME_HINT_QUIET_MILLIS - 1)
        assertNull(shown())
        advanceTimeBy(2)
        assertEquals(HomeHintId.Add, shown()?.id)
        assertTrue(store.record.shownDays.isEmpty(), "nothing is counted yet")
    }

    @Test
    fun aTouchInTheQuietTime_noHintInThisVisit() = test {
        scene(desk)
        advanceTimeBy(600)
        session.onUserTouch()
        advanceTimeBy(60_000)
        assertNull(shown())
    }

    @Test
    fun threeSecondsInARow_count() = test {
        appear()
        vm.onIntent(HomeHintEvent.OnScreen(true))
        advanceTimeBy(2_000)
        vm.onIntent(HomeHintEvent.OnScreen(false))
        vm.onIntent(HomeHintEvent.OnScreen(true))
        advanceTimeBy(2_000)
        assertTrue(store.record.shownDays.isEmpty(), "two halves are not a show")
        advanceTimeBy(1_001)
        assertEquals(setOf(TODAY), store.record.daysOf("add"))
        assertEquals(setOf(HomeOffer.Hint), store.offers.on(TODAY))
        assertEquals(1, analytics.events.count { it.first == AnalyticsEvents.HomeHint.SHOWN })
        assertNotNull(shown(), "it has no timer: the row stays")
    }

    @Test
    fun gone_whenHomeIsLeftOrSomethingOpens_andNotBackInTheSameVisit() = test {
        appear()
        scene(desk.copy(engaged = true))
        assertNull(shown())
        scene(desk)
        advanceTimeBy(60_000)
        assertNull(shown())
    }

    @Test
    fun aSnackbarOrARotation_doesNotEndIt() = test {
        appear()
        val before = shown()
        scene(desk.copy(message = true))
        scene(HomeHintScene())
        scene(desk)
        assertEquals(before, shown())
    }

    @Test
    fun leavingHome_endsIt() = test {
        appear()
        onHome.value = false
        runCurrent()
        assertNull(shown())
    }

    @Test
    fun close_forGood_evenBeforeThreeSeconds() = test {
        appear()
        vm.onIntent(HomeHintEvent.Dismiss)
        runCurrent()
        assertNull(shown())
        assertEquals(setOf("add"), store.record.closed)
        assertEquals(setOf(HomeOffer.Hint), store.offers.on(TODAY), "an answered hint is today's offer")
        assertEquals(
            listOf(AnalyticsEvents.HomeHint.SHOWN, AnalyticsEvents.HomeHint.DISMISSED),
            analytics.events.map { it.first },
        )
    }

    @Test
    fun button_actsAtOnce_butDoesNotMarkItDone() = test {
        appear()
        vm.onIntent(HomeHintEvent.Action)
        assertNull(shown())
        assertEquals(HomeHintEffect.OpenGallery, vm.effects.first())
        runCurrent()
        assertFalse("add" in store.record.done, "only the added tile does that")
    }

    @Test
    fun phone_takesTheOneWidgetOffer_afterThreeSeconds() = test(done = setOf("add")) {
        appear()
        assertEquals(HomeHintId.Phone, shown()?.id)
        assertFalse(gate.taken)
        vm.onIntent(HomeHintEvent.OnScreen(true))
        advanceTimeBy(HOME_HINT_COUNT_MILLIS + 1)
        assertTrue(gate.taken, "the pin offer and the promo sheet will not come")
    }

    @Test
    fun widgetOfferTakenByAnother_phoneIsPassedOver() = test(done = setOf("add")) {
        gate.taken = true
        scene(HomeHintScene(active = true, view = HomeView.Desk, ready = true))
        advanceTimeBy(HOME_HINT_QUIET_MILLIS + 1)
        // Nothing follows Phone for a new user.
        assertNull(shown())
    }

    @Test
    fun widgetOfferTakenWhileTheRowStands_itGivesWay_uncounted() = test(done = setOf("add")) {
        appear()
        gate.taken = true
        vm.onIntent(HomeHintEvent.OnScreen(true))
        advanceTimeBy(HOME_HINT_COUNT_MILLIS + 1)
        assertNull(shown())
        assertTrue(store.record.shownDays.isEmpty())
    }

    @Test
    fun anotherOfferToday_noHint() = test {
        store.offers = HomeOfferDay(TODAY, setOf(HomeOffer.Telegram))
        scene(desk)
        advanceTimeBy(60_000)
        assertNull(shown())
    }

    // ── harness ──────────────────────────────────────────────────────────────

    private fun test(done: Set<String> = emptySet(), body: suspend Harness.() -> Unit) = runTest(dispatcher) {
        val harness = Harness(this, HomeHintRecord(group = HomeHintGroup.New, groupDay = TODAY - 1, done = done))
        runCurrent()
        harness.body()
        harness.vm.viewModelScope.cancel()
    }

    private class Harness(private val scope: TestScope, record: HomeHintRecord) {
        val store = FakeHints(record)
        val gate = FakeGate()
        val analytics = RecordingAnalytics()
        val session = HomeLaunchSession { NOW }
        val onHome = MutableStateFlow(true)
        val vm = HomeHintViewModel(
            journal = HomeHintJournal(store, RecordingLogger(), enabled = true, nowMs = { NOW }, timeZone = { TimeZone.UTC }),
            session = session,
            facts = { HomeHintFacts(nothingUrgent = true, freeList = true, canPinToday = true, widgetOfferTaken = gate.taken) },
            widgetOffer = gate,
            analytics = analytics,
            logger = RecordingLogger(),
            nowMs = { NOW },
            onHome = onHome,
        )

        fun shown(): HomeHintUi? = vm.screenState.value.hint
        fun runCurrent() = scope.runCurrent()
        fun advanceTimeBy(millis: Long) = scope.advanceTimeBy(millis)

        fun scene(scene: HomeHintScene) {
            vm.onIntent(HomeHintIntent.SceneChanged(scene))
            runCurrent()
        }

        fun appear() {
            scene(HomeHintScene(active = true, view = HomeView.Desk, ready = true))
            advanceTimeBy(HOME_HINT_QUIET_MILLIS + 1)
            assertNotNull(shown())
        }
    }

    private class FakeGate : WidgetOfferGate {
        var taken = false
        override suspend fun isShown(): Boolean = taken
        override suspend fun markShown() { taken = true }
        override suspend fun tryClaim(): Boolean = !taken.also { taken = true }
    }

    private class FakeHints(var record: HomeHintRecord) : HintsRepository {
        // Live, as the real store: the journal takes the flow once, when it is built.
        override val homeOfferDay = MutableStateFlow(HomeOfferDay())
        var offers by homeOfferDay::value
        override val hamburgerHintShown: Flow<Boolean> = flowOf(true)
        override suspend fun markHamburgerHintShown() = Unit
        override val syncBannerDismissCount: Flow<Int> = flowOf(0)
        override suspend fun incrementSyncBannerDismissCount() = Unit
        override val telegramPromoRetired: Flow<Boolean> = flowOf(false)
        override suspend fun markTelegramPromoRetired() = Unit

        override val homeHints: Flow<HomeHintRecord> get() = flowOf(record)
        override suspend fun updateHomeHints(transform: (HomeHintRecord) -> HomeHintRecord) = transform(record).also { record = it }
        override suspend fun claimHomeOffer(offer: HomeOffer, today: Long): Boolean =
            offers.allows(offer, today).also { if (it) offers = offers.after(offer, today) }
        override suspend fun markHomeOffer(offer: HomeOffer, today: Long) { offers = offers.after(offer, today) }
    }

    private companion object {
        const val NOW = 1_800_000_000_000L
        const val TODAY = NOW / (24 * 60 * 60 * 1000L)
    }
}
