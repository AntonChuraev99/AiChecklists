package com.antonchuraev.homesearchchecklist.feature.home.presentation.question

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.next_task_later
import aichecklists.core.designsystem.generated.resources.question_answer_a11y
import aichecklists.core.designsystem.generated.resources.question_no_need
import aichecklists.core.designsystem.generated.resources.question_other_time
import aichecklists.core.designsystem.generated.resources.question_other_time_a11y
import aichecklists.core.designsystem.generated.resources.question_when_title
import aichecklists.core.designsystem.generated.resources.reminder_when_today
import aichecklists.core.designsystem.generated.resources.reminder_when_tomorrow
import aichecklists.core.designsystem.generated.resources.smart_add_chip_today
import aichecklists.core.designsystem.generated.resources.smart_add_chip_tomorrow
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppMotion
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.antonchuraev.homesearchchecklist.feature.home.presentation.components.CaptureQuestionCard
import com.antonchuraev.homesearchchecklist.feature.home.presentation.components.QuestionOption
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.TodayViewModel
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

/**
 * What a page of the Home tab needs to show the question. One value: a host that has the question has its answers too.
 *
 * @property busy see [CaptureQuestionState.busy].
 * @property pickerOpen the picker is over the page: the dock's keyboard goes down for it.
 * @property quietStart see [CaptureQuestionHolder.firstDay].
 */
@Immutable
data class CaptureQuestionSlot(
    val question: CaptureQuestionUi?,
    val busy: Boolean,
    val pickerOpen: Boolean,
    val quietStart: Boolean,
    val onAnswer: (CaptureQuestionAnswer, CaptureQuestionSurface) -> Unit,
    val onShown: (Long, CaptureQuestionSurface) -> Unit,
)

/**
 * The question to draw now: [question] once its task has had a moment to be seen in the list. After a rotation it is
 * there at once.
 */
@Composable
internal fun rememberSettledQuestion(question: CaptureQuestionUi?): CaptureQuestionUi? {
    var settled by rememberSaveable { mutableLongStateOf(0L) }
    LaunchedEffect(question?.id) {
        if (question == null || settled == question.id) return@LaunchedEffect
        delay(TASK_FIRST_MILLIS)
        settled = question.id
    }
    return question?.takeIf { it.id == settled }
}

/**
 * The card with its coming and going. Takes no room while there is no [question].
 *
 * @param reservePx set to what the card covers of the page, its gap below included; null inside the dock, which grows.
 */
@Composable
internal fun CaptureQuestionPlace(
    question: CaptureQuestionUi?,
    slot: CaptureQuestionSlot,
    surface: CaptureQuestionSurface,
    modifier: Modifier = Modifier,
    reservePx: MutableIntState? = null,
) {
    // The one that is leaving still has to be drawn.
    var last by remember { mutableStateOf(question) }
    val drawn = question ?: last
    SideEffect { if (question != null) last = question }
    LaunchedEffect(question?.id, surface) { if (question != null) slot.onShown(question.id, surface) }

    var heightPx by remember { mutableIntStateOf(0) }
    if (reservePx != null) {
        val gapPx = with(LocalDensity.current) { CaptureQuestionGap.roundToPx() }
        val reserve = if (question != null && heightPx > 0) heightPx + gapPx else 0
        SideEffect { reservePx.intValue = reserve }
        DisposableEffect(reservePx) { onDispose { reservePx.intValue = 0 } }
    }
    val floating = surface != CaptureQuestionSurface.Dock
    val (enter, exit) = questionMotion(clip = !floating) // a clip would cut the shadow
    AnimatedVisibility(visible = question != null, enter = enter, exit = exit, modifier = modifier) {
        if (drawn != null) {
            WhenQuestionCard(
                question = drawn,
                // A tap on the card that is already leaving answers nothing: the holder has no question then.
                onAnswer = { slot.onAnswer(it, surface) },
                floating = floating,
                modifier = Modifier.widthIn(max = CaptureQuestionMaxWidth).onSizeChanged { heightPx = it.height },
            )
        }
    }
}

/** The card grows from below and pushes what is above it; what leaves is quicker than what comes. */
@Composable
internal fun questionMotion(clip: Boolean = true): Pair<EnterTransition, ExitTransition> {
    val short = tween<Float>(AppMotion.ReducedMotionMillis)
    return if (LocalReducedMotion.current) {
        fadeIn(short) to fadeOut(short)
    } else {
        val enter = fadeIn(AppMotion.effectsDefault) + expandVertically(AppMotion.spatialDefaultAs<IntSize>(), Alignment.Bottom, clip)
        val exit = fadeOut(AppMotion.effectsFastTween()) + shrinkVertically(AppMotion.spatialFastAs<IntSize>(), Alignment.Bottom, clip)
        enter to exit
    }
}

/** "When should I remind you?" */
@Composable
internal fun WhenQuestionCard(question: CaptureQuestionUi, onAnswer: (CaptureQuestionAnswer) -> Unit, modifier: Modifier = Modifier, floating: Boolean = false) {
    val other = stringResource(Res.string.question_other_time)
    CaptureQuestionCard(
        title = stringResource(Res.string.question_when_title),
        caption = question.task.text,
        options = listOf(
            question.first.option(question.task.text, "capture_question_first") { onAnswer(CaptureQuestionAnswer.First) },
            question.second.option(question.task.text, "capture_question_second") { onAnswer(CaptureQuestionAnswer.Second) },
            QuestionOption(
                label = other,
                detail = null,
                description = stringResource(Res.string.question_other_time_a11y, question.task.text),
                tag = "capture_question_other",
                onClick = { onAnswer(CaptureQuestionAnswer.OtherTime) },
            ),
        ),
        wayOut = stringResource(Res.string.question_no_need),
        onWayOut = { onAnswer(CaptureQuestionAnswer.NoNeed) },
        enabled = !question.saving,
        floating = floating,
        modifier = modifier,
    )
}

@Composable
private fun ReminderChoice.option(task: String, tag: String, onClick: () -> Unit): QuestionOption {
    val time = TodayViewModel.formatTime(at)
    val spoken = when (day) {
        ReminderChoiceDay.Today -> stringResource(Res.string.reminder_when_today, time)
        ReminderChoiceDay.Tomorrow -> stringResource(Res.string.reminder_when_tomorrow, time)
        ReminderChoiceDay.InOneHour -> "${stringResource(Res.string.next_task_later)}, $time"
    }
    return QuestionOption(
        label = stringResource(
            when (day) {
                ReminderChoiceDay.Today -> Res.string.smart_add_chip_today
                ReminderChoiceDay.Tomorrow -> Res.string.smart_add_chip_tomorrow
                ReminderChoiceDay.InOneHour -> Res.string.next_task_later
            },
        ),
        detail = time,
        description = stringResource(Res.string.question_answer_a11y, spoken, task),
        tag = tag,
        onClick = onClick,
    )
}

/** Between the card and the field or the plate under it. */
internal val CaptureQuestionGap: Dp = 10.dp
private val CaptureQuestionMaxWidth = 480.dp
private const val TASK_FIRST_MILLIS = 200L
