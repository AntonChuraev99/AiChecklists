package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import aichecklists.core.designsystem.generated.resources.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDeskShapes
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTileColors
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTilePalette
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskIntent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskItemSurface
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskOpSource
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileSize
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.dueAtMillis
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

// The two tiles of one list: its items on a ring pad (Checklist) and its beads on an abacus (Progress).
// Both wear the list's own colour.

// ─── Checklist ──────────────────────────────────────────────────────────────

/** What every size of the Checklist tile needs, resolved once. */
private class ListUi(val tileId: Long, val data: DeskTileData.Checklist, val env: DeskTileEnv, val colors: AppTileColors) {
    /** An Example has no list yet; its first touch creates one, and until that lands the tile waits. */
    val listId: Long? = data.checklistId
    val busy = data.materializing
    val open = data.uncheckedRows.size
    val left = (data.total - data.done).coerceAtLeast(open)
    val allDone = data.total > 0 && data.done >= data.total
    val blank = data.total == 0

    fun openList() {
        if (busy) return
        env.onIntent(if (listId == null) DeskIntent.OpenExample(tileId) else DeskIntent.OpenChecklist(listId, null))
    }

    fun addItem() {
        if (busy) return
        env.onIntent(if (listId == null) DeskIntent.AddItemToExample(tileId) else DeskIntent.AddItemToChecklist(listId, data.fillId))
    }

    fun toggle(item: ChecklistFillItem, checked: Boolean) {
        if (busy) return
        if (listId == null) {
            env.onIntent(DeskIntent.ToggleExampleItem(tileId, item.templateItemId ?: item.id, checked))
        } else {
            env.actions.onChecklistRowToggle(tileId, listId, item, checked)
        }
    }

    fun openItem(item: ChecklistFillItem) {
        if (busy) return
        if (listId == null) env.onIntent(DeskIntent.OpenExample(tileId)) else env.actions.onChecklistRowOpen(tileId, listId, item)
    }
}

@Composable
internal fun DeskChecklistTile(tileId: Long, data: DeskTileData.Checklist, size: DeskTileSize, env: DeskTileEnv, modifier: Modifier) {
    val colors = AppTilePalette.ofList(data.checklistId ?: tileId)
    val ui = remember(tileId, data, env, colors) { ListUi(tileId, data, env, colors) }
    DeskTileField(colors, modifier) {
        CappedFontScale(if (size.rows == 1) DeskLowScale else DeskTallScale) {
            if (size.cols == 4) ListSideBySide(ui, tall = size.rows == 2) else ListStacked(ui)
        }
    }
}

@Composable
private fun ListUi.phrase(): String = when {
    blank -> stringResource(Res.string.desk_checklist_start)
    allDone -> stringResource(Res.string.desk_checklist_all_done, data.total)
    data.overdueCount > 0 -> pluralStringResource(Res.plurals.desk_today_overdue, data.overdueCount, data.overdueCount)
    else -> stringResource(Res.string.desk_left, left)
}

/** Under the phrase: whose sample it is, which fill, or how far along. */
@Composable
private fun ListUi.note(): String? = when {
    data.isExample -> stringResource(Res.string.desk_checklist_example)
    !data.fillName.isNullOrBlank() -> data.fillName
    blank || allDone -> null
    else -> stringResource(Res.string.desk_today_done_of, data.done, data.total)
}

@Composable
private fun Modifier.openList(ui: ListUi) =
    clickable(enabled = !LocalDeskTileEditing.current && !ui.busy, role = Role.Button) { ui.openList() }

