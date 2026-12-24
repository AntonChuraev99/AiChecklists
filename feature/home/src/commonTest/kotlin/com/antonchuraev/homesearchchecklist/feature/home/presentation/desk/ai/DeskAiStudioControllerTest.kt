package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai

import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents.AiWidget
import com.antonchuraev.homesearchchecklist.core.datastore.api.DeskAiDraftStore
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskDensity
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskListData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskMessage
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPlacement
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileBinding
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileSize
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskViewInput
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.RecordingAnalytics
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.RecordingLogger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The event table of the AI widget (FEATURE_SPEC §2.3, §8.1) against a fake server. */
@OptIn(ExperimentalCoroutinesApi::class)
class DeskAiStudioControllerTest {

    private val api = FakeApi()
    private val store = FakeStore()
    private val wallet = FakeWallet()
    private val host = FakeHost()
    private val analytics = RecordingAnalytics()
    private val logger = RecordingLogger()
    private var ids = 0

    // ── Create ───────────────────────────────────────────────────────────────

    @Test
    fun createTwice_isOneRequest_savedBeforeItIsSent() = runTest {
        val studio = start()
        api.gate = CompletableDeferred()
        api.onSend = { assertTrue(it.requestId in store.value.orEmpty(), "sent before it was saved") }
        studio.type("books this year")
        studio.onAction(DeskAiAction.Create)
        studio.onAction(DeskAiAction.Create)
        assertIs<DeskAiPhase.Building>(phase(studio), "at once, before the server answers")
        advanceUntilIdle()
        studio.onAction(DeskAiAction.Create)
        api.gate!!.complete(Unit)
        advanceUntilIdle()
        assertEquals(1, api.sent.size)
        assertIs<DeskAiPhase.Draft>(phase(studio))
        assertEquals(1, events(AiWidget.REQUESTED).size)
    }

    @Test
    fun emptyText_aFullDesk_andAFailedSave_sendNothing() = runTest {
        val studio = start()
        studio.type("   ")
        studio.act(DeskAiAction.Create)
        assertEquals(DeskAiInputProblem.Empty, assertIs<DeskAiPhase.Input>(phase(studio)).problem)

        host.full = true
        studio.type("books")
        studio.act(DeskAiAction.Create)
        assertEquals(listOf(DeskMessage.HomeFull), host.messages)

        host.full = false
        store.failWrites = true
        studio.act(DeskAiAction.Create)
        assertEquals(DeskMessage.SaveFailed, host.messages.last())
        assertEquals("books", assertIs<DeskAiPhase.Input>(phase(studio)).text)
        assertTrue(api.sent.isEmpty())
    }

    @Test
    fun aLongText_isCut_andTheFieldSaysSo() = runTest {
        val studio = start()
        studio.type("a".repeat(301))
        val input = assertIs<DeskAiPhase.Input>(phase(studio))
        assertEquals(300 to DeskAiInputProblem.TooLong, input.text.length to input.problem)
    }

    // ── The end of a request ─────────────────────────────────────────────────

    /** The number comes from the served price, so two different ones must both show up; a missing one shows nothing. */
    @Test
    fun returnedCredits_areTheServedPrice_andOnlyWhenTheServerSaysSo() = runTest {
        for (price in listOf(7, 11, null)) {
            wallet.prices.value = DeskAiPrices(build = price)
            val studio = start()
            api.replies += cannot(refunded = true)
            studio.create("the weather")
            assertEquals(DeskAiPhase.Cannot(DeskAiCannotReason.OutsideData, price), phase(studio))
            studio.act(DeskAiAction.Close)
            assertEquals(DeskAiPhase.Closed, phase(studio), "seen once, then gone")
        }
        wallet.prices.value = DeskAiPrices(build = 7)
        val studio = start()
        api.replies += DeskAiReply.ModelFailed("model_failed", DeskAiReceipt())
        studio.create("books")
        assertEquals(DeskAiPhase.Failed(DeskAiFailure.Server, null), phase(studio))
    }

