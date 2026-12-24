package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai

import aichecklists.core.designsystem.generated.resources.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButtonText
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDeskShapes
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppMotion
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskDensity
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPackInput
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskScreenState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileSize
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.FirstFitDeskPacker
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiAction
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiDraftUi
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiExample
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiPhase
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiStudioUi
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskGutter
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskTileEnv
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.InertCover
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.isTileShown
import org.jetbrains.compose.resources.stringResource

internal const val DESK_AI_DRAFT_TAG = "desk_ai_draft"

/** The version of the widget on screen: the draft, or the one a change in words has not replaced yet. */
internal val DeskAiPhase.shownDraft: DeskAiDraftUi?
    get() = when (this) {
        is DeskAiPhase.Draft -> draft
        is DeskAiPhase.Editing -> previous
        else -> null
    }

/** Something of the widget being made stands at the end of the desk: a status, or a new widget's draft. */
internal val DeskAiStudioUi.onStage: Boolean
    get() = phase.hasStatusTile() || phase.shownDraft != null && editingTileId == null

/** The user looks at a draft or a question: the other tiles step back. Not for a build, the desk works on. */
internal val DeskAiStudioUi.dimsDesk: Boolean
    get() = open && (phase.shownDraft != null || phase is DeskAiPhase.NeedsDate)

/**
 * The desk with the kept tile that is being changed drawn as its draft, in its own place and at the draft's size.
 * The stored placements stay on the pack: menus and moves compare against them.
 */
internal fun DeskScreenState.Content.withDraft(density: DeskDensity): DeskScreenState.Content {
    val studio = aiStudio ?: return this
    val id = studio.editingTileId ?: return this
    val draft = studio.phase.shownDraft ?: return this
    // The tile was removed meanwhile: the draft goes on as a new widget, where Keep will put it.
    val packed = pack.tiles.firstOrNull { it.placement.id == id } ?: return copy(aiStudio = studio.copy(editingTileId = null))
    val shown = tiles + (id to DeskTileContent.Ready(draft.tile))
    // Edit Home packs the brief apart and takes sizes only from the stored layout.
    if (packed.placement.size == draft.size || editMode != null) return copy(tiles = shown)
    val stored = pack.tiles.associate { it.placement.id to it.placement }
    // The others keep the size they are drawn at: the brief may already have fitted one to its content.
    val sized = pack.tiles.map { it.placement.copy(size = if (it.placement.id == id) draft.size else it.renderSize) }
    val repacked = FirstFitDeskPacker.pack(DeskPackInput(sized, density))
    return copy(
        tiles = shown,
        pack = repacked.copy(tiles = repacked.tiles.map { it.copy(placement = stored.getValue(it.placement.id)) }),
    )
}

/**
 * The end of the desk while a widget is being made (DESIGN_SPEC §3, §9): the graphite status, then, in the same place,
 * the draft. The first draft after a build is revealed out of the build picture, once, if the user is there to see it.
 */
@Composable
internal fun DeskAiStage(
    studio: DeskAiStudioUi,
    rowUnit: Dp,
    env: DeskTileEnv,
    onAction: (DeskAiAction) -> Unit,
    onPickDate: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tall = rowUnit * 2 + DeskGutter
    val buildHeight = (tall - PictureInset * 2).value
    val buildMillis = remember { mutableFloatStateOf(0f) }
    val phase = studio.phase
    val draft = phase.shownDraft?.takeIf { studio.editingTileId == null }

    val still = LocalReducedMotion.current
    val shown = isTileShown()
    var building by remember { mutableStateOf(phase is DeskAiPhase.Building) }
    var reveal by remember { mutableStateOf<DeskAiReveal?>(null) }
    // Decided while composing: the draft's first frame must already be the build picture.
    if (building && draft != null) {
        building = false
        if (shown && !still) reveal = DeskAiReveal(buildMillis.floatValue)
    } else if (phase is DeskAiPhase.Building && !building) {
        building = true
        reveal = null
    }
    val haptic = LocalHapticFeedback.current
    LaunchedEffect(reveal) {
        val running = reveal ?: return@LaunchedEffect
        running.run()
        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
        reveal = null
    }

    Box(modifier.fillMaxWidth()) {
        if (draft == null) {
            DeskAiStatusTile(phase, tall, buildMillis, onAction, onPickDate)
        } else {
            DraftTile(draft, studio.open, tall, env, reveal, buildHeight, onPickDate, onOpen, { onAction(DeskAiAction.OpenLists) })
        }
    }
}

