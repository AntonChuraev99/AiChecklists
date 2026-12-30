package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import aichecklists.core.designsystem.generated.resources.*
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.animateBounds
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.LookaheadScope
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.core.common.api.currentTimeMillis
import com.antonchuraev.homesearchchecklist.desingsystem.adaptive.AppWindowSizeClass
import com.antonchuraev.homesearchchecklist.desingsystem.adaptive.rememberAppWindowSizeClass
import com.antonchuraev.homesearchchecklist.desingsystem.chrome.BottomChrome
import com.antonchuraev.homesearchchecklist.desingsystem.chrome.BottomChromeOverrideEffect
import com.antonchuraev.homesearchchecklist.desingsystem.components.EmptyState
import com.antonchuraev.homesearchchecklist.desingsystem.containers.AdaptiveSheetOrDialog
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppMotion
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTilePalette
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskCellRect
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskDensity
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskEditEntry
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskHeroDay
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskIntent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskItemSheetTarget
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskOpSource
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPackedTile
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPlacement
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskScreenState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileBinding
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileSize
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DESK_SKELETON_DELAY_MILLIS
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomeHeaderHost
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.PageBackHandler
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiAction
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiEntry
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiNoticeKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiPhase
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.resizeSizes
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai.DeskAiBar
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai.DeskAiDatePicker
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai.DeskAiDescribeContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai.DeskAiDraftCover
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai.DeskAiGalleryCard
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai.DeskAiListsContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai.DeskAiPlace
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai.DeskAiRow
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai.DeskAiStage
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai.colors
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai.describing
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai.dimsDesk
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai.message
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai.onStage
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai.rememberDeskAiWords
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai.showsAiEntry
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai.showsAiEntryOnDesk
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai.shownDraft
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai.showsBar
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai.withDraft
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.WhilePageShown
import com.antonchuraev.homesearchchecklist.feature.home.presentation.hints.HomeHintGap
import com.antonchuraev.homesearchchecklist.feature.home.presentation.hints.HomeHintSlot
import com.antonchuraev.homesearchchecklist.feature.home.presentation.hints.heightPx
import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.CaptureQuestionGap
import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.CaptureQuestionPlace
import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.CaptureQuestionSlot
import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.CaptureQuestionSurface
import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.rememberSettledQuestion
import kotlinx.coroutines.delay
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs

/**
 * UI-local state of the desk — never in `DeskScreenState` (FEATURE_SPEC §4 header): which tile's menu
 * is open, the gallery and its selection, the tile in the export sheet, and the tile being dragged.
 */
@Immutable
data class DeskLocalUi(
    val menuTileId: Long? = null,
    val galleryOpen: Boolean = false,
    /** The widget opened in the gallery (its sizes and "Add"); null = the plain grid of samples. */
    val galleryKind: DeskTileKind? = null,
    val gallerySize: DeskTileSize = DeskTileKind.Today.defaultSize,
    val exportTileId: Long? = null,
    val draggingTileId: Long? = null,
    /** The Change panel of an AI widget's draft is open in its bar. */
    val aiChanging: Boolean = false,
    /** The calendar for a countdown without a day. */
    val aiDatePicker: Boolean = false,
)

/**
 * The holder of [DeskLocalUi]. A new Activity (rotation, theme, font size) brings back the open Change panel, because
 * words are being typed there; the rest starts closed.
 */
@Composable
internal fun rememberDeskLocalUi(): MutableState<DeskLocalUi> =
    rememberSaveable(stateSaver = Saver<DeskLocalUi, Boolean>(save = { it.aiChanging }, restore = { DeskLocalUi(aiChanging = it) })) { mutableStateOf(DeskLocalUi()) }

/**
 * The Home desk (DESIGN_SPEC §5.1–5.4): stateless over [state]; holds only UI-local state.
 *
 * @param actions item-level callbacks whose intents need ids the contract lacks (see [DeskItemActions]).
 * @param presets the gallery's preset cards (not in the contract yet).
 * @param exportManualVisible the `export-manual` sheet, driven by `DeskSideEffect.ShowExportManual`.
 * @param itemSheet the shared `ItemDetailsSheet` over [DeskScreenState.Content.itemSheet]; its item
 *   actions are hosted by step 4's shared holder, so the Route supplies the composable.
 * @param local the UI-local state, held by the caller: the shared Home header opens the gallery too.
 * @param header see [DeskContent].
 */
@Composable
fun DeskScreen(
    state: DeskScreenState,
    onIntent: (DeskIntent) -> Unit,
    actions: DeskItemActions,
    modifier: Modifier = Modifier,
    presets: List<DeskPresetUi> = emptyList(),
    exportManualVisible: Boolean = false,
    onExportManualDismiss: () -> Unit = {},
    itemSheet: @Composable (DeskItemSheetTarget) -> Unit = {},
    local: MutableState<DeskLocalUi> = rememberDeskLocalUi(),
    scroll: ScrollState = rememberScrollState(),
    header: HomeHeaderHost? = null,
    question: CaptureQuestionSlot? = null,
    /** Analytics `source` of the credits chip on the line under the header; null draws no chip. */
    creditsSource: String? = null,
) {
    var local by local
    // Back on a draft folds its Change panel, then puts the bar away; the draft stays on the desk.
    val draftBar = (state as? DeskScreenState.Content)?.let { it.editMode == null && it.aiStudio?.showsBar == true } == true
    PageBackHandler(enabled = draftBar) {
        if (local.aiChanging) local = local.copy(aiChanging = false) else onIntent(DeskIntent.Ai(DeskAiAction.Close))
    }
    // Back closes the open tile menu first; the Route's handler (edit mode) sits below this one.
    PageBackHandler(enabled = local.menuTileId != null) { local = local.copy(menuTileId = null) }
    // Minute ticker for the countdowns ("In 25 min"); the ViewModel's own tick recomputes the data.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val nowMillis by produceState(currentTimeMillis(), lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                // Hidden across a minute boundary: catch up at once, else keep the value the screen already has.
                if (currentTimeMillis() / MILLIS_PER_MINUTE != value / MILLIS_PER_MINUTE) value = currentTimeMillis()
                delay(MILLIS_PER_MINUTE - currentTimeMillis() % MILLIS_PER_MINUTE)
            }
        }
    }
    val fontScale = LocalDensity.current.fontScale
    val densityPx = LocalDensity.current.density
    var widthDp by remember { mutableStateOf(0) }
    val intents by rememberUpdatedState(onIntent)
    LaunchedEffect(widthDp, fontScale) {
        if (widthDp > 0) intents(DeskIntent.EnvironmentChanged(widthDp, fontScale))
    }
    DeskContent(
        state = state,
        onIntent = onIntent,
        actions = actions,
        nowMillis = nowMillis,
        local = local,
        onLocalChange = { local = it },
        modifier = modifier.onSizeChanged { widthDp = (it.width / densityPx).toInt() },
        presets = presets,
        exportManualVisible = exportManualVisible,
        onExportManualDismiss = onExportManualDismiss,
        itemSheet = itemSheet,
        wallClock = ::currentTimeMillis,
        scroll = scroll,
        header = header,
        creditsSource = creditsSource,
        question = question,
    )
}

