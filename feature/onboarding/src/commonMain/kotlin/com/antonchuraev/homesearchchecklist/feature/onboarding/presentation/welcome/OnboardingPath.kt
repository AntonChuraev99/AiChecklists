package com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import com.antonchuraev.homesearchchecklist.core.datastore.api.MorningSummaryMessage
import com.antonchuraev.homesearchchecklist.core.datastore.api.MorningSummaryRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.MorningSummarySample
import com.antonchuraev.homesearchchecklist.core.datastore.api.WidgetOfferGate
import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.ReminderChoice

/*
 * What follows the first task (docs/designs/onboarding-best-2026-12-26/SPEC.md §3, screens 2-5): when to remind,
 * the plan in the morning, the agreement, and the widget for someone who wants no notifications.
 *
 * The task is stored before the first question and its time before the Android dialog, so nothing is lost
 * whatever happens here. The dialog opens only after "Deal", once.
 */

/** What the questions are about: one task, or the list the AI has made. */
@Immutable
data class PathTask(
    /** The task's text; of a list, its first dated task, which stands in the sample. */
    val text: String,
    val dueAt: Long? = null,
    val repeats: Boolean = false,
    val list: PathList? = null,
)

/** @property dated how many of its tasks have a date: only they ring. */
@Immutable
data class PathList(val id: Long, val name: String, val dated: Int)

enum class WhenAnswer(val wire: String) {
    First("first"),
    Second("second"),
    OtherTime("other_time"),
    NoNeed("no_need"),
}

enum class MorningChoice { Yes, OtherTime, NoNeed }

/** "Send your plan at 8:00?" */
enum class MorningDecision {
    Open,
    Yes,
    No,

    /** It is on since before (a reinstall), or there is nothing to deliver it: not asked. */
    NotAsked,
}

/** Whether a notification can reach the person now. */
enum class PathPermission {
    Granted,

    /** The Android dialog can still come up. */
    CanAsk,

    /** Only the system settings can change it. */
    Blocked,
}

/** The agreement on screen. */
enum class PactStage {
    Open,

    /** "Deal" was tapped: the seal lands, then the dialog. */
    Agreed,
}

enum class PathPicker { When, Morning }

/**
 * @property choices the two times offered on [OnboardingStep.When].
 * @property chosen the answer on its way to the store and into the card.
 * @property minutes the plan's time from midnight.
 * @property sample the morning notification as it would come; null until it is written.
 * @property isSaving an answer is being stored: the others do not take a tap.
 * @property isDialogDue the screen is to open the Android dialog now.
 * @property isPinning the launcher is asking about the widget.
 * @property isManualOpen this launcher takes no widget from an app: how to add it by hand.
 */
@Immutable
data class OnboardingPath(
    val task: PathTask,
    val choices: List<ReminderChoice> = emptyList(),
    val chosen: WhenAnswer? = null,
    val minutes: Int = MorningSummaryRepository.DEFAULT_TIME_MINUTES,
    val morning: MorningDecision = MorningDecision.Open,
    val sample: MorningSummaryMessage? = null,
    val permission: PathPermission = PathPermission.CanAsk,
    val pact: PactStage = PactStage.Open,
    val picker: PathPicker? = null,
    val isSaving: Boolean = false,
    val isDialogDue: Boolean = false,
    val isPinning: Boolean = false,
    val isManualOpen: Boolean = false,
) {
    /** An answer has been taken: the rest wait for the step to change. */
    val isBusy: Boolean get() = isSaving || pact != PactStage.Open || isPinning

    val hasPlan: Boolean get() = morning == MorningDecision.Yes
}

sealed interface PathIntent {
    data class OnWhen(val answer: WhenAnswer) : PathIntent
    data class OnTimePicked(val at: Long) : PathIntent
    data class OnMorning(val choice: MorningChoice) : PathIntent
    data class OnMinutesPicked(val minutes: Int) : PathIntent
    data object OnPickerClosed : PathIntent
    data object OnDeal : PathIntent
    data object OnWithoutNotifications : PathIntent

    /** Read by the screen when it appears and on every return to it. */
    data class OnPermission(val permission: PathPermission) : PathIntent

    /** [OnboardingPath.isDialogDue] is taken: the dialog opens in the same moment. */
    data object OnDialogOpened : PathIntent
    data class OnDialogResult(val granted: Boolean, val permanentlyDenied: Boolean) : PathIntent
    data object OnAddWidget : PathIntent
    data object OnManualClosed : PathIntent

    /** The system settings are being opened from the widget screen. */
    data object OnOpenSettings : PathIntent
    data object OnNotNow : PathIntent
}

