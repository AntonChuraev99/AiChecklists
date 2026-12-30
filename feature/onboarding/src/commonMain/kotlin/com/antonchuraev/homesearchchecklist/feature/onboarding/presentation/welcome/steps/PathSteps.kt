package com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.steps

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.onboarding_pact_done
import aichecklists.core.designsystem.generated.resources.onboarding_pact_next
import aichecklists.core.designsystem.generated.resources.onboarding_pact_no
import aichecklists.core.designsystem.generated.resources.onboarding_pact_title
import aichecklists.core.designsystem.generated.resources.onboarding_pact_yes
import aichecklists.core.designsystem.generated.resources.onboarding_widget_add
import aichecklists.core.designsystem.generated.resources.onboarding_widget_body
import aichecklists.core.designsystem.generated.resources.onboarding_widget_title
import aichecklists.core.designsystem.generated.resources.plan_question_line
import aichecklists.core.designsystem.generated.resources.plan_question_title
import aichecklists.core.designsystem.generated.resources.plan_question_yes
import aichecklists.core.designsystem.generated.resources.question_no_need
import aichecklists.core.designsystem.generated.resources.question_other_time
import aichecklists.core.designsystem.generated.resources.question_when_title
import aichecklists.core.designsystem.generated.resources.voice_call_perm_open_settings
import aichecklists.core.designsystem.generated.resources.widget_promo_skip
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppTimeDialog
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiCloudMood
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppMotion
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.ReminderTimePicker
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.MorningChoice
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.OnboardingIntent
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.OnboardingNotifications
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.OnboardingPath
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.OnboardingPathSlots
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.OnboardingStep
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.OnboardingUiState
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.OnboardingWindow
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.PactStage
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.PathIntent
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.PathPermission
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.PathPicker
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.WhenAnswer
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.clockOf
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.components.PathTopBar
import kotlin.time.Clock
import org.jetbrains.compose.resources.stringResource

/**
 * Screens 2-5 of the onboarding: when to remind, the plan in the morning, the agreement, the widget. One surface, so
 * the bar and the cloud stay in place while the steps change.
 */
@Composable
internal fun PathSteps(
    state: OnboardingUiState,
    onIntent: (OnboardingIntent) -> Unit,
    window: OnboardingWindow,
    slots: OnboardingPathSlots,
    nowMillis: Long,
) {
    val path = state.path ?: return
    val step = state.step.takeIf { it.isPath } ?: return
    val send: (PathIntent) -> Unit = { onIntent(OnboardingIntent.OnPath(it)) }
    val form = stageForm(window)
    val agreed = path.pact == PactStage.Agreed
    val reduced = LocalReducedMotion.current
    val clock = remember { Animatable(if (agreed && reduced) AGREED_MILLIS.toFloat() else 0f) }
    LaunchedEffect(agreed) {
        when {
            !agreed -> clock.snapTo(0f)
            reduced -> clock.snapTo(AGREED_MILLIS.toFloat())
            else -> clock.animateTo(AGREED_MILLIS.toFloat(), tween(AGREED_MILLIS, easing = LinearEasing))
        }
    }
    val notifications = rememberPathNotifications(path, slots, send)
    PathPickers(path, slots, send)

    // The answers go dead only while one is being stored; after "Deal" the letter is what moves.
    val enabled = !path.isSaving && !path.isPinning
    val next = stringResource(Res.string.onboarding_pact_next).takeIf { path.permission == PathPermission.CanAsk && !agreed }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal)),
    ) {
        PathTopBar(
            segment = if (step == OnboardingStep.Widget) 0 else step.index - 1,
            enabled = enabled,
            onBack = { onIntent(OnboardingIntent.OnBack) },
            onSkip = { onIntent(OnboardingIntent.OnSkip) },
        )
        OnboardingStage(
            form = form,
            mood = when {
                agreed -> GistiCloudMood.Happy
                step == OnboardingStep.When || step == OnboardingStep.Pact -> GistiCloudMood.Listen
                else -> GistiCloudMood.Idle
            },
            cloudWidth = form.cloudWidth(step),
            cloudUp = agreed,
            title = {
                StepSwap(step, alignment = Alignment.Center) { shown ->
                    StageTitle(
                        text = titleOf(shown, path, agreed),
                        line = when (shown) {
                            OnboardingStep.Morning -> stringResource(Res.string.plan_question_line)
                            OnboardingStep.Widget -> stringResource(Res.string.onboarding_widget_body)
                            else -> null
                        },
                        form = form,
                        isAnnounced = shown == OnboardingStep.Pact && agreed,
                    )
                }
            },
            content = {
                StepSwap(step) { shown ->
                    val live = enabled && shown == step
                    when (shown) {
                        OnboardingStep.When -> WhenObject(path, live && path.chosen == null, form) { send(PathIntent.OnWhen(it)) }
                        OnboardingStep.Morning -> MorningObject(path, hasSky = !form.isLarge)
                        OnboardingStep.Pact -> AgreementLetter(path, nowMillis, clock::value, next.takeIf { form.isHuge }, form)
                        else -> WidgetScene(slots.widget)
                    }
                }
            },
            answers = {
                StepSwap(step, moves = false, alignment = Alignment.BottomCenter) { shown ->
                    PathAnswers(shown, path, enabled && shown == step, form, next.takeUnless { form.isHuge }, { notifications?.open?.invoke() }, send)
                }
            },
        )
    }
}