    @Test
    fun noCredits_keepsTheWords_andTheNextTryHasANewId() = runTest {
        val studio = start()
        api.replies += DeskAiReply.NoCredits(DeskAiReceipt(balance = 3))
        studio.create("books")
        assertEquals(DeskAiPhase.NoCredits("books"), phase(studio))
        assertEquals(3, wallet.balance.value)
        studio.act(DeskAiAction.Upgrade)
        assertEquals(1, host.paywalls)
        studio.act(DeskAiAction.Create)
        assertIs<DeskAiPhase.Draft>(phase(studio))
        assertNotEquals(api.sent[0].requestId, api.sent[1].requestId)
    }

    @Test
    fun anAnswerThatBreaksTheContract_isAFailure_notAWidget() = runTest {
        val studio = start()
        api.replies += widget(answer("done", "jar", list = "l99"))
        studio.create("books")
        assertEquals(DeskAiPhase.Failed(DeskAiFailure.Server, null), phase(studio))
        assertEquals(1, logger.errors.size)
    }

    @Test
    fun busyAndInProgress_areAskedAgain_withTheSameId() = runTest {
        val studio = start()
        api.replies += listOf(DeskAiReply.Busy(1000), DeskAiReply.InProgress(3000))
        studio.create("books")
        assertIs<DeskAiPhase.Draft>(phase(studio))
        assertEquals(1, api.sent.distinct().size)
        assertEquals(3, api.sent.size)
    }

    @Test
    fun noServerUser_registers_andSendsTheSameIdOnce() = runTest {
        wallet.userId.value = ""
        wallet.registersAs = "u1"
        val studio = start()
        api.replies += DeskAiReply.NoUser
        wallet.afterRegister = { wallet.registersAs = "u2" }
        studio.create("books")
        assertIs<DeskAiPhase.Draft>(phase(studio))
        assertEquals(listOf("u1", "u2"), api.sent.map { it.userId })
        assertEquals(1, api.sent.map { it.requestId }.distinct().size)
        assertTrue(api.discarded.isEmpty(), "a new id of the same person is not another account")

        studio.act(DeskAiAction.Keep)
        api.replies += listOf(DeskAiReply.NoUser, DeskAiReply.NoUser)
        studio.create("films")
        assertIs<DeskAiPhase.Failed>(phase(studio), "no second registration")
        assertEquals(4, api.sent.size)
    }

    // ── Offline and a killed process ─────────────────────────────────────────

    @Test
    fun offline_keepsTheId_andRetrySendsTheSameBody() = runTest {
        val studio = start()
        api.replies += DeskAiReply.Unknown(offline = true)
        studio.create("books")
        assertEquals(DeskAiPhase.Failed(DeskAiFailure.Offline, null), phase(studio))
        studio.act(DeskAiAction.Close)
        assertIs<DeskAiPhase.Failed>(phase(studio), "the build may be paid for, so its id is not forgotten")
        studio.onAction(DeskAiAction.Retry)
        studio.onAction(DeskAiAction.Retry)
        advanceUntilIdle()
        assertEquals(2, api.sent.size)
        assertEquals(api.sent[0], api.sent[1])
        assertIs<DeskAiPhase.Draft>(phase(studio))
        assertEquals(listOf("offline"), events(AiWidget.RESULT).map { it[AiWidget.PARAM_OUTCOME] }, "one result for one id")
    }

    @Test
    fun aFinalFailure_isRetriedWithANewId() = runTest {
        val studio = start()
        api.replies += DeskAiReply.ModelFailed("model_failed", DeskAiReceipt(refunded = true))
        studio.create("books")
        studio.act(DeskAiAction.Retry)
        assertIs<DeskAiPhase.Draft>(phase(studio))
        assertNotEquals(api.sent[0].requestId, api.sent[1].requestId)
    }

    @Test
    fun aKilledBuild_isSentAgain_withTheSameIdAndBody() = runTest {
        val first = start()
        api.gate = CompletableDeferred()
        first.create("books")
        kill()
        api.gate = null
        host.lists = host.lists + list(9, "Made since then")
        val second = start()
        assertEquals(2, api.sent.size)
        assertEquals(api.sent[0], api.sent[1])
        assertIs<DeskAiPhase.Draft>(phase(second))
        assertEquals(true, events(AiWidget.RESULT).single()[AiWidget.PARAM_RESUMED])
    }

