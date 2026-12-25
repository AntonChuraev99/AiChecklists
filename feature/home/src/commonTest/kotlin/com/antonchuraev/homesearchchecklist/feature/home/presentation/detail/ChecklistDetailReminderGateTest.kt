package com.antonchuraev.homesearchchecklist.feature.home.presentation.detail

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.antonchuraev.homesearchchecklist.core.common.api.AiEntrySource
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsParams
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
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.ReminderTab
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okio.Path.Companion.toPath
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Tests for the checklist-level reminder free-tier gate:
 * When a free user at the limit taps the reminder bell, we now open a locked
 * ReminderSheet instead of navigating directly to the paywall.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ChecklistDetailReminderGateTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var repository: FakeChecklistRepository
    private lateinit var navigator: FakeAppNavigator
    private val analytics = FakeAnalyticsTracker()

    // Checklist without any existing reminder
    private val checklistNoReminder = Checklist(
        id = 1L,
        name = "Test",
        items = listOf(ChecklistItem("Item 1"))
    )

    // Checklist that already has an active reminder
    private val checklistWithReminder = checklistNoReminder.copy(
        reminderAt = System.currentTimeMillis() + 3_600_000L
    )

    // Checklist whose only reminder is a running repeat
    private val checklistWithRepeat = checklistNoReminder.copy(
        repeatRule = ReminderRepeatRule(type = RepeatType.DAILY),
        repeatTimeOfDayMinutes = 8 * 60 + 30,
        repeatNextAt = System.currentTimeMillis() + 3_600_000L,
    )

    private val testFill = ChecklistFill(
        id = 10L,
        checklistId = 1L,
        name = "",
        items = listOf(ChecklistFillItem("Item 1", checked = false)),
        createdAt = 0L,
        isDefault = true
    )

    @BeforeTest
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        repository = FakeChecklistRepository().apply {
            storedChecklist = checklistNoReminder
            defaultFillFlow.value = testFill
        }
        navigator = FakeAppNavigator()
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.createViewModel(
        paywallRepository: PaywallRepository = FakePaywallRepository(),
        maxRemindersFree: Long = RemoteConfigDefaults.MAX_RECURRING_REMINDERS_FREE,
    ): ChecklistDetailViewModel {
        val datastore = AppDatastore(
            PreferenceDataStoreFactory.createWithPath(scope = backgroundScope) {
                "build/test_prefs_reminder_gate_${Random.nextLong()}.preferences_pb".toPath()
            },
            testDispatcher
        )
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
            analyticsTracker = analytics,
            reminderScheduler = FakeReminderScheduler(),
            datastore = datastore,
            smartDateParser = FakeSmartDateParser(),
            attachmentStorage = FakeAttachmentStorage(),
            calendarEventLauncher = FakeCalendarEventLauncher(),
            logger = NoOpAppLogger,
            appScope = appScopeDouble(testDispatcher),
        )
    }

    private fun contentState(vm: ChecklistDetailViewModel): ChecklistDetailState.Content =
        vm.screenState.value as ChecklistDetailState.Content

    // ── handleReminderClick — locked sheet gate ───────────────────────────

    @Test
    fun onReminderClick_freeUserAtLimit_opensLockedSheet_doesNotNavigatePaywall() = runTest {
        repository.activeRemindersCount = 5
        val vm = createViewModel(paywallRepository = FakePaywallRepository(SubscriptionStatus.FREE))

        vm.onIntent(ChecklistDetailIntent.OnReminderClick)

        assertNull(navigator.lastPaywallSource)
        assertTrue(contentState(vm).showReminderSheet)
        assertTrue(contentState(vm).reminderSheetLocked)
    }

    @Test
    fun onReminderClick_freeUserAtLimit_butChecklistAlreadyHasReminder_opensSheetUnlocked() = runTest {
        // Free user is at limit, but this specific checklist already has a reminder —
        // editing an existing reminder must be allowed without locked banner.
        repository.activeRemindersCount = 5
        repository.storedChecklist = checklistWithReminder
        val vm = createViewModel(paywallRepository = FakePaywallRepository(SubscriptionStatus.FREE))

        vm.onIntent(ChecklistDetailIntent.OnReminderClick)

        assertNull(navigator.lastPaywallSource)
        assertTrue(contentState(vm).showReminderSheet)
        assertFalse(contentState(vm).reminderSheetLocked)
    }

    @Test
    fun onReminderClick_premiumUser_atLimit_opensSheetUnlocked() = runTest {
        repository.activeRemindersCount = 5
        val premiumStatus = SubscriptionStatus(isActive = true, activeEntitlements = setOf(Entitlements.PREMIUM))
        val vm = createViewModel(paywallRepository = FakePaywallRepository(premiumStatus))

        vm.onIntent(ChecklistDetailIntent.OnReminderClick)

        assertNull(navigator.lastPaywallSource)
        assertFalse(contentState(vm).reminderSheetLocked)
    }

    @Test
    fun onReminderClick_freeUser_belowLimit_opensSheetUnlocked() = runTest {
        repository.activeRemindersCount = 0
        val vm = createViewModel(paywallRepository = FakePaywallRepository(SubscriptionStatus.FREE))

        vm.onIntent(ChecklistDetailIntent.OnReminderClick)

        assertNull(navigator.lastPaywallSource)
        assertFalse(contentState(vm).reminderSheetLocked)
    }

    /** Two served values, so that a number written in the code cannot pass. */
    @Test
    fun onReminderClick_locksOnlyAtTheServedLimit() = runTest {
        for (limit in listOf(5, 7)) {
            val vm = createViewModel(maxRemindersFree = limit.toLong())
            for (active in 0..limit) {
                repository.activeRemindersCount = active
                vm.onIntent(ChecklistDetailIntent.OnReminderClick)
                assertEquals(active == limit, contentState(vm).reminderSheetLocked, "limit $limit, active $active")
            }
        }
    }

    // ── At the limit, a checklist that has only a repeat ──

    @Test
    fun onReminderClick_freeUserAtLimit_listWithRepeat_opensItsRepeatForEditing() = runTest {
        repository.activeRemindersCount = 5
        repository.storedChecklist = checklistWithRepeat
        val vm = createViewModel()

        vm.onIntent(ChecklistDetailIntent.OnReminderClick)

        val state = contentState(vm)
        assertFalse(state.reminderSheetLocked)
        assertTrue(state.showReminderSheet)
        assertEquals(ReminderTab.REPEAT, state.activeReminderTab)
        assertEquals(8 to 30, state.pendingRepeatConfig?.let { it.timeHour to it.timeMinute })
        assertNull(navigator.lastPaywallSource)
    }

    /** A series that ran out holds no place under the limit, so starting it again needs one. */
    @Test
    fun onReminderClick_freeUserAtLimit_listWhoseRepeatRanOut_opensLockedSheet() = runTest {
        repository.activeRemindersCount = 5
        repository.storedChecklist = checklistWithRepeat.copy(repeatNextAt = null)
        val vm = createViewModel()

        vm.onIntent(ChecklistDetailIntent.OnReminderClick)

        assertTrue(contentState(vm).reminderSheetLocked)
    }

    /** The unlocked sheet of a repeat is not a way to a new one-off date. */
    @Test
    fun newOneOffDate_freeUserAtLimit_isNotSaved_andOpensPaywall() = runTest {
        repository.activeRemindersCount = 5
        repository.storedChecklist = checklistWithRepeat
        val vm = createViewModel()
        vm.onIntent(ChecklistDetailIntent.OnReminderClick)

        vm.onIntent(ChecklistDetailIntent.OnReminderPresetSelected(System.currentTimeMillis() + 7_200_000L))

        assertNull(repository.savedReminderAt)
        assertNull(contentState(vm).checklist.reminderAt)
        assertEquals(AnalyticsEvents.Reminder.LIMIT_SOURCE_CHECKLIST_DETAIL, navigator.lastPaywallSource)
        assertEquals(
            listOf(mapOf<String, Any>(AnalyticsParams.SOURCE to AnalyticsEvents.Reminder.LIMIT_SOURCE_CHECKLIST_DETAIL)),
            analytics.events.filter { it.first == AnalyticsEvents.Reminder.RECURRING_LIMIT_HIT }.map { it.second },
        )
    }

    /** The date and time picker is the second way to the same save. */
    @Test
    fun newCustomDate_freeUserAtLimit_isNotSaved_andOpensPaywall() = runTest {
        repository.activeRemindersCount = 5
        repository.storedChecklist = checklistWithRepeat
        val vm = createViewModel()
        vm.onIntent(ChecklistDetailIntent.OnReminderClick)
        vm.onIntent(ChecklistDetailIntent.OnCustomDateRequested)
        vm.onIntent(ChecklistDetailIntent.OnDateSelected(System.currentTimeMillis() + 3 * 86_400_000L))

        vm.onIntent(ChecklistDetailIntent.OnTimeSelected(12, 0))

        assertNull(repository.savedReminderAt)
        assertEquals(AnalyticsEvents.Reminder.LIMIT_SOURCE_CHECKLIST_DETAIL, navigator.lastPaywallSource)
        assertFalse(contentState(vm).showCustomPicker)
    }

    @Test
    fun existingOneOffDate_freeUserAtLimit_canBeMoved() = runTest {
        repository.activeRemindersCount = 5
        repository.storedChecklist = checklistWithReminder
        val vm = createViewModel()
        val moved = System.currentTimeMillis() + 7_200_000L

        vm.onIntent(ChecklistDetailIntent.OnReminderPresetSelected(moved))

        assertEquals(moved, repository.savedReminderAt)
        assertNull(navigator.lastPaywallSource)
    }

    /** A date that rang while the phone was off stays stored but holds no place, so a new one needs a place. */
    @Test
    fun pastOneOffDate_freeUserAtLimit_opensLockedSheet() = runTest {
        repository.activeRemindersCount = 5
        repository.storedChecklist = checklistNoReminder.copy(reminderAt = System.currentTimeMillis() - 3_600_000L)
        val vm = createViewModel()

        vm.onIntent(ChecklistDetailIntent.OnReminderClick)

        assertTrue(contentState(vm).reminderSheetLocked)
    }

    /** The sheet can be open already when the stored date passes, so the save asks for itself. */
    @Test
    fun pastOneOffDate_freeUserAtLimit_isNotMovedAhead_andOpensPaywall() = runTest {
        repository.activeRemindersCount = 5
        repository.storedChecklist = checklistNoReminder.copy(reminderAt = System.currentTimeMillis() - 3_600_000L)
        val vm = createViewModel()

        vm.onIntent(ChecklistDetailIntent.OnReminderPresetSelected(System.currentTimeMillis() + 7_200_000L))

        assertNull(repository.savedReminderAt)
        assertEquals(AnalyticsEvents.Reminder.LIMIT_SOURCE_CHECKLIST_DETAIL, navigator.lastPaywallSource)
    }

    // ── One limit for dates and repeats ──

    /** The list has a date, so its sheet opens; the places are taken by reminders of tasks, not by repeats. */
    @Test
    fun newRepeat_isRefusedAtTheServedLimit_whateverTakesThePlaces() = runTest {
        repository.storedChecklist = checklistWithReminder
        for (limit in listOf(5, 7)) {
            for (active in listOf(limit - 1, limit)) {
                repository.activeRemindersCount = active
                navigator.lastPaywallSource = null
                analytics.events.clear()
                val vm = createViewModel(maxRemindersFree = limit.toLong())
                vm.onIntent(ChecklistDetailIntent.OnReminderClick)
                vm.onIntent(ChecklistDetailIntent.OnReminderTabSelected(ReminderTab.REPEAT))

                val refused = active == limit
                val source = AnalyticsEvents.Reminder.LIMIT_SOURCE_CHECKLIST_DETAIL.takeIf { refused }
                assertEquals(refused, contentState(vm).pendingRepeatConfig == null, "limit $limit, active $active")
                assertEquals(source, navigator.lastPaywallSource, "limit $limit, active $active")
                assertEquals(
                    listOfNotNull(source),
                    analytics.events.filter { it.first == AnalyticsEvents.Reminder.RECURRING_LIMIT_HIT }.map { it.second[AnalyticsParams.SOURCE] },
                )
            }
        }
    }

    @Test
    fun newOneOffDate_isRefusedWhenRepeatsTakeThePlaces() = runTest {
        for (limit in listOf(5, 7)) {
            repository.activeRemindersCount = 1
            repository.activeRepeatsCount = limit - 1
            val vm = createViewModel(maxRemindersFree = limit.toLong())

            vm.onIntent(ChecklistDetailIntent.OnReminderClick)

            assertTrue(contentState(vm).reminderSheetLocked, "limit $limit")
        }
    }

    @Test
    fun existingRepeat_freeUserAtLimit_canBeChanged() = runTest {
        repository.activeRemindersCount = 4
        repository.activeRepeatsCount = 1
        repository.storedChecklist = checklistWithRepeat
        val vm = createViewModel()
        vm.onIntent(ChecklistDetailIntent.OnReminderClick)

        vm.onIntent(ChecklistDetailIntent.OnRepeatTypeSelected(RepeatType.WEEKLY))
        vm.onIntent(ChecklistDetailIntent.OnSaveRepeatSchedule)

        assertEquals(RepeatType.WEEKLY, repository.savedRepeat?.type)
        assertNull(navigator.lastPaywallSource)
    }

    /** The repeat was begun on the last free place, then a date took it: the draft of the repeat is no way past the limit. */
    @Test
    fun repeatDraftedBeforeTheLastPlaceWasTaken_isRefused() = runTest {
        repository.activeRemindersCount = 4
        val vm = createViewModel()
        vm.onIntent(ChecklistDetailIntent.OnReminderClick)
        vm.onIntent(ChecklistDetailIntent.OnReminderTabSelected(ReminderTab.REPEAT))
        vm.onIntent(ChecklistDetailIntent.OnReminderTabSelected(ReminderTab.ONCE))
        vm.onIntent(ChecklistDetailIntent.OnReminderPresetSelected(System.currentTimeMillis() + 7_200_000L))
        repository.activeRemindersCount = 5

        vm.onIntent(ChecklistDetailIntent.OnReminderClick)
        vm.onIntent(ChecklistDetailIntent.OnReminderTabSelected(ReminderTab.REPEAT))

        assertEquals(ReminderTab.ONCE, contentState(vm).activeReminderTab)
        assertEquals(AnalyticsEvents.Reminder.LIMIT_SOURCE_CHECKLIST_DETAIL, navigator.lastPaywallSource)
    }

    @Test
    fun acceptedNudge_isRefusedWhenTasksTakeThePlaces() = runTest {
        for (limit in listOf(5, 7)) {
            repository.activeRemindersCount = limit
            navigator.lastPaywallSource = null
            val vm = createViewModel(maxRemindersFree = limit.toLong())

            vm.onIntent(ChecklistDetailIntent.OnRecurringNudgeAccepted)

            assertNull(repository.savedRepeat, "limit $limit")
            assertEquals(AnalyticsEvents.Reminder.LIMIT_SOURCE_RECURRING_NUDGE, navigator.lastPaywallSource, "limit $limit")
        }
    }

    /** A paying user must not be locked out, nor the app crash, because the count was not read. */
    @Test
    fun countThatCannotBeRead_opensTheSheetUnlocked() = runTest {
        repository.countFails = true
        val vm = createViewModel()

        vm.onIntent(ChecklistDetailIntent.OnReminderClick)

        assertTrue(contentState(vm).showReminderSheet)
        assertFalse(contentState(vm).reminderSheetLocked)
    }

    // ── OnReminderUpgradeClick ────────────────────────────────────────────

    @Test
    fun onReminderUpgradeClick_navigatesPaywall_andClosesLockedSheet() = runTest {
        repository.activeRemindersCount = 5
        val vm = createViewModel(paywallRepository = FakePaywallRepository(SubscriptionStatus.FREE))
        vm.onIntent(ChecklistDetailIntent.OnReminderClick)
        assertTrue(contentState(vm).reminderSheetLocked)

        vm.onIntent(ChecklistDetailIntent.OnReminderUpgradeClick)

        assertEquals("detail_reminder_limit", navigator.lastPaywallSource)
        assertFalse(contentState(vm).showReminderSheet)
        assertFalse(contentState(vm).reminderSheetLocked)
    }

    // ── OnDismissReminderUI — clears lock on dismiss ──────────────────────

    @Test
    fun onDismissReminderUI_whenLocked_clearsLockFlag() = runTest {
        repository.activeRemindersCount = 5
        val vm = createViewModel(paywallRepository = FakePaywallRepository(SubscriptionStatus.FREE))
        vm.onIntent(ChecklistDetailIntent.OnReminderClick)
        assertTrue(contentState(vm).reminderSheetLocked)

        vm.onIntent(ChecklistDetailIntent.OnDismissReminderUI)

        assertFalse(contentState(vm).showReminderSheet)
        assertFalse(contentState(vm).reminderSheetLocked)
        // dismiss WITHOUT upgrade does NOT navigate to paywall
        assertNull(navigator.lastPaywallSource)
    }

    // ─── Test doubles ─────────────────────────────────────────────────────

    private class FakeChecklistRepository : ChecklistRepository {
        var storedChecklist: Checklist? = null
        val defaultFillFlow = MutableStateFlow<ChecklistFill?>(null)
        var activeRemindersCount: Int = 0

        override val checklists: Flow<List<Checklist>> = flowOf(emptyList())
        override suspend fun addChecklist(checklist: Checklist): Long = 1L
        override suspend fun updateChecklist(checklist: Checklist) {}
        override suspend fun updateChecklistTemplate(checklist: Checklist) {}
        override suspend fun deleteChecklist(checklist: Checklist) {}
        override suspend fun getChecklistById(id: Long): Checklist? = storedChecklist
        override fun observeChecklistById(id: Long): Flow<Checklist?> = flowOf(storedChecklist)
        override suspend fun setSeparateCompleted(checklistId: Long, value: Boolean) {}
        override suspend fun setAutoDeleteCompleted(checklistId: Long, value: Boolean) {}
        override suspend fun setFoldersEnabled(checklistId: Long, value: Boolean) {}
        var savedReminderAt: Long? = null
        override suspend fun setReminder(checklistId: Long, reminderAt: Long?) { savedReminderAt = reminderAt }
        var countFails = false
        override suspend fun countActiveReminders(): Int = if (countFails) error("the table is busy") else activeRemindersCount
        override suspend fun getActiveReminders(): List<ChecklistReminderInfo> = emptyList()
        override suspend fun getDefaultFillOneShot(checklistId: Long): ChecklistFill? = defaultFillFlow.value
        override fun getFillsByChecklistId(checklistId: Long): Flow<List<ChecklistFill>> = flowOf(emptyList())
        override fun getDefaultFillByChecklistId(checklistId: Long): Flow<ChecklistFill?> = defaultFillFlow
        override fun getAdditionalFillsByChecklistId(checklistId: Long): Flow<List<ChecklistFill>> = flowOf(emptyList())
        override suspend fun getFillById(id: Long): ChecklistFill? = null
        override suspend fun getFillCountByChecklistId(checklistId: Long): Int = 0
        override suspend fun addFill(fill: ChecklistFill): Long = 1L
        override suspend fun updateFill(fill: ChecklistFill) {}
        override suspend fun deleteFill(fill: ChecklistFill) {}
        override suspend fun reorderItems(fill: ChecklistFill, checklist: Checklist) {}
        override suspend fun reorderChecklists(orderedIds: List<Long>) {}
        override suspend fun setRepeatSchedule(checklistId: Long, rule: ReminderRepeatRule, timeOfDayMinutes: Int, firstTriggerAt: Long) { savedRepeat = rule }
        var savedRepeat: ReminderRepeatRule? = null
        override suspend fun advanceRepeatSchedule(checklistId: Long, nextAt: Long?, newCount: Int) {}
        override suspend fun clearRepeatSchedule(checklistId: Long) {}
        override suspend fun resetDefaultFillChecks(checklistId: Long) {}
        var activeRepeatsCount: Int = 0
        override suspend fun countActiveRepeatSchedules(): Int = activeRepeatsCount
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

    private class FakeReminderScheduler : ChecklistReminderScheduler {
        override fun scheduleReminder(checklistId: Long, triggerAtMillis: Long) {}
        override fun cancelReminder(checklistId: Long) {}
        override suspend fun rescheduleAllActiveReminders() {}
        override fun scheduleRepeat(checklistId: Long, triggerAtMillis: Long) {}
        override fun cancelRepeat(checklistId: Long) {}
        override suspend fun rescheduleAllActiveRepeats() {}
        override fun scheduleItemReminder(checklistId: Long, fillId: Long, itemId: String, triggerAtMillis: Long) {}
        override fun cancelItemReminder(checklistId: Long, fillId: Long, itemId: String) {}
        override fun scheduleItemRepeat(checklistId: Long, fillId: Long, itemId: String, triggerAtMillis: Long) {}
        override fun cancelItemRepeat(checklistId: Long, fillId: Long, itemId: String) {}
    }

    private class FakeAnalyticsTracker : AnalyticsTracker {
        override fun setUserId(userId: String) {}
        override fun setUserProperties(properties: Map<String, Any>) {}
        override fun screenView(name: String) {}
        val events = mutableListOf<Pair<String, Map<String, Any>>>()
        override fun event(name: String, params: Map<String, Any>) { events += name to params }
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