/**
 * Fully stateless desk — previews and screenshot tests drive [local] directly.
 *
 * It paints no ground and no header: the Home tab draws both ([HomeHeader] lies over the room left at
 * the top of [scroll] and moves with it).
 *
 * @param nowMillis the fallback clock (Loading / Error, previews): a Content state's own
 *   [DeskScreenState.Content.nowMillis] wins when set.
 * @param highlightItemId preview override of [DeskScreenState.Content.highlightItemId].
 * @param wallClock the running clock of the last hour's countdown; null = it stands at [nowMillis].
 * @param header brings the hint to draw above the bottom plate; null = never one.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun DeskContent(
    state: DeskScreenState,
    onIntent: (DeskIntent) -> Unit,
    actions: DeskItemActions,
    nowMillis: Long,
    local: DeskLocalUi,
    onLocalChange: (DeskLocalUi) -> Unit,
    modifier: Modifier = Modifier,
    presets: List<DeskPresetUi> = emptyList(),
    exportManualVisible: Boolean = false,
    onExportManualDismiss: () -> Unit = {},
    itemSheet: @Composable (DeskItemSheetTarget) -> Unit = {},
    windowSizeClass: AppWindowSizeClass = rememberAppWindowSizeClass(),
    timeZone: TimeZone = TimeZone.currentSystemDefault(),
    skeletonDelayMillis: Long = DESK_SKELETON_DELAY_MILLIS,
    highlightItemId: String? = null,
    wallClock: (() -> Long)? = null,
    scroll: ScrollState = rememberScrollState(),
    header: HomeHeaderHost? = null,
    question: CaptureQuestionSlot? = null,
    creditsSource: String? = null,
) {
    val fontScale = LocalDensity.current.fontScale
    val density = DeskDensity.of(fontScale)
    val rowUnit = deskRowUnit(density)
    // A kept AI widget that is being changed is drawn as its draft, in its own place.
    val state = remember(state, density) { (state as? DeskScreenState.Content)?.withDraft(density) ?: state }
    val compact = windowSizeClass == AppWindowSizeClass.Compact
    val content = state as? DeskScreenState.Content
    val editMode = content?.editMode
    val editing = editMode != null
    // The tiles were derived at the state's clock; countdowns read the same one (contract). It is a State
    // and the env outlives its ticks, so a new minute reaches only what reads it.
    val clock = rememberUpdatedState(content?.nowMillis?.takeIf { it > 0L } ?: nowMillis)
    val latestOnIntent by rememberUpdatedState(onIntent)
    val highlighted = content?.highlightItemId ?: highlightItemId
    val env = remember(timeZone, density, actions, skeletonDelayMillis, highlighted, wallClock) {
        DeskTileEnv(clock, timeZone, density, { latestOnIntent(it) }, actions, skeletonDelayMillis, highlighted, wallClock)
    }
    val openGallery = { onLocalChange(local.copy(galleryOpen = true, galleryKind = null, menuTileId = null)) }

    // Tile bounds in the root box's coordinates, for the anchored menu and drag targets.
    var rootCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val tileBounds = remember { mutableStateMapOf<Long, Rect>() }
    // The same, NOT clipped to the scroll viewport: where a tile below the fold really is (reveal).
    val tileExtents = remember { mutableStateMapOf<Long, Rect>() }
    // The scroll viewport in the root box's coordinates (below the status bar and, in Edit Home, the pinned top bar).
    var viewportRect by remember { mutableStateOf<Rect?>(null) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    // The place at the end of the desk where an AI widget is being made, not clipped either.
    var stageExtent by remember { mutableStateOf<Rect?>(null) }
    var rootHeightPx by remember { mutableIntStateOf(0) }
    // Asks for the scroll to the widget being made when nothing in the state changed (the gallery's card).
    var stageCalls by remember { mutableIntStateOf(0) }
    var snackbarHeightPx by remember { mutableStateOf(0) }
    val hintReservePx = remember { mutableIntStateOf(0) }
    val questionReservePx = remember { mutableIntStateOf(0) }
    val settledQuestion = rememberSettledQuestion(question?.question)
    val studio = content?.aiStudio
    val anySnackbar = content?.snackbar != null || studio?.notice != null
    val slotGap = if (!anySnackbar && content?.pinOffer == true) HomeHintGap else 8.dp
    // Measured WITH its navigation-bar spacer: while the inline bar shows, it already holds the bottom
    // inset, so nothing below adds `navigationBars` again (Medium/Expanded edit mode).
    var inlineBarHeightPx by remember { mutableStateOf(0) }
    val localDensity = LocalDensity.current

    // Edit bar: the shell's bottom slot on Compact; inline at the column bottom on Medium/Expanded.
    val selectedId = editMode?.selectedTileId
    val editBar: (@Composable () -> Unit)? = if (content != null && editing) {
        {
            DeskEditBar(
                tileSelected = selectedId != null,
                removeLabel = stringResource(Res.string.desk_edit_remove),
                voiceEditAvailable = content.voiceEditAvailable,
                onRemove = { selectedId?.let { onIntent(DeskIntent.RemoveTile(it, DeskOpSource.EditBar)) } },
                onVoice = { actions.onVoiceEdit(selectedId) },
                onAddWidget = openGallery,
            )
        }
    } else {
        null
    }
    // Two ways in to an own widget: a row in the shell's plate (Compact only, elsewhere there is no plate)
    // and a place after the tiles.
    val aiEntry = content?.showsAiEntryOnDesk() == true
    val aiFrom by rememberUpdatedState(if (content?.isEmpty == true) DeskAiEntry.EmptyDesk else DeskAiEntry.Desk)
    val openAi = remember { { latestOnIntent(DeskIntent.Ai(DeskAiAction.Open(aiFrom))) } }
    val openAiFromRow = remember { { latestOnIntent(DeskIntent.Ai(DeskAiAction.Open(DeskAiEntry.AskRow))) } }
    val onAi = remember { { action: DeskAiAction -> latestOnIntent(DeskIntent.Ai(action)) } }
    // One instance for good: the shell compares it by identity.
    val aiRow = remember<@Composable () -> Unit> { { DeskAiRow(onClick = openAiFromRow) } }
    // The bar of a draft, in the same slot and for the same reason one instance.
    val aiStage = !editing && studio?.onStage == true
    val aiBarShown = !editing && studio?.showsBar == true
    val latestStudio by rememberUpdatedState(studio)
    val latestLocal by rememberUpdatedState(local)
    val latestLocalChange by rememberUpdatedState(onLocalChange)
    val pickAiDate = remember { { latestLocalChange(latestLocal.copy(aiDatePicker = true)) } }
    // Held here: a rotation moves the bar between the shell's slot and the page, and its own memory would not follow.
    val aiWords = rememberDeskAiWords()
    val aiBar = remember<@Composable () -> Unit>(aiWords) {
        {
            latestStudio?.let { shown ->
                DeskAiBar(
                    studio = shown,
                    changing = latestLocal.aiChanging,
                    onChanging = { latestLocalChange(latestLocal.copy(aiChanging = it)) },
                    onAction = onAi,
                    onPickDate = pickAiDate,
                    words = aiWords,
                )
            }
        }
    }
    // The next draft starts from its question again. A desk still loading has not said yet that there is no bar.
    val loaded = content != null
    LaunchedEffect(aiBarShown, loaded) {
        if (aiBarShown || !loaded) return@LaunchedEffect
        aiWords.clear()
        if (latestLocal.aiChanging) latestLocalChange(latestLocal.copy(aiChanging = false))
    }
    WhilePageShown {
        BottomChromeOverrideEffect(
            when {
                // The bar is drawn in the page there, and takes the plate's place all the same.
                !compact -> if (editBar != null || aiBarShown) BottomChrome.Hidden else null
                editBar != null -> BottomChrome.Replace(editBar)
                aiBarShown -> BottomChrome.Replace(aiBar)
                aiEntry -> BottomChrome.Extend(aiRow)
                else -> null
            },
        )
    }
    val inlineBar = !compact && (editBar != null || aiBarShown)

    Box(
        modifier
            .fillMaxSize()
            .onSizeChanged { rootHeightPx = it.height }
            .onGloballyPositioned { rootCoords = it },
    ) {
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.material3.LocalContentColor provides MaterialTheme.colorScheme.onSurface,
        ) {
        // A tile just added lands at the end of the desk — below the fold and under its own "Added ·
        // Undo" snackbar. Scroll the contract's revealTileId into the visible band above it, once per op.
        val reducedMotion = LocalReducedMotion.current
        val navInsets = WindowInsets.navigationBars
        val revealTileId = content?.revealTileId
        LaunchedEffect(revealTileId, content?.snackbar?.opId) {
            val target = revealTileId ?: return@LaunchedEffect
            val bounds = withTimeoutOrNull(REVEAL_WAIT_MILLIS) {
                // The new tile's bounds and the snackbar's height land one layout pass after it composes.
                snapshotFlow { tileExtents[target] }.filterNotNull().first().also { withFrameNanos {} }
                tileExtents[target]
            } ?: return@LaunchedEffect
            val rootHeight = rootCoords?.size?.height ?: return@LaunchedEffect
            // The scroll viewport, not the screen: in Edit Home its top is below the pinned top bar.
            val viewport = viewportRect ?: return@LaunchedEffect
            // What covers the viewport's bottom: the inline edit bar (nav inset included) or the nav bar.
            val bottomChrome = if (inlineBar) inlineBarHeightPx else navInsets.getBottom(localDensity)
            val margin = with(localDensity) { 8.dp.toPx() }
            val snack = if (anySnackbar) snackbarHeightPx + margin else 0f
            val bottom = minOf(viewport.bottom, rootHeight - bottomChrome - snack) - margin
            val delta = deskRevealScrollDelta(bounds.top, bounds.bottom, viewport.top + margin, bottom)
            if (delta != 0f) {
                if (reducedMotion) scroll.scrollBy(delta) else scroll.animateScrollBy(delta)
            }
        }
        // The widget being made comes into view when it changes what it is, and again when its bar or the
        // keyboard takes room from the page. Left behind on purpose (not open), it stays where it is.
        val changedTile = studio?.editingTileId?.takeIf { studio.phase.shownDraft != null }
        val stageKey = studio?.takeIf { !editing && it.open && (it.onStage || changedTile != null) }?.phase?.let { it::class }
        LaunchedEffect(stageKey, changedTile, stageCalls, rootHeightPx, inlineBarHeightPx) {
            if (stageKey == null) return@LaunchedEffect
            val bounds = withTimeoutOrNull(REVEAL_WAIT_MILLIS) {
                snapshotFlow { if (changedTile != null) tileExtents[changedTile] else stageExtent }.filterNotNull().first()
                withFrameNanos {}
                if (changedTile != null) tileExtents[changedTile] else stageExtent
            } ?: return@LaunchedEffect
            val viewport = viewportRect ?: return@LaunchedEffect
            val margin = with(localDensity) { 8.dp.toPx() }
            val covered = if (inlineBar) inlineBarHeightPx else navInsets.getBottom(localDensity)
            val delta = deskRevealScrollDelta(bounds.top, bounds.bottom, viewport.top + margin, minOf(viewport.bottom, (rootHeightPx - covered).toFloat()) - margin)
            if (delta != 0f) {
                if (reducedMotion) scroll.scrollBy(delta) else scroll.animateScrollBy(delta)
            }
        }
        val bottomExtra = with(localDensity) {
            (if (anySnackbar || content?.pinOffer == true) snackbarHeightPx.toDp() + slotGap else 0.dp) +
                (if (inlineBar) inlineBarHeightPx.toDp() else 0.dp)
        }
        Column(
            Modifier
                .align(Alignment.TopCenter)
                .widthIn(max = DeskMaxContentWidth + DeskPagePadding * 2)
                .fillMaxSize()
                // Inset OUTSIDE the scroll, as the v2 Inbox does (AppScaffold insets its content slot
                // by statusBars and the list scrolls inside it): the viewport starts under the status
                // bar and clips there, so scrolled tiles never draw over the clock. Inside the scroll
                // the inset was just a top margin that scrolled away with the content (device check).
                .statusBarsPadding(),
        ) {
        // Edit Home's top bar — "Edit Home" + Done, the screen's one primary — is pinned above the
        // scroll (§5.2 top bar). Scrolling with the tiles, a reveal after Add could leave Done under
        // the status bar where a tap hits the system bar (device check, step 4).
        if (editing) DeskEditTopBar(onDone = { onIntent(DeskIntent.ExitEdit) })
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .onGloballyPositioned { coords ->
                    val root = rootCoords
                    if (root != null && root.isAttached && coords.isAttached) viewportRect = root.localBoundingBoxOf(coords)
                }
                .verticalScroll(scroll),
        ) {
            if (!editing) {
                // The header is drawn over this room; its line stands in the page, where the list has tabs.
                Spacer(Modifier.height(HomeHeaderHeight))
                DeskListLine(
                    onOpenList = header?.openList,
                    onEditHome = if (content != null) ({ onIntent(DeskIntent.EnterEdit(DeskEditEntry.Overflow)) }) else null,
                    onAddWidget = openGallery,
                    onHomeSettings = { onIntent(DeskIntent.OpenHomeSettings) },
                    creditsSource = creditsSource,
                )
            }
            when (state) {
                is DeskScreenState.Loading -> {
                    if (state.showSkeleton) {
                        DeskGrid(
                            tiles = LoadingSkeletonPack,
                            rowUnit = rowUnit,
                            modifier = Modifier.padding(horizontal = DeskPagePadding),
                        ) { packed ->
                            DeskSkeletonTile(packed.placement.kind, packed.renderSize, 0L, Modifier.fillMaxSize(), sky = deskSkyStep(deskHourOf(nowMillis, timeZone)))
                        }
                    }
                }
                is DeskScreenState.Error -> {
                    EmptyState(
                        icon = Icons.Outlined.CloudOff,
                        title = stringResource(Res.string.desk_error_title),
                        description = stringResource(Res.string.desk_error_body),
                        actionLabel = stringResource(Res.string.desk_tile_retry),
                        onAction = if (state.retrying) null else ({ onIntent(DeskIntent.Retry) }),
                        modifier = Modifier.heightIn(min = 420.dp),
                    )
                }
                is DeskScreenState.Content -> {
                    if (state.isEmpty && !editing && !aiStage) {
                        EmptyState(
                            icon = Icons.Outlined.GridView,
                            title = stringResource(Res.string.desk_empty_title),
                            description = stringResource(Res.string.desk_empty_body),
                            actionLabel = stringResource(Res.string.desk_overflow_add),
                            onAction = openGallery,
                            modifier = Modifier.heightIn(min = 420.dp),
                        )
                    } else {
                        DeskBody(
                            state = state,
                            env = env,
                            rowUnit = rowUnit,
                            density = density,
                            local = local,
                            onLocalChange = onLocalChange,
                            dragOffset = dragOffset,
                            onDragOffset = { dragOffset = it },
                            tileBounds = tileBounds,
                            tileExtents = tileExtents,
                            rootCoords = { rootCoords },
                        )
                    }
                    if (aiStage && studio != null) {
                        DeskAiStage(
                            studio = studio,
                            rowUnit = rowUnit,
                            env = env,
                            onAction = onAi,
                            onPickDate = pickAiDate,
                            onOpen = openAi,
                            modifier = Modifier
                                .padding(horizontal = DeskPagePadding)
                                .padding(top = DeskGutter)
                                .onGloballyPositioned { coords ->
                                    val root = rootCoords
                                    if (root != null && root.isAttached && coords.isAttached) {
                                        stageExtent = root.localBoundingBoxOf(coords, clipBounds = false)
                                    }
                                },
                        )
                    }
                    if (aiEntry) {
                        DeskAiPlace(
                            rowUnit = rowUnit,
                            onClick = openAi,
                            modifier = Modifier.padding(horizontal = DeskPagePadding).padding(top = DeskGutter),
                        )
                    }
                }
            }
            Spacer(Modifier.height(DeskPagePadding + bottomExtra))
            // The hint, or the question, waits under a snackbar: the page keeps the room of the taller of the two.
            val takenPx = with(localDensity) { bottomExtra.roundToPx() }
            Spacer(Modifier.heightPx { maxOf(hintReservePx.intValue, questionReservePx.intValue) - takenPx })
            if (!inlineBar) Spacer(Modifier.navigationBarsPadding())
        }
        }

        if (content != null) {
            // Reserved bottom space: the snackbar, else the one-time pin offer, else a hint.
            val slotModifier = Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = DeskMaxContentWidth + DeskPagePadding * 2)
                .fillMaxWidth()
                .padding(horizontal = DeskPagePadding)
                .padding(bottom = slotGap + with(localDensity) { if (inlineBar) inlineBarHeightPx.toDp() else 0.dp })
                .then(if (inlineBar) Modifier else Modifier.navigationBarsPadding())
                .onSizeChanged { snackbarHeightPx = it.height }
            val snackbar = content.snackbar
            val notice = content.aiStudio?.notice
            WhilePageShown {
                if (header != null) {
                    HomeHintSlot(
                        header = header,
                        view = HomeView.Desk,
                        reservePx = hintReservePx,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .widthIn(max = DeskMaxContentWidth + DeskPagePadding * 2)
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = DeskPagePadding)
                            .padding(bottom = HomeHintGap),
                    )
                }
                if (question != null) {
                    val message = anySnackbar || header?.messageShown == true
                    val taken = message || editing || studio?.showsBar == true
                    CaptureQuestionPlace(
                        question = settledQuestion?.takeUnless { taken },
                        morning = question.morning?.takeUnless { taken },
                        slot = question,
                        surface = CaptureQuestionSurface.Desk,
                        reservePx = questionReservePx,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(horizontal = AppDimens.SpacingMd)
                            .padding(bottom = CaptureQuestionGap),
                    )
                }
                // First of the two: it answers the last tap, and the desk's own line waits for it to go.
                if (notice != null) {
                    DeskSnackbarRow(
                        id = notice.id,
                        message = notice.kind.message(),
                        action = if (notice.kind == DeskAiNoticeKind.Dropped) stringResource(Res.string.desk_ai_restore) else null,
                        onAction = { onAi(DeskAiAction.RestoreDraft) },
                        onDismissed = { onAi(DeskAiAction.NoticeDismissed(it)) },
                        modifier = slotModifier,
                    )
                } else if (snackbar != null) {
                    DeskSnackbarHost(
                        snackbar = snackbar,
                        onUndo = { onIntent(DeskIntent.Undo(it)) },
                        onDismissed = { onIntent(DeskIntent.SnackbarDismissed(it)) },
                        modifier = slotModifier,
                    )
                } else if (content.pinOffer && !editing && question?.busy != true) {
                    DeskPinOffer(
                        onAccept = { onIntent(DeskIntent.PinOfferAccepted) },
                        onDismiss = { onIntent(DeskIntent.PinOfferDismissed) },
                        onShown = { onIntent(DeskIntent.PinOfferShown) },
                        modifier = slotModifier,
                    )
                }
            }
            if (inlineBar) {
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .widthIn(max = DeskMaxContentWidth)
                        .fillMaxWidth()
                        .onSizeChanged { inlineBarHeightPx = it.height },
                ) {
                    Column {
                        (editBar ?: aiBar)()
                        Spacer(Modifier.fillMaxWidth().background(AppSurface.bottomChrome()).navigationBarsPadding())
                    }
                }
            }

            // Anchored tile menu (in-window overlay).
            val menuId = local.menuTileId
            val menuTile = menuId?.let { id -> content.pack.tiles.firstOrNull { it.placement.id == id } }
            val anchor = menuId?.let { tileBounds[it] }
            if (menuTile != null && anchor != null) {
                val placement = menuTile.placement
                val isBrief = placement.briefSlot != null
                DeskTileMenuOverlay(
                    anchor = anchor,
                    model = DeskTileMenuModel(
                        sizes = placement.resizeSizes,
                        currentSize = placement.size,
                        isBrief = isBrief,
                        showExport = content.exportSupported,
                        showVoice = content.voiceEditAvailable,
                        showEditHome = !editing,
                        showChange = !editing && content.aiWidgetAvailable && placement.recipe != null,
                    ),
                    onDismiss = { onLocalChange(local.copy(menuTileId = null)) },
                    onExport = { onLocalChange(local.copy(menuTileId = null, exportTileId = placement.id)) },
                    onResize = { size ->
                        onLocalChange(local.copy(menuTileId = null))
                        if (size != placement.size) onIntent(DeskIntent.ResizeTile(placement.id, size, DeskOpSource.TileMenu))
                    },
                    onVoice = {
                        onLocalChange(local.copy(menuTileId = null))
                        actions.onVoiceEdit(placement.id)
                    },
                    onEditHome = {
                        onLocalChange(local.copy(menuTileId = null))
                        onIntent(DeskIntent.EnterEdit(DeskEditEntry.TileMenu, placement.id))
                    },
                    onRemove = {
                        onLocalChange(local.copy(menuTileId = null))
                        if (isBrief) {
                            onIntent(DeskIntent.SetBriefEnabled(false))
                        } else {
                            onIntent(DeskIntent.RemoveTile(placement.id, DeskOpSource.TileMenu))
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                    onChange = {
                        // The menu is the question already, so the panel comes up open.
                        onLocalChange(local.copy(menuTileId = null, aiChanging = true))
                        onAi(DeskAiAction.Open(DeskAiEntry.TileMenu, placement.id))
                    },
                )
            }

            WhilePageShown {
                if (studio?.describing == true) {
                    AdaptiveSheetOrDialog(onDismiss = { onAi(DeskAiAction.Close) }, scrollable = false) {
                        DeskAiDescribeContent(
                            studio = studio,
                            env = env,
                            onAction = onAi,
                            onReadyMade = {
                                onAi(DeskAiAction.Close)
                                openGallery()
                            },
                        )
                    }
                }
                studio?.listChoices?.let { choices ->
                    AdaptiveSheetOrDialog(onDismiss = { onAi(DeskAiAction.CloseLists) }, scrollable = false) {
                        DeskAiListsContent(choices, onPick = { onAi(DeskAiAction.PickList(it)) })
                    }
                }
                val dated = studio?.phase?.shownDraft
                if (local.aiDatePicker && (dated != null || studio?.phase is DeskAiPhase.NeedsDate)) {
                    DeskAiDatePicker(
                        today = env.rememberToday(),
                        selected = (dated?.tile?.content as? DeskAiContent.Ready)?.targetEpochDay,
                        onPick = {
                            onLocalChange(local.copy(aiDatePicker = false))
                            onAi(DeskAiAction.PickDate(it))
                        },
                        onDismiss = { onLocalChange(local.copy(aiDatePicker = false)) },
                    )
                }
                if (local.galleryOpen) {
                    AdaptiveSheetOrDialog(onDismiss = { onLocalChange(local.copy(galleryOpen = false)) }) {
                        DeskGalleryContent(
                            kinds = DeskTileKind.catalog,
                            selectedKind = local.galleryKind,
                            selectedSize = local.gallerySize,
                            presets = presets,
                            previewContent = { kind -> content.previewContentFor(kind) },
                            env = env,
                            visible = content.pack.tiles.map { it.placement },
                            onSelectKind = { kind ->
                                // A second tap folds the widget back into the grid.
                                onLocalChange(local.copy(galleryKind = kind.takeIf { it != local.galleryKind }, gallerySize = kind.defaultSize))
                            },
                            onSelectSize = { onLocalChange(local.copy(gallerySize = it)) },
                            onAdd = add@{
                                val kind = local.galleryKind ?: return@add
                                onLocalChange(local.copy(galleryOpen = false))
                                if (kind == DeskTileKind.Checklist || kind == DeskTileKind.Progress) {
                                    actions.onAddListTile(kind, local.gallerySize)
                                } else {
                                    onIntent(DeskIntent.AddTile(kind, local.gallerySize, DeskTileBinding.None, DeskOpSource.Gallery))
                                }
                            },
                            onPreset = {
                                onLocalChange(local.copy(galleryOpen = false))
                                onIntent(DeskIntent.AddPreset(it.id))
                            },
                            onSeeAllPresets = {},
                            ownWidget = if (!content.aiWidgetAvailable || editing) {
                                null
                            } else {
                                {
                                    DeskAiGalleryCard(
                                        finishing = !content.showsAiEntry(),
                                        env = env,
                                        onClick = {
                                            onLocalChange(local.copy(galleryOpen = false))
                                            onAi(DeskAiAction.Open(DeskAiEntry.Gallery))
                                            stageCalls++
                                        },
                                    )
                                }
                            },
                        )
                    }
                }

                val exportTile = local.exportTileId?.let { id -> content.pack.tiles.firstOrNull { it.placement.id == id } }
                if (exportTile != null && content.exportSupported) {
                    AdaptiveSheetOrDialog(onDismiss = { onLocalChange(local.copy(exportTileId = null)) }) {
                        DeskExportContent(
                            tileTitle = content.tiles[exportTile.placement.id].titleOr(exportTile.placement.kind.label()),
                            kind = exportTile.placement.kind,
                            content = content.tiles[exportTile.placement.id],
                            env = env,
                            onAdd = {
                                onLocalChange(local.copy(exportTileId = null))
                                onIntent(DeskIntent.RequestExport(exportTile.placement.id))
                            },
                        )
                    }
                }
                if (exportManualVisible) {
                    AdaptiveSheetOrDialog(onDismiss = onExportManualDismiss) {
                        DeskExportManualContent(onOk = onExportManualDismiss)
                    }
                }
                content.itemSheet?.let { itemSheet(it) }
            }
        }
        }
    }
}

/** The grid of a Content state, plus the edit-mode sections. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun DeskBody(
    state: DeskScreenState.Content,
    env: DeskTileEnv,
    rowUnit: androidx.compose.ui.unit.Dp,
    density: DeskDensity,
    local: DeskLocalUi,
    onLocalChange: (DeskLocalUi) -> Unit,
    dragOffset: Offset,
    onDragOffset: (Offset) -> Unit,
    tileBounds: MutableMap<Long, Rect>,
    tileExtents: MutableMap<Long, Rect>,
    rootCoords: () -> LayoutCoordinates?,
) {
    val onIntent = env.onIntent
    val editMode = state.editMode
    val editing = editMode != null
    // The tile gesture outlives recompositions (keyed on the tile id); it reads these, never captures.
    val latestLocal by rememberUpdatedState(local)
    val latestEditing by rememberUpdatedState(editing)
    val latestTiles by rememberUpdatedState(state.pack.tiles)
    val latestOnLocalChange by rememberUpdatedState(onLocalChange)
    val allTiles = state.pack.tiles
    // Edit Home collapses the brief into one locked row; the grid shows the user's tiles only.
    val briefTiles = allTiles.filter { it.placement.briefSlot != null }.sortedBy { it.placement.briefSlot }
    val gridTiles = if (editing) allTiles.filter { it.placement.briefSlot == null } else allTiles
    val rowOffset = if (editing) gridTiles.minOfOrNull { it.cells.row } ?: 0 else 0
    if (editing) {
        if (state.briefEnabled && briefTiles.isNotEmpty()) {
            DeskEditSectionLabel(stringResource(Res.string.desk_edit_section_brief))
            val names = briefTiles.map { state.tiles[it.placement.id].titleOr(it.placement.kind.label()) }.joinToString(" · ")
            DeskBriefLockedRow(names = names, onClick = { onIntent(DeskIntent.OpenHomeSettings) })
        }
        DeskEditSectionLabel(stringResource(Res.string.desk_edit_section_widgets))
    }
    val reducedMotion = LocalReducedMotion.current
    val dragging = local.draggingTileId
    val studio = state.aiStudio
    // Read while drawing: the desk steps back without recomposing.
    val stepBack = animateFloatAsState(
        if (!editing && studio?.dimsDesk == true) SteppedBackAlpha else 1f,
        if (reducedMotion) snap() else AppMotion.effectsDefaultTween(),
        label = "stepBack",
    )
    val gutterPx = with(LocalDensity.current) { DeskGutter.toPx() }
    val unitPx = with(LocalDensity.current) { rowUnit.toPx() }
    LookaheadScope {
        val lookahead = this
        DeskGrid(
            tiles = gridTiles,
            rowUnit = rowUnit,
            rowOffset = rowOffset,
            hints = if (dragging != null && density != DeskDensity.Huge) state.pack.holes else emptyList(),
            // The space a shrinking resize freed, held for 2 s (DESIGN_SPEC §5.5) — the contract times it.
            ghost = state.ghost?.cells,
            tags = state.tileTags,
            // A recipe this build cannot read has no sizes to step through.
            handleTileId = editMode?.selectedTileId?.takeIf { id -> gridTiles.any { it.placement.id == id && it.placement.resizeSizes.isNotEmpty() } },
            modifier = Modifier.padding(horizontal = DeskPagePadding).padding(top = if (editing) 0.dp else 4.dp),
            handle = { packed -> ResizeHandleTarget(packed, unitPx, gutterPx, onIntent) },
        ) { packed ->
            val placement = packed.placement
            val id = placement.id
            val selected = editMode?.selectedTileId == id || local.menuTileId == id
            // The tile an Add just created pulses once: a primary ring fading out over 2 s.
            val pulse = rememberRevealPulse(active = state.revealTileId == id)
            val isDragged = dragging == id
            // The selection / reveal ring traces the tile's own R4 corner.
            val shape = placement.kind.shape()
            val canMove = placement.briefSlot == null
            val toggleSelected = { onIntent(DeskIntent.SelectTile(if (editMode?.selectedTileId == id) null else id)) }
            val a11yActions = tileCustomActions(packed, state, onIntent, env.actions, onExport = {
                onLocalChange(local.copy(exportTileId = id))
            })
            Box(
                Modifier
                    .fillMaxSize()
                    .then(if (reducedMotion || isDragged) Modifier else Modifier.animateBounds(lookahead))
                    .onGloballyPositioned { coords ->
                        val root = rootCoords() ?: return@onGloballyPositioned
                        if (root.isAttached && coords.isAttached) {
                            tileBounds[id] = root.localBoundingBoxOf(coords)
                            tileExtents[id] = root.localBoundingBoxOf(coords, clipBounds = false)
                        }
                    }
                    .graphicsLayer {
                        val s = if (selected || isDragged) 1.02f else 1f
                        scaleX = s
                        scaleY = s
                        if (studio?.editingTileId != id) alpha = stepBack.value
                        if (isDragged) {
                            translationX = dragOffset.x
                            translationY = dragOffset.y
                        }
                    }
                    .then(
                        when {
                            selected || isDragged -> Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape)
                            pulse > 0f -> Modifier.border(2.dp, MaterialTheme.colorScheme.primary.copy(alpha = pulse), shape)
                            else -> Modifier
                        },
                    )
                    .testTag(deskTileTag(placement.kind, id))
                    .semantics(mergeDescendants = editing) {
                        customActions = a11yActions
                        if (editing) {
                            role = Role.Button
                            onClick {
                                toggleSelected()
                                true
                            }
                        }
                    }
                    .longPressSwallowsInnerClick()
                    .pointerInput(id, canMove) {
                        val slop = 8.dp.toPx()
                        var total = Offset.Zero
                        var moving = false
                        detectDragGesturesAfterLongPress(
                            onDragStart = {
                                total = Offset.Zero
                                moving = false
                                latestOnLocalChange(latestLocal.copy(menuTileId = id))
                            },
                            onDrag = { change, amount ->
                                change.consume()
                                total += amount
                                if (!moving && canMove && (abs(total.x) > slop || abs(total.y) > slop)) {
                                    moving = true
                                    latestOnLocalChange(latestLocal.copy(menuTileId = null, draggingTileId = id))
                                    if (!latestEditing) onIntent(DeskIntent.EnterEdit(DeskEditEntry.LongPressDrag))
                                }
                                if (moving) onDragOffset(total)
                            },
                            onDragEnd = {
                                if (moving) {
                                    val from = tileBounds[id]
                                    val center = from?.center?.plus(total)
                                    val target = center?.let { c ->
                                        latestTiles.firstOrNull { other ->
                                            other.placement.id != id && other.placement.briefSlot == null &&
                                                tileBounds[other.placement.id]?.contains(c) == true
                                        }
                                    }
                                    if (target != null) {
                                        onIntent(DeskIntent.MoveTile(id, target.placement.order, DeskOpSource.Drag))
                                    }
                                    latestOnLocalChange(latestLocal.copy(draggingTileId = null))
                                    onDragOffset(Offset.Zero)
                                }
                            },
                            onDragCancel = {
                                latestOnLocalChange(latestLocal.copy(draggingTileId = null))
                                onDragOffset(Offset.Zero)
                            },
                        )
                    },
            ) {
                androidx.compose.runtime.CompositionLocalProvider(LocalDeskTileEditing provides editing) {
                    DeskTile(packed, rememberSettled(state.tiles[id]), env, Modifier.fillMaxSize())
                }
                val draft = studio?.phase?.shownDraft?.takeIf { studio.editingTileId == id }
                if (draft != null && !editing) {
                    DeskAiDraftCover(
                        draft = draft,
                        open = studio?.open == true,
                        onOpen = { onIntent(DeskIntent.Ai(DeskAiAction.Open(DeskAiEntry.TileMenu, id))) },
                        onPickDate = { onLocalChange(local.copy(aiDatePicker = true)) },
                        onOpenLists = { onIntent(DeskIntent.Ai(DeskAiAction.OpenLists)) },
                    )
                }
                if (editing) {
                    // Over the tile, not around it: a disabled `clickable` still consumes the press, so every
                    // button and row the tile draws kept the tap from its container and the tile was never
                    // selected — no resize handle (emulator QA, 2026-12-21). The container carries the
                    // semantics; its long press and drag see the same press as this child's ancestor.
                    Box(Modifier.matchParentSize().clip(shape).clearAndSetSemantics {}.clickable(onClick = toggleSelected))
                    // Names the tile ("Grocery List widget options"): a column of identical "Widget
                    // options" buttons gave a screen-reader user no way to tell them apart.
                    val tileName = state.tiles[id].titleOr(placement.kind.label())
                    val optionsLabel = stringResource(Res.string.desk_menu_tile_a11y, tileName)
                    IconButton(
                        onClick = { onLocalChange(local.copy(menuTileId = id)) },
                        // The label sits ON the clickable node (not on the icon child), and the tag is per
                        // instance — two Checklist tiles must stay apart for a screen reader and a script.
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .testTag(deskTileOptionsTag(placement.kind, id))
                            .semantics { contentDescription = optionsLabel },
                    ) {
                        // Its own disc of the tile's recess colour: the ⋮ may lie over paper or a folder.
                        val ai = (state.tiles[id] as? DeskTileContent.Ready)?.data as? DeskTileData.Ai
                        val field = if (state.tiles[id] is DeskTileContent.SourceGone) {
                            AppTilePalette.Graphite
                        } else if (ai != null) {
                            ai.recipe?.accent?.colors ?: AppTilePalette.Graphite
                        } else {
                            placement.kind.colors(
                                (placement.binding as? DeskTileBinding.Checklist)?.checklistId ?: id,
                                deskSkyStep(env.rememberHour(), ((state.tiles[id] as? DeskTileContent.Ready)?.data as? DeskTileData.Today)?.heroDay ?: DeskHeroDay.Today),
                            )
                        }
                        Box(Modifier.size(32.dp).background(field.box, CircleShape), contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.MoreVert, null, tint = AppTilePalette.Ink, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }
    }
}

/**
 * A long press on a tile opens its menu and nothing else. The tile's header, rows and buttons are
 * `clickable` children: they see the release first (the Main pass runs child → parent), so a press held
 * past the long-press timeout and released in place fired their click too — the header opened the list
 * or the Projects tab under the menu (emulator QA, 2026-12-10). Watching in the Initial pass, before any
 * child, this consumes that release, and only that one: a press that moved past the touch slop is a
 * drag, whose release the tile's drag detector must still see to drop the tile.
 */
