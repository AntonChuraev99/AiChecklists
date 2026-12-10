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

internal fun DeskTileKind.shape() =
    if (this == DeskTileKind.Today) AppDeskShapes.TodayTile else AppDeskShapes.Tile

/**
 * The accent of a kind whose header carries an icon plate (R4.4). Quick capture, Projects and
 * Checklist head with the title alone, as on the approved canvas — their colour lives in the body
 * (capture buttons, project squares, the list's accent).
 */
private fun DeskTileKind.plateAccent(): AppAccent? = when (this) {
    DeskTileKind.Today, DeskTileKind.WeekAhead -> AppAccent.Blue
    DeskTileKind.NextReminder -> AppAccent.Peach
    DeskTileKind.Progress -> AppAccent.Green
    DeskTileKind.Checklist, DeskTileKind.QuickCapture, DeskTileKind.Projects -> null
}

/** A title-only header: 12 over / 4 under its 24dp line — the §3 40dp header. */
private val HeaderPadding = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)

/** A header with a 32dp plate keeps the same 40dp: 8 over, nothing under. */
private val PlateHeaderPadding = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp)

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
            CappedFontScale(1.5f) {
            Row(
                // 32dp plate, not 36: the §3 40dp header holds. A 36dp plate made it 44dp, and the Wide
                // tile (88dp = header + one 48dp row) dropped its only row, the Large one its "Add for today".
                Modifier
                    .fitPriority(FitPriority.Header)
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
                if (size == DeskTileSize.Square) {
                    // Two columns at 1.3× left the status a lone "…" beside the 18sp title (audit
                    // 2026-12-10): the plate yields first, then the status — never an ellipsis for a count.
                    DeskHeaderFit(plate = plate, title = title, status = status, modifier = Modifier.weight(1f))
                } else {
                    plate()
                    Spacer(Modifier.width(10.dp))
                    title()
                    Spacer(Modifier.width(12.dp))
                    // The title is never the one that shrinks; the status takes what is left and ellipsizes.
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { status?.invoke() }
                }
                if (addInHeader) {
                    Spacer(Modifier.width(8.dp))
                    TodayHeaderAddButton(addLabel, onAdd, blue)
                }
            }
            }

            if (empty) {
                if (size == DeskTileSize.Wide) {
                    // 88dp: no room for the disc — the header already says "7 of 7 done".
                    DeskFooterAction(Icons.Outlined.Add, addLabel, onAdd, Modifier.fitPriority(FitPriority.Footer), color = blue.text)
                } else {
                    TodayEmptyBody(data, Modifier.fitFill())
                    DeskFooterAction(Icons.Outlined.Add, addLabel, onAdd, Modifier.fitPriority(FitPriority.Footer), color = blue.text)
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
                    // Rows + their "N more" line when items are already left out: the add row goes before a
                    // row does (audit 2026-12-10: Large showed 1 of 2 rows, "3 more today" and the add row).
                    modifier = Modifier.fitFill(minHeight = DeskRowMin * (candidates.size.coerceAtLeast(1) + if (beyond > 0) 1 else 0)),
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
                ) { i ->
                    Box(Modifier.fillMaxSize()) {
                        if (i > 0) DeskRowDivider()
                        if (i < candidates.size) {
                            // A lone row on a 2-column tile names itself in two lines, not "Collect t…".
                            val lone = size == DeskTileSize.Square && candidates.size == 1 && beyond == 0 && done == null
                            TodayRow(candidates[i], singleLine, env, Modifier.fillMaxHeight(), titleMaxLines = if (lone) 2 else 1)
                        } else if (done != null) {
                            TodayTaskRow(task = done, overdue = false, done = true, singleLine = singleLine, env = env, modifier = Modifier.fillMaxHeight())
                        }
                    }
                }
                // Room left under the rows (few items): the add row, first to go when it is short.
                DeskFooterAction(Icons.Outlined.Add, addLabel, onAdd, Modifier.fitPriority(FitPriority.Extra), color = blue.text)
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
        val width = constraints.maxWidth
        val gap = 10.dp.roundToPx()
        val textM = measurables.first { it.layoutId == TodayStatusText }
        val barM = measurables.firstOrNull { it.layoutId == TodayStatusBar }
        val bar = barM?.measure(Constraints())
        val need = textM.maxIntrinsicWidth(Int.MAX_VALUE)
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
                        val blue = AppDeskColors.accent(AppAccent.Blue)
                        Box(
                            Modifier.size(48.dp).background(blue.tint, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Outlined.EventAvailable, null, tint = blue.text, modifier = Modifier.size(24.dp))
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
private fun TodayRow(row: DeskTodayRow, singleLine: Boolean, env: DeskTileEnv, modifier: Modifier = Modifier, titleMaxLines: Int = 1) {
    TodayTaskRow(task = row.task, overdue = row.overdue, done = false, singleLine = singleLine, env = env, modifier = modifier, titleMaxLines = titleMaxLines)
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
        titleMaxLines = titleMaxLines,
        meta = if (singleLine) null else {
            {
                // The time leads: on a 2-column tile the list name is what ellipsizes ("15:00 · Biol…"),
                // never the time ("Biology · 1…", audit 2026-12-10).
                val meta = if (timeText != null && !overdue) {
                    stringResource(Res.string.desk_row_meta, timeText, task.listTitle)
                } else {
                    timeText ?: task.listTitle
                }
                Text(
                    meta,
                    style = if (overdue) deskMetaStyle().copy(fontWeight = FontWeight.Medium) else deskMetaStyle(),
                    color = if (done) AppDeskColors.doneText() else metaColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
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
                Column(Modifier.weight(1f)) {
                    Text(reminder.task.item.text, style = deskRowTitleStrongStyle(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (meta != null) {
                        Text(meta, style = deskMetaStyle(), color = AppDeskColors.tileMeta(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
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
                // The title takes the room between the header and the value block, centred in it: the
                // leftover splits above and below the title instead of one ~48dp band under it (QA
                // 2026-12-10), and the time, its repeat line and Done still sit together over the foot.
                // It claims one line, so the repeat and the note go before it is squeezed out.
                Box(
                    Modifier.fitFill(minHeight = with(LocalDensity.current) { 26.sp.toDp() }).fillMaxWidth().padding(horizontal = 16.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(
                        reminder.task.item.text,
                        style = deskRowTitleStrongStyle().copy(lineHeight = 20.sp),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                CappedFontScale(1.3f) {
                    Text(
                        time,
                        style = deskHeroStyle(34.sp),
                        maxLines = 1,
                        modifier = Modifier.fitPriority(FitPriority.Overflow).padding(horizontal = 16.dp),
                    )
                }
                // The repeat ("Monthly", as on the canvas) and the note, each on its own line; a short
                // tile drops the note first, then the repeat.
                reminder.repeatRule?.shortLabel()?.let { rule ->
                    ReminderRepeatLine(rule, Modifier.fitPriority(FitPriority.Extra).padding(horizontal = 16.dp))
                }
                reminder.task.item.note?.takeIf { it.isNotBlank() }?.let { note ->
                    Text(
                        note,
                        style = deskMetaStyle(),
                        color = AppDeskColors.tileMeta(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fitPriority(FitPriority.Extra - 1).padding(horizontal = 16.dp),
                    )
                }
                FitGap(4.dp)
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

/** The repeat line: "Ask about the crown · Monthly", either part alone, or nothing. */
@Composable
private fun reminderMeta(reminder: DeskReminder): String? {
    val note = reminder.task.item.note?.takeIf { it.isNotBlank() }
    val rule = reminder.repeatRule?.shortLabel()
    return when {
        note != null && rule != null -> stringResource(Res.string.desk_row_meta, note, rule)
        else -> note ?: rule
    }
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
    DeskTileSurface(modifier) {
        if (size != DeskTileSize.Square) {
            // Header + "Nothing coming up" as one centred group: split to the two edges they left a ~31dp
            // band on a Wide tile; the line may take two lines on a narrow one ("Nothing coming …").
            Column(
                Modifier.fillMaxSize().clickable(enabled = !LocalDeskTileEditing.current, onClick = onAdd).padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
            ) {
                DeskQuietHeader(Icons.Outlined.NotificationsNone, stringResource(Res.string.desk_tile_next_reminder), accent = peach)
                Text(stringResource(Res.string.desk_reminder_empty_title), style = deskMetaStyle(), color = AppDeskColors.tileMeta(), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            return@DeskTileSurface
        }
        FitColumn(Modifier.fillMaxSize()) {
            DeskQuietHeader(Icons.Outlined.NotificationsNone, stringResource(Res.string.desk_tile_next_reminder), PlateHeaderPadding.fitPriority(FitPriority.Header), accent = peach)
            Column(Modifier.fitFill().padding(horizontal = 16.dp), verticalArrangement = Arrangement.Center) {
                Text(stringResource(Res.string.desk_reminder_empty_title), style = deskRowTitleStrongStyle(), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(stringResource(Res.string.desk_reminder_empty_body), style = deskMetaStyle(), color = AppDeskColors.tileMeta(), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            DeskFooterAction(Icons.Outlined.Add, stringResource(Res.string.desk_reminder_add), onAdd, Modifier.fitPriority(FitPriority.Footer), color = peach.text)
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
    val accent = AppDeskColors.accent(AppDeskColors.accentFor(data.checklistId ?: tileId))
    val green = AppDeskColors.accent(AppAccent.Green)
    DeskTileSurface(modifier) {
        FitColumn(Modifier.fillMaxSize()) {
            DeskQuietHeader(
                null,
                data.title,
                HeaderPadding.fitPriority(FitPriority.Header).clickable(enabled = !LocalDeskTileEditing.current && !busy, onClick = open),
                titleMaxLines = if (size == DeskTileSize.Square) 2 else 1,
            ) { DeskStatusText(stringResource(Res.string.desk_count, data.done, data.total), accent.text) }

            when {
                allDone -> Row(
                    Modifier.fitFill().padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(56.dp)) {
                        AppProgressRing(checked = data.done, total = data.total, size = 56.dp, strokeWidth = 6.dp, completeColor = green.ink, trackColor = green.tint)
                    }
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(Res.string.desk_checklist_all_done, data.total), style = deskRowTitleStrongStyle(), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        data.fillName?.let { Text(it, style = deskMetaStyle(), color = AppDeskColors.tileMeta(), maxLines = 2, overflow = TextOverflow.Ellipsis) }
                    }
                }
                // A fresh list: the calm disc + "No items yet", centred in the room the add row leaves.
                data.uncheckedRows.isEmpty() -> ChecklistEmptyBody(accent, Modifier.fitFill(minHeight = DeskRowMin))
                else -> {
                    val row: @Composable (ChecklistFillItem, Modifier) -> Unit = { item, m ->
                        DeskTaskRow(
                            title = item.text,
                            checked = item.checked,
                            important = item.priority > 0,
                            checkedColor = accent.ink,
                            modifier = m,
                            toggleTag = "desk_checklist_row_${item.id}_check",
                            // Square is 2 columns: a lone row name gets a second line rather than "Call mo…".
                            // With two or more rows the second line would push a row out (fs1.3 showed one
                            // two-line row and hid the rest), so they stay one line each.
                            titleMaxLines = if (size == DeskTileSize.Square && data.uncheckedRows.size == 1) 2 else 1,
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
                        centerLeftover = true,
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
                allDone && data.checklistId != null -> DeskFooterAction(
                    Icons.Outlined.Refresh,
                    stringResource(Res.string.desk_checklist_new_round),
                    { env.onIntent(DeskIntent.StartNewRound(data.checklistId)) },
                    Modifier.fitPriority(FitPriority.Footer),
                    color = accent.text,
                )
                data.isExample -> ChecklistFooterLine(Modifier.fitPriority(FitPriority.Footer)) {
                    Text(stringResource(Res.string.desk_checklist_example), style = deskMetaStyle(), color = AppDeskColors.tileMeta(), modifier = Modifier.weight(1f))
                    if (!LocalDeskTileEditing.current) {
                        AppButtonText(
                            text = stringResource(Res.string.desk_checklist_remove),
                            onClick = { env.onIntent(DeskIntent.RemoveTile(tileId, DeskOpSource.TileMenu)) },
                        )
                    }
                }
                data.fillName != null -> ChecklistFooterLine(Modifier.fitPriority(FitPriority.Footer)) {
                    Text(data.fillName, style = deskMetaStyle(), color = AppDeskColors.tileMeta(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** "No items yet" over the list's tint disc — the disc only when the room holds it (like Free day). */
@Composable
private fun ChecklistEmptyBody(accent: AppAccentColors, modifier: Modifier) {
    BoxWithConstraints(modifier.fillMaxWidth().padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
        val roomForDisc = maxHeight >= FreeDayDiscMinHeight
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (roomForDisc) {
                Box(Modifier.size(48.dp).background(accent.tint, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Checklist, null, tint = accent.text, modifier = Modifier.size(24.dp))
                }
                Spacer(Modifier.height(8.dp))
            }
            Text(
                stringResource(Res.string.desk_checklist_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = AppDeskColors.tileMeta(),
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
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
    val green = AppDeskColors.accent(AppAccent.Green)
    val fraction = if (data.total == 0) 0f else data.done.toFloat() / data.total
    DeskTileSurface(modifier) {
        if (size == DeskTileSize.Square) {
            FitColumn(open.fillMaxSize()) {
                DeskQuietHeader(Icons.Outlined.Checklist, data.title, PlateHeaderPadding.fitPriority(FitPriority.Header), accent = green, titleMaxLines = 2)
                // The hero: a 96dp green ring on its tint track, the count in the middle (R4.3 / R4.4).
                // The ring claims its own height: the fill name goes before the ring is clipped.
                Box(Modifier.fitFill(minHeight = ProgressRingSize + 8.dp).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    AppProgressRing(
                        checked = data.done,
                        total = data.total,
                        size = ProgressRingSize,
                        strokeWidth = 10.dp,
                        progressColor = green.ink,
                        completeColor = green.ink,
                        trackColor = green.tint,
                        centre = {
                            CappedFontScale(1.3f) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    if (data.total <= AppProgressRingDefaults.LabelMaxTotal) {
                                        Text(stringResource(Res.string.desk_count, data.done, data.total), style = deskHeroStyle(22.sp), maxLines = 1)
                                    }
                                    Text(
                                        stringResource(Res.string.desk_percent, (fraction * 100).roundToInt()),
                                        style = deskNumberStyle().copy(fontSize = 11.sp, lineHeight = 14.sp),
                                        color = green.text,
                                        maxLines = 1,
                                    )
                                }
                            }
                        },
                    )
                }
                data.fillName?.let {
                    Text(
                        it,
                        style = deskMetaStyle(),
                        color = AppDeskColors.tileMeta(),
                        textAlign = TextAlign.Center,
                        // Two lines on a 2-column tile rather than "Shopping Satur…" (audit 2026-12-10).
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fitPriority(FitPriority.Extra).fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                    )
                }
            }
        } else {
            // Small (R4 Sizes): no plate — two columns are the list name's room; the green count + bar
            // carry the colour.
            // The group is centred in the tile, not split to its two edges: a fill between header and bar
            // left a ~46dp empty band on a one-row tile at 1.3× (owner's device; R4.3 fill rule ≤ 24dp).
            Box(open.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp), contentAlignment = Alignment.CenterStart) {
            FitColumn(Modifier.fillMaxWidth(), wrapHeight = true) {
                DeskQuietHeader(null, data.title, Modifier.fitPriority(FitPriority.Header)) {
                    DeskStatusText(stringResource(Res.string.desk_count, data.done, data.total), green.text, bold = true)
                }
                FitGap(10.dp)
                data.fillName?.let {
                    Text(it, style = deskMetaStyle(), color = AppDeskColors.tileMeta(), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fitPriority(FitPriority.Extra).padding(bottom = 6.dp))
                }
                AppLinearProgressIndicator(
                    progress = { fraction },
                    color = green.ink,
                    trackColor = green.tint,
                    modifier = Modifier.fitPriority(FitPriority.Footer).fillMaxWidth().height(8.dp).clip(AppShapeTokens.Pill),
                )
            }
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
                // A short line, not seven empty columns and a band (§3 fill rule).
                WeekEmptyBody(Modifier.fitFill(minHeight = 24.dp))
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
private fun WeekAgendaRow(row: DeskWeekAgendaRow, singleLine: Boolean, env: DeskTileEnv, modifier: Modifier) {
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
    )
}

/** "Nothing planned this week" over the calm week disc — the disc only when the room holds it. */
@Composable
private fun WeekEmptyBody(modifier: Modifier) {
    BoxWithConstraints(modifier.fillMaxWidth().padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
        val roomForDisc = maxHeight >= FreeDayDiscMinHeight
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (roomForDisc) {
                val blue = AppDeskColors.accent(AppAccent.Blue)
                Box(Modifier.size(48.dp).background(blue.tint, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.DateRange, null, tint = blue.text, modifier = Modifier.size(24.dp))
                }
                Spacer(Modifier.height(8.dp))
            }
            Text(
                stringResource(Res.string.desk_week_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = AppDeskColors.tileMeta(),
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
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
                    Text(
                        abbr,
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                        color = if (day.isToday) blue.text else AppDeskColors.tileMeta(),
                        maxLines = 1,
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
                    // Up to two dots a day (R4.4), hanging under the disc without taking height: most
                    // days have none, and a reserved 8dp row read as an empty band (device check).
                    Box(Modifier.height(0.dp).wrapContentHeight(Alignment.Top, unbounded = true)) {
                        Row(Modifier.padding(top = 3.dp).height(6.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            repeat(day.dots.coerceAtMost(WeekMaxDots)) {
                                Box(Modifier.size(6.dp).background(blue.ink, CircleShape))
                            }
                        }
                    }
                }
            }
        }
    }
}

/** R4.4: "up to two dots per day". */
private const val WeekMaxDots = 2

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
            buttons.forEach { b -> QuickCaptureButton(b, env) }
        }
    } }
}

/** One capture action: tint ground, icon + label — side by side when they fit, else stacked. */
@Composable
private fun QuickCaptureButton(b: CaptureButton, env: DeskTileEnv) {
    val accent = AppDeskColors.accent(b.accent)
    Box(
        Modifier
            .heightIn(min = CaptureButtonMin)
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
            measurePolicy = CaptureButtonContentPolicy,
        )
    }
}

/**
 * Icon + label side by side when the label fits whole beside the icon, else the label under the
 * icon. Intrinsics follow the same rule, so [QuickCaptureLayout] can ask how tall a button is at a
 * width ([minIntrinsicHeight]) and how narrow it can be with its label whole ([minIntrinsicWidth]).
 */
private object CaptureButtonContentPolicy : MeasurePolicy {
    private const val GAP_H = 8
    private const val GAP_V = 2

    private fun IntrinsicMeasureScope.sideBySide(icon: IntrinsicMeasurable, label: IntrinsicMeasurable, width: Int) =
        icon.maxIntrinsicWidth(Constraints.Infinity) + GAP_H.dp.roundToPx() + label.maxIntrinsicWidth(Constraints.Infinity) <= width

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
        fun arrangements(gap: Int): List<List<IntArray>> =
            (if (square) listOf(column(gap), grid(gap), row(gap)) else listOf(row(gap), grid(gap), column(gap))).filterNotNull()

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

private class CaptureButton(
    val kind: DeskCaptureKind,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val label: org.jetbrains.compose.resources.StringResource,
    val accent: AppAccent,
)

// ─── Projects ───────────────────────────────────────────────────────────────

/** The 10dp rounded square in a project's own accent (R4.4). */
@Composable
private fun ProjectSquare(checklistId: Long) {
    Box(Modifier.size(10.dp).background(AppDeskColors.accent(AppDeskColors.accentFor(checklistId)).ink, RoundedCornerShape(3.dp)))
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
            Text(name, style = nameStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
    if (data.projectCount == 0 || data.top.isEmpty()) {
        DeskTileSurface(modifier) {
            if (size == DeskTileSize.Small) {
                Column(
                    Modifier.fillMaxSize().clickable(enabled = !editing) { env.onIntent(DeskIntent.NewProject) }.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    DeskQuietHeader(null, title)
                    Text(stringResource(Res.string.desk_projects_empty_title), style = deskMetaStyle(), color = AppDeskColors.tileMeta(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            } else {
                FitColumn(Modifier.fillMaxSize()) {
                    DeskQuietHeader(null, title, HeaderPadding.fitPriority(FitPriority.Header))
                    Column(Modifier.fitFill().padding(horizontal = 16.dp), verticalArrangement = Arrangement.Center) {
                        Text(stringResource(Res.string.desk_projects_empty_title), style = deskRowTitleStrongStyle(), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(stringResource(Res.string.desk_projects_empty_body), style = deskMetaStyle(), color = AppDeskColors.tileMeta(), maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                    DeskFooterAction(Icons.Outlined.Add, stringResource(Res.string.desk_projects_new), { env.onIntent(DeskIntent.NewProject) }, Modifier.fitPriority(FitPriority.Footer), color = AppDeskColors.accent(AppAccent.Blue).text)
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
            // Header · project · its "N open" line, centred as a group; a one-row tile at 1.3× has no room
            // for all three (the "1 open" line was cut at the tile's foot, QA 2026-12-10) — the line goes.
            Box(
                Modifier.fillMaxSize().clickable(enabled = !editing) { env.onIntent(DeskIntent.OpenProject(null)) }.padding(horizontal = 16.dp, vertical = 10.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                FitColumn(Modifier.fillMaxWidth(), wrapHeight = true) {
                    DeskQuietHeader(null, title, Modifier.fitPriority(FitPriority.Header)) { DeskStatusText(data.projectCount.toString()) }
                    FitGap(4.dp)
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
                    Text(sub, style = deskMetaStyle(), color = AppDeskColors.tileMeta(), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fitPriority(FitPriority.Extra).padding(start = 18.dp))
                }
            }
        } else {
            FitColumn(Modifier.fillMaxSize()) {
                DeskQuietHeader(
                    null,
                    title,
                    HeaderPadding.fitPriority(FitPriority.Header).clickable(enabled = !editing) { env.onIntent(DeskIntent.OpenProject(null)) },
                ) { DeskStatusText(data.projectCount.toString()) }
                // As many projects as the tile's height holds; the rest — capped list included — is "N more".
                val openStyle = deskMetaStyle().copy(fontSize = 12.sp, fontFeatureSettings = "tnum")
                DeskFitRows(
                    count = data.top.size,
                    hiddenBeyond = (data.projectCount - data.top.size).coerceAtLeast(0),
                    centerLeftover = true,
                    modifier = Modifier.fitFill(minHeight = DeskRowMin * data.top.size),
                    overflow = { hidden -> DeskOverflowLine(pluralStringResource(Res.plurals.desk_projects_more, hidden, hidden), start = 34.dp) },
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
                            ProjectNameAndOpen(
                                name = p.name,
                                open = stringResource(Res.string.desk_projects_open, p.openCount),
                                nameStyle = nameStyle,
                                openStyle = openStyle,
                                modifier = Modifier.weight(1f),
                            )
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
                        color = AppDeskColors.accent(AppAccent.Blue).text,
                    )
                }
            }
        }
    }
}

// ─── Tile-level states ──────────────────────────────────────────────────────

/** The kind's header outside its data: the same plate (or none) as the ready tile, so states do not jump. */
@Composable
private fun TileTitleHeader(kind: DeskTileKind, modifier: Modifier = Modifier) {
    val plate = kind.plateAccent()
    DeskQuietHeader(
        kind.icon(),
        kind.label(),
        (if (plate != null) PlateHeaderPadding else HeaderPadding).then(modifier),
        accent = plate?.let { AppDeskColors.accent(it) },
    )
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
            TileTitleHeader(kind, Modifier.fitPriority(FitPriority.Header))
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
            TileTitleHeader(kind, Modifier.fitPriority(FitPriority.Header))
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
    DeskTileSurface(modifier, shape = kind.shape()) {
        FitColumn(Modifier.fillMaxSize()) {
            TileTitleHeader(kind, Modifier.fitPriority(FitPriority.Header))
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
