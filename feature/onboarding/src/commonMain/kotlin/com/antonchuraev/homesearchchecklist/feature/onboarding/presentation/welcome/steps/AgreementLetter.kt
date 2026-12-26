package com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.steps

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.onboarding_pact_every_morning
import aichecklists.core.designsystem.generated.resources.onboarding_pact_list
import aichecklists.core.designsystem.generated.resources.onboarding_pact_name
import aichecklists.core.designsystem.generated.resources.onboarding_pact_plan
import aichecklists.core.designsystem.generated.resources.onboarding_pact_plan_alone
import aichecklists.core.designsystem.generated.resources.onboarding_pact_promise
import aichecklists.core.designsystem.generated.resources.onboarding_pact_promise_both
import aichecklists.core.designsystem.generated.resources.onboarding_pact_promise_task
import aichecklists.core.designsystem.generated.resources.onboarding_pact_task
import aichecklists.core.designsystem.generated.resources.onboarding_pact_task_value
import aichecklists.core.designsystem.generated.resources.onboarding_pact_you
import aichecklists.core.designsystem.generated.resources.reminder_when_date
import aichecklists.core.designsystem.generated.resources.reminder_when_today
import aichecklists.core.designsystem.generated.resources.reminder_when_tomorrow
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp as lerpFloat
import com.antonchuraev.homesearchchecklist.desingsystem.illustrations.GistiSeal
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapeTokens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTilePalette
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalIsDarkTheme
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.dayPart
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.resolveDueLabel
import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.ReminderDay
import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.reminderDay
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.FilledSentence
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.OnboardingPath
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.PathTask
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.clockAt
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.clockOf
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.fillSentence
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.fitName
import org.jetbrains.compose.resources.stringResource

/**
 * The agreement: a letter with the person's own answers inside its sentences (screen 4). A sentence they said no to
 * is not there; the first and the last line always are.
 *
 * @param clock milliseconds since "Deal": 0 before it, [AGREED_MILLIS] when everything has landed.
 */