private fun Modifier.longPressSwallowsInnerClick(): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val slop = viewConfiguration.touchSlop
        val released = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
            while (true) {
                val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id }
                if (change == null || !change.pressed || (change.position - down.position).getDistance() > slop) break
            }
            true
        }
        if (released != null) return@awaitEachGesture
        // Held past the timeout: the menu is open. Swallow the in-place release.
        var moved = false
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if ((change.position - down.position).getDistance() > slop) moved = true
            if (!change.pressed) {
                if (!moved) change.consume()
                break
            }
        }
    }
}

/**
 * [content] as the same instance while it stays equal: the ViewModel's minute tick rebuilds every tile's
 * data, and a tile whose data did not change must skip.
 */
@Composable
private fun rememberSettled(content: DeskTileContent?): DeskTileContent? {
    val held = remember { arrayOf(content) }
    if (held[0] != content) held[0] = content
    return held[0]
}

/**
 * Alpha of the reveal ring: 1 → 0 over 2 s when [active] turns on, 0 otherwise. A fade, not motion —
 * it runs under reduced motion too (the ring is the only cue of which tile is new).
 */
@Composable
private fun rememberRevealPulse(active: Boolean): Float {
    val alpha = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(active) {
        if (active) {
            alpha.snapTo(1f)
            alpha.animateTo(0f, androidx.compose.animation.core.tween(durationMillis = REVEAL_PULSE_MILLIS))
        } else {
            alpha.snapTo(0f)
        }
    }
    return alpha.value
}

