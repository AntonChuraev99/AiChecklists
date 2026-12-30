package com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.steps

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.question_answer_a11y
import aichecklists.core.designsystem.generated.resources.reminder_in_one_hour
import aichecklists.core.designsystem.generated.resources.reminder_when_today
import aichecklists.core.designsystem.generated.resources.reminder_when_tomorrow
import aichecklists.core.designsystem.generated.resources.smart_add_chip_today
import aichecklists.core.designsystem.generated.resources.smart_add_chip_tomorrow
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp as lerpFloat
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppRoundCheckbox
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppMotion
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapeTokens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTileColors
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTilePalette
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.ReminderChoice
import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.ReminderChoiceDay
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.OnboardingPath
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.WhenAnswer
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.clockAt
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource

/** Their task, an empty place for its time, and the two times to choose from (screen 2). */
@Composable
internal fun WhenObject(path: OnboardingPath, enabled: Boolean, form: StageForm, onAnswer: (WhenAnswer) -> Unit) {
    val chosen = path.chosen?.ordinal?.takeIf { it < path.choices.size }
    val reduced = LocalReducedMotion.current
    val flight = remember { Animatable(0f) }
    LaunchedEffect(chosen) {
        if (chosen == null || reduced) flight.snapTo(if (chosen == null) 0f else 1f) else flight.animateTo(1f, AppMotion.spatialDefault)
    }
    var root by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var place by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val tiles = remember { arrayOfNulls<LayoutCoordinates>(2) }
    val haptic = LocalHapticFeedback.current

    Box(Modifier.fillMaxWidth().onGloballyPositioned { root = it }) {
        Column {
            val landed = chosen == null || flight.value >= 1f
            val at = chosen?.let { path.choices[it].at } ?: path.task.dueAt
            TaskCard(path.task.text, form.isLarge, time = at?.takeIf { landed }?.let { clockAt(it) }, onPlaced = { place = it })
            Spacer(Modifier.height(if (form.isTight) AppDimens.SpacingLg else 48.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSm)) {
                path.choices.forEachIndexed { i, choice ->
                    TimeTile(
                        choice = choice,
                        task = path.task.text,
                        enabled = enabled,
                        isChosen = chosen == i,
                        isOther = chosen != null && chosen != i,
                        onTimePlaced = { tiles[i] = it },
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                            onAnswer(WhenAnswer.entries[i])
                        },
                        modifier = Modifier.weight(1f).testTag("onboarding_when_${WhenAnswer.entries[i].wire}"),
                    )
                }
            }
        }
        if (chosen != null && !reduced && flight.value < 1f) {
            FlyingTime(clockAt(path.choices[chosen].at), flight.value, root, tiles[chosen], place)
        }
    }
}

/** The time on its way from the tile into the task's empty place. */
@Composable
private fun FlyingTime(text: String, share: Float, root: LayoutCoordinates?, from: LayoutCoordinates?, to: LayoutCoordinates?) {
    if (root?.isAttached != true || from?.isAttached != true || to?.isAttached != true) return
    val big = MaterialTheme.typography.displaySmall
    val end = MaterialTheme.typography.titleMedium.fontSize.value / big.fontSize.value
    val start = root.localPositionOf(from, Offset.Zero)
    val target = root.localPositionOf(to, Offset(to.size.width / 2f, to.size.height / 2f))
    Text(
        text = text,
        style = big,
        color = lerp(AppTilePalette.Ink, MaterialTheme.colorScheme.primary, share.coerceIn(0f, 1f)),
        maxLines = 1,
        modifier = Modifier.clearAndSetSemantics {}.graphicsLayer {
            val scale = lerpFloat(1f, end, share)
            transformOrigin = TransformOrigin(0f, 0f)
            scaleX = scale
            scaleY = scale
            translationX = lerpFloat(start.x, target.x - size.width * end / 2, share)
            translationY = lerpFloat(start.y, target.y - size.height * end / 2, share)
        },
    )
}

@Composable
private fun TaskCard(text: String, isLarge: Boolean, time: String?, onPlaced: (LayoutCoordinates) -> Unit) {
    val outline = MaterialTheme.colorScheme.outline
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .background(AppSurface.card(), AppShapeTokens.HeaderCard)
            .heightIn(min = 76.dp)
            .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = AppDimens.SpacingLg)
            .semantics(mergeDescendants = true) {},
    ) {
        AppRoundCheckbox(checked = false, modifier = Modifier.size(24.dp))
        val words = @Composable { modifier: Modifier ->
            Text(
                text = text,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = modifier,
            )
        }
        val place = @Composable { TimePlace(time, Modifier.onGloballyPositioned(onPlaced).drawBehind { if (time == null) drawEmptyPlace(outline) }) }
        if (isLarge) {
            // Beside the time a long word would not fit on its line.
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingSm)) {
                words(Modifier)
                place()
            }
        } else {
            words(Modifier.weight(1f))
            place()
        }
    }
}

