package com.antonchuraev.homesearchchecklist.feature.home.presentation.components

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.inbox_section_overdue
import aichecklists.core.designsystem.generated.resources.next_task_now
import aichecklists.core.designsystem.generated.resources.task_in_hours
import aichecklists.core.designsystem.generated.resources.task_in_minutes
import aichecklists.core.designsystem.generated.resources.task_minutes_ago
import aichecklists.core.designsystem.generated.resources.task_reminder_off
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTextStyles
import com.antonchuraev.homesearchchecklist.desingsystem.theme.GistiSchedule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.DueLabelForm
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.DueLabelStyle
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.dayPart
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.label
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.resolveDueLabel
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.timePart
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.dueAtMillis
import com.antonchuraev.homesearchchecklist.feature.home.presentation.nexttask.RelativeDue
import com.antonchuraev.homesearchchecklist.feature.home.presentation.nexttask.relativeDue
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/** How loud a row's date is. */
internal enum class DueTone {
    /** An ordinary date: `onSurfaceVariant`. */
    Quiet,

    /** The nearest task of the day: the one blue time of the list, and a bolder title. */
    Next,

    /** The time has passed: terracotta, and always the word next to it or in the heading above. */
    Late,
}

/**
 * When a task is due, in the words a grouped row shows ([GroupedRowText]).
 *
 * @property time the end of the row: the clock time today, the day on any other day.
 * @property note the second line: "In 40 minutes", "Overdue", "Daily"; null = one line.
 * @property alarmOff the task has a date, but nothing will ring. The exception is what gets an icon; a
 *   working reminder shows none.
 * @property clock the hour of another day, under [time] at the end of the row: "Mon" / "06:09".
 */
@Immutable
internal data class TaskWhen(
    val time: String,
    val note: String?,
    val tone: DueTone = DueTone.Quiet,
    val alarmOff: Boolean = false,
    val clock: String? = null,
)

/**
 * [TaskWhen] of this item, or null when it has nothing to say: undated, or done (a done task keeps its
 * date for an untick, but is no longer due).
 */
@Composable
internal fun ChecklistFillItem.taskWhen(
    nowMillis: Long,
    nearest: Boolean = false,
    lateWord: Boolean = true,
    compact: Boolean = false,
): TaskWhen? {
    if (checked) return null
    return taskWhen(
        dueAt = dueAtMillis(),
        repeatRule = repeatRule,
        repeatTimeOfDayMinutes = repeatTimeOfDayMinutes,
        alarmEnabled = alarmEnabled,
        nowMillis = nowMillis,
        nearest = nearest,
        lateWord = lateWord,
        compact = compact,
    )
}

/**
 * The words for one date. The end of the row answers "when" by itself: the clock time today, the DAY on
 * any other day ("Tomorrow", "Sun", "Dec 28"). An hour alone there reads as today's, so on another day it
 * goes under the day, in the same column.
 *
 * @param dueAt the moment, for a repeat its next one; null for a repeat whose next one is not known.
 * @param nearest the page's next task: blue time and how long is left. The caller picks it (`pickNextTask`).
 * @param lateWord false when a heading above already says "Overdue".
 * @param compact the user's compact lists: a day goes next to the time instead of a line of its own.
 * @param dayInHeading the heading above names the day ("Tomorrow"), so the row ends with the clock time.
 */