    @Test
    fun aReadyDraft_isThereAfterARestart_andOpenShowsIt() = runTest {
        start().create("books")
        kill()
        val studio = start()
        assertEquals(1, api.sent.size)
        studio.act(DeskAiAction.Open(DeskAiEntry.AskRow))
        assertIs<DeskAiPhase.Draft>(phase(studio))
        assertEquals("ask_row", events(AiWidget.OPENED).last()[AiWidget.PARAM_ENTRY])
        assertEquals(true, events(AiWidget.OPENED).last()[AiWidget.PARAM_RESUMED])
    }

    // ── Cancel ───────────────────────────────────────────────────────────────

    @Test
    fun cancel_asksTheServer_andPromisesOnlyWhatItSaid() = runTest {
        for ((refunded, shown) in listOf(true to 7, false to null)) {
            val studio = start()
            api.gate = CompletableDeferred()
            studio.create("books")
            api.discards += DeskAiDiscardReply.Done(refunded, DeskAiReceipt(balance = 50))
            studio.act(DeskAiAction.Discard)
            assertEquals(DeskAiPhase.Closed, phase(studio))
            assertEquals(api.sent.last().requestId, api.discarded.last().second)
            assertEquals(DeskAiNoticeKind.Cancelled(shown), studio.state.value.notice?.kind)
            assertNull(store.value)
            api.gate!!.complete(Unit)
            advanceUntilIdle()
            assertEquals(DeskAiPhase.Closed, phase(studio), "a late answer changes nothing")
            kill()
        }
    }

    @Test
    fun cancelOffline_waits_andGoesBeforeTheNextRequest() = runTest {
        val studio = start()
        api.gate = CompletableDeferred()
        studio.create("books")
        api.discards += DeskAiDiscardReply.NotDelivered
        studio.act(DeskAiAction.Discard)
        assertEquals(DeskAiPhase.Closed, phase(studio))
        assertEquals(DeskAiNoticeKind.Cancelled(null), studio.state.value.notice?.kind)
        assertEquals("pending", events(AiWidget.DISCARDED).single()[AiWidget.PARAM_REFUNDED])
        api.gate = null

        api.discards += DeskAiDiscardReply.NotDelivered
        studio.create("films")
        assertEquals(1, api.sent.size, "the cancel has not arrived, so nothing new is sent")
        assertEquals(DeskAiInputProblem.Offline, assertIs<DeskAiPhase.Input>(phase(studio)).problem)

        studio.act(DeskAiAction.Create)
        assertEquals(listOf("send r1", "discard r1", "discard r1", "discard r1", "send r2"), api.log)
        assertIs<DeskAiPhase.Draft>(phase(studio))
    }

    @Test
    fun cancelThatCameTooLate_showsTheReadyDraft() = runTest {
        val studio = start()
        api.gate = CompletableDeferred()
        studio.create("books")
        api.discards += alreadyDone()
        studio.act(DeskAiAction.Discard)
        val draft = assertIs<DeskAiPhase.Draft>(phase(studio))
        assertTrue(studio.state.value.open)
        assertEquals("Books", draft.draft.listTitle, "the alias was turned into a list of this device")
        assertTrue(events(AiWidget.DISCARDED).isEmpty())
    }

    @Test
    fun cancelThatCameTooLate_fromTheQueueAfterARestart() = runTest {
        val first = start()
        api.gate = CompletableDeferred()
        first.create("books")
        api.discards += DeskAiDiscardReply.NotDelivered
        first.act(DeskAiAction.Discard)
        kill()
        api.discards += alreadyDone()
        val studio = start()
        assertEquals("Books", assertIs<DeskAiPhase.Draft>(phase(studio)).draft.listTitle)
        assertFalse(studio.state.value.open, "the entry says it is ready; nothing jumps up")
        kill()
        start()
        assertEquals(2, api.discarded.size, "answered, so not asked again")
    }

    @Test
    fun createWhileACancelIsOnItsWay_theReadyWidgetWins_andNothingNewIsSent() = runTest {
        val studio = start()
        api.gate = CompletableDeferred()
        studio.create("books")
        holdTheNextCancel()
        studio.act(DeskAiAction.Discard)
        studio.create("films")
        assertTheReturnedWidgetWins(studio)
    }

    @Test
    fun createWhileTheQueueOfARestartIsOnItsWay_theReadyWidgetWins() = runTest {
        val first = start()
        api.gate = CompletableDeferred()
        first.create("books")
        api.discards += DeskAiDiscardReply.NotDelivered
        first.act(DeskAiAction.Discard)
        kill()
        holdTheNextCancel()
        val studio = start()
        studio.create("films")
        assertTheReturnedWidgetWins(studio)
    }