@Composable
private fun TimePlace(time: String?, modifier: Modifier) = Box(
    contentAlignment = Alignment.Center,
    modifier = modifier.widthIn(min = 60.dp).heightIn(min = 32.dp),
) {
    if (time != null) Text(time, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, maxLines = 1)
}

private fun DrawScope.drawEmptyPlace(color: Color) = drawRoundRect(
    color,
    cornerRadius = CornerRadius(10.dp.toPx()),
    alpha = 0.6f,
    style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))),
)

@Composable
private fun TimeTile(
    choice: ReminderChoice,
    task: String,
    enabled: Boolean,
    isChosen: Boolean,
    isOther: Boolean,
    onTimePlaced: (LayoutCoordinates) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val hour = remember(choice.at) { hourOf(choice.at) }
    val evening = hour >= EVENING_FROM
    val colors = if (evening) AppTilePalette.BlueEvening else AppTilePalette.Blue
    val time = clockAt(choice.at)
    val day = stringResource(
        when (choice.day) {
            ReminderChoiceDay.Today -> Res.string.smart_add_chip_today
            ReminderChoiceDay.Tomorrow -> Res.string.smart_add_chip_tomorrow
            ReminderChoiceDay.InOneHour -> Res.string.reminder_in_one_hour
        },
    )
    val spoken = stringResource(
        Res.string.question_answer_a11y,
        when (choice.day) {
            ReminderChoiceDay.Today -> stringResource(Res.string.reminder_when_today, time)
            ReminderChoiceDay.Tomorrow -> stringResource(Res.string.reminder_when_tomorrow, time)
            ReminderChoiceDay.InOneHour -> "$day, $time"
        },
        task,
    )
    val dim by animateFloatAsState(if (isOther) 0.5f else 1f, AppMotion.effectsFast)
    Column(
        modifier = modifier
            .graphicsLayer { alpha = dim }
            .clip(AppShapeTokens.HeaderCard)
            .background(colors.ground)
            .clickable(enabled = enabled, onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = spoken
                role = Role.Button
                onClick {
                    if (enabled) onClick()
                    enabled
                }
            }
            .heightIn(min = TileHeight)
            .padding(top = AppDimens.SpacingLg, bottom = 10.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(Modifier.padding(horizontal = AppDimens.SpacingLg)) {
            Text(day, style = MaterialTheme.typography.titleMedium, color = colors.soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val style = MaterialTheme.typography.displaySmall
            Text(
                text = time,
                style = style,
                color = AppTilePalette.Ink,
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = style.fontSize / 2, maxFontSize = style.fontSize, stepSize = 0.5.sp),
                modifier = Modifier.onGloballyPositioned(onTimePlaced).graphicsLayer { alpha = if (isChosen) 0.35f else 1f },
            )
        }
        Spacer(
            Modifier
                .fillMaxWidth()
                .height(54.dp)
                .padding(horizontal = AppDimens.SpacingXs)
                .drawBehind { drawDayArc(colors, hour, if (evening) AppTilePalette.SunEvening else AppTilePalette.Sun) },
        )
    }
}

private fun hourOf(at: Long): Float =
    Instant.fromEpochMilliseconds(at).toLocalDateTime(TimeZone.currentSystemDefault()).let { it.hour + it.minute / 60f }

/** The day of the Today tile, with nothing on it but the sun at [hour]. */
private fun DrawScope.drawDayArc(colors: AppTileColors, hour: Float, sun: Color) {
    val disc = 8.dp.toPx()
    val base = size.height - 2.dp.toPx()
    val side = disc + 2.dp.toPx()
    val rise = base - disc
    val now = acos(1f - 2f * ((hour - DAY_FROM) / (DAY_TO - DAY_FROM)).coerceIn(0.02f, 0.98f))
    fun at(angle: Float) = Offset(side + (size.width - 2 * side) * (1f - cos(angle)) / 2f, base - rise * sin(angle))
    fun arc(from: Float, to: Float) = Path().apply {
        for (i in 0..ARC_STEPS) at(from + (to - from) * i / ARC_STEPS).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) }
    }
    val walked = arc(0f, now)
    drawPath(
        Path().apply {
            addPath(walked)
            lineTo(at(now).x, base)
            lineTo(at(0f).x, base)
            close()
        },
        colors.box,
    )
    val dots = PathEffect.dashPathEffect(floatArrayOf(1.dp.toPx(), 6.dp.toPx()))
    drawPath(arc(now, PI.toFloat()), colors.dim, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, pathEffect = dots))
    drawPath(walked, colors.mark, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
    drawLine(colors.soft, Offset(0f, base), Offset(size.width, base), 2.dp.toPx(), StrokeCap.Round)
    clipRect(bottom = base - 1.dp.toPx()) { drawCircle(sun, disc, at(now)) }
}

private val TileHeight = 148.dp
private const val EVENING_FROM = 18
private const val DAY_FROM = 7f
private const val DAY_TO = 22f
private const val ARC_STEPS = 48