/** The 48dp target of the resize handle: tap steps to the next legal size, a drag snaps through them. */
@Composable
private fun ResizeHandleTarget(packed: DeskPackedTile, unitPx: Float, gutterPx: Float, onIntent: (DeskIntent) -> Unit) {
    val placement = packed.placement
    val label = stringResource(Res.string.desk_edit_resize_a11y, placement.kind.label())
    val sizes = placement.resizeSizes
    Box(
        Modifier
            .size(48.dp)
            .excludeFromSystemGestures()
            .testTag("${deskTileTag(placement.kind, placement.id)}_resize")
            .semantics {
                contentDescription = label
                role = Role.Button
            }
            .clickable {
                val next = sizes[(sizes.indexOf(placement.size) + 1) % sizes.size]
                if (next != placement.size) onIntent(DeskIntent.ResizeTile(placement.id, next, DeskOpSource.Handle))
            }
            .pointerInput(placement.id, placement.size) {
                var total = Offset.Zero
                detectDragGestures(
                    onDragStart = { total = Offset.Zero },
                    onDrag = { change, amount ->
                        change.consume()
                        total += amount
                    },
                    onDragEnd = {
                        // A column is ~76–89dp, a row unit 100–132dp: one row unit is the snap step both ways.
                        val colStep = unitPx
                        val cols = when {
                            placement.size.cols == 2 && total.x > colStep -> 4
                            placement.size.cols == 4 && total.x < -colStep -> 2
                            else -> placement.size.cols
                        }
                        val rows = when {
                            placement.size.rows == 1 && total.y > (unitPx + gutterPx) / 2 -> 2
                            placement.size.rows == 2 && total.y < -(unitPx + gutterPx) / 2 -> 1
                            else -> placement.size.rows
                        }
                        val target = sizes.minByOrNull { abs(it.cols - cols) * 2 + abs(it.rows - rows) } ?: placement.size
                        if (target != placement.size) onIntent(DeskIntent.ResizeTile(placement.id, target, DeskOpSource.Handle))
                    },
                )
            },
    )
}