@Composable
internal fun taskWhen(
    dueAt: Long?,
    repeatRule: ReminderRepeatRule?,
    repeatTimeOfDayMinutes: Int?,
    alarmEnabled: Boolean,
    nowMillis: Long,
    nearest: Boolean = false,
    lateWord: Boolean = true,
    compact: Boolean = false,
    dayInHeading: Boolean = false,
): TaskWhen? {
    if (dueAt == null && repeatRule == null) return null
    val day = dueAt?.let { resolveDueLabel(reminderAt = it, repeatRule = null, nowMillis = nowMillis)?.form }
    // "Weekly Sun", not the bare "Sun" of the short vocabulary: the end of the row may say a day too.
    val rule = repeatRule?.let {
        resolveDueLabel(
            reminderAt = null,
            repeatRule = it,
            repeatTimeOfDayMinutes = repeatTimeOfDayMinutes,
            nowMillis = nowMillis,
            style = DueLabelStyle.Absolute,
        )?.form
    }
    val clock = dueAt?.let(::clockTime) ?: rule?.timePart().orEmpty()
    val today = dayInHeading || day == null || day is DueLabelForm.Today
    val late = !nearest && dueAt != null && dueAt < nowMillis
    // One line has no second place for the hour: "Tomorrow 09:00" at the end.
    val dayWithTime = compact && rule == null && !late
    return TaskWhen(
        time = when {
            day == null || today -> clock
            dayWithTime -> day.label()
            else -> day.dayPart().orEmpty()
        },
        note = listOfNotNull(
            if (nearest && dueAt != null && !compact) relativeDueLongText(dueAt, nowMillis) else null,
            if (late && lateWord) stringResource(Res.string.inbox_section_overdue) else null,
            rule?.dayPart(),
        ).joinToString(NoteSeparator).takeIf { it.isNotEmpty() },
        tone = when {
            nearest -> DueTone.Next
            late -> DueTone.Late
            else -> DueTone.Quiet
        },
        alarmOff = !alarmEnabled,
        // The hour of a day that has passed is no longer news.
        clock = clock.takeIf { it.isNotEmpty() && !today && !dayWithTime && (!late || rule != null) },
    )
}

private fun clockTime(at: Long): String {
    val time = Instant.fromEpochMilliseconds(at).toLocalDateTime(TimeZone.currentSystemDefault())
    return "${time.hour.toString().padStart(2, '0')}:${time.minute.toString().padStart(2, '0')}"
}

/**
 * Where a grouped row's checkbox stands: in the middle of the row, but on the title's first line when the title
 * wraps, or when it is one line beside a date of two. There the middle is not the line a reader starts with.
 *
 * Written while the text is measured, read while the row is placed, so both are right in the same frame.
 */
@Stable
internal class RowTextAnchor {
    /** Middle of the title's first line; null until measured, or for a title that is not text (a link's tag). */
    internal var firstLineCentre: Float? = null
        private set
    internal var wraps: Boolean = false
        private set

    /** From the middle of the row up to the first line; 0 = stay in the middle. */
    internal var shift by mutableIntStateOf(0)

    val onTitleLayout: (TextLayoutResult) -> Unit = {
        firstLineCentre = (it.getLineTop(0) + it.getLineBottom(0)) / 2f
        wraps = it.lineCount > 1
    }

    /** On the checkbox: centred by the row, moved here. */
    val follower: Modifier = Modifier.offset { IntOffset(0, shift) }
}

@Composable
internal fun rememberRowTextAnchor(): RowTextAnchor = remember { RowTextAnchor() }

/** "In 40 minutes" / "In 3 hours" / "20 minutes ago" / "Now": the full words, a row has the room. */
@Composable
internal fun relativeDueLongText(dueAt: Long, nowMillis: Long): String = when (val due = relativeDue(dueAt, nowMillis)) {
    RelativeDue.Now -> stringResource(Res.string.next_task_now)
    is RelativeDue.InMinutes -> pluralStringResource(Res.plurals.task_in_minutes, due.minutes, due.minutes)
    is RelativeDue.InHours -> pluralStringResource(Res.plurals.task_in_hours, due.hours, due.hours)
    is RelativeDue.MinutesAgo -> pluralStringResource(Res.plurals.task_minutes_ago, due.minutes, due.minutes)
}