@Composable
private fun ListStacked(ui: ListUi) {
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().openList(ui).padding(start = 16.dp, end = 16.dp, top = 14.dp)) {
            // Which fill this is belongs to the name: two tiles of one list differ by it.
            val fill = ui.data.fillName?.takeIf { it.isNotBlank() && !ui.data.isExample }
            val name = if (fill == null) ui.data.title else stringResource(Res.string.desk_row_meta, ui.data.title, fill)
            DeskQuietHeader(DeskTileIcons.List, name, colors = ui.colors)
            Row(Modifier.padding(top = 1.dp), verticalAlignment = Alignment.CenterVertically) {
                // The phrase takes its width first; "Example" stands beside it when it fits.
                DeskPhrase(ui.phrase(), 28f)
                if (ui.data.isExample) {
                    DeskFirstFitText(
                        listOf(stringResource(Res.string.desk_checklist_example), ""),
                        deskText(13.sp),
                        ui.colors.soft,
                        Modifier.weight(1f, fill = false).padding(start = 8.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(5.dp))
        ListPad(ui, 45.dp, Modifier.weight(1f).padding(horizontal = 10.dp))
    }
}

@Composable
private fun ListSideBySide(ui: ListUi, tall: Boolean) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val side = (maxWidth * 0.35f).coerceAtMost(128.dp)
        Row(Modifier.fillMaxSize().padding(end = 12.dp)) {
            Box(Modifier.width(side + 22.dp).fillMaxHeight()) {
                Column(Modifier.fillMaxSize().openList(ui).padding(start = 16.dp, end = 6.dp, top = if (tall) 14.dp else 10.dp)) {
                    DeskQuietHeader(DeskTileIcons.List, ui.data.title, colors = ui.colors, titleMaxLines = if (tall) 2 else 1)
                    DeskPhrase(ui.phrase(), if (tall) 30f else 25f, Modifier.padding(top = 2.dp))
                    ui.note()?.let { DeskCaption(it, ui.colors, maxLines = if (tall) 2 else 1) }
                }
                if (tall && !LocalDeskTileEditing.current && !ui.busy) {
                    DeskRoundButton(
                        DeskTileIcons.Plus,
                        stringResource(Res.string.desk_checklist_add_item),
                        ui.colors,
                        ui::addItem,
                        Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 14.dp).testTag("desk_checklist_${ui.listId}_add_item"),
                    )
                }
            }
            Spacer(Modifier.width(6.dp))
            ListPad(ui, 48.dp, Modifier.weight(1f).fillMaxHeight().padding(top = if (tall) 9.dp else 4.dp), hasPlus = tall)
        }
    }
}

/**
 * The ring pad: open items first, then what is done, struck; the page runs off the tile's foot. A blank
 * list invites its first item. A finished one offers a new round on its last line, never where the last
 * open item stood: a second quick tap must not start the list over.
 */
@Composable
private fun ListPad(ui: ListUi, rowHeight: Dp, modifier: Modifier, hasPlus: Boolean = false) {
    val c = ui.colors
    val data = ui.data
    val rows = data.uncheckedRows
    val lead = if (ui.blank) 1 else 0
    // "Add an item" comes on the pad only where the tile has no "+" and the rows leave room for it.
    val add = if (hasPlus || ui.busy || ui.blank || ui.allDone) 0 else 1
    val done = data.doneRows
    val required = lead + rows.size
    val hidden = if (ui.allDone) 0 else (ui.left - rows.size).coerceAtLeast(0)
    val item: @Composable (Int) -> Unit = { i ->
        val line = Modifier.fillMaxHeight().paperRule(i > 0)
        val doneAt = i - required - add
        when {
            i == 0 && ui.blank -> DeskPaperAction(
                DeskTileIcons.Plus,
                stringResource(Res.string.desk_checklist_first_item),
                c,
                ui::addItem,
                line.heightIn(min = rowHeight).then(if (hasPlus) Modifier else Modifier.testTag("desk_checklist_${ui.listId}_add_item")),
            )
            i in lead until lead + rows.size -> ListRow(ui, rows[i - lead], done = false, rowHeight, line)
            add == 1 && i == required -> DeskPaperAction(
                DeskTileIcons.Plus,
                stringResource(Res.string.desk_checklist_add_item),
                c,
                ui::addItem,
                line.heightIn(min = rowHeight).testTag("desk_checklist_${ui.listId}_add_item"),
                shortLabel = stringResource(Res.string.desk_action_add),
            )
            doneAt in done.indices -> ListRow(ui, done[doneAt], done = true, rowHeight, line)
        }
    }
    CompositionLocalProvider(LocalContentColor provides c.onPaper) {
        Box(modifier.deskPad(c).padding(top = DeskPadRings)) {
            DeskFitRows(
                count = required + add + done.size,
                hiddenBeyond = hidden,
                optionalTail = add + done.size,
                modifier = Modifier.fillMaxSize(),
                rule = rowHeight,
                overflow = { n -> DeskPaperMore(stringResource(Res.string.desk_checklist_more, n), c, ui::openList, Modifier.paperRule()) },
                footer = when {
                    ui.busy -> { _ -> CreatingLine(c) }
                    ui.allDone -> { _ -> NewRoundLine(ui, rowHeight) }
                    data.isExample && !LocalDeskTileEditing.current -> { n -> ExampleLine(ui, n) }
                    else -> null
                },
                compactRow = { i ->
                    if (i in lead until lead + rows.size) {
                        ListRow(ui, rows[i - lead], done = false, rowHeight, Modifier.fillMaxHeight().paperRule(i > 0), titleMaxLines = 1)
                    } else {
                        item(i)
                    }
                },
                row = { i -> item(i) },
            )
        }
    }
}