/** WCAG 2.5.7 alternatives to dragging (DESIGN_SPEC §7). Voice is absent while it is unavailable. */
@Composable
private fun tileCustomActions(
    packed: DeskPackedTile,
    state: DeskScreenState.Content,
    onIntent: (DeskIntent) -> Unit,
    actions: DeskItemActions,
    onExport: () -> Unit,
): List<CustomAccessibilityAction> {
    val placement = packed.placement
    val isBrief = placement.briefSlot != null
    val resize = placement.resizeSizes.filter { it != placement.size }.map { size ->
        val label = stringResource(Res.string.desk_a11y_resize_to, size.label())
        CustomAccessibilityAction(label) { onIntent(DeskIntent.ResizeTile(placement.id, size, DeskOpSource.Accessibility)); true }
    }
    val moveUp = stringResource(Res.string.desk_a11y_move_up)
    val moveDown = stringResource(Res.string.desk_a11y_move_down)
    val moveEnd = stringResource(Res.string.desk_a11y_move_end)
    val remove = stringResource(Res.string.desk_menu_remove)
    val briefOff = stringResource(Res.string.desk_menu_brief_off)
    val export = stringResource(Res.string.desk_menu_export)
    val voice = stringResource(Res.string.desk_menu_voice)
    if (isBrief) {
        return resize + CustomAccessibilityAction(briefOff) { onIntent(DeskIntent.SetBriefEnabled(false)); true }
    }
    val userOrders = state.pack.tiles.filter { it.placement.briefSlot == null }.map { it.placement.order }
    val last = userOrders.maxOrNull() ?: placement.order
    val first = userOrders.minOrNull() ?: placement.order
    return buildList {
        if (placement.order > first) add(CustomAccessibilityAction(moveUp) { onIntent(DeskIntent.MoveTile(placement.id, placement.order - 1, DeskOpSource.Accessibility)); true })
        if (placement.order < last) {
            add(CustomAccessibilityAction(moveDown) { onIntent(DeskIntent.MoveTile(placement.id, placement.order + 1, DeskOpSource.Accessibility)); true })
            add(CustomAccessibilityAction(moveEnd) { onIntent(DeskIntent.MoveTile(placement.id, last, DeskOpSource.Accessibility)); true })
        }
        addAll(resize)
        add(CustomAccessibilityAction(remove) { onIntent(DeskIntent.RemoveTile(placement.id, DeskOpSource.Accessibility)); true })
        if (state.exportSupported) add(CustomAccessibilityAction(export) { onExport(); true })
        if (state.voiceEditAvailable) add(CustomAccessibilityAction(voice) { actions.onVoiceEdit(placement.id); true })
    }
}

