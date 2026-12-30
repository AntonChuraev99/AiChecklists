package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk

import androidx.lifecycle.SavedStateHandle
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.DeskLandingItem
import com.antonchuraev.homesearchchecklist.core.common.api.DeskOnboardingLanding
import com.antonchuraev.homesearchchecklist.core.datastore.api.DeskPrefsRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeViewPrefsRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeViewResolution
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeViewResolveReason
import com.antonchuraev.homesearchchecklist.core.datastore.api.WidgetOfferGate
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistTransactionRunner
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.DeskStateEntity
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.DeskTileEntity
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.desk.StarterChecklistCreator
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Attachment
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiAction
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiDeps
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiEntry
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiPhase
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiReceipt
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiReply
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiStudioControllerTest
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiWidgetApi
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.answer
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistReminderInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistRepeatInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ItemReminderInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.SyncStatus
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.TodayReminderInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.CompletedFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.CompletedItemsRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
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
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.inbox_task_deleted_message
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DayWatch
import com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet.ItemSheetAction
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistItem

/**
 * The desk ViewModel's own logic (FEATURE_SPEC §9.1 `DeskExampleTest`, §10 export, §10.1 the one offer,
 * §7 reveal + Undo of the onboarding item, §8 edit mode across process death). Room and the checklist
 * repository are in-memory fakes; the layout reads go through the real [DeskRepository].
 *
 * Run:
 *   ./gradlew :feature:home:testAndroidHostTest --tests "com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskViewModelTest"
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DeskViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    // ── Virtual Examples (§9.1) ──────────────────────────────────────────────

    @Test
    fun firstTouch_createsOnce_rebindsTheTile_thenOpensTheList() = runTest(dispatcher) {
        val h = harness(this, tiles = listOf(exampleTile(id = 5)))
        val effects = h.collectEffects(this)

        h.vm.sendIntent(DeskIntent.OpenExample(5))
        advanceUntilIdle()

        assertEquals(listOf("weekly-grocery-list"), h.creator.calls)
        assertEquals(DeskTileBinding.Checklist(NEW_LIST_ID), h.layout().first { it.id == 5L }.binding)
        assertTrue(DeskSideEffect.OpenChecklist(NEW_LIST_ID, null) in effects)
        assertEquals(
            mapOf<String, Any>(AnalyticsEvents.Desk.PARAM_TEMPLATE_ID to "weekly-grocery-list", AnalyticsEvents.Desk.PARAM_TRIGGER to "open"),
            h.analytics.events.first { it.first == AnalyticsEvents.Desk.EXAMPLE_MATERIALIZED }.second,
        )
    }

    @Test
    fun freeLimit_createsNothing_staysVirtual_opensTheLimitSurface() = runTest(dispatcher) {
        val h = harness(this, tiles = listOf(exampleTile(id = 5)), canCreate = false)
        val effects = h.collectEffects(this)

        h.vm.sendIntent(DeskIntent.ToggleExampleItem(5, "weekly-grocery-list#0", checked = true))
        advanceUntilIdle()

        assertTrue(h.creator.calls.isEmpty())
        assertIs<DeskTileBinding.Example>(h.layout().first { it.id == 5L }.binding)
        assertTrue(DeskSideEffect.OpenChecklistLimit in effects)
        assertEquals(
            AnalyticsEvents.Desk.REASON_FREE_LIMIT,
            h.analytics.events.first { it.first == AnalyticsEvents.Desk.EXAMPLE_BLOCKED }.second[AnalyticsEvents.Desk.PARAM_REASON],
        )
    }

    @Test
    fun secondTouchWhileCreating_doesNotCreateTwice() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val h = harness(this, tiles = listOf(exampleTile(id = 5)), creatorGate = gate)

        h.vm.sendIntent(DeskIntent.OpenExample(5))
        advanceUntilIdle()
        h.vm.sendIntent(DeskIntent.AddItemToExample(5))
        advanceUntilIdle()
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(1, h.creator.calls.size)
    }

    @Test
    fun removingAnExample_createsNothing() = runTest(dispatcher) {
        val h = harness(this, tiles = listOf(exampleTile(id = 5), tile(6, "QuickCapture", "Wide", 1)))

        h.vm.sendIntent(DeskIntent.RemoveTile(5, DeskOpSource.TileMenu))
        advanceUntilIdle()

        assertTrue(h.creator.calls.isEmpty())
        assertEquals(listOf(6L), h.layout().map { it.id })
    }

    @Test
    fun tickOnAnExample_ticksTheMatchingRowOfTheNewList() = runTest(dispatcher) {
        val h = harness(this, tiles = listOf(exampleTile(id = 5)))

        h.vm.sendIntent(DeskIntent.ToggleExampleItem(5, "weekly-grocery-list#1", checked = true))
        advanceUntilIdle()

        val items = h.repo.fills.getValue(NEW_FILL_ID).items
        assertEquals(listOf(false, true, false), items.map { it.checked }, "row #1 of the template = row 1 of the new list")
    }

    // ── Export (§10) ─────────────────────────────────────────────────────────

    @Test
    fun export_unsupportedLauncher_showsTheManualSheet() = runTest(dispatcher) {
        val h = harness(this, tiles = listOf(tile(1, "Today", "Large", 0)), pinner = FakePinner(supported = false, outcome = DeskExportOutcome.Pinned))

        h.vm.sendIntent(DeskIntent.RequestExport(1))
        advanceUntilIdle()

        assertTrue(h.pinner.requests.isEmpty(), "no pin request on a launcher that cannot pin")
        assertEquals("unsupported", h.analytics.events.last { it.first == AnalyticsEvents.Desk.EXPORT_RESULT }.second[AnalyticsEvents.Desk.PARAM_OUTCOME])
    }

    @Test
    fun export_pinned_requestsTheSpec_andConfirms() = runTest(dispatcher) {
        val h = harness(this, tiles = listOf(tile(1, "Today", "Large", 0)), pinner = FakePinner(supported = true, outcome = DeskExportOutcome.Pinned))

        h.vm.sendIntent(DeskIntent.RequestExport(1))
        advanceUntilIdle()

        assertEquals(listOf(DeskExportSpec(DeskTileKind.Today, DeskTileSize.Large, DeskTileBinding.None, 1L)), h.pinner.requests)
        assertEquals("pinned", h.analytics.events.last { it.first == AnalyticsEvents.Desk.EXPORT_RESULT }.second[AnalyticsEvents.Desk.PARAM_OUTCOME])
    }

    /** Android places a pinned widget at its provider's own size, so that is the size to ask for (owner, 2026-12-21). */
    @Test
    fun export_asksForTheKindsDefaultSize_whateverTheTileIsOnTheDesk() = runTest(dispatcher) {
        val h = harness(this, tiles = listOf(tile(1, "Projects", "Square", 0)), pinner = FakePinner(supported = true, outcome = DeskExportOutcome.Pinned))

        h.vm.sendIntent(DeskIntent.RequestExport(1))
        advanceUntilIdle()

        assertEquals(listOf(DeskExportSpec(DeskTileKind.Projects, DeskTileSize.Small, DeskTileBinding.None, 1L)), h.pinner.requests)
        val sizes = h.analytics.events
            .filter { it.first == AnalyticsEvents.Desk.EXPORT_REQUESTED || it.first == AnalyticsEvents.Desk.EXPORT_RESULT }
            .map { it.second[AnalyticsEvents.Desk.PARAM_SIZE] }
        assertEquals(listOf<Any?>("Small", "Small"), sizes, "the events name the size that was asked for")
    }

    @Test
    fun export_ofAnExample_materialisesFirst_soTheLauncherGetsTheRealList() = runTest(dispatcher) {
        val h = harness(this, tiles = listOf(exampleTile(id = 5)), pinner = FakePinner(supported = true, outcome = DeskExportOutcome.Pinned))

        h.vm.sendIntent(DeskIntent.RequestExport(5))
        advanceUntilIdle()

        assertEquals(DeskTileBinding.Checklist(NEW_LIST_ID), h.pinner.requests.single().binding)
    }

    // ── The one widget offer (§10.1) ─────────────────────────────────────────

    @Test
    fun firstTodayTick_claimsTheSharedOffer_once() = runTest(dispatcher) {
        val h = harness(this, tiles = listOf(tile(1, "Today", "Large", 0)), offerAvailable = true)
        h.repo.seed(inboxWith(ChecklistFillItem(text = "a", checked = false), ChecklistFillItem(text = "b", checked = false)))
        val states = h.collectStates(this)
        val items = h.repo.fills.getValue(INBOX_FILL_ID).items

        h.vm.sendIntent(DeskIntent.ToggleItem(INBOX_ID, INBOX_FILL_ID, items[0].id, true, DeskItemSurface.Today))
        advanceUntilIdle()
        assertEquals(true, (states.last() as DeskScreenState.Content).pinOffer)
        h.vm.sendIntent(DeskIntent.PinOfferDismissed)
        h.vm.sendIntent(DeskIntent.ToggleItem(INBOX_ID, INBOX_FILL_ID, items[1].id, true, DeskItemSurface.Today))
        advanceUntilIdle()

        assertEquals(1, h.offer.claims)
        assertEquals(false, (states.last() as DeskScreenState.Content).pinOffer)
        assertEquals(
            AnalyticsEvents.Widget.VARIANT_DESK_FIRST_TICK,
            h.analytics.events.first { it.first == AnalyticsEvents.Widget.PROMO_DISMISSED }.second[AnalyticsEvents.Widget.PARAM_VARIANT],
        )
    }

    @Test
    fun offerAlreadyClaimedByTheOtherTrigger_isNotShown() = runTest(dispatcher) {
        val h = harness(this, tiles = listOf(tile(1, "Today", "Large", 0)), offerAvailable = false)
        h.repo.seed(inboxWith(ChecklistFillItem(text = "a", checked = false)))
        val states = h.collectStates(this)

        h.vm.sendIntent(DeskIntent.ToggleItem(INBOX_ID, INBOX_FILL_ID, h.repo.fills.getValue(INBOX_FILL_ID).items[0].id, true))
        advanceUntilIdle()

        assertEquals(false, (states.last() as DeskScreenState.Content).pinOffer)
    }

    // ── Reveal, onboarding landing, process death ────────────────────────────

    @Test
    fun add_revealsTheNewTile_andTheNextOpClearsIt() = runTest(dispatcher) {
        val h = harness(this, tiles = listOf(tile(1, "Today", "Large", 0)))
        val states = h.collectStates(this)

        h.vm.sendIntent(DeskIntent.AddTile(DeskTileKind.Projects, DeskTileSize.Small, DeskTileBinding.None, DeskOpSource.Gallery))
        advanceUntilIdle()
        val added = h.layout().first { it.kind == DeskTileKind.Projects }.id
        assertEquals(added, (states.last() as DeskScreenState.Content).revealTileId)

        h.vm.sendIntent(DeskIntent.ResizeTile(added, DeskTileSize.Square, DeskOpSource.TileMenu))
        advanceUntilIdle()
        assertNull((states.last() as DeskScreenState.Content).revealTileId)
    }

    /** A stale "make it Wide" on Next reminder (retired 2026-12-10) lands on Small, not dropped silently. */
    @Test
    fun resizeNextReminderToRetiredWide_landsOnSmall() = runTest(dispatcher) {
        val h = harness(this, tiles = listOf(tile(1, "Today", "Large", 0), tile(2, "NextReminder", "Square", 1)))

        h.vm.sendIntent(DeskIntent.ResizeTile(2, DeskTileSize.Wide, DeskOpSource.TileMenu))
        advanceUntilIdle()

        assertEquals(DeskTileSize.Small, h.layout().first { it.id == 2L }.size)
    }

    @Test
    fun onboardingLanding_showsItemAdded_andUndoDeletesTheItem() = runTest(dispatcher) {
        val item = ChecklistFillItem(text = "Call mom", checked = false)
        val landing = DeskOnboardingLanding().apply { offer(DeskLandingItem(INBOX_ID, INBOX_FILL_ID, item.id, "Call mom", null)) }
        val h = harness(this, tiles = listOf(tile(1, "Today", "Large", 0)), landing = landing)
        h.repo.seed(inboxWith(item))
        val states = h.collectStates(this)
        advanceUntilIdle()

        val content = states.last() as DeskScreenState.Content
        assertEquals(DeskOpKind.ItemAdded, content.snackbar?.kind)
        assertEquals(item.id, content.highlightItemId)
        h.vm.sendIntent(DeskIntent.Undo(content.snackbar!!.opId))
        advanceUntilIdle()

        assertTrue(h.repo.fills.getValue(INBOX_FILL_ID).items.none { it.id == item.id })
    }

    @Test
    fun editMode_survivesProcessDeath() = runTest(dispatcher) {
        val saved = SavedStateHandle()
        val first = harness(this, tiles = listOf(tile(1, "Today", "Large", 0)), savedState = saved)
        first.vm.sendIntent(DeskIntent.EnterEdit(DeskEditEntry.Overflow))
        first.vm.sendIntent(DeskIntent.SelectTile(1))
        advanceUntilIdle()

        val restored = harness(this, tiles = listOf(tile(1, "Today", "Large", 0)), savedState = saved)
        val states = restored.collectStates(this)
        advanceUntilIdle()

        assertEquals(DeskEditMode(DeskEditEntry.Overflow, selectedTileId = 1), (states.last() as DeskScreenState.Content).editMode)
    }

    // ── Item sheet (§8 state S) ─────────────────────────────────────────────

    @Test
    fun openItem_opensTheSharedSheet_overThatRow() = runTest(dispatcher) {
        val item = ChecklistFillItem(text = "Buy milk", checked = false)
        val h = harness(this, tiles = listOf(tile(1, "Today", "Large", 0)))
        h.repo.seed(inboxWith(item))
        advanceUntilIdle()

        val target = DeskItemSheetTarget(INBOX_ID, INBOX_FILL_ID, item.id)
        h.vm.sendIntent(DeskIntent.OpenItem(target))
        advanceUntilIdle()

        val content = h.vm.screenState.value as DeskScreenState.Content
        assertEquals(target, content.itemSheet)
        assertEquals(item.id, content.itemSheetUi?.item?.id)
        // The system Inbox has no detail screen: no "Open list" row.
        assertEquals(false, content.itemSheetCanOpenList)
        assertEquals(INBOX_ID, content.itemSheetProject?.checklistId)
        assertEquals(true, content.itemSheetProject?.isInbox)
    }

    @Test
    fun itemDeletedElsewhere_closesTheSheet_withVisibleFeedback() = runTest(dispatcher) {
        val item = ChecklistFillItem(text = "Buy milk", checked = false)
        val h = harness(this, tiles = listOf(tile(1, "Today", "Large", 0)))
        h.repo.seed(inboxWith(item))
        val effects = h.collectEffects(this)
        h.vm.sendIntent(DeskIntent.OpenItem(DeskItemSheetTarget(INBOX_ID, INBOX_FILL_ID, item.id)))
        advanceUntilIdle()

        // Another screen (or device) deletes the row under the open sheet.
        val fill = h.repo.fills.getValue(INBOX_FILL_ID)
        h.repo.updateFill(fill.copy(items = emptyList()))
        advanceUntilIdle()

        val content = h.vm.screenState.value as DeskScreenState.Content
        assertNull(content.itemSheet)
        assertNull(content.itemSheetUi)
        assertTrue(DeskSideEffect.ShowMessage(DeskMessage.ItemGone) in effects, "effects: $effects")
    }

    @Test
    fun deleteFromTheSheet_removesTheRow_andAnswersOnce_notAsGone() = runTest(dispatcher) {
        val item = ChecklistFillItem(text = "Buy milk", checked = false)
        val h = harness(this, tiles = listOf(tile(1, "Today", "Large", 0)))
        h.repo.seed(inboxWith(item))
        val effects = h.collectEffects(this)
        h.vm.sendIntent(DeskIntent.OpenItem(DeskItemSheetTarget(INBOX_ID, INBOX_FILL_ID, item.id)))
        advanceUntilIdle()

        h.vm.sendIntent(DeskIntent.ItemSheet(ItemSheetAction.Delete))
        advanceUntilIdle()

        assertTrue(h.repo.fills.getValue(INBOX_FILL_ID).items.none { it.id == item.id })
        assertNull((h.vm.screenState.value as DeskScreenState.Content).itemSheet)
        assertEquals(listOf(DeskSideEffect.ShowSheetMessage(Res.string.inbox_task_deleted_message)), effects)
    }

    @Test
    fun deleteFromAnExtraFill_isFillOnly_theTemplateKeepsTheItem() = runTest(dispatcher) {
        val h = harness(this, tiles = listOf(tile(1, "Today", "Large", 0)))
        val passport = packingWithTripFill(h)
        h.vm.sendIntent(DeskIntent.OpenItem(DeskItemSheetTarget(PACKING_ID, TRIP_FILL_ID, passport.id)))
        advanceUntilIdle()

        h.vm.sendIntent(DeskIntent.ItemSheet(ItemSheetAction.Delete))
        advanceUntilIdle()

        assertTrue(h.repo.fills.getValue(TRIP_FILL_ID).items.none { it.id == passport.id })
        // Every future fill is built from the template: an extra fill's delete must not reach it.
        assertEquals(listOf("Passport"), h.repo.getChecklistById(PACKING_ID)!!.items.map { it.text })
        assertEquals(listOf("Passport"), h.repo.fills.getValue(PACKING_FILL_ID).items.map { it.text })
    }

    @Test
    fun renameInAnExtraFill_isFillOnly_theTemplateKeepsItsText() = runTest(dispatcher) {
        val h = harness(this, tiles = listOf(tile(1, "Today", "Large", 0)))
        val passport = packingWithTripFill(h)
        h.vm.sendIntent(DeskIntent.OpenItem(DeskItemSheetTarget(PACKING_ID, TRIP_FILL_ID, passport.id)))
        advanceUntilIdle()

        h.vm.sendIntent(DeskIntent.ItemSheet(ItemSheetAction.TextEditStart))
        h.vm.sendIntent(DeskIntent.ItemSheet(ItemSheetAction.TextDraftChanged("Passport + visa")))
        h.vm.sendIntent(DeskIntent.ItemSheet(ItemSheetAction.TextEditConfirm))
        advanceUntilIdle()

        assertEquals(listOf("Passport + visa"), h.repo.fills.getValue(TRIP_FILL_ID).items.map { it.text })
        assertEquals(listOf("Passport"), h.repo.getChecklistById(PACKING_ID)!!.items.map { it.text })
    }

    @Test
    fun importantInAnExtraFill_isFillOnly_theTemplateKeepsItsPriority() = runTest(dispatcher) {
        val h = harness(this, tiles = listOf(tile(1, "Today", "Large", 0)))
        val passport = packingWithTripFill(h)
        h.vm.sendIntent(DeskIntent.OpenItem(DeskItemSheetTarget(PACKING_ID, TRIP_FILL_ID, passport.id)))
        advanceUntilIdle()

        h.vm.sendIntent(DeskIntent.ItemSheet(ItemSheetAction.TogglePriority))
        advanceUntilIdle()

        assertEquals(1, h.repo.fills.getValue(TRIP_FILL_ID).items.single().priority)
        assertEquals(0, h.repo.getChecklistById(PACKING_ID)!!.items.single().priority)
        assertEquals(0, h.repo.fills.getValue(PACKING_FILL_ID).items.single().priority)
        // The star flips under the finger: the sheet stays open.
        assertEquals(passport.id, (h.vm.screenState.value as DeskScreenState.Content).itemSheet?.fillItemId)
    }

    @Test
    fun importantInTheDefaultFill_stillMarksTheTemplate() = runTest(dispatcher) {
        val h = harness(this, tiles = listOf(tile(1, "Today", "Large", 0)))
        packingWithTripFill(h)
        val defaultItem = h.repo.fills.getValue(PACKING_FILL_ID).items.single()
        h.vm.sendIntent(DeskIntent.OpenItem(DeskItemSheetTarget(PACKING_ID, PACKING_FILL_ID, defaultItem.id)))
        advanceUntilIdle()

        h.vm.sendIntent(DeskIntent.ItemSheet(ItemSheetAction.TogglePriority))
        advanceUntilIdle()

        assertEquals(1, h.repo.getChecklistById(PACKING_ID)!!.items.single().priority)
    }

    @Test
    fun deleteFromTheDefaultFill_stillRemovesTheTemplateRow() = runTest(dispatcher) {
        val h = harness(this, tiles = listOf(tile(1, "Today", "Large", 0)))
        packingWithTripFill(h)
        val defaultItem = h.repo.fills.getValue(PACKING_FILL_ID).items.single()
        h.vm.sendIntent(DeskIntent.OpenItem(DeskItemSheetTarget(PACKING_ID, PACKING_FILL_ID, defaultItem.id)))
        advanceUntilIdle()

        h.vm.sendIntent(DeskIntent.ItemSheet(ItemSheetAction.Delete))
        advanceUntilIdle()

        assertTrue(h.repo.getChecklistById(PACKING_ID)!!.items.isEmpty())
    }

    // ── "Add an item" on a real list's tile ─────────────────────────────────

    @Test
    fun addItemToChecklist_onTheDefaultFill_opensTheListDetail() = runTest(dispatcher) {
        val h = harness(this, tiles = listOf(tile(1, "Today", "Large", 0)))
        packingWithTripFill(h)
        advanceUntilIdle()
        val effects = h.collectEffects(this)

        h.vm.sendIntent(DeskIntent.AddItemToChecklist(PACKING_ID, PACKING_FILL_ID))
        advanceUntilIdle()
        // The effect collector lives in backgroundScope: advanceUntilIdle alone never resumes it.
        runCurrent()

        assertEquals(listOf<DeskSideEffect>(DeskSideEffect.OpenChecklist(PACKING_ID, null)), effects)
    }

    @Test
    fun addItemToChecklist_onAnExtraFill_opensThatFill() = runTest(dispatcher) {
        val h = harness(this, tiles = listOf(tile(1, "Today", "Large", 0)))
        packingWithTripFill(h)
        advanceUntilIdle()
        val effects = h.collectEffects(this)

        h.vm.sendIntent(DeskIntent.AddItemToChecklist(PACKING_ID, TRIP_FILL_ID))
        advanceUntilIdle()
        // The effect collector lives in backgroundScope: advanceUntilIdle alone never resumes it.
        runCurrent()

        assertEquals(listOf<DeskSideEffect>(DeskSideEffect.OpenChecklist(PACKING_ID, TRIP_FILL_ID)), effects)
    }

    @Test
    fun addItemToChecklist_withoutAFill_opensTheListDetail() = runTest(dispatcher) {
        val h = harness(this, tiles = listOf(tile(1, "Today", "Large", 0)))
        packingWithTripFill(h)
        advanceUntilIdle()
        val effects = h.collectEffects(this)

        h.vm.sendIntent(DeskIntent.AddItemToChecklist(PACKING_ID, null))
        advanceUntilIdle()
        // The effect collector lives in backgroundScope: advanceUntilIdle alone never resumes it.
        runCurrent()

        assertEquals(listOf<DeskSideEffect>(DeskSideEffect.OpenChecklist(PACKING_ID, null)), effects)
    }

    @Test
    fun addItemToChecklist_onTheSystemInbox_raisesTheCaptureDock_notADetailScreen() = runTest(dispatcher) {
        val h = harness(this, tiles = listOf(tile(1, "Today", "Large", 0)))
        h.repo.seed(inboxWith())
        advanceUntilIdle()
        val effects = h.collectEffects(this)

        h.vm.sendIntent(DeskIntent.AddItemToChecklist(INBOX_ID, INBOX_FILL_ID))
        advanceUntilIdle()
        runCurrent()

        // No day: a plain add to the Inbox list must not arrive with a "Tonight" chip (QA 2026-12-10).
        assertEquals(listOf<DeskSideEffect>(DeskSideEffect.OpenAddItem(day = null)), effects)
    }

    /**
     * Progress Square ticks its next item in place with the Checklist tile's own intent: no tile-kind
     * binding in the VM, the last tap completes the list, a repeat tap neither unticks nor re-logs.
     */
    @Test
    fun progressTile_tickNextItemInPlace_lastTapCompletes_repeatTapIsIdempotent() = runTest(dispatcher) {
        val progress = DeskTileEntity(
            id = 1, tileKey = "t1", kind = "Progress", size = "Square", position = 0,
            bindingType = "checklist", checklistId = PACKING_ID, createdAt = 1,
        )
        val h = harness(this, tiles = listOf(progress))
        val a = ChecklistFillItem(text = "Passport", checked = false).withChecked(true, NOW - 1_000)
        val b = ChecklistFillItem(text = "Charger", checked = false)
        h.repo.seed(
            Checklist(id = PACKING_ID, name = "Packing", items = emptyList()) to
                ChecklistFill(id = PACKING_FILL_ID, checklistId = PACKING_ID, name = "default", isDefault = true, items = listOf(a, b)),
        )
        advanceUntilIdle()
        fun data() = ((h.vm.screenState.value as DeskScreenState.Content).tiles.getValue(1) as DeskTileContent.Ready).data as DeskTileData.Progress

        assertEquals(b.id, data().nextItem?.id)
        assertEquals(PACKING_FILL_ID, data().fillId)
        val tap = DeskIntent.ToggleItem(PACKING_ID, PACKING_FILL_ID, b.id, checked = true, surface = DeskItemSurface.Checklist)
        h.vm.sendIntent(tap)
        h.vm.sendIntent(tap)
        advanceUntilIdle()
        h.vm.sendIntent(tap)
        advanceUntilIdle()

        assertEquals(2, data().done)
        assertEquals(2, data().total)
        assertNull(data().nextItem)
        assertEquals(true, h.repo.fills.getValue(PACKING_FILL_ID).items.first { it.id == b.id }.checked, "still ticked")
        assertEquals(1, h.analytics.events.count { it.first == AnalyticsEvents.Item.CHECKED }, "one tick, one event")
    }

    // ── A tick is on the desk before the database has it ─────────────────────

    /** "Trip" shows a fill of its own, so its done rows come from the stream of done tasks. */
    @Test
    fun aTick_isOnTheDeskBeforeTheWriteEnds_andAFailedOneGoesBack() = runTest(dispatcher) {
        val h = harness(this, tiles = listOf(checklistTile(1, PACKING_ID, "Square"), checklistTile(2, PACKING_ID, "Square").copy(fillId = TRIP_FILL_ID, position = 1)))
        val trip = packingWithTripFill(h)
        val own = h.repo.fills.getValue(PACKING_FILL_ID).items.single()
        advanceUntilIdle()
        val messages = mutableListOf<DeskSideEffect>()
        backgroundScope.launch { h.vm.sideEffect.collect { messages += it } }
        fun done(tile: Long) = (((h.vm.screenState.value as DeskScreenState.Content).tiles.getValue(tile) as DeskTileContent.Ready).data as DeskTileData.Progress).done
        runCurrent()
        assertEquals(listOf(0, 0), listOf(done(1), done(2)))

        val gate = CompletableDeferred<Unit>()
        h.repo.gate = gate
        try {
            h.vm.sendIntent(DeskIntent.ToggleItem(PACKING_ID, PACKING_FILL_ID, own.id, checked = true, surface = DeskItemSurface.Checklist))
            h.vm.sendIntent(DeskIntent.ToggleItem(PACKING_ID, TRIP_FILL_ID, trip.id, checked = true, surface = DeskItemSurface.Checklist))
            runCurrent()
            assertEquals(false, h.repo.fills.getValue(PACKING_FILL_ID).items.single().checked, "the write is still running")
            assertEquals(listOf(1, 1), listOf(done(1), done(2)))

            h.repo.failure = IllegalStateException("disk full")
            gate.complete(Unit)
            runCurrent()
            assertEquals(listOf(0, 0), listOf(done(1), done(2)))
            assertEquals(List(2) { DeskSideEffect.ShowMessage(DeskMessage.ItemUpdateFailed) as DeskSideEffect }, messages.toList())
        } finally {
            // A write left waiting would hold the shared queue for the next test.
            gate.complete(Unit)
            advanceUntilIdle()
        }
    }

    @Test
    fun aTickInTheItemSheet_isThereAtOnce() = runTest(dispatcher) {
        val h = harness(this, tiles = listOf(tile(1, "Today", "Large", 0)), seed = inboxWith(ChecklistFillItem(text = "a", checked = false)))
        val item = h.repo.fills.getValue(INBOX_FILL_ID).items.single()
        h.vm.sendIntent(DeskIntent.OpenItem(DeskItemSheetTarget(INBOX_ID, INBOX_FILL_ID, item.id)))
        runCurrent()
        fun shown() = (h.vm.screenState.value as DeskScreenState.Content).itemSheetUi?.item?.checked
        assertEquals(false, shown())

        val gate = CompletableDeferred<Unit>()
        h.repo.gate = gate
        try {
            h.vm.sendIntent(DeskIntent.ToggleItem(INBOX_ID, INBOX_FILL_ID, item.id, checked = true, surface = DeskItemSurface.Sheet))
            runCurrent()
            assertEquals(true, shown())
            gate.complete(Unit)
            advanceUntilIdle()
            assertEquals(true, shown())
        } finally {
            // A write left waiting would hold the shared queue for the next test.
            gate.complete(Unit)
            advanceUntilIdle()
        }
    }

    /** "Packing": template [Passport], default fill + an extra fill "Trip May", both linked to it. */
    private fun packingWithTripFill(h: Harness): ChecklistFillItem {
        val template = ChecklistItem(text = "Passport")
        val checklist = Checklist(id = PACKING_ID, name = "Packing", items = listOf(template))
        fun row() = ChecklistFillItem(text = "Passport", checked = false).withTemplateItemId(template.id)
        h.repo.seed(checklist to ChecklistFill(id = PACKING_FILL_ID, checklistId = PACKING_ID, name = "default", isDefault = true, items = listOf(row())))
        val trip = row()
        h.repo.seed(checklist to ChecklistFill(id = TRIP_FILL_ID, checklistId = PACKING_ID, name = "Trip May", isDefault = false, items = listOf(trip)))
        return trip
    }

    // ── Scroll survives a round-trip (QA 2026-12-10 frame 40) ───────────────

    /**
     * Away longer than the 5 s WhileSubscribed window (a list detail, the borrowed capture dock), the
     * upstream restarts. A Loading frame on the way back collapses the desk to its header, which clamps
     * the restored scroll to 0 — the desk then reopens at the top.
     */
    @Test
    fun resubscribingAfterTheSharingWindow_neverFallsBackToLoading() = runTest(dispatcher) {
        val h = harness(this, tiles = listOf(tile(1, "Today", "Large", 0)), keepSubscribed = false)
        val seen = mutableListOf<DeskScreenState>()
        val first = backgroundScope.launch { h.vm.screenState.collect { seen += it } }
        advanceUntilIdle()
        runCurrent()
        assertIs<DeskScreenState.Content>(h.vm.screenState.value, "first visit: $seen")
        first.cancel()
        advanceTimeBy(6_000)
        runCurrent()

        val states = mutableListOf<DeskScreenState>()
        backgroundScope.launch { h.vm.screenState.collect { states += it } }
        advanceUntilIdle()
        // The collector lives in backgroundScope: advanceUntilIdle alone never resumes it.
        runCurrent()

        assertTrue(states.isNotEmpty(), "the second visit saw no state at all")
        assertTrue(states.all { it is DeskScreenState.Content }, "a Loading frame on return resets the scroll: $states")
    }

    // ── Edit Home from a tile's menu keeps that tile in view (QA frame 49) ──

    @Test
    fun enterEditFromATileMenu_revealsThatTile() = runTest(dispatcher) {
        val h = harness(this, tiles = listOf(tile(1, "Today", "Large", 0), tile(7, "QuickCapture", "Wide", 1)))

        h.vm.sendIntent(DeskIntent.EnterEdit(DeskEditEntry.TileMenu, tileId = 7))
        advanceUntilIdle()

        val content = h.vm.screenState.value as DeskScreenState.Content
        assertEquals(DeskEditEntry.TileMenu, content.editMode?.entry)
        assertEquals(7L, content.revealTileId)
    }

    @Test
    fun exitEdit_dropsTheReveal_soTheNextEntryRevealsAgain() = runTest(dispatcher) {
        val h = harness(this, tiles = listOf(tile(1, "Today", "Large", 0), tile(7, "QuickCapture", "Wide", 1)))
        h.vm.sendIntent(DeskIntent.EnterEdit(DeskEditEntry.TileMenu, tileId = 7))
        advanceUntilIdle()

        h.vm.sendIntent(DeskIntent.ExitEdit)
        advanceUntilIdle()

        assertNull((h.vm.screenState.value as DeskScreenState.Content).revealTileId)
    }

    @Test
    fun changeReminderTime_opensTheSheetsReminderSurface() = runTest(dispatcher) {
        val item = ChecklistFillItem(text = "Pay rent", checked = false)
        val h = harness(this, tiles = listOf(tile(1, "Today", "Large", 0)))
        h.repo.seed(inboxWith(item))
        h.vm.sendIntent(DeskIntent.ChangeReminderTime(DeskItemSheetTarget(INBOX_ID, INBOX_FILL_ID, item.id)))
        advanceUntilIdle()

        val ui = (h.vm.screenState.value as DeskScreenState.Content).itemSheetUi
        assertEquals(item.id, ui?.item?.id)
        assertTrue(ui?.reminder != null, "reminder surface should be open: $ui")
    }

    @Test
    fun openSheet_survivesProcessDeath() = runTest(dispatcher) {
        val item = ChecklistFillItem(text = "Buy milk", checked = false)
        val saved = SavedStateHandle()
        val target = DeskItemSheetTarget(INBOX_ID, INBOX_FILL_ID, item.id)
        val first = harness(this, tiles = listOf(tile(1, "Today", "Large", 0)), savedState = saved)
        first.repo.seed(inboxWith(item))
        first.vm.sendIntent(DeskIntent.OpenItem(target))
        advanceUntilIdle()

        val restored = harness(this, tiles = listOf(tile(1, "Today", "Large", 0)), savedState = saved, seed = inboxWith(item))
        advanceUntilIdle()

        val content = restored.vm.screenState.value as DeskScreenState.Content
        assertEquals(target, content.itemSheet)
        assertEquals(item.id, content.itemSheetUi?.item?.id)
    }

    // ── One tick, two streams: Room re-reads the open and the done tasks separately ──

    /** Emulator 2026-12-22: "1 left", "5 of 6 done", one task both open and struck, then no closing animation. */
    @Test
    fun lastTick_doneStreamFirst_neverShowsTheTaskTwice_andClosesTheDay() = lastTick(doneStreamFirst = true)

    @Test
    fun lastTick_openStreamFirst_neverLosesTheTask_andClosesTheDay() = lastTick(doneStreamFirst = false)

    private fun lastTick(doneStreamFirst: Boolean) = runTest(dispatcher) {
        val earlier = ChecklistFillItem(text = "Mail", checked = false).withChecked(true, NOW - 3_600_000)
        val last = ChecklistFillItem(text = "Call", checked = false).withReminderAt(NOW + 3_600_000)
        val ticked = last.withChecked(true, NOW)
        fun done(vararg items: ChecklistFillItem) = items.map { CompletedFillItem(INBOX_ID, INBOX_FILL_ID, true, it, it.completedAt!!) }
        val completed = MutableStateFlow(done(earlier))
        val h = harness(this, tiles = listOf(tile(1, "Today", "Large", 0)), seed = inboxWith(earlier, last), completed = completed)
        val states = h.collectStates(this)

        val writes = listOf(
            { completed.value = done(earlier, ticked) },
            { h.repo.seed(inboxWith(earlier, ticked)) },
        )
        (if (doneStreamFirst) writes else writes.reversed()).forEach { write ->
            write()
            advanceUntilIdle()
            runCurrent()
        }

        val days = states.map { ((it as DeskScreenState.Content).tiles.getValue(1L) as DeskTileContent.Ready).data as DeskTileData.Today }
        assertEquals(listOf("1 left, 1 of 2", "0 left, 2 of 2"), days.map { "${it.leftCount} left, ${it.done} of ${it.total}" }.distinct())
        val watch = DayWatch()
        assertNotNull(days.map { watch.next(it, mayPlay = true) }.last(), "the day closes on the tick")
    }

    /** The day's last task stands on both tiles; "Done" on the reminder tile takes it off Today and closes the day. */
    @Test
    fun lastTask_doneOnTheReminderTile_leavesTodayAndClosesTheDay() = runTest(dispatcher) {
        val last = ChecklistFillItem(text = "Call", checked = false).withReminderAt(NOW + 3_600_000)
        val h = harness(this, tiles = listOf(tile(1, "Today", "Large", 0), tile(2, "NextReminder", "Square", 1)), seed = inboxWith(last))
        val states = h.collectStates(this)
        advanceUntilIdle()
        fun shown() = (states.last() as DeskScreenState.Content).tiles.mapValues { (it.value as DeskTileContent.Ready).data }
        val watch = DayWatch()

        val before = shown()
        val today = before.getValue(1L) as DeskTileData.Today
        val shared = assertNotNull((before.getValue(2L) as DeskTileData.NextReminder).reminder).task
        assertEquals(listOf(shared.key), today.rows.map { it.task.key }, "one task, both tiles")
        watch.next(today, mayPlay = true)
        h.vm.sendIntent(DeskIntent.MarkReminderDone(shared.checklistId, shared.fillId!!, shared.item.id))
        advanceUntilIdle()
        runCurrent()

        val after = shown()
        val closed = after.getValue(1L) as DeskTileData.Today
        assertEquals(0 to 1, closed.leftCount to closed.done)
        assertEquals(emptyList(), closed.candidateRows)
        assertNull((after.getValue(2L) as DeskTileData.NextReminder).reminder)
        assertNotNull(watch.next(closed, mayPlay = true), "the day closes on the reminder tile's Done")
    }

    /** A tick in an additional fill is only in the done stream: it still counts, once. */
    @Test
    fun aTickInAnAdditionalFill_isCounted() = runTest(dispatcher) {
        val open = ChecklistFillItem(text = "Call", checked = false).withReminderAt(NOW + 3_600_000)
        val other = ChecklistFillItem(text = "Socks", checked = false).withChecked(true, NOW - 1)
        val h = harness(
            this, tiles = listOf(tile(1, "Today", "Large", 0)), seed = inboxWith(open),
            completed = flowOf(listOf(CompletedFillItem(INBOX_ID, TRIP_FILL_ID, false, other, NOW - 1))),
        )

        val day = (((h.vm.screenState.value as DeskScreenState.Content).tiles.getValue(1L)) as DeskTileContent.Ready).data as DeskTileData.Today
        assertEquals(1 to 1, day.done to day.leftCount)
        assertEquals(listOf("Socks"), day.doneToday.map { it.item.text })
    }

    // ── AI widget: the wiring to the studio (its own table is DeskAiStudioControllerTest) ────────────

    @Test
    fun aiWidget_isMadeKeptAndShown_andUndoGivesTheDraftBack() = runTest(dispatcher) {
        val api = DeskAiStudioControllerTest.FakeApi()
        api.replies += DeskAiReply.Answered(answer("left", "basket"), DeskAiReceipt())
        val h = harness(this, listOf(tile(1, "Projects", "Small", 0)), seed = inboxWith(ChecklistFillItem(text = "Socks", checked = false)), ai = aiDeps(api, available = true))
        suspend fun ai(action: DeskAiAction) {
            h.vm.sendIntent(DeskIntent.Ai(action))
            runCurrent()
        }
        fun content() = h.vm.screenState.value as DeskScreenState.Content

        onScreen(h) {
            assertTrue(content().aiWidgetAvailable)
            ai(DeskAiAction.Open(DeskAiEntry.AskRow))
            ai(DeskAiAction.PromptChanged("what is left"))
            ai(DeskAiAction.Create)
            val draft = (content().aiStudio?.phase as DeskAiPhase.Draft).draft
            assertEquals(1, (draft.tile.content as DeskAiContent.Ready).number)

            val before = h.layout()
            ai(DeskAiAction.Keep)
            val kept = h.layout().last()
            assertEquals(DeskTileKind.AiWidget to draft.tile.recipe, kept.kind to kept.recipe)
            assertEquals(DeskOpKind.AiAdd, content().snackbar?.kind)
            assertEquals(kept.id, content().revealTileId)
            assertEquals(draft.tile, (content().tiles.getValue(kept.id) as DeskTileContent.Ready).data, "the desk shows what the draft showed")

            h.vm.sendIntent(DeskIntent.Undo(content().snackbar!!.opId))
            runCurrent()
            assertEquals(before, h.layout())
            assertEquals(draft, (content().aiStudio?.phase as DeskAiPhase.Draft).draft)
        }
    }

    @Test
    fun aiWidget_notAvailable_asksNobody() = runTest(dispatcher) {
        val api = DeskAiStudioControllerTest.FakeApi()
        val h = harness(this, listOf(tile(1, "Projects", "Small", 0)), ai = aiDeps(api, available = false))
        onScreen(h) {
            h.vm.sendIntent(DeskIntent.Ai(DeskAiAction.Open(DeskAiEntry.Desk)))
            runCurrent()
            val content = h.vm.screenState.value as DeskScreenState.Content
            assertEquals(false to null, content.aiWidgetAvailable to content.aiStudio)
            assertTrue(api.log.isEmpty())
        }
    }

    @Test
    fun aiWidgetThisBuildCannotRead_isNotResized_andTheUserIsTold() = runTest(dispatcher) {
        val h = harness(this, listOf(tile(1, "AiWidget", "Square", 0)))
        val effects = h.collectEffects(this)
        h.vm.sendIntent(DeskIntent.ResizeTile(1, DeskTileSize.Large, DeskOpSource.entries.first()))
        runCurrent()
        assertEquals(DeskTileSize.Square, h.layout().single().size)
        assertEquals(listOf<DeskSideEffect>(DeskSideEffect.ShowMessage(DeskMessage.SaveFailed)), effects)
    }

    /** runCurrent, and a stop at any end: the minute clock of a visible desk never lets the scheduler go idle. */
    private suspend fun TestScope.onScreen(h: Harness, block: suspend () -> Unit) {
        h.vm.sendIntent(DeskIntent.Started(DeskVisitSource.entries.first()))
        runCurrent()
        try {
            block()
        } finally {
            h.vm.sendIntent(DeskIntent.Stopped)
            runCurrent()
        }
    }

    // ── Beside the list, not on screen ───────────────────────────────────────

    @Test
    fun aWriteThatOnlyTouchesTheList_subscribesToNoFillAgain() = runTest(dispatcher) {
        val h = harness(this, tiles = listOf(tile(1, "Today", "Large", 0)))
        h.repo.seed(inboxWith(ChecklistFillItem(text = "a", checked = false)))
        advanceUntilIdle()
        val before = h.repo.fillSubscriptions

        h.repo.updateChecklistTemplate(h.repo.getChecklistById(INBOX_ID)!!.copy(updatedAt = 5L))
        advanceUntilIdle()

        assertEquals(before, h.repo.fillSubscriptions)
    }

    @Test
    fun aHiddenDesk_takesNewDataALittleLater_orAtOnceWhenItIsOpened() = runTest(dispatcher) {
        val h = harness(this, tiles = listOf(tile(1, "Today", "Large", 0)), waitsForVisit = true)
        h.repo.seed(inboxWith(ChecklistFillItem(text = "a", checked = false).withReminderAt(NOW + 1)))
        advanceUntilIdle()
        val states = h.collectStates(this)
        fun tile() = states.last().let { it as DeskScreenState.Content }.tiles
        suspend fun write(text: String) = inboxWith(ChecklistFillItem(text = text, checked = false).withReminderAt(NOW + 1)).let { h.repo.updateFill(it.second) }
        val shown = tile()

        write("b")
        write("c")
        runCurrent()
        assertEquals(shown, tile(), "not in the frame of the tap on the list")
        advanceTimeBy(1_000)
        assertTrue("c" in tile().toString())

        write("d")
        runCurrent()
        assertFalse("text=d" in tile().toString())
        onScreen(h) { assertTrue("text=d" in tile().toString(), "an opened desk is up to date") }
    }

    private fun aiDeps(api: DeskAiWidgetApi, available: Boolean) = DeskAiDeps(
        api, DeskAiStudioControllerTest.FakeStore(), DeskAiStudioControllerTest.FakeWallet(), language = { "en" }, available = available,
    )

    // ── harness ──────────────────────────────────────────────────────────────

    private class Harness(
        val vm: DeskViewModel,
        val dao: FakeDeskDao,
        val repo: Repo,
        val creator: FakeCreator,
        val pinner: FakePinner,
        val offer: FakeOffer,
        val analytics: RecordingAnalytics,
        val logger: RecordingLogger,
    ) {
        suspend fun layout(): List<DeskPlacement> =
            DeskRepository(dao, ChecklistTransactionRunner { it() }, flowOf(false), RecordingLogger()).observeLayout().first().placements

        fun collectEffects(scope: TestScope): List<DeskSideEffect> {
            val list = mutableListOf<DeskSideEffect>()
            // UNDISPATCHED: subscribed before this returns — the flow has no replay, and an effect
            // emitted synchronously by the next intent would otherwise reach no one.
            scope.backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) { vm.sideEffect.collect { list += it } }
            return list
        }

        fun collectStates(scope: TestScope): List<DeskScreenState> {
            val list = mutableListOf<DeskScreenState>()
            scope.backgroundScope.launch { vm.screenState.collect { list += it } }
            scope.runCurrent()
            return list
        }
    }

    private suspend fun harness(
        scope: TestScope,
        tiles: List<DeskTileEntity>,
        canCreate: Boolean = true,
        creatorGate: CompletableDeferred<Unit>? = null,
        pinner: FakePinner = FakePinner(supported = true, outcome = DeskExportOutcome.Cancelled),
        offerAvailable: Boolean = false,
        landing: DeskOnboardingLanding? = null,
        savedState: SavedStateHandle? = null,
        seed: Pair<Checklist, ChecklistFill>? = null,
        keepSubscribed: Boolean = true,
        completed: Flow<List<CompletedFillItem>> = flowOf(emptyList()),
        ai: DeskAiDeps? = null,
        prefs: DeskPrefsRepository = FakeDeskPrefs(),
        waitsForVisit: Boolean = false,
    ): Harness {
        val dao = FakeDeskDao()
        if (tiles.isNotEmpty()) dao.insertTiles(tiles)
        dao.upsertState(DeskStateEntity(updatedAt = 1, syncStatus = SyncStatus.SYNCED.value))
        val repo = Repo()
        // Before the ViewModel: a restored sheet reads its row in init.
        seed?.let(repo::seed)
        val creator = FakeCreator(repo, creatorGate)
        val offer = FakeOffer(offerAvailable)
        val analytics = RecordingAnalytics()
        val logger = RecordingLogger()
        val vm = DeskViewModel(
            deskRepository = DeskRepository(dao, ChecklistTransactionRunner { it() }, flowOf(false), logger, clock = { NOW }),
            checklistRepository = repo,
            completedItems = object : CompletedItemsRepository {
                override fun observeItemsCompletedSince(sinceMillis: Long): Flow<List<CompletedFillItem>> = completed
            },
            deskPrefs = prefs,
            homeView = HomeViewHolder(FakeHomeViewPrefs(), analytics, logger, deskSupported = true),
            reminderScheduler = NoScheduler,
            analytics = analytics,
            logger = logger,
            clock = { NOW },
            timeZone = { TimeZone.UTC },
            deps = DeskViewModelDeps(
                widgetPinner = pinner,
                exportSupported = true,
                widgetOfferGate = offer,
                exampleCreator = creator,
                canCreateChecklist = { canCreate },
                savedState = savedState,
                landing = landing,
                ai = ai,
                waitsForVisit = waitsForVisit,
            ),
            resolveInboxTitle = { "Inbox" },
        )
        if (keepSubscribed) scope.backgroundScope.launch { vm.screenState.collect { } }
        // AppViewModel's intent collector must be subscribed before the first sendIntent (tryEmit
        // into a SharedFlow without subscribers drops it), and the first layout must have landed.
        scope.advanceUntilIdle()
        return Harness(vm, dao, repo, creator, pinner, offer, analytics, logger)
    }

    private fun tile(id: Long, kind: String, size: String, position: Int) =
        DeskTileEntity(id = id, tileKey = "t$id", kind = kind, size = size, position = position, createdAt = 1)

    // ── A new desk says nothing twice (SPEC first-minutes §9) ────────────────

    private fun newDeskTiles() = listOf(
        DeskTileEntity(id = 1, tileKey = "t1", kind = "Today", size = "Large", position = 0, briefSlot = 0, createdAt = 1),
        tile(2, "QuickCapture", "Wide", 1),
    )

    private fun twoDays() = inboxWith(
        ChecklistFillItem(text = "a", checked = false).withReminderAt(NOW + 3_600_000L),
        ChecklistFillItem(text = "b", checked = false).withReminderAt(NOW + 3 * 86_400_000L),
    )

    /** The desk of a device with [prefs], opened once; [check] reads it while it is on screen. */
    private suspend fun TestScope.openDesk(prefs: DeskPrefsRepository, seed: Pair<Checklist, ChecklistFill> = twoDays(), check: suspend (Harness) -> Unit) {
        val h = harness(this, tiles = newDeskTiles(), seed = seed, prefs = prefs)
        onScreen(h) { check(h) }
    }

    private val startKinds = listOf(DeskTileKind.Today, DeskTileKind.QuickCapture)

    @Test
    fun newDesk_getsTheReminderAndWeekTiles_whenTasksStandOnTwoDays_once() = runTest(dispatcher) {
        val prefs = FakeDeskPrefs(autoAdded = emptySet())

        openDesk(prefs) { h ->
            h.vm.sendIntent(DeskIntent.Started(DeskVisitSource.entries.first()))
            runCurrent()

            assertEquals(startKinds + listOf(DeskTileKind.NextReminder, DeskTileKind.WeekAhead), h.layout().map { it.kind })
            assertEquals(setOf("NextReminder", "WeekAhead"), prefs.autoAdded)
        }
    }

    @Test
    fun newDesk_aTileThePersonRemovedDoesNotComeBack() = runTest(dispatcher) {
        openDesk(FakeDeskPrefs(autoAdded = setOf("NextReminder", "WeekAhead"))) { h ->
            assertEquals(startKinds, h.layout().map { it.kind })
        }
    }

    @Test
    fun aDeskSeededBeforeThisRelease_isLeftAsItIs() = runTest(dispatcher) {
        openDesk(FakeDeskPrefs(autoAdded = null)) { h -> assertEquals(startKinds, h.layout().map { it.kind }) }
    }

    private fun TestScope.aiEntryHeld(h: Harness): Boolean =
        assertIs<DeskScreenState.Content>(h.collectStates(this).last()).aiEntryHeld

    @Test
    fun ownWidgetPlaces_waitOnANewDesk_withFewerThanFourTasks() = runTest(dispatcher) {
        openDesk(FakeDeskPrefs(autoAdded = emptySet())) { h -> assertTrue(aiEntryHeld(h)) }
    }

    @Test
    fun ownWidgetPlaces_standOnADeskSeededBefore() = runTest(dispatcher) {
        openDesk(FakeDeskPrefs(autoAdded = null)) { h -> assertFalse(aiEntryHeld(h)) }
    }

    @Test
    fun ownWidgetPlaces_comeWithTheFourthTask() = runTest(dispatcher) {
        val four = inboxWith(*Array(4) { ChecklistFillItem(text = "t$it", checked = false) })
        openDesk(FakeDeskPrefs(autoAdded = emptySet()), seed = four) { h -> assertFalse(aiEntryHeld(h)) }
    }

    private fun checklistTile(id: Long, checklistId: Long, size: String) =
        tile(id, "Progress", size, 0).copy(bindingType = "checklist", checklistId = checklistId)

    private fun exampleTile(id: Long) = DeskTileEntity(
        id = id, tileKey = "t$id", kind = "Checklist", size = "Square", position = 0,
        bindingType = "example", templateId = "weekly-grocery-list", createdAt = 1,
    )

    private fun inboxWith(vararg items: ChecklistFillItem) = Checklist(id = INBOX_ID, name = "Inbox", items = emptyList(), isInbox = true) to
        ChecklistFill(id = INBOX_FILL_ID, checklistId = INBOX_ID, name = "default", isDefault = true, items = items.toList())

    // ── fakes ────────────────────────────────────────────────────────────────

    private class FakeCreator(private val repo: Repo, private val gate: CompletableDeferred<Unit>?) : StarterChecklistCreator {
        val calls = mutableListOf<String>()
        override suspend fun createFromTemplate(templateId: String): Long {
            calls += templateId
            gate?.await()
            repo.seed(
                Checklist(id = NEW_LIST_ID, name = "Groceries", items = emptyList()) to ChecklistFill(
                    id = NEW_FILL_ID, checklistId = NEW_LIST_ID, name = "default", isDefault = true,
                    items = listOf("Milk", "Eggs", "Bread").map { ChecklistFillItem(text = it, checked = false) },
                ),
            )
            return NEW_LIST_ID
        }
    }

    private class FakePinner(private val supported: Boolean, private val outcome: DeskExportOutcome) : DeskWidgetPinner {
        val requests = mutableListOf<DeskExportSpec>()
        override fun isPinSupported(): Boolean = supported
        override suspend fun requestPin(spec: DeskExportSpec): DeskExportOutcome {
            requests += spec
            return outcome
        }
    }

    private class FakeOffer(private var available: Boolean) : WidgetOfferGate {
        var claims = 0
        override suspend fun isShown(): Boolean = !available
        override suspend fun markShown() { available = false }
        override suspend fun tryClaim(): Boolean {
            if (!available) return false
            available = false
            claims++
            return true
        }
    }

    private class FakeDeskPrefs(var autoAdded: Set<String>? = null) : DeskPrefsRepository {
        private val tick = MutableStateFlow(false)
        override suspend fun getAutoAddedTiles(): Set<String>? = autoAdded
        override suspend fun setAutoAddedTiles(kinds: Set<String>) { autoAdded = kinds }
        override suspend fun getBriefDay(): Long = Long.MAX_VALUE
        override suspend fun setBriefDay(briefDay: Long) = Unit
        override val firstTickDone: Flow<Boolean> = tick
        override suspend fun markFirstTickDone() { tick.value = true }
        override val glanceMatchWallpaper: Flow<Boolean> = flowOf(true)
        override suspend fun setGlanceMatchWallpaper(enabled: Boolean) = Unit
        override suspend fun isDeskInitialSyncDone(uid: String): Boolean = true
        override suspend fun markDeskInitialSyncDone(uid: String) = Unit
    }

    private class FakeHomeViewPrefs : HomeViewPrefsRepository {
        override suspend fun getHomeView(): String? = "desk"
        override suspend fun setHomeView(value: String) = Unit
        override suspend fun resolveHomeView(isOnboardingPassed: Boolean) = HomeViewResolution("desk", HomeViewResolveReason.Stored)
    }

    private object NoScheduler : ChecklistReminderScheduler {
        override fun scheduleReminder(checklistId: Long, triggerAtMillis: Long) = Unit
        override fun cancelReminder(checklistId: Long) = Unit
        override suspend fun rescheduleAllActiveReminders() = Unit
        override fun scheduleRepeat(checklistId: Long, triggerAtMillis: Long) = Unit
        override fun cancelRepeat(checklistId: Long) = Unit
        override suspend fun rescheduleAllActiveRepeats() = Unit
        override fun scheduleItemReminder(checklistId: Long, fillId: Long, itemId: String, triggerAtMillis: Long) = Unit
        override fun cancelItemReminder(checklistId: Long, fillId: Long, itemId: String) = Unit
        override fun scheduleItemRepeat(checklistId: Long, fillId: Long, itemId: String, triggerAtMillis: Long) = Unit
        override fun cancelItemRepeat(checklistId: Long, fillId: Long, itemId: String) = Unit
    }

    /** In-memory lists + fills; every write re-emits the flows like Room. */
    private class Repo : ChecklistRepository {
        private val lists = MutableStateFlow<List<Checklist>>(emptyList())
        private val fillsFlow = MutableStateFlow<Map<Long, ChecklistFill>>(emptyMap())
        val fills: Map<Long, ChecklistFill> get() = fillsFlow.value

        /** Every write waits for it. */
        var gate: CompletableDeferred<Unit>? = null
        var failure: Exception? = null

        /** Observers only: a one-shot read leaves at its first value. */
        var fillSubscriptions = 0

        fun seed(pair: Pair<Checklist, ChecklistFill>) {
            lists.value = lists.value.filterNot { it.id == pair.first.id } + pair.first
            fillsFlow.value = fillsFlow.value + (pair.second.id to pair.second)
        }

        override val checklists: Flow<List<Checklist>> = lists
        override suspend fun addChecklist(checklist: Checklist): Long = 0L
        override suspend fun updateChecklist(checklist: Checklist) {}
        override suspend fun updateChecklistTemplate(checklist: Checklist) {
            lists.value = lists.value.map { if (it.id == checklist.id) checklist else it }
        }
        override suspend fun deleteChecklist(checklist: Checklist) {}
        override suspend fun getChecklistById(id: Long): Checklist? = lists.value.firstOrNull { it.id == id }
        override fun observeChecklistById(id: Long): Flow<Checklist?> = lists.map { l -> l.firstOrNull { it.id == id } }
        override suspend fun reorderChecklists(orderedIds: List<Long>) {}
        override suspend fun setSeparateCompleted(checklistId: Long, value: Boolean) {}
        override suspend fun setAutoDeleteCompleted(checklistId: Long, value: Boolean) {}
        override suspend fun setFoldersEnabled(checklistId: Long, value: Boolean) {}
        override suspend fun setReminder(checklistId: Long, reminderAt: Long?) {}
        override suspend fun countActiveReminders(): Int = 0
        override suspend fun getActiveReminders(): List<ChecklistReminderInfo> = emptyList()
        override suspend fun getDefaultFillOneShot(checklistId: Long): ChecklistFill? = fills.values.firstOrNull { it.checklistId == checklistId && it.isDefault }
        override suspend fun getAllItemRemindersForRescheduling(): List<ItemReminderInfo> = emptyList()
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
        override fun getFillsByChecklistId(checklistId: Long): Flow<List<ChecklistFill>> =
            fillsFlow.map { m -> m.values.filter { it.checklistId == checklistId } }
        override fun getDefaultFillByChecklistId(checklistId: Long): Flow<ChecklistFill?> =
            flow {
                val first = fillsFlow.first()
                emit(first)
                fillSubscriptions++
                emitAll(fillsFlow)
            }.distinctUntilChanged().map { m -> m.values.firstOrNull { it.checklistId == checklistId && it.isDefault } }
        override fun getAdditionalFillsByChecklistId(checklistId: Long): Flow<List<ChecklistFill>> = flowOf(emptyList())
        override suspend fun getFillById(id: Long): ChecklistFill? = fills[id]
        override suspend fun getFillCountByChecklistId(checklistId: Long): Int = 1
        override suspend fun addFill(fill: ChecklistFill): Long = 0L
        override suspend fun updateFill(fill: ChecklistFill) {
            gate?.await()
            failure?.let { throw it }
            fillsFlow.value = fillsFlow.value + (fill.id to fill)
        }
        override suspend fun deleteFill(fill: ChecklistFill) {}
        override suspend fun reorderItems(fill: ChecklistFill, checklist: Checklist) {}
        override fun observeRemindersInRange(fromMs: Long, toMs: Long): Flow<List<TodayReminderInfo>> = flowOf(emptyList())
        override suspend fun getRemindersInRange(fromMs: Long, toMs: Long): List<TodayReminderInfo> = emptyList()
        /** Mirrors `ChecklistRepositoryImpl.togglePriority`: fill AND the linked template row, any fill. */
        override suspend fun togglePriority(fillId: Long, itemId: String): Result<Unit> {
            val fill = fills[fillId] ?: return Result.failure(IllegalStateException("Fill $fillId not found"))
            val item = fill.items.firstOrNull { it.id == itemId } ?: return Result.failure(IllegalStateException("no $itemId"))
            val priority = if (item.priority == 0) 1 else 0
            updateFill(fill.copy(items = fill.items.map { if (it.id == itemId) it.withPriority(priority) else it }))
            lists.value = lists.value.map { c ->
                if (c.id != fill.checklistId) c else c.copy(
                    items = c.items.map { t ->
                        val linked = item.templateItemId?.let { t.id == it } ?: (t.text == item.text)
                        if (linked) t.withPriority(priority) else t
                    },
                )
            }
            return Result.success(Unit)
        }
        override suspend fun addAttachment(fillId: Long, itemId: String, attachment: Attachment) = Unit
        override suspend fun removeAttachment(fillId: Long, itemId: String, attachmentId: String) = Unit
    }

    private companion object {
        const val NOW = 1_700_000_000_000L
        const val NEW_LIST_ID = 77L
        const val NEW_FILL_ID = 770L
        const val INBOX_ID = 1L
        const val INBOX_FILL_ID = 10L
        const val PACKING_ID = 2L
        const val PACKING_FILL_ID = 20L
        const val TRIP_FILL_ID = 21L
    }
}