@Composable
private fun ListRow(ui: ListUi, item: ChecklistFillItem, done: Boolean, height: Dp, modifier: Modifier, titleMaxLines: Int = 2) {
    val env = ui.env
    val checked = done || item.checked
    val due = item.dueAtMillis()
    val today = env.rememberToday()
    val late = !checked && due != null && epochDayOfMillis(due, env.timeZone) < today
    val sub = if (late && due != null) listOf(deskOverdueMeta(due, today, env.timeZone)) else emptyList()
    DeskTaskRow(
        title = item.text,
        colors = ui.colors,
        checked = checked,
        onToggle = { ui.toggle(item, !checked) },
        onOpen = { ui.openItem(item) },
        modifier = modifier,
        sub = sub,
        late = late,
        important = item.priority > 0,
        minHeight = height,
        titleMaxLines = if (done) 1 else titleMaxLines,
        toggleTag = "desk_checklist_row_${item.id}_check",
        highlighted = env.highlightItemId == item.id,
    )
}

/** The last line of a finished list's pad. */
@Composable
private fun NewRoundLine(ui: ListUi, height: Dp) = DeskPaperAction(
    DeskTileIcons.Refresh,
    stringResource(Res.string.desk_action_new_round),
    ui.colors,
    { ui.listId?.let { ui.env.onIntent(DeskIntent.StartNewRound(it)) } ?: ui.openList() },
    Modifier.fillMaxHeight().heightIn(min = maxOf(height, 48.dp)).paperRule().testTag("desk_checklist_${ui.listId}_new_round"),
    description = stringResource(Res.string.desk_checklist_new_round_a11y, ui.data.title),
)

/** The first touch of an Example is creating its list. */
@Composable
private fun CreatingLine(c: AppTileColors) {
    Row(Modifier.fillMaxSize().heightIn(min = 36.dp).paperRule().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(Modifier.size(16.dp), color = c.tick, strokeWidth = 2.dp)
        Spacer(Modifier.width(10.dp))
        DeskWordSafeText(stringResource(Res.string.desk_checklist_creating), deskText(13.sp), 1, Modifier, c.onPaperSoft)
    }
}

/** An Example's foot: how many more items it has, and a way to put it away. */
@Composable
private fun ExampleLine(ui: ListUi, hidden: Int) {
    val c = ui.colors
    Row(Modifier.fillMaxSize().heightIn(min = 27.dp).paperRule(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).fillMaxHeight().openList(ui).padding(start = 14.dp), contentAlignment = Alignment.CenterStart) {
            if (hidden > 0) DeskFirstFitText(listOf(stringResource(Res.string.desk_checklist_more, hidden), "+$hidden"), deskText(13.sp), c.onPaperSoft)
        }
        Box(
            Modifier
                .fillMaxHeight()
                .widthIn(min = 48.dp)
                .clickable(role = Role.Button) { ui.env.onIntent(DeskIntent.RemoveTile(ui.tileId, DeskOpSource.TileMenu)) }
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(stringResource(Res.string.desk_checklist_remove), style = deskText(13.sp, FontWeight.SemiBold), color = c.tick, maxLines = 1)
        }
    }
}

// ─── Progress ───────────────────────────────────────────────────────────────

