package com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.inbox_reminder_time_in_past
import aichecklists.core.designsystem.generated.resources.night_summary_failed
import androidx.lifecycle.SavedStateHandle
import com.antonchuraev.homesearchchecklist.core.common.api.ActivationCoordinator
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
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.reminder.ReminderCoordinator
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ItemReminderWriter
import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.reminderChoices
import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.restoreItemDate
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.StringResource

/** How the steps ended: what `onboarding_completed` says and where the person goes. */
internal data class PathEnd(val task: PathTask, val hasMorning: Boolean, val isStepDone: Boolean)

/** What the steps ask of the screen's ViewModel. */
internal interface PathHost {
    /** Shows [step]; [completed] = the one before it was answered, not left by Back. */
    fun showStep(step: OnboardingStep, completed: OnboardingStep?)
    fun showMessage(text: StringResource)
    /** An `onboarding_*` event with its variant and flow version. */
    fun track(name: String, params: Map<String, Any> = emptyMap())
    suspend fun onPathEnd(end: PathEnd)
}

/**
 * Drives [OnboardingPath]. Lives in the ViewModel's scope and writes into its state, so an answer and the step it
 * leads to are on screen together.
 *
 * What is stored at once: the time of the task. What waits for "Deal" and the permission: the plan. Home hears about
 * all of it at the end, through [question], and asks only what was left open here.
 */
