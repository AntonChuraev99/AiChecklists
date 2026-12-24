package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import aichecklists.core.designsystem.generated.resources.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDeskShapes
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTileColors
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTilePalette
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DESK_SKELETON_DELAY_MILLIS
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskDensity
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskIntent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskOpSource
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPackedTile
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskReminder
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTask
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileBinding
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileSize
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai.DeskAiTile
import kotlinx.coroutines.delay
import kotlinx.datetime.TimeZone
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
    val onAddListTile: (kind: DeskTileKind, size: DeskTileSize) -> Unit,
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

/**
 * Everything a tile reads besides its own data. The clock is a [State]: the arc and the dial read it while
 * drawing, a countdown reads it in its own line, so a minute's tick never recomposes the desk.
 */
internal class DeskTileEnv(
    private val clock: State<Long>,
    val timeZone: TimeZone,
    val density: DeskDensity,
    val onIntent: (DeskIntent) -> Unit,
    val actions: DeskItemActions,
    val skeletonDelayMillis: Long = DESK_SKELETON_DELAY_MILLIS,
    val highlightItemId: String? = null,
    /** The running clock of a live countdown; null = the clock of [now] stands (samples, tests). */
    val wallClock: (() -> Long)? = null,
) {
    /** A standing clock: gallery samples and tests. */
    constructor(
        nowMillis: Long,
        timeZone: TimeZone,
        density: DeskDensity,
        onIntent: (DeskIntent) -> Unit,
        actions: DeskItemActions,
        skeletonDelayMillis: Long = DESK_SKELETON_DELAY_MILLIS,
        highlightItemId: String? = null,
    ) : this(mutableStateOf(nowMillis), timeZone, density, onIntent, actions, skeletonDelayMillis, highlightItemId)

    val now: () -> Long = { clock.value }

    /** Something about the time that changes rarely: recomposes the caller only when the answer does. */
    @Composable
    fun <T> derived(read: (nowMillis: Long) -> T): T {
        val state = remember(this, read) { derivedStateOf { read(clock.value) } }
        return state.value
    }

    /** Today's local epoch day. */
    @Composable
    fun rememberToday(): Long = derived { epochDayOfMillis(it, timeZone) }

    /** The local hour, 0..23. */
    @Composable
    fun rememberHour(): Int = derived { deskHourOf(it, timeZone) }
}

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
    // The list a per-list tile shows, for its colour before its data is there (skeleton, error).
    val listKey = (packed.placement.binding as? DeskTileBinding.Checklist)?.checklistId ?: tileId
    val sky = deskSkyStep(env.rememberHour())
    when (content) {
        null, DeskTileContent.Loading -> DeskSkeletonTile(kind, size, env.skeletonDelayMillis, modifier, listKey, sky)
        DeskTileContent.Error -> DeskMessageTile(
            kind = kind,
            colors = kind.colors(listKey, sky),
            size = size,
            title = stringResource(Res.string.desk_tile_error_title),
            body = stringResource(Res.string.desk_tile_error_body),
            action = stringResource(Res.string.desk_tile_retry),
            icon = DeskTileIcons.Refresh,
            onAction = { env.onIntent(DeskIntent.RetryTile(tileId)) },
            modifier = modifier,
        )
        is DeskTileContent.SourceGone -> DeskMessageTile(
            kind = kind,
            colors = AppTilePalette.Graphite,
            size = size,
            title = content.lastKnownTitle?.let { stringResource(Res.string.desk_tile_gone_title, it) } ?: stringResource(Res.string.desk_tile_gone_unknown),
            body = stringResource(Res.string.desk_tile_gone_pick),
            action = stringResource(Res.string.desk_tile_choose_list),
            icon = DeskTileIcons.List,
            onAction = { env.actions.onChooseList(tileId) },
            modifier = modifier,
            onRemove = { env.onIntent(DeskIntent.RemoveTile(tileId, DeskOpSource.TileMenu)) },
        )
        is DeskTileContent.Ready -> when (val data = content.data) {
            is DeskTileData.Today -> DeskTodayTile(data, size, env, modifier)
            is DeskTileData.NextReminder -> DeskReminderTile(data.reminder, size, env, modifier)
            is DeskTileData.Checklist -> DeskChecklistTile(tileId, data, size, env, modifier)
            is DeskTileData.Progress -> DeskProgressTile(data, size, env, modifier)
            is DeskTileData.WeekAhead -> DeskWeekTile(data, size, env, modifier)
            DeskTileData.QuickCapture -> DeskCaptureTile(size, env, modifier)
            is DeskTileData.Projects -> DeskProjectsTile(data, size, env, modifier)
            is DeskTileData.Ai -> DeskAiTile(data, size, env, modifier, tileId)
        }
    }
}

private fun DeskTileKind.icon(): ImageVector = when (this) {
    DeskTileKind.Today -> DeskTileIcons.Today
    DeskTileKind.NextReminder -> DeskTileIcons.Bell
    DeskTileKind.Checklist -> DeskTileIcons.List
    DeskTileKind.Progress -> DeskTileIcons.Progress
    DeskTileKind.WeekAhead -> DeskTileIcons.Week
    DeskTileKind.QuickCapture -> DeskTileIcons.Camera
    DeskTileKind.Projects -> DeskTileIcons.Folder
    DeskTileKind.AiWidget -> DeskTileIcons.Progress
}