    @Test
    fun createWhileTheQueueOfAReturnToTheDeskIsOnItsWay_theReadyWidgetWins() = runTest {
        val studio = start()
        api.gate = CompletableDeferred()
        studio.create("books")
        api.discards += DeskAiDiscardReply.NotDelivered
        studio.act(DeskAiAction.Discard)
        holdTheNextCancel()
        studio.onDeskShown()
        advanceUntilIdle()
        studio.create("films")
        assertTheReturnedWidgetWins(studio)
    }

    /** The next cancel waits for [FakeApi.discardGate] and then finds the widget ready; new requests answer at once. */
    private fun holdTheNextCancel() {
        api.gate = null
        api.discardGate = CompletableDeferred()
        api.discards += alreadyDone(answer("left", "basket", list = "l1"))
    }

    /** "books" came back as a [DeskAiMeasure.Left] widget while "films" was waiting to be sent. */
    private fun TestScope.assertTheReturnedWidgetWins(studio: DeskAiStudioController) {
        assertEquals(DeskAiJobKind.Build, studio.state.value.starting, "the tap waits for the cancel")
        api.discardGate!!.complete(Unit)
        advanceUntilIdle()
        assertEquals(1, api.sent.size, "a second build would be charged and would replace the paid widget")
        val state = studio.state.value
        assertEquals(DeskAiMeasure.Left, state.draft?.widget?.recipe?.measure)
        assertEquals("films", state.typing?.text, "the words stay")
        assertNull(state.starting)
        assertTrue(state.open)
        assertIs<DeskAiPhase.Draft>(phase(studio))
        kill()
        assertEquals(DeskAiMeasure.Left, start().state.value.draft?.widget?.recipe?.measure, "it was saved")
    }

    // ── The draft ────────────────────────────────────────────────────────────

    @Test
    fun discardOfAReadyDraft_callsNoServer_andUndoBringsItBackWhole() = runTest {
        val studio = start()
        studio.create("books")
        studio.act(DeskAiAction.Restyle(DeskTileSize.Large, DeskAiAccent.Pink))
        val before = studio.state.value.draft
        studio.act(DeskAiAction.Discard)
        assertEquals(DeskAiPhase.Closed, phase(studio))
        assertEquals(DeskAiNoticeKind.Dropped, studio.state.value.notice?.kind)
        studio.act(DeskAiAction.RestoreDraft)
        assertEquals(before, studio.state.value.draft)

        studio.act(DeskAiAction.Discard)
        kill()
        val restarted = start()
        assertEquals(before, restarted.state.value.draft, "the process died while Undo was still on screen")

        restarted.act(DeskAiAction.Discard)
        assertTrue(events(AiWidget.DISCARDED).isEmpty())
        restarted.act(DeskAiAction.NoticeDismissed(restarted.state.value.notice!!.id))
        assertNull(store.value)
        assertEquals("false", events(AiWidget.DISCARDED).single()[AiWidget.PARAM_REFUNDED])
        assertTrue(api.discarded.isEmpty())
    }

    @Test
    fun aWidgetThatComesBackDuringUndo_waitsForItsEnd_andNeitherIsLost() = runTest {
        host.tiles = listOf(DeskPlacement(5, DeskTileKind.AiWidget, DeskTileSize.Square, 0, recipe = recipe(DeskAiMeasure.Done)))
        val studio = start()
        api.gate = CompletableDeferred()
        studio.create("books")
        api.discards += DeskAiDiscardReply.NotDelivered
        studio.act(DeskAiAction.Discard)

        studio.act(DeskAiAction.Open(DeskAiEntry.TileMenu, tileId = 5))
        studio.act(DeskAiAction.Restyle(accent = DeskAiAccent.Pink))
        val changed = studio.state.value.draft
        holdTheNextCancel()
        studio.onDeskShown()
        advanceUntilIdle()
        studio.act(DeskAiAction.Discard)
        api.discardGate!!.complete(Unit)
        advanceUntilIdle()
        studio.act(DeskAiAction.RestoreDraft)
        assertEquals(changed, studio.state.value.draft, "Undo brings back what was put away")
        assertEquals(1, studio.state.value.discards.size, "the paid widget still waits, Undo has not replaced it")

        studio.act(DeskAiAction.Discard)
        api.discards += alreadyDone(answer("left", "basket", list = "l1"))
        studio.act(DeskAiAction.NoticeDismissed(studio.state.value.notice!!.id))
        assertEquals(DeskAiMeasure.Left, studio.state.value.draft?.widget?.recipe?.measure, "Undo is over, so its place is free")
        assertTrue(studio.state.value.discards.isEmpty())
        assertEquals(1, api.sent.size)
    }