// ── Rules ────────────────────────────────────────────────────────────────────

/** @property canAskTime a reminder still fits under the free limit. */
internal data class PathFacts(val hasTime: Boolean, val canAskTime: Boolean, val morning: MorningDecision)

/** The step after [from]; null as [from] = the first one, null as the answer = there is nothing left to ask. */
internal fun nextPathStep(from: OnboardingStep?, facts: PathFacts): OnboardingStep? = when (from) {
    null -> if (!facts.hasTime && facts.canAskTime) OnboardingStep.When else nextPathStep(OnboardingStep.When, facts)
    OnboardingStep.When ->
        if (facts.morning != MorningDecision.NotAsked) OnboardingStep.Morning else nextPathStep(OnboardingStep.Morning, facts)
    OnboardingStep.Morning ->
        // Two "No need": there is nothing to agree on.
        if (facts.hasTime || facts.morning == MorningDecision.Yes) OnboardingStep.Pact else null
    else -> null
}

/** Where Back leads among the steps already [seen]; null = out, the task being saved. */
internal fun previousPathStep(from: OnboardingStep, seen: Set<OnboardingStep>): OnboardingStep? = when (from) {
    OnboardingStep.Pact -> listOf(OnboardingStep.Morning, OnboardingStep.When).firstOrNull { it in seen }
    OnboardingStep.Morning -> OnboardingStep.When.takeIf { it in seen }
    else -> null
}

internal enum class PactAnswer { Deal, DialogAllowed, DialogRefused, WithoutNotifications, BackFromSettings, Skip }

/**
 * What the answer to "Do we have a deal?" comes to (SPEC §3, the table under the signature moment).
 *
 * @property switchesOn the plan goes on and the times ring.
 */
internal enum class PactOutcome(val switchesOn: Boolean) {
    AskAndroid(false),
    HomeWithReminders(true),
    Widget(false),
    HomeWithout(false),

    /** Nothing has changed in the settings. */
    Stay(false),
}

/** @param asked the Android dialog has been up in this onboarding: it does not come twice. */
internal fun pactOutcome(answer: PactAnswer, permission: PathPermission, asked: Boolean): PactOutcome = when (answer) {
    PactAnswer.Deal -> when (permission) {
        PathPermission.Granted -> PactOutcome.HomeWithReminders
        PathPermission.CanAsk -> if (asked) PactOutcome.Widget else PactOutcome.AskAndroid
        PathPermission.Blocked -> PactOutcome.Widget
    }
    PactAnswer.DialogAllowed -> PactOutcome.HomeWithReminders
    PactAnswer.DialogRefused, PactAnswer.WithoutNotifications -> PactOutcome.Widget
    PactAnswer.BackFromSettings ->
        if (permission == PathPermission.Granted) PactOutcome.HomeWithReminders else PactOutcome.Stay
    PactAnswer.Skip -> PactOutcome.HomeWithout
}

// ── Ports ────────────────────────────────────────────────────────────────────

/** The launcher's side of "Add widget". The implementation is the app's: this module does not know the widgets. */
interface OnboardingWidget {
    /** Widgets exist here and none of ours is on the phone screen yet. */
    suspend fun isWanted(): Boolean

    /** Returns when the launcher's sheet has closed, whatever the answer. False = it cannot be asked from an app. */
    suspend fun pin(): Boolean
}

/** What the steps after the first task need. Not bound = the platform has no notifications and they do not exist. */
class OnboardingPathPorts(
    val summary: MorningSummaryRepository,
    val sample: MorningSummarySample?,
    val widget: OnboardingWidget,
    val widgetGate: WidgetOfferGate,
    val areNotificationsEnabled: () -> Boolean,
)

/** The system's side of the permission. [open] shows the dialog, or the settings when it is [PathPermission.Blocked]. */
class OnboardingNotifications(val state: () -> PathPermission, val open: () -> Unit)

/** The pieces of the screens that belong to modules this one does not know. */
@Immutable
class OnboardingPathSlots(
    val notifications: @Composable (onResult: (granted: Boolean, permanentlyDenied: Boolean) -> Unit) -> OnboardingNotifications?,
    /** The widget with the person's own tasks, as the phone screen would show it. */
    val widget: @Composable (Modifier) -> Unit,
    /** How to add the widget by hand. */
    val widgetByHand: @Composable (onDismiss: () -> Unit) -> Unit,
) {
    companion object {
        /** Where there are neither notifications nor widgets. */
        val None = OnboardingPathSlots(notifications = { null }, widget = {}, widgetByHand = {})
    }
}
