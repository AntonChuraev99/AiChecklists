package com.antonchuraev.homesearchchecklist.feature.home.presentation.question

import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsParams
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AnsweredTask
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.NotificationPermissionSource
import com.antonchuraev.homesearchchecklist.core.common.api.ReminderTarget
import com.antonchuraev.homesearchchecklist.core.common.api.TaskReminderQuestion
import com.antonchuraev.homesearchchecklist.core.common.api.notificationPermissionRequested
import com.antonchuraev.homesearchchecklist.core.common.api.notificationPermissionResult
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppDatastore
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.reminder.ReminderCoordinator
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.countRemindersUnderFreeLimit
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ItemReminderWriter
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.NotificationPermissionAction
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.NotificationPermissionResult
import com.antonchuraev.homesearchchecklist.feature.home.presentation.exactalarm.ExactAlarmAsk
import com.antonchuraev.homesearchchecklist.feature.home.presentation.notifications.NotificationsBannerSession
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.UserLimits
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.canAddReminder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.TimeZone
import kotlin.time.Clock
import kotlin.time.Instant

/** After this many refusals the question never comes back by itself. */
internal const val QUESTION_MAX_DECLINES = 2

/** This many questions left without an answer count as one refusal. */
internal const val QUESTION_IGNORED_PER_DECLINE = 3

/**
 * "When should I remind you?" about the last task written (SPEC first-minutes-2026-12-25, section 4). One per
 * process: the list, the widget desk and the capture dock all show THIS question, and onboarding raises it before
 * any of them exists.
 *
 * The task is stored before anything is asked, and its time before the Android dialog opens, so whatever happens
 * to the question or to the dialog, nothing the person wrote is lost.
 *
 * @param supported system notifications exist here; false = the holder does nothing at all.
 * @param limits the free plan's limits, read when a question is about to be raised.
 * @param otherTab true while another tab than Home is open: the question does not wait for a return.
 * @param firstDay the first day of a new install, see [firstDay].
 */