@Composable
internal fun AgreementLetter(path: OnboardingPath, nowMillis: Long, clock: () -> Float, next: String?, form: StageForm) {
    // Where the lower corner may be out of sight the seal sits on the upper edge, in the room the cloud would take.
    val sealsOnTop = form.isLarge || form.isTight
    val side = if (form.isTight) 16.dp else 22.dp
    Box(Modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(AppSurface.card(), AppShapeTokens.HeaderCard)
                .padding(start = side, end = side, top = 24.dp, bottom = 18.dp)
                // One text for a screen reader, not five.
                .semantics(mergeDescendants = true) {},
            verticalArrangement = Arrangement.spacedBy(if (form.isTight) 6.dp else 10.dp),
        ) {
            Text(stringResource(Res.string.onboarding_pact_you), style = letterStyle(form.isTight), color = MaterialTheme.colorScheme.onSurface)
            val hasTasks = path.task.dueAt != null
            if (hasTasks) TaskSentence(path.task, nowMillis, clock, form.isTight)
            if (path.hasPlan) {
                Sentence(
                    template = stringResource(if (hasTasks) Res.string.onboarding_pact_plan else Res.string.onboarding_pact_plan_alone, MARK_A),
                    values = listOf(stringResource(Res.string.onboarding_pact_every_morning, clockOf(path.minutes))),
                    progress = { valueProgress(clock(), if (hasTasks) 1 else 0) },
                    isTight = form.isTight,
                )
            }
            Text(
                // Only what is promised above, and where that very thing is changed.
                text = stringResource(
                    when {
                        !path.hasPlan -> Res.string.onboarding_pact_promise_task
                        hasTasks -> Res.string.onboarding_pact_promise_both
                        else -> Res.string.onboarding_pact_promise
                    },
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                // The seal has the corner.
                modifier = Modifier.padding(top = AppDimens.SpacingXs, end = if (sealsOnTop) 0.dp else 40.dp),
            )
            if (next != null) {
                Text(next, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Icon(
            imageVector = GistiSeal,
            contentDescription = null,
            tint = Color.Unspecified,
            modifier = Modifier
                .align(if (sealsOnTop) Alignment.TopEnd else Alignment.BottomEnd)
                .offset(x = if (sealsOnTop) (-12).dp else (-4).dp, y = if (sealsOnTop) (-24).dp else 12.dp)
                .size(if (sealsOnTop) 48.dp else 80.dp)
                .graphicsLayer {
                    val share = ((clock() - SEAL_FROM) / (SEAL_TO - SEAL_FROM)).coerceIn(0f, 1f)
                    alpha = (share * 3f).coerceAtMost(1f)
                    scaleX = lerpFloat(1.4f, 1f, share)
                    scaleY = scaleX
                    rotationZ = -8f * share
                },
        )
    }
}

@Composable
private fun TaskSentence(task: PathTask, nowMillis: Long, clock: () -> Float, isTight: Boolean) {
    val progress = { valueProgress(clock(), 0) }
    val list = task.list
    if (list == null) {
        val name = stringResource(Res.string.onboarding_pact_task_value, MARK_B, whenOf(task, nowMillis))
        Sentence(stringResource(Res.string.onboarding_pact_task, MARK_A), listOf(name), progress, isTight, name = task.text)
    } else {
        val name = stringResource(Res.string.onboarding_pact_name, MARK_B)
        Sentence(stringResource(Res.string.onboarding_pact_list, MARK_A, MARK_C), listOf(list.dated.toString(), name), progress, isTight, name = list.name)
    }
}

/** "today at 19:00", in the middle of a sentence. */
@Composable
private fun whenOf(task: PathTask, nowMillis: Long): String {
    val at = task.dueAt ?: return ""
    val time = clockAt(at)
    return when (reminderDay(at, nowMillis)) {
        ReminderDay.Today -> stringResource(Res.string.reminder_when_today, time)
        ReminderDay.Tomorrow -> stringResource(Res.string.reminder_when_tomorrow, time)
        is ReminderDay.On -> {
            val day = resolveDueLabel(reminderAt = at, repeatRule = null, nowMillis = nowMillis)?.form?.dayPart()
            if (day == null) time else stringResource(Res.string.reminder_when_date, day, time)
        }
    }
}

/**
 * One sentence with the person's [values] in it: bold and blue, and after "Deal" underlined in gold.
 *
 * @param name stands at [MARK_B] inside a value, cut so that it takes two lines at most.
 */
@Composable
private fun Sentence(template: String, values: List<String>, progress: () -> Float, isTight: Boolean, name: String = "") = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val style = letterStyle(isTight)
    val measurer = rememberTextMeasurer()
    val width = constraints.maxWidth
    val sentence = remember(template, values, name, style, width) {
        fun filled(name: String) = fillSentence(template, listOf(MARK_A, MARK_C), values.map { it.replace(MARK_B, name) })
        val shown = if (name.isEmpty()) "" else fitName(name) { candidate ->
            val text = filled(candidate)
            // To the closing quote, which must not stand on a line of its own.
            val layout = measurer.measure(text.annotated(Color.Black), style, constraints = Constraints(maxWidth = width))
            val from = text.text.indexOf(candidate)
            layout.getLineForOffset(from + candidate.length) - layout.getLineForOffset(from) < NAME_LINES
        }
        filled(shown)
    }
    val done = progress()
    val color = lerp(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onSurface, done)
    val gold = AppTilePalette.Sun.copy(alpha = if (LocalIsDarkTheme.current) GOLD_DARK else GOLD_LIGHT)
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        text = sentence.annotated(color),
        style = style,
        color = MaterialTheme.colorScheme.onSurface,
        onTextLayout = { layout = it },
        modifier = Modifier.drawBehind { layout?.let { drawUnderline(it, sentence.values, done, gold) } },
    )
}

private fun FilledSentence.annotated(color: Color): AnnotatedString = buildAnnotatedString {
    append(text)
    values.forEach { addStyle(SpanStyle(color = color, fontWeight = FontWeight.Bold), it.first, it.last + 1) }
}

/** The stroke runs through the lines of [values] as one, from the first letter to the last. */
private fun DrawScope.drawUnderline(layout: TextLayoutResult, values: List<IntRange>, share: Float, color: Color) {
    if (share <= 0f || layout.layoutInput.text.length <= (values.lastOrNull()?.last ?: return)) return
    val pieces = values.sortedBy { it.first }.flatMap { value ->
        (layout.getLineForOffset(value.first)..layout.getLineForOffset(value.last)).map { line ->
            val first = maxOf(value.first, layout.getLineStart(line))
            val last = minOf(value.last, layout.getLineEnd(line, visibleEnd = true) - 1)
            Triple(line, layout.getBoundingBox(first).left, layout.getBoundingBox(maxOf(first, last)).right)
        }
    }
    var left = pieces.sumOf { (it.third - it.second).toDouble() }.toFloat() * share
    pieces.forEach { (line, from, to) ->
        val run = minOf(left, to - from)
        if (run <= 0f) return
        val base = layout.getLineBaseline(line)
        drawRect(color, Offset(from, base - 4.dp.toPx()), Size(run, 8.dp.toPx()))
        left -= run
    }
}

@Composable
private fun letterStyle(isTight: Boolean): TextStyle = MaterialTheme.typography.titleLarge.let {
    if (isTight) it.copy(fontWeight = FontWeight.Medium, fontSize = 18.sp, lineHeight = 24.sp) else it.copy(fontWeight = FontWeight.Medium)
}

/** The values are underlined one after another. */
private fun valueProgress(clock: Float, index: Int): Float =
    ((clock - VALUE_STEP * (index + 1)) / VALUE_RUN).coerceIn(0f, 1f)

/** "Deal" to the Android dialog. */
internal const val AGREED_MILLIS = 600
private const val VALUE_STEP = 120f
private const val VALUE_RUN = 180f
private const val SEAL_FROM = 300f
private const val SEAL_TO = 480f
private const val NAME_LINES = 2
private const val GOLD_LIGHT = 0.5f
private const val GOLD_DARK = 0.35f

/** Stand in a translated sentence where a value goes; no text has them. */
private const val MARK_A = "\uE000"
private const val MARK_B = "\uE001"
private const val MARK_C = "\uE002"