@Composable
private fun DraftTile(
    draft: DeskAiDraftUi,
    open: Boolean,
    height: Dp,
    env: DeskTileEnv,
    reveal: DeskAiReveal?,
    buildHeight: Float,
    onPickDate: () -> Unit,
    onOpen: () -> Unit,
    onOpenLists: () -> Unit,
) {
    val still = LocalReducedMotion.current
    val wide = animateFloatAsState(if (draft.size == DeskTileSize.Large) 1f else 0f, if (still) snap() else AppMotion.spatialDefaultTween(), label = "width")
    // The sheet is there from the first step of growing to the last one of shrinking.
    val large by remember { derivedStateOf { wide.value > 0f } }
    val fade = remember { Animatable(if (still) 0f else 1f) }
    LaunchedEffect(Unit) { if (fade.value < 1f) fade.animateTo(1f, tween(AppMotion.ReducedMotionMillis)) }
    val ready = stringResource(Res.string.desk_ai_draft_ready)
    val spoken = (draft.tile.content as? DeskAiContent.Ready)?.let { content ->
        draft.tile.recipe?.let { listOf(ready, it.title, deskAiPhrase(it, content).first()).joinToString(", ") }
    } ?: ready
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val square = (maxWidth - DeskGutter) / 2
        Box(
            Modifier
                .graphicsLayer { alpha = fade.value }
                .layout { measurable, constraints ->
                    val from = square.roundToPx()
                    val width = from + ((constraints.maxWidth - from) * wide.value).toInt()
                    val p = measurable.measure(Constraints.fixed(width, height.roundToPx()))
                    layout(p.width, p.height) { p.place(0, 0) }
                }
                .testTag(DESK_AI_DRAFT_TAG),
        ) {
            DeskAiTile(
                draft.tile,
                if (large) DeskTileSize.Large else DeskTileSize.Square,
                env,
                Modifier.fillMaxSize().clearAndSetSemantics {
                    contentDescription = spoken
                    liveRegion = LiveRegionMode.Polite
                },
                squareWidth = square,
                newList = draft.newListName != null,
                reveal = reveal,
                buildHeight = buildHeight,
            )
            DeskAiDraftCover(draft, open, onOpen, onPickDate, onOpenLists)
        }
    }
}

/**
 * Over a draft, at the end of the desk or in the grid. It is a preview: nothing on it changes the lists before Keep.
 * One left behind brings its bar back; one that misses its day or its list asks for it.
 */
@Composable
internal fun BoxScope.DeskAiDraftCover(draft: DeskAiDraftUi, open: Boolean, onOpen: () -> Unit, onPickDate: () -> Unit, onOpenLists: () -> Unit) {
    val content = draft.tile.content
    val (label, onClick) = when {
        !open -> Res.string.desk_ai_finish to onOpen
        content is DeskAiContent.TargetGone -> Res.string.desk_ai_pick_date to onPickDate
        content is DeskAiContent.SourceGone -> Res.string.desk_tile_choose_list to onOpenLists
        else -> return InertCover()
    }
    Box(
        Modifier
            .matchParentSize()
            .clip(AppDeskShapes.Tile)
            .clickable(onClickLabel = stringResource(label), role = Role.Button, onClick = onClick),
    )
}

// ─── The gallery card ───────────────────────────────────────────────────────

/**
 * "Your own widget" above the ready-made ones. While a widget is being made it leads back to it instead.
 */
@Composable
internal fun DeskAiGalleryCard(finishing: Boolean, env: DeskTileEnv, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val title = stringResource(if (finishing) Res.string.desk_ai_finish else Res.string.desk_ai_place_title)
    val line = stringResource(if (finishing) Res.string.desk_ai_finish_line else Res.string.desk_ai_place_line)
    val today = env.rememberToday()
    Row(
        modifier
            .fillMaxWidth()
            .clip(AppDeskShapes.Tile)
            .background(AppSurface.card())
            .border(1.dp, scheme.outlineVariant, AppDeskShapes.Tile)
            .clickable(role = Role.Button, onClick = onClick)
            .testTag("desk_ai_gallery_card")
            .padding(start = AppDimens.SpacingLg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(vertical = AppDimens.SpacingLg)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
            Text(line, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
        }
        // Two finished widgets, half behind each other.
        Box(Modifier.padding(start = AppDimens.SpacingMd, end = AppDimens.SpacingLg).clearAndSetSemantics {}) {
            DeskAiStillTile(DeskAiExample.Books.sample(today), env, CARD_SCALE, Modifier.padding(start = 40.dp, top = 6.dp).graphicsLayer { rotationZ = 7f })
            DeskAiStillTile(DeskAiExample.Workouts.sample(today), env, CARD_SCALE, Modifier.padding(top = 6.dp, bottom = 6.dp).graphicsLayer { rotationZ = -6f })
        }
        Spacer(Modifier.height(96.dp))
    }
}

private const val CARD_SCALE = 0.4f

// ─── The day ────────────────────────────────────────────────────────────────

/** The system calendar for a countdown: today or later, as the contract asks. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DeskAiDatePicker(today: Long, selected: Long?, onPick: (Long) -> Unit, onDismiss: () -> Unit) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = selected?.takeIf { it >= today }?.let { it * MILLIS_PER_DAY },
        initialDisplayedMonthMillis = (selected?.takeIf { it >= today } ?: today) * MILLIS_PER_DAY,
        selectableDates = remember(today) {
            object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis >= today * MILLIS_PER_DAY
            }
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            AppButtonText(
                stringResource(Res.string.ok),
                { state.selectedDateMillis?.let { onPick(it / MILLIS_PER_DAY) } },
                enabled = state.selectedDateMillis != null,
            )
        },
        dismissButton = { AppButtonText(stringResource(Res.string.cancel), onDismiss) },
    ) {
        DatePicker(state)
    }
}

private const val MILLIS_PER_DAY = 86_400_000L
