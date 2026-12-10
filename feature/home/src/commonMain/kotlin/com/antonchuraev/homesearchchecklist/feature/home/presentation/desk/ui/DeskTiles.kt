package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import aichecklists.core.designsystem.generated.resources.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButtonText
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppLinearProgressIndicator
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppProgressRing
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppSkeletonLine
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapeTokens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapes
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import com.antonchuraev.homesearchchecklist.desingsystem.theme.GistiColors
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskCaptureKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskDensity
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskHeroDay
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskIntent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskOpSource
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPackedTile
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskReminder
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTask
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileSize
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTodayRow
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DESK_SKELETON_DELAY_MILLIS
import kotlinx.coroutines.delay
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Item-level actions whose intents need a fill id the contract does not carry yet (`DeskTask` and
 * `DeskTileData.Checklist` have no `fillId` — CONTRACT_GAPS in the step-2 report). The Route builds
 * the `DeskIntent`s from them; once the ids are in the contract this bundle collapses into intents.
 */
class DeskItemActions(
    val onTaskToggle: (task: DeskTask, checked: Boolean) -> Unit,
    val onTaskOpen: (task: DeskTask) -> Unit,
    val onChecklistRowToggle: (tileId: Long, checklistId: Long, item: ChecklistFillItem, checked: Boolean) -> Unit,
    val onChecklistRowOpen: (tileId: Long, checklistId: Long, item: ChecklistFillItem) -> Unit,
    val onReminderDone: (reminder: DeskReminder) -> Unit,
    val onReminderChangeTime: (reminder: DeskReminder) -> Unit,
    val onChooseList: (tileId: Long) -> Unit,
    /** Gallery "Add" on a per-list kind (Checklist, Progress): the host picks the list, then sends `AddTile`. */
    val onAddListTile: (kind: com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind, size: DeskTileSize) -> Unit,
    /** "Change by voice" (v1b, rendered only while `voiceEditAvailable`); the contract has no voice intent yet. */
    val onVoiceEdit: (tileId: Long?) -> Unit,
) {
    companion object {
        /** For previews and screenshot tests only. */
        val Preview = DeskItemActions({ _, _ -> }, {}, { _, _, _, _ -> }, { _, _, _ -> }, {}, {}, {}, { _, _ -> }, {})
    }
}

/** Everything a tile reads besides its own data. */
internal class DeskTileEnv(
    val nowMillis: Long,
    val timeZone: TimeZone,
    val density: DeskDensity,
    val onIntent: (DeskIntent) -> Unit,
    val actions: DeskItemActions,
    val skeletonDelayMillis: Long = DESK_SKELETON_DELAY_MILLIS,
    val highlightItemId: String? = null,
)

/** One tile: dispatches the tile-level state, then the kind. */
@Composable
internal fun DeskTile(
    packed: DeskPackedTile,
    content: DeskTileContent?,
    env: DeskTileEnv,
    modifier: Modifier = Modifier,
) {
    val kind = packed.placement.kind
    val size = packed.renderSize
    val tileId = packed.placement.id
    when (content) {
        null, DeskTileContent.Loading -> DeskSkeletonTile(kind, size, env.skeletonDelayMillis, modifier)
        DeskTileContent.Error -> DeskErrorTile(kind, size, onRetry = { env.onIntent(DeskIntent.RetryTile(tileId)) }, modifier)
        is DeskTileContent.SourceGone -> DeskSourceGoneTile(
            kind = kind,
            title = content.lastKnownTitle,
            onRemove = { env.onIntent(DeskIntent.RemoveTile(tileId, DeskOpSource.TileMenu)) },
            onChooseList = { env.actions.onChooseList(tileId) },
            modifier = modifier,
        )
        is DeskTileContent.Ready -> when (val data = content.data) {
            is DeskTileData.Today -> TodayTile(data, size, env, modifier)
            is DeskTileData.NextReminder -> NextReminderTile(data.reminder, size, env, modifier)
            is DeskTileData.Checklist -> ChecklistTile(tileId, data, size, env, modifier)
            is DeskTileData.Progress -> ProgressTile(data, size, env, modifier)
            is DeskTileData.WeekAhead -> WeekAheadTile(data, size, env, modifier)
            DeskTileData.QuickCapture -> QuickCaptureTile(size, env, modifier)
            is DeskTileData.Projects -> ProjectsTile(data, size, env, modifier)
        }
    }
}

private fun DeskTileKind.icon() = when (this) {
    DeskTileKind.Today -> Icons.Outlined.EventAvailable
    DeskTileKind.NextReminder -> Icons.Outlined.NotificationsNone
    DeskTileKind.Checklist -> Icons.Outlined.Checklist
    DeskTileKind.Progress -> Icons.Outlined.Checklist
    DeskTileKind.WeekAhead -> Icons.Outlined.DateRange
    DeskTileKind.QuickCapture -> Icons.Outlined.Add
    DeskTileKind.Projects -> Icons.Outlined.FolderOpen
}

private fun DeskTileKind.shape() =
    if (this == DeskTileKind.Today) AppShapeTokens.HeaderCard else AppShapes.medium

private val HeaderPadding = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)

/** A list row's 48dp minimum — the height a [DeskFitRows] fill claims per row it wants to show. */
private val DeskRowMin = 48.dp