@Composable
private fun titleOf(step: OnboardingStep, path: OnboardingPath, agreed: Boolean): String = when (step) {
    OnboardingStep.When -> stringResource(Res.string.question_when_title)
    OnboardingStep.Morning -> stringResource(Res.string.plan_question_title, clockOf(path.minutes))
    OnboardingStep.Pact -> stringResource(if (agreed) Res.string.onboarding_pact_done else Res.string.onboarding_pact_title)
    else -> stringResource(Res.string.onboarding_widget_title)
}

@Composable
private fun PathAnswers(
    step: OnboardingStep,
    path: OnboardingPath,
    enabled: Boolean,
    form: StageForm,
    next: String?,
    openSettings: () -> Unit,
    send: (PathIntent) -> Unit,
) = AnswerColumn {
    val haptic = LocalHapticFeedback.current
    val otherTime = stringResource(Res.string.question_other_time)
    val noNeed = stringResource(Res.string.question_no_need)
    when (step) {
        OnboardingStep.When -> {
            QuietAnswer(otherTime, enabled, "onboarding_when_other") { send(PathIntent.OnWhen(WhenAnswer.OtherTime)) }
            TextAnswer(noNeed, enabled, "onboarding_when_no") { send(PathIntent.OnWhen(WhenAnswer.NoNeed)) }
        }
        OnboardingStep.Morning -> {
            MainAnswer(stringResource(Res.string.plan_question_yes, clockOf(path.minutes)), enabled, "onboarding_morning_yes") {
                send(PathIntent.OnMorning(MorningChoice.Yes))
            }
            AnswerPair(
                first = otherTime,
                second = noNeed,
                isStacked = form.isLarge,
                firstAnswer = { QuietAnswer(otherTime, enabled, "onboarding_morning_other", it) { send(PathIntent.OnMorning(MorningChoice.OtherTime)) } },
                secondAnswer = { TextAnswer(noNeed, enabled, "onboarding_morning_no", it) { send(PathIntent.OnMorning(MorningChoice.NoNeed)) } },
            )
        }
        OnboardingStep.Pact -> {
            val agreed = path.pact == PactStage.Agreed
            val rest by animateFloatAsState(if (agreed) 0f else 1f, AppMotion.effectsFast)
            if (next != null) {
                Text(
                    text = next,
                    style = MaterialTheme.typography.bodyMedium.copy(lineBreak = LineBreak.Heading),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = AppDimens.SpacingXl),
                )
            }
            MainAnswer(stringResource(Res.string.onboarding_pact_yes), enabled, "onboarding_pact_yes", checked = agreed) {
                if (!agreed) haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                send(PathIntent.OnDeal)
            }
            TextAnswer(
                stringResource(Res.string.onboarding_pact_no),
                enabled && !agreed,
                "onboarding_pact_no",
                Modifier.fillMaxWidth().graphicsLayer { alpha = rest },
            ) { send(PathIntent.OnWithoutNotifications) }
        }
        else -> {
            MainAnswer(stringResource(Res.string.onboarding_widget_add), enabled, "onboarding_widget_add") { send(PathIntent.OnAddWidget) }
            if (path.permission == PathPermission.Blocked) {
                QuietAnswer(stringResource(Res.string.voice_call_perm_open_settings), enabled, "onboarding_widget_settings") {
                    send(PathIntent.OnOpenSettings)
                    openSettings()
                }
            }
            TextAnswer(stringResource(Res.string.widget_promo_skip), enabled, "onboarding_widget_no") { send(PathIntent.OnNotNow) }
        }
    }
}

/** What the system says about notifications, read on every return to the app, and its dialog when it is due. */
@Composable
private fun rememberPathNotifications(path: OnboardingPath, slots: OnboardingPathSlots, send: (PathIntent) -> Unit): OnboardingNotifications? {
    val notifications = slots.notifications { granted, permanentlyDenied -> send(PathIntent.OnDialogResult(granted, permanentlyDenied)) }
    LifecycleResumeEffect(Unit) {
        notifications?.let { send(PathIntent.OnPermission(it.state())) }
        onPauseOrDispose {}
    }
    LaunchedEffect(path.isDialogDue) {
        if (path.isDialogDue && notifications != null) {
            send(PathIntent.OnDialogOpened)
            notifications.open()
        }
    }
    return notifications
}

@Composable
private fun PathPickers(path: OnboardingPath, slots: OnboardingPathSlots, send: (PathIntent) -> Unit) {
    when (path.picker) {
        PathPicker.When -> ReminderTimePicker(
            // A time that has passed keeps the picker, which says so itself.
            onPicked = { at -> (at > Clock.System.now().toEpochMilliseconds()).also { if (it) send(PathIntent.OnTimePicked(at)) } },
            onDismiss = { send(PathIntent.OnPickerClosed) },
        )
        PathPicker.Morning -> AppTimeDialog(
            minutes = path.minutes,
            onDismiss = { send(PathIntent.OnPickerClosed) },
            onPicked = { send(PathIntent.OnMinutesPicked(it)) },
        )
        null -> Unit
    }
    if (path.isManualOpen) slots.widgetByHand { send(PathIntent.OnManualClosed) }
}
