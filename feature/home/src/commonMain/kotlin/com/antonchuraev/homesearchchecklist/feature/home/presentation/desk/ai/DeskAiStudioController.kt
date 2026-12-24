package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai

import androidx.lifecycle.SavedStateHandle
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskMessage
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPlacement
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileBinding
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.epochDayOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.JsonObject
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * Making and changing an AI widget (FEATURE_SPEC §2). One draft at a time; one tap on Create is one `request_id`,
 * saved with its exact body before it is sent. The server owns the credits: what is said about them comes from its
 * answers.
 *
 * Runs on the thread of [scope] only (the main one): between a tap and the next suspension nothing else runs, which
 * is what makes `isBusy` a latch against a second tap.
 */
internal class DeskAiStudioController(
    private val scope: CoroutineScope,
    private val deps: DeskAiDeps,
    private val host: DeskAiStudioHost,
    analytics: AnalyticsTracker,
    private val logger: AppLogger,
    private val clock: () -> Long,
    private val savedState: SavedStateHandle? = null,
    private val newId: () -> String = ::randomUuid,
) {
    private val events = DeskAiEvents(analytics)

    private val _state = MutableStateFlow(
        DeskAiStudioState(typing = savedState?.get<String>(KEY_TEXT)?.let { DeskAiTyping(it) }),
    )
    val state: StateFlow<DeskAiStudioState> = _state.asStateFlow()

    private val loaded = CompletableDeferred<Unit>()
    private var started = false

    /** The request whose answer is awaited; "Cancel" stops the waiting. */
    private var requestJob: Job? = null

    /** A cancel on its way to the server. A new request waits for it. */
    private var cancelJob: Job? = null
    private val storeMutex = Mutex()
    private val queueMutex = Mutex()

    private var wallet: String = ""
    private var registering = false
    private var noticeCounter = 0L
    private var startCounter = 0L

    /** The draft behind the last Keep, for its Undo. */
    private var kept: DeskAiDraft? = null

    /** The desk is in front of the user. The first call reads the saved draft; every call sends what waits. */
    fun onDeskShown() {
        if (!started) {
            started = true
            watchWallet()
            scope.launch { restore() }
        } else {
            launchLogged("queued cancels") {
                loaded.await()
                sendQueuedDiscards()
            }
        }
    }

    /** The snackbar goes with the desk, and with it the last chance to undo a discard. */
    fun onDeskHidden() {
        forgetDropped()
        _state.update { it.copy(notice = null, picking = false) }
    }

    fun onAction(action: DeskAiAction) {
        if (!loaded.isCompleted) {
            scope.launch {
                loaded.await()
                handle(action)
            }
        } else {
            handle(action)
        }
    }

    /** Undo of the last Keep took the tile back. */
    fun onKeepUndone() {
        val draft = kept ?: return
        kept = null
        if (_state.value.draft != null) {
            logger.warning(TAG, "keep undone while another draft is open: the widget is not brought back")
            return
        }
        forgetDropped()
        _state.update { it.copy(draft = draft, open = true) }
        saveLater()
    }

    private fun handle(action: DeskAiAction) {
        when (action) {
            is DeskAiAction.Open -> open(action)
            DeskAiAction.Close -> close()
            is DeskAiAction.PromptChanged -> type(action.text)
            is DeskAiAction.PickExample -> type(action.text)
            DeskAiAction.Create -> create()
            is DeskAiAction.Edit -> edit(action.text)
            DeskAiAction.OpenLists -> _state.update { it.copy(picking = true) }
            DeskAiAction.CloseLists -> _state.update { it.copy(picking = false) }
            is DeskAiAction.PickList -> pickList(action.checklistId)
            is DeskAiAction.PickDate -> pickDate(action.epochDay)
            is DeskAiAction.Restyle -> restyle(action)
            DeskAiAction.Keep -> keep()
            DeskAiAction.Discard -> discard()
            DeskAiAction.Retry -> retry()
            DeskAiAction.EditRequest -> editRequest()
            DeskAiAction.Upgrade -> host.openPaywall()
            DeskAiAction.RestoreDraft -> restoreDropped()
            is DeskAiAction.NoticeDismissed -> dismissNotice(action.id)
        }
    }

    // ─── Opening, closing, the words ─────────────────────────────────────────

    private fun open(action: DeskAiAction.Open) {
        forgetDropped()
        val before = _state.value
        val resumed = before.draft != null || before.starting != null || !before.typing?.text.isNullOrBlank()
        val tile = action.tileId?.takeIf { before.draft == null && before.starting == null }?.let { id ->
            val placement = host.placement(id)
            val widget = placement?.toDraftWidget()
            if (widget == null) {
                logger.warning(TAG, "change of tile $id refused: gone=${placement == null}")
                host.show(DeskMessage.SaveFailed)
                return
            }
            DeskAiDraft(prompt = "", userId = wallet, widget = widget, editingTileId = id)
        }
        _state.update { state ->
            when {
                tile != null -> state.copy(draft = tile, open = true)
                state.draft != null || state.starting != null -> state.copy(open = true)
                else -> state.copy(typing = state.typing ?: DeskAiTyping(), open = true)
            }
        }
        if (tile != null) saveLater()
        events.opened(action.entry, resumed)
        scope.launch { deps.wallet.refreshPrices() }
    }

    private fun close() {
        val draft = _state.value.draft?.takeIf { _state.value.starting == null && it.job == null }
        // A failure is over once it was seen; one that still has an id keeps it, because its build may be paid for.
        if (draft != null && (draft.widget == null || isUntouchedTile(draft))) {
            _state.update { it.copy(draft = null, open = false, picking = false) }
            saveLater()
        } else {
            _state.update { it.copy(open = false, picking = false) }
        }
    }

    private fun type(text: String) {
        val cut = text.takeCodePoints(DESK_AI_PROMPT_MAX)
        setTyping(DeskAiTyping(cut, DeskAiInputProblem.TooLong.takeIf { cut != text }, noCredits = _state.value.typing?.noCredits == true))
    }

    private fun setTyping(typing: DeskAiTyping?) {
        savedState?.set(KEY_TEXT, typing?.text)
        _state.update { it.copy(typing = typing) }
    }

    /** From Cannot or Failed back to the words. An unanswered request is cancelled first. */
    private fun editRequest() {
        val draft = _state.value.draft
        if (draft == null || draft.widget != null || draft.isWaiting) {
            logger.warning(TAG, "edit request ignored: no failed request on screen")
            return
        }
        setTyping(DeskAiTyping(draft.prompt))
        _state.update { it.copy(open = true) }
        if (draft.job != null) {
            cancelBuild(draft.job, draft.keys, draft.prompt, reported = draft.reported, quiet = true)
        } else {
            _state.update { it.copy(draft = null) }
            saveLater()
        }
    }

    // ─── Requests ────────────────────────────────────────────────────────────

    private fun create() {
        val state = _state.value
        if (state.isBusy || state.draft != null) return // the first tap is already on screen as Building
        val typing = state.typing ?: DeskAiTyping()
        val prompt = deskAiPrompt(typing.text)
        when {
            prompt.isEmpty() -> setTyping(typing.copy(problem = DeskAiInputProblem.Empty))
            host.isHomeFull() -> host.show(DeskMessage.HomeFull)
            else -> startRequest(prompt, base = null)
        }
    }

    private fun retry() {
        val state = _state.value
        val draft = state.draft
        if (state.isBusy) return // the first tap is already on screen
        if (draft == null || draft.problem == null) {
            logger.warning(TAG, "retry ignored: nothing failed")
            return
        }
        when {
            // The server may have finished it: the same id brings the stored answer and charges nothing twice.
            draft.job != null -> resend(draft)
            host.isHomeFull() -> host.show(DeskMessage.HomeFull)
            else -> startRequest(draft.prompt, base = null)
        }
    }

    private fun edit(text: String) {
        val state = _state.value
        val draft = state.draft
        if (state.isBusy) return // the first tap is already on screen as Editing
        if (draft?.widget == null) {
            logger.warning(TAG, "edit ignored: no widget on screen")
            return
        }
        if (state.keeping) {
            // The tile is being written as it is now, so a paid change would have nowhere to go.
            logger.warning(TAG, "edit refused: the draft is being kept")
            notify(DeskAiNoticeKind.EditFailed(DeskAiFailure.Server))
            return
        }
        val prompt = deskAiPrompt(text)
        when {
            prompt.isEmpty() -> notify(DeskAiNoticeKind.EditEmpty)
            draft.job != null && draft.job.prompt() == prompt -> resend(draft)
            else -> startRequest(prompt, base = draft)
        }
    }

    private fun resend(draft: DeskAiDraft) {
        _state.update { it.copy(draft = draft.copy(problem = null), isSlow = false) }
        requestJob = launchLogged("resend") {
            // An id that was cancelled meanwhile would answer 410, so the queue goes first here too.
            cancelJob?.join()
            exchange(resumed = true)
        }
    }

    /** @param base the draft being changed; null = a new widget. */
    private fun startRequest(prompt: String, base: DeskAiDraft?) {
        forgetDropped()
        val start = ++startCounter
        val before = _state.value.draft
        val kind = if (base == null) DeskAiJobKind.Build else DeskAiJobKind.Edit
        _state.update { it.copy(starting = kind, isSlow = false, picking = false) }
        requestJob = scope.launch {
            try {
                cancelJob?.join()
                val delivered = sendQueuedDiscards()
                // A cancel came too late: what it brought back is paid for and takes the place. Compared with the draft of
                // the tap, because any sender may have brought it: the cancel itself, the queue of the desk or the one above.
                val current = _state.value.draft
                if (current != null && current !== before) {
                    if (base == null) setTyping(DeskAiTyping(prompt))
                    save()
                    _state.update { it.copy(starting = null, open = true) }
                    return@launch
                }
                if (!delivered) return@launch notSent(prompt, base, DeskAiFailure.Offline)
                val userId = walletId() ?: return@launch notSent(prompt, base, DeskAiFailure.Offline)
                val data = host.requestData()
                val request = deskAiRequest(newId(), userId, prompt, language(), data, base?.widget)
                val next = (base ?: DeskAiDraft(prompt, userId)).copy(
                    prompt = prompt, userId = userId, job = request.job, keys = request.keys, jobStartedAt = clock(),
                    problem = null, reported = false,
                )
                if (!saveBeforeSend(next)) {
                    host.show(DeskMessage.SaveFailed)
                    return@launch
                }
                _state.update { it.copy(draft = next, starting = null, typing = if (base == null) null else it.typing) }
                if (base == null) savedState?.set(KEY_TEXT, null)
                events.requested(kind, prompt, data.lists.size)
                exchange(resumed = false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.error(TAG, "${kind.wire} request not made: ${e::class.simpleName}", e)
                notSent(prompt, base, DeskAiFailure.Server)
            } finally {
                // Not when a cancelled start ends after the next one has begun.
                if (start == startCounter) _state.update { it.copy(starting = null) }
            }
        }
    }

    /** Nothing left the device, so there is no id to keep and nothing to say about credits. */
    private fun notSent(prompt: String, base: DeskAiDraft?, cause: DeskAiFailure) {
        when {
            base != null -> notify(DeskAiNoticeKind.EditFailed(cause))
            // A retry of a failed build: the failure stays on screen, with the new reason.
            _state.value.draft != null ->
                _state.update { it.copy(draft = it.draft?.copy(problem = DeskAiDraftProblem.Failed(cause, null))) }
            cause == DeskAiFailure.Offline -> setTyping(DeskAiTyping(prompt, DeskAiInputProblem.Offline))
            else -> _state.update {
                it.copy(typing = null, draft = DeskAiDraft(prompt, wallet, problem = DeskAiDraftProblem.Failed(cause, null)))
            }
        }
        _state.update { it.copy(starting = null) }
    }

    /** Asks until the request of the current draft has an end. */
    private suspend fun exchange(resumed: Boolean) {
        val requestId = _state.value.draft?.job?.requestId ?: return
        val slow = scope.launch {
            delay(SLOW_AFTER_MILLIS)
            _state.update { it.copy(isSlow = true) }
        }
        try {
            var registered = false
            var waited = 0L
            while (true) {
                val job = _state.value.draft?.job?.takeIf { it.requestId == requestId } ?: return
                val reply = deps.api.send(job)
                val draft = _state.value.draft?.takeIf { it.job?.requestId == requestId } ?: return
                val pause = (reply as? DeskAiReply.InProgress)?.retryAfterMillis ?: (reply as? DeskAiReply.Busy)?.retryAfterMillis
                when {
                    pause != null && waited < MAX_WAIT_MILLIS -> {
                        waited += pause
                        delay(pause)
                    }
                    pause != null -> return finish(draft, DeskAiReply.Unknown(offline = false), resumed)
                    reply is DeskAiReply.NoUser && !registered -> {
                        registered = true
                        val userId = registerWallet() ?: return finish(draft, DeskAiReply.Unknown(offline = true), resumed)
                        val again = draft.copy(userId = userId, job = job.forWallet(userId))
                        if (!saveBeforeSend(again)) return finish(draft, DeskAiReply.Unknown(offline = false), resumed)
                        _state.update { it.copy(draft = again) }
                    }
                    else -> return finish(draft, reply, resumed)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // The storage under the desk may throw. The id stays, so Retry brings the same answer.
            logger.error(TAG, "answer not applied: ${e::class.simpleName}", e)
            _state.value.draft?.takeIf { it.job?.requestId == requestId }?.let { finish(it, DeskAiReply.Unknown(offline = false), resumed) }
        } finally {
            slow.cancel()
            _state.update { it.copy(isSlow = false) }
        }
    }

    private suspend fun finish(draft: DeskAiDraft, reply: DeskAiReply, resumed: Boolean) {
        val job = draft.job ?: return
        val before = draft.widget
        val done = draft.copy(job = null, keys = null, problem = null, reported = false)
        val receipt = reply.receipt()
        receipt?.balance?.let { deps.wallet.setBalance(it) }
        val returned = if (receipt?.refunded == true) price(job.kind) else null
        val end: ResultEnd
        var next: DeskAiDraft? = done
        var notice: DeskAiNoticeKind? = null

        fun failed(cause: DeskAiFailure, keepJob: Boolean) {
            val problem = DeskAiDraftProblem.Failed(cause, returned)
            next = when {
                keepJob -> draft.copy(problem = problem, reported = true)
                before == null -> done.copy(problem = problem)
                else -> done
            }
            if (before != null) notice = DeskAiNoticeKind.EditFailed(cause)
        }

        when (reply) {
            is DeskAiReply.Answered -> when (val outcome = readAnswer(reply.answer, draft.keys, before)) {
                is DeskAiOutcome.Widget -> {
                    next = done.withWidget(outcome.widget)
                    end = ResultEnd(if (outcome.widget.needsDate) "needs_date" else "widget", widget = outcome.widget)
                }
                is DeskAiOutcome.Cannot -> {
                    if (before == null) {
                        next = done.copy(problem = DeskAiDraftProblem.Cannot(outcome.reason, returned))
                    } else {
                        notice = DeskAiNoticeKind.EditCannot(outcome.reason)
                    }
                    end = ResultEnd("cannot", outcome.reason.wire)
                }
                is DeskAiOutcome.Invalid -> {
                    logger.error(TAG, "${job.kind.wire}: the answer breaks the contract: ${outcome.problem}")
                    failed(DeskAiFailure.Server, keepJob = false)
                    end = ResultEnd("error", "invalid_answer")
                }
            }
            is DeskAiReply.NoCredits -> {
                if (before == null) {
                    next = null
                    setTyping(DeskAiTyping(draft.prompt, noCredits = true))
                } else {
                    notice = DeskAiNoticeKind.EditNoCredits
                }
                end = ResultEnd("no_credits")
            }
            is DeskAiReply.ModelFailed -> {
                failed(DeskAiFailure.Server, keepJob = false)
                end = ResultEnd("error", reply.code)
            }
            DeskAiReply.Disabled -> {
                failed(DeskAiFailure.Disabled, keepJob = false)
                end = ResultEnd("error", "disabled")
            }
            DeskAiReply.NoUser, DeskAiReply.Discarded, is DeskAiReply.Refused -> {
                failed(DeskAiFailure.Server, keepJob = false)
                end = ResultEnd(
                    "error",
                    when (reply) {
                        DeskAiReply.NoUser -> "no_user"
                        is DeskAiReply.Refused -> reply.code
                        else -> "discarded"
                    },
                )
            }
            is DeskAiReply.Unknown, is DeskAiReply.InProgress, is DeskAiReply.Busy -> {
                val offline = (reply as? DeskAiReply.Unknown)?.offline == true
                failed(if (offline) DeskAiFailure.Offline else DeskAiFailure.Server, keepJob = true)
                end = if (offline) ResultEnd("offline") else ResultEnd("error", "unknown")
            }
        }
        if (!draft.reported) events.result(job.kind, end, receipt, latencyMillis = clock() - draft.jobStartedAt, resumed = resumed)
        _state.update { it.copy(draft = next) }
        notice?.let { notify(it) }
        save()
    }

    private suspend fun readAnswer(answer: JsonObject, keys: DeskAiAnswerKeys?, current: DeskAiDraftWidget?): DeskAiOutcome {
        val outcome = readDeskAiAnswer(answer, keys ?: return DeskAiOutcome.Invalid("keys"), current) { "w_" + newId().take(RECIPE_ID_CHARS) }
        if (outcome !is DeskAiOutcome.Widget || current != null) return outcome
        val recipe = outcome.widget.recipe
        return outcome.copy(widget = outcome.widget.copy(recipe = recipe.copy(accent = recipe.accent.apartFrom(host.placements()))))
    }

    /** An edit without its date keeps the version before it, to go back to. */
    private fun DeskAiDraft.withWidget(next: DeskAiDraftWidget): DeskAiDraft =
        copy(widget = next, previous = widget.takeIf { next.needsDate }, edits = if (widget == null) edits else edits + 1)

    // ─── Cancelling a request ────────────────────────────────────────────────

    /** The build leaves the screen at once; its id and keys stay until the server has answered. */
    private fun cancelBuild(job: DeskAiJob, keys: DeskAiAnswerKeys?, prompt: String, reported: Boolean, quiet: Boolean = false) {
        val entry = DeskAiQueuedDiscard(job.userId, job.requestId, keys)
        val startedAt = _state.value.draft?.jobStartedAt ?: clock()
        requestJob?.cancel()
        _state.update { it.copy(draft = null, starting = null, discards = it.discards + entry) }
        cancelJob = launchLogged("cancel") {
            queueMutex.withLock {
                save()
                val reply = deps.api.discard(entry.userId, entry.requestId)
                val receipt = reply.receipt()
                receipt?.balance?.takeIf { entry.userId == wallet }?.let { deps.wallet.setBalance(it) }
                val refunded = (reply as? DeskAiDiscardReply.Done)?.refunded == true
                if (reply is DeskAiDiscardReply.AlreadyDone) {
                    adopt(entry, reply, prompt, open = !quiet, startedAt = startedAt, report = !reported)
                    save()
                    return@withLock
                }
                if (reply !is DeskAiDiscardReply.NotDelivered) _state.update { it.copy(discards = it.discards - entry) }
                if (!reported) events.result(DeskAiJobKind.Build, ResultEnd("cancelled"), receipt, clock() - startedAt, resumed = false)
                events.discarded(
                    phase = "building", edits = 0,
                    refunded = if (reply is DeskAiDiscardReply.NotDelivered) "pending" else refunded.toString(),
                )
                if (!quiet) notify(DeskAiNoticeKind.Cancelled(if (refunded) price(DeskAiJobKind.Build) else null))
                save()
            }
        }
    }

    /** What had been finished before the cancel arrived becomes the draft, unless it is for another wallet. */
    private suspend fun adopt(
        entry: DeskAiQueuedDiscard,
        reply: DeskAiDiscardReply.AlreadyDone,
        prompt: String,
        open: Boolean,
        startedAt: Long,
        report: Boolean,
    ) {
        val current = _state.value
        // A kept tile is being changed, or Undo can still bring a draft back: the place is taken, and the ready widget
        // waits in the queue until that draft is over.
        if (current.draft != null || current.dropped != null) return
        _state.update { it.copy(discards = it.discards - entry) }
        if (entry.keys == null || (wallet.isNotBlank() && entry.userId != wallet)) return
        val outcome = readAnswer(reply.answer, entry.keys, current = null)
        val base = DeskAiDraft(prompt, entry.userId)
        val end = when (outcome) {
            is DeskAiOutcome.Widget -> {
                _state.update { it.copy(draft = base.copy(widget = outcome.widget), open = open || it.open) }
                ResultEnd(if (outcome.widget.needsDate) "needs_date" else "widget", widget = outcome.widget)
            }
            is DeskAiOutcome.Cannot -> {
                val returned = if (reply.receipt.refunded == true) price(DeskAiJobKind.Build) else null
                _state.update {
                    it.copy(draft = base.copy(problem = DeskAiDraftProblem.Cannot(outcome.reason, returned)), open = open || it.open)
                }
                ResultEnd("cannot", outcome.reason.wire)
            }
            is DeskAiOutcome.Invalid -> {
                logger.error(TAG, "the answer of a cancelled build breaks the contract: ${outcome.problem}")
                _state.update {
                    it.copy(draft = base.copy(problem = DeskAiDraftProblem.Failed(DeskAiFailure.Server, null)), open = open || it.open)
                }
                ResultEnd("error", "invalid_answer")
            }
        }
        if (report) events.result(DeskAiJobKind.Build, end, reply.receipt, clock() - startedAt, resumed = false)
    }

    /**
     * Cancels go before any new request, so a draft they bring back never meets a second one. Stops at the first such draft.
     *
     * @return false = a cancel did not reach the server and stays queued.
     */
    private suspend fun sendQueuedDiscards(): Boolean = queueMutex.withLock {
        if (_state.value.discards.isEmpty()) return@withLock true
        for (entry in _state.value.discards) {
            when (val reply = deps.api.discard(entry.userId, entry.requestId)) {
                DeskAiDiscardReply.NotDelivered -> return@withLock false
                is DeskAiDiscardReply.AlreadyDone -> {
                    reply.receipt.balance?.takeIf { entry.userId == wallet }?.let { deps.wallet.setBalance(it) }
                    val hadDraft = _state.value.draft != null
                    adopt(entry, reply, prompt = "", open = false, startedAt = 0L, report = false)
                    if (!hadDraft && _state.value.draft != null) {
                        save()
                        return@withLock true
                    }
                }
                is DeskAiDiscardReply.Done -> {
                    reply.receipt.balance?.takeIf { entry.userId == wallet }?.let { deps.wallet.setBalance(it) }
                    _state.update { it.copy(discards = it.discards - entry) }
                }
                DeskAiDiscardReply.Refused -> _state.update { it.copy(discards = it.discards - entry) }
            }
        }
        save()
        true
    }

    /** Back to the version before the edit. The fee is not returned; a new version that is ready anyway is shown. */
    private fun cancelEdit(draft: DeskAiDraft) {
        val job = draft.job ?: return
        val old = draft.copy(job = null, keys = null, problem = null, reported = false)
        requestJob?.cancel()
        _state.update { it.copy(draft = old, starting = null) }
        cancelJob = launchLogged("cancel of an edit") {
            save()
            // Not queued when it fails: the fee stays either way, so there is nothing to bring back later.
            val reply = deps.api.discard(job.userId, job.requestId)
            val receipt = reply.receipt()
            receipt?.balance?.let { deps.wallet.setBalance(it) }
            val outcome = (reply as? DeskAiDiscardReply.AlreadyDone)?.let { readAnswer(it.answer, draft.keys, draft.widget) }
            if (outcome is DeskAiOutcome.Widget && _state.value.draft === old) {
                if (!draft.reported) {
                    val end = ResultEnd(if (outcome.widget.needsDate) "needs_date" else "widget", widget = outcome.widget)
                    events.result(job.kind, end, receipt, clock() - draft.jobStartedAt, resumed = false)
                }
                _state.update { it.copy(draft = old.withWidget(outcome.widget)) }
                save()
            } else if (!draft.reported) {
                events.result(job.kind, ResultEnd("cancelled"), receipt, clock() - draft.jobStartedAt, resumed = false)
                events.discarded(phase = "editing", edits = draft.edits, refunded = "false")
            }
        }
    }

    // ─── The draft ───────────────────────────────────────────────────────────

    private fun discard() {
        val state = _state.value
        val draft = state.draft
        val widget = draft?.widget
        when {
            state.keeping -> logger.warning(TAG, "discard ignored: the draft is being kept")
            state.starting != null -> {
                // Nothing has been sent yet.
                requestJob?.cancel()
                _state.update { it.copy(starting = null, open = widget != null) }
                // The job may have reached the store already; what is on screen has none.
                saveLater()
                if (widget == null) notify(DeskAiNoticeKind.Cancelled(null))
            }
            draft == null -> {
                setTyping(null)
                _state.update { it.copy(open = false, picking = false) }
            }
            widget != null && draft.isWaiting -> cancelEdit(draft)
            widget != null && widget.needsDate && draft.previous != null -> change { it.copy(widget = draft.previous, previous = null) }
            widget != null && isUntouchedTile(draft) -> close()
            widget != null -> {
                _state.update { it.copy(draft = null, dropped = draft, open = false, picking = false) }
                notify(DeskAiNoticeKind.Dropped)
            }
            draft.job != null -> {
                _state.update { it.copy(open = false) }
                cancelBuild(draft.job, draft.keys, draft.prompt, draft.reported)
            }
            else -> {
                _state.update { it.copy(draft = null, open = false) }
                saveLater()
            }
        }
    }

    private fun restoreDropped() {
        val draft = _state.value.dropped
        if (draft == null) {
            logger.warning(TAG, "undo of a discard came after its snackbar")
            host.show(DeskMessage.SaveFailed)
            return
        }
        _state.update { it.copy(draft = draft, dropped = null, notice = null, open = true) }
    }

    /** The end of a discarded draft: from here on Undo is over. */
    private fun forgetDropped() {
        val draft = _state.value.dropped ?: return
        _state.update { state -> state.copy(dropped = null, notice = state.notice?.takeIf { it.kind != DeskAiNoticeKind.Dropped }) }
        events.discarded(phase = if (draft.widget?.needsDate == true) "needs_date" else "draft", edits = draft.edits, refunded = "false")
        saveLater()
    }

    private fun pickList(checklistId: Long) {
        launchLogged("pick of a list") {
            val exists = host.requestData().lists.any { it.checklist.id == checklistId }
            val draft = _state.value.draft
            if (!exists || draft?.widget == null || draft.isWaiting) {
                logger.warning(TAG, "pick of list $checklistId ignored: exists=$exists")
                _state.update { it.copy(picking = false) }
                host.show(DeskMessage.SaveFailed)
                return@launchLogged
            }
            _state.update { it.copy(picking = false) }
            changeWidget {
                it.copy(recipe = it.recipe.copy(source = DeskAiSource.List), binding = DeskTileBinding.Checklist(checklistId), newListName = null)
            }
        }
    }

    private fun pickDate(epochDay: Long) {
        launchLogged("pick of a date") {
            val data = host.requestData()
            // The day can pass while the picker is open.
            val day = maxOf(epochDay, epochDayOf(data.nowMillis, data.timeZone))
            changeWidget {
                it.copy(recipe = it.recipe.copy(target = DeskAiTarget.Day(LocalDate.fromEpochDays(day).toString())), needsDate = false)
            }
        }
    }

    private fun restyle(action: DeskAiAction.Restyle) {
        val measure = _state.value.draft?.widget?.recipe?.measure
        val tileObject = action.tileObject?.takeIf { (it == DeskAiObject.Calendar) == (measure == DeskAiMeasure.Countdown) }
        if (tileObject != action.tileObject) logger.warning(TAG, "object ${action.tileObject} does not fit $measure")
        changeWidget(restyled = true) { widget ->
            widget.copy(
                size = action.size?.takeIf { it in DeskTileKind.AiWidget.sizes } ?: widget.size,
                recipe = widget.recipe.copy(accent = action.accent ?: widget.recipe.accent, tileObject = tileObject ?: widget.recipe.tileObject),
            )
        }
    }

    private fun changeWidget(restyled: Boolean = false, transform: (DeskAiDraftWidget) -> DeskAiDraftWidget) = change { draft ->
        val next = draft.widget?.let(transform)
        draft.copy(widget = next, previous = draft.previous.takeIf { next?.needsDate == true }, restyled = draft.restyled || restyled)
    }

    /** A free, local change. Not while an answer is awaited: it would replace the change. */
    private fun change(transform: (DeskAiDraft) -> DeskAiDraft) {
        val draft = _state.value.draft
        if (draft?.widget == null || _state.value.isBusy || _state.value.keeping) {
            logger.warning(TAG, "change of the draft ignored: busy=${_state.value.isBusy}")
            return
        }
        _state.update { it.copy(draft = transform(draft)) }
        saveLater()
    }

    private fun keep() {
        val state = _state.value
        val draft = state.draft
        val widget = draft?.widget
        if (state.keeping || state.isBusy) return // the first tap is still being written
        if (widget == null || widget.needsDate) {
            logger.warning(TAG, "keep ignored: nothing ready to keep")
            return
        }
        val tileId = draft.editingTileId?.takeIf { host.placement(it) != null }
        if (tileId == null && host.isHomeFull()) {
            host.show(DeskMessage.HomeFull)
            return
        }
        _state.update { it.copy(keeping = true, picking = false) }
        scope.launch {
            try {
                var ready: DeskAiDraftWidget = widget
                val listName = widget.newListName
                if (listName != null) {
                    if (!host.canCreateList()) {
                        host.openListLimit()
                        return@launch
                    }
                    val listId = host.createList(listName)
                    ready = widget.copy(binding = DeskTileBinding.Checklist(listId), newListName = null)
                    // Before the tile is written: if that fails, the next Keep must not make a second list.
                    _state.update { it.copy(draft = draft.copy(widget = ready)) }
                    save()
                }
                if (!host.keep(ready, tileId)) return@launch
                kept = draft.copy(widget = ready)
                // The waiting repeat of an edit goes with the draft: its fee stays, its answer is not needed.
                _state.update { it.copy(draft = null, open = false) }
                events.kept(ready, draft, listCreated = listName != null, replaced = tileId != null)
                save()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.error(TAG, "keep failed: ${e::class.simpleName}", e)
                host.show(DeskMessage.SaveFailed)
            } finally {
                _state.update { it.copy(keeping = false) }
            }
        }
    }

    /** "Change" was opened over a kept tile and nothing was changed: there is no draft worth keeping. */
    private fun isUntouchedTile(draft: DeskAiDraft): Boolean {
        val tileId = draft.editingTileId ?: return false
        return draft.job == null && draft.widget == host.placement(tileId)?.toDraftWidget()
    }

    private fun DeskPlacement.toDraftWidget(): DeskAiDraftWidget? {
        if (kind != DeskTileKind.AiWidget || binding is DeskTileBinding.PendingChecklist) return null
        return recipe?.let { DeskAiDraftWidget(it, binding, size) }
    }

    // ─── Notices ─────────────────────────────────────────────────────────────

    private fun notify(kind: DeskAiNoticeKind) {
        // One snackbar at a time: a new one takes the Undo of a discard with it.
        if (kind != DeskAiNoticeKind.Dropped) forgetDropped()
        _state.update { it.copy(notice = DeskAiNotice(++noticeCounter, kind)) }
    }

    private fun dismissNotice(id: Long) {
        val notice = _state.value.notice?.takeIf { it.id == id } ?: return
        _state.update { it.copy(notice = null) }
        if (notice.kind != DeskAiNoticeKind.Dropped) return
        forgetDropped()
        // A widget that came back meanwhile was waiting for this place.
        if (_state.value.discards.isNotEmpty()) launchLogged("queued cancels") { sendQueuedDiscards() }
    }

    // ─── Wallet ──────────────────────────────────────────────────────────────

    private fun watchWallet() {
        scope.launch {
            loaded.await()
            deps.wallet.userId.catch { e -> logger.error(TAG, "wallet id unavailable: ${e.message}", e) }
                .collect { if (!registering) onWallet(it) }
        }
        scope.launch {
            deps.wallet.balance.catch { e -> logger.error(TAG, "balance unavailable: ${e.message}", e) }.collect { balance ->
                _state.update { it.copy(balance = balance) }
                // Bought or refilled: the banner has nothing to say any more.
                val typing = _state.value.typing
                val cost = _state.value.prices.build
                if (typing?.noCredits == true && balance != null && cost != null && balance >= cost) setTyping(typing.copy(noCredits = false))
            }
        }
        scope.launch {
            deps.wallet.prices.catch { e -> logger.error(TAG, "prices unavailable: ${e.message}", e) }
                .collect { prices -> _state.update { it.copy(prices = prices) } }
        }
    }

    /** Another account signed in: the draft and its credits belong to the wallet before. The typed words stay. */
    private fun onWallet(userId: String) {
        if (userId.isBlank() || userId == wallet) return
        val changed = wallet.isNotBlank() || _state.value.draft?.userId?.let { it.isNotBlank() && it != userId } == true
        wallet = userId
        if (!changed) return
        val draft = _state.value.draft
        val job = draft?.job
        requestJob?.cancel()
        kept = null
        _state.value.typing?.let { setTyping(it.copy(noCredits = false)) }
        _state.update { state ->
            state.copy(
                draft = null, dropped = null, starting = null, isSlow = false, picking = false,
                open = state.open && draft == null,
                notice = state.notice?.takeIf { it.kind != DeskAiNoticeKind.Dropped },
                // Without keys: whatever that build brought is not for this account.
                discards = if (job == null) state.discards else state.discards + DeskAiQueuedDiscard(job.userId, job.requestId),
            )
        }
        if (job != null && !draft.reported) {
            events.result(job.kind, ResultEnd("cancelled", "account_changed"), null, clock() - draft.jobStartedAt, resumed = false)
        }
        launchLogged("cancel for the wallet before") {
            save()
            sendQueuedDiscards()
        }
    }

    /** The paying wallet, registered when the device has none yet. null = there is none and none could be made. */
    private suspend fun walletId(): String? {
        val stored = deps.wallet.currentUserId()
        if (stored.isBlank()) return registerWallet()
        wallet = stored
        return stored
    }

    /** The id may change here without the person changing, so the watcher looks away. */
    private suspend fun registerWallet(): String? {
        registering = true
        return try {
            deps.wallet.register()?.also { wallet = it }
        } finally {
            registering = false
        }
    }

    // ─── Store ───────────────────────────────────────────────────────────────

    private suspend fun restore() {
        try {
            val text = deps.drafts.read()
            val decoded = text?.let { DeskAiDraftCodec.decode(it) }
            decoded?.problem?.let { logger.error(TAG, "saved draft is partly unreadable and was dropped: $it") }
            wallet = deps.wallet.currentUserId()
            var saved = decoded?.state ?: DeskAiSavedState()
            val draft = saved.draft
            if (draft != null && draft.userId.isNotBlank() && wallet.isNotBlank() && draft.userId != wallet) {
                val cancelled = draft.job?.let { DeskAiQueuedDiscard(it.userId, it.requestId) }
                saved = DeskAiSavedState(discards = saved.discards + listOfNotNull(cancelled))
            } else if (draft != null && isAlreadyKept(draft)) {
                saved = saved.copy(draft = null)
            }
            _state.update { it.copy(draft = saved.draft, discards = saved.discards) }
            if (saved != decoded?.state && decoded != null) save()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.error(TAG, "saved draft not restored: ${e::class.simpleName}", e)
        } finally {
            loaded.complete(Unit)
        }
        if (_state.value.discards.isNotEmpty()) sendQueuedDiscards()
        if (_state.value.draft?.isWaiting == true && requestJob == null) requestJob = launchLogged("resume") { exchange(resumed = true) }
    }

    /** The process died between writing the tile and clearing the draft. The recipe id is made once per widget. */
    private suspend fun isAlreadyKept(draft: DeskAiDraft): Boolean {
        val id = draft.widget?.recipe?.id ?: return false
        return draft.editingTileId == null && host.placements().any { it.recipe?.id == id }
    }

    private suspend fun saveBeforeSend(draft: DeskAiDraft): Boolean = try {
        write(DeskAiSavedState(draft, _state.value.discards))
        true
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logger.error(TAG, "request not saved, so not sent: ${e.message}", e)
        false
    }

    /** What is on screen is right even when this fails; only a killed process would lose it. */
    private suspend fun save() {
        try {
            storeMutex.withLock { deps.drafts.write(DeskAiDraftCodec.encode(_state.value.saved)) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.error(TAG, "draft not saved: ${e.message}", e)
        }
    }

    private suspend fun write(state: DeskAiSavedState) = storeMutex.withLock { deps.drafts.write(DeskAiDraftCodec.encode(state)) }

    private fun saveLater() {
        scope.launch { save() }
    }

    // ─── Helpers ─────────────────────────────────────────────────────────────

    /** The storage under the lists may throw; the desk must not go down with it. */
    private fun launchLogged(what: String, block: suspend CoroutineScope.() -> Unit): Job = scope.launch {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.error(TAG, "$what failed: ${e::class.simpleName}", e)
            host.show(DeskMessage.SaveFailed)
        }
    }

    private suspend fun language(): String = try {
        deps.language()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logger.warning(TAG, "app language unknown, the server picks one: ${e.message}")
        ""
    }

    private fun price(kind: DeskAiJobKind): Int? = _state.value.prices.let { if (kind == DeskAiJobKind.Build) it.build else it.edit }

    private fun DeskAiReply.receipt(): DeskAiReceipt? = when (this) {
        is DeskAiReply.Answered -> receipt
        is DeskAiReply.NoCredits -> receipt
        is DeskAiReply.ModelFailed -> receipt
        is DeskAiReply.InProgress, is DeskAiReply.Busy, DeskAiReply.NoUser, DeskAiReply.Discarded, DeskAiReply.Disabled,
        is DeskAiReply.Refused, is DeskAiReply.Unknown,
        -> null
    }

    private fun DeskAiDiscardReply.receipt(): DeskAiReceipt? = when (this) {
        is DeskAiDiscardReply.Done -> receipt
        is DeskAiDiscardReply.AlreadyDone -> receipt
        DeskAiDiscardReply.NotDelivered, DeskAiDiscardReply.Refused -> null
    }

    private companion object {
        const val TAG = "DeskAi"
        const val KEY_TEXT = "desk_ai_text"
        const val RECIPE_ID_CHARS = 8

        /** After this the screen says that the user may leave. */
        const val SLOW_AFTER_MILLIS = 8_000L

        /** Longer than the server's 90 s lease: by then a dead run has been taken over. */
        const val MAX_WAIT_MILLIS = 100_000L
    }
}

/** At most [limit] code points; a surrogate pair is never split. */
internal fun String.takeCodePoints(limit: Int): String {
    var end = 0
    var points = 0
    while (end < length && points < limit) {
        end += if (this[end].isHighSurrogate() && end + 1 < length && this[end + 1].isLowSurrogate()) 2 else 1
        points++
    }
    return substring(0, end)
}

@OptIn(ExperimentalUuidApi::class)
private fun randomUuid(): String = Uuid.random().toString()
