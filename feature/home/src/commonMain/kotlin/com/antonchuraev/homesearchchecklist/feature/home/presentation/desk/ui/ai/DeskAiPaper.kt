package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai

import aichecklists.core.designsystem.generated.resources.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTileColors
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskHeroDay
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskIntent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTask
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiDay
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiRecipe
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiSheetData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskFitRows
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskPaperAction
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskPaperMore
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskTaskRow
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskTileEnv
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskTileIcons
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskWordSafeText
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.deskOverdueMeta
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.deskText
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.epochDayOfMillis
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.paperRule
import org.jetbrains.compose.resources.stringResource
import kotlin.math.ceil

/** What the paper of a Large tile holds: open items, a week or a month (DESIGN_SPEC §3). */
@Composable
internal fun DeskAiPaper(recipe: DeskAiRecipe, content: DeskAiContent.Ready, colors: AppTileColors, env: DeskTileEnv, newList: Boolean) {
    if (newList) {
        PaperNote(stringResource(Res.string.desk_ai_new_list_note), colors)
        return
    }
    when (val sheet = content.sheet) {
        is DeskAiSheetData.Rows -> RowsPaper(content, sheet, colors, env)
        is DeskAiSheetData.Week -> DaysPaper(content, sheet.today, colors, env) {
            Canvas(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp).clearAndSetSemantics {}) { drawWeek(sheet.days, colors) }
        }
        is DeskAiSheetData.Month -> DaysPaper(content, sheet.today, colors, env) {
            Canvas(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp).clearAndSetSemantics {}) { drawMonth(sheet.days, colors) }
        }
    }
}

@Composable
private fun RowsPaper(content: DeskAiContent.Ready, sheet: DeskAiSheetData.Rows, colors: AppTileColors, env: DeskTileEnv) {
    val rows = sheet.rows
    if (rows.isEmpty()) {
        EmptyPaper(content, colors, env)
        return
    }
    DeskFitRows(
        count = rows.size,
        hiddenBeyond = (sheet.openCount - rows.size).coerceAtLeast(0),
        modifier = Modifier.fillMaxSize().padding(top = 4.dp),
        rule = RowHeight,
        overflow = { n -> DeskPaperMore(stringResource(Res.string.desk_checklist_more, n), colors, { env.openAll(content) }, Modifier.paperRule()) },
        row = { i -> TaskLine(rows[i], colors, env, Modifier.fillMaxHeight().paperRule(i > 0)) },
    )
}

@Composable
private fun DaysPaper(content: DeskAiContent.Ready, today: DeskTask?, colors: AppTileColors, env: DeskTileEnv, days: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().weight(1f)) { days() }
        when {
            today != null -> TaskLine(today, colors, env, Modifier.paperRule())
            content.checklistId != null -> AddLine(content.checklistId, false, colors, env, Modifier.paperRule())
        }
    }
}

/** No open item: a new round of a finished list, the first item of an empty one, or just "All clear". */
@Composable
private fun EmptyPaper(content: DeskAiContent.Ready, colors: AppTileColors, env: DeskTileEnv) {
    val list = content.checklistId
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().weight(1f)) {
            PaperNote(stringResource(if (content.sourceIsEmpty) Res.string.desk_ai_empty_note else Res.string.desk_state_all_clear), colors)
        }
        if (list != null) {
            // The list itself is finished only when the whole of it was counted.
            if (content.isComplete && content.total != null) {
                DeskPaperAction(
                    DeskTileIcons.Refresh,
                    stringResource(Res.string.desk_action_new_round),
                    colors,
                    { env.onIntent(DeskIntent.StartNewRound(list)) },
                    Modifier.heightIn(min = RowHeight).paperRule(),
                    description = stringResource(Res.string.desk_checklist_new_round_a11y, content.sourceTitle.orEmpty()),
                )
            } else {
                AddLine(list, content.sourceIsEmpty, colors, env, Modifier.paperRule())
            }
        }
    }
}