    @Test
    fun leavingTheDesk_endsTheUndo() = runTest {
        val studio = start()
        studio.create("books")
        studio.act(DeskAiAction.Discard)
        studio.onDeskHidden()
        advanceUntilIdle()
        assertNull(store.value)
        assertNull(studio.state.value.notice)
    }

    @Test
    fun aMissingDate_isPicked_andAPastDayBecomesToday() = runTest {
        val studio = start()
        api.replies += widget(answer("countdown", "calendar", list = "l1", needsDate = true))
        studio.create("until the exam")
        assertEquals("Books", assertIs<DeskAiPhase.NeedsDate>(phase(studio)).listTitle)
        studio.act(DeskAiAction.Keep)
        assertTrue(host.kept.isEmpty(), "there is nothing to count to yet")
        studio.act(DeskAiAction.PickDate(LocalDate.parse("2026-12-01").toEpochDays()))
        assertIs<DeskAiPhase.Draft>(phase(studio))
        assertEquals(DeskAiTarget.Day(TODAY), studio.state.value.draft?.widget?.recipe?.target)
    }

    @Test
    fun aDeletedList_blocksKeep_untilAnotherIsPicked() = runTest {
        val studio = start()
        studio.create("books")
        host.lists = listOf(list(2, "Gym"))
        assertFalse(assertIs<DeskAiPhase.Draft>(phase(studio)).draft.canKeep)
        studio.act(DeskAiAction.OpenLists)
        assertEquals(listOf("Gym"), deskAiStudioUi(studio.state.value, input()).listChoices?.map { it.name })
        studio.act(DeskAiAction.PickList(2))
        val draft = assertIs<DeskAiPhase.Draft>(phase(studio)).draft
        assertEquals("Gym" to true, draft.listTitle to draft.canKeep)
        assertEquals(1, api.sent.size, "picking a list is free")
    }

    // ── A change in words ────────────────────────────────────────────────────

    @Test
    fun aFailedEdit_keepsTheOldVersion() = runTest {
        val studio = start()
        studio.create("books")
        val old = studio.state.value.draft!!.widget
        val ends = listOf(
            cannot(refunded = true) to DeskAiNoticeKind.EditCannot(DeskAiCannotReason.OutsideData),
            DeskAiReply.ModelFailed("model_failed", DeskAiReceipt()) to DeskAiNoticeKind.EditFailed(DeskAiFailure.Server),
            DeskAiReply.NoCredits(DeskAiReceipt()) to DeskAiNoticeKind.EditNoCredits,
            DeskAiReply.Unknown(offline = true) to DeskAiNoticeKind.EditFailed(DeskAiFailure.Offline),
        )
        for ((reply, notice) in ends) {
            api.replies += reply
            studio.act(DeskAiAction.Edit("make it green"))
            assertIs<DeskAiPhase.Draft>(phase(studio))
            assertEquals(old, studio.state.value.draft?.widget)
            assertEquals(notice, studio.state.value.notice?.kind)
        }
        studio.act(DeskAiAction.Edit("make it green"))
        assertEquals(api.sent[api.sent.size - 2], api.sent.last(), "the same words after offline: the same id")
        assertEquals(1, studio.state.value.draft?.edits)
    }

    @Test
    fun whileAnEditRuns_nothingElseChangesTheDraft_andCancelGoesBack() = runTest {
        val studio = start()
        studio.create("books")
        val old = studio.state.value.draft!!.widget
        api.gate = CompletableDeferred()
        studio.act(DeskAiAction.Edit("by month"))
        assertIs<DeskAiPhase.Editing>(phase(studio))
        studio.act(DeskAiAction.Keep)
        studio.act(DeskAiAction.Restyle(accent = DeskAiAccent.Pink))
        assertTrue(host.kept.isEmpty())
        api.discards += DeskAiDiscardReply.NotDelivered
        studio.act(DeskAiAction.Discard)
        assertIs<DeskAiPhase.Draft>(phase(studio))
        assertEquals(old, studio.state.value.draft?.widget)
        assertTrue(studio.state.value.discards.isEmpty(), "the fee stays either way")
    }

