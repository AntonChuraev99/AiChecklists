package com.antonchuraev.homesearchchecklist.deeplink

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppDatastore
import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.RemoteConfigKeys
import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.RemoteConfigProvider
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.create.domain.usecase.CreateChecklistFromGalleryTemplateUseCase.Result
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.gate.ChecklistLimitGate
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.Entitlements
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.SubscriptionStatus
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.repository.PaywallRepository
import com.antonchuraev.homesearchchecklist.feature.user.domain.model.UserData
import com.antonchuraev.homesearchchecklist.feature.user.domain.repository.UserDataRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import java.lang.reflect.Proxy
import kotlin.test.Test
import kotlin.test.assertEquals

/** A gallery link made a sixth free list: it never asked the limit. */
@OptIn(ExperimentalCoroutinesApi::class)
class GalleryLinkLimitTest {

    private val pending = PendingGalleryDeepLink()
    private val lists = MutableStateFlow(emptyList<Checklist>())
    private val events = mutableListOf<String>()
    private val opened = mutableListOf<Long>()
    private val messages = mutableListOf<String>()
    private var paywalls = 0
    private var served = 5L
    private var premium = false

    /** Two values: one equal to the default would pass against a number written in the code. */
    @Test
    fun atTheServedLimit_noList_thePaywallOpens() = runTest {
        for (limit in listOf(5L, 2L)) {
            served = limit
            lists.value = (1..limit).map(::list)
            events.clear()
            paywalls = 0
            tap("packing")
            assertEquals(limit.toInt(), lists.value.size, "limit $limit")
            assertEquals(1, paywalls, "limit $limit: never a silent end")
            assertEquals(listOf(AnalyticsEvents.Gallery.DEEPLINK_OPENED, AnalyticsEvents.Gallery.DEEPLINK_FAILED), events)
        }
        assertEquals(emptyList(), opened)
        assertEquals(emptyList(), messages)
    }

    @Test
    fun belowTheServedLimit_theListIsMade() = runTest {
        for (limit in listOf(5L, 2L)) {
            served = limit
            lists.value = (1 until limit).map(::list)
            tap("packing-$limit")
            assertEquals(limit.toInt(), lists.value.size, "limit $limit")
        }
        assertEquals(0, paywalls)
    }

    @Test
    fun firstLaunchByALink_isUnchanged() = runTest {
        tap("packing")
        assertEquals(listOf(1L), opened)
        assertEquals(listOf(AnalyticsEvents.Gallery.DEEPLINK_OPENED, AnalyticsEvents.Checklist.CREATED), events)
    }

    @Test
    fun theLinksListIsThere_itOpens_thoughTheLimitIsReached() = runTest {
        served = 2
        lists.value = listOf(list(1))
        tap("packing")
        events.clear()
        tap("packing")
        assertEquals(listOf(2L, 2L), opened)
        assertEquals(2, lists.value.size)
        assertEquals(0, paywalls)
        assertEquals(listOf(AnalyticsEvents.Gallery.DEEPLINK_OPENED, AnalyticsEvents.Gallery.DEEPLINK_REOPENED), events)

        // Deleted since, and its place is taken: nothing to open and no room for a new one.
        lists.value = listOf(list(1), list(9))
        tap("packing")
        assertEquals(1, paywalls)
        assertEquals(listOf(2L, 2L), opened)
    }

    @Test
    fun premium_hasNoLimit() = runTest {
        premium = true
        lists.value = (1L..9L).map(::list)
        tap("packing")
        assertEquals(10, lists.value.size)
        assertEquals(0, paywalls)
    }

    /** A cold start: the status is FREE until RevenueCat is up and has answered. */
    @Test
    fun aSubscriberNotKnownYet_getsTheList() = runTest {
        lists.value = (1L..5L).map(::list)
        paywall.configured = false
        launch {
            delay(500)
            paywall.configured = true
        }
        paywall.onRefresh = {
            delay(1_000)
            paywall.status.value = SubscriptionStatus(isActive = true, activeEntitlements = setOf(Entitlements.PREMIUM))
        }
        tap("packing", waitMs = 2_000)
        assertEquals(6, lists.value.size)
        assertEquals(0, paywalls)
        assertEquals(1, paywall.refreshes)
    }

    @Test
    fun aFreePerson_isAskedAboutOnce_andGetsThePaywall() = runTest {
        lists.value = (1L..5L).map(::list)
        tap("packing")
        assertEquals(1, paywall.refreshes)
        assertEquals(1, paywalls)
        assertEquals(5, lists.value.size)
    }

    @Test
    fun noAnswer_thePaywallAfterThreeSeconds_andALogLine() = runTest {
        val silent: List<suspend () -> Unit> = listOf({ awaitCancellation() }, { error("offline") })
        silent.forEachIndexed { index, answer ->
            lists.value = (1L..5L).map(::list)
            paywalls = 0
            logged.clear()
            paywall.onRefresh = answer
            tap("packing-$index", waitMs = 3_001)
            assertEquals(1, paywalls, "case $index")
            assertEquals(5, lists.value.size, "case $index")
            assertEquals(1, logged.size, "case $index")
        }
    }