@Composable
private fun AddLine(list: Long, first: Boolean, colors: AppTileColors, env: DeskTileEnv, modifier: Modifier) = DeskPaperAction(
    DeskTileIcons.Plus,
    stringResource(if (first) Res.string.desk_checklist_first_item else Res.string.desk_checklist_add_item),
    colors,
    { env.onIntent(DeskIntent.AddItemToChecklist(list, null)) },
    modifier.heightIn(min = RowHeight),
    shortLabel = stringResource(Res.string.desk_action_add),
)

@Composable
private fun PaperNote(text: String, colors: AppTileColors) {
    Box(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
        DeskWordSafeText(text, deskText(14.sp, FontWeight.Medium).copy(textAlign = TextAlign.Center), 4, Modifier, colors.onPaperSoft)
    }
}

@Composable
private fun TaskLine(task: DeskTask, colors: AppTileColors, env: DeskTileEnv, modifier: Modifier) {
    val today = env.rememberToday()
    val due = task.dueAtMillis
    val late = !task.item.checked && due != null && epochDayOfMillis(due, env.timeZone) < today
    DeskTaskRow(
        title = task.item.text,
        colors = colors,
        checked = task.item.checked,
        onToggle = { env.actions.onTaskToggle(task, !task.item.checked) },
        onOpen = { env.actions.onTaskOpen(task) },
        modifier = modifier,
        sub = if (late && due != null) listOf(deskOverdueMeta(due, today, env.timeZone)) else emptyList(),
        late = late,
        important = task.item.priority > 0,
        minHeight = RowHeight,
        titleMaxLines = 1,
        toggleTag = "desk_ai_row_${task.item.id}_check",
    )
}

private fun DeskTileEnv.openAll(content: DeskAiContent.Ready) {
    val list = content.checklistId
    onIntent(
        if (list != null) {
            DeskIntent.OpenChecklist(list, null)
        } else {
            DeskIntent.OpenOverflow(DeskHeroDay.Today)
        },
    )
}

private val RowHeight = 48.dp

/** Seven marks, Monday first: done filled, today outlined, the days ahead dashed. */
internal fun DrawScope.drawWeek(days: List<DeskAiDay>, c: AppTileColors) {
    if (days.isEmpty()) return
    val w = 14.dp.toPx()
    val h = minOf(46.dp.toPx(), size.height)
    val step = (size.width - w) / (days.size - 1).coerceAtLeast(1)
    days.forEachIndexed { i, day -> drawDay(day, Offset(i * step, (size.height - h) / 2), Size(w, h), 5.dp.toPx(), c) }
}

/** A dot for every day of the month, eight in a row; smaller when the paper is low. */
internal fun DrawScope.drawMonth(days: List<DeskAiDay>, c: AppTileColors) {
    if (days.isEmpty()) return
    val rows = ceil(days.size / MONTH_COLUMNS.toFloat()).toInt()
    val gap = 6.dp.toPx()
    val dot = minOf(14.dp.toPx(), (size.width - gap * (MONTH_COLUMNS - 1)) / MONTH_COLUMNS, (size.height - gap * (rows - 1)) / rows)
    if (dot <= 0f) return
    val left = (size.width - dot * MONTH_COLUMNS - gap * (MONTH_COLUMNS - 1)) / 2
    val top = (size.height - dot * rows - gap * (rows - 1)) / 2
    days.forEachIndexed { i, day ->
        drawDay(day, Offset(left + i % MONTH_COLUMNS * (dot + gap), top + i / MONTH_COLUMNS * (dot + gap)), Size(dot, dot), dot * 0.28f, c)
    }
}

private fun DrawScope.drawDay(day: DeskAiDay, at: Offset, size: Size, corner: Float, c: AppTileColors) {
    if (day.isDone) {
        drawRoundRect(c.ground, at, size, CornerRadius(corner))
        return
    }
    val line = 2.dp.toPx()
    val inset = Offset(at.x + line / 2, at.y + line / 2)
    val inner = Size(size.width - line, size.height - line)
    val dash = if (day.isAhead) PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx())) else null
    val ink = if (day.isToday) c.tick else c.onPaperSoft.copy(alpha = if (day.isAhead) 0.6f else 0.45f)
    drawRoundRect(ink, inset, inner, CornerRadius((corner - line / 2).coerceAtLeast(0f)), style = Stroke(line, pathEffect = dash))
}

private const val MONTH_COLUMNS = 8
