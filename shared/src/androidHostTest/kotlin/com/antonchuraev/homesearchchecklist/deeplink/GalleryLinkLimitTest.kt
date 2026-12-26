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
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.SubscriptionStatus
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.repository.PaywallRepository
import com.antonchuraev.homesearchchecklist.feature.user.domain.model.UserData
import com.antonchuraev.homesearchchecklist.feature.user.domain.repository.UserDataRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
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

    private val store = MemoryStore()

    private fun TestScope.tap(slug: String) {
        val galleryLists = GalleryLists(
            store = AppDatastore(store, StandardTestDispatcher(testScheduler)),
            repository = repository,
            limitGate = ChecklistLimitGate(remoteConfig, repository),
            paywallRepository = fake { if (it == "getSubscriptionStatus") MutableStateFlow(SubscriptionStatus.FREE) else null },
            userDataRepository = fake { if (it == "getUserData") UserData(isPremium = premium) else null },
            logger = fake { null },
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