// ─── Today ──────────────────────────────────────────────────────────────────

@Composable
private fun TodayTile(data: DeskTileData.Today, size: DeskTileSize, env: DeskTileEnv, modifier: Modifier) {
    val tomorrow = data.heroDay == DeskHeroDay.Tomorrow
    val singleLine = size != DeskTileSize.Square && env.density != DeskDensity.Huge
    // Every undone overdue item, not only the shown rows (overflowing overdue would undercount).
    val overdue = maxOf(data.overdueCount, data.rows.count { it.overdue })
    val empty = data.rows.isEmpty() && data.overflowCount == 0 && data.recentlyDone == null
    val addLabel = stringResource(if (tomorrow) Res.string.desk_tomorrow_add else Res.string.desk_today_add)
    val onAdd = { env.onIntent(DeskIntent.AddItemFor(data.heroDay)) }

    // The tile's box comes from the grid (R = 120 at most), so its text stops growing at 1.5×: past
    // that, two rows + "N more today" no longer fit and a dropped row would make the count lie.
    DeskTileSurface(modifier, shape = AppShapeTokens.HeaderCard) { CappedFontScale(1.5f) {
        FitColumn(Modifier.fillMaxSize()) {
            // Header — icon 20 + titleMedium, the hero's one status element. Capped at 1.5× so the two
            // two-line rows of the Huge density still fit under it (§1.2).
            // Wide is one row tall: its "N more today" rides in the header instead of an overflow row.
            val overflowInHeader = size == DeskTileSize.Wide && data.overflowCount > 0
            val moreText = stringResource(
                if (tomorrow) Res.string.desk_tomorrow_more else Res.string.desk_today_more,
                data.overflowCount,
            )
            CappedFontScale(1.5f) {
            Row(
                HeaderPadding.fitPriority(FitPriority.Header).fillMaxWidth().heightIn(min = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.EventAvailable, null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(12.dp))
                Text(
                    stringResource(if (tomorrow) Res.string.desk_tile_tomorrow else Res.string.desk_tile_today),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.width(12.dp))
                // The title is never the one that shrinks; the status takes what is left and ellipsizes.
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                if (!LocalDeskTileEditing.current && !(empty && size != DeskTileSize.Wide)) {
                    when {
                        overflowInHeader -> Row(
                            Modifier.clickable(role = Role.Button) { env.onIntent(DeskIntent.OpenOverflow(data.heroDay)) },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.weight(1f, fill = false)) { DeskStatusText(moreText) }
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                        }
                        tomorrow -> DeskStatusText(stringResource(Res.string.desk_today_clear))
                        overdue > 0 -> DeskStatusText(
                            pluralStringResource(Res.plurals.desk_today_overdue, overdue, overdue),
                            MaterialTheme.colorScheme.error,
                        )
                        data.total > 0 -> Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f, fill = false)) {
                                DeskStatusText(stringResource(Res.string.desk_today_done_of, data.done, data.total))
                            }
                            if (size != DeskTileSize.Square && LocalDensity.current.fontScale <= 1.3f) {
                                Spacer(Modifier.width(12.dp))
                                AppLinearProgressIndicator(
                                    progress = { data.done.toFloat() / data.total },
                                    trackColor = AppSurface.recessed(),
                                    modifier = Modifier.width(40.dp).height(4.dp).clip(RoundedCornerShape(2.dp)),
                                )
                            }
                        }
                    }
                }
                }
            }
            }

            if (empty) {
                if (size == DeskTileSize.Wide) {
                    // 88dp: no room for the disc — the header already says "7 of 7 done".
                    DeskFooterAction(Icons.Outlined.Add, addLabel, onAdd, Modifier.fitPriority(FitPriority.Footer))
                } else {
                    TodayEmptyBody(data, Modifier.fitFill())
                    DeskFooterAction(Icons.Outlined.Add, addLabel, onAdd, Modifier.fitPriority(FitPriority.Footer))
                }
                return@FitColumn
            }

            if (size != DeskTileSize.Wide) {
                // Rows by the tile's MEASURED height: as many candidates as fit, "N more" counts the rest
                // exactly (contract invariant: candidateRows = rows + overflow). An older producer with no
                // candidates falls back to the fixed-capacity rows + its own overflow count.
                val fromCandidates = data.candidateRows.isNotEmpty()
                val candidates = if (fromCandidates) data.candidateRows else data.rows
                val beyond = if (fromCandidates) 0 else data.overflowCount
                val done = data.recentlyDone
                DeskFitRows(
                    count = candidates.size + (if (done != null) 1 else 0),
                    hiddenBeyond = beyond,
                    // The struck "recently done" row only takes a row that is free (§3.1).
                    optionalTail = if (done != null) 1 else 0,
                    modifier = Modifier.fitFill(minHeight = DeskRowMin * candidates.size.coerceAtLeast(1)),
                    overflow = { hidden ->
                        Box {
                            DeskRowDivider()
                            OverflowRow(
                                text = stringResource(if (tomorrow) Res.string.desk_tomorrow_more else Res.string.desk_today_more, hidden),
                                onClick = { env.onIntent(DeskIntent.OpenOverflow(data.heroDay)) },
                            )
                        }
                    },
                ) { i ->
                    Box(Modifier.fillMaxSize()) {
                        if (i > 0) DeskRowDivider()
                        if (i < candidates.size) {
                            TodayRow(candidates[i], singleLine, env, Modifier.fillMaxHeight())
                        } else if (done != null) {
                            TodayTaskRow(task = done, overdue = false, done = true, singleLine = singleLine, env = env, modifier = Modifier.fillMaxHeight())
                        }
                    }
                }
                // Room left under the rows (few items): the add row, first to go when it is short.
                DeskFooterAction(Icons.Outlined.Add, addLabel, onAdd, Modifier.fitPriority(FitPriority.Extra))
            } else {
            data.rows.forEachIndexed { i, row ->
                Box(Modifier.fitPriority(FitPriority.Row)) {
                    if (i > 0) DeskRowDivider()
                    TodayRow(row, singleLine, env)
                }
            }
            data.recentlyDone?.let { done ->
                Box(Modifier.fitPriority(FitPriority.Extra + 1)) {
                    if (data.rows.isNotEmpty()) DeskRowDivider()
                    TodayTaskRow(task = done, overdue = false, done = true, singleLine = singleLine, env = env)
                }
            }
            if (overflowInHeader) {
                // Already in the header.
            } else if (data.overflowCount > 0) {
                Box(Modifier.fitPriority(FitPriority.Overflow)) {
                    DeskRowDivider()
                    OverflowRow(
                        text = moreText,
                        onClick = { env.onIntent(DeskIntent.OpenOverflow(data.heroDay)) },
                    )
                }
                // Fewer rows than the tile holds (an item the reminder owns counts only as overflow):
                // the add row takes the space instead of an empty band — first to go when it is short.
                DeskFooterAction(Icons.Outlined.Add, addLabel, onAdd, Modifier.fitPriority(FitPriority.Extra))
            } else {
                DeskFooterAction(Icons.Outlined.Add, addLabel, onAdd, Modifier.fitPriority(FitPriority.Extra))
            }
            }
            if (data.showFirstRunHint) {
                Text(
                    stringResource(Res.string.desk_today_first_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fitPriority(FitPriority.Hint).padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 12.dp),
                )
            }
            if (size == DeskTileSize.Wide) Spacer(Modifier.fitFill())
        }
    } }
}

