package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk

import android.os.Looper
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.DeskLandingItem
import com.antonchuraev.homesearchchecklist.core.common.api.DeskOnboardingLanding
import com.antonchuraev.homesearchchecklist.core.common.api.TelegramLinkKnowledge
import com.antonchuraev.homesearchchecklist.core.common.api.TelegramReminderLink
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppDatastore
import com.antonchuraev.homesearchchecklist.core.datastore.api.DeskPrefsRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.HintsRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeViewPrefsRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.InboxDisplayPrefsRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.TelegramPromoCounters
import com.antonchuraev.homesearchchecklist.core.datastore.api.TelegramPromoPrefsRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistTransactionRunner
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.DeskDao
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.DeskStateEntity
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.DeskTileEntity
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.SyncStatus
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.CompletedFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.CompletedItemsRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.usecase.EnsureInboxUseCase
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxAiEntryAnalyticsTest.FakeChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxAiEntryAnalyticsTest.FakeDisplayPrefs
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxAiEntryAnalyticsTest.FakeNavigator
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxAiEntryAnalyticsTest.FakePaywallRepository
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxAiEntryAnalyticsTest.FakeRemoteConfigProvider
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxAiEntryAnalyticsTest.FakeUserDataRepository
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxAiEntryAnalyticsTest.NoOpAttachmentStorage
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxAiEntryAnalyticsTest.NoOpCalendarEventLauncher
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxAiEntryAnalyticsTest.NoOpScheduler
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxAiEntryAnalyticsTest.NoOpSmartDateParser
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxIntent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxScreenState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxViewModel
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.usecase.GetUserLimitsUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Proxy
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * The Home tab creates a page's ViewModel before anyone opens the page, when the page has its data
 * ([homePagesWithData]). Until the page is shown that ViewModel only reads: every store and the analytics
 * here record each call that is not a read. Each test then shows the page, to prove the recorder hears it.
 *
 * ⛔ No `runTest`: the ViewModels' clock loops would hang it.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HomeBuiltAheadTest {

    private val calls = Calls()
    private val analytics = calls.watch<AnalyticsTracker>(RecordingAnalytics())
    private val logger = RecordingLogger()
    private lateinit var scope: CoroutineScope

    private val inbox = Checklist(id = 1L, name = "Inbox", items = emptyList(), isInbox = true)
    private val fill = ChecklistFill(
        id = 10L, checklistId = 1L, name = "default", isDefault = true,
        items = listOf(ChecklistFillItem(text = "Call mom", checked = false)),
    )
    private val lists = calls.watch<ChecklistRepository>(
        FakeChecklistRepository(flowOf(listOf(inbox))),
        "getDefaultFillByChecklistId" to flowOf(fill),
    )

    @Before
    fun setUp() {
        val main = UnconfinedTestDispatcher()
        Dispatchers.setMain(main)
        scope = CoroutineScope(main)
    }

    @After
    fun tearDown() {
        scope.cancel()
        Dispatchers.resetMain()
    }

    // ── Desk ─────────────────────────────────────────────────────────────────

    @Test
    fun aDeskBuiltAhead_onlyReads_andLeavesTheNewsForTheVisit() {
        val landing = DeskOnboardingLanding().apply { offer(DeskLandingItem(1L, 10L, fill.items.single().id, "Call mom", null)) }
        val vm = desk(landing)
        scope.launch { vm.screenState.collect {} }
        await("the desk with its data") { vm.screenState.value is DeskScreenState.Content }

        assertEquals(emptyList<String>(), calls.writes.toList())
        assertNull((vm.screenState.value as DeskScreenState.Content).snackbar, "the onboarding note waits for the visit")

        vm.sendIntent(DeskIntent.Started(DeskVisitSource.Tab))
        await("the onboarding note") { (vm.screenState.value as DeskScreenState.Content).snackbar?.kind == DeskOpKind.ItemAdded }
        await("the visit in the analytics") { "event ${AnalyticsEvents.Desk.VIEWED}" in calls.writes }
    }

    private fun desk(landing: DeskOnboardingLanding): DeskViewModel {
        val dao = FakeDeskDao()
        runBlocking {
            dao.insertTiles(listOf(DeskTileEntity(id = 1, tileKey = "t1", kind = "Today", size = "Large", position = 0, createdAt = 1)))
            dao.upsertState(DeskStateEntity(updatedAt = 1, syncStatus = SyncStatus.SYNCED.value))
        }
        return DeskViewModel(
            deskRepository = DeskRepository(calls.watch<DeskDao>(dao), ChecklistTransactionRunner { it() }, flowOf(false), logger),
            checklistRepository = lists,
            completedItems = object : CompletedItemsRepository {
                override fun observeItemsCompletedSince(sinceMillis: Long): Flow<List<CompletedFillItem>> = flowOf(emptyList())
            },
            deskPrefs = calls.watch<DeskPrefsRepository>(null, "getFirstTickDone" to flowOf(false), "getBriefDay" to 0L, "setBriefDay" to Unit),
            homeView = HomeViewHolder(calls.watch<HomeViewPrefsRepository>(null), analytics, logger, deskSupported = true),
            reminderScheduler = calls.watch<ChecklistReminderScheduler>(NoOpScheduler()),
            analytics = analytics,
            logger = logger,
            deps = DeskViewModelDeps(landing = landing, waitsForVisit = true),
            resolveInboxTitle = { "Inbox" },
        )
    }

    // ── List ─────────────────────────────────────────────────────────────────

    @Test
    fun aListBuiltAhead_onlyReads_andItsTelegramPromoIsNotCounted() {
        val vm = listBuiltAhead(notificationsOff = false)

        vm.sendIntent(InboxIntent.OnTelegramPromoSlotOnScreen(true))
        val shown = "event ${AnalyticsEvents.Telegram.PROMO_SHOWN}"
        await("$shown in ${calls.writes}") { shown in calls.writes && "update" in calls.writes }
    }

    @Test
    fun aListBuiltAhead_doesNotCountItsNotificationsBanner() {
        val vm = listBuiltAhead(notificationsOff = true)

        vm.sendIntent(InboxIntent.OnNotificationsStatusCheck(settingsRequired = false))
        val shown = "event ${AnalyticsEvents.NotificationsBanner.SHOWN}"
        await("$shown in ${calls.writes}") { shown in calls.writes }
    }

    private fun listBuiltAhead(notificationsOff: Boolean): InboxViewModel {
        val vm = list(notificationsOff)
        scope.launch { vm.screenState.collect {} }
        await("the list with its data") { (vm.screenState.value as? InboxScreenState.Content)?.let { state ->
            if (notificationsOff) state.notificationsBanner != null else state.telegramPromoVisible
        } == true }
        await("the Inbox check") { "ensureInbox" in calls.writes }

        // `ensureInbox` returns the stored row's id when there is one, and there is.
        assertEquals(emptyList<String>(), calls.writes.filter { it != "ensureInbox" })
        return vm
    }

    private fun list(notificationsOff: Boolean) = InboxViewModel(
        repository = lists,
        ensureInbox = EnsureInboxUseCase(lists, analytics, logger),
        reminderScheduler = calls.watch<ChecklistReminderScheduler>(
            NoOpScheduler(),
            "areNotificationsEnabled" to !notificationsOff,
            "getSupportsSystemNotifications" to true,
        ),
        displayPrefs = calls.watch<InboxDisplayPrefsRepository>(FakeDisplayPrefs()),
        navigator = FakeNavigator(),
        analytics = analytics,
        getUserLimitsUseCase = GetUserLimitsUseCase(
            remoteConfigProvider = FakeRemoteConfigProvider(),
            checklistRepository = lists,
            paywallRepository = FakePaywallRepository(),
            userDataRepository = FakeUserDataRepository(),
        ),
        attachmentStorage = NoOpAttachmentStorage(),
        calendarEventLauncher = NoOpCalendarEventLauncher(),
        smartDateParser = NoOpSmartDateParser,
        logger = logger,
        datastore = AppDatastore(
            object : DataStore<Preferences> {
                override val data: Flow<Preferences> = flowOf(emptyPreferences())
                override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
                    calls.writes += "datastore"
                    return transform(emptyPreferences())
                }
            },
        ),
        telegramLink = calls.watch<TelegramReminderLink>(null, "getTelegramLink" to flowOf(TelegramLinkKnowledge.NotLinked)),
        hintsRepository = calls.watch<HintsRepository>(null, "getTelegramPromoRetired" to flowOf(false)),
        telegramPromoPrefs = calls.watch<TelegramPromoPrefsRepository>(
            null,
            "getCounters" to flowOf(TelegramPromoCounters()),
            "update" to TelegramPromoCounters(),
        ),
    )

    // ── Recorder ─────────────────────────────────────────────────────────────

    /** Compose Resources answer from their own thread, so the wait is real time. */
    private fun await(what: String, condition: () -> Boolean) {
        val end = System.nanoTime() + 5_000_000_000L
        while (!condition()) {
            check(System.nanoTime() < end) { "never came: $what; errors: ${logger.errors}" }
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
    }

    private class Calls {
        /** Every call that is not a read, `event` with the event's name. */
        val writes = CopyOnWriteArrayList<String>()

        /** @param answers by JVM method name; the rest goes to [delegate], null = the page must not need it. */
        inline fun <reified T : Any> watch(delegate: T?, vararg answers: Pair<String, Any>): T =
            Proxy.newProxyInstance(T::class.java.classLoader, arrayOf<Class<*>>(T::class.java)) { _, method, args ->
                val name = method.name
                if (Reads.none(name::startsWith)) writes += if (name == "event") "event ${args[0]}" else name
                val answer = answers.firstOrNull { it.first == name }
                when {
                    answer != null -> answer.second
                    delegate == null -> error("${T::class.simpleName}.$name is not expected")
                    else -> try {
                        method.invoke(delegate, *(args ?: emptyArray()))
                    } catch (e: InvocationTargetException) {
                        throw e.targetException
                    }
                }
            } as T
    }

    private companion object {
        val Reads = listOf("get", "observe", "count", "is", "has", "are", "can", "toString", "hashCode")
    }
}
