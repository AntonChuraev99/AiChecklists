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
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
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
import androidx.compose.material.icons.outlined.Repeat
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
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButtonText
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppLinearProgressIndicator
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppProgressRing
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppSkeletonLine
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppProgressRingDefaults
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppAccent
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppAccentColors
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDeskColors
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDeskShapes
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapeTokens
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
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskWeekAgendaRow
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DESK_SKELETON_DELAY_MILLIS
import kotlinx.coroutines.delay
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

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
    /** A tick on a Week ahead agenda row: [onTaskToggle] with the Week surface (analytics). */
    val onWeekTaskToggle: (task: DeskTask, checked: Boolean) -> Unit,
) {
    companion object {
        /** For previews and screenshot tests only. */
        val Preview = DeskItemActions({ _, _ -> }, {}, { _, _, _, _ -> }, { _, _, _ -> }, {}, {}, {}, { _, _ -> }, {}, { _, _ -> })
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
    // The list a per-list tile shows, for its plate colour before its data is there (skeleton, error).
    val listKey = (packed.placement.binding as? com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileBinding.Checklist)?.checklistId ?: tileId
    // R5 rule 3: task rows grow with the grid row.
    androidx.compose.runtime.CompositionLocalProvider(LocalDeskRowMin provides deskRowMinFor(deskRowUnit(env.density))) {
        when (content) {
            null, DeskTileContent.Loading -> DeskSkeletonTile(kind, size, env.skeletonDelayMillis, modifier, listKey)
            DeskTileContent.Error -> DeskErrorTile(kind, size, onRetry = { env.onIntent(DeskIntent.RetryTile(tileId)) }, modifier, listKey)
            is DeskTileContent.SourceGone -> DeskSourceGoneTile(
                kind = kind,
                title = content.lastKnownTitle,
                onRemove = { env.onIntent(DeskIntent.RemoveTile(tileId, DeskOpSource.TileMenu)) },
                onChooseList = { env.actions.onChooseList(tileId) },
                modifier = modifier,
                listKey = listKey,
            )
            is DeskTileContent.Ready -> when (val data = content.data) {
                is DeskTileData.Today -> TodayTile(
                    data,
                    size,
                    env,
                    modifier,
                    // A hand-built value (previews, older fixtures) may carry only recentlyDone.
                    doneTodayIn = data.doneToday.ifEmpty { listOfNotNull(data.recentlyDone) },
                    tomorrowTask = data.tomorrowNext,
                )
                is DeskTileData.NextReminder -> NextReminderTile(data.reminder, size, env, modifier)
                is DeskTileData.Checklist -> ChecklistTile(tileId, data, size, env, modifier)
                is DeskTileData.Progress -> ProgressTile(data, size, env, modifier)
                is DeskTileData.WeekAhead -> WeekAheadTile(data, size, env, modifier)
                DeskTileData.QuickCapture -> QuickCaptureTile(size, env, modifier)
                is DeskTileData.Projects -> ProjectsTile(data, size, env, modifier)
            }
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

internal fun DeskTileKind.shape() =
    if (this == DeskTileKind.Today) AppDeskShapes.TodayTile else AppDeskShapes.Tile

/**
 * The accent of a kind's header plate (R5 rule 1): every tile has one except Quick capture (its buttons
 * carry the colour) and Week (the strip is its header). Checklist and Progress take the list's own
 * accent ([listKey] — the same hue as its chip on Today and its avatar in the Inbox).
 */
internal fun DeskTileKind.plateAccent(listKey: Long): AppAccent? = when (this) {
    DeskTileKind.Today -> AppAccent.Blue
    DeskTileKind.NextReminder -> AppAccent.Peach
    DeskTileKind.Checklist, DeskTileKind.Progress -> AppDeskColors.accentFor(listKey)
    DeskTileKind.Projects -> AppAccent.Amber
    DeskTileKind.QuickCapture, DeskTileKind.WeekAhead -> null
}

/** A title-only header: 12 over / 4 under its 24dp line — the §3 40dp header. */
private val HeaderPadding = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)

/** A header with a 32dp plate keeps the same 40dp: 8 over, nothing under. */
private val PlateHeaderPadding = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp)

/** The Today header's height at 1× — 8dp top padding + the 32dp plate (§3 40dp header). */
private val TodayHeaderMin = 40.dp

/** A list row's 48dp minimum — the height a [DeskFitRows] fill claims per row it wants to show. */
private val DeskRowMin = 48.dp

// ─── Today ──────────────────────────────────────────────────────────────────

/**
 * The Today tile. [doneToday] and [tomorrowTask] are the R5 ladder fillers (struck rows done today, then
 * one "Tomorrow" row), from [DeskTileData.Today.doneToday] / [DeskTileData.Today.tomorrowNext].
 */
@Composable
internal fun TodayTile(
    data: DeskTileData.Today,
    size: DeskTileSize,
    env: DeskTileEnv,
    modifier: Modifier,
    doneTodayIn: List<DeskTask> = listOfNotNull(data.recentlyDone),
    tomorrowTask: DeskTask? = null,
) {
    val tomorrow = data.heroDay == DeskHeroDay.Tomorrow
    // A Tomorrow hero (evening rule §1.4) lists tomorrow's items: today's struck rows do not belong under
    // them, so that rung of the ladder is not drawn.
    val doneToday = if (tomorrow) emptyList() else doneTodayIn
    val singleLine = size != DeskTileSize.Square && env.density != DeskDensity.Huge
    // R5 rule 4: a narrow row (Square, or any tile past 1.3×) wraps its title to two lines first.
    val narrow = size == DeskTileSize.Square || env.density == DeskDensity.Huge
    // Every undone overdue item, not only the shown rows (overflowing overdue would undercount).
    val overdue = maxOf(data.overdueCount, data.rows.count { it.overdue })
    val fromCandidates = data.candidateRows.isNotEmpty()
    val pending = if (fromCandidates) data.candidateRows else data.rows
    val beyond = if (fromCandidates) 0 else data.overflowCount
    // The tomorrow filler only on a Today hero: on a Tomorrow hero tomorrow's items ARE the rows.
    val tomorrowRow = tomorrowTask?.takeIf { !tomorrow }
    val empty = pending.isEmpty() && beyond == 0
    val addLabel = stringResource(if (tomorrow) Res.string.desk_tomorrow_add else Res.string.desk_today_add)
    val onAdd = { env.onIntent(DeskIntent.AddItemFor(data.heroDay)) }

    // The tile's box comes from the grid (R = 120 at most), so its text stops growing at 1.5×: past
    // that, two rows + "N more today" no longer fit and a dropped row would make the count lie.
    val blue = AppDeskColors.accent(AppAccent.Blue)
    DeskTileSurface(modifier, shape = AppDeskShapes.TodayTile) { CappedFontScale(1.5f) {
        FitColumn(Modifier.fillMaxSize()) {
            // Header — the hero's 32dp blue plate + 18sp Bold title, one status element (R4.3). Capped at
            // 1.5× so the two two-line rows of the Huge density still fit under it (§1.2).
            // Wide is one row tall: its "N more today" rides in the header instead of an overflow row.
            val overflowInHeader = size == DeskTileSize.Wide && data.overflowCount > 0
            // Wide is header + one row: no room for the "Add for today" row, so the add moves into the
            // header as a round "+" (owner decision). Empty Wide keeps its footer — it has the room.
            val addInHeader = size == DeskTileSize.Wide && !empty && !LocalDeskTileEditing.current
            val moreText = stringResource(
                if (tomorrow) Res.string.desk_tomorrow_more else Res.string.desk_today_more,
                data.overflowCount,
            )
            // Large / Square: the header opens the day's list. Their rows are fitted to the measured height,
            // and when only one row fits, "N more today" yields rather than leave zero rows (deskFitRows) —
            // this header has no count of its own and no other way in, so the hidden tasks stay one tap away
            // here whatever the fit decided (diff review 2026-12-10). Wide keeps its "N more today" status
            // link and its "+" in the header instead; an empty tile has nothing hidden.
            val headerOpensDay = size != DeskTileSize.Wide && !empty && !LocalDeskTileEditing.current
            // Large: the round "+" joins the header only when the ladder's "Add for today" row is not drawn
            // (a full tile: rows + "N more") — one way to add, never two (owner decision 2026-12-11).
            val headerAddWhenRowHidden = size == DeskTileSize.Large && !empty && !LocalDeskTileEditing.current
            val header: @Composable (headerAdd: Boolean, headerModifier: Modifier) -> Unit = { headerAdd, headerModifier ->
            CappedFontScale(1.5f) {
            Row(
                // 32dp plate, not 36: the §3 40dp header holds. A 36dp plate made it 44dp, and the Wide
                // tile (88dp = header + one 48dp row) dropped its only row, the Large one its "Add for today".
                headerModifier
                    .then(
                        if (headerOpensDay) {
                            Modifier.testTag("desk_today_header").clickable(role = Role.Button) { env.onIntent(DeskIntent.OpenOverflow(data.heroDay)) }
                        } else {
                            Modifier
                        },
                    )
                    .then(PlateHeaderPadding)
                    .fillMaxWidth()
                    .heightIn(min = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val plate: @Composable () -> Unit = { DeskIconPlate(Icons.Outlined.EventAvailable, blue, iconSize = 20.dp) }
                val title: @Composable () -> Unit = {
                    Text(
                        stringResource(if (tomorrow) Res.string.desk_tile_tomorrow else Res.string.desk_tile_today),
                        style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val status: (@Composable () -> Unit)? = if (LocalDeskTileEditing.current || (empty && size != DeskTileSize.Wide)) null else { {
                    when {
                        overflowInHeader -> Row(
                            Modifier.clickable(role = Role.Button) { env.onIntent(DeskIntent.OpenOverflow(data.heroDay)) },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.weight(1f, fill = false)) { DeskStatusText(moreText, blue.text) }
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = blue.text, modifier = Modifier.size(20.dp))
                        }
                        tomorrow -> DeskStatusText(stringResource(Res.string.desk_today_clear), blue.text)
                        overdue > 0 -> DeskStatusText(
                            pluralStringResource(Res.plurals.desk_today_overdue, overdue, overdue),
                            MaterialTheme.colorScheme.error,
                        )
                        data.total > 0 -> {
                            // Square is 2 columns: "3 of 7 done" ellipsized beside the 18sp title — "3/7".
                            val doneOf = if (size == DeskTileSize.Square) Res.string.desk_count else Res.string.desk_today_done_of
                            TodayDoneStatus(
                                text = stringResource(doneOf, data.done, data.total),
                                progress = data.done.toFloat() / data.total,
                                showBar = size != DeskTileSize.Square && LocalDensity.current.fontScale <= 1.3f,
                                accent = blue,
                            )
                        }
                    }
                } }
                if (size == DeskTileSize.Square || (headerAdd && size != DeskTileSize.Wide)) {
                    // Two columns at 1.3× left the status a lone "…" beside the 18sp title (audit
                    // 2026-12-10): the plate yields first, then the status — never an ellipsis for a count.
                    // Large with its header "+" yields the same way, so the "+" never pushes the count out.
                    DeskHeaderFit(plate = plate, title = title, status = status, modifier = Modifier.weight(1f))
                } else {
                    plate()
                    Spacer(Modifier.width(10.dp))
                    title()
                    Spacer(Modifier.width(12.dp))
                    // The title is never the one that shrinks; the status takes what is left and ellipsizes.
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { status?.invoke() }
                }
                if (headerAdd) {
                    Spacer(Modifier.width(8.dp))
                    TodayHeaderAddButton(addLabel, onAdd, blue)
                }
            }
            }
            }

            if (empty || size == DeskTileSize.Wide) header(addInHeader, Modifier.fitPriority(FitPriority.Header))

            if (empty) {
                if (size == DeskTileSize.Wide) {
                    // 88dp: no room for the disc — the header already says "7 of 7 done".
                    DeskFooterAction(Icons.Outlined.Add, addLabel, onAdd, Modifier.fitPriority(FitPriority.Footer), color = blue.text)
                } else {
                    // R5: the disc and its line at the top, then the ladder's fillers (struck rows done today,
                    // one "Tomorrow" row) as far as the room holds, the add row on the foot.
                    TodayEmptyBody(data, Modifier.fitPriority(FitPriority.Row))
                    val fillers = doneToday.size + (if (tomorrowRow != null) 1 else 0)
                    DeskFitRows(
                        count = fillers,
                        optionalTail = fillers,
                        modifier = Modifier.fitFill(),
                        overflow = {},
                    ) { i ->
                        Box(Modifier.fillMaxSize()) {
                            DeskRowDivider()
                            TodayLadderRow(i, doneToday, tomorrowRow, singleLine, narrow, env)
                        }
                    }
                    DeskFooterAction(Icons.Outlined.Add, addLabel, onAdd, Modifier.fitPriority(FitPriority.Footer), color = blue.text)
                }
                return@FitColumn
            }

            if (size != DeskTileSize.Wide) {
                // Rows by the tile's MEASURED height: as many candidates as fit, "N more" counts the rest
                // exactly (contract invariant: candidateRows = rows + overflow). An older producer with no
                // candidates falls back to the fixed-capacity rows + its own overflow count.
                val candidates = pending
                // The R5 ladder under the pending rows, in order: struck rows done today, one "Tomorrow" row,
                // "Add for today". All optional — shown only when every pending row fits and nothing is left
                // out, each only if it fits whole, and they yield in reverse (the add row first).
                val fillers = doneToday.size + (if (tomorrowRow != null) 1 else 0)
                val addIndex = candidates.size + fillers
                // The header and the rows in one layout: whether the header carries the "+" follows from
                // which rows the measured fit draws (the add row drawn → no "+").
                DeskHeadedRows(
                    modifier = Modifier.fitFill(minHeight = TodayHeaderMin + LocalDeskRowMin.current * (candidates.size.coerceAtLeast(1) + if (beyond > 0) 1 else 0)),
                    headerAddWhenRowHidden = headerAddWhenRowHidden,
                    rowIndex = addIndex,
                    header = { headerAdd -> header(headerAdd, Modifier) },
                ) { onFit ->
                DeskFitRows(
                    count = addIndex + 1,
                    hiddenBeyond = beyond,
                    optionalTail = fillers + 1,
                    // Rows + their "N more" line when items are already left out: the add row goes before a
                    // row does (audit 2026-12-10: Large showed 1 of 2 rows, "3 more today" and the add row).
                    modifier = Modifier.fillMaxSize(),
                    onFit = onFit,
                    overflow = { hidden ->
                        Box {
                            DeskRowDivider()
                            OverflowRow(
                                // Square is 2 columns: "3 more today" wrapped or read "3 more …" there; the
                                // tile already names the day, so it says "3 more" (audit 2026-12-10).
                                text = stringResource(
                                    when {
                                        size == DeskTileSize.Square -> Res.string.desk_today_more_compact
                                        tomorrow -> Res.string.desk_tomorrow_more
                                        else -> Res.string.desk_today_more
                                    },
                                    hidden,
                                ),
                                onClick = { env.onIntent(DeskIntent.OpenOverflow(data.heroDay)) },
                            )
                        }
                    },
                    // A pending row that fits only on one line is drawn that way rather than left out.
                    compactRow = { i ->
                        Box(Modifier.fillMaxSize()) {
                            if (i > 0) DeskRowDivider()
                            TodayRow(candidates[i], singleLine, env, Modifier.fillMaxHeight(), compact = true)
                        }
                    },
                ) { i ->
                    if (i == addIndex) {
                        // The ladder's last step: room left under the rows is where the next task goes.
                        DeskFooterAction(Icons.Outlined.Add, addLabel, onAdd, color = blue.text)
                    } else {
                        Box(Modifier.fillMaxSize()) {
                            if (i > 0) DeskRowDivider()
                            if (i < candidates.size) {
                                TodayRow(candidates[i], singleLine, env, Modifier.fillMaxHeight(), titleMaxLines = if (narrow) 2 else 1, narrow = narrow)
                            } else {
                                TodayLadderRow(i - candidates.size, doneToday, tomorrowRow, singleLine, narrow, env)
                            }
                        }
                    }
                }
                }
            } else {
            data.rows.forEachIndexed { i, row ->
                Box(Modifier.fitPriority(FitPriority.Row)) {
                    if (i > 0) DeskRowDivider()
                    // Wide is one row tall: its title stays on one line even past 1.3× (a two-line row
                    // would not fit under the header and the tile would lose its only row).
                    TodayRow(row, singleLine, env)
                }
            }
            doneToday.firstOrNull()?.let { done ->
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
            }
            // Wide's add is the header "+" (addInHeader) — never also a footer row.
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

/**
 * "3 of 7 done" + its 48dp bar, measured: the bar goes when the count would not fit whole beside it
 * (Wide at 375dp / 1.3× with the header "+"). The count only ellipsizes once the bar is already gone.
 */
@Composable
private fun TodayDoneStatus(text: String, progress: Float, showBar: Boolean, accent: AppAccentColors) {
    Layout(
        content = {
            Box(Modifier.layoutId(TodayStatusText)) { DeskStatusText(text, accent.text) }
            if (showBar) {
                AppLinearProgressIndicator(
                    progress = { progress },
                    color = accent.ink,
                    trackColor = accent.tint,
                    modifier = Modifier.layoutId(TodayStatusBar).width(48.dp).height(6.dp).clip(AppShapeTokens.Pill),
                )
            }
        },
    ) { measurables, constraints ->
        val gap = 10.dp.roundToPx()
        val textM = measurables.first { it.layoutId == TodayStatusText }
        val barM = measurables.firstOrNull { it.layoutId == TodayStatusBar }
        val bar = barM?.measure(Constraints())
        val need = textM.maxIntrinsicWidth(Int.MAX_VALUE)
        // Unbounded (a parent asking its intrinsic width, DeskHeaderFit): the whole count + bar.
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else need + (if (bar != null) gap + bar.width else 0)
        val keepBar = bar != null && need + gap + bar.width <= width
        val textW = if (keepBar) width - gap - bar!!.width else width
        val textP = textM.measure(Constraints(maxWidth = textW.coerceAtLeast(0)))
        val rowW = textP.width + if (keepBar) gap + bar!!.width else 0
        val h = maxOf(textP.height, if (keepBar) bar!!.height else 0)
        layout(rowW, h) {
            textP.placeRelative(0, (h - textP.height) / 2)
            if (keepBar) bar!!.placeRelative(textP.width + gap, (h - bar.height) / 2)
        }
    }
}

private object TodayStatusText
private object TodayStatusBar

/**
 * The Wide Today's add: a 32dp blue disc that keeps the header's 40dp — the 48dp touch target hangs
 * 8dp over every side of the disc, outside the slot it reports, so the one row under it still fits.
 */
@Composable
private fun TodayHeaderAddButton(label: String, onClick: () -> Unit, accent: AppAccentColors) {
    Box(
        Modifier
            .layout { m, _ ->
                val target = 48.dp.roundToPx()
                val disc = 32.dp.roundToPx()
                val p = m.measure(Constraints.fixed(target, target))
                layout(disc, disc) { p.placeRelative((disc - target) / 2, (disc - target) / 2) }
            }
            .testTag("desk_today_add")
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(32.dp).background(accent.tint, CircleShape), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Add, contentDescription = null, tint = accent.text, modifier = Modifier.size(20.dp))
        }
    }
}

/**
 * All done / free day (R5): a 40dp disc beside its line, at the top of the tile — green with a tick when
 * something was done, the calm blue tint when the day was free (nothing was achieved).
 */
@Composable
private fun TodayEmptyBody(data: DeskTileData.Today, modifier: Modifier) {
    val allDone = data.done > 0
    val blue = AppDeskColors.accent(AppAccent.Blue)
    DeskDiscLine(
        disc = {
            if (allDone) {
                Box(Modifier.size(40.dp).background(GistiColors.success, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(24.dp))
                }
            } else {
                Box(Modifier.size(40.dp).background(blue.tint, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.EventAvailable, null, tint = blue.text, modifier = Modifier.size(22.dp))
                }
            }
        },
        title = stringResource(if (allDone) Res.string.desk_state_all_clear else Res.string.desk_today_free_day),
        meta = if (allDone) stringResource(Res.string.desk_today_done_of, data.done, data.total) else null,
        modifier = modifier,
    )
}

/**
 * A 40dp disc beside a one-line title and an optional meta line — the all-done / empty line of a tile
 * (R5). Top-aligned, never centred in the tile.
 */
@Composable
private fun DeskDiscLine(
    disc: @Composable () -> Unit,
    title: String,
    meta: String?,
    modifier: Modifier = Modifier,
    yieldToHeight: Boolean = false,
) {
    val line: @Composable (showDisc: Boolean, titleLines: Int, showMeta: Boolean) -> Unit = { showDisc, titleLines, showMeta ->
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showDisc) {
                disc()
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = deskRowTitleStrongStyle(), maxLines = titleLines, overflow = TextOverflow.Ellipsis)
                if (meta != null && showMeta) {
                    Text(meta, style = deskMetaStyle(), color = AppDeskColors.tileMeta(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
    if (!yieldToHeight) {
        Box(modifier) { line(true, 2, true) }
        return
    }
    // In the height it is given (a FitColumn fill), the first form that fits whole: the disc goes first,
    // then the title to one line, then the meta — top-aligned, never centred.
    DeskFirstFitHeight(DiscLineForms.size, modifier) { i ->
        val f = DiscLineForms[i]
        line(f.disc, f.titleLines, f.meta)
    }
}

private class DiscLineForm(val disc: Boolean, val titleLines: Int, val meta: Boolean)

private val DiscLineForms = listOf(
    DiscLineForm(disc = true, titleLines = 2, meta = true),
    DiscLineForm(disc = false, titleLines = 2, meta = true),
    DiscLineForm(disc = false, titleLines = 1, meta = true),
    DiscLineForm(disc = false, titleLines = 1, meta = false),
)

/** Ladder filler [i]: the struck rows done today first, then the one "Tomorrow" row. */
@Composable
private fun TodayLadderRow(i: Int, doneToday: List<DeskTask>, tomorrowTask: DeskTask?, singleLine: Boolean, narrow: Boolean, env: DeskTileEnv) {
    if (i < doneToday.size) {
        TodayTaskRow(task = doneToday[i], overdue = false, done = true, singleLine = singleLine, env = env, modifier = Modifier.fillMaxHeight(), narrow = narrow)
    } else if (tomorrowTask != null) {
        TodayTaskRow(
            task = tomorrowTask,
            overdue = false,
            done = false,
            singleLine = singleLine,
            env = env,
            modifier = Modifier.fillMaxHeight(),
            timeLabel = stringResource(Res.string.desk_row_tomorrow),
            narrow = narrow,
        )
    }
}

@Composable
private fun TodayRow(row: DeskTodayRow, singleLine: Boolean, env: DeskTileEnv, modifier: Modifier = Modifier, titleMaxLines: Int = 1, narrow: Boolean = false, compact: Boolean = false) {
    TodayTaskRow(task = row.task, overdue = row.overdue, done = false, singleLine = singleLine, env = env, modifier = modifier, titleMaxLines = titleMaxLines, narrow = narrow, compact = compact)
}

/**
 * A task row of the Today tile — and of the Week ahead agenda, which passes its own [timeLabel]
 * ("Fri · 7:00 PM"), its own tick ([onToggleTask], the Week surface), [tagPrefix] and a wider
 * [trailingMaxWidth] for the day + time.
 */
@Composable
private fun TodayTaskRow(
    task: DeskTask,
    overdue: Boolean,
    done: Boolean,
    singleLine: Boolean,
    env: DeskTileEnv,
    modifier: Modifier = Modifier,
    timeLabel: String? = null,
    onToggleTask: (DeskTask, Boolean) -> Unit = env.actions.onTaskToggle,
    tagPrefix: String = "desk_today_row",
    trailingMaxWidth: Dp = 88.dp,
    titleMaxLines: Int = 1,
    /** R5 rule 4: two-line title, and the meta's list name drops out whole rather than "15:00 · Biol…". */
    narrow: Boolean = false,
    /** R5 yield order, last resort: one title line with an ellipsis, no meta ([DeskFitRows] compactRow). */
    compact: Boolean = false,
) {
    val item = task.item
    val due = task.dueAtMillis
    val metaColor = if (overdue) MaterialTheme.colorScheme.error else AppDeskColors.tileMeta()
    val timeText = when {
        timeLabel != null -> timeLabel
        due == null -> null
        overdue -> deskOverdueMeta(due, env.nowMillis, env.timeZone)
        else -> deskTimeOfDay(due, env.timeZone)
    }
    val tint = rememberHighlightTint(active = env.highlightItemId == item.id)
    // The list keeps its colour on every tile: the chip, the Week dots, the Projects squares (R4.4).
    val list = AppDeskColors.accent(AppDeskColors.accentFor(task.checklistId))
    DeskTaskRow(
        title = item.text,
        checked = done || item.checked,
        // Overdue wins over important: the box's priority ring would hide the red one (R4 "Overdue: the
        // checkbox ring #C0392B"). The flag still says "important" on a single-line row.
        important = item.priority > 0 && !overdue,
        struck = done,
        tint = tint,
        // Done = the green filled tick; overdue = the red ring (R4.2 / R4.4).
        checkedColor = AppDeskColors.accent(AppAccent.Green).ink,
        ringColor = if (overdue) AppDeskColors.overdueRing() else AppDeskColors.uncheckedRing(),
        modifier = modifier,
        onToggle = { onToggleTask(task, !(done || item.checked)) },
        onOpen = { env.actions.onTaskOpen(task) },
        toggleTag = "${tagPrefix}_${item.id}_check",
        titleMaxLines = when {
            compact -> 1
            narrow -> maxOf(titleMaxLines, 2)
            else -> titleMaxLines
        },
        meta = if (singleLine || compact) null else {
            {
                val style = if (overdue) deskMetaStyle().copy(fontWeight = FontWeight.Medium) else deskMetaStyle()
                val color = if (done) AppDeskColors.doneText() else metaColor
                // The time leads and never yields; the list name drops out WHOLE when "15:00 · Biology"
                // does not fit (R5 rule 4) — never "15:00 · Biol…" (audit 2026-12-10, R5 audit).
                val variants = when {
                    timeText != null && !overdue -> listOf(stringResource(Res.string.desk_row_meta, timeText, task.listTitle), timeText)
                    timeText != null -> listOf(timeText)
                    else -> listOf(task.listTitle, "")
                }
                DeskFirstFitText(variants, style, color)
            }
        },
        titleFlag = if (singleLine && item.priority > 0) {
            { Icon(Icons.Outlined.Flag, null, tint = AppDeskColors.accent(AppAccent.Peach).text, modifier = Modifier.padding(start = 8.dp).size(16.dp)) }
        } else {
            null
        },
        // The list chip only when the title fits whole beside it; else it drops and the title gets the room.
        titleChip = if (singleLine && !done) {
            { DeskChip(task.listTitle, list, Modifier.padding(start = 10.dp).widthIn(max = 96.dp)) }
        } else {
            null
        },
        trailing = if (!singleLine) null else {
            {
                Text(
                    timeText.orEmpty(),
                    style = if (overdue) deskMetaStyle().copy(fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum") else deskNumberStyle(),
                    color = when {
                        done -> AppDeskColors.doneText()
                        overdue -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    // A floor, not a fixed width: times line up at the end edge; "Yesterday" gets room.
                    modifier = Modifier.padding(start = 8.dp).widthIn(min = 48.dp, max = trailingMaxWidth),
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
        // Two lines in a narrow locale rather than "3 more …": the count is the point (the fit measures it).
        Text(text, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp), color = AppDeskColors.tileMeta(), modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = AppDeskColors.tileMeta())
    }
}

// ─── Next reminder ──────────────────────────────────────────────────────────

/** The reminder's chip accent: peach, or the missed set once it was missed (colour + the word "Missed"). */
@Composable
private fun reminderAccent(missed: Boolean): AppAccentColors =
    if (missed) AppDeskColors.missedAccent() else AppDeskColors.accent(AppAccent.Peach)

@Composable
private fun NextReminderTile(reminder: DeskReminder?, size: DeskTileSize, env: DeskTileEnv, modifier: Modifier) {
    if (reminder == null) {
        NextReminderEmpty(size, env, modifier)
        return
    }
    val peach = AppDeskColors.accent(AppAccent.Peach)
    val chip = reminderAccent(reminder.missed)
    val whenText = reminderWhen(reminder, env)
    val meta = reminderMeta(reminder)
    val time = deskTimeOfDay(reminder.dueAtMillis, env.timeZone)
    val onOpen = { env.actions.onTaskOpen(reminder.task) }
    val editing = LocalDeskTileEditing.current
    val tileClick = Modifier.clickable(enabled = !editing, onClick = onOpen)

    DeskTileSurface(modifier) {
        val huge = env.density == DeskDensity.Huge
        when {
            // Small (R4 Sizes): plate · big time with the coloured "in 25 min" · the title under it.
            // The relative time is the fact this tile exists for: it never ellipsizes. When it does not
            // fit beside the time it takes its own line, and the plate yields its width first. The
            // repeat follows it while it fits ("In 25 min · Monthly"), and it is what drops first.
            size == DeskTileSize.Small && !huge -> BoxWithConstraints(tileClick.fillMaxSize()) {
                val showPlate = maxWidth >= SmallReminderPlateMinWidth
                Row(
                    Modifier.fillMaxSize().padding(start = 12.dp, end = if (editing) 40.dp else 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (showPlate) {
                        DeskIconPlate(Icons.Outlined.NotificationsNone, peach)
                        Spacer(Modifier.width(10.dp))
                    }
                    FitColumn(Modifier.weight(1f).padding(vertical = 8.dp), wrapHeight = true) {
                        FlowRow(
                            Modifier.fitPriority(FitPriority.Header),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            itemVerticalAlignment = Alignment.Bottom,
                        ) {
                            CappedFontScale(1.3f) {
                                Text(time, style = deskHeroStyle(20.sp), maxLines = 1)
                            }
                            Text(whenText, style = deskWhenStyle(), color = chip.text, modifier = Modifier.padding(bottom = 2.dp))
                        }
                        Text(
                            reminder.task.item.text,
                            style = deskMetaStyle(),
                            color = AppDeskColors.tileMeta(),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fitPriority(FitPriority.Row),
                        )
                        reminder.repeatRule?.shortLabel()?.let { rule ->
                            ReminderRepeatLine(rule, Modifier.fitPriority(FitPriority.Extra))
                        }
                    }
                }
            }
            // Wide (R4 Sizes): 44dp plate · title + meta · 26sp time over "in 25 min" · icon-only Done.
            size == DeskTileSize.Wide && !huge -> Row(
                tileClick.fillMaxSize().padding(start = 16.dp, end = if (editing) 40.dp else 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DeskIconPlate(Icons.Outlined.NotificationsNone, peach, size = 44.dp, iconSize = 22.dp)
                Spacer(Modifier.width(14.dp))
                // R5: the title wraps to two lines before it ellipsizes, and a two-line title drops the note.
                ReminderTitleAndMeta(reminder.task.item.text, meta, Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End) {
                    CappedFontScale(1.3f) {
                        Text(time, style = deskHeroStyle(26.sp), maxLines = 1)
                    }
                    Text(
                        whenText,
                        style = deskWhenStyle(),
                        color = chip.text,
                        maxLines = 1,
                    )
                }
                if (reminder.dueToday) {
                    Spacer(Modifier.width(4.dp))
                    ReminderDoneButton(reminder, env, iconOnly = true)
                }
            }
            // Square (R4 Main): plate + solid chip · title · 34sp time · repeat line · tonal Done.
            else -> FitColumn(tileClick.fillMaxSize()) {
                // The chip is the fact; the plate yields to it, and a chip wider than the tile wraps.
                DeskPlateAndStatus(
                    plate = { DeskIconPlate(Icons.Outlined.NotificationsNone, peach) },
                    status = if (editing) null else { { DeskChip(whenText, chip, solid = true, maxLines = 2) } },
                    modifier = PlateHeaderPadding.fitPriority(FitPriority.Header).fillMaxWidth().padding(end = if (editing) 32.dp else 0.dp),
                )
                // R5: top-aligned — title (two lines before an ellipsis) · time · repeat · note, Done on the
                // foot. The spare height goes to the note (it takes as many lines as fit and yields first).
                val note = reminder.task.item.note?.takeIf { it.isNotBlank() }
                DeskWordSafeText(
                    reminder.task.item.text,
                    deskRowTitleStrongStyle().copy(lineHeight = 20.sp),
                    maxLines = 2,
                    modifier = Modifier.fitPriority(FitPriority.Row).padding(start = 16.dp, end = 16.dp, top = 6.dp),
                )
                CappedFontScale(1.3f) {
                    Text(
                        time,
                        style = deskHeroStyle(34.sp),
                        maxLines = 1,
                        modifier = Modifier.fitPriority(FitPriority.Overflow).padding(horizontal = 16.dp),
                    )
                }
                // The repeat ("Monthly", as on the canvas) on its own line; it goes after the note.
                reminder.repeatRule?.shortLabel()?.let { rule ->
                    ReminderRepeatLine(rule, Modifier.fitPriority(FitPriority.Extra).padding(horizontal = 16.dp))
                }
                if (note != null) {
                    DeskFillText(note, deskMetaStyle(), AppDeskColors.tileMeta(), Modifier.fitFill().padding(start = 16.dp, end = 16.dp, top = 2.dp))
                } else {
                    Spacer(Modifier.fitFill())
                }
                if (reminder.dueToday) {
                    Box(Modifier.fitPriority(FitPriority.Footer).padding(start = 12.dp, end = 12.dp, bottom = 4.dp)) {
                        ReminderDoneButton(reminder, env, fill = true)
                    }
                } else {
                    DeskFooterAction(
                        null,
                        stringResource(Res.string.desk_reminder_change_time),
                        { env.actions.onReminderChangeTime(reminder) },
                        Modifier.fitPriority(FitPriority.Footer),
                        color = peach.text,
                    )
                }
            }
        }
    }
}

/**
 * The Wide reminder's title and its meta line (R5 "a 2-line title drops the note"): under a one-line
 * title, [meta] ("note · Monthly", else the rule alone — the note yields first); under a two-line title
 * only [twoLineMeta] (the repeat rule; the note is gone). Decided by the title's MEASURED height against a
 * one-line probe — a word-safe title that fell back to one ellipsized line keeps its meta.
 */
@Composable
private fun ReminderTitleAndMeta(title: String, meta: ReminderMeta, modifier: Modifier) {
    val titleStyle = deskRowTitleStrongStyle()
    Layout(
        content = {
            DeskWordSafeText(title, titleStyle, maxLines = 2)
            // A one-line probe of the same style: its height is what "the title took one line" means.
            Text(title, style = titleStyle, maxLines = 1)
            DeskFirstFitText(meta.oneLineTitle.ifEmpty { listOf("") }, deskMetaStyle(), AppDeskColors.tileMeta())
            DeskFirstFitText(meta.twoLineTitle.ifEmpty { listOf("") }, deskMetaStyle(), AppDeskColors.tileMeta())
        },
        modifier = modifier,
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        // Every child is measured (lookahead: see DeskFitRows), only the chosen ones placed.
        val (titleP, probeP, oneMetaP, twoMetaP) = measurables.map { it.measure(loose) }
        val metaP = if (titleP.height <= probeP.height) oneMetaP else twoMetaP
        val h = titleP.height + metaP.height
        layout(width, h) {
            titleP.placeRelative(0, 0)
            metaP.placeRelative(0, titleP.height)
        }
    }
}

/** The Wide reminder's meta variants under a one-line title, and under a two-line one. */
private class ReminderMeta(val oneLineTitle: List<String>, val twoLineTitle: List<String>)

/** Below this width the Small reminder gives its plate's 42dp to the time and "In 25 min". */
private val SmallReminderPlateMinWidth = 168.dp

/** "⟳ Monthly" — the repeat line of a reminder. */
@Composable
private fun ReminderRepeatLine(rule: String, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.Repeat, null, tint = AppDeskColors.tileMeta(), modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(5.dp))
        Text(rule, style = deskMetaStyle(), color = AppDeskColors.tileMeta(), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** "In 25 min" / "Missed" — the chip of the tile. */
@Composable
private fun reminderWhen(reminder: DeskReminder, env: DeskTileEnv): String = if (reminder.missed) {
    stringResource(Res.string.desk_reminder_missed)
} else {
    deskReminderWhen(reminder.dueAtMillis, env.nowMillis, env.timeZone)
}

/**
 * The Wide meta line (R5 yield order: the note goes before the repeat rule): "Ask about the crown ·
 * Monthly", else "Monthly" — never "· Mon…". Under a two-line title only the rule stays.
 */
@Composable
private fun reminderMeta(reminder: DeskReminder): ReminderMeta {
    val note = reminder.task.item.note?.takeIf { it.isNotBlank() }
    val rule = reminder.repeatRule?.shortLabel()
    val oneLine = when {
        note != null && rule != null -> listOf(stringResource(Res.string.desk_row_meta, note, rule), rule)
        else -> listOfNotNull(note ?: rule)
    }
    return ReminderMeta(oneLineTitle = oneLine, twoLineTitle = listOfNotNull(rule))
}

/**
 * The tonal peach "✓ Done" (R4.4) with a 48dp target. [fill] stretches it across a Square tile;
 * [iconOnly] is the 44dp square of the Wide tile (its name stays in the a11y label).
 */
@Composable
private fun ReminderDoneButton(reminder: DeskReminder, env: DeskTileEnv, fill: Boolean = false, iconOnly: Boolean = false) {
    val peach = AppDeskColors.accent(AppAccent.Peach)
    val label = stringResource(Res.string.desk_reminder_done)
    val a11y = stringResource(Res.string.desk_reminder_done_a11y, reminder.task.item.text)
    Box(
        Modifier
            .then(if (fill) Modifier.fillMaxWidth() else Modifier)
            .heightIn(min = 48.dp)
            .testTag("desk_next_reminder_done")
            .clip(AppDeskShapes.Control)
            .clickable(enabled = !LocalDeskTileEditing.current, role = Role.Button) { env.actions.onReminderDone(reminder) }
            .clearAndSetSemantics {
                contentDescription = a11y
                role = Role.Button
            }
            .padding(horizontal = if (iconOnly) 2.dp else 4.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .then(if (fill) Modifier.fillMaxWidth() else Modifier)
                .then(if (iconOnly) Modifier.size(44.dp) else Modifier.heightIn(min = 40.dp))
                .clip(AppDeskShapes.Control)
                .background(peach.tint)
                .padding(horizontal = if (iconOnly) 0.dp else 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(Icons.Filled.Check, null, tint = peach.text, modifier = Modifier.size(if (iconOnly) 20.dp else 18.dp))
            if (!iconOnly) {
                Spacer(Modifier.width(6.dp))
                Text(label, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = peach.text, maxLines = 1)
            }
        }
    }
}

@Composable
private fun NextReminderEmpty(size: DeskTileSize, env: DeskTileEnv, modifier: Modifier) {
    val onAdd = { env.onIntent(DeskIntent.AddReminder) }
    val peach = AppDeskColors.accent(AppAccent.Peach)
    val addLabel = stringResource(Res.string.desk_action_add)
    val addA11y = stringResource(Res.string.desk_reminder_add)
    DeskTileSurface(modifier) {
        if (size == DeskTileSize.Small) {
            // Small (two columns, one row): no room for a slot beside the header — the whole tile adds.
            Column(
                Modifier.fillMaxSize().clickable(enabled = !LocalDeskTileEditing.current, onClick = onAdd).padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
            ) {
                DeskQuietHeader(Icons.Outlined.NotificationsNone, stringResource(Res.string.desk_tile_next_reminder), accent = peach)
                Text(stringResource(Res.string.desk_reminder_empty_title), style = deskMetaStyle(), color = AppDeskColors.tileMeta(), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            return@DeskTileSurface
        }
        if (size == DeskTileSize.Wide) {
            // R5: header + "Nothing coming up", the "+ Add" slot on the right.
            Row(
                Modifier
                    .fillMaxSize()
                    // The tile itself still adds, as before R5; the slot names the action.
                    .clickable(enabled = !LocalDeskTileEditing.current, onClick = onAdd)
                    .padding(start = 16.dp, end = if (LocalDeskTileEditing.current) 40.dp else 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    DeskQuietHeader(Icons.Outlined.NotificationsNone, stringResource(Res.string.desk_tile_next_reminder), accent = peach)
                    Text(stringResource(Res.string.desk_reminder_empty_title), style = deskMetaStyle(), color = AppDeskColors.tileMeta(), maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.width(8.dp))
                CappedFontScale(1.3f) {
                    DeskActionSlot(Icons.Outlined.Add, addLabel, addA11y, peach, onAdd, Modifier.testTag("desk_reminder_add"), fill = false)
                }
            }
            return@DeskTileSurface
        }
        // Square: title and body top-aligned, the body takes the spare lines, the slot on the foot.
        FitColumn(Modifier.fillMaxSize()) {
            DeskQuietHeader(Icons.Outlined.NotificationsNone, stringResource(Res.string.desk_tile_next_reminder), PlateHeaderPadding.fitPriority(FitPriority.Header), accent = peach)
            Text(
                stringResource(Res.string.desk_reminder_empty_title),
                style = deskRowTitleStrongStyle(),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fitPriority(FitPriority.Row).padding(start = 16.dp, end = 16.dp, top = 8.dp),
            )
            DeskFillText(stringResource(Res.string.desk_reminder_empty_body), deskMetaStyle(), AppDeskColors.tileMeta(), Modifier.fitFill().padding(horizontal = 16.dp))
            Box(Modifier.fitPriority(FitPriority.Footer).padding(start = 12.dp, end = 12.dp, bottom = 4.dp)) {
                DeskActionSlot(Icons.Outlined.Add, addLabel, addA11y, peach, onAdd, Modifier.testTag("desk_reminder_add"))
            }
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
    // The list's own accent — the same hue as its chip on Today and its avatar in the Inbox. An
    // example list has no id yet: its tile id keeps the colour stable until it materializes.
    val listKey = data.checklistId ?: tileId
    val accent = AppDeskColors.accent(AppDeskColors.accentFor(listKey))
    val narrow = size == DeskTileSize.Square || env.density == DeskDensity.Huge
    DeskTileSurface(modifier) {
        FitColumn(Modifier.fillMaxSize()) {
            // R5: the plate in the list's own colour; it is the first thing to go when the title needs room.
            DeskQuietHeader(
                Icons.Outlined.Checklist,
                data.title,
                PlateHeaderPadding.fitPriority(FitPriority.Header).clickable(enabled = !LocalDeskTileEditing.current && !busy, onClick = open),
                accent = accent,
                titleMaxLines = if (size == DeskTileSize.Square) 2 else 1,
            ) { DeskStatusText(stringResource(Res.string.desk_count, data.done, data.total), accent.text) }

            when {
                // R5 all done: the 40dp disc in the list's colour + "All 9 done" on one line, the fill under
                // it; "New round" is the tile's action slot (below).
                // The line is the tile's fill: it takes the height header and "New round" leave and yields
                // inside it — the disc first, then the title to one line — rather than drop out whole.
                allDone -> DeskDiscLine(
                    disc = {
                        Box(Modifier.size(40.dp).background(accent.ink, CircleShape), contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Check, null, tint = accent.onText, modifier = Modifier.size(24.dp))
                        }
                    },
                    title = stringResource(Res.string.desk_checklist_all_done, data.total),
                    meta = data.fillName,
                    modifier = Modifier.fitFill(),
                    yieldToHeight = true,
                )
                // A fresh list: the calm disc + "No items yet" at the top, the add row under it.
                data.uncheckedRows.isEmpty() -> ChecklistEmptyBody(accent, Modifier.fitPriority(FitPriority.Row))
                else -> {
                    val row: @Composable (ChecklistFillItem, Modifier, Boolean) -> Unit = { item, m, compact ->
                        DeskTaskRow(
                            title = item.text,
                            checked = item.checked,
                            important = item.priority > 0,
                            checkedColor = accent.ink,
                            modifier = m,
                            toggleTag = "desk_checklist_row_${item.id}_check",
                            // R5 rule 4: a narrow tile wraps a row's name to two lines before it ellipsizes;
                            // rows drop (down to one) before a name is cut to one line (yield order); a row
                            // that fits only on one line is drawn so (compact) rather than left out.
                            titleMaxLines = if (narrow && !compact) 2 else 1,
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
                        modifier = Modifier.fitFill(minHeight = LocalDeskRowMin.current * lines.size),
                        overflow = { hiddenLines ->
                            val hiddenItems = lines.takeLast(hiddenLines).sumOf { it.size }
                            DeskOverflowLine(stringResource(Res.string.desk_checklist_more, hiddenItems), start = 52.dp)
                        },
                        compactRow = if (narrow) {
                            { i ->
                                Box(Modifier.fillMaxSize()) {
                                    if (i > 0) DeskRowDivider()
                                    Row(Modifier.fillMaxSize()) {
                                        lines[i].forEach { item -> row(item, Modifier.weight(1f).fillMaxHeight(), true) }
                                        if (lines[i].size < perLine) Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        } else {
                            null
                        },
                    ) { i ->
                        Box(Modifier.fillMaxSize()) {
                            if (i > 0) DeskRowDivider()
                            Row(Modifier.fillMaxSize()) {
                                lines[i].forEach { item -> row(item, Modifier.weight(1f).fillMaxHeight(), false) }
                                if (lines[i].size < perLine) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
            if (!data.isExample && !allDone && !busy && data.uncheckedRows.isNotEmpty()) {
                // Room under few rows: how far along the list is, in its own accent — real data in place
                // of an empty band (R4.3 fill rule). The first thing to go when rows need the room.
                ChecklistProgressStrip(data.done, data.total, accent, Modifier.fitPriority(FitPriority.Extra - 1))
            }
            if (data.isExample && size == DeskTileSize.Large && !busy) {
                DeskFooterAction(Icons.Outlined.Add, stringResource(Res.string.desk_checklist_add_item), { env.onIntent(DeskIntent.AddItemToExample(tileId)) }, Modifier.fitPriority(FitPriority.Extra))
            } else if (!data.isExample && data.checklistId != null && !allDone && !busy) {
                // The same add row on a real list: room under its rows is where the next item goes.
                DeskFooterAction(
                    Icons.Outlined.Add,
                    stringResource(Res.string.desk_checklist_add_item),
                    { env.onIntent(DeskIntent.AddItemToChecklist(data.checklistId, data.fillId)) },
                    Modifier.fitPriority(FitPriority.Extra).testTag("desk_checklist_${data.checklistId}_add_item"),
                    color = accent.text,
                )
            }
            when {
                busy -> ChecklistFooterLine(Modifier.fitPriority(FitPriority.Footer)) {
                    CircularProgressIndicator(Modifier.size(16.dp), color = accent.ink, trackColor = accent.tint, strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(Res.string.desk_checklist_creating), style = deskMetaStyle(), color = AppDeskColors.tileMeta())
                }
                allDone && data.checklistId != null -> {
                    // The spare height between the done line (the fill, above) and the slot stays empty only
                    // on a tall tile.
                    Box(Modifier.fitPriority(FitPriority.Footer).padding(start = 12.dp, end = 12.dp, bottom = 4.dp)) {
                        DeskActionSlot(
                            Icons.Outlined.Refresh,
                            stringResource(Res.string.desk_action_new_round),
                            stringResource(Res.string.desk_checklist_new_round_a11y, data.title),
                            accent,
                            { env.onIntent(DeskIntent.StartNewRound(data.checklistId)) },
                            Modifier.testTag("desk_checklist_${data.checklistId}_new_round"),
                        )
                    }
                }
                data.isExample -> ChecklistFooterLine(Modifier.fitPriority(FitPriority.Footer)) {
                    Text(stringResource(Res.string.desk_checklist_example), style = deskMetaStyle(), color = AppDeskColors.tileMeta(), modifier = Modifier.weight(1f))
                    if (!LocalDeskTileEditing.current) {
                        AppButtonText(
                            text = stringResource(Res.string.desk_checklist_remove),
                            onClick = { env.onIntent(DeskIntent.RemoveTile(tileId, DeskOpSource.TileMenu)) },
                        )
                    }
                }
                // The fill's name yields before any row does (R5 Checklist: "the fill-name footer yields
                // before the rows"); all done already names it under the disc.
                data.fillName != null && !allDone -> ChecklistFooterLine(Modifier.fitPriority(FitPriority.Extra + 1)) {
                    Text(data.fillName, style = deskMetaStyle(), color = AppDeskColors.tileMeta(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** "No items yet" beside the list's tint disc, at the top of the tile (R5: never centred). */
@Composable
private fun ChecklistEmptyBody(accent: AppAccentColors, modifier: Modifier) {
    DeskDiscLine(
        disc = {
            Box(Modifier.size(40.dp).background(accent.tint, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Checklist, null, tint = accent.text, modifier = Modifier.size(22.dp))
            }
        },
        title = stringResource(Res.string.desk_checklist_empty),
        meta = null,
        modifier = modifier,
    )
}

/** "1 of 3 done" over a bar in the list's accent — under the rows of a list with room to spare. */
@Composable
private fun ChecklistProgressStrip(done: Int, total: Int, accent: AppAccentColors, modifier: Modifier) {
    Column(modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp)) {
        Text(
            stringResource(Res.string.desk_today_done_of, done, total),
            style = deskMetaStyle(),
            color = AppDeskColors.tileMeta(),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(6.dp))
        AppLinearProgressIndicator(
            progress = { if (total == 0) 0f else done.toFloat() / total },
            color = accent.ink,
            trackColor = accent.tint,
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(AppShapeTokens.Pill),
        )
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
    // R5 (variant A): plate, ring and bar in the list's own accent — not always green.
    val accent = AppDeskColors.accent(AppDeskColors.accentFor(data.checklistId))
    val fraction = if (data.total == 0) 0f else data.done.toFloat() / data.total
    val allDone = data.total > 0 && data.done >= data.total
    val left = (data.total - data.done).coerceAtLeast(0)
    val leftText = stringResource(Res.string.desk_left, left)
    // "Shopping Saturday · 3 left"; the fill name drops out whole before "3 left" is cut (R5 rule 4).
    val metaVariants = when {
        allDone -> listOf(stringResource(Res.string.desk_checklist_all_done, data.total))
        data.fillName != null -> listOf(stringResource(Res.string.desk_row_meta, data.fillName, leftText), leftText)
        else -> listOf(leftText)
    }
    DeskTileSurface(modifier) {
        if (size == DeskTileSize.Square) {
            FitColumn(open.fillMaxSize()) {
                DeskQuietHeader(Icons.Outlined.Checklist, data.title, PlateHeaderPadding.fitPriority(FitPriority.Header), accent = accent, titleMaxLines = 2)
                // The hero: a 96dp ring on its tint track, the count in the middle (R4.3), a tick when the
                // list is done. The ring claims its own height: the meta line goes before the ring is clipped.
                Box(Modifier.fitFill(minHeight = ProgressRingSize + 8.dp).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    AppProgressRing(
                        checked = data.done,
                        total = data.total,
                        size = ProgressRingSize,
                        strokeWidth = 10.dp,
                        progressColor = accent.ink,
                        completeColor = accent.ink,
                        trackColor = accent.tint,
                        centre = {
                            if (allDone) {
                                Icon(Icons.Filled.Check, null, tint = accent.text, modifier = Modifier.size(40.dp))
                            } else {
                                CappedFontScale(1.3f) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        if (data.total <= AppProgressRingDefaults.LabelMaxTotal) {
                                            Text(stringResource(Res.string.desk_count, data.done, data.total), style = deskHeroStyle(22.sp), maxLines = 1)
                                        }
                                        Text(
                                            stringResource(Res.string.desk_percent, (fraction * 100).roundToInt()),
                                            style = deskNumberStyle().copy(fontSize = 11.sp, lineHeight = 14.sp),
                                            color = accent.text,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        },
                    )
                }
                DeskFirstFitText(
                    metaVariants,
                    deskMetaStyle(),
                    AppDeskColors.tileMeta(),
                    Modifier.fitPriority(FitPriority.Extra).fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp).wrapContentWidth(),
                )
            }
        } else {
            // Small / Wide (a stored Small past 1.15×): plate · list name · count, the meta line under the
            // header, the bar — top-aligned (R5 rule 2), never centred in the box.
            FitColumn(open.fillMaxSize()) {
                DeskQuietHeader(
                    Icons.Outlined.Checklist,
                    data.title,
                    PlateHeaderPadding.fitPriority(FitPriority.Header),
                    accent = accent,
                ) { DeskStatusText(stringResource(Res.string.desk_count, data.done, data.total), accent.text, bold = true) }
                DeskFirstFitText(
                    metaVariants,
                    deskMetaStyle(),
                    AppDeskColors.tileMeta(),
                    Modifier.fitPriority(FitPriority.Extra).padding(start = 16.dp, end = 16.dp, top = 4.dp),
                )
                FitGap(6.dp)
                AppLinearProgressIndicator(
                    progress = { fraction },
                    color = accent.ink,
                    trackColor = accent.tint,
                    modifier = Modifier.fitPriority(FitPriority.Footer).padding(horizontal = 16.dp).fillMaxWidth().height(8.dp).clip(AppShapeTokens.Pill),
                )
            }
        }
    }
}

/** The Square progress ring (R4.3: 96dp, stroke 10). */
private val ProgressRingSize = 96.dp

// ─── Week ahead ─────────────────────────────────────────────────────────────

@Composable
private fun WeekAheadTile(data: DeskTileData.WeekAhead, size: DeskTileSize, env: DeskTileEnv, modifier: Modifier) {
    if (size == DeskTileSize.Large) {
        WeekAheadLargeTile(data, env, modifier)
        return
    }
    val editing = LocalDeskTileEditing.current
    DeskTileSurface(modifier) { CappedFontScale(1.3f) {
        // Edit mode's ⋮ sits top-end: beside the bare strip it needs the room.
        WeekStrip(
            data = data,
            env = env,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 8.dp, top = 8.dp, end = if (editing) 44.dp else 8.dp, bottom = 8.dp),
            fillHeight = true,
        )
    } }
}

/**
 * Week ahead Large (owner decision 2026-12-10): the Wide tile's 7-day strip on top, then the week's
 * nearest tasks as Today-anatomy rows, as many as the measured height holds, and "N more this week"
 * for the rest — it opens the week, like a tap on the strip. Dots and rows come from one source
 * ([DeskTileData.WeekAhead.agenda] and its days), so they never disagree.
 */
@Composable
private fun WeekAheadLargeTile(data: DeskTileData.WeekAhead, env: DeskTileEnv, modifier: Modifier) {
    val editing = LocalDeskTileEditing.current
    val blue = AppDeskColors.accent(AppAccent.Blue)
    val singleLine = env.density != DeskDensity.Huge
    val openWeek = { env.onIntent(DeskIntent.OpenWeekDay(null)) }
    DeskTileSurface(modifier) { CappedFontScale(1.3f) {
        FitColumn(Modifier.fillMaxSize()) {
            // No header row: the strip names the tile (as on Wide), and its height is the second
            // agenda row on a phone (360dp / 1.0: one row under a header, two without it).
            WeekStrip(
                data = data,
                env = env,
                modifier = Modifier.fitPriority(FitPriority.Header),
                contentPadding = PaddingValues(start = 8.dp, top = 6.dp, end = if (editing) 44.dp else 8.dp, bottom = 12.dp),
                fillHeight = false,
                discSize = 32.dp,
            )
            if (data.agenda.isEmpty()) {
                // A short line, not seven empty columns and a band (§3 fill rule); top-aligned (R5).
                WeekEmptyBody(Modifier.fitPriority(FitPriority.Row))
                Spacer(Modifier.fitFill())
                DeskFooterAction(
                    Icons.Outlined.Add,
                    stringResource(Res.string.desk_week_add),
                    { env.onIntent(DeskIntent.AddItemFor(DeskHeroDay.Today)) },
                    Modifier.fitPriority(FitPriority.Footer).testTag("desk_week_add"),
                    color = blue.text,
                )
                return@FitColumn
            }
            DeskFitRows(
                count = data.agenda.size,
                hiddenBeyond = data.agendaOverflowCount,
                modifier = Modifier.fitFill(minHeight = DeskRowMin),
                overflow = { hidden ->
                    Box {
                        DeskRowDivider()
                        OverflowRow(text = stringResource(Res.string.desk_week_more, hidden), onClick = openWeek)
                    }
                },
                compactRow = { i ->
                    Box(Modifier.fillMaxSize()) {
                        DeskRowDivider()
                        WeekAgendaRow(data.agenda[i], singleLine, env, Modifier.fillMaxHeight(), compact = true)
                    }
                },
            ) { i ->
                Box(Modifier.fillMaxSize()) {
                    // The first divider parts the strip from the agenda.
                    DeskRowDivider()
                    WeekAgendaRow(data.agenda[i], singleLine, env, Modifier.fillMaxHeight())
                }
            }
        }
    } }
}

/** One agenda row: the Today row, its meta "Fri · 7:00 PM", its tick on the Week surface. */
@Composable
private fun WeekAgendaRow(row: DeskWeekAgendaRow, singleLine: Boolean, env: DeskTileEnv, modifier: Modifier, compact: Boolean = false) {
    val date = LocalDate.fromEpochDays(row.epochDay.toInt())
    val label = stringResource(
        Res.string.desk_row_meta,
        stringResource(weekdayAbbrRes(date.dayOfWeek.isoDayNumber)),
        deskTimeOfDay(row.dueAtMillis, env.timeZone),
    )
    TodayTaskRow(
        task = row.task,
        // Today's earlier hour already passed: the red ring, as on the Today tile.
        overdue = row.dueAtMillis < env.nowMillis,
        done = false,
        singleLine = singleLine,
        env = env,
        modifier = modifier,
        timeLabel = label,
        onToggleTask = env.actions.onWeekTaskToggle,
        tagPrefix = "desk_week_row",
        trailingMaxWidth = 120.dp,
        compact = compact,
    )
}

/** "Nothing planned this week": one meta line under the strip, no disc (R5 Week empty). */
@Composable
private fun WeekEmptyBody(modifier: Modifier) {
    Box(modifier.fillMaxWidth()) {
        DeskRowDivider()
        Text(
            stringResource(Res.string.desk_week_empty),
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
            color = AppDeskColors.tileMeta(),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
        )
    }
}

/**
 * The 7-day strip of the Week tile: day · date disc (today on the blue disc) · up to two dots. Each
 * day is its own target when a column is a full 48dp (§3.5); otherwise the whole strip opens the week
 * and each day is a custom a11y action. [fillHeight] stretches the columns over the box (Wide); the
 * Large strip wraps its content.
 */
@Composable
private fun WeekStrip(
    data: DeskTileData.WeekAhead,
    env: DeskTileEnv,
    modifier: Modifier,
    contentPadding: PaddingValues,
    fillHeight: Boolean,
    discSize: Dp = 36.dp,
) {
    val editing = LocalDeskTileEditing.current
    val blue = AppDeskColors.accent(AppAccent.Blue)
    val dayLabels = data.days.map { day ->
        val date = LocalDate.fromEpochDays(day.epochDay.toInt())
        Triple(day, stringResource(weekdayAbbrRes(date.dayOfWeek.isoDayNumber)), date.day)
    }
    val itemsWords = dayLabels.map { (day, _, _) -> pluralStringResource(Res.plurals.desk_week_items_a11y, day.dots, day.dots) }
    val openWords = dayLabels.map { (_, abbr, num) -> stringResource(Res.string.desk_week_open_day_a11y, abbr, num) }
    // A dot takes the colour of its item's list ([DeskWeekDay.dotListIds]); a dot with no list known
    // (a hand-built value) stays Today blue.
    val dotColours = data.days.map { day ->
        val keys = weekDotListKeys(day, data.agenda)
        keys.map { key -> if (key != null) AppDeskColors.accent(AppDeskColors.accentFor(key)).ink else blue.ink }
    }
    BoxWithConstraints(modifier.fillMaxWidth()) {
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
        Row(
            whole
                .fillMaxWidth()
                .then(if (fillHeight) Modifier.fillMaxHeight() else Modifier)
                .padding(contentPadding),
        ) {
            dayLabels.forEachIndexed { i, (day, abbr, num) ->
                val dayClick = if (perDay && !editing) {
                    Modifier.clickable(role = Role.Button) { env.onIntent(DeskIntent.OpenWeekDay(day.epochDay)) }
                } else {
                    Modifier
                }
                Column(
                    Modifier
                        .weight(1f)
                        .then(if (fillHeight) Modifier.fillMaxHeight() else Modifier)
                        .then(dayClick)
                        .semantics(mergeDescendants = true) { contentDescription = "${openWords[i]}, ${itemsWords[i]}" },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    // A day name wider than its column ("Mon" at 1.3× on a narrow phone) falls back to two
                    // letters, then one — never clipped (R5 Week).
                    DeskFirstFitText(
                        listOf(abbr, abbr.take(2), abbr.take(1)).distinct(),
                        MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                        if (day.isToday) blue.text else AppDeskColors.tileMeta(),
                    )
                    Spacer(Modifier.height(2.dp))
                    Box(
                        Modifier
                            .size(discSize)
                            .background(if (day.isToday) blue.ink else Color.Transparent, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            num.toString(),
                            style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                            color = if (day.isToday) blue.onText else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                    }
                    // Up to three dots a day in the colours of their lists (R5 Week), hanging under the disc
                    // without taking height: most days have none, and a reserved 8dp row read as an empty
                    // band (device check).
                    val colours = dotColours[i]
                    Box(Modifier.height(0.dp).wrapContentHeight(Alignment.Top, unbounded = true)) {
                        Row(Modifier.padding(top = 3.dp).height(6.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            colours.forEach { c -> Box(Modifier.size(6.dp).background(c, CircleShape)) }
                        }
                    }
                }
            }
        }
    }
}

/** R5 Week: "at most 3 dots per day". */
internal const val WeekMaxDots = 3

/**
 * The list of each dot of [day], in due order: the day's own [DeskWeekDay.dotListIds]; a value without
 * them (hand-built) falls back to the agenda's items on that day, `null` for a dot neither names.
 * At most [WeekMaxDots].
 */
internal fun weekDotListKeys(day: com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskWeekDay, agenda: List<DeskWeekAgendaRow>): List<Long?> {
    val shown = day.dots.coerceIn(0, WeekMaxDots)
    val named = day.dotListIds.ifEmpty { agenda.filter { it.epochDay == day.epochDay }.map { it.task.checklistId } }
    return List(shown) { i -> named.getOrNull(i) }
}

// ─── Quick capture ──────────────────────────────────────────────────────────

@Composable
private fun QuickCaptureTile(size: DeskTileSize, env: DeskTileEnv, modifier: Modifier) {
    // Photo blue · PDF pink · Link green (R4.4). Voice amber has no capture kind yet (CONTRACT_GAP).
    val buttons = listOf(
        CaptureButton(DeskCaptureKind.Photo, Icons.Outlined.PhotoCamera, Res.string.desk_capture_photo, AppAccent.Blue),
        CaptureButton(DeskCaptureKind.Pdf, Icons.Outlined.Description, Res.string.desk_capture_pdf, AppAccent.Pink),
        CaptureButton(DeskCaptureKind.Link, Icons.Outlined.Link, Res.string.desk_capture_link, AppAccent.Green),
    )
    // Capped at 1.3×: the box is one grid row (≤ 120dp) and a one-word label cannot wrap, so a
    // larger scale clips "Photo" mid-word — worse than holding the label at 1.3× (§1.2).
    DeskTileSurface(modifier) { CappedFontScale(1.3f) {
        QuickCaptureLayout(
            square = size == DeskTileSize.Square,
            modifier = Modifier.fillMaxSize(),
        ) {
            DeskQuietHeader(
                null,
                stringResource(Res.string.desk_capture_title),
                Modifier.testTag("desk_capture_title"),
                titleMaxLines = if (size == DeskTileSize.Square) 2 else 1,
            )
            // R5: Wide past 1.3× — 56dp buttons, the icon over the label.
            val tall = size == DeskTileSize.Wide && env.density == DeskDensity.Huge
            buttons.forEach { b -> QuickCaptureButton(b, env, stacked = tall) }
        }
    } }
}

/** One capture action: tint ground, icon + label — side by side when they fit, else (or [stacked]) stacked. */
@Composable
private fun QuickCaptureButton(b: CaptureButton, env: DeskTileEnv, stacked: Boolean = false) {
    val accent = AppDeskColors.accent(b.accent)
    Box(
        Modifier
            .heightIn(min = if (stacked) CaptureButtonTall else CaptureButtonMin)
            .clip(AppDeskShapes.Control)
            .background(accent.tint)
            .clickable(enabled = !LocalDeskTileEditing.current, role = Role.Button) { env.onIntent(DeskIntent.Capture(b.kind)) }
            .padding(horizontal = 4.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Layout(
            content = {
                Icon(b.icon, null, tint = accent.text, modifier = Modifier.size(20.dp))
                Text(
                    stringResource(b.label),
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            measurePolicy = if (stacked) CaptureButtonStackedPolicy else CaptureButtonContentPolicy,
        )
    }
}

/**
 * Icon + label side by side when the label fits whole beside the icon, else the label under the
 * icon. Intrinsics follow the same rule, so [QuickCaptureLayout] can ask how tall a button is at a
 * width ([minIntrinsicHeight]) and how narrow it can be with its label whole ([minIntrinsicWidth]).
 */
private val CaptureButtonContentPolicy: MeasurePolicy = CaptureButtonPolicy(forceStacked = false)

/** The R5 Wide-past-1.3× button: the icon always over the label. */
private val CaptureButtonStackedPolicy: MeasurePolicy = CaptureButtonPolicy(forceStacked = true)

private class CaptureButtonPolicy(private val forceStacked: Boolean) : MeasurePolicy {
    private val GAP_H = 8
    private val GAP_V = 2

    private fun IntrinsicMeasureScope.sideBySide(icon: IntrinsicMeasurable, label: IntrinsicMeasurable, width: Int) =
        !forceStacked && icon.maxIntrinsicWidth(Constraints.Infinity) + GAP_H.dp.roundToPx() + label.maxIntrinsicWidth(Constraints.Infinity) <= width

    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
        val (iconM, labelM) = measurables
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val icon = iconM.measure(loose)
        return if (sideBySide(iconM, labelM, constraints.maxWidth)) {
            val gap = GAP_H.dp.roundToPx()
            val label = labelM.measure(loose.copy(maxWidth = (constraints.maxWidth - icon.width - gap).coerceAtLeast(0)))
            val w = icon.width + gap + label.width
            val h = maxOf(icon.height, label.height)
            layout(w.coerceIn(constraints.minWidth, constraints.maxWidth), h.coerceIn(constraints.minHeight, constraints.maxHeight)) {
                icon.placeRelative(0, (h - icon.height) / 2)
                label.placeRelative(icon.width + gap, (h - label.height) / 2)
            }
        } else {
            val gap = GAP_V.dp.roundToPx()
            val label = labelM.measure(loose)
            val w = maxOf(icon.width, label.width)
            val h = icon.height + gap + label.height
            layout(w.coerceIn(constraints.minWidth, constraints.maxWidth), h.coerceIn(constraints.minHeight, constraints.maxHeight)) {
                icon.placeRelative((w - icon.width) / 2, 0)
                label.placeRelative((w - label.width) / 2, icon.height + gap)
            }
        }
    }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int {
        val (icon, label) = measurables
        return maxOf(icon.maxIntrinsicWidth(height), label.maxIntrinsicWidth(height))
    }

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int {
        val (icon, label) = measurables
        return icon.maxIntrinsicWidth(height) + GAP_H.dp.roundToPx() + label.maxIntrinsicWidth(height)
    }

    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int {
        val (icon, label) = measurables
        val iconH = icon.maxIntrinsicHeight(width)
        val labelH = label.minIntrinsicHeight(width)
        return if (sideBySide(icon, label, width)) maxOf(iconH, labelH) else iconH + GAP_V.dp.roundToPx() + labelH
    }

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
        minIntrinsicHeight(measurables, width)
}

/**
 * The Quick capture body: the header, then the three actions — all three always whole (owner report
 * 2026-12-10: the gallery's Square preview squeezed "Link" into a sliver). A measure-phase ladder over
 * the tile's own box, first that fits wins:
 *
 * 1. header + the size's natural arrangement (Square: a column of three; Wide: a row of three);
 * 2. header + the other compact arrangements (Photo | PDF over a full-width Link; the row / column);
 * 3. the same with tighter padding;
 * 4. no header — the actions are the tile; the header yields before any action does.
 *
 * Every child is measured on every pass (the header too when it is left out), so an Edit Home resize
 * (lookahead + approach passes) can place any of them.
 */
@Composable
private fun QuickCaptureLayout(square: Boolean, modifier: Modifier, content: @Composable () -> Unit) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val header = measurables[0]
        val buttons = measurables.drop(1)
        val width = constraints.maxWidth
        val height = if (constraints.hasBoundedHeight) constraints.maxHeight else Int.MAX_VALUE
        val side = 16.dp.roundToPx()
        val inner = (width - 2 * side).coerceAtLeast(0)
        val minButton = CaptureButtonMin.roundToPx()
        val slack = FitSlack.roundToPx()
        val headerP = header.measure(Constraints(maxWidth = inner))

        fun h(i: Int, w: Int) = maxOf(minButton, buttons[i].minIntrinsicHeight(w))
        fun fits(i: Int, w: Int) = buttons[i].minIntrinsicWidth(Constraints.Infinity) <= w

        // Each arrangement: the slot of every button (x, y within the block, width, height) and the block height.
        fun column(gap: Int): List<IntArray> {
            var y = 0
            return buttons.indices.map { i -> intArrayOf(0, y, inner, h(i, inner)).also { y += it[3] + gap } }
        }
        fun row(gap: Int): List<IntArray>? {
            val w = (inner - 2 * gap) / 3
            if (buttons.indices.any { !fits(it, w) }) return null
            val rowH = buttons.indices.maxOf { h(it, w) }
            return buttons.indices.map { i -> intArrayOf(i * (w + gap), 0, w, rowH) }
        }
        fun grid(gap: Int): List<IntArray>? {
            val w = (inner - gap) / 2
            if (!fits(0, w) || !fits(1, w)) return null
            val topH = maxOf(h(0, w), h(1, w))
            return listOf(intArrayOf(0, 0, w, topH), intArrayOf(w + gap, 0, w, topH), intArrayOf(0, topH + gap, inner, h(2, inner)))
        }
        fun blockHeight(slots: List<IntArray>) = slots.maxOf { it[1] + it[3] }

        class Pad(val top: Int, val bottom: Int, val afterHeader: Int, val gap: Int)
        val regular = Pad(12.dp.roundToPx(), 12.dp.roundToPx(), 8.dp.roundToPx(), (if (square) 6 else 8).dp.roundToPx())
        val tight = Pad(8.dp.roundToPx(), 8.dp.roundToPx(), 4.dp.roundToPx(), 4.dp.roundToPx())
        // R5: Square is always the 2+1 grid (Photo | PDF over a full-width Link); the column only when a
        // label cannot fit whole in half the width.
        fun arrangements(gap: Int): List<List<IntArray>> =
            (if (square) listOf(grid(gap), column(gap), row(gap)) else listOf(row(gap), grid(gap), column(gap))).filterNotNull()

        var chosen: Triple<Boolean, Pad, List<IntArray>>? = null
        loop@ for (withHeader in listOf(true, false)) {
            for (pad in listOf(regular, tight)) {
                for (slots in arrangements(pad.gap)) {
                    val need = pad.top + (if (withHeader) headerP.height + pad.afterHeader else 0) + blockHeight(slots) + pad.bottom
                    if (need <= height + slack) {
                        chosen = Triple(withHeader, pad, slots)
                        break@loop
                    }
                }
            }
        }
        // Nothing fits even bare: the shortest block, no header — the actions stay whole and the tile
        // clips its own padding, never a button.
        val (withHeader, pad, slots) = chosen ?: Triple(false, tight, arrangements(tight.gap).minBy { blockHeight(it) })
        val placeables = buttons.mapIndexed { i, m -> m.measure(Constraints.fixed(slots[i][2], slots[i][3])) }
        val layoutH = if (height == Int.MAX_VALUE) {
            pad.top + (if (withHeader) headerP.height + pad.afterHeader else 0) + blockHeight(slots) + pad.bottom
        } else {
            height
        }
        layout(width, layoutH) {
            var top = pad.top
            if (withHeader) {
                headerP.placeRelative(side, top)
                top += headerP.height + pad.afterHeader
            }
            // The block is centred in the room under the header (the old weight(1f) + centred arrangement).
            val room = layoutH - pad.bottom - top
            val y0 = top + ((room - blockHeight(slots)) / 2).coerceAtLeast(0)
            placeables.forEachIndexed { i, p -> p.placeRelative(side + slots[i][0], y0 + slots[i][1]) }
        }
    }
}

/** A capture button's minimum height — never squeezed below it (the tile's layout drops the header first). */
private val CaptureButtonMin = 40.dp

/** The R5 Wide capture button past 1.3×, icon over label. */
private val CaptureButtonTall = 56.dp

private class CaptureButton(
    val kind: DeskCaptureKind,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val label: org.jetbrains.compose.resources.StringResource,
    val accent: AppAccent,
)

// ─── Projects ───────────────────────────────────────────────────────────────

/** The rounded square in a project's own accent (R4.4); 12dp since R5 — 10dp read weak (R5 audit P2). */
@Composable
private fun ProjectSquare(checklistId: Long) {
    Box(Modifier.size(12.dp).background(AppDeskColors.accent(AppDeskColors.accentFor(checklistId)).ink, RoundedCornerShape(3.dp)))
}

/**
 * A project's name and its "N open", measured: side by side while the name fits whole beside the
 * count; otherwise the name takes the row's width and the count goes under it — on a 2-column tile at
 * 1.3× side by side read "QA B… 0 open" (QA 2026-12-10).
 */
@Composable
private fun ProjectNameAndOpen(name: String, open: String, nameStyle: TextStyle, openStyle: TextStyle, modifier: Modifier) {
    Layout(
        content = {
            // Side by side only when the name fits on one line; stacked, it takes two lines (R5 rule 4).
            DeskWordSafeText(name, nameStyle, maxLines = 2)
            Text(open, style = openStyle, color = AppDeskColors.tileMeta(), maxLines = 1)
        },
        modifier = modifier,
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val gap = 8.dp.roundToPx()
        val (nameM, openM) = measurables
        // Widths from intrinsics, not from a measure: this policy also answers the row's intrinsic height
        // (DeskFitRows decides with it), and there an unbounded measure reports no real width.
        val openW = openM.maxIntrinsicWidth(Constraints.Infinity)
        val sideBySide = nameM.maxIntrinsicWidth(Constraints.Infinity) + gap + openW <= width
        val openP = openM.measure(Constraints(maxWidth = width))
        if (sideBySide) {
            val nameP = nameM.measure(Constraints(maxWidth = (width - gap - openW).coerceAtLeast(0)))
            val h = maxOf(nameP.height, openP.height)
            layout(width, h) {
                nameP.placeRelative(0, (h - nameP.height) / 2)
                openP.placeRelative(width - openP.width, (h - openP.height) / 2)
            }
        } else {
            val nameP = nameM.measure(Constraints(maxWidth = width))
            layout(width, nameP.height + openP.height) {
                nameP.placeRelative(0, 0)
                openP.placeRelative(0, nameP.height)
            }
        }
    }
}

@Composable
private fun ProjectsTile(data: DeskTileData.Projects, size: DeskTileSize, env: DeskTileEnv, modifier: Modifier) {
    val editing = LocalDeskTileEditing.current
    val title = stringResource(Res.string.desk_tile_projects)
    // R5: Amber plate + folder icon, the count in amber.
    val amber = AppDeskColors.accent(AppAccent.Amber)
    if (data.projectCount == 0 || data.top.isEmpty()) {
        DeskTileSurface(modifier) {
            if (size == DeskTileSize.Small) {
                Column(
                    Modifier.fillMaxSize().clickable(enabled = !editing) { env.onIntent(DeskIntent.NewProject) }.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    DeskQuietHeader(Icons.Outlined.FolderOpen, title, accent = amber)
                    Text(stringResource(Res.string.desk_projects_empty_title), style = deskMetaStyle(), color = AppDeskColors.tileMeta(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            } else {
                // Top-aligned title and body, the "+ New" slot on the foot (R5 Projects empty).
                FitColumn(Modifier.fillMaxSize()) {
                    DeskQuietHeader(Icons.Outlined.FolderOpen, title, PlateHeaderPadding.fitPriority(FitPriority.Header), accent = amber)
                    Text(
                        stringResource(Res.string.desk_projects_empty_title),
                        style = deskRowTitleStrongStyle(),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fitPriority(FitPriority.Row).padding(start = 16.dp, end = 16.dp, top = 8.dp),
                    )
                    DeskFillText(stringResource(Res.string.desk_projects_empty_body), deskMetaStyle(), AppDeskColors.tileMeta(), Modifier.fitFill().padding(horizontal = 16.dp))
                    Box(Modifier.fitPriority(FitPriority.Footer).padding(start = 12.dp, end = 12.dp, bottom = 4.dp)) {
                        DeskActionSlot(
                            Icons.Outlined.Add,
                            stringResource(Res.string.desk_action_new),
                            stringResource(Res.string.desk_projects_new),
                            amber,
                            { env.onIntent(DeskIntent.NewProject) },
                            Modifier.testTag("desk_projects_new"),
                            fill = size == DeskTileSize.Square,
                        )
                    }
                }
            }
        }
        return
    }
    val nameStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium)
    DeskTileSurface(modifier) {
        if (size == DeskTileSize.Small) {
            val top = data.top.first()
            val more = (data.projectCount - 1).coerceAtLeast(0)
            // Header · project · its "N open" line, top-aligned (R5); a one-row tile at 1.3× has no room for
            // all three (the "1 open" line was cut at the tile's foot, QA 2026-12-10) — the line goes.
            Box(
                Modifier.fillMaxSize().clickable(enabled = !editing) { env.onIntent(DeskIntent.OpenProject(null)) }.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
                contentAlignment = Alignment.TopStart,
            ) {
                FitColumn(Modifier.fillMaxWidth(), wrapHeight = true) {
                    DeskQuietHeader(Icons.Outlined.FolderOpen, title, Modifier.fitPriority(FitPriority.Header), accent = amber) { DeskStatusText(data.projectCount.toString(), amber.text) }
                    FitGap(2.dp)
                    Row(Modifier.fitPriority(FitPriority.Row), verticalAlignment = Alignment.CenterVertically) {
                        ProjectSquare(top.checklistId)
                        Spacer(Modifier.width(8.dp))
                        Text(top.name, style = nameStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    val open = stringResource(Res.string.desk_projects_open, top.openCount)
                    val sub = if (more > 0) {
                        stringResource(Res.string.desk_row_meta, open, pluralStringResource(Res.plurals.desk_projects_more, more, more))
                    } else {
                        open
                    }
                    // "7 open · 2 more": the "· 2 more" drops out whole before "7 open" is cut (R5 rule 4).
                    DeskFirstFitText(
                        listOf(sub, open),
                        deskMetaStyle(),
                        AppDeskColors.tileMeta(),
                        Modifier.fitPriority(FitPriority.Extra).padding(start = 20.dp),
                    )
                }
            }
        } else {
            FitColumn(Modifier.fillMaxSize()) {
                DeskQuietHeader(
                    Icons.Outlined.FolderOpen,
                    title,
                    PlateHeaderPadding.fitPriority(FitPriority.Header).clickable(enabled = !editing) { env.onIntent(DeskIntent.OpenProject(null)) },
                    accent = amber,
                ) { DeskStatusText(data.projectCount.toString(), amber.text) }
                // As many projects as the tile's height holds; the rest — capped list included — is "N more".
                // Top-aligned (R5 rule 2), the "N more" line on the tile's foot.
                val openStyle = deskMetaStyle().copy(fontSize = 12.sp, fontFeatureSettings = "tnum")
                DeskFitRows(
                    count = data.top.size,
                    hiddenBeyond = (data.projectCount - data.top.size).coerceAtLeast(0),
                    modifier = Modifier.fitFill(minHeight = DeskRowMin * data.top.size),
                    overflow = { hidden -> DeskOverflowLine(pluralStringResource(Res.plurals.desk_projects_more, hidden, hidden), start = 36.dp) },
                ) { i ->
                    val p = data.top[i]
                    Box(Modifier.fillMaxSize()) {
                        if (i > 0) DeskRowDivider()
                        Row(
                            Modifier
                                .fillMaxSize()
                                .heightIn(min = 48.dp)
                                .clickable(enabled = !editing) { env.onIntent(DeskIntent.OpenProject(p.checklistId)) }
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ProjectSquare(p.checklistId)
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                ProjectNameAndOpen(
                                    name = p.name,
                                    open = stringResource(Res.string.desk_projects_open, p.openCount),
                                    nameStyle = nameStyle,
                                    openStyle = openStyle,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                // R5 Projects Large: a 4dp bar in the project's own colour, done / total.
                                if (size == DeskTileSize.Large && p.total > 0) {
                                    val pa = AppDeskColors.accent(AppDeskColors.accentFor(p.checklistId))
                                    Spacer(Modifier.height(6.dp))
                                    AppLinearProgressIndicator(
                                        progress = { p.done.toFloat() / p.total },
                                        color = pa.ink,
                                        trackColor = pa.tint,
                                        modifier = Modifier.fillMaxWidth().height(4.dp).clip(AppShapeTokens.Pill),
                                    )
                                }
                            }
                        }
                    }
                }
                // Room under few projects (one project on a tall tile): where the next one starts —
                // the same fill rule as a list's "Add an item"; the first thing to go when rows need it.
                if (!editing) {
                    DeskFooterAction(
                        Icons.Outlined.Add,
                        stringResource(Res.string.desk_projects_new),
                        { env.onIntent(DeskIntent.NewProject) },
                        Modifier.fitPriority(FitPriority.Extra),
                        color = amber.text,
                    )
                }
            }
        }
    }
}

// ─── Tile-level states ──────────────────────────────────────────────────────

/** The kind's header outside its data: the same plate (or none) as the ready tile, so states do not jump. */
@Composable
private fun TileTitleHeader(kind: DeskTileKind, listKey: Long, modifier: Modifier = Modifier) {
    val plate = kind.plateAccent(listKey)
    DeskQuietHeader(
        kind.icon(),
        kind.label(),
        (if (plate != null) PlateHeaderPadding else HeaderPadding).then(modifier),
        accent = plate?.let { AppDeskColors.accent(it) },
    )
}

/** Skeleton per tile, only after [delayMillis] (§3 common states) — a fast read never flashes it. */
@Composable
internal fun DeskSkeletonTile(kind: DeskTileKind, size: DeskTileSize, delayMillis: Long, modifier: Modifier, listKey: Long = 0L) {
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
            TileTitleHeader(kind, listKey, Modifier.fitPriority(FitPriority.Header))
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
private fun DeskErrorTile(kind: DeskTileKind, size: DeskTileSize, onRetry: () -> Unit, modifier: Modifier, listKey: Long) {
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
            TileTitleHeader(kind, listKey, Modifier.fitPriority(FitPriority.Header))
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
private fun DeskSourceGoneTile(kind: DeskTileKind, title: String?, onRemove: () -> Unit, onChooseList: () -> Unit, modifier: Modifier, listKey: Long) {
    DeskTileSurface(modifier, shape = kind.shape()) {
        FitColumn(Modifier.fillMaxSize()) {
            TileTitleHeader(kind, listKey, Modifier.fitPriority(FitPriority.Header))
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
