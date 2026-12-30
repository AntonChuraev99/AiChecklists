package com.antonchuraev.homesearchchecklist.feature.home.presentation.detail

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.antonchuraev.homesearchchecklist.core.common.api.AiEntrySource
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyzeInputKind
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppDatastore
import com.antonchuraev.homesearchchecklist.core.navigation.api.AppNavEvent
import com.antonchuraev.homesearchchecklist.core.navigation.api.AppNavRoute
import com.antonchuraev.homesearchchecklist.core.navigation.api.AppNavigator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.RemoteConfigDefaults
import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.RemoteConfigKeys
import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.RemoteConfigProvider
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistReminderInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistRepeatInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ItemReminderInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatEndCondition
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.reminder.ReminderCoordinator
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.ReminderTab
import com.antonchuraev.homesearchchecklist.feature.home.presentation.exactalarm.ExactAlarmAsk
import com.antonchuraev.homesearchchecklist.feature.home.presentation.fullscreen.FullScreenAsk
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.Entitlements
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.LoginResult
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.PaywallOffering
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.PurchaseResult
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.RestoreResult
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.SubscriptionStatus
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.repository.PaywallRepository
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.usecase.GetUserLimitsUseCase
import com.antonchuraev.homesearchchecklist.feature.user.domain.model.RegistrationData
import com.antonchuraev.homesearchchecklist.feature.user.domain.model.UserData
import com.antonchuraev.homesearchchecklist.feature.user.domain.repository.UserDataRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet.ItemCheckWriter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okio.Path.Companion.toPath
import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * TDD tests for per-item reminder intents in ChecklistDetailViewModel (Phase 4).
 *
 * Covers:
 * - OnItemReminderClick: opens sheet for item with/without existing reminder
 * - OnSaveItemReminder: one-shot and recurring cases, prior schedule cancellation
 * - OnRemoveItemReminder: cancels both alarms, clears fields, closes sheet
 * - OnDismissItemReminderSheet: closes without persistence
 * - OnItemCheckedChange: cancels alarm when item has active reminder
 * - Free-tier gate: navigates to paywall when at limit, allows editing existing reminder
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ChecklistDetailItemReminderTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var repository: FakeChecklistRepository
    private lateinit var scheduler: FakeReminderScheduler
    private lateinit var navigator: FakeAppNavigator

    // A fill item with no reminder
    private val itemNoReminder = ChecklistFillItem("Task A", checked = false)

    // A fill item with an active one-shot reminder
    private val itemWithOneShotReminder = ChecklistFillItem(
        text = "Task B",
        checked = false,
    ).withReminderAt(System.currentTimeMillis() + 3_600_000L)

    // A fill item with an active repeat reminder
    private val repeatRule = ReminderRepeatRule(
        type = RepeatType.DAILY,
        interval = 1,
        weekDays = null,
        endCondition = RepeatEndCondition.Never,
        resetChecks = false
    )
    private val itemWithRepeatReminder = ChecklistFillItem(
        text = "Task C",
        checked = false,
    ).withRepeatRule(repeatRule, 9 * 60, System.currentTimeMillis() + 86_400_000L)

    private val testChecklist = Checklist(
        id = 1L,
        name = "Test",
        items = listOf(
            ChecklistItem("Task A"),
            ChecklistItem("Task B"),
            ChecklistItem("Task C"),
        )
    )

    private val testFill = ChecklistFill(
        id = 10L,
        checklistId = 1L,
        name = "",
        items = listOf(itemNoReminder, itemWithOneShotReminder, itemWithRepeatReminder),
        createdAt = 0L,
        isDefault = true
    )

    @BeforeTest
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        repository = FakeChecklistRepository().apply {
            storedChecklist = testChecklist
            defaultFillFlow.value = testFill
        }
        scheduler = FakeReminderScheduler()
        navigator = FakeAppNavigator()
    }

    @AfterTest
    fun tearDown() {
        // A write left waiting would hold the shared queue for the next test.
        repository.gate?.complete(Unit)
        Dispatchers.resetMain()
    }

    private fun TestScope.store() = AppDatastore(
        PreferenceDataStoreFactory.createWithPath(scope = backgroundScope) {
            "build/test_prefs_item_reminder_${Random.nextLong()}.preferences_pb".toPath()
        },
        testDispatcher
    )

    private fun TestScope.createViewModel(
        paywallRepository: FakePaywallRepository = FakePaywallRepository(),
        maxRemindersFree: Long = RemoteConfigDefaults.MAX_RECURRING_REMINDERS_FREE,
        exactAlarmAsk: ExactAlarmAsk? = null,
        fullScreenAsk: FullScreenAsk? = null,
    ): ChecklistDetailViewModel {
        val datastore = store()
        return ChecklistDetailViewModel(
            checklistId = 1L,
            repository = repository,
            navigator = navigator,
            getUserLimitsUseCase = GetUserLimitsUseCase(
                FakeRemoteConfigProvider(maxRemindersFree),
                repository,
                paywallRepository,
                FakeUserDataRepository()
            ),
            analyticsTracker = FakeAnalyticsTracker(),
            reminderScheduler = scheduler,
            datastore = datastore,
            smartDateParser = FakeSmartDateParser(),
            attachmentStorage = FakeAttachmentStorage(),
            calendarEventLauncher = FakeCalendarEventLauncher(),
            logger = NoOpAppLogger,
            appScope = appScopeDouble(testDispatcher),
            exactAlarmAsk = exactAlarmAsk,
            fullScreenAsk = fullScreenAsk,
        )
    }

    private fun contentState(vm: ChecklistDetailViewModel): ChecklistDetailState.Content =
        vm.screenState.value as ChecklistDetailState.Content

    // ── Exact time ─────────────────────────────────────────────────────────

    private val late = object : ChecklistReminderScheduler by FakeReminderScheduler() {
        override fun canScheduleExactAlarms() = false
        override fun areNotificationsEnabled() = true
    }

    @Test
    fun aSavedReminderAsksForExactTime_theOpenedSheetDoesNot() = runTest {
        val ask = ExactAlarmAsk(late, ReminderCoordinator(repository, late), store(), NoOpAppLogger, appScopeDouble(testDispatcher))
        val vm = createViewModel(exactAlarmAsk = ask)
        vm.onIntent(ChecklistDetailIntent.OnItemReminderClick(itemNoReminder.id))
        assertEquals(ExactAlarmAsk.Phase.Idle, ask.phase.value)

        val at = System.currentTimeMillis() + 7_200_000L
        vm.onIntent(ChecklistDetailIntent.OnSaveItemReminder(itemNoReminder.id, reminderAt = at, repeatRule = null, repeatTimeOfDayMinutes = null, fullScreen = false))
        assertEquals(at, repository.lastUpdatedFill?.items?.first { it.id == itemNoReminder.id }?.reminderAt)
        // The preferences file is read on its own thread.
        withContext(Dispatchers.Default) { withTimeout(5_000) { ask.phase.first { it == ExactAlarmAsk.Phase.Shown } } }
    }

    // ── Full screen ────────────────────────────────────────────────────────

    @Test
    fun theFullScreenSwitchOfAStoredReminderOutlivesBack() = runTest {
        val vm = createViewModel()
        for (item in listOf(itemWithOneShotReminder, itemWithRepeatReminder)) {
            vm.onIntent(ChecklistDetailIntent.OnItemReminderClick(item.id))
            vm.onIntent(ChecklistDetailIntent.OnItemReminderFullScreenToggled(true))
            vm.onIntent(ChecklistDetailIntent.OnDismissItemReminderSheet)
            assertEquals(item.withReminderFullScreen(true), repository.lastUpdatedFill?.items?.first { it.id == item.id })
        }
    }

    @Test
    fun withNoDateTheFullScreenSwitchIsADraft() = runTest {
        val vm = createViewModel()
        vm.onIntent(ChecklistDetailIntent.OnItemReminderClick(itemNoReminder.id))
        vm.onIntent(ChecklistDetailIntent.OnItemReminderFullScreenToggled(true))
        assertTrue(contentState(vm).itemReminderFullScreen)
        assertNull(repository.lastUpdatedFill)
    }

    private val notAllowed = object : ChecklistReminderScheduler by FakeReminderScheduler() {
        override fun canUseFullScreenIntent() = false
        override fun areNotificationsEnabled() = true
    }

    private fun TestScope.fullScreenAsk() = FullScreenAsk(notAllowed, store(), NoOpAppLogger, appScopeDouble(testDispatcher))

    private suspend fun assertAsks(ask: FullScreenAsk) {
        // The preferences file is read on its own thread.
        withContext(Dispatchers.Default) { withTimeout(5_000) { ask.shown.first { it } } }
    }

    @Test
    fun turningFullScreenOnAsksForThePermission() = runTest {
        val ofTask = fullScreenAsk()
        createViewModel(fullScreenAsk = ofTask).run {
            onIntent(ChecklistDetailIntent.OnItemReminderClick(itemWithOneShotReminder.id))
            onIntent(ChecklistDetailIntent.OnItemReminderFullScreenToggled(true))
        }
        assertAsks(ofTask)

        val ofList = fullScreenAsk()
        createViewModel(fullScreenAsk = ofList).onIntent(ChecklistDetailIntent.OnChecklistReminderFullScreenToggled(true))
        assertAsks(ofList)
    }

    @Test
    fun aDateSavedWithFullScreenAlreadyOnAsksForThePermission() = runTest {
        val ask = fullScreenAsk()
        val on = itemWithOneShotReminder.withReminderFullScreen(true)
        repository.defaultFillFlow.value = testFill.copy(items = listOf(on))
        createViewModel(fullScreenAsk = ask).onIntent(ChecklistDetailIntent.OnItemDateSet(on.id, System.currentTimeMillis() + 7_200_000L))
        assertAsks(ask)
    }

    // ── OnItemReminderClick ────────────────────────────────────────────────

    @Test
    fun onItemReminderClick_opensItemSheet_forItemWithoutReminder() = runTest {
        val vm = createViewModel()
        vm.onIntent(ChecklistDetailIntent.OnItemReminderClick(itemNoReminder.id))

        val state = contentState(vm)
        assertEquals(itemNoReminder.id, state.itemReminderSheetFor)
    }

    @Test
    fun onItemReminderClick_opensItemSheet_forItemWithExistingReminder() = runTest {
        val vm = createViewModel()
        vm.onIntent(ChecklistDetailIntent.OnItemReminderClick(itemWithOneShotReminder.id))

        val state = contentState(vm)
        assertEquals(itemWithOneShotReminder.id, state.itemReminderSheetFor)
    }

    @Test
    fun onItemReminderClick_defaultTab_isREPEAT_whenItemHasRepeatButNoOneShot() = runTest {
        val vm = createViewModel()
        vm.onIntent(ChecklistDetailIntent.OnItemReminderClick(itemWithRepeatReminder.id))

        val state = contentState(vm)
        assertEquals(itemWithRepeatReminder.id, state.itemReminderSheetFor)
        assertEquals(ReminderTab.REPEAT, state.activeItemReminderTab)
    }

    @Test
    fun onItemReminderClick_withRepeatRule_populatesPendingConfigWithSavedTime() = runTest {
        // Bug regression: opening per-item reminder sheet for an item with active
        // repeat must populate pendingRepeatConfig from item.repeatRule and
        // item.repeatTimeOfDayMinutes — otherwise CurrentRepeatCard / TimePicker
        // show default 09:00 instead of the saved value.
        val savedTimeMinutes = 12 * 60 // 12:00
        val itemWithCustomTime = ChecklistFillItem(text = "Task D", checked = false)
            .withRepeatRule(repeatRule, savedTimeMinutes, System.currentTimeMillis() + 86_400_000L)
        repository.defaultFillFlow.value = testFill.copy(
            items = testFill.items + itemWithCustomTime
        )

        val vm = createViewModel()
        vm.onIntent(ChecklistDetailIntent.OnItemReminderClick(itemWithCustomTime.id))

        val state = contentState(vm)
        assertEquals(ReminderTab.REPEAT, state.activeItemReminderTab)
        val config = state.pendingRepeatConfig
        assertNotNull(config, "pendingRepeatConfig must be initialised from item.repeatRule")
        assertEquals(12, config.timeHour)
        assertEquals(0, config.timeMinute)
        assertEquals(RepeatType.DAILY, config.type)
    }

    @Test
    fun onItemReminderClick_thenDismiss_clearsPendingConfig() = runTest {
        // Without clearing pendingRepeatConfig on dismiss, opening another item's
        // sheet would show the previous item's time/type.
        val vm = createViewModel()
        vm.onIntent(ChecklistDetailIntent.OnItemReminderClick(itemWithRepeatReminder.id))
        assertNotNull(contentState(vm).pendingRepeatConfig)

        vm.onIntent(ChecklistDetailIntent.OnDismissItemReminderSheet)

        val state = contentState(vm)
        assertNull(state.itemReminderSheetFor)
        assertNull(state.pendingRepeatConfig)
        assertNull(state.repeatRuleSummary)
    }

    // ── Free-tier gate ─────────────────────────────────────────────────────

    @Test
    fun onItemReminderClick_freeUserAtLimit_opensLockedSheet_doesNotNavigatePaywall() = runTest {
        // Free user, the limit is already reached, item has no reminder
        repository.activeRemindersCount = 5
        val vm = createViewModel(paywallRepository = FakePaywallRepository(SubscriptionStatus.FREE))

        vm.onIntent(ChecklistDetailIntent.OnItemReminderClick(itemNoReminder.id))

        assertNull(navigator.lastPaywallSource)
        assertEquals(itemNoReminder.id, contentState(vm).itemReminderSheetFor)
        assertTrue(contentState(vm).itemReminderSheetLocked)
    }

    @Test
    fun onItemReminderClick_freeUserAtLimit_butItemAlreadyHasReminder_opensSheet() = runTest {
        // Free user, at limit, but editing an EXISTING item reminder — should be allowed
        repository.activeRemindersCount = 5
        val vm = createViewModel(paywallRepository = FakePaywallRepository(SubscriptionStatus.FREE))

        vm.onIntent(ChecklistDetailIntent.OnItemReminderClick(itemWithOneShotReminder.id))

        // Should open sheet, NOT navigate to paywall
        assertNull(navigator.lastPaywallSource)
        assertEquals(itemWithOneShotReminder.id, contentState(vm).itemReminderSheetFor)
    }

    /** The kept date of a reminder that already rang is not a pass around the free limit. */
    @Test
    fun onItemReminderClick_freeUserAtLimit_itemWhoseReminderAlreadyRang_opensLockedSheet() = runTest {
        repository.activeRemindersCount = 5
        val fired = itemNoReminder.withReminderAt(System.currentTimeMillis() - 3_600_000L)
        repository.defaultFillFlow.value = testFill.copy(items = listOf(fired, itemWithOneShotReminder))
        val vm = createViewModel(paywallRepository = FakePaywallRepository(SubscriptionStatus.FREE))

        vm.onIntent(ChecklistDetailIntent.OnItemReminderClick(fired.id))

        assertTrue(contentState(vm).itemReminderSheetLocked)
    }

    @Test
    fun onItemReminderClick_premiumUser_atLimit_opensSheetAnyway() = runTest {
        repository.activeRemindersCount = 5
        val premiumStatus = SubscriptionStatus(isActive = true, activeEntitlements = setOf(Entitlements.PREMIUM))
        val vm = createViewModel(paywallRepository = FakePaywallRepository(premiumStatus))

        vm.onIntent(ChecklistDetailIntent.OnItemReminderClick(itemNoReminder.id))

        assertNull(navigator.lastPaywallSource)
        assertEquals(itemNoReminder.id, contentState(vm).itemReminderSheetFor)
    }

    /** Two served values, so that a number written in the code cannot pass. */
    @Test
    fun onItemReminderClick_locksOnlyAtTheServedLimit() = runTest {
        for (limit in listOf(5, 7)) {
            val vm = createViewModel(maxRemindersFree = limit.toLong())
            for (active in 0..limit) {
                repository.activeRemindersCount = active
                vm.onIntent(ChecklistDetailIntent.OnItemReminderClick(itemNoReminder.id))
                assertEquals(active == limit, contentState(vm).itemReminderSheetLocked, "limit $limit, active $active")
            }
        }
    }

    /** The Repeat chip of a task that is being created. */
    @Test
    fun onItemCreateRepeatRequested_locksOnlyAtTheServedLimit() = runTest {
        for (limit in listOf(5, 7)) {
            val vm = createViewModel(maxRemindersFree = limit.toLong())
            for (active in 0..limit) {
                repository.activeRemindersCount = active
                vm.onIntent(ChecklistDetailIntent.OnItemCreateRepeatRequested)
                assertEquals(active == limit, contentState(vm).itemCreateRepeatSheetLocked, "limit $limit, active $active")
            }
        }
    }

    /** The calendar of the new task: a one-off date asks no limit, as its chips never did. Only Repeat does. */
    @Test
    fun onItemCreateReminderSheet_atTheLimit_locksTheRepeatTabOnly() = runTest {
        for (limit in listOf(5, 7)) {
            val vm = createViewModel(maxRemindersFree = limit.toLong())
            for (active in listOf(limit - 1, limit)) {
                repository.activeRemindersCount = active
                vm.onIntent(ChecklistDetailIntent.OnItemCreateReminderSheetRequested)
                assertTrue(contentState(vm).itemCreateRepeatSheetOpen)
                assertEquals(ReminderTab.ONCE, contentState(vm).activeReminderTab)
                assertEquals(false, contentState(vm).itemCreateRepeatSheetLocked, "Once, limit $limit, active $active")

                vm.onIntent(ChecklistDetailIntent.OnItemCreateRepeatTabSelected(ReminderTab.REPEAT))
                assertEquals(ReminderTab.REPEAT, contentState(vm).activeReminderTab)
                assertEquals(active == limit, contentState(vm).itemCreateRepeatSheetLocked, "Repeat, limit $limit, active $active")
                assertEquals(active == limit, contentState(vm).pendingRepeatConfig == null)
            }
            // The date of the new task is still free to set at the limit.
            val at = System.currentTimeMillis() + 3_600_000L
            vm.onIntent(ChecklistDetailIntent.OnItemCreateReminderSheetRequested)
            vm.onIntent(ChecklistDetailIntent.OnItemCreateReminderSet(at))
            assertEquals(at, contentState(vm).itemCreateReminderAt)
            assertEquals(false, contentState(vm).itemCreateRepeatSheetOpen)
        }
        assertNull(navigator.lastPaywallSource)
    }

    // ── OnSaveItemReminder (one-shot) ──────────────────────────────────────

    @Test
    fun onSaveItemReminder_oneShot_persistsAndSchedules() = runTest {
        val vm = createViewModel()
        val triggerAt = System.currentTimeMillis() + 3_600_000L
        vm.onIntent(ChecklistDetailIntent.OnItemReminderClick(itemNoReminder.id))

        vm.onIntent(ChecklistDetailIntent.OnSaveItemReminder(
            itemId = itemNoReminder.id,
            reminderAt = triggerAt,
            repeatRule = null,
            repeatTimeOfDayMinutes = null,
            fullScreen = false
        ))

        // Fill should be persisted with the reminder
        val savedFill = repository.lastUpdatedFill
        assertNotNull(savedFill)
        val savedItem = savedFill.items.firstOrNull { it.id == itemNoReminder.id }
        assertNotNull(savedItem)
        assertEquals(triggerAt, savedItem.reminderAt)

        // Scheduler should have been called
        assertTrue(scheduler.scheduledItemReminders.any {
            it.itemId == itemNoReminder.id && it.triggerAtMillis == triggerAt
        })

        // Sheet should be closed
        assertNull(contentState(vm).itemReminderSheetFor)
    }

    /** A done task never rings, so asking to be reminded of it means it is not done. */
    @Test
    fun onSaveItemReminder_onADoneItem_reopensIt() = runTest {
        val done = itemNoReminder.withChecked(true, 1_000L)
        repository.defaultFillFlow.value = testFill.copy(items = listOf(done))
        val vm = createViewModel()
        val triggerAt = System.currentTimeMillis() + 3_600_000L

        vm.onIntent(ChecklistDetailIntent.OnSaveItemReminder(done.id, triggerAt, repeatRule = null, repeatTimeOfDayMinutes = null, fullScreen = false))

        assertEquals(itemNoReminder.withReminderAt(triggerAt), repository.lastUpdatedFill?.items?.single())
    }

    @Test
    fun onSaveItemReminder_recurring_persistsAndSchedules() = runTest {
        val vm = createViewModel()
        val rule = ReminderRepeatRule(
            type = RepeatType.DAILY,
            interval = 1,
            weekDays = null,
            endCondition = RepeatEndCondition.Never,
            resetChecks = false
        )
        vm.onIntent(ChecklistDetailIntent.OnItemReminderClick(itemNoReminder.id))

        vm.onIntent(ChecklistDetailIntent.OnSaveItemReminder(
            itemId = itemNoReminder.id,
            reminderAt = null,
            repeatRule = rule,
            repeatTimeOfDayMinutes = 9 * 60,
            fullScreen = false
        ))

        val savedFill = repository.lastUpdatedFill
        assertNotNull(savedFill)
        val savedItem = savedFill.items.firstOrNull { it.id == itemNoReminder.id }
        assertNotNull(savedItem)
        assertEquals(rule, savedItem.repeatRule)
        assertEquals(9 * 60, savedItem.repeatTimeOfDayMinutes)
        assertNotNull(savedItem.repeatNextAt)

        // Repeat scheduler called
        assertTrue(scheduler.scheduledItemRepeats.any { it.itemId == itemNoReminder.id })

        assertNull(contentState(vm).itemReminderSheetFor)
    }

    @Test
    fun onSaveItemReminder_switchOneShotToRecurring_cancelsPriorOneShotFirst() = runTest {
        val vm = createViewModel()
        // Item already has a one-shot reminder
        val newRule = ReminderRepeatRule(
            type = RepeatType.DAILY,
            interval = 1,
            weekDays = null,
            endCondition = RepeatEndCondition.Never,
            resetChecks = false
        )
        vm.onIntent(ChecklistDetailIntent.OnItemReminderClick(itemWithOneShotReminder.id))

        vm.onIntent(ChecklistDetailIntent.OnSaveItemReminder(
            itemId = itemWithOneShotReminder.id,
            reminderAt = null,
            repeatRule = newRule,
            repeatTimeOfDayMinutes = 9 * 60,
            fullScreen = false
        ))

        // Both cancel methods called for the old alarm before scheduling new
        assertTrue(scheduler.cancelledItemReminders.any { it == itemWithOneShotReminder.id })
        assertTrue(scheduler.cancelledItemRepeats.any { it == itemWithOneShotReminder.id })
        // New repeat was scheduled
        assertTrue(scheduler.scheduledItemRepeats.any { it.itemId == itemWithOneShotReminder.id })
    }

    // ── A repeat out of the task's own date ────────────────────────────────

    private val ownDate = LocalDate.now().plusDays(40).atTime(17, 36).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    /** What the sheet's Save sends. */
    private fun saveRepeat(vm: ChecklistDetailViewModel, itemId: String) {
        val config = assertNotNull(contentState(vm).pendingRepeatConfig)
        vm.onIntent(
            ChecklistDetailIntent.OnSaveItemReminder(
                itemId, null, config.toRule(), config.timeHour * 60 + config.timeMinute, fullScreen = false, config.startAt,
            ),
        )
    }

    @Test
    fun aRepeat_startsOnTheTasksDateAndTime_byBothWaysIntoTheTab() = runTest {
        val rent = itemNoReminder.withReminderAt(ownDate)
        val ways = listOf(
            listOf(ChecklistDetailIntent.OnItemRepeatClick(rent.id)),
            listOf(ChecklistDetailIntent.OnItemReminderClick(rent.id), ChecklistDetailIntent.OnItemReminderTabSelected(ReminderTab.REPEAT)),
        )
        for (way in ways) for (type in RepeatType.entries) {
            repository.defaultFillFlow.value = testFill.copy(items = listOf(rent))
            val vm = createViewModel()
            way.forEach(vm::onIntent)
            val config = assertNotNull(contentState(vm).pendingRepeatConfig)
            vm.onIntent(ChecklistDetailIntent.OnSmartPresetSelected(config.copy(type = type)))
            saveRepeat(vm, rent.id)

            assertEquals(itemNoReminder.withRepeatRule(ReminderRepeatRule(type), 17 * 60 + 36, ownDate), repository.lastUpdatedFill?.items?.single(), "$type")
            assertEquals(ownDate, scheduler.scheduledItemRepeats.last().triggerAtMillis, "$type")
        }
    }

    @Test
    fun aStoredSeries_openedAndSaved_staysWhereItWas() = runTest {
        val series = itemNoReminder.withRepeatRule(ReminderRepeatRule(RepeatType.MONTHLY), 17 * 60 + 36, ownDate)
        repository.defaultFillFlow.value = testFill.copy(items = listOf(series))
        val vm = createViewModel()

        vm.onIntent(ChecklistDetailIntent.OnItemReminderClick(series.id))
        saveRepeat(vm, series.id)

        assertEquals(series, repository.lastUpdatedFill?.items?.single())
    }

    /** The picker leaves the sheet for good: the next one must not start on this task's date. */
    @Test
    fun theDatePicker_dropsTheRepeatOfTheSheetItLeft() = runTest {
        repository.defaultFillFlow.value = testFill.copy(items = listOf(itemNoReminder.withReminderAt(ownDate)))
        val vm = createViewModel()

        vm.onIntent(ChecklistDetailIntent.OnItemRepeatClick(itemNoReminder.id))
        assertNotNull(contentState(vm).pendingRepeatConfig)
        vm.onIntent(ChecklistDetailIntent.OnCustomDateRequested)

        assertNull(contentState(vm).pendingRepeatConfig)
    }

    // ── Ticking in a list that deletes done tasks ──────────────────────────

    /** A repeating task is done for its day only: deleting it would take its next days away too. */
    @Test
    fun autoDelete_keepsARepeatingTask_andSetsItsNextAlarm() = runTest {
        repository.storedChecklist = testChecklist.copy(autoDeleteCompleted = true)
        val vm = createViewModel()

        vm.onIntent(ChecklistDetailIntent.OnItemCheckedChange(itemWithRepeatReminder.id, true))

        val items = assertNotNull(repository.lastUpdatedFill).items
        assertEquals(testFill.items.map { it.id }, items.map { it.id })
        assertTrue(items.last().checked)
        assertEquals(testChecklist.items, contentState(vm).checklist.items)
        assertTrue(scheduler.scheduledItemRepeats.any { it.itemId == itemWithRepeatReminder.id })
    }

    @Test
    fun autoDelete_removesAOneTimeTask_andTheLastTimeOfARepeat() = runTest {
        val last = itemWithRepeatReminder.withRepeatRule(
            repeatRule.copy(endCondition = RepeatEndCondition.AfterCount(1)), 9 * 60, System.currentTimeMillis(),
        )
        repository.storedChecklist = testChecklist.copy(autoDeleteCompleted = true)
        for (done in listOf(itemWithOneShotReminder, last)) {
            repository.defaultFillFlow.value = testFill.copy(items = listOf(itemNoReminder, done))
            createViewModel().onIntent(ChecklistDetailIntent.OnItemCheckedChange(done.id, true))
            assertEquals(listOf(itemNoReminder), repository.lastUpdatedFill?.items)
        }
    }

    // ── "Delete completed" ─────────────────────────────────────────────────

    @Test
    fun deleteCompleted_keepsARepeatThatComesBack() = runTest {
        val now = System.currentTimeMillis()
        val plain = itemNoReminder.withChecked(true, now)
        repository.defaultFillFlow.value =
            testFill.copy(items = listOf(plain, itemWithOneShotReminder, itemWithRepeatReminder.withChecked(true, now)))
        val vm = createViewModel()

        vm.onIntent(ChecklistDetailIntent.OnDeleteCompletedItems)

        assertEquals(listOf("Task B", "Task C"), contentState(vm).checklist.items.map { it.text })
        assertEquals(listOf(plain), contentState(vm).pendingUndoCompleted?.rows?.map { it.value })
        assertNull(contentState(vm).snackbarMessage)
    }

    @Test
    fun deleteCompleted_whenOnlySuchRepeatsAreDone_saysThereIsNothingToDelete() = runTest {
        val tablets = itemWithRepeatReminder.withChecked(true, System.currentTimeMillis())
        repository.defaultFillFlow.value = testFill.copy(items = listOf(itemNoReminder, tablets))
        val vm = createViewModel()

        vm.onIntent(ChecklistDetailIntent.OnDeleteCompletedItems)

        assertEquals(testChecklist.items, contentState(vm).checklist.items)
        assertNull(contentState(vm).pendingUndoCompleted)
        assertEquals("nothing_to_delete", contentState(vm).snackbarMessage)
        assertFalse(contentState(vm).showOverflowSheet)
    }

    // ── OnRemoveItemReminder ───────────────────────────────────────────────

    @Test
    fun onRemoveItemReminder_cancelsAndClearsAndClosesSheet() = runTest {
        val vm = createViewModel()
        vm.onIntent(ChecklistDetailIntent.OnItemReminderClick(itemWithOneShotReminder.id))
        // Ensure sheet is open
        assertEquals(itemWithOneShotReminder.id, contentState(vm).itemReminderSheetFor)

        vm.onIntent(ChecklistDetailIntent.OnRemoveItemReminder(itemWithOneShotReminder.id))

        // Both cancel calls made (defensive)
        assertTrue(scheduler.cancelledItemReminders.any { it == itemWithOneShotReminder.id })
        assertTrue(scheduler.cancelledItemRepeats.any { it == itemWithOneShotReminder.id })

        // Persisted with cleared reminder
        val savedFill = repository.lastUpdatedFill
        assertNotNull(savedFill)
        val savedItem = savedFill.items.firstOrNull { it.id == itemWithOneShotReminder.id }
        assertNotNull(savedItem)
        assertNull(savedItem.reminderAt)
        assertNull(savedItem.repeatRule)

        // Sheet closed
        assertNull(contentState(vm).itemReminderSheetFor)
    }

    // ── OnDismissItemReminderSheet ─────────────────────────────────────────

    @Test
    fun onDismissItemReminderSheet_closesWithoutPersistence() = runTest {
        val vm = createViewModel()
        vm.onIntent(ChecklistDetailIntent.OnItemReminderClick(itemNoReminder.id))
        assertEquals(itemNoReminder.id, contentState(vm).itemReminderSheetFor)

        vm.onIntent(ChecklistDetailIntent.OnDismissItemReminderSheet)

        assertNull(contentState(vm).itemReminderSheetFor)
        // No updateFill calls should have happened from dismiss alone
        assertNull(repository.lastUpdatedFill)
        assertTrue(scheduler.cancelledItemReminders.isEmpty())
        assertTrue(scheduler.cancelledItemRepeats.isEmpty())
        assertTrue(scheduler.scheduledItemReminders.isEmpty())
    }

    // ── OnItemReminderTabSelected ──────────────────────────────────────────

    @Test
    fun onItemReminderTabSelected_updatesTab() = runTest {
        val vm = createViewModel()
        vm.onIntent(ChecklistDetailIntent.OnItemReminderTabSelected(ReminderTab.REPEAT))
        assertEquals(ReminderTab.REPEAT, contentState(vm).activeItemReminderTab)

        vm.onIntent(ChecklistDetailIntent.OnItemReminderTabSelected(ReminderTab.ONCE))
        assertEquals(ReminderTab.ONCE, contentState(vm).activeItemReminderTab)
    }

    // ── OnItemCheckedChange cleanup ────────────────────────────────────────

    @Test
    fun onItemCheckedChange_withActiveReminder_cancelsAlarm() = runTest {
        val vm = createViewModel()

        vm.onIntent(ChecklistDetailIntent.OnItemCheckedChange(itemWithOneShotReminder.id, true))

        // Both cancel methods called
        assertTrue(scheduler.cancelledItemReminders.any { it == itemWithOneShotReminder.id })
        assertTrue(scheduler.cancelledItemRepeats.any { it == itemWithOneShotReminder.id })

        // Persisted with the reminder kept: an untick brings it back (owner decision 2026-12-22)
        val savedFill = repository.lastUpdatedFill
        assertNotNull(savedFill)
        val savedItem = savedFill.items.firstOrNull { it.id == itemWithOneShotReminder.id }
        assertNotNull(savedItem)
        assertTrue(savedItem.checked)
        assertEquals(itemWithOneShotReminder.reminderAt, savedItem.reminderAt)
    }

    @Test
    fun onItemCheckedChange_withActiveRepeatReminder_cancelsAlarm() = runTest {
        val vm = createViewModel()

        vm.onIntent(ChecklistDetailIntent.OnItemCheckedChange(itemWithRepeatReminder.id, true))

        assertTrue(scheduler.cancelledItemReminders.any { it == itemWithRepeatReminder.id })
        assertTrue(scheduler.cancelledItemRepeats.any { it == itemWithRepeatReminder.id })

        val savedFill = repository.lastUpdatedFill
        assertNotNull(savedFill)
        val savedItem = savedFill.items.firstOrNull { it.id == itemWithRepeatReminder.id }
        assertNotNull(savedItem)
        assertEquals(itemWithRepeatReminder.repeatRule, savedItem.repeatRule)
        assertEquals(itemWithRepeatReminder.repeatNextAt, savedItem.repeatNextAt)
    }

    @Test
    fun onItemCheckedChange_untick_restoresTheReminderAndItsAlarm() = runTest {
        val done = itemWithOneShotReminder.withChecked(true, System.currentTimeMillis())
        repository.defaultFillFlow.value = testFill.copy(items = listOf(done))
        val vm = createViewModel()

        vm.onIntent(ChecklistDetailIntent.OnItemCheckedChange(done.id, false))

        assertEquals(itemWithOneShotReminder, repository.lastUpdatedFill?.items?.single())
        assertEquals(
            ScheduledItemReminder(1L, 10L, done.id, itemWithOneShotReminder.reminderAt!!),
            scheduler.scheduledItemReminders.single(),
        )
    }

    @Test
    fun twoTicksBeforeTheDatabaseAnswers_areBothKept() = runTest {
        val vm = createViewModel()

        vm.onIntent(ChecklistDetailIntent.OnItemCheckedChange(itemNoReminder.id, true))
        vm.onIntent(ChecklistDetailIntent.OnItemCheckedChange(itemWithOneShotReminder.id, true))

        val done = setOf(itemNoReminder.id, itemWithOneShotReminder.id)
        assertEquals(done, contentState(vm).defaultFill!!.items.filter { it.checked }.map { it.id }.toSet())
        assertEquals(done, repository.lastUpdatedFill!!.items.filter { it.checked }.map { it.id }.toSet())
    }

    @Test
    fun aLateOldEmission_doesNotTakeASecondTickOff() = runTest {
        repository.stores = true
        repository.emits = false
        val vm = createViewModel()
        fun shown() = contentState(vm).defaultFill!!.items.filter { it.checked }.map { it.text }.toSet()

        vm.onIntent(ChecklistDetailIntent.OnItemCheckedChange(itemNoReminder.id, true))
        val afterTheFirst = repository.lastUpdatedFill!!
        vm.onIntent(ChecklistDetailIntent.OnItemCheckedChange(itemWithOneShotReminder.id, true))
        repository.defaultFillFlow.value = afterTheFirst
        assertEquals(setOf("Task A", "Task B"), shown())

        repository.defaultFillFlow.value = repository.lastUpdatedFill
        assertEquals(setOf("Task A", "Task B"), shown())
        // The database owns the rows again: an untick made elsewhere shows.
        repository.defaultFillFlow.value = afterTheFirst
        assertEquals(setOf("Task A"), shown())
    }

    @Test
    fun aFailedTick_goesBack_andSaysSo() = runTest {
        repository.failure = IllegalStateException("disk full")
        val vm = createViewModel()

        vm.onIntent(ChecklistDetailIntent.OnItemCheckedChange(itemNoReminder.id, true))

        assertEquals(emptyList(), contentState(vm).defaultFill!!.items.filter { it.checked })
        assertEquals("item_update_failed", contentState(vm).snackbarMessage)
    }

    /** Whatever is written while another write runs keeps what that one wrote. */
    @Test
    fun aNoteARenameAndTicksAtOnce_areAllKept() = runTest {
        repository.stores = true
        val vm = createViewModel()
        val gate = CompletableDeferred<Unit>()
        repository.gate = gate

        vm.onIntent(ChecklistDetailIntent.OnAddNoteClick(itemNoReminder.id))
        vm.onIntent(ChecklistDetailIntent.OnNoteChanged("two litres"))
        vm.onIntent(ChecklistDetailIntent.OnSaveNote)
        vm.onIntent(ChecklistDetailIntent.OnItemCheckedChange(itemNoReminder.id, true))
        vm.onIntent(ChecklistDetailIntent.OnStartItemTextEdit(itemWithOneShotReminder.id))
        vm.onIntent(ChecklistDetailIntent.OnItemTextDraftChange("Renamed"))
        vm.onIntent(ChecklistDetailIntent.OnConfirmItemTextEdit)
        vm.onIntent(ChecklistDetailIntent.OnItemCheckedChange(itemWithRepeatReminder.id, true))
        gate.complete(Unit)

        val (a, b, c) = repository.lastUpdatedFill!!.items.sortedBy { it.id != itemNoReminder.id }.let { all ->
            listOf(itemNoReminder, itemWithOneShotReminder, itemWithRepeatReminder).map { i -> all.single { it.id == i.id } }
        }
        assertEquals("two litres" to true, a.note to a.checked)
        assertEquals("Renamed", b.text)
        assertTrue(c.checked)
    }

    /** A notification, the desk: another screen writes the same list while this one is open. */
    @Test
    fun aNote_keepsATickMadeOutsideThisScreen() = runTest {
        repository.stores = true
        repository.emits = false
        val vm = createViewModel()
        ItemCheckWriter(repository, scheduler, FakeAnalyticsTracker(), NoOpAppLogger)
            .setChecked(1L, null, itemWithOneShotReminder.id, checked = true, source = "notification")

        vm.onIntent(ChecklistDetailIntent.OnAddNoteClick(itemNoReminder.id))
        vm.onIntent(ChecklistDetailIntent.OnNoteChanged("two litres"))
        vm.onIntent(ChecklistDetailIntent.OnSaveNote)

        val items = repository.lastUpdatedFill!!.items
        assertTrue(items.single { it.id == itemWithOneShotReminder.id }.checked)
        assertEquals("two litres", items.single { it.id == itemNoReminder.id }.note)
    }

    @Test
    fun anAddedTask_keepsATickMadeOutsideThisScreen() = runTest {
        repository.stores = true
        repository.emits = false
        val vm = createViewModel()
        ItemCheckWriter(repository, scheduler, FakeAnalyticsTracker(), NoOpAppLogger)
            .setChecked(1L, null, itemWithOneShotReminder.id, checked = true, source = "notification")

        vm.onIntent(ChecklistDetailIntent.OnItemInputChanged("Task D"))
        vm.onIntent(ChecklistDetailIntent.OnAddItemWithParse)

        val items = repository.lastUpdatedFill!!.items
        assertTrue(items.single { it.id == itemWithOneShotReminder.id }.checked)
        assertEquals("Task D", items.last().text)
    }

    /** Gone from the fill but left in the template, a task comes back with the next save of the edit screen. */
    @Test
    fun aDeleteInterruptedByLeavingTheScreen_reachesTheTemplateToo() = runTest {
        repository.stores = true
        val vm = createViewModel()
        val gate = CompletableDeferred<Unit>()
        repository.gate = gate

        vm.onIntent(ChecklistDetailIntent.OnDeleteItemFromSheet(itemNoReminder.id))
        vm.viewModelScope.cancel()
        gate.complete(Unit)

        assertTrue(repository.lastUpdatedFill!!.items.none { it.id == itemNoReminder.id })
        assertEquals(listOf("Task B", "Task C"), repository.lastTemplate?.items?.map { it.text })
    }

    @Test
    fun onItemCheckedChange_withoutReminder_doesNotCancelAnything() = runTest {
        val vm = createViewModel()

        vm.onIntent(ChecklistDetailIntent.OnItemCheckedChange(itemNoReminder.id, true))

        assertTrue(scheduler.cancelledItemReminders.isEmpty())
        assertTrue(scheduler.cancelledItemRepeats.isEmpty())
    }

    @Test
    fun onItemCheckedChange_uncheckingItem_doesNotCancelReminder() = runTest {
        val vm = createViewModel()

        // Unchecking should never cancel reminders
        vm.onIntent(ChecklistDetailIntent.OnItemCheckedChange(itemWithOneShotReminder.id, false))

        assertTrue(scheduler.cancelledItemReminders.isEmpty())
        assertTrue(scheduler.cancelledItemRepeats.isEmpty())
    }

    // ── OnItemReminderUpgradeClick ────────────────────────────────────────

    @Test
    fun onItemReminderUpgradeClick_navigatesPaywall_andClosesLockedSheet() = runTest {
        repository.activeRemindersCount = 5
        val vm = createViewModel(paywallRepository = FakePaywallRepository(SubscriptionStatus.FREE))
        vm.onIntent(ChecklistDetailIntent.OnItemReminderClick(itemNoReminder.id))
        // Verify locked sheet is open
        assertTrue(contentState(vm).itemReminderSheetLocked)

        vm.onIntent(ChecklistDetailIntent.OnItemReminderUpgradeClick)

        assertEquals("detail_item_reminder_limit", navigator.lastPaywallSource)
        assertNull(contentState(vm).itemReminderSheetFor)
        assertFalse(contentState(vm).itemReminderSheetLocked)
    }

    @Test
    fun onDismissItemReminderSheet_whenLocked_clearsLockFlag() = runTest {
        repository.activeRemindersCount = 5
        val vm = createViewModel(paywallRepository = FakePaywallRepository(SubscriptionStatus.FREE))
        vm.onIntent(ChecklistDetailIntent.OnItemReminderClick(itemNoReminder.id))
        assertTrue(contentState(vm).itemReminderSheetLocked)

        vm.onIntent(ChecklistDetailIntent.OnDismissItemReminderSheet)

        assertNull(contentState(vm).itemReminderSheetFor)
        assertFalse(contentState(vm).itemReminderSheetLocked)
        // dismiss WITHOUT upgrade does NOT navigate to paywall
        assertNull(navigator.lastPaywallSource)
    }

    // ── Custom date+time picker scope (bug regression) ────────────────────

    @Test
    fun onTimeSelected_afterItemCustomDatePicker_schedulesItemReminder_notChecklist() = runTest {
        // Reproduces the reported bug: open the per-item reminder sheet, tap
        // "Pick date & time", choose a date + time → the reminder was scheduled on
        // the WHOLE CHECKLIST instead of the item, because the shared custom picker's
        // OnTimeSelected fell through to the checklist-level saveReminder().
        val vm = createViewModel()

        // 1. Open the item reminder sheet for an item with no reminder
        vm.onIntent(ChecklistDetailIntent.OnItemReminderClick(itemNoReminder.id))
        assertEquals(itemNoReminder.id, contentState(vm).itemReminderSheetFor)

        // 2. Tap "Pick date & time" → shared custom picker opens
        vm.onIntent(ChecklistDetailIntent.OnCustomDateRequested)

        // 3. Pick a date safely in the future (UTC-midnight millis, as the DatePicker yields)
        val futureDateMillis = System.currentTimeMillis() + 7L * 24 * 60 * 60 * 1000
        vm.onIntent(ChecklistDetailIntent.OnDateSelected(futureDateMillis))

        // 4. Confirm a time
        vm.onIntent(ChecklistDetailIntent.OnTimeSelected(hour = 10, minute = 0))

        // The reminder MUST be scheduled on the ITEM …
        assertTrue(
            scheduler.scheduledItemReminders.any { it.itemId == itemNoReminder.id },
            "Custom date+time on the item sheet must schedule a per-item reminder"
        )
        // … and NOT on the checklist
        assertTrue(
            scheduler.scheduledReminders.isEmpty(),
            "Custom date+time on the item sheet must NOT schedule a checklist-level reminder"
        )

        // The fill item carries the reminder timestamp
        val savedItem = repository.lastUpdatedFill?.items?.firstOrNull { it.id == itemNoReminder.id }
        assertNotNull(savedItem)
        assertNotNull(savedItem.reminderAt)

        // Picker + sheet fully closed
        assertNull(contentState(vm).itemReminderSheetFor)
        assertFalse(contentState(vm).showCustomPicker)
    }

    @Test
    fun onTimeSelected_afterChecklistCustomDatePicker_schedulesChecklistReminder_notItem() = runTest {
        // Guard: the checklist-level custom picker flow must keep scheduling a
        // whole-checklist reminder (the fix must not invert the scope).
        val vm = createViewModel()

        vm.onIntent(ChecklistDetailIntent.OnReminderClick)
        assertTrue(contentState(vm).showReminderSheet)

        vm.onIntent(ChecklistDetailIntent.OnCustomDateRequested)
        val futureDateMillis = System.currentTimeMillis() + 7L * 24 * 60 * 60 * 1000
        vm.onIntent(ChecklistDetailIntent.OnDateSelected(futureDateMillis))
        vm.onIntent(ChecklistDetailIntent.OnTimeSelected(hour = 10, minute = 0))

        assertTrue(scheduler.scheduledReminders.any { it.first == testChecklist.id })
        assertTrue(scheduler.scheduledItemReminders.isEmpty())
        assertFalse(contentState(vm).showCustomPicker)
    }

    // ── Notification-permission flow scope (similar-place regression) ──────

    @Test
    fun notificationPermissionResult_duringItemFlow_keepsItemSheet_notChecklistSheet() = runTest {
        // Same scope-leak class as the custom-picker bug: starting a per-item reminder
        // while notification permission is missing must NOT reopen the checklist-level
        // sheet after the permission result — that would let a checklist reminder be set
        // instead of the item's.
        scheduler.notificationPermissionGranted = false
        val vm = createViewModel()

        vm.onIntent(ChecklistDetailIntent.OnItemReminderClick(itemNoReminder.id))
        assertEquals(itemNoReminder.id, contentState(vm).itemReminderSheetFor)
        assertTrue(contentState(vm).showNotificationPermissionSheet)

        vm.onIntent(ChecklistDetailIntent.OnNotificationPermissionResult(granted = true))

        assertEquals(itemNoReminder.id, contentState(vm).itemReminderSheetFor)
        assertFalse(contentState(vm).showReminderSheet)
        assertFalse(contentState(vm).showNotificationPermissionSheet)
    }

    @Test
    fun notificationPermissionSkip_duringItemFlow_keepsItemSheet_notChecklistSheet() = runTest {
        scheduler.notificationPermissionGranted = false
        val vm = createViewModel()

        vm.onIntent(ChecklistDetailIntent.OnItemReminderClick(itemNoReminder.id))
        assertTrue(contentState(vm).showNotificationPermissionSheet)

        vm.onIntent(ChecklistDetailIntent.OnNotificationPermissionSkip)

        assertEquals(itemNoReminder.id, contentState(vm).itemReminderSheetFor)
        assertFalse(contentState(vm).showReminderSheet)
        assertFalse(contentState(vm).showNotificationPermissionSheet)
    }

    @Test
    fun notificationPermissionResult_duringChecklistFlow_opensChecklistSheet() = runTest {
        // Guard: the checklist-level flow must still open the checklist sheet after the
        // permission result (the fix must not break it).
        scheduler.notificationPermissionGranted = false
        val vm = createViewModel()

        vm.onIntent(ChecklistDetailIntent.OnReminderClick)
        assertTrue(contentState(vm).showNotificationPermissionSheet)
        assertNull(contentState(vm).itemReminderSheetFor)

        vm.onIntent(ChecklistDetailIntent.OnNotificationPermissionResult(granted = true))

        assertTrue(contentState(vm).showReminderSheet)
        assertFalse(contentState(vm).showNotificationPermissionSheet)
    }

    // ── Task sheet: due tiles, picker, repeat, alarm switch ────────────────

    private fun openTaskSheet(vm: ChecklistDetailViewModel, itemId: String) {
        vm.onIntent(ChecklistDetailIntent.OnItemTapForDetails(itemId))
        assertEquals(itemId, contentState(vm).itemDetailsSheetFor)
    }

    private fun storedItem(id: String) = repository.lastUpdatedFill?.items?.firstOrNull { it.id == id }

    @Test
    fun tile_setsTheDateAndItsAlarm_andTheTaskSheetStays() = runTest {
        val vm = createViewModel()
        openTaskSheet(vm, itemNoReminder.id)
        val at = System.currentTimeMillis() + 3_600_000L

        vm.onIntent(ChecklistDetailIntent.OnItemDateSet(itemNoReminder.id, at))

        assertEquals(itemNoReminder.withReminderAt(at), storedItem(itemNoReminder.id))
        assertEquals(listOf(ScheduledItemReminder(1L, 10L, itemNoReminder.id, at)), scheduler.scheduledItemReminders)
        assertEquals(itemNoReminder.id, contentState(vm).itemDetailsSheetFor)
    }

    @Test
    fun tile_thatWentByWhileTheSheetWasOpen_writesNothing_andSaysSo() = runTest {
        val vm = createViewModel()
        openTaskSheet(vm, itemNoReminder.id)

        vm.onIntent(ChecklistDetailIntent.OnItemDateSet(itemNoReminder.id, System.currentTimeMillis() - 1_000L))

        assertNull(repository.lastUpdatedFill)
        assertEquals(ChecklistDetailViewModel.SNACKBAR_REMINDER_IN_PAST, contentState(vm).snackbarMessage)
    }

    /** Two served values, so that a number written in the code cannot pass. */
    @Test
    fun tileAndPicker_lockOnlyAtTheServedLimit() = runTest {
        val at = System.currentTimeMillis() + 3_600_000L
        val ways = listOf(
            ChecklistDetailIntent.OnItemDateSet(itemNoReminder.id, at),
            ChecklistDetailIntent.OnItemDatePick(itemNoReminder.id),
            ChecklistDetailIntent.OnItemRepeatClick(itemNoReminder.id),
        )
        for (limit in listOf(5, 7)) {
            for (way in ways) {
                for (active in listOf(limit - 1, limit)) {
                    repository.lastUpdatedFill = null
                    repository.activeRemindersCount = active
                    val vm = createViewModel(maxRemindersFree = limit.toLong())
                    openTaskSheet(vm, itemNoReminder.id)

                    vm.onIntent(way)

                    val locked = active == limit
                    assertEquals(locked, contentState(vm).itemReminderSheetLocked, "limit $limit, active $active, $way")
                    if (locked) {
                        assertNull(repository.lastUpdatedFill)
                        assertFalse(contentState(vm).showCustomPicker)
                    }
                }
            }
        }
    }

    @Test
    fun tile_withoutPermission_keepsTheDate_asks_andADenialSaysNothingWillRing() = runTest {
        scheduler.notificationPermissionGranted = false
        val vm = createViewModel()
        openTaskSheet(vm, itemNoReminder.id)
        val at = System.currentTimeMillis() + 3_600_000L

        vm.onIntent(ChecklistDetailIntent.OnItemDateSet(itemNoReminder.id, at))
        assertEquals(at, storedItem(itemNoReminder.id)?.reminderAt)
        assertTrue(contentState(vm).showNotificationPermissionSheet)

        vm.onIntent(ChecklistDetailIntent.OnNotificationPermissionResult(granted = false))
        val state = contentState(vm)
        assertFalse(state.showNotificationPermissionSheet)
        assertFalse(state.showReminderSheet, "the checklist's own reminder sheet must not open")
        assertEquals(itemNoReminder.id, state.itemDetailsSheetFor)
        assertEquals(ChecklistDetailViewModel.SNACKBAR_REMINDER_PERMISSION_DENIED, state.snackbarMessage)
    }

    @Test
    fun pickedDate_datesTheTask_keepsItMuted_andReturnsToTheTaskSheet() = runTest {
        val muted = itemWithOneShotReminder.withAlarmEnabled(false)
        repository.defaultFillFlow.value = testFill.copy(items = listOf(muted))
        val vm = createViewModel()
        openTaskSheet(vm, muted.id)

        vm.onIntent(ChecklistDetailIntent.OnItemDatePick(muted.id))
        assertTrue(contentState(vm).showCustomPicker)
        vm.onIntent(ChecklistDetailIntent.OnDateSelected(System.currentTimeMillis() + 7L * 24 * 60 * 60 * 1000))
        vm.onIntent(ChecklistDetailIntent.OnTimeSelected(hour = 10, minute = 0))

        val stored = assertNotNull(storedItem(muted.id))
        assertTrue(assertNotNull(stored.reminderAt) > muted.reminderAt!!)
        assertFalse(stored.alarmEnabled)
        assertTrue(scheduler.scheduledItemReminders.isEmpty())
        assertTrue(scheduler.scheduledReminders.isEmpty())
        assertFalse(contentState(vm).showCustomPicker)
        assertEquals(muted.id, contentState(vm).itemDetailsSheetFor)
    }

    @Test
    fun repeatRow_opensTheRepeatTab_withARuleReadyToSave() = runTest {
        val vm = createViewModel()
        openTaskSheet(vm, itemNoReminder.id)

        vm.onIntent(ChecklistDetailIntent.OnItemRepeatClick(itemNoReminder.id))

        val state = contentState(vm)
        assertEquals(itemNoReminder.id, state.itemReminderSheetFor)
        assertEquals(ReminderTab.REPEAT, state.activeItemReminderTab)
        assertNotNull(state.pendingRepeatConfig)
    }

    /** A series has no switch, so one saved over a muted date would stay silent for good. */
    @Test
    fun aRepeatSavedOverAMutedDate_rings() = runTest {
        val muted = itemWithOneShotReminder.withAlarmEnabled(false)
        repository.defaultFillFlow.value = testFill.copy(items = listOf(muted))
        val vm = createViewModel()

        vm.onIntent(ChecklistDetailIntent.OnSaveItemReminder(muted.id, null, repeatRule, 9 * 60, fullScreen = false))

        assertTrue(assertNotNull(storedItem(muted.id)).alarmEnabled)
        assertEquals(muted.id, scheduler.scheduledItemRepeats.single().itemId)
    }

    @Test
    fun alarmSwitch_mutesTheDate_andRingsItAgain() = runTest {
        val vm = createViewModel()
        openTaskSheet(vm, itemWithOneShotReminder.id)

        vm.onIntent(ChecklistDetailIntent.OnItemAlarmChange(itemWithOneShotReminder.id, enabled = false))
        assertEquals(itemWithOneShotReminder.withAlarmEnabled(false), storedItem(itemWithOneShotReminder.id))
        assertTrue(itemWithOneShotReminder.id in scheduler.cancelledItemReminders)
        assertTrue(scheduler.scheduledItemReminders.isEmpty())

        repository.defaultFillFlow.value = repository.lastUpdatedFill
        vm.onIntent(ChecklistDetailIntent.OnItemAlarmChange(itemWithOneShotReminder.id, enabled = true))
        assertEquals(itemWithOneShotReminder, storedItem(itemWithOneShotReminder.id))
        assertEquals(itemWithOneShotReminder.reminderAt, scheduler.scheduledItemReminders.single().triggerAtMillis)
    }

    @Test
    fun theSwitchOfASeries_takesItOff_andPutsItBack() = runTest {
        val series = itemNoReminder.withRepeatRule(repeatRule, 9 * 60, 1_900_000_000_000L)
        repository.defaultFillFlow.value = testFill.copy(items = listOf(series))
        val vm = createViewModel()

        vm.onIntent(ChecklistDetailIntent.OnItemAlarmChange(series.id, enabled = false))
        assertNull(assertNotNull(storedItem(series.id)).repeatRule)
        assertEquals(series, contentState(vm).pausedSeries)

        repository.defaultFillFlow.value = repository.lastUpdatedFill
        vm.onIntent(ChecklistDetailIntent.OnItemAlarmChange(series.id, enabled = true))
        assertEquals(repeatRule, assertNotNull(storedItem(series.id)).repeatRule)
        assertEquals(9 * 60, assertNotNull(storedItem(series.id)).repeatTimeOfDayMinutes)
        assertNull(contentState(vm).pausedSeries)
    }

    @Test
    fun theSwitchOfASeries_keepsItsNextDay_andSetsTheAlarmForIt() = runTest {
        val next = 1_900_000_000_000L
        val series = itemNoReminder.withRepeatRule(ReminderRepeatRule(type = RepeatType.MONTHLY), 9 * 60, next)
        repository.defaultFillFlow.value = testFill.copy(items = listOf(series))
        val vm = createViewModel()

        vm.onIntent(ChecklistDetailIntent.OnItemAlarmChange(series.id, enabled = false))
        repository.defaultFillFlow.value = repository.lastUpdatedFill
        vm.onIntent(ChecklistDetailIntent.OnItemAlarmChange(series.id, enabled = true))

        assertEquals(series, storedItem(series.id))
        assertEquals(next, scheduler.scheduledItemRepeats.single().triggerAtMillis)
    }

    /** The number at "Delete completed": a task ticked for its day only is not deleted, so it is not counted. */
    @Test
    fun deletableCount_leavesOutATaskThatComesBack() = runTest {
        val daily = itemNoReminder
            .withRepeatRule(ReminderRepeatRule(type = RepeatType.DAILY), 9 * 60, 1_800_000_000_000L)
            .withChecked(true, 1_799_000_000_000L)
        repository.defaultFillFlow.value = testFill.copy(items = listOf(daily, ChecklistFillItem("Done", checked = true)))
        assertEquals(1, contentState(createViewModel()).deletableCount)

        repository.defaultFillFlow.value = testFill.copy(items = listOf(daily))
        assertEquals(0, contentState(createViewModel()).deletableCount)
    }

    // ─── Test doubles ─────────────────────────────────────────────────────

    data class ScheduledItemReminder(val checklistId: Long, val fillId: Long, val itemId: String, val triggerAtMillis: Long)
    data class ScheduledItemRepeat(val checklistId: Long, val fillId: Long, val itemId: String, val triggerAtMillis: Long)

    private class FakeReminderScheduler : ChecklistReminderScheduler {
        val scheduledItemReminders = mutableListOf<ScheduledItemReminder>()
        val scheduledItemRepeats = mutableListOf<ScheduledItemRepeat>()
        val cancelledItemReminders = mutableListOf<String>()
        val cancelledItemRepeats = mutableListOf<String>()
        // Checklist-level (whole-checklist) one-shot schedules — recorded so tests can
        // assert that a per-item flow does NOT leak into the checklist scope.
        val scheduledReminders = mutableListOf<Pair<Long, Long>>()
        // Toggle to exercise the no-permission branch of handleItemReminderClick / handleReminderClick.
        var notificationPermissionGranted = true

        override fun hasNotificationPermission(): Boolean = notificationPermissionGranted

        override fun scheduleReminder(checklistId: Long, triggerAtMillis: Long) {
            scheduledReminders.add(checklistId to triggerAtMillis)
        }
        override fun cancelReminder(checklistId: Long) {}
        override suspend fun rescheduleAllActiveReminders() {}
        override fun scheduleRepeat(checklistId: Long, triggerAtMillis: Long) {}
        override fun cancelRepeat(checklistId: Long) {}
        override suspend fun rescheduleAllActiveRepeats() {}

        override fun scheduleItemReminder(checklistId: Long, fillId: Long, itemId: String, triggerAtMillis: Long) {
            scheduledItemReminders.add(ScheduledItemReminder(checklistId, fillId, itemId, triggerAtMillis))
        }

        override fun cancelItemReminder(checklistId: Long, fillId: Long, itemId: String) {
            cancelledItemReminders.add(itemId)
        }

        override fun scheduleItemRepeat(checklistId: Long, fillId: Long, itemId: String, triggerAtMillis: Long) {
            scheduledItemRepeats.add(ScheduledItemRepeat(checklistId, fillId, itemId, triggerAtMillis))
        }

        override fun cancelItemRepeat(checklistId: Long, fillId: Long, itemId: String) {
            cancelledItemRepeats.add(itemId)
        }
    }

    private class FakeChecklistRepository : ChecklistRepository {
        var storedChecklist: Checklist? = null
        var lastTemplate: Checklist? = null
        val defaultFillFlow = MutableStateFlow<ChecklistFill?>(null)
        var lastUpdatedFill: ChecklistFill? = null

        /** A read sees the last write; with [emits] the observers hear of it too. */
        var stores = false
        var emits = true

        /** Every write waits for it. */
        var gate: CompletableDeferred<Unit>? = null
        var failure: Exception? = null
        var activeRemindersCount: Int = 0

        override val checklists: Flow<List<Checklist>> = flowOf(emptyList())
        override suspend fun addChecklist(checklist: Checklist): Long = 1L
        override suspend fun updateChecklist(checklist: Checklist) {}
        override suspend fun updateChecklistTemplate(checklist: Checklist) {
            // Room does not start a write for a cancelled caller.
            currentCoroutineContext().ensureActive()
            lastTemplate = checklist
        }
        override suspend fun deleteChecklist(checklist: Checklist) {}
        override suspend fun getChecklistById(id: Long): Checklist? = storedChecklist
        override fun observeChecklistById(id: Long): Flow<Checklist?> = flowOf(storedChecklist)
        override suspend fun setSeparateCompleted(checklistId: Long, value: Boolean) {}
        override suspend fun setAutoDeleteCompleted(checklistId: Long, value: Boolean) {}
        override suspend fun setFoldersEnabled(checklistId: Long, value: Boolean) {}
        override suspend fun setReminder(checklistId: Long, reminderAt: Long?) {}
        override suspend fun countActiveReminders(): Int = activeRemindersCount
        override suspend fun getActiveReminders(): List<ChecklistReminderInfo> = emptyList()
        override suspend fun getDefaultFillOneShot(checklistId: Long): ChecklistFill? = defaultFillFlow.value
        override fun getFillsByChecklistId(checklistId: Long): Flow<List<ChecklistFill>> = flowOf(emptyList())
        override fun getDefaultFillByChecklistId(checklistId: Long): Flow<ChecklistFill?> =
            if (!stores) defaultFillFlow else flow {
                // Like Room: a new reader sees what is stored, an observer hears of it later.
                emit(lastUpdatedFill ?: defaultFillFlow.value)
                emitAll(defaultFillFlow.drop(1))
            }
        override fun getAdditionalFillsByChecklistId(checklistId: Long): Flow<List<ChecklistFill>> = flowOf(emptyList())
        override suspend fun getFillById(id: Long): ChecklistFill? = null
        override suspend fun getFillCountByChecklistId(checklistId: Long): Int = 0
        override suspend fun addFill(fill: ChecklistFill): Long = 1L
        override suspend fun updateFill(fill: ChecklistFill) {
            gate?.await()
            failure?.let { throw it }
            lastUpdatedFill = fill
            if (stores && emits) defaultFillFlow.value = fill
        }
        override suspend fun deleteFill(fill: ChecklistFill) {}
        override suspend fun reorderItems(fill: ChecklistFill, checklist: Checklist) {}
        override suspend fun reorderChecklists(orderedIds: List<Long>) {}
        override suspend fun setRepeatSchedule(checklistId: Long, rule: ReminderRepeatRule, timeOfDayMinutes: Int, firstTriggerAt: Long) {}
        override suspend fun advanceRepeatSchedule(checklistId: Long, nextAt: Long?, newCount: Int) {}
        override suspend fun clearRepeatSchedule(checklistId: Long) {}
        override suspend fun resetDefaultFillChecks(checklistId: Long) {}
        override suspend fun countActiveRepeatSchedules(): Int = 0
        override suspend fun getActiveRepeatSchedules(): List<ChecklistRepeatInfo> = emptyList()
        override suspend fun getPastDueRepeatSchedules(nowMillis: Long): List<ChecklistRepeatInfo> = emptyList()
        override suspend fun getTotalAdditionalFillCount(): Int = 0
        override suspend fun getWeeklyChecklistCount(): Int = 0
        override val weeklyChecklistCount: Flow<Int> = flowOf(0)
        override suspend fun getAllItemRemindersForRescheduling(): List<ItemReminderInfo> = emptyList()
        override fun observeRemindersInRange(fromMs: Long, toMs: Long): Flow<List<com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.TodayReminderInfo>> = flowOf(emptyList())
        override suspend fun getRemindersInRange(fromMs: Long, toMs: Long): List<com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.TodayReminderInfo> = emptyList()
        override suspend fun togglePriority(fillId: Long, itemId: String): Result<Unit> = Result.success(Unit)
        override suspend fun addAttachment(fillId: Long, itemId: String, attachment: com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Attachment) = Unit
        override suspend fun removeAttachment(fillId: Long, itemId: String, attachmentId: String) = Unit
    }

    private class FakeUserDataRepository : UserDataRepository {
        private val userData = UserData(userId = "test", isPremium = false)
        private val flow = MutableStateFlow(userData)
        override fun getUserDataFlow(): StateFlow<UserData> = flow
        override suspend fun getUserData(): UserData = userData
        override suspend fun update(userData: UserData) {}
        override suspend fun ensureUserRegistered(): Result<RegistrationData> =
            Result.success(RegistrationData(userData = userData, isNewUser = false))
        override suspend fun syncWithServer(): Result<RegistrationData> =
            Result.success(RegistrationData(userData = userData, isNewUser = false))
        override suspend fun isPaywallLinked(): Boolean = false
        override suspend fun setPaywallLinked(linked: Boolean) {}
        override suspend fun restoreCreditsAfterPurchase(): Result<Int> = Result.success(0)
        override suspend fun getFirstLaunchAtMillis(): Long = 0L
    }

    private class FakeAppNavigator : AppNavigator {
        override val events: SharedFlow<AppNavEvent> = MutableSharedFlow()
        override val backStack: NavBackStack<NavKey> = NavBackStack()
        override fun showWidgetInstruction() {}
        override fun requestCreateWeeklyChecklist() {}
        override fun onBack() {}
        override fun navigateToWelcomeOnboarding() {}
        override fun navigateToMainScreen(clearBackStack: Boolean) {}
        override fun navigateToDebugMenu() {}
        override fun navigateToStoreScreenshot() {}
        override fun navigateToCreateChecklistScreen(templateId: Int?, initialText: String?) {}
        override fun navigateToEditChecklist(checklistId: Long) {}
        override fun navigateToTemplatesScreen() {}
        override fun navigateToTemplatePreview(templateId: String) {}
        override fun navigateToAnalyzeWithInput(
            inputKind: AnalyzeInputKind,
            entrySource: AiEntrySource,
        ) = Unit

        override fun navigateToAnalyzeScreen(checklistId: Long?, fillDefault: Boolean, initialText: String?, autoAnalyze: Boolean) {}
        override fun navigateToAnalyzeResultPreview() {}
        override fun navigateToChecklistDetail(checklistId: Long, focusItemId: String?, clearBackStack: Boolean) {}
        override fun navigateToFillDetail(fillId: Long, clearBackStack: Boolean) {}
        override fun navigateToFillsList(checklistId: Long) {}
        var lastPaywallSource: String? = null
        override fun navigateToPaywall(source: String) { lastPaywallSource = source }
        override fun navigateToPaywallVariant(source: String, forceVariant: String) {}
        override fun navigateToSubscriptionStatus(showSuccessMessage: Boolean) {}
        override fun navigateToShareChecklist(checklistId: Long) {}
        override fun navigateToUpdateFeed() {}
        override fun navigateToSettings() {}
        override fun navigateToToday() {}
        override fun navigateToCalendar() {}
        override fun navigateToAiChat() {}
        override fun navigateToScreenCatalog() {}
        override fun navigateToOnboardings() {}
        override fun navigateToAddToChecklistPicker(text: String, purpose: com.antonchuraev.homesearchchecklist.core.navigation.api.AddToChecklistPurpose) {}
    }

    private class FakeRemoteConfigProvider(private val maxRemindersFree: Long) : RemoteConfigProvider {
        override suspend fun fetchAndActivate(): Boolean = true
        override fun getBoolean(key: String, defaultValue: Boolean): Boolean = defaultValue
        override fun getString(key: String, defaultValue: String): String = defaultValue
        override fun getLong(key: String, defaultValue: Long): Long =
            if (key == RemoteConfigKeys.MAX_RECURRING_REMINDERS_FREE) maxRemindersFree else defaultValue
    }

    private class FakePaywallRepository(
        status: SubscriptionStatus = SubscriptionStatus.FREE
    ) : PaywallRepository {
        override val subscriptionStatus: Flow<SubscriptionStatus> = flowOf(status)
        override suspend fun getOfferings(offeringId: String): Result<PaywallOffering?> = Result.success(null)
        override suspend fun purchase(packageId: String): PurchaseResult = PurchaseResult.Error("not implemented")
        override suspend fun restorePurchases(): RestoreResult = RestoreResult.Error("not implemented")
        override suspend fun refreshSubscriptionStatus() {}
        override fun isConfigured(): Boolean = true
        override suspend fun logIn(appUserId: String): Result<LoginResult> = Result.failure(NotImplementedError())
        override suspend fun logOut(): Result<SubscriptionStatus> = Result.failure(NotImplementedError())
    }

    private class FakeAnalyticsTracker : AnalyticsTracker {
        override fun setUserId(userId: String) {}
        override fun setUserProperties(properties: Map<String, Any>) {}
        override fun screenView(name: String) {}
        override fun event(name: String, params: Map<String, Any>) {}
    }

    private class FakeSmartDateParser :
        com.antonchuraev.homesearchchecklist.feature.checklist.domain.parser.SmartDateParser {
        override fun parse(
            input: String,
            now: Long,
            timeZone: kotlinx.datetime.TimeZone,
        ): com.antonchuraev.homesearchchecklist.feature.checklist.domain.parser.model.ParsedDateToken? = null
    }

    private class FakeAttachmentStorage : com.antonchuraev.homesearchchecklist.core.common.api.AttachmentStoragePort {
        override suspend fun storeAttachment(sourcePath: String, fillId: Long, itemId: String, attachmentId: String, originalFileName: String): String? = null
        override suspend fun deleteAttachment(path: String) {}
        override suspend fun deleteAttachmentsFor(fillId: Long, itemId: String) {}
        override suspend fun deleteAttachmentsForFill(fillId: Long) {}
        override suspend fun probeImage(path: String, mimeType: String?): Pair<Int?, Int?> = null to null
        override suspend fun sizeOf(path: String): Long = 0L
    }
}