/**
 * Everything of a grouped row to the right of its checkbox: the [title], a second line, the date at the
 * end. One anatomy for the Inbox, My day, the Calendar and the project screen.
 *
 * Another day's date is a column of two lines, the day and under it the hour, that starts on the title's first line.
 *
 * ⛔ Nothing here is clickable: the rows lay their 30/70 zones over it.
 *
 * From font scale [StackedFontScale] the date moves to the start of the second line ("Mon, 06:09"), where it wraps
 * instead of taking a third of the title's width.
 *
 * @param anchor shared with the row's checkbox; the title reports its layout to it.
 * @param place where the task lives, in words, after the date and the note of the second line.
 * @param extras read-only marks after the second line's text (attachments, source).
 */
@Composable
internal fun RowScope.GroupedRowText(
    due: TaskWhen?,
    anchor: RowTextAnchor,
    modifier: Modifier = Modifier,
    place: String? = null,
    extras: (@Composable RowScope.() -> Unit)? = null,
    title: @Composable () -> Unit,
) {
    val stacked = LocalDensity.current.fontScale >= StackedFontScale
    val titleLine = AppTextStyles.taskTitle.lineHeight
    val twoLineDate = !stacked && due?.clock != null
    val policy = remember(anchor, titleLine, twoLineDate) { RowTextPolicy(anchor, { titleLine.toPx() / 2f }, twoLineDate) }
    Layout(
        content = {
            RowWords(due, stacked, place, extras, title)
            if (due != null && !stacked && (due.time.isNotEmpty() || due.alarmOff)) RowDate(due)
        },
        measurePolicy = policy,
        modifier = modifier.weight(1f),
    )
}

@Composable
private fun RowWords(
    due: TaskWhen?,
    stacked: Boolean,
    place: String?,
    extras: (@Composable RowScope.() -> Unit)?,
    title: @Composable () -> Unit,
) {
    Column {
        title()
        // An empty time is a row that only has a second line to say (a task without a date in its list).
        val timeBelow = due != null && stacked && due.time.isNotEmpty()
        val words = due?.note != null || timeBelow || place != null
        if (words || extras != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSm),
                modifier = Modifier.padding(top = NoteTopGap),
            ) {
                if (timeBelow && due.alarmOff) AlarmOffIcon()
                if (words) {
                    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
                    val timeColor = due?.tone?.timeColor() ?: quiet
                    Text(
                        text = buildAnnotatedString {
                            if (timeBelow) {
                                withStyle(SpanStyle(color = timeColor, fontWeight = due.tone.timeWeight())) { append(due.dateInLine()) }
                                if (due.note != null) append(NoteSeparator)
                            }
                            due?.note?.let(::append)
                            if (place != null) {
                                withStyle(SpanStyle(color = quiet)) {
                                    if (length > 0) append(NoteSeparator)
                                    append(place)
                                }
                            }
                        },
                        style = AppTextStyles.rowTime,
                        color = if (due?.tone == DueTone.Late) timeColor else quiet,
                        maxLines = when {
                            place == null -> Int.MAX_VALUE
                            due?.note == null && !timeBelow -> 1
                            else -> PlaceMaxLines
                        },
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
                extras?.invoke(this)
            }
        }
    }
}

/** The end of the row: the hour today; another day is the day and, under it, the hour. */
@Composable
private fun RowDate(due: TaskWhen) {
    Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(start = AppDimens.SpacingMd)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingXs),
        ) {
            if (due.alarmOff) AlarmOffIcon()
            DateLine(due.time, due.tone)
        }
        if (due.clock != null) DateLine(due.clock, due.tone)
    }
}

@Composable
private fun DateLine(text: String, tone: DueTone) = Text(
    text = text,
    style = AppTextStyles.rowTime,
    fontWeight = tone.timeWeight(),
    color = tone.timeColor(),
    maxLines = 1,
    softWrap = false,
)

/** "Mon, 06:09", or the one part there is. */
private fun TaskWhen.dateInLine(): String = if (clock == null) time else "$time, $clock"

/**
 * The words and the date of a row. The date is measured first, the words take the rest.
 *
 * @param firstLineCentre where the middle of a title's first line is when the title has not said so itself.
 * @param twoLineDate the date is a day over an hour: its first line stands on the title's first line, and the
 *   words start at the top. Otherwise both stand in the middle, or on the first line of a title that wraps.
 */