    @Test
    fun roomLeft_nothingIsAsked_andNothingWaits() = runTest {
        lists.value = (1L..4L).map(::list)
        paywall.onRefresh = { awaitCancellation() }
        tap("packing")
        assertEquals(5, lists.value.size)
        assertEquals(0, paywall.refreshes)
    }

    /** The screen went away while the store was asked: the link stays for the next one. */
    @Test
    fun cancelledWhileAsking_theLinkIsKept() = runTest {
        lists.value = (1L..5L).map(::list)
        paywall.onRefresh = { awaitCancellation() }
        tap("packing", waitMs = 1_000)
        assertEquals(1, paywall.refreshes)
        assertEquals(GalleryDeepLink("packing"), pending.pending.value)
        assertEquals(0, paywalls)
        assertEquals(emptyList(), logged)
    }

    private val paywall = FakePaywall()
    private val logged = mutableListOf<String>()

    private class FakePaywall(
        private val unused: PaywallRepository = Proxy.newProxyInstance(
            PaywallRepository::class.java.classLoader,
            arrayOf(PaywallRepository::class.java),
        ) { _, method, _ -> error("${method.name} is not expected") } as PaywallRepository,
    ) : PaywallRepository by unused {
        val status = MutableStateFlow(SubscriptionStatus.FREE)
        var configured = true
        var refreshes = 0
        var onRefresh: suspend () -> Unit = {}
        override val subscriptionStatus = status
        override fun isConfigured() = configured
        override suspend fun refreshSubscriptionStatus() {
            // As the real one: nothing happens before RevenueCat is configured.
            if (!configured) return
            refreshes++
            onRefresh()
        }
    }

    private val store = MemoryStore()

    private fun TestScope.tap(slug: String, waitMs: Long = 0) {
        val galleryLists = GalleryLists(
            store = AppDatastore(store, StandardTestDispatcher(testScheduler)),
            repository = repository,
            limitGate = ChecklistLimitGate(remoteConfig, repository),
            paywallRepository = paywall,
            userDataRepository = fake { if (it == "getUserData") UserData(isPremium = premium) else null },
            logger = fake { level -> logged += level; null },
        )
        val screen = launch {
            launch {
                pending.handleEach(awaitVisible = {}) { link ->
                    handleGalleryDeepLink(
                        link = link,
                        pending = pending,
                        analyticsTracker = analytics,
                        createFromGallery = { slug ->
                            val id = (lists.value.maxOfOrNull { it.id } ?: 0L) + 1
                            lists.value += list(id)
                            persisted(id)
                            galleryLists.remember(slug, id)
                            Result.Created(id)
                        },
                        onCreated = pending::offerList,
                        showNotFoundMessage = { messages += "not found" },
                        showErrorMessage = { messages += "error" },
                        findExisting = galleryLists::find,
                        isLimitReached = galleryLists::isFreeLimitReached,
                        onLimitReached = pending::offerPaywall,
                    )
                }
            }
            launch { openListsFromGalleryLinks(pending, awaitScreen = {}, leaveOnboarding = {}, openList = { opened += it }) }
            launch { openPaywallsFromGalleryLinks(pending, awaitScreen = {}, openPaywall = { paywalls++ }) }
        }
        pending.submit(GalleryDeepLink(slug))
        runCurrent()
        if (waitMs > 0) advanceTimeBy(waitMs)
        runCurrent()
        screen.cancel()
        runCurrent()
    }

    private val repository = fake<ChecklistRepository> { if (it == "getProjects" || it == "getChecklists") lists else null }

    private val analytics = object : AnalyticsTracker {
        override fun setUserId(userId: String) = Unit
        override fun setUserProperties(properties: Map<String, Any>) = Unit
        override fun screenView(name: String) = Unit
        override fun event(name: String, params: Map<String, Any>) {
            events += name
        }
    }

    private val remoteConfig = object : RemoteConfigProvider {
        override suspend fun fetchAndActivate() = true
        override fun getBoolean(key: String, defaultValue: Boolean) = defaultValue
        override fun getString(key: String, defaultValue: String) = defaultValue
        override fun getLong(key: String, defaultValue: Long) =
            if (key == RemoteConfigKeys.MAX_CHECKLISTS_FREE) served else defaultValue
    }

    private fun list(id: Long) = Checklist(id = id, name = "List $id", items = emptyList())

    private inline fun <reified T : Any> fake(crossinline answer: (method: String) -> Any?): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, _ -> answer(method.name) } as T

    private class MemoryStore : DataStore<Preferences> {
        override val data = MutableStateFlow<Preferences>(mutablePreferencesOf())
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            transform(data.value).also { data.value = it }
    }
}