/** A tile's display name for the brief row, the export sheet and snackbars. */
internal fun DeskTileContent?.titleOr(fallback: String): String {
    val data = (this as? DeskTileContent.Ready)?.data
    return when (data) {
        is DeskTileData.Checklist -> data.title
        is DeskTileData.Progress -> data.title
        is DeskTileData.Ai -> data.recipe?.title ?: fallback
        else -> fallback
    }
}

/** The gallery preview's data: the desk's own tile of that kind when there is one. */
private fun DeskScreenState.Content.previewContentFor(kind: DeskTileKind): DeskTileContent? {
    val id = pack.tiles.firstOrNull { it.placement.kind == kind }?.placement?.id ?: return null
    return tiles[id]
}

/** What the screen shows while the layout itself is still loading (> 150 ms). */
private val LoadingSkeletonPack: List<DeskPackedTile> = listOf(
    DeskPackedTile(DeskPlacement(-1, DeskTileKind.Today, DeskTileSize.Large, 0), DeskTileSize.Large, DeskCellRect(0, 0, 4, 2)),
    DeskPackedTile(DeskPlacement(-2, DeskTileKind.NextReminder, DeskTileSize.Square, 1), DeskTileSize.Square, DeskCellRect(0, 2, 2, 2)),
    DeskPackedTile(DeskPlacement(-3, DeskTileKind.Progress, DeskTileSize.Square, 2), DeskTileSize.Square, DeskCellRect(2, 2, 2, 2)),
)