    @Test
    fun anEditCancelledTooLate_showsTheNewVersion() = runTest {
        val studio = start()
        studio.create("books")
        api.gate = CompletableDeferred()
        studio.act(DeskAiAction.Edit("what is left"))
        api.discards += alreadyDone(answer("left", "basket", list = "l1"))
        studio.act(DeskAiAction.Discard)
        assertEquals(DeskAiMeasure.Left, studio.state.value.draft?.widget?.recipe?.measure)
        assertIs<DeskAiPhase.Draft>(phase(studio))
    }

    @Test
    fun anEditWhileTheCancelOfTheLastOneIsOnItsWay_theReadyVersionWins() = runTest {
        val studio = start()
        studio.create("books")
        api.gate = CompletableDeferred()
        studio.act(DeskAiAction.Edit("what is left"))
        holdTheNextCancel()
        studio.act(DeskAiAction.Discard)
        studio.act(DeskAiAction.Edit("by month"))
        assertEquals(DeskAiJobKind.Edit, studio.state.value.starting)
        api.discardGate!!.complete(Unit)
        advanceUntilIdle()
        assertEquals(2, api.sent.size, "a third request would be charged and would replace the paid version")
        assertEquals(DeskAiMeasure.Left, studio.state.value.draft?.widget?.recipe?.measure)
        assertNull(studio.state.value.starting)
        assertIs<DeskAiPhase.Draft>(phase(studio))
    }

    // ── Keep ─────────────────────────────────────────────────────────────────

    @Test
    fun keepTwice_isOneTile_andUndoReturnsToTheDraft() = runTest {
        val studio = start()
        studio.create("books")
        val draft = studio.state.value.draft
        studio.onAction(DeskAiAction.Keep)
        studio.onAction(DeskAiAction.Keep)
        advanceUntilIdle()
        assertEquals(1, host.kept.size)
        assertEquals(DeskAiPhase.Closed, phase(studio))
        assertNull(store.value)
        studio.act(DeskAiAction.Keep)
        assertEquals(1, host.kept.size)
        studio.onKeepUndone()
        advanceUntilIdle()
        assertEquals(draft, studio.state.value.draft)
    }

    @Test
    fun anEditWhileTheTileIsBeingWritten_isRefusedOutLoud_andNotCharged() = runTest {
        val studio = start()
        studio.create("books")
        studio.onAction(DeskAiAction.Keep)
        studio.onAction(DeskAiAction.Edit("by month"))
        advanceUntilIdle()
        assertEquals(1, api.sent.size, "the edit would be charged for a widget that is already kept")
        assertEquals(DeskAiNoticeKind.EditFailed(DeskAiFailure.Server), studio.state.value.notice?.kind)
        assertEquals(1, host.kept.size)
        assertNull(studio.state.value.draft)
    }

    @Test
    fun keepWithANewList_atTheLimit_createsNothing_andTheDraftStays() = runTest {
        val studio = start()
        api.replies += widget(answer("done", "shelf", newList = "Books to read"))
        studio.create("books to read")
        assertEquals("Books to read", assertIs<DeskAiPhase.Draft>(phase(studio)).draft.newListName)
        host.canCreate = false
        studio.act(DeskAiAction.Keep)
        assertEquals(listOf(1, 0, 0), listOf(host.limits, host.created.size, host.kept.size))
        assertTrue(assertIs<DeskAiPhase.Draft>(phase(studio)).draft.canKeep)

        host.canCreate = true
        host.keeps = false
        studio.act(DeskAiAction.Keep)
        host.keeps = true
        studio.act(DeskAiAction.Keep)
        assertEquals(listOf("Books to read"), host.created, "a tile that was not written must not cost a second list")
        assertEquals(DeskTileBinding.Checklist(100), host.kept.single().first.binding)
    }