private class RowTextPolicy(
    private val anchor: RowTextAnchor,
    private val firstLineCentre: Density.() -> Float,
    private val twoLineDate: Boolean,
) : MeasurePolicy {

    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val date = measurables.getOrNull(1)?.measure(loose)
        val dateWidth = date?.width ?: 0
        val dateHeight = date?.height ?: 0
        val wordsWidth = if (constraints.hasBoundedWidth) (constraints.maxWidth - dateWidth).coerceAtLeast(0) else Constraints.Infinity
        val words = measurables[0].measure(loose.copy(maxWidth = wordsWidth))
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else words.width + dateWidth

        val line = anchor.firstLineCentre ?: firstLineCentre()
        val content = contentHeight(words.height, dateHeight, line)
        val height = content.coerceIn(constraints.minHeight, constraints.maxHeight)
        val top = (height - content) / 2
        val wordsY = if (twoLineDate) top else top + (content - words.height) / 2
        val dateY = when {
            twoLineDate -> top + dateTop(dateHeight, line)
            anchor.wraps -> (wordsY + line - dateHeight / 2f).roundToInt()
            else -> top + (content - dateHeight) / 2
        }
        val toFirstLine = anchor.wraps || (twoLineDate && words.height < dateY - top + dateHeight)
        anchor.shift = if (toFirstLine) (wordsY + line - height / 2f).roundToInt() else 0
        return layout(width, height) {
            words.placeRelative(0, wordsY)
            date?.placeRelative(width - dateWidth, dateY)
        }
    }

    private fun dateTop(dateHeight: Int, line: Float): Int = (line - dateHeight / 4f).roundToInt().coerceAtLeast(0)

    private fun contentHeight(words: Int, date: Int, line: Float): Int =
        maxOf(words, if (twoLineDate) dateTop(date, line) + date else date)

    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int {
        val date = measurables.getOrNull(1)
        val dateWidth = date?.maxIntrinsicWidth(Constraints.Infinity) ?: 0
        val wordsWidth = if (width == Constraints.Infinity) width else (width - dateWidth).coerceAtLeast(0)
        return contentHeight(
            words = measurables[0].minIntrinsicHeight(wordsWidth),
            date = date?.minIntrinsicHeight(dateWidth) ?: 0,
            line = anchor.firstLineCentre ?: firstLineCentre(),
        )
    }

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
        minIntrinsicHeight(measurables, width)

    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        measurables[0].minIntrinsicWidth(height) + (measurables.getOrNull(1)?.maxIntrinsicWidth(height) ?: 0)

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        measurables.sumOf { it.maxIntrinsicWidth(height) }
}

/** How many files a task holds, as quiet as the rest of the second line. */
@Composable
internal fun RowAttachments(count: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = Icons.Outlined.AttachFile,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(MarkSize),
        )
        Text(
            text = count.toString(),
            style = AppTextStyles.rowTime,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun AlarmOffIcon() = Icon(
    imageVector = Icons.Outlined.NotificationsOff,
    contentDescription = stringResource(Res.string.task_reminder_off),
    tint = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.size(MarkSize),
)

@Composable
private fun DueTone.timeColor(): Color = when (this) {
    DueTone.Quiet -> MaterialTheme.colorScheme.onSurfaceVariant
    DueTone.Next -> MaterialTheme.colorScheme.primary
    DueTone.Late -> GistiSchedule.overdueContent
}

private fun DueTone.timeWeight(): FontWeight? = if (this == DueTone.Next) FontWeight.Bold else null

private const val NoteSeparator = " · "

/** With a date or a note before it. A name alone keeps to one line, a line without a name is never cut. */
private const val PlaceMaxLines = 2
private const val StackedFontScale = 1.3f
private val NoteTopGap = 1.dp
private val MarkSize = 16.dp