@Suppress("LongParameterList", "TooManyFunctions")
internal class OnboardingPathController(
    private val scope: CoroutineScope,
    private val saved: SavedStateHandle,
    private val state: MutableStateFlow<OnboardingUiState>,
    private val host: PathHost,
    private val ports: OnboardingPathPorts,
    private val repository: ChecklistRepository,
    private val coordinator: ReminderCoordinator,
    private val question: TaskReminderQuestion?,
    private val activation: ActivationCoordinator,
    private val analytics: AnalyticsTracker,
    private val logger: AppLogger,
    private val now: () -> Instant,
    private val zone: () -> TimeZone,
) {
    private val writer = ItemReminderWriter(coordinator, analytics)

    // ── What survives the ViewModel ──
    private var text by saved.value("path_text", "")
    private var dueAt by saved.value("path_due_at", NONE)
    private var repeats by saved.value("path_repeats", false)
    private var listId by saved.value("path_list_id", NONE)
    private var listName by saved.value("path_list_name", "")
    private var listDated by saved.value("path_list_dated", 0)
    private var checklistId by saved.value("path_checklist_id", NONE)
    private var fillId by saved.value("path_fill_id", NONE)
    private var itemId by saved.value("path_item_id", "")
    private var minutes by saved.value("path_minutes", 0)
    private var morning by saved.value("path_morning", "")
    private var canAskTime by saved.value("path_can_ask_time", false)
    private var timeDeclined by saved.value("path_time_declined", false)
    private var planDeclineSaid by saved.value("path_plan_decline_said", false)
    private var dialogAsked by saved.value("path_dialog_asked", false)

    /** Notifications were turned down here, by a button, Skip or in the dialog. */
    private var refused by saved.value("path_refused", false)
    private var pactAccepted by saved.value("path_pact_accepted", false)
    private var awaitsSettings by saved.value("path_awaits_settings", false)
    private var seen by saved.value("path_seen", "")

    private var ended = false
    private var sampling: Job? = null

    private val path: OnboardingPath? get() = state.value.path
    private val step: OnboardingStep get() = state.value.step
    private val seenSteps: Set<OnboardingStep>
        get() = seen.split(',').mapNotNull { name -> OnboardingStep.entries.firstOrNull { it.name == name } }.toSet()

    /** The task the questions are about; null for a list. */
    private val target: ReminderTarget.Item?
        get() = if (itemId.isEmpty()) null else ReminderTarget.Item(checklistId, fillId, itemId, text)

    // ── Start ────────────────────────────────────────────────────────────────

    /**
     * @param item the stored task; null for a list, whose tasks have their dates already.
     * @param canAskTime a reminder still fits under the free limit.
     * @return false = there is nothing to ask, the caller goes on as without these steps.
     */
    suspend fun start(task: PathTask, item: ReminderTarget.Item?, canAskTime: Boolean): Boolean {
        val summary = ports.summary
        val asksMorning = summary.isSupported && summary.timeMinutes.first() == null
        val fresh = OnboardingPath(
            task = task,
            minutes = summary.chosenTimeMinutes.first(),
            morning = if (asksMorning) MorningDecision.Open else MorningDecision.NotAsked,
            permission = if (ports.areNotificationsEnabled()) PathPermission.Granted else PathPermission.CanAsk,
        )
        val first = nextPathStep(null, PathFacts(task.dueAt != null, canAskTime && item != null, fresh.morning)) ?: return false
        this.canAskTime = canAskTime && item != null
        item?.let {
            checklistId = it.checklistId
            fillId = it.fillId
            itemId = it.itemId
        }
        update { fresh }
        go(first, completed = OnboardingStep.FirstTask.takeIf { task.list == null } ?: OnboardingStep.Write)
        return true
    }

    /** The activity was made anew: the same step with the same answers. A tapped "Deal" is to be tapped again. */
    fun restore(): OnboardingPath? {
        if (text.isEmpty()) return null
        val due = dueAt.takeIf { it != NONE }
        return OnboardingPath(
            task = PathTask(text, due, repeats, listId.takeIf { it != NONE }?.let { PathList(it, listName, listDated) }),
            choices = choices(),
            minutes = minutes,
            morning = MorningDecision.entries.firstOrNull { it.name == morning } ?: MorningDecision.Open,
            permission = if (ports.areNotificationsEnabled()) PathPermission.Granted else PathPermission.CanAsk,
        )
    }

    /** After [restore], with its path on screen. */
    fun onRestored() {
        if (step == OnboardingStep.Morning) path?.let { writeSample(it.task) }
        // Home let go of the task when the app started anew.
        val open = target?.takeIf { !refused && !(timeDeclined && dueAt == NONE) } ?: return
        scope.launch { question?.onTaskHeld(open) }
    }

    fun onIntent(intent: PathIntent) {
        val now = path
        if (now == null || ended) {
            logger.info(TAG, "$intent after the steps have ended")
            return
        }
        when (intent) {
            is PathIntent.OnPermission -> onPermission(intent.permission)
            PathIntent.OnDialogOpened -> onDialogOpened()
            is PathIntent.OnDialogResult -> onDialogResult(intent)
            PathIntent.OnManualClosed -> scope.launch { end(isStepDone = true) }
            // The visible answer is the disabled buttons already on screen.
            else -> if (now.isBusy) logger.info(TAG, "ignored $intent: an answer is on its way") else onAnswer(intent, now)
        }
    }

    private fun onAnswer(intent: PathIntent, now: OnboardingPath) {
        when (intent) {
            is PathIntent.OnWhen -> onWhen(intent.answer, now)
            is PathIntent.OnTimePicked -> onTimePicked(intent.at)
            is PathIntent.OnMorning -> onMorning(intent.choice, now)
            is PathIntent.OnMinutesPicked -> {
                answered(KIND_MORNING, WhenAnswer.OtherTime.wire)
                update { it.copy(minutes = intent.minutes, picker = null) }
            }
            PathIntent.OnPickerClosed -> onPickerClosed(now)
            PathIntent.OnDeal -> if (step == OnboardingStep.Pact) onDeal()
            PathIntent.OnWithoutNotifications -> if (step == OnboardingStep.Pact) decline(PactAnswer.WithoutNotifications, HOW_BUTTON)
            PathIntent.OnAddWidget -> onAddWidget()
            PathIntent.OnOpenSettings -> awaitsSettings = true
            PathIntent.OnNotNow -> leaveWidget()
            is PathIntent.OnPermission, PathIntent.OnDialogOpened, is PathIntent.OnDialogResult, PathIntent.OnManualClosed -> Unit
        }
    }

    // ── Back and Skip ────────────────────────────────────────────────────────

    fun onBack() {
        val now = path ?: return
        if (now.isBusy || ended) return
        if (step == OnboardingStep.Widget) return leaveWidget()
        val previous = previousPathStep(step, seenSteps)
        if (previous != null) go(previous, completed = null) else scope.launch { end(isStepDone = false) }
    }

    fun onSkip() {
        val now = path ?: return
        if (now.isBusy || ended) return
        if (step == OnboardingStep.Pact) decline(PactAnswer.Skip, HOW_SKIP) else scope.launch { end(isStepDone = false) }
    }

    /** A link has opened something else over onboarding: what was not answered is Home's to ask. */
    suspend fun onEndedElsewhere() = end(isStepDone = false)

    // ── 2. When should I remind you? ─────────────────────────────────────────

    private fun onWhen(answer: WhenAnswer, now: OnboardingPath) {
        if (step != OnboardingStep.When) return
        when (answer) {
            WhenAnswer.First, WhenAnswer.Second -> {
                val index = answer.ordinal
                // What the tile said, unless that has just passed: then what the same tile would say now.
                val shown = now.choices.getOrNull(index)?.takeIf { it.at > this.now().toEpochMilliseconds() }
                saveTime(answer, (shown ?: choices()[index]).at)
            }
            WhenAnswer.OtherTime -> update { it.copy(picker = PathPicker.When) }
            WhenAnswer.NoNeed -> declineTime()
        }
    }

    private fun onTimePicked(at: Long) {
        if (at <= now().toEpochMilliseconds()) {
            host.showMessage(Res.string.inbox_reminder_time_in_past)
            return
        }
        update { it.copy(picker = null) }
        saveTime(WhenAnswer.OtherTime, at)
    }

    private fun saveTime(answer: WhenAnswer, at: Long) {
        val item = target ?: return
        answered(KIND_WHEN, answer.wire)
        update { it.copy(isSaving = true, chosen = answer) }
        scope.launch {
            val stored = changeTime(item, "the time was not saved") { fill ->
                writer.moveDate(item.checklistId, fill, item.itemId, at, SOURCE)
            }
            if (!stored) {
                update { it.copy(isSaving = false, chosen = null) }
                return@launch
            }
            timeDeclined = false
            update { it.copy(task = it.task.copy(dueAt = at)) }
            // Until the permission is settled: a killed app asks for it on Home.
            question?.onTaskHeld(item)
            delay(LANDING_MILLIS)
            forward()
        }
    }

    private fun declineTime() {
        val item = target ?: return
        answered(KIND_WHEN, WhenAnswer.NoNeed.wire)
        update { it.copy(isSaving = true) }
        scope.launch {
            // Back from the next step, and another answer.
            val stored = path?.task?.dueAt == null || changeTime(item, "the time was not taken off") { fill ->
                coordinator.moveItemDate(item.checklistId, fill, item.itemId, reminderAt = null)
            }
            if (!stored) {
                update { it.copy(isSaving = false) }
                return@launch
            }
            timeDeclined = true
            update { it.copy(task = it.task.copy(dueAt = null)) }
            question?.onTaskHeld(null)
            forward()
        }
    }

    /** A change that fails leaves the time there was, with its alarm. @param change null = the task is gone. */
    private suspend fun changeTime(
        item: ReminderTarget.Item,
        context: String,
        change: suspend (ChecklistFill) -> ChecklistFillItem?,
    ): Boolean = write(context) {
        val fill = repository.getFillById(item.fillId) ?: error("no fill ${item.fillId} for the first task")
        val before = fill.items.firstOrNull { it.id == item.itemId }
        try {
            change(fill) ?: error("the task is gone")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            before?.let { putBack(item, it) }
            throw e
        }
    }

    private suspend fun putBack(item: ReminderTarget.Item, before: ChecklistFillItem) {
        try {
            coordinator.restoreItemDate(repository, item, before, now().toEpochMilliseconds())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.error(TAG, "the time before the failed one was not put back: ${e.message}", e)
        }
    }

    // ── 3. Send your plan at 8:00? ───────────────────────────────────────────

    private fun onMorning(choice: MorningChoice, now: OnboardingPath) {
        if (step != OnboardingStep.Morning) return
        when (choice) {
            MorningChoice.Yes -> {
                answered(KIND_MORNING, ANSWER_YES)
                update { it.copy(morning = MorningDecision.Yes) }
                forward()
            }
            MorningChoice.OtherTime -> update { it.copy(picker = PathPicker.Morning) }
            MorningChoice.NoNeed -> {
                answered(KIND_MORNING, WhenAnswer.NoNeed.wire)
                update { it.copy(morning = MorningDecision.No) }
                if (!planDeclineSaid) {
                    planDeclineSaid = true
                    question?.onPlanAsked(declined = true)
                }
                forward()
            }
        }
    }

    private fun onPickerClosed(now: OnboardingPath) {
        val picker = now.picker ?: return
        update { it.copy(picker = null) }
        answered(if (picker == PathPicker.When) KIND_WHEN else KIND_MORNING, ANSWER_PICKER_CLOSED)
    }

    private fun writeSample(task: PathTask) {
        val sample = ports.sample ?: return
        sampling?.cancel()
        sampling = scope.launch {
            try {
                val message = sample.of(task.text, task.dueAt)
                update { it.copy(sample = message) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.error(TAG, "no sample of the morning notification: ${e.message}", e)
            }
        }
    }

    // ── 4. Do we have a deal? ────────────────────────────────────────────────

    private fun onDeal() {
        if (!pactAccepted) {
            pactAccepted = true
            host.track(AnalyticsEvents.Onboarding.PACT_ACCEPTED)
        }
        update { it.copy(pact = PactStage.Agreed) }
        scope.launch {
            // The seal lands before the dialog covers it.
            delay(SEAL_MILLIS)
            settle(PactAnswer.Deal)
        }
    }

    private fun decline(answer: PactAnswer, how: String) {
        update { it.copy(isSaving = true) }
        scope.launch {
            val stored = path?.permission != PathPermission.Granted || write("the reminders were not made silent") { silence() }
            update { it.copy(isSaving = false) }
            if (!stored) return@launch
            host.track(AnalyticsEvents.Onboarding.PACT_DECLINED, mapOf(AnalyticsParams.HOW to how))
            settle(answer)
        }
    }

    private suspend fun settle(answer: PactAnswer) {
        val permission = path?.permission ?: return
        val outcome = pactOutcome(answer, permission, dialogAsked)
        logger.info(TAG, "agreement: $answer with $permission, dialog shown = $dialogAsked -> $outcome")
        when (outcome) {
            PactOutcome.AskAndroid -> {
                dialogAsked = true
                update { it.copy(isDialogDue = true) }
            }
            PactOutcome.HomeWithReminders -> switchOn()
            PactOutcome.Widget -> {
                refused = true
                if (target != null) question?.onTaskHeld(null)
                toWidget()
            }
            PactOutcome.HomeWithout -> {
                refused = true
                end(isStepDone = false)
            }
            PactOutcome.Stay -> Unit
        }
    }

    private fun onPermission(permission: PathPermission) {
        if (path?.permission != permission) update { it.copy(permission = permission) }
        if (awaitsSettings && permission == PathPermission.Granted) {
            awaitsSettings = false
            scope.launch { settle(PactAnswer.BackFromSettings) }
        }
    }

    private fun onDialogOpened() {
        if (path?.isDialogDue != true) return
        update { it.copy(isDialogDue = false) }
        analytics.notificationPermissionRequested(NotificationPermissionSource.ONBOARDING_PACT)
    }

    private fun onDialogResult(result: PathIntent.OnDialogResult) {
        analytics.notificationPermissionResult(NotificationPermissionSource.ONBOARDING_PACT, result.granted, result.permanentlyDenied)
        val permission = when {
            result.granted -> PathPermission.Granted
            result.permanentlyDenied -> PathPermission.Blocked
            else -> PathPermission.CanAsk
        }
        update { it.copy(permission = permission) }
        scope.launch { settle(if (result.granted) PactAnswer.DialogAllowed else PactAnswer.DialogRefused) }
    }

    /** The plan goes on; the times of the tasks have had their alarms since they were stored. */
    private suspend fun switchOn() {
        val now = path ?: return
        if (now.hasPlan && !write("the morning plan was not turned on") { ports.summary.setTimeMinutes(now.minutes) }) {
            // "Deal" is there to be tapped again; the permission is in, so no dialog comes this time.
            update { it.copy(pact = PactStage.Open) }
            if (step != OnboardingStep.Pact) go(OnboardingStep.Pact, completed = null)
            return
        }
        refused = false
        end(isStepDone = true)
    }

    /** "Without notifications" where the system would let them through: the dates stay, their alarms do not. */
    private suspend fun silence() {
        val list = listId.takeIf { it != NONE }
        val fill = (if (list != null) repository.getDefaultFillByChecklistId(list).first() else repository.getFillById(fillId))
            ?: error("no fill to make silent")
        val ringing = fill.items
            .filter { if (list != null) it.reminderAt != null || it.repeatRule != null else it.id == itemId }
            .map { it.id }
            .toSet()
        ringing.forEach { coordinator.disarmItem(fill.checklistId, fill.id, it) }
        repository.updateFill(fill.copy(items = fill.items.map { if (it.id in ringing) it.withAlarmEnabled(false) else it }))
    }

    // ── 5. Widget instead of notifications ───────────────────────────────────

    /** The install has ONE widget offer; it is spent here only when the screen really comes. */
    private suspend fun toWidget() {
        val offers = try {
            ports.widget.isWanted() && ports.widgetGate.tryClaim()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.error(TAG, "no widget is offered: ${e.message}", e)
            false
        }
        if (!offers) {
            end(isStepDone = true)
            return
        }
        analytics.event(AnalyticsEvents.Widget.PROMO_SHOWN, WidgetVariant)
        update { it.copy(pact = PactStage.Open) }
        go(OnboardingStep.Widget, completed = OnboardingStep.Pact)
    }

    private fun onAddWidget() {
        if (step != OnboardingStep.Widget) return
        analytics.event(AnalyticsEvents.Widget.PROMO_ACCEPTED, WidgetVariant)
        update { it.copy(isPinning = true) }
        scope.launch {
            val asked = try {
                ports.widget.pin()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.error(TAG, "the launcher was not asked for the widget: ${e.message}", e)
                false
            }
            if (asked) end(isStepDone = true) else update { it.copy(isPinning = false, isManualOpen = true) }
        }
    }

    private fun leaveWidget() {
        analytics.event(AnalyticsEvents.Widget.PROMO_DISMISSED, WidgetVariant)
        scope.launch { end(isStepDone = true) }
    }

    // ── Steps and the end ────────────────────────────────────────────────────

    private fun forward() {
        val now = path ?: return
        val next = nextPathStep(step, PathFacts(now.task.dueAt != null, canAskTime, now.morning))
        if (next != null) go(next, completed = step) else scope.launch { end(isStepDone = true) }
    }

    private fun go(next: OnboardingStep, completed: OnboardingStep?) {
        val isNew = next !in seenSteps
        if (isNew) seen = if (seen.isEmpty()) next.name else "$seen,${next.name}"
        // Together with the step: the answers of the old one must not come alive while it leaves.
        update {
            it.copy(
                choices = if (next == OnboardingStep.When) choices() else it.choices,
                chosen = null,
                isSaving = false,
                pact = if (next == OnboardingStep.Pact) PactStage.Open else it.pact,
            )
        }
        host.showStep(next, completed)
        val now = path ?: return
        when (next) {
            OnboardingStep.When -> if (isNew) shown(KIND_WHEN)
            OnboardingStep.Morning -> {
                if (isNew) shown(KIND_MORNING)
                writeSample(now.task)
            }
            OnboardingStep.Pact -> if (isNew) {
                host.track(
                    AnalyticsEvents.Onboarding.PACT_SHOWN,
                    mapOf(
                        AnalyticsParams.HAS_TASK_TIME to (now.task.dueAt != null).toString(),
                        AnalyticsParams.HAS_MORNING to now.hasPlan.toString(),
                        AnalyticsParams.SEED to now.task.seed.wire,
                    ),
                )
            }
            else -> Unit
        }
    }

    /**
     * Tells Home what was answered here and what was not, then leaves. A question that was not reached comes there as a
     * card; one that was answered does not come again.
     */
    private suspend fun end(isStepDone: Boolean) {
        val now = path ?: return
        if (ended) return
        ended = true
        // Agreed, refused, or nothing to agree on.
        val isSettled = isStepDone || refused
        val isPlanOn = now.hasPlan && isSettled && !refused
        target?.let { task ->
            val dueAt = now.task.dueAt
            val isOpen = if (dueAt == null) !timeDeclined && canAskTime else !refused && now.permission != PathPermission.Granted
            if (isOpen) {
                // Without a time Home asks for one, with a time only for the permission nobody has asked for here.
                question?.onTaskSaved(task, dueAt, now.task.repeats)
            } else {
                question?.onTaskAnswered(
                    AnsweredTask(
                        target = task,
                        dueAt = dueAt,
                        repeats = now.task.repeats,
                        notified = now.permission == PathPermission.Granted && !refused,
                        timeDeclined = timeDeclined,
                        refused = refused,
                        planMinutes = now.minutes.takeIf { isPlanOn },
                    ),
                )
            }
        }
        if (now.hasPlan && isSettled) question?.onPlanAsked(declined = false)
        // The one-time sheet about reminders would ask what has just been agreed on.
        if (isSettled) activation.onReminderAsked()
        now.task.list?.let { activation.onAiChecklistCreated(it.id) }
        host.onPathEnd(PathEnd(now.task, hasMorning = isPlanOn, isStepDone = isStepDone))
    }

    // ── Tools ────────────────────────────────────────────────────────────────

    private fun choices() = reminderChoices(now(), zone()).toList()

    /** A failure keeps the person on the step, in words. */
    private suspend fun write(context: String, block: suspend () -> Unit): Boolean = try {
        block()
        true
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logger.error(TAG, "$context: ${e.message}", e)
        host.showMessage(Res.string.night_summary_failed)
        false
    }

    private fun update(change: (OnboardingPath) -> OnboardingPath) {
        state.update { ui ->
            val old = ui.path ?: EmptyPath
            ui.copy(path = change(old))
        }
        path?.let(::remember)
    }

    private fun remember(path: OnboardingPath) {
        text = path.task.text
        dueAt = path.task.dueAt ?: NONE
        repeats = path.task.repeats
        path.task.list?.let {
            listId = it.id
            listName = it.name
            listDated = it.dated
        }
        minutes = path.minutes
        morning = path.morning.name
    }

    private fun shown(kind: String) =
        analytics.event(AnalyticsEvents.CaptureQuestion.SHOWN, questionParams(kind))

    private fun answered(kind: String, answer: String) = analytics.event(
        AnalyticsEvents.CaptureQuestion.ANSWERED,
        questionParams(kind) + (AnalyticsEvents.CaptureQuestion.PARAM_ANSWER to answer),
    )

    private fun questionParams(kind: String): Map<String, Any> =
        mapOf(AnalyticsParams.KIND to kind, AnalyticsParams.SURFACE to AnalyticsEvents.CaptureQuestion.SURFACE_ONBOARDING)

    private companion object {
        const val TAG = "OnboardingPath"
        const val NONE = -1L

        /** `source` of `item_reminder_set`. */
        const val SOURCE = "onboarding_question"
        const val KIND_WHEN = AnalyticsEvents.CaptureQuestion.KIND_WHEN
        const val KIND_MORNING = AnalyticsEvents.CaptureQuestion.KIND_MORNING
        const val ANSWER_YES = "yes"
        const val ANSWER_PICKER_CLOSED = "picker_closed"
        const val HOW_BUTTON = "button"
        const val HOW_SKIP = "skip"

        /** The chosen time is seen in the card before the step changes. */
        const val LANDING_MILLIS = 350L
        const val SEAL_MILLIS = 600L
        val EmptyPath = OnboardingPath(PathTask(""))
        val WidgetVariant: Map<String, Any> =
            mapOf(AnalyticsEvents.Widget.PARAM_VARIANT to AnalyticsEvents.Widget.VARIANT_ONBOARDING_REFUSED)
    }
}

internal val PathTask.seed: OnboardingSeed get() = if (list == null) OnboardingSeed.FirstTask else OnboardingSeed.Typed

private fun <T : Any> SavedStateHandle.value(key: String, default: T) = object : ReadWriteProperty<Any?, T> {
    override fun getValue(thisRef: Any?, property: KProperty<*>): T = get<T>(key) ?: default
    override fun setValue(thisRef: Any?, property: KProperty<*>, value: T) = set(key, value)
}