@Composable
internal fun DeskProgressTile(data: DeskTileData.Progress, size: DeskTileSize, env: DeskTileEnv, modifier: Modifier) {
    val c = AppTilePalette.ofList(data.checklistId)
    val allDone = data.total > 0 && data.done >= data.total
    val phrase = when {
        data.total == 0 -> stringResource(Res.string.desk_checklist_start)
        allDone -> stringResource(Res.string.desk_checklist_all_done, data.total)
        data.done == 0 -> pluralStringResource(Res.plurals.desk_progress_to_go, data.total, data.total)
        else -> stringResource(Res.string.desk_progress_of, data.done, data.total)
    }
    val next = data.nextItemTitle?.takeIf { !allDone }?.let {
        stringResource(if (data.done == 0) Res.string.desk_start_with else Res.string.desk_next_value, it)
    }
    val open = Modifier.clickable(enabled = !LocalDeskTileEditing.current) { env.onIntent(DeskIntent.OpenChecklist(data.checklistId, null)) }
    val newRound = { env.onIntent(DeskIntent.StartNewRound(data.checklistId)) }
    val roundName = stringResource(Res.string.desk_checklist_new_round_a11y, data.title)
    val fill = data.fillName?.takeIf { it.isNotBlank() }
    DeskTileField(c, modifier) {
        CappedFontScale(if (size.rows == 1) DeskLowScale else DeskTallScale) {
            if (size.rows == 1) {
                val button = allDone && size.cols == 4 && !LocalDeskTileEditing.current
                Row(Modifier.fillMaxSize().then(open), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).fillMaxHeight().padding(start = 15.dp, end = 15.dp, top = 11.dp, bottom = 13.dp)) {
                        DeskQuietHeader(null, data.title, colors = c)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            DeskPhrase(phrase, 25f, Modifier.weight(1f, fill = false))
                            if (size.cols == 4 && next != null) DeskFirstFitText(listOf(next, ""), deskText(13.5.sp), c.soft, Modifier.padding(start = 12.dp))
                        }
                        Beads(c, data, perRow = DeskAbacusMax, maxHeight = 25.dp, Modifier.weight(1f).fillMaxWidth(), atFoot = true)
                    }
                    if (button) {
                        DeskRoundButton(DeskTileIcons.Refresh, roundName, c, newRound, Modifier.padding(end = 15.dp).testTag("desk_checklist_${data.checklistId}_new_round"))
                    }
                }
                return@CappedFontScale
            }
            val perRow = if (size.cols == 4) 10 else 5
            val item = data.nextItem?.takeIf { !allDone }
            Column(Modifier.fillMaxSize().then(open).padding(bottom = if (item != null) 9.dp else 13.dp)) {
                FitColumn(Modifier.weight(1f).padding(start = 16.dp, end = 16.dp, top = 14.dp)) {
                    DeskQuietHeader(DeskTileIcons.Progress, data.title, Modifier.fitPriority(FitPriority.Header), c)
                    DeskPhrase(phrase, 28f, Modifier.fitPriority(FitPriority.Header).padding(top = 1.dp))
                    if (fill != null) DeskCaption(fill, c, Modifier.fitPriority(FitPriority.Hint))
                    // Above the beads, clear of the circle the last item was ticked on: a second quick tap
                    // there must not start the list over.
                    if (allDone) {
                        DeskPill(
                            stringResource(Res.string.desk_action_new_round),
                            DeskTileIcons.Refresh,
                            c,
                            newRound,
                            Modifier.fitPriority(FitPriority.Footer).wideBy(5.dp).testTag("desk_checklist_${data.checklistId}_new_round"),
                            description = roundName,
                        )
                    }
                    Beads(c, data, perRow, maxHeight = 78.dp, Modifier.fitFill(minHeight = 52.dp).padding(top = 3.dp, bottom = if (item != null) 8.dp else 0.dp))
                }
                if (item != null) key(item.id) { NextRow(c, data, item, env) }
            }
        }
    }
}

/** The next item, ticked in place: a recess in the field, or paper when it is overdue. Its circle is the only target. */
@Composable
private fun NextRow(c: AppTileColors, data: DeskTileData.Progress, item: ChecklistFillItem, env: DeskTileEnv) {
    val due = item.dueAtMillis()
    val today = env.rememberToday()
    val late = due != null && epochDayOfMillis(due, env.timeZone) < today
    val lead = stringResource(if (data.done == 0) Res.string.desk_progress_start else Res.string.desk_progress_next)
    Box(Modifier.padding(horizontal = 8.dp).clip(AppDeskShapes.Inset).background(if (late) AppTilePalette.Paper else c.box)) {
        DeskTaskRow(
            title = item.text,
            colors = c,
            checked = false,
            onToggle = data.fillId?.let { fillId ->
                { env.onIntent(DeskIntent.ToggleItem(data.checklistId, fillId, item.id, checked = true, surface = DeskItemSurface.Checklist)) }
            },
            onOpen = null,
            late = late,
            important = item.priority > 0,
            onField = !late,
            minHeight = 52.dp,
            titleMaxLines = 2,
            toggleTag = "desk_progress_next_${item.id}_check",
            horizontalPadding = 10.dp,
            over = if (late && due != null) listOf(stringResource(Res.string.desk_row_meta, lead, deskOverdueMeta(due, today, env.timeZone)), deskOverdueMeta(due, today, env.timeZone)) else listOf(lead),
        )
    }
}

/** One bead per item, or a bar when there are too many to count; at most [maxHeight] tall. */
@Composable
private fun Beads(c: AppTileColors, data: DeskTileData.Progress, perRow: Int, maxHeight: Dp, modifier: Modifier, atFoot: Boolean = false) {
    Box(modifier, contentAlignment = if (atFoot) Alignment.BottomCenter else Alignment.Center) {
        when {
            data.total == 0 -> DeskBar(c, 0f)
            // A two-row tile stacks its rods; past the count that reads as beads it is a bar on either.
            data.total > DeskAbacusMax -> DeskBar(c, data.done.toFloat() / data.total)
            else -> DeskAbacus(c, data.done, data.total, minOf(perRow, data.total).coerceAtLeast(if (perRow == DeskAbacusMax) 1 else 5), Modifier.fillMaxWidth().heightIn(max = maxHeight).fillMaxHeight())
        }
    }
}