class CaptureQuestionHolder(
    private val repository: ChecklistRepository,
    private val coordinator: ReminderCoordinator,
    private val datastore: AppDatastore,
    private val supported: Boolean,
    private val limits: suspend () -> UserLimits?,
    private val session: NotificationsBannerSession,
    private val analytics: AnalyticsTracker,
    private val logger: AppLogger,
    private val scope: CoroutineScope,
    otherTab: Flow<Boolean> = flowOf(false),
    /** On that day a lone task keeps the page to itself: no "turn content into a list" under it. */
    val firstDay: Flow<Boolean> = flowOf(false),
    private val now: () -> Instant = { Clock.System.now() },
    private val zone: () -> TimeZone = { TimeZone.currentSystemDefault() },
    /** After a time that will ring, before its confirmation: [ExactAlarmAsk.afterReminderSaved]. */
    private val exactAlarm: suspend () -> Unit = {},
    /** "Send your plan at 8:00?"; null = never asked. It lives here because only one question may be on screen. */
    private val plan: MorningPlanOffer? = null,
) : TaskReminderQuestion {

    private val writer = ItemReminderWriter(coordinator, analytics)

    private val _state = MutableStateFlow(CaptureQuestionState())
    val state: StateFlow<CaptureQuestionState> = _state.asStateFlow()

    /** For the page on screen. Only the last one matters: an older confirmation is news no more. */
    private val _messages = Channel<CaptureQuestionMessage>(Channel.CONFLATED)
    val messages: Flow<CaptureQuestionMessage> = _messages.receiveAsFlow()

    private val _tabChanges = MutableStateFlow(0)

    /** Grows with every change of tab: what a tab asked goes with it. */
    val tabChanges: StateFlow<Int> = _tabChanges.asStateFlow()

    private var lastId = 0L
    private var shownId = 0L

    /** "No need" was said: not again until the app is started anew. */
    private var quiet = false
    private var announcesGrant = false
    private var holds = false
    private var raising: Job? = null
    private var watching: Job? = null
    private var confirmed: Job? = null

    /** The plan was asked about in this process; the store may not have taken it. */
    private var planAsked = false
    private var offering: Job? = null

    init {
        scope.launch {
            otherTab.catch { logger.error(TAG, "tab watch failed: ${it.message}", it) }.collect { away ->
                if (away) leave()
            }
        }
    }

    /** The question of a task held in an earlier life of the app. What onboarding holds now comes after it. */
    private val restoring: Job? = if (supported) scope.launch { askAboutHeld() } else null

    override fun onTaskSaved(target: ReminderTarget.Item, dueAt: Long?, repeats: Boolean) {
        dropUnanswered()
        if (!supported) return
        if (dueAt != null) {
            // Held on: the permission is still to be asked for, see [confirm].
            remember(target, dueAt, repeats, ownTime = true)
            return
        }
        release()
        raising = scope.launch { if (mayAsk()) raise(target) }
    }

    override suspend fun onTaskHeld(target: ReminderTarget.Item?) {
        if (!supported) return
        restoring?.join()
        target?.let(::forget)
        holds = target != null
        count { hold(target) }
    }

    /** Onboarding, restored with the app, has taken the task back or settled it. */
    private fun forget(task: ReminderTarget.Item) = _state.update {
        it.copy(saved = it.saved?.takeUnless { saved -> saved.task.itemId == task.itemId })
    }

    /** The question of the held task is this process's business now. */
    private fun release() {
        if (!holds) return
        holds = false
        scope.launch { count { hold(null) } }
    }

    override fun onTaskAnswered(answer: AnsweredTask) {
        dropUnanswered()
        if (!supported) return
        if (answer.refused) session.suppressForSession()
        forget(answer.target)
        release()
        if (answer.timeDeclined) {
            quiet = true
            scope.launch { count { declined() } }
        }
        val at = answer.dueAt
        val plan = answer.planMinutes
        _messages.trySend(
            when {
                at != null && answer.notified -> CaptureQuestionMessage.Reminding(
                    answer.target, at, CaptureQuestionMessage.Action.Change.takeUnless { answer.repeats },
                )
                at != null -> CaptureQuestionMessage.WithoutNotification(at)
                plan != null -> CaptureQuestionMessage.PlanOn(plan)
                else -> CaptureQuestionMessage.SavedWithoutReminder
            },
        )
        clearWhenDone(answer.target)
    }

    private suspend fun hold(target: ReminderTarget.Item?) = datastore.saveString(
        PREF_HELD, target?.run { listOf(checklistId, fillId, itemId).joinToString(HELD_SEPARATOR) }.orEmpty(),
    )

    /**
     * The app died while onboarding was asking: the task is stored, its question is still open. With a time by now only
     * the permission is left to ask for, and the task is held until that is settled.
     */
    private suspend fun askAboutHeld() = count {
        val held = datastore.observeString(PREF_HELD, "").first().takeIf { it.isNotEmpty() } ?: return@count
        val ids = held.split(HELD_SEPARATOR, limit = HELD_PARTS)
        val listId = ids.getOrNull(0)?.toLongOrNull()
        val fillId = ids.getOrNull(1)?.toLongOrNull()
        val itemId = ids.getOrNull(2)
        if (listId == null || fillId == null || itemId == null) {
            hold(null)
            logger.warning(TAG, "the held task is unreadable, its question is dropped")
            return@count
        }
        val item = repository.getFillById(fillId)?.items?.firstOrNull { it.id == itemId }?.takeUnless { it.checked }
        val dueAt = item?.run { if (repeatRule != null) repeatNextAt else reminderAt }?.takeIf { item.alarmEnabled }
        if (dueAt != null && !_state.value.busy) {
            holds = true
            remember(ReminderTarget.Item(listId, fillId, itemId, item.text), dueAt, repeats = item.repeatRule != null, ownTime = true)
            return@count
        }
        hold(null)
        val open = item != null && item.reminderAt == null && item.repeatRule == null
        // Something newer may be on screen by now.
        if (open && mayAsk() && !_state.value.busy) raise(ReminderTarget.Item(listId, fillId, itemId, item.text))
    }

    /** A letter in the field: the person has gone on to the next task. */
    fun onTyping() = dropUnanswered()

    fun onShown(id: Long, surface: CaptureQuestionSurface) {
        if (id == shownId || _state.value.question?.id != id) return
        shownId = id
        analytics.event(AnalyticsEvents.CaptureQuestion.SHOWN, params(surface))
    }

    fun onAnswer(answer: CaptureQuestionAnswer, surface: CaptureQuestionSurface) {
        val question = _state.value.question ?: return
        if (question.saving) return
        when (answer) {
            CaptureQuestionAnswer.First -> save(question, atTap(question.first) { first }, ANSWER_FIRST, surface)
            CaptureQuestionAnswer.Second -> save(question, atTap(question.second) { second }, ANSWER_SECOND, surface)
            CaptureQuestionAnswer.OtherTime ->
                _state.update { it.copy(picker = ReminderPicker(question.task, fromQuestion = true)) }
            CaptureQuestionAnswer.NoNeed -> {
                answered(ANSWER_NO_NEED, surface)
                quiet = true
                clearQuestion()
                scope.launch { count { declined() } }
            }
        }
    }

    /** "Change" in the confirmation. A task ticked while it was up gets an answer instead of the picker. */
    fun change(task: ReminderTarget.Item) {
        scope.launch {
            try {
                val item = storedItem(task)
                if (canRemind(item)) _state.update { it.copy(picker = ReminderPicker(task, fromQuestion = false)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.error(TAG, "the task to change was not read: ${e.message}", e)
                _messages.trySend(CaptureQuestionMessage.Failed)
            }
        }
    }

    fun onPickerClosed(surface: CaptureQuestionSurface) {
        val picker = _state.value.picker ?: return
        _state.update { it.copy(picker = null) }
        if (picker.fromQuestion) answered(ANSWER_PICKER_CLOSED, surface)
    }

    /** @return false when [at] has passed: nothing is written and the picker stays. */
    fun onPicked(at: Long, surface: CaptureQuestionSurface): Boolean {
        val picker = _state.value.picker ?: return true
        if (at <= now().toEpochMilliseconds()) return false
        _state.update { it.copy(picker = null) }
        val question = _state.value.question?.takeIf { picker.fromQuestion && it.task == picker.task }
        if (question != null) {
            save(question, at, ANSWER_OTHER_TIME, surface)
        } else {
            // "Change". The task may be ticked or gone by now; the write says so.
            scope.launch {
                if (write(picker.task, at)) remember(picker.task, at, repeats = false, ownTime = true)
            }
        }
        return true
    }

    /** "Undo": the time goes, the question comes back. Not a refusal. */
    fun undo(task: ReminderTarget.Item) {
        scope.launch {
            try {
                val fill = repository.getFillById(task.fillId)
                val undone = fill?.let { coordinator.moveItemDate(task.checklistId, it, task.itemId, reminderAt = null) }
                if (undone == null) {
                    logger.info(TAG, "undo skipped: the task is gone")
                    return@launch
                }
                analytics.event(
                    AnalyticsEvents.Reminder.ITEM_REMOVED,
                    mapOf(AnalyticsParams.CHECKLIST_ID to task.checklistId.toString(), AnalyticsParams.SOURCE to SOURCE),
                )
                raise(task)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.error(TAG, "undo of a reminder failed: ${e.message}", e)
                _messages.trySend(CaptureQuestionMessage.Failed)
            }
        }
    }

    /**
     * The stored time is on screen; is the Android dialog still needed? Says the confirmation itself when it is not.
     *
     * @param refusedBefore Android has recorded one "Don't allow". From then on only the person opens the dialog.
     * @return true = open the dialog now; its answer goes to [onPermissionResult].
     */
    fun needsPermission(id: Long, action: NotificationPermissionAction, refusedBefore: Boolean): Boolean {
        val saved = _state.value.saved?.takeIf { it.id == id && !it.asking } ?: return false
        // It waited for a page to come back to, and its time has passed: nothing is left to ask about or confirm.
        if (!saved.repeats && saved.at <= now().toEpochMilliseconds()) {
            _state.update { it.copy(saved = null) }
            release()
            return false
        }
        if (action == NotificationPermissionAction.SystemDialog && !refusedBefore) {
            _state.update { it.copy(saved = saved.copy(asking = true)) }
            announcesGrant = true
            analytics.notificationPermissionRequested(NotificationPermissionSource.QUESTION)
            return true
        }
        confirm(saved, notified = action == NotificationPermissionAction.AlreadyEnabled)
        return false
    }

    fun onPermissionResult(result: NotificationPermissionResult) {
        analytics.notificationPermissionResult(
            source = NotificationPermissionSource.QUESTION,
            granted = result.granted,
            permanentlyDenied = result.permanentlyDenied,
        )
        if (!result.granted) {
            announcesGrant = false
            // No other request of any kind until the app is started again.
            session.suppressForSession()
        }
        _state.value.saved?.let { confirm(it, notified = result.granted) }
    }

    /** True once after a grant this question asked for: its confirmation has said enough. */
    fun takesGrantMessage(): Boolean = announcesGrant.also { announcesGrant = false }

    // ── "Send your plan at 8:00?" ────────────────────────────────────────────

    /** Home has been on screen for a moment and it is quiet: the only time the plan is offered. */
    fun onHomeSettled() {
        val plan = plan ?: return
        if (!supported || planAsked || _state.value.busy || offering?.isActive == true) return
        offering = scope.launch {
            try {
                val minutes = plan.dueMinutes() ?: return@launch
                // A task may have been written while the conditions were read: its own question wins.
                _state.update { if (it.busy) it else it.copy(morning = MorningQuestionUi(minutes)) }
                plan.isOn.first { on -> on || _state.value.morning == null }
                // Turned on elsewhere. Our own write is on its way through the same flow.
                if (_state.value.morning?.saving == false) clearMorning()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.error(TAG, "the plan is not offered: ${e.message}", e)
            }
        }
    }

    /** @param surface where it is seen now; reported once. */
    fun onMorningShown(surface: CaptureQuestionSurface) {
        if (planAsked || _state.value.morning == null) return
        planAsked = true
        analytics.event(AnalyticsEvents.CaptureQuestion.SHOWN, params(surface, AnalyticsEvents.CaptureQuestion.KIND_MORNING))
        rememberPlan(declined = false)
    }

    fun onMorningAnswer(answer: MorningAnswer, surface: CaptureQuestionSurface) {
        val morning = _state.value.morning?.takeUnless { it.saving } ?: return
        when (answer) {
            MorningAnswer.Yes -> turnOnPlan(morning.minutes, ANSWER_YES, surface)
            MorningAnswer.OtherTime -> _state.update { it.copy(morning = morning.copy(picking = true)) }
            MorningAnswer.NoNeed -> {
                answered(ANSWER_NO_NEED, surface, AnalyticsEvents.CaptureQuestion.KIND_MORNING)
                clearMorning()
                rememberPlan(declined = true)
            }
        }
    }

    fun onMorningPicked(minutes: Int, surface: CaptureQuestionSurface) {
        if (_state.value.morning?.picking == true) turnOnPlan(minutes, ANSWER_OTHER_TIME, surface)
    }

    fun onMorningPickerClosed(surface: CaptureQuestionSurface) {
        val morning = _state.value.morning?.takeIf { it.picking } ?: return
        _state.update { it.copy(morning = morning.copy(picking = false)) }
        answered(ANSWER_PICKER_CLOSED, surface, AnalyticsEvents.CaptureQuestion.KIND_MORNING)
    }

    override fun onPlanAsked(declined: Boolean) {
        planAsked = true
        dropMorning()
        rememberPlan(declined)
    }

    /** A failed write leaves the card, with the chosen time on it. */
    private fun turnOnPlan(minutes: Int, answer: String, surface: CaptureQuestionSurface) {
        val plan = plan ?: return
        answered(answer, surface, AnalyticsEvents.CaptureQuestion.KIND_MORNING)
        _state.update { it.copy(morning = MorningQuestionUi(minutes, saving = true)) }
        scope.launch {
            try {
                plan.turnOn(minutes)
                clearMorning()
                _messages.trySend(CaptureQuestionMessage.PlanOn(minutes))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.error(TAG, "the morning plan was not turned on: ${e.message}", e)
                _state.update { it.copy(morning = it.morning?.copy(saving = false)) }
                _messages.trySend(CaptureQuestionMessage.PlanFailed)
            }
        }
    }

    private fun rememberPlan(declined: Boolean) {
        val plan = plan ?: return
        scope.launch { count { plan.remember(declined) } }
    }

    private fun clearMorning() {
        offering?.cancel()
        _state.update { it.copy(morning = null) }
    }

    /** Something else has the person's attention. A write under way ends by itself. */
    private fun dropMorning() {
        offering?.cancel()
        _state.update { it.copy(morning = it.morning?.takeIf(MorningQuestionUi::saving)) }
    }

    // ── inside ───────────────────────────────────────────────────────────────

    private fun raise(task: ReminderTarget.Item) {
        val (first, second) = reminderChoices(now(), zone())
        _messages.trySend(CaptureQuestionMessage.Clear)
        dropMorning()
        _state.update { it.copy(question = CaptureQuestionUi(++lastId, task, first, second)) }
        watching?.cancel()
        watching = scope.launch {
            launch { refreshEveryMinute() }
            repository.getDefaultFillByChecklistId(task.checklistId)
                .catch { logger.error(TAG, "the question's task is not watched: ${it.message}", it) }
                .collect { fill ->
                    val item = fill?.items?.firstOrNull { it.id == task.itemId }
                    val settled = item == null || item.checked || item.reminderAt != null || item.repeatRule != null
                    // Our own write is on its way through the same flow.
                    if (settled && _state.value.question?.saving == false) clearQuestion()
                }
        }
    }

    private suspend fun refreshEveryMinute() {
        while (true) {
            delay(MINUTE - now().toEpochMilliseconds().mod(MINUTE))
            val (first, second) = reminderChoices(now(), zone())
            _state.update { state ->
                state.copy(question = state.question?.let { if (it.saving) it else it.copy(first = first, second = second) })
            }
        }
    }

    /** What the tile said, unless that has just passed: then what the same tile would say now. */
    private inline fun atTap(shown: ReminderChoice, same: Pair<ReminderChoice, ReminderChoice>.() -> ReminderChoice): Long =
        if (shown.at > now().toEpochMilliseconds()) shown.at else reminderChoices(now(), zone()).same().at

    private fun save(question: CaptureQuestionUi, at: Long, answer: String, surface: CaptureQuestionSurface) {
        answered(answer, surface)
        _state.update { it.copy(question = question.copy(saving = true)) }
        scope.launch {
            count { datastore.saveInt(PREF_IGNORED, 0) }
            val stored = write(question.task, at)
            // A task written meanwhile has its own question by now.
            if (_state.value.question?.id == question.id) clearQuestion()
            if (stored) remember(question.task, at, repeats = false, ownTime = false)
        }
    }

    private suspend fun write(task: ReminderTarget.Item, at: Long): Boolean {
        var before: ChecklistFillItem? = null
        return try {
            val fill = repository.getFillById(task.fillId)
            before = fill?.items?.firstOrNull { it.id == task.itemId }
            canRemind(before) && fill?.let { writer.moveDate(task.checklistId, it, task.itemId, at, SOURCE) } != null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.error(TAG, "reminder was not set: ${e.message}", e)
            before?.let { putBack(task, it) }
            _messages.trySend(CaptureQuestionMessage.Failed)
            false
        }
    }

    private suspend fun storedItem(task: ReminderTarget.Item): ChecklistFillItem? =
        repository.getFillById(task.fillId)?.items?.firstOrNull { it.id == task.itemId }

    /** False when nothing would ring for [item], the task being gone or done: the person is told which. */
    private fun canRemind(item: ChecklistFillItem?): Boolean {
        if (item != null && !item.checked) return true
        logger.info(TAG, "no reminder: the task is ${if (item == null) "gone" else "done"}")
        _messages.trySend(item?.let { CaptureQuestionMessage.AlreadyDone(it.text) } ?: CaptureQuestionMessage.Failed)
        return false
    }

    private suspend fun putBack(task: ReminderTarget.Item, before: ChecklistFillItem) {
        try {
            coordinator.restoreItemDate(repository, task, before, now().toEpochMilliseconds())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.error(TAG, "the time before the failed one was not put back: ${e.message}", e)
        }
    }

    private fun remember(task: ReminderTarget.Item, at: Long, repeats: Boolean, ownTime: Boolean) {
        announcesGrant = false
        _state.update { it.copy(saved = SavedReminder(++lastId, task, at, repeats, ownTime)) }
    }

    private fun confirm(saved: SavedReminder, notified: Boolean) {
        _state.update { it.copy(saved = null) }
        release()
        if (!notified) {
            _messages.trySend(CaptureQuestionMessage.WithoutNotification(saved.at))
            clearWhenDone(saved.task)
            return
        }
        val action = when {
            saved.repeats -> null
            saved.ownTime -> CaptureQuestionMessage.Action.Change
            else -> CaptureQuestionMessage.Action.Undo
        }
        scope.launch {
            exactAlarm()
            _messages.trySend(CaptureQuestionMessage.Reminding(saved.task, saved.at, action))
            clearWhenDone(saved.task)
        }
    }

    /** A done or deleted task does not ring, so what the confirmation promised goes with the tick. */
    private fun clearWhenDone(task: ReminderTarget.Item) {
        confirmed?.cancel()
        confirmed = scope.launch {
            repository.getDefaultFillByChecklistId(task.checklistId)
                .catch { logger.error(TAG, "the confirmed task is not watched: ${it.message}", it) }
                .filter { fill -> fill?.items?.firstOrNull { it.id == task.itemId }?.checked != false }
                .take(1)
                .collect { _messages.trySend(CaptureQuestionMessage.Clear) }
        }
    }

    private suspend fun mayAsk(): Boolean = try {
        !quiet &&
            datastore.observeInt(PREF_DECLINES, 0).first() < QUESTION_MAX_DECLINES &&
            // Limits that are not known yet do not take the question away.
            withTimeoutOrNull(LIMITS_TIMEOUT) { limits() }.canAddReminder(repository.countRemindersUnderFreeLimit())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logger.error(TAG, "no question, its conditions were not read: ${e.message}", e)
        false
    }

    /** The question goes without an answer. Counts only if it was seen. */
    private fun dropUnanswered() {
        dropMorning()
        raising?.cancel()
        raising = null
        val question = _state.value.question ?: return
        if (question.saving) return
        clearQuestion()
        if (question.id != shownId) return
        scope.launch {
            count {
                val ignored = datastore.observeInt(PREF_IGNORED, 0).first() + 1
                if (ignored < QUESTION_IGNORED_PER_DECLINE) datastore.saveInt(PREF_IGNORED, ignored) else {
                    quiet = true
                    declined()
                }
            }
        }
    }

    /** A stored time stays: the next page to open asks for the permission and confirms it. */
    private fun leave() {
        dropUnanswered()
        _state.update { it.copy(picker = null) }
        _tabChanges.update { it + 1 }
    }

    private fun clearQuestion() {
        watching?.cancel()
        watching = null
        _state.update { it.copy(question = null, picker = it.picker?.takeUnless(ReminderPicker::fromQuestion)) }
    }

    private suspend fun declined() {
        datastore.saveInt(PREF_DECLINES, datastore.observeInt(PREF_DECLINES, 0).first() + 1)
        datastore.saveInt(PREF_IGNORED, 0)
    }

    private suspend fun count(block: suspend () -> Unit) = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logger.error(TAG, "question count was not stored: ${e.message}", e)
    }

    private fun answered(answer: String, surface: CaptureQuestionSurface, kind: String = AnalyticsEvents.CaptureQuestion.KIND_WHEN) =
        analytics.event(AnalyticsEvents.CaptureQuestion.ANSWERED, params(surface, kind) + (AnalyticsEvents.CaptureQuestion.PARAM_ANSWER to answer))

    private fun params(surface: CaptureQuestionSurface, kind: String = AnalyticsEvents.CaptureQuestion.KIND_WHEN) =
        mapOf(AnalyticsParams.KIND to kind, AnalyticsParams.SURFACE to surface.wire)

    internal companion object {
        const val TAG = "CaptureQuestion"
        const val PREF_DECLINES = "capture_question_declines"
        const val PREF_IGNORED = "capture_question_ignored"

        /** The task onboarding is asking about: "checklist|fill|item". */
        const val PREF_HELD = "capture_question_held"
        private const val HELD_SEPARATOR = "|"
        private const val HELD_PARTS = 3

        /** `source` of `item_reminder_set` / `item_reminder_removed`. */
        const val SOURCE = "capture_question"
        const val ANSWER_FIRST = "first"
        const val ANSWER_SECOND = "second"
        const val ANSWER_OTHER_TIME = "other_time"
        const val ANSWER_NO_NEED = "no_need"
        const val ANSWER_YES = "yes"
        const val ANSWER_PICKER_CLOSED = "picker_closed"
        private const val MINUTE = 60_000L
        private const val LIMITS_TIMEOUT = 1_000L
    }
}