    @Test
    fun keepOnAFullDesk_keepsTheDraft() = runTest {
        val studio = start()
        studio.create("books")
        host.full = true
        studio.act(DeskAiAction.Keep)
        assertEquals(listOf(DeskMessage.HomeFull), host.messages)
        assertIs<DeskAiPhase.Draft>(phase(studio))
        assertTrue(host.kept.isEmpty())
    }

    @Test
    fun aKeptTile_isChangedInPlace_alsoOnAFullDesk_andAnUntouchedOneLeavesNoDraft() = runTest {
        host.tiles = listOf(DeskPlacement(5, DeskTileKind.AiWidget, DeskTileSize.Square, 0, recipe = recipe(DeskAiMeasure.Done)), DeskPlacement(6, DeskTileKind.AiWidget, DeskTileSize.Square, 1))
        host.full = true
        val studio = start()
        studio.act(DeskAiAction.Open(DeskAiEntry.TileMenu, tileId = 5))
        studio.act(DeskAiAction.Close)
        assertNull(studio.state.value.draft)

        studio.act(DeskAiAction.Open(DeskAiEntry.TileMenu, tileId = 5))
        studio.act(DeskAiAction.Restyle(accent = DeskAiAccent.Pink))
        studio.act(DeskAiAction.Keep)
        assertEquals(5L, host.kept.single().second)

        studio.act(DeskAiAction.Open(DeskAiEntry.TileMenu, tileId = 6))
        assertNull(studio.state.value.draft, "a recipe this build cannot read is not changed")
        assertEquals(listOf(DeskMessage.SaveFailed), host.messages)
    }

    @Test
    fun aDraftWhoseTileIsAlreadyOnTheDesk_isNotShownAgain() = runTest {
        val studio = start()
        studio.create("books")
        host.tiles = listOf(DeskPlacement(5, DeskTileKind.AiWidget, DeskTileSize.Square, 0, recipe = studio.state.value.draft!!.widget!!.recipe))
        kill()
        assertNull(start().state.value.draft)
    }

    // ── Another account ──────────────────────────────────────────────────────

    @Test
    fun anotherAccount_cancelsTheBuildForTheOldWallet_andIgnoresItsAnswer() = runTest {
        val studio = start()
        api.gate = CompletableDeferred()
        studio.create("books")
        api.discards += alreadyDone()
        wallet.userId.value = "u2"
        advanceUntilIdle()
        assertEquals(listOf("u1" to "r1"), api.discarded)
        assertEquals(DeskAiPhase.Closed, phase(studio))
        assertNull(store.value)
        assertNotEquals(80, wallet.balance.value, "the balance of the old wallet")
    }

    @Test
    fun anotherAccount_keepsTheWords_andAnotherOneAfterARestartToo() = runTest {
        val studio = start()
        studio.type("books")
        wallet.userId.value = "u2"
        advanceUntilIdle()
        assertEquals("books", assertIs<DeskAiPhase.Input>(phase(studio)).text)

        studio.act(DeskAiAction.Create)
        assertNotNull(studio.state.value.draft)
        kill()
        wallet.userId.value = "u3"
        assertNull(start().state.value.draft)
        assertTrue(api.discarded.isEmpty(), "a ready draft is dropped without a call")
    }

    // ── Harness ──────────────────────────────────────────────────────────────

    private var process: CoroutineScope? = null

    private fun TestScope.start(): DeskAiStudioController {
        val scope = CoroutineScope(StandardTestDispatcher(testScheduler) + Job())
        process = scope
        val studio = DeskAiStudioController(
            scope, DeskAiDeps(api, store, wallet, language = { "en" }, available = true), host, analytics, logger, clock = { NOW }, newId = { "r${++ids}" },
        )
        studio.onDeskShown()
        testScheduler.advanceUntilIdle()
        test = this
        return studio
    }

    private fun kill() = process!!.cancel()

    private lateinit var test: TestScope

    private fun DeskAiStudioController.act(action: DeskAiAction) {
        onAction(action)
        test.advanceUntilIdle()
    }

    private fun DeskAiStudioController.type(text: String) {
        act(DeskAiAction.Open(DeskAiEntry.Desk))
        act(DeskAiAction.PromptChanged(text))
    }

    private fun DeskAiStudioController.create(text: String) {
        type(text)
        act(DeskAiAction.Create)
    }

    private fun phase(studio: DeskAiStudioController) = deskAiStudioUi(studio.state.value, input()).phase