@Composable
private fun TodayEmptyBody(data: DeskTileData.Today, modifier: Modifier) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (data.done > 0) {
            Box(
                Modifier.size(48.dp).background(GistiColors.success, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(28.dp))
            }
            Spacer(Modifier.height(4.dp))
            Text(stringResource(Res.string.desk_state_all_clear), style = MaterialTheme.typography.titleMedium, maxLines = 1)
            Text(
                stringResource(Res.string.desk_today_done_of, data.done, data.total),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        } else {
            // "Free day" alone left ~40dp bands above and below it (§3 fill rule ≤ 24dp): the calm
            // twin of the done disc fills them — recessed, not `success`, nothing was achieved.
            BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                val roomForDisc = maxHeight >= FreeDayDiscMinHeight
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (roomForDisc) {
                        Box(
                            Modifier.size(48.dp).background(AppSurface.recessed(), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Outlined.EventAvailable, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(24.dp))
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    Text(stringResource(Res.string.desk_today_free_day), style = MaterialTheme.typography.titleMedium, maxLines = 1)
                }
            }
        }
    }
}

/** Below this the Free-day disc would crowd the label: the label stays alone. */
private val FreeDayDiscMinHeight = 88.dp

@Composable
private fun TodayRow(row: DeskTodayRow, singleLine: Boolean, env: DeskTileEnv, modifier: Modifier = Modifier) {
    TodayTaskRow(task = row.task, overdue = row.overdue, done = false, singleLine = singleLine, env = env, modifier = modifier)
}

@Composable
private fun TodayTaskRow(task: DeskTask, overdue: Boolean, done: Boolean, singleLine: Boolean, env: DeskTileEnv, modifier: Modifier = Modifier) {
    val item = task.item
    val due = task.dueAtMillis
    val metaColor = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
    val timeText = when {
        due == null -> null
        overdue -> deskOverdueMeta(due, env.nowMillis, env.timeZone)
        else -> deskTimeOfDay(due, env.timeZone)
    }
    val tint = rememberHighlightTint(active = env.highlightItemId == item.id)
    DeskTaskRow(
        title = item.text,
        checked = done || item.checked,
        important = item.priority > 0,
        struck = done,
        tint = tint,
        modifier = modifier,
        onToggle = { env.actions.onTaskToggle(task, !(done || item.checked)) },
        onOpen = { env.actions.onTaskOpen(task) },
        toggleTag = "desk_today_row_${item.id}_check",
        meta = if (singleLine) null else {
            {
                val meta = if (timeText != null && !overdue) {
                    stringResource(Res.string.desk_row_meta, task.listTitle, timeText)
                } else {
                    timeText ?: task.listTitle
                }
                Text(meta, style = MaterialTheme.typography.bodySmall, color = metaColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        },
        trailing = if (!singleLine) null else {
            {
                if (item.priority > 0) {
                    Icon(Icons.Outlined.Flag, null, tint = GistiColors.priorityIndicator, modifier = Modifier.padding(start = 8.dp).size(16.dp))
                }
                Text(
                    task.listTitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    // Shares the leftover with the title (2 : 1) so a narrow tile never crushes the title.
                    modifier = Modifier.padding(start = 12.dp).widthIn(max = 96.dp).weight(0.5f, fill = false),
                )
                Text(
                    timeText.orEmpty(),
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = metaColor,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 8.dp).width(64.dp),
                )
            }
        },
    )
}

/** The own-item row tint of desk-new: `primaryContainer`, fading over 2 s (DESIGN_SPEC §6). */
@Composable
private fun rememberHighlightTint(active: Boolean): Color {
    if (!active) return Color.Transparent
    val alpha = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        alpha.animateTo(0f, tween(durationMillis = 2000, easing = com.antonchuraev.homesearchchecklist.desingsystem.theme.AppMotion.EffectsEasing))
    }
    return MaterialTheme.colorScheme.primaryContainer.copy(alpha = alpha.value)
}