private const val MILLIS_PER_MINUTE = 60_000L

/** The other tiles while a draft or its question is in front of the user (DESIGN_SPEC ai-widget-2026-12-23 §3). */
private const val SteppedBackAlpha = 0.42f

/** Between the shared header and the first tile. */
private val HeaderToTiles = 10.dp

/** How long the reveal waits for a new tile's first layout before giving up. */
private const val REVEAL_WAIT_MILLIS = 1_000L

/** How long the new tile's ring takes to fade (DESIGN_SPEC §6: transient highlights last 2 s). */
private const val REVEAL_PULSE_MILLIS = 2_000

/** The kind in snake_case (`next_reminder`, `week_ahead`) — the stable prefix of a tile's test tags. */
internal fun DeskTileKind.tagName(): String =
    name.replace(Regex("([a-z])([A-Z])"), "$1_$2").lowercase()

/** `desk_tile_<kind>_<tileId>_options` — per instance; select by the `desk_tile_<kind>_` prefix when the id is unknown. */
internal fun deskTileOptionsTag(kind: DeskTileKind, tileId: Long): String = "${deskTileTag(kind, tileId)}_options"

/** The tile container itself (long-press target of device flows): `desk_tile_<kind>_<id>`. */
internal fun deskTileTag(kind: DeskTileKind, tileId: Long): String = "desk_tile_${kind.tagName()}_$tileId"

/**
 * The scroll that brings `[top, bottom]` into the visible band `[visibleTop, visibleBottom]` (all in
 * the same coordinates): down until the bottom clears the band's end — but never so far that the top
 * leaves it — or up to the band's start. 0 when it is already in view.
 */
internal fun deskRevealScrollDelta(top: Float, bottom: Float, visibleTop: Float, visibleBottom: Float): Float = when {
    bottom > visibleBottom -> minOf(bottom - visibleBottom, top - visibleTop).coerceAtLeast(0f)
    top < visibleTop -> top - visibleTop
    else -> 0f
}