    private fun input() = DeskViewInput(
        placements = host.tiles, briefEnabled = false, pullSettled = true, density = DeskDensity.entries.first(), lists = host.lists,
        completed = emptyList(), boundFills = emptyMap(), templates = emptyMap(), nowMillis = NOW, timeZone = TimeZone.UTC,
        firstTickDone = true, inboxTitle = "Inbox",
    )

    private fun events(name: String) = analytics.events.filter { it.first == name }.map { it.second }

    internal class FakeApi : DeskAiWidgetApi {
        val sent = mutableListOf<DeskAiJob>()
        val discarded = mutableListOf<Pair<String, String>>()
        val log = mutableListOf<String>()
        val replies = mutableListOf<DeskAiReply>()
        val discards = mutableListOf<DeskAiDiscardReply>()
        var gate: CompletableDeferred<Unit>? = null
        var discardGate: CompletableDeferred<Unit>? = null
        var onSend: (DeskAiJob) -> Unit = {}

        override suspend fun send(job: DeskAiJob): DeskAiReply {
            sent += job
            log += "send ${job.requestId}"
            onSend(job)
            gate?.await()
            return replies.removeFirstOrNull() ?: widget(answer("done", "jar", list = "l1"))
        }

        override suspend fun discard(userId: String, requestId: String): DeskAiDiscardReply {
            discarded += userId to requestId
            log += "discard $requestId"
            discardGate?.await()
            return discards.removeFirstOrNull() ?: DeskAiDiscardReply.Done(refunded = true, receipt = DeskAiReceipt())
        }
    }

    internal class FakeStore : DeskAiDraftStore {
        var value: String? = null
        var failWrites = false
        override suspend fun read() = value
        override suspend fun write(value: String?) {
            if (failWrites) error("disk full")
            this.value = value
        }
    }

    internal class FakeWallet : DeskAiWallet {
        override val userId = MutableStateFlow("u1")
        override val balance = MutableStateFlow<Int?>(100)
        override val prices = MutableStateFlow(DeskAiPrices(build = 7, edit = 2))
        var registersAs: String? = null
        var afterRegister: () -> Unit = {}
        override suspend fun currentUserId() = userId.value
        override suspend fun register(): String? = registersAs?.also {
            userId.value = it
            afterRegister()
        }
        override suspend fun setBalance(credits: Int) { balance.value = credits }
        override suspend fun refreshPrices() = Unit
    }

    private class FakeHost : DeskAiStudioHost {
        var lists: List<DeskListData> = listOf(list(1, "Books", open("Dune")))
        var tiles: List<DeskPlacement> = emptyList()
        var full = false
        var canCreate = true
        var keeps = true
        var limits = 0
        var paywalls = 0
        val created = mutableListOf<String>()
        val kept = mutableListOf<Pair<DeskAiDraftWidget, Long?>>()
        val messages = mutableListOf<DeskMessage>()
        override suspend fun requestData() = DeskAiRequestData(lists, "Inbox", NOW, TimeZone.UTC)
        override suspend fun placements() = tiles
        override fun placement(tileId: Long) = tiles.firstOrNull { it.id == tileId }
        override fun isHomeFull() = full
        override suspend fun canCreateList() = canCreate
        override suspend fun createList(name: String): Long {
            created += name
            return 100L.also { lists = lists + list(it, name) }
        }
        override suspend fun keep(widget: DeskAiDraftWidget, tileId: Long?): Boolean {
            if (keeps) kept += widget to tileId
            return keeps
        }
        override fun show(message: DeskMessage) { messages += message }
        override fun openListLimit() { limits++ }
        override fun openPaywall() { paywalls++ }
    }
}

private fun widget(answer: JsonObject) = DeskAiReply.Answered(answer, DeskAiReceipt())

private fun cannot(refunded: Boolean) = DeskAiReply.Answered(
    JsonObject(
        mapOf(
            "outcome" to JsonPrimitive("cannot"),
            "reason" to JsonPrimitive("outside_data"),
        ),
    ),
    DeskAiReceipt(refunded = refunded),
)

private fun alreadyDone(answer: JsonObject = answer("done", "jar", list = "l1")) =
    DeskAiDiscardReply.AlreadyDone(answer, DeskAiReceipt(refunded = false, balance = 80))