/** Every tile has one silhouette; the selection ring and the drag ghost follow it. */
internal fun DeskTileKind.shape() = AppDeskShapes.Tile

/** The field of a kind; Checklist and Progress wear their list's own colour, Today the [sky]'s. */
internal fun DeskTileKind.colors(listKey: Long, sky: DeskSky = DeskSky.Day): AppTileColors = when (this) {
    DeskTileKind.Today -> sky.colors
    DeskTileKind.NextReminder -> AppTilePalette.Peach
    DeskTileKind.Checklist, DeskTileKind.Progress -> AppTilePalette.ofList(listKey)
    DeskTileKind.WeekAhead -> AppTilePalette.Lilac
    DeskTileKind.QuickCapture -> AppTilePalette.Graphite
    DeskTileKind.Projects -> AppTilePalette.Amber
    // Without data: a loaded tile takes the accent of its recipe.
    DeskTileKind.AiWidget -> AppTilePalette.Graphite
}

// ─── Tile-level states ──────────────────────────────────────────────────────

/** The field at once, its blocks only after [delayMillis] — a fast read never flashes them. */
@Composable
internal fun DeskSkeletonTile(kind: DeskTileKind, size: DeskTileSize, delayMillis: Long, modifier: Modifier, listKey: Long = 0L, sky: DeskSky = DeskSky.Day) {
    var visible by remember { mutableStateOf(delayMillis <= 0L) }
    if (!visible) {
        LaunchedEffect(Unit) {
            delay(delayMillis)
            visible = true
        }
    }
    val c = kind.colors(listKey, sky)
    DeskTileField(c, modifier) {
        if (!visible) return@DeskTileField
        val low = size.rows == 1
        CappedFontScale(if (low) DeskLowScale else DeskTallScale) {
            Column(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = if (low) 12.dp else 14.dp, bottom = if (low) 12.dp else 9.dp)) {
                DeskQuietHeader(kind.icon(), kind.label(), colors = c)
                Spacer(Modifier.height(7.dp))
                Box(Modifier.size(96.dp, 26.dp).clip(RoundedCornerShape(13.dp)).background(c.box))
                if (!low) {
                    Spacer(Modifier.weight(1f))
                    Box(Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(14.dp)).background(c.box))
                    Spacer(Modifier.weight(1f))
                    Box(Modifier.wideBy(8.dp).fillMaxWidth().height(52.dp).clip(RoundedCornerShape(14.dp)).background(c.box))
                }
            }
        }
    }
}

/** A tile with nothing of its own to show: what happened, that nothing is lost, and the one way out. */
@Composable
internal fun DeskMessageTile(
    kind: DeskTileKind,
    colors: AppTileColors,
    size: DeskTileSize,
    title: String,
    body: String,
    action: String,
    icon: ImageVector,
    onAction: () -> Unit,
    modifier: Modifier,
    onRemove: (() -> Unit)? = null,
) {
    val editing = LocalDeskTileEditing.current
    // The tile's only other way out sits in its top corner, clear of the action.
    val remove: (@Composable () -> Unit)? = onRemove?.let {
        { DeskRoundButton(DeskTileIcons.Close, stringResource(Res.string.desk_checklist_remove), colors, it, disc = 28.dp, ground = colors.box, tint = AppTilePalette.Ink) }
    }
    DeskTileField(colors, modifier) {
        if (size.rows == 1) {
            CappedFontScale(DeskLowScale) {
                Row(
                    Modifier.fillMaxSize().padding(start = 15.dp, end = if (editing) 44.dp else 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FitColumn(Modifier.weight(1f), wrapHeight = true) {
                        DeskWordPhrase(title, 18f, maxLines = 2, Modifier.fitPriority(FitPriority.Header))
                        DeskCaption(body, colors, Modifier.fitPriority(FitPriority.Extra), size = 13f, maxLines = 2)
                    }
                    if (!editing) {
                        if (size.cols == 4) remove?.invoke()
                        DeskRoundButton(icon, action, colors, onAction)
                    }
                }
            }
            return@DeskTileField
        }
        CappedFontScale(DeskTallScale) {
            FitColumn(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 8.dp)) {
                DeskQuietHeader(kind.icon(), kind.label(), Modifier.fitPriority(FitPriority.Header), colors, trailing = remove)
                DeskWordPhrase(title, 23f, maxLines = 3, Modifier.fitPriority(FitPriority.Header).padding(top = 3.dp))
                DeskCaption(body, colors, Modifier.fitPriority(FitPriority.Extra).padding(top = 6.dp), maxLines = 2)
                Spacer(Modifier.fitFill().fillMaxHeight())
                DeskPill(action, icon, colors, onAction, Modifier.fitPriority(FitPriority.Footer).wideBy(5.dp))
            }
        }
    }
}