@Composable
private fun OverflowRow(text: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(enabled = !LocalDeskTileEditing.current, role = Role.Button, onClick = onClick)
            .padding(start = 52.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ─── Next reminder ──────────────────────────────────────────────────────────

@Composable
private fun NextReminderTile(reminder: DeskReminder?, size: DeskTileSize, env: DeskTileEnv, modifier: Modifier) {
    if (reminder == null) {
        NextReminderEmpty(size, env, modifier)
        return
    }
    val statusText = reminderStatus(reminder, env)
    val statusColor = if (reminder.missed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    val time = deskTimeOfDay(reminder.dueAtMillis, env.timeZone)
    val onOpen = { env.actions.onTaskOpen(reminder.task) }
    val tileClick = Modifier.clickable(enabled = !LocalDeskTileEditing.current, onClick = onOpen)

    DeskTileSurface(modifier) {
        val huge = env.density == DeskDensity.Huge
        when {
            size == DeskTileSize.Small && !huge -> Column(tileClick.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.SpaceBetween) {
                ReminderStatusRow(statusText, statusColor)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(reminder.task.item.text, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    Text(time, style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"))
                }
            }
            size == DeskTileSize.Wide && !huge -> Row(tileClick.fillMaxSize().padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    ReminderStatusRow(statusText, statusColor)
                    Text(reminder.task.item.text, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    reminder.task.item.note?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                CappedFontScale(1.3f) {
                    Text(time, style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"), modifier = Modifier.padding(horizontal = 8.dp))
                }
                if (reminder.dueToday) ReminderDoneButton(reminder, env)
            }
            else -> FitColumn(tileClick.fillMaxSize()) {
                ReminderStatusRow(statusText, statusColor, HeaderPadding.fitPriority(FitPriority.Header))
                Text(
                    reminder.task.item.text,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fitPriority(FitPriority.Row).padding(horizontal = 16.dp),
                )
                reminder.task.item.note?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fitPriority(FitPriority.Extra).padding(horizontal = 16.dp),
                    )
                }
                Spacer(Modifier.fitFill())
                CappedFontScale(1.3f) {
                    Text(
                        time,
                        style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = "tnum"),
                        maxLines = 1,
                        modifier = Modifier.fitPriority(FitPriority.Overflow).padding(horizontal = 16.dp),
                    )
                }
                if (reminder.dueToday) {
                    Box(Modifier.fitPriority(FitPriority.Footer).padding(start = 12.dp, bottom = 4.dp)) { ReminderDoneButton(reminder, env) }
                } else {
                    DeskFooterAction(
                        null,
                        stringResource(Res.string.desk_reminder_change_time),
                        { env.actions.onReminderChangeTime(reminder) },
                        Modifier.fitPriority(FitPriority.Footer),
                    )
                }
            }
        }
    }
}

@Composable
private fun reminderStatus(reminder: DeskReminder, env: DeskTileEnv): String {
    val whenText = if (reminder.missed) {
        stringResource(Res.string.desk_reminder_missed)
    } else {
        deskReminderWhen(reminder.dueAtMillis, env.nowMillis, env.timeZone)
    }
    val rule = reminder.repeatRule ?: return whenText
    return stringResource(Res.string.desk_reminder_status, whenText, rule.shortLabel())
}

@Composable
private fun ReminderStatusRow(text: String, color: Color, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().heightIn(min = 24.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.NotificationsNone, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** 40dp tonal "✓ Done" with a 48dp target, left-aligned under the time (§3.2). */
@Composable
private fun ReminderDoneButton(reminder: DeskReminder, env: DeskTileEnv) {
    val label = stringResource(Res.string.desk_reminder_done)
    val a11y = stringResource(Res.string.desk_reminder_done_a11y, reminder.task.item.text)
    Box(
        Modifier
            .heightIn(min = 48.dp)
            .testTag("desk_next_reminder_done")
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = !LocalDeskTileEditing.current, role = Role.Button) { env.actions.onReminderDone(reminder) }
            .clearAndSetSemantics {
                contentDescription = a11y
                role = Role.Button
            }
            .padding(horizontal = 4.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .heightIn(min = 40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.primaryContainer)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Check, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer, maxLines = 1)
        }
    }
}

@Composable
private fun NextReminderEmpty(size: DeskTileSize, env: DeskTileEnv, modifier: Modifier) {
    val onAdd = { env.onIntent(DeskIntent.AddReminder) }
    DeskTileSurface(modifier) {
        if (size != DeskTileSize.Square) {
            Column(
                Modifier.fillMaxSize().clickable(enabled = !LocalDeskTileEditing.current, onClick = onAdd).padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                DeskQuietHeader(Icons.Outlined.NotificationsNone, stringResource(Res.string.desk_tile_next_reminder))
                Text(stringResource(Res.string.desk_reminder_empty_title), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            return@DeskTileSurface
        }
        FitColumn(Modifier.fillMaxSize()) {
            DeskQuietHeader(Icons.Outlined.NotificationsNone, stringResource(Res.string.desk_tile_next_reminder), HeaderPadding.fitPriority(FitPriority.Header))
            Column(Modifier.fitFill().padding(horizontal = 16.dp), verticalArrangement = Arrangement.Center) {
                Text(stringResource(Res.string.desk_reminder_empty_title), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(stringResource(Res.string.desk_reminder_empty_body), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            DeskFooterAction(Icons.Outlined.Add, stringResource(Res.string.desk_reminder_add), onAdd, Modifier.fitPriority(FitPriority.Footer))
        }
    }
}

// ─── Checklist ──────────────────────────────────────────────────────────────

@Composable
private fun ChecklistTile(tileId: Long, data: DeskTileData.Checklist, size: DeskTileSize, env: DeskTileEnv, modifier: Modifier) {
    val open = {
        if (data.isExample || data.checklistId == null) {
            env.onIntent(DeskIntent.OpenExample(tileId))
        } else {
            env.onIntent(DeskIntent.OpenChecklist(data.checklistId, null))
        }
    }
    val allDone = data.total > 0 && data.done >= data.total
    val busy = data.materializing
    DeskTileSurface(modifier) {
        FitColumn(Modifier.fillMaxSize()) {
            DeskQuietHeader(
                Icons.Outlined.Checklist,
                data.title,
                HeaderPadding.fitPriority(FitPriority.Header).clickable(enabled = !LocalDeskTileEditing.current && !busy, onClick = open),
            ) { DeskStatusText(stringResource(Res.string.desk_count, data.done, data.total)) }

            when {
                allDone -> Row(
                    Modifier.fitFill().padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(56.dp)) {
                        AppProgressRing(checked = data.done, total = data.total, size = 56.dp, completeColor = GistiColors.success)
                    }
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(Res.string.desk_checklist_all_done, data.total), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        data.fillName?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                    }
                }
                data.uncheckedRows.isEmpty() -> Text(
                    stringResource(Res.string.desk_checklist_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fitPriority(FitPriority.Row).padding(horizontal = 16.dp, vertical = 12.dp),
                )
                else -> {
                    val row: @Composable (ChecklistFillItem, Modifier) -> Unit = { item, m ->
                        DeskTaskRow(
                            title = item.text,
                            checked = item.checked,
                            important = item.priority > 0,
                            modifier = m,
                            toggleTag = "desk_checklist_row_${item.id}_check",
                            onToggle = if (busy) null else {
                                {
                                    if (data.isExample || data.checklistId == null) {
                                        env.onIntent(DeskIntent.ToggleExampleItem(tileId, item.templateItemId ?: item.id, !item.checked))
                                    } else {
                                        env.actions.onChecklistRowToggle(tileId, data.checklistId, item, !item.checked)
                                    }
                                }
                            },
                            onOpen = if (busy) null else {
                                {
                                    if (data.isExample || data.checklistId == null) {
                                        env.onIntent(DeskIntent.OpenExample(tileId))
                                    } else {
                                        env.actions.onChecklistRowOpen(tileId, data.checklistId, item)
                                    }
                                }
                            },
                        )
                    }
                    // Large is 4 columns wide but only 2 rows tall: its rows go two abreast.
                    val perLine = if (size == DeskTileSize.Large && env.density != DeskDensity.Huge) 2 else 1
                    val lines = data.uncheckedRows.chunked(perLine)
                    // As many lines as the tile's height holds; "N more" names the unchecked items left out.
                    DeskFitRows(
                        count = lines.size,
                        modifier = Modifier.fitFill(minHeight = DeskRowMin * lines.size),
                        overflow = { hiddenLines ->
                            val hiddenItems = lines.takeLast(hiddenLines).sumOf { it.size }
                            DeskOverflowLine(stringResource(Res.string.desk_checklist_more, hiddenItems), start = 52.dp)
                        },
                    ) { i ->
                        Box(Modifier.fillMaxSize()) {
                            if (i > 0) DeskRowDivider()
                            Row(Modifier.fillMaxSize()) {
                                lines[i].forEach { item -> row(item, Modifier.weight(1f).fillMaxHeight()) }
                                if (lines[i].size < perLine) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
            if (!allDone && data.uncheckedRows.isEmpty()) Spacer(Modifier.fitFill())
            if (data.isExample && size == DeskTileSize.Large && !busy) {
                DeskFooterAction(Icons.Outlined.Add, stringResource(Res.string.desk_checklist_add_item), { env.onIntent(DeskIntent.AddItemToExample(tileId)) }, Modifier.fitPriority(FitPriority.Extra))
            }
            when {
                busy -> ChecklistFooterLine(Modifier.fitPriority(FitPriority.Footer)) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(Res.string.desk_checklist_creating), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                allDone && data.checklistId != null -> DeskFooterAction(
                    Icons.Outlined.Refresh,
                    stringResource(Res.string.desk_checklist_new_round),
                    { env.onIntent(DeskIntent.StartNewRound(data.checklistId)) },
                    Modifier.fitPriority(FitPriority.Footer),
                )
                data.isExample -> ChecklistFooterLine(Modifier.fitPriority(FitPriority.Footer)) {
                    Text(stringResource(Res.string.desk_checklist_example), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                    if (!LocalDeskTileEditing.current) {
                        AppButtonText(
                            text = stringResource(Res.string.desk_checklist_remove),
                            onClick = { env.onIntent(DeskIntent.RemoveTile(tileId, DeskOpSource.TileMenu)) },
                        )
                    }
                }
                data.fillName != null -> ChecklistFooterLine(Modifier.fitPriority(FitPriority.Footer)) {
                    Text(data.fillName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun ChecklistFooterLine(modifier: Modifier, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Box(modifier) {
        DeskRowDivider()
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

// ─── Progress ───────────────────────────────────────────────────────────────

@Composable
private fun ProgressTile(data: DeskTileData.Progress, size: DeskTileSize, env: DeskTileEnv, modifier: Modifier) {
    val open = Modifier.clickable(enabled = !LocalDeskTileEditing.current) { env.onIntent(DeskIntent.OpenChecklist(data.checklistId, null)) }
    DeskTileSurface(modifier) {
        if (size == DeskTileSize.Square) {
            FitColumn(open.fillMaxSize()) {
                DeskQuietHeader(Icons.Outlined.Checklist, data.title, HeaderPadding.fitPriority(FitPriority.Header))
                Row(Modifier.fitFill().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    AppProgressRing(checked = data.done, total = data.total, size = 72.dp, completeColor = GistiColors.success)
                    Spacer(Modifier.width(12.dp))
                    data.fillName?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        } else {
            Column(open.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.SpaceBetween) {
                DeskQuietHeader(Icons.Outlined.Checklist, data.title) {
                    DeskStatusText(stringResource(Res.string.desk_count, data.done, data.total))
                }
                data.fillName?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                AppLinearProgressIndicator(
                    progress = { if (data.total == 0) 0f else data.done.toFloat() / data.total },
                    trackColor = AppSurface.recessed(),
                    color = if (data.total > 0 && data.done >= data.total) GistiColors.success else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                )
            }
        }
    }
}

// ─── Week ahead ─────────────────────────────────────────────────────────────

@Composable
private fun WeekAheadTile(data: DeskTileData.WeekAhead, size: DeskTileSize, env: DeskTileEnv, modifier: Modifier) {
    val editing = LocalDeskTileEditing.current
    val dayLabels = data.days.map { day ->
        val date = LocalDate.fromEpochDays(day.epochDay.toInt())
        Triple(day, stringResource(weekdayAbbrRes(date.dayOfWeek.isoDayNumber)), date.day)
    }
    val itemsWords = dayLabels.map { (day, _, _) -> pluralStringResource(Res.plurals.desk_week_items_a11y, day.dots, day.dots) }
    val openWords = dayLabels.map { (_, abbr, num) -> stringResource(Res.string.desk_week_open_day_a11y, abbr, num) }
    DeskTileSurface(modifier) { CappedFontScale(1.3f) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // Per-day targets only when each column is a full 48dp target (§3.5).
            val perDay = maxWidth / 7 >= 48.dp
            val whole = if (perDay || editing) {
                Modifier
            } else {
                Modifier
                    .clickable { env.onIntent(DeskIntent.OpenWeekDay(null)) }
                    .semantics {
                        customActions = data.days.mapIndexed { i, day ->
                            CustomAccessibilityAction(openWords[i]) { env.onIntent(DeskIntent.OpenWeekDay(day.epochDay)); true }
                        }
                    }
            }
            Column(whole.fillMaxSize().padding(horizontal = 8.dp, vertical = 8.dp)) {
                if (size == DeskTileSize.Large) {
                    DeskQuietHeader(Icons.Outlined.DateRange, stringResource(Res.string.desk_tile_week), Modifier.padding(start = 8.dp, top = 4.dp, bottom = 4.dp))
                }
                // Large is two rows tall: a bare strip left ~80dp of empty tile around it (§3 fill rule).
                // Each day becomes a full-height recessed column — a week calendar, today tinted.
                val large = size == DeskTileSize.Large
                Row(
                    Modifier.fillMaxWidth().weight(1f).padding(end = if (editing) 36.dp else 0.dp),
                    horizontalArrangement = if (large) Arrangement.spacedBy(4.dp) else Arrangement.Start,
                ) {
                    dayLabels.forEachIndexed { i, (day, abbr, num) ->
                        val dayClick = if (perDay && !editing) {
                            Modifier.clickable(role = Role.Button) { env.onIntent(DeskIntent.OpenWeekDay(day.epochDay)) }
                        } else {
                            Modifier
                        }
                        val cell = if (large) {
                            Modifier
                                .padding(top = 4.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (day.isToday) MaterialTheme.colorScheme.primaryContainer else AppSurface.recessed())
                        } else {
                            Modifier
                        }
                        Column(
                            Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .then(cell)
                                .then(dayClick)
                                .semantics(mergeDescendants = true) { contentDescription = "${openWords[i]}, ${itemsWords[i]}" },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = if (large) Arrangement.SpaceEvenly else Arrangement.Center,
                        ) {
                            Text(
                                abbr,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (day.isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                            if (!large) Spacer(Modifier.height(2.dp))
                            CappedFontScale(1.3f) {
                                Box(
                                    Modifier
                                        .size(32.dp)
                                        .background(if (day.isToday) MaterialTheme.colorScheme.primary else Color.Transparent, CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        num.toString(),
                                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                        color = if (day.isToday) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                    )
                                }
                            }
                            val dots: @Composable () -> Unit = {
                                Row(Modifier.height(4.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                    repeat(day.dots.coerceAtMost(3)) {
                                        Box(Modifier.size(4.dp).background(MaterialTheme.colorScheme.onSurfaceVariant, CircleShape))
                                    }
                                }
                            }
                            if (large) {
                                // A tall cell has room: the dots take their own slot of the even spacing.
                                dots()
                            } else {
                                // The dots hang under the disc without taking height: most days have none, and
                                // a reserved 8dp row read as an empty band under the whole strip (device check).
                                Box(Modifier.height(0.dp).wrapContentHeight(Alignment.Top, unbounded = true)) {
                                    Box(Modifier.padding(top = 4.dp)) { dots() }
                                }
                            }
                        }
                    }
                }
            }
        }
    } }
}

// ─── Quick capture ──────────────────────────────────────────────────────────

@Composable
private fun QuickCaptureTile(size: DeskTileSize, env: DeskTileEnv, modifier: Modifier) {
    val buttons = listOf(
        Triple(DeskCaptureKind.Photo, Icons.Outlined.PhotoCamera, Res.string.desk_capture_photo),
        Triple(DeskCaptureKind.Pdf, Icons.Outlined.Description, Res.string.desk_capture_pdf),
        Triple(DeskCaptureKind.Link, Icons.Outlined.Link, Res.string.desk_capture_link),
    )
    // Capped at 1.3×: the box is one grid row (≤ 120dp) and a one-word label cannot wrap, so a
    // larger scale clips "Photo" mid-word — worse than holding the label at 1.3× (§1.2).
    DeskTileSurface(modifier) { CappedFontScale(1.3f) {
        Column(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp)) {
            DeskQuietHeader(Icons.Outlined.Add, stringResource(Res.string.desk_capture_title))
            Spacer(Modifier.height(8.dp))
            val button: @Composable (Modifier, Triple<DeskCaptureKind, androidx.compose.ui.graphics.vector.ImageVector, org.jetbrains.compose.resources.StringResource>) -> Unit = { m, (kind, icon, label) ->
                Row(
                    m
                        .heightIn(min = 40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(AppSurface.recessed())
                        .clickable(enabled = !LocalDeskTileEditing.current, role = Role.Button) { env.onIntent(DeskIntent.Capture(kind)) }
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(icon, null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(label), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center, maxLines = 2)
                }
            }
            if (size == DeskTileSize.Square) {
                Column(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)) {
                    buttons.forEach { button(Modifier.fillMaxWidth(), it) }
                }
            } else {
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    buttons.forEach { button(Modifier.weight(1f), it) }
                }
            }
        }
    } }
}

// ─── Projects ───────────────────────────────────────────────────────────────

@Composable
private fun ProjectsTile(data: DeskTileData.Projects, size: DeskTileSize, env: DeskTileEnv, modifier: Modifier) {
    val editing = LocalDeskTileEditing.current
    val title = stringResource(Res.string.desk_tile_projects)
    if (data.projectCount == 0 || data.top.isEmpty()) {
        DeskTileSurface(modifier) {
            if (size == DeskTileSize.Small) {
                Column(
                    Modifier.fillMaxSize().clickable(enabled = !editing) { env.onIntent(DeskIntent.NewProject) }.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    DeskQuietHeader(Icons.Outlined.FolderOpen, title)
                    Text(stringResource(Res.string.desk_projects_empty_title), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            } else {
                FitColumn(Modifier.fillMaxSize()) {
                    DeskQuietHeader(Icons.Outlined.FolderOpen, title, HeaderPadding.fitPriority(FitPriority.Header))
                    Column(Modifier.fitFill().padding(horizontal = 16.dp), verticalArrangement = Arrangement.Center) {
                        Text(stringResource(Res.string.desk_projects_empty_title), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(stringResource(Res.string.desk_projects_empty_body), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                    DeskFooterAction(Icons.Outlined.Add, stringResource(Res.string.desk_projects_new), { env.onIntent(DeskIntent.NewProject) }, Modifier.fitPriority(FitPriority.Footer))
                }
            }
        }
        return
    }
    DeskTileSurface(modifier) {
        if (size == DeskTileSize.Small) {
            val top = data.top.first()
            val more = (data.projectCount - 1).coerceAtLeast(0)
            Column(
                Modifier.fillMaxSize().clickable(enabled = !editing) { env.onIntent(DeskIntent.OpenProject(null)) }.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                DeskQuietHeader(Icons.Outlined.FolderOpen, title) { DeskStatusText(data.projectCount.toString()) }
                Column {
                    Text(top.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val open = stringResource(Res.string.desk_projects_open, top.openCount)
                    val sub = if (more > 0) {
                        stringResource(Res.string.desk_row_meta, open, pluralStringResource(Res.plurals.desk_projects_more, more, more))
                    } else {
                        open
                    }
                    Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        } else {
            FitColumn(Modifier.fillMaxSize()) {
                DeskQuietHeader(
                    Icons.Outlined.FolderOpen,
                    title,
                    HeaderPadding.fitPriority(FitPriority.Header).clickable(enabled = !editing) { env.onIntent(DeskIntent.OpenProject(null)) },
                ) { DeskStatusText(data.projectCount.toString()) }
                // As many projects as the tile's height holds; the rest — capped list included — is "N more".
                DeskFitRows(
                    count = data.top.size,
                    hiddenBeyond = (data.projectCount - data.top.size).coerceAtLeast(0),
                    modifier = Modifier.fitFill(minHeight = DeskRowMin * data.top.size),
                    overflow = { hidden -> DeskOverflowLine(pluralStringResource(Res.plurals.desk_projects_more, hidden, hidden)) },
                ) { i ->
                    val p = data.top[i]
                    Box(Modifier.fillMaxSize()) {
                        if (i > 0) DeskRowDivider()
                        Row(
                            Modifier
                                .fillMaxSize()
                                .heightIn(min = 48.dp)
                                .clickable(enabled = !editing) { env.onIntent(DeskIntent.OpenProject(p.checklistId)) }
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(p.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                stringResource(Res.string.desk_projects_open, p.openCount),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

// ─── Tile-level states ──────────────────────────────────────────────────────

@Composable
private fun TileTitleHeader(kind: DeskTileKind, modifier: Modifier = Modifier) {
    DeskQuietHeader(kind.icon(), kind.label(), modifier)
}

/** Skeleton per tile, only after [delayMillis] (§3 common states) — a fast read never flashes it. */
@Composable
internal fun DeskSkeletonTile(kind: DeskTileKind, size: DeskTileSize, delayMillis: Long, modifier: Modifier) {
    var visible by remember { mutableStateOf(delayMillis <= 0L) }
    if (!visible) {
        LaunchedEffect(Unit) {
            delay(delayMillis)
            visible = true
        }
    }
    DeskTileSurface(modifier, shape = kind.shape()) {
        if (!visible) return@DeskTileSurface
        FitColumn(Modifier.fillMaxSize()) {
            TileTitleHeader(kind, HeaderPadding.fitPriority(FitPriority.Header))
            repeat(if (size.rows == 1) 1 else 3) { i ->
                Box(Modifier.fitPriority(FitPriority.Row)) {
                    if (i > 0) DeskRowDivider()
                    Row(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(24.dp).background(AppSurface.recessed(), CircleShape))
                        Spacer(Modifier.width(12.dp))
                        AppSkeletonLine(widthFraction = listOf(0.72f, 0.55f, 0.84f)[i], modifier = Modifier.weight(1f))
                    }
                }
            }
            Spacer(Modifier.fitFill())
        }
    }
}

@Composable
private fun DeskErrorTile(kind: DeskTileKind, size: DeskTileSize, onRetry: () -> Unit, modifier: Modifier) {
    DeskTileSurface(modifier, shape = kind.shape()) {
        if (size.rows == 1) {
            Row(
                Modifier.fillMaxSize().clickable(enabled = !LocalDeskTileEditing.current, role = Role.Button, onClick = onRetry).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.CloudOff, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(Res.string.desk_tile_error_title), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(stringResource(Res.string.desk_tile_error_body), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Icon(Icons.Outlined.Refresh, stringResource(Res.string.desk_tile_retry), tint = MaterialTheme.colorScheme.onSurface)
            }
            return@DeskTileSurface
        }
        FitColumn(Modifier.fillMaxSize()) {
            TileTitleHeader(kind, HeaderPadding.fitPriority(FitPriority.Header))
            Column(Modifier.fitFill().padding(horizontal = 16.dp), verticalArrangement = Arrangement.Center) {
                Icon(Icons.Outlined.CloudOff, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(24.dp))
                Spacer(Modifier.height(8.dp))
                Text(stringResource(Res.string.desk_tile_error_title), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(stringResource(Res.string.desk_tile_error_body), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            DeskFooterAction(Icons.Outlined.Refresh, stringResource(Res.string.desk_tile_retry), onRetry, Modifier.fitPriority(FitPriority.Footer))
        }
    }
}

@Composable
private fun DeskSourceGoneTile(kind: DeskTileKind, title: String?, onRemove: () -> Unit, onChooseList: () -> Unit, modifier: Modifier) {
    DeskTileSurface(modifier) {
        FitColumn(Modifier.fillMaxSize()) {
            TileTitleHeader(kind, HeaderPadding.fitPriority(FitPriority.Header))
            Column(Modifier.fitFill().padding(horizontal = 16.dp), verticalArrangement = Arrangement.Center) {
                Text(
                    if (title != null) stringResource(Res.string.desk_tile_gone_title, title) else stringResource(Res.string.desk_tile_gone_unknown),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(stringResource(Res.string.desk_tile_gone_body), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            ChecklistFooterLine(Modifier.fitPriority(FitPriority.Footer)) {
                if (!LocalDeskTileEditing.current) {
                    AppButtonText(stringResource(Res.string.desk_checklist_remove), onRemove)
                    Spacer(Modifier.weight(1f))
                    AppButtonText(stringResource(Res.string.desk_tile_choose_list), onChooseList)
                }
            }
        }
    }
}
