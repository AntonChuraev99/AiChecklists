package com.antonchuraev.homesearchchecklist.desingsystem.components

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.add_item
import aichecklists.core.designsystem.generated.resources.chat_input_transcribing_placeholder
import aichecklists.core.designsystem.generated.resources.chat_record_cancel
import aichecklists.core.designsystem.generated.resources.chat_recording
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.onConsumedWindowInsetsChanged
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.ComposerMainAction
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiIcons
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.MainDisc
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.MicDisc
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.RecordingMeter
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.ToolDisc
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.gistiDockColor
import com.antonchuraev.homesearchchecklist.desingsystem.containers.adaptiveContentWidth
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapeTokens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import com.antonchuraev.homesearchchecklist.desingsystem.theme.ChatSurfaceTone
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalChatSurfaceTone
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import kotlin.time.TimeSource

/**
 * Opacity of the scrim a host paints over its page while [QuickCaptureDock] is up.
 *
 * Lives next to the dock so the three hosts (Inbox, Calendar, checklist detail) cannot drift into
 * different depths for the same interruption.
 *
 * Above M3's 32% default: this scrim sits under a dock that is itself a light surface, and at 32%
 * the two read as one page — which is the defect it was introduced to fix.
 */
const val CaptureDockScrimAlpha: Float = 0.45f

/** The scrim colour itself, resolved — [CaptureDockScrimAlpha] on the theme's `scrim` role. */
@Composable
@ReadOnlyComposable
fun captureDockScrimColor(): Color =
    MaterialTheme.colorScheme.scrim.copy(alpha = CaptureDockScrimAlpha)

/**
 * The dim under an open capture dock: one full-window tile, drawn by the host as a sibling ABOVE its
 * scaffold and BELOW [CaptureDockOverlay] (and the snackbar), so the whole page — status-bar zone,
 * app bar, content — dims once and the dock, its nav-bar band and the snackbar stay bright (rule
 * `designsystem` § Scrim z-order).
 *
 * Background only, no pointer input: a node without a pointer-input modifier takes no part in
 * hit-testing, so whatever the host wants to stay live under the dim (the app bar's actions, a tab
 * row, a scrolling list) stays live. Tap-outside-to-dismiss is the host's own node, where it wants it.
 *
 * Mount it only while the dock is up.
 */
@Composable
fun CaptureDockScrim(modifier: Modifier = Modifier) {
    val color = captureDockScrimColor()
    Box(modifier = modifier.fillMaxSize().background(color))
}

/**
 * Hosts [QuickCaptureDock] — or any bottom capture plate — as an OVERLAY over the screen, never as a
 * participant in its layout.
 *
 * ## Why an overlay and not `AppScaffold(bottomBar = …)`
 * A Scaffold sizes its content slot as `window − bottomBar`, and `AppScaffold` pads that slot by
 * `ime ∪ navigationBars`. A dock in that slot therefore takes its own height AND the keyboard's out of
 * the page: the page shrinks while the dock opens and on every frame the keyboard animates, and on a
 * Pixel 9 at fontScale 1.3 the header's project chips were cut in half by the dock's top edge (owner
 * report, 2026-12-10). Hosting it inside the page's Column with `imePadding()` is the same mistake in
 * another place — the inset counts toward the dock's measured height and squeezes its siblings.
 *
 * Here the dock is a sibling drawn above the scaffold. It is lifted by its OWN
 * `windowInsetsPadding(ime ∪ navigationBars)`, which is harmless on an overlay: its height affects no
 * sibling. The dock no longer resizes the page; to keep the list scrollable to its last row the host
 * gives the list a bottom content padding of [pageReservePx] via [rememberDockReservePadding], and
 * lifts its snackbar by [reservePx] ([aboveCaptureDock]).
 *
 * ## What this node owns — two reserves, for two different bottoms
 * - [reservePx]: how far the overlay reaches up from the WINDOW's bottom edge — the dock plus the
 *   inset band under it. For an element anchored to the window bottom: the host's snackbar.
 * - [pageReservePx]: the dock body alone — how far the overlay reaches above a page hosted in
 *   `AppScaffold`. That page already stops at `ime ∪ navigationBars` (AppScaffold pads its bottomBar
 *   slot by them even when the slot is empty), so the band under the dock is ALREADY below the list.
 *   Giving the list [reservePx] counted the keyboard twice: at the end of the list the whole area
 *   above the dock was blank (emulator QA 2026-12-10, `CaptureDockListGestureTest`). A host whose
 *   list reaches the window bottom (`contentExtendsBehindNavBar = true`) would need [reservePx]
 *   instead — none does today.
 * Both are written in the measure pass and read by the host only in layout / placement (never in
 * composition: they change on every frame of the keyboard animation, the repo's
 * `windowinsets-hoist-widens-recomposition-scope` trap). Reset to 0 when the overlay leaves.
 * - The band UNDER the dock (system-navigation zone, and the strip behind the keyboard) painted in
 *   [bandColor] — the dock colour, so the nav strip reads as part of the dock and is never dimmed.
 *   Drawn only below the dock's measured height, so the dock's `SheetTop` shoulders keep showing
 *   whatever lies behind them: on a dimmed host, the dimmed page.
 * - Touch: the whole overlay box is a pointer-input target, so it wins the hit test over the page
 *   beneath (overlapping siblings: only the topmost hit target gets the event) and a tap on the
 *   dock's clipped shoulders or on the band never reaches the page (as it never did from the
 *   bottomBar slot). It consumes nothing; an ANCESTOR detector still sees the event.
 *
 * ## Call it FIRST in the host's root `Box` — before the scaffold
 * It is drawn on top regardless (it raises itself with `zIndex`), but `Box` MEASURES its children in
 * call order, and the reserves are written in this node's measure pass. Measured before the page, the
 * list reads the reserve of the SAME frame; measured after it, the list saw the previous frame's
 * value — 0 on the frame the dock opens. On that frame the page also loses things (the v2 shell drops
 * its plate, so the page grows; the Inbox drops its trailing add-task row), the list's maximum scroll
 * shrinks, and a list scrolled to its end was clamped ~600px down before the reserve arrived. A clamp
 * is not undone when the padding grows back (emulator QA 2026-12-10, `CaptureDockListGestureTest`).
 *
 * Then the scaffold, then the [CaptureDockScrim] and the snackbar.
 */
@Composable
fun BoxScope.CaptureDockOverlay(
    reservePx: MutableIntState,
    pageReservePx: MutableIntState,
    modifier: Modifier = Modifier,
    bandColor: Color = gistiDockColor(),
    content: @Composable () -> Unit,
) {
    val dockHeightPx = remember { mutableIntStateOf(0) }
    DisposableEffect(reservePx, pageReservePx) {
        onDispose {
            reservePx.intValue = 0
            pageReservePx.intValue = 0
        }
    }
    Box(
        modifier = modifier
            .align(Alignment.BottomCenter)
            .zIndex(CaptureDockOverlayZIndex)
            .fillMaxWidth()
            // Written in the MEASURE pass (not from onSizeChanged's callback), so a page measured
            // after this node reads this frame's reach — see the KDoc.
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                reservePx.intValue = placeable.height
                layout(placeable.width, placeable.height) { placeable.place(0, 0) }
            }
            // An empty listener that only makes the overlay's own area (the band, the clipped
            // shoulders) a hit target: the topmost sibling hit wins, so those presses do not reach
            // the page beneath. It consumes nothing — the dock's children still get theirs, and an
            // ancestor's detector still sees the event.
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent()
                }
            }
            .drawBehind {
                // Read in the DRAW phase only: the band grows on every keyboard frame and must not
                // recompose anything.
                val band = size.height - dockHeightPx.intValue
                if (band > 0f) {
                    drawRect(
                        color = bandColor,
                        topLeft = Offset(0f, size.height - band),
                        size = Size(size.width, band),
                    )
                }
            }
            .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars)),
    ) {
        Box(
            modifier = Modifier
                .testTag(CaptureDockBodyTag)
                .onSizeChanged { dockHeightPx.intValue = it.height }
                // The body alone, in the measure pass like [reservePx] — see [pageReservePx].
                .layout { measurable, constraints ->
                    val placeable = measurable.measure(constraints)
                    pageReservePx.intValue = placeable.height
                    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
                },
        ) {
            content()
        }
    }
}

/**
 * A list's content padding with the open capture dock's [reservePx] added to its bottom — so the last
 * row can scroll clear of an overlay dock while the list itself keeps its full height.
 *
 * The reserve is read inside `calculateBottomPadding()`, which `LazyColumn` calls in its MEASURE pass:
 * a keyboard frame re-measures the list and recomposes nothing.
 */
@Composable
fun rememberDockReservePadding(
    top: Dp = 0.dp,
    bottom: Dp = 0.dp,
    horizontal: Dp = 0.dp,
    reservePx: () -> Int,
): PaddingValues {
    val density = LocalDensity.current
    val latestReserve = rememberUpdatedState(reservePx)
    return remember(top, bottom, horizontal, density) {
        DockReservePadding(top, bottom, horizontal, density) { latestReserve.value() }
    }
}

@Stable
private class DockReservePadding(
    private val top: Dp,
    private val bottom: Dp,
    private val horizontal: Dp,
    private val density: Density,
    private val reservePx: () -> Int,
) : PaddingValues {
    override fun calculateLeftPadding(layoutDirection: LayoutDirection): Dp = horizontal
    override fun calculateRightPadding(layoutDirection: LayoutDirection): Dp = horizontal
    override fun calculateTopPadding(): Dp = top
    override fun calculateBottomPadding(): Dp =
        bottom + with(density) { reservePx().coerceAtLeast(0).toDp() }
}

/** A list's dock reserve while no capture dock is up. */
val NoDockReserve: () -> Int = { 0 }

/** Test tag of the dock body inside [CaptureDockOverlay] — its top edge is the dock's top edge. */
const val CaptureDockBodyTag = "capture_dock_body"

/** Draws [CaptureDockOverlay] above its host's scaffold, scrim and snackbar wherever it is called. */
private const val CaptureDockOverlayZIndex = 1f

/**
 * Tap-outside-to-dismiss for an open capture dock, for a host that dims its WHOLE page: every tap on
 * the page closes the dock (and does nothing else), every drag still scrolls the page.
 *
 * ## Where it goes — on an ANCESTOR of the scrolling list, never on a sibling over it
 * Hit-testing stops at the topmost sibling that is hit, so a detector drawn over the list starves it:
 * the list never sees the drag, and `detectTapGestures` fires `onTap` after ANY movement nobody
 * consumed — a slow swipe over the list closed the dock and the keyboard instead of scrolling
 * (emulator QA 2026-12-10, `CaptureDockListGestureTest`).
 *
 * ## Why the Initial pass
 * As an ancestor on the Main pass (the Calendar tab's choice) the rows under the dim win: a tap on a
 * task opens it or ticks it, and only a tap on empty space dismisses. These hosts dim the whole page,
 * so a tap anywhere means "close the dock" — this detector watches each press BEFORE the children,
 * steps aside the moment it moves past touch slop (or anyone consumes it, or it outlives a long-press)
 * so the list's own drag takes it, and on a clean release consumes the up, which cancels the row's
 * click, and calls [onTap].
 *
 * Read [onTap] through `rememberUpdatedState` at the call site: the `pointerInput` key stays `Unit`,
 * so a recomposition mid-press does not restart the gesture.
 */
suspend fun PointerInputScope.detectCaptureDockDismissTap(onTap: () -> Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val slop = viewConfiguration.touchSlop
        val longPressMillis = viewConfiguration.longPressTimeoutMillis
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
            if (change.isConsumed || event.changes.size > 1) return@awaitEachGesture
            if (!change.pressed) {
                if (change.uptimeMillis - down.uptimeMillis < longPressMillis) {
                    change.consume()
                    onTap()
                }
                return@awaitEachGesture
            }
            if ((change.position - down.position).getDistance() > slop) return@awaitEachGesture
        }
    }
}

/**
 * Lifts a bottom-anchored element (the host's snackbar) above whichever is taller: an open
 * [CaptureDockOverlay] ([reservePx], its whole reach incl. the keyboard band) or the part of
 * `ime ∪ navigationBars` that no ancestor has consumed yet. The second term is what the Scaffold
 * snackbar slot used to give for free: with the dock closed the snackbar must still clear the
 * system navigation when the host reaches the window bottom (detail, rail/drawer widths), and stay
 * where it is when an ancestor already consumed the inset (the v2 shell's bottom plate).
 * Both terms are read in the PLACEMENT phase — the keyboard animation moves it without recomposing.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Modifier.aboveCaptureDock(reservePx: () -> Int): Modifier {
    var consumed by remember { mutableStateOf(WindowInsets(0, 0, 0, 0)) }
    val systemBottom = WindowInsets.ime.union(WindowInsets.navigationBars)
    return this
        .onConsumedWindowInsetsChanged { consumed = it }
        .offset {
            val inset = systemBottom.exclude(consumed).getBottom(this)
            IntOffset(0, -maxOf(reservePx(), inset, 0))
        }
}

/**
 * The v2 quick-capture affordance: a raised bottom dock with one input, raised by the shell's "+" FAB.
 *
 * Shared by the Inbox tab and the Calendar/Today tab. Deliberately ONE component rather than a copy
 * per screen: three separate defects were fixed inside this dock during the v2 work (the keyboard
 * inset, the `aspectRatio` blow-up of the Add button, and the scrim swallowing the list's scroll),
 * and a second copy would have kept none of those fixes.
 *
 * ## Host contract — read before mounting it
 * - MUST be hosted by [CaptureDockOverlay] — an overlay above the screen, never a scaffold slot or a
 *   child of the page's layout. In `AppScaffold`'s `bottomBar` (or in the page's Column with
 *   `imePadding()`) the dock takes its own height and the keyboard's out of the page, which shrinks
 *   and clips the screen under it — owner report 2026-12-10, see [CaptureDockOverlay]. Call the
 *   overlay FIRST in the host's root Box (it is measured before the page; see its KDoc).
 * - Tap-outside-to-dismiss sits on an ANCESTOR of the page's list ([detectCaptureDockDismissTap] or
 *   a Main-pass tap detector), never on a layer drawn over the list — that layer eats its scroll.
 * - It adds NO inset of its own (the overlay applies `ime ∪ navigationBars`), and reserves no FAB
 *   band: the host hides its FABs while the dock is up.
 * - A host that dims its page draws [CaptureDockScrim] BELOW the overlay. The dock's `SheetTop`
 *   corners are clipped away and show what lies behind them, which is then the dimmed page — so no
 *   background behind the dock is needed (and one would dim those corners twice).
 * - Compose it only while it is open. The keyboard is raised via a `LaunchedEffect(Unit)`, which is
 *   correct exactly once per appearance; keeping it mounted-but-hidden fires it at the wrong time.
 *
 * Two rows: the field, with one control at its start ([fieldLeading]), then one [CaptureChipStrip]
 * of chips. The round
 * button at the field's end is a microphone while the field is empty and [voice] is given, Send otherwise;
 * dictation lands in the field to be checked, it never adds a task by itself.
 *
 * The dock STAYS open after each add — capture is usually more than one item, and closing after every
 * send would cost a FAB tap per task. Dismissal is explicit: BACK, or a tap outside.
 *
 * Styled as a raised dock (surface + top hairline + rounded top corners) rather than as a bare row,
 * because it APPEARS over a list: with no edge of its own it reads as a list row that grew an input.
 */
@Composable
fun QuickCaptureDock(
    text: String,
    onTextChange: (String) -> Unit,
    onAdd: () -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    /**
     * Character range of [text] to tint — the phrase Smart-Add recognised in what the user typed.
     *
     * A plain range and not the parse result itself, for the same reason the two slots below are
     * slots: the token is a feature-layer domain type with no business in the design system. It is
     * also the ONLY shape that lets both hosts stay identical here — the Inbox tab and the
     * Calendar tab each derive it from their own draft with the same extension.
     */
    highlightRange: IntRange? = null,
    /**
     * LEGACY since redesign B pass 2 — the three hosts pass [attributes] instead, which renders inside
     * the composer card. Content rendered on the chrome between the top hairline and the card. Kept so
     * a host (or a "before" fixture) can still mount a row outside the card.
     *
     * A slot rather than a typed parameter because those chips are driven by feature-layer domain
     * types (draft state, repeat config, the Smart-Add parse) that have no business in the design
     * system. NULL by default rather than an empty lambda: an empty lambda would still occupy a
     * padded slot and silently retune the spacing of a host that asked for nothing. A host that only
     * wants a one-line capture field is therefore unchanged — and this component stays the SINGLE
     * owner of the dock's keyboard-inset behaviour (three separate inset defects were fixed inside
     * it; a second dock surface would inherit none of those fixes).
     */
    aboveInput: (@Composable () -> Unit)? = null,
    /**
     * Content rendered BELOW the input — in practice the [SourceRow] of AI entry points
     * (Photo / PDF / Web Link / Voice).
     *
     * ## Why below, when the comment two screens down says "above"
     * That rule was written when this dock lived INSIDE the scaffold content and carried its own
     * `imePadding()`; there, anything under a focused field really was pushed off-screen. Today the
     * dock sits in [CaptureDockOverlay], which applies `ime ∪ navigationBars` OUTSIDE this node —
     * the whole dock is lifted above the keyboard as one unit, so a row under the input rides up
     * with it rather than sliding beneath it.
     *
     * It is below rather than above deliberately: the input is the primary action and must stay
     * adjacent to the send button, while these four are a parallel offer ("or hand me this
     * instead"). Putting them above would wedge them between the reminder chips and the field.
     *
     * ⚠️ Real-IME behaviour is the one thing a JVM screenshot cannot prove. If a device run ever
     * shows the field failing to track the keyboard, the fix is to pass this same content as
     * [aboveInput] instead — the product requirement is only that the row is ALWAYS VISIBLE while
     * the dock is up, which either slot satisfies.
     */
    belowInput: (@Composable () -> Unit)? = null,
    /**
     * A toggle rendered INSIDE the input row, in the field's trailing slot immediately before the
     * "+" — in practice [ImportantStarToggle], carrying the draft's `important` flag.
     *
     * A slot for the same reason [aboveInput] is one: the flag belongs to a feature-layer draft. It
     * is a parameter of the DOCK rather than something the host puts in [aboveInput], because the
     * arrangement it joins — one container, one trailing edge, two actions on the thing they act on —
     * is this dock's, and a host that assembled it itself would drift between the two capture tabs.
     * That drift is exactly what this shared component exists to prevent.
     */
    trailingToggle: (@Composable () -> Unit)? = null,
    /**
     * What configures THIS task — the due rail (Inbox, Calendar) or the reminder chips (detail) —
     * drawn INSIDE the composer card, under the text row and a hairline (redesign B pass 2, §1.1).
     *
     * The card is the grammar of the Inbox's own task groups: one cream container, rows inside, inset
     * dividers. Field, date and "important" are all properties of the one task being composed, so they
     * share its container, while the sources in [belowInput] — "or make a whole checklist instead" —
     * stay outside it. The slot adds no horizontal padding: the content brings its own edge inset
     * (`horizontalPadding = 8.dp` on the rail), because a scrolling row has to carry its inset INSIDE
     * the scroll (see [DueRailRow]).
     *
     * Supersedes [aboveInput] for all three hosts; null leaves the card a bare text row.
     */
    attributes: (@Composable () -> Unit)? = null,
    /**
     * Files staged for the task before it exists (detail screen only), drawn at the TOP of the
     * composer card above the text row. Null — or a slot that renders nothing — costs no height.
     */
    attachments: (@Composable () -> Unit)? = null,
    /**
     * True while something inside the card needs the space the keyboard takes — in practice the due
     * planner (`DraftDueUiState.plannerExpanded`). Owner decision O3 (redesign B pass 2): the planner
     * plus a ~260dp keyboard overflow a 360×800 window, so while this is true the field gives up
     * focus and the keyboard goes down; when it turns false again the field takes focus back and the
     * keyboard returns. Purely UI-local: the draft text is hoisted, so nothing is lost. A sheet the
     * host opens from the dock suspends the field the same way.
     */
    inputSuspended: Boolean = false,
    /**
     * The light dock (SPEC lighter-screens-2026-12-25): the field is a pill with its action inside, and this
     * is the line under it, [CaptureChipStrip], with whatever a chip opens below. The slots above are the
     * classic layout's and are not drawn then, [attachments] excepted. A chip brings its own edge inset.
     */
    chips: (@Composable () -> Unit)? = null,
    /**
     * Light dock only: a 48dp control at the start of the field: where the task goes, or the paperclip of
     * the project screen. Steps aside for the
     * cross while a recording runs; null = the text starts the field.
     */
    fieldLeading: (@Composable () -> Unit)? = null,
    /** Dictation into the empty field of the light dock; null = no microphone. */
    voice: CaptureVoice? = null,
    /**
     * False: the field waits for a tap instead of raising the keyboard as the dock appears. For a host that
     * is a screen of its own, where a short window or a screen reader wants the page first.
     */
    autofocus: Boolean = true,
    /** How long the page stands still before the keyboard comes up by itself. */
    autofocusDelayMillis: Long = 0,
    /**
     * The hairline along the top edge. False for a host with no scrim behind the dock: on the bare page the
     * line shows its ends, cut where the corners begin.
     */
    seam: Boolean = true,
) {
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    // The value the effect last acted on — `null` before the first run. A plain holder, not snapshot
    // state: it is read and written only inside the effect, and must not recompose anything.
    val lastSuspended = remember { arrayOfNulls<Boolean>(1) }
    // ONE effect owns the field's focus for the dock's whole life, so the mount-time focus request
    // and the planner's suspend/resume cannot race each other. Keyed on the flag, so it runs once per
    // appearance (see the host contract) and once per planner open/close.
    LaunchedEffect(inputSuspended) {
        val previous = lastSuspended[0]
        when {
            inputSuspended -> {
                focusManager.clearFocus(force = true)
                keyboard?.hide()
            }
            // First appearance: raise the keyboard, as the dock always has.
            previous == null -> if (autofocus) {
                delay(autofocusDelayMillis)
                focusRequester.requestFocus()
            }
            // The planner closed (Done, or the lead chip): hand the field back with its keyboard.
            previous == true -> {
                focusRequester.requestFocus()
                keyboard?.show()
            }
        }
        lastSuspended[0] = inputSuspended
    }

    // ── Both rows, always ────────────────────────────────────────────────────────────────────────
    // This dock briefly dropped the DATE PRESETS whenever the window was under 590dp tall or
    // `fontScale >= 1.3`, to buy list space back on a short viewport. That was wrong twice over:
    //
    //  - `fontScale >= 1.3` is a stock accessibility setting and 320×568 is an ordinary small phone,
    //    so the "degradation" fired on everyday devices — the recorded golden of a 320dp phone at the
    //    DEFAULT text scale had no presets in it. Setting a due date in one tap is not a large-screen
    //    luxury, and "it is still reachable in the detail sheet" is the argument for removing any
    //    shortcut anywhere.
    //  - The presets are a `LazyRow` that already scrolls sideways, so what they needed was never
    //    width. It was ~48dp of HEIGHT, and part of that is available from the dock's own padding.
    //
    // Since redesign B pass 2 the rail lives INSIDE the composer card, under the text row, and the
    // card's own geometry is what keeps both rows affordable: the rail shares the card instead of
    // owning a padded band above it, so the dock with both rows stays at the ~200dp the evicting
    // version was measured against (201dp at 320×568 / fontScale 1.0 before the card). Losing a row
    // of a list you are not reading — it is behind a 45% scrim — costs less than losing a due date you
    // came to set.
    var cardFocused by remember { mutableStateOf(false) }

    Surface(
        // Tone AND radius come from the shared bottom-chrome tokens. This dock's bottom edge IS the
        // navigation bar's top edge, so a local 20dp against the bar's 24dp drew a visible step
        // between two surfaces that are meant to read as one slab — see AppShapeTokens.SheetTop.
        color = gistiDockColor(),
        shape = AppShapeTokens.SheetTop,
        modifier = modifier.fillMaxWidth(),
    ) {
        // The plate, the legacy slot and the source row are drawn on the bottom chrome, not on the
        // page — the chips a host passes into `aboveInput` are the same ones the chat dock renders.
        // See AppChatColors. The composer card re-provides the PAGE tone for its own content below.
        CompositionLocalProvider(LocalChatSurfaceTone provides ChatSurfaceTone.BottomChrome) {
            Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                // Hairline on the TOP edge only — the dock flows into the system-nav strip below it, and
                // a full border would draw a stray divider across that seam (same rule as
                // GistiGlassChatDock). A divider as the first child traces exactly that edge.
                //
                // `bottomChromeSeam()`, not `outlineVariant`: measured on the recorded 360dp frames,
                // the line was `#E2E0DB` on a `#DEDCD6` dock — ΔL* +1.4 (1.04 : 1), i.e. the
                // edge-tracing line was the same colour as the edge it traced, and the whole
                // separation fell back on the dock's own −10.5 step off the page. The seam resolves to
                // `outline` in light (3.33 : 1 on this surface) and keeps `outlineVariant` in dark,
                // where the old value was already ΔL* +9.2 and needed no help.
                //
                // The 2′ group's token, NOT `dockedSeam()`: the two bodies agree today, but re-tuning
                // the bottom chrome must not repaint the share-sheet / preview CTAs, and re-tuning
                // those must not repaint this edge. See AppSurface.bottomChromeSeam.
                if (seam) {
                    HorizontalDivider(
                        thickness = AppDimens.DividerThickness,
                        color = AppSurface.bottomChromeSeam(),
                    )
                }
                // Above the field, on the chrome: the question about the last task (Inbox). A slot that
                // draws nothing right now costs no height.
                if (aboveInput != null) {
                    Box(modifier = Modifier.fillMaxWidth().topGapIfAny(AppDimens.SpacingMd)) { aboveInput() }
                }
                if (chips != null) {
                    CaptureField(
                        text = text,
                        onTextChange = onTextChange,
                        onAdd = onAdd,
                        placeholder = placeholder,
                        highlightRange = highlightRange,
                        focusRequester = focusRequester,
                        voice = voice,
                        attachments = attachments,
                        leading = fieldLeading,
                        modifier = Modifier
                            .adaptiveContentWidth(maxWidthDp = DockMaxWidthDp)
                            .padding(start = AppDimens.SpacingMd, end = AppDimens.SpacingMd, top = AppDimens.SpacingMd),
                    )
                    Column(
                        Modifier
                            .adaptiveContentWidth(maxWidthDp = DockMaxWidthDp)
                            // An open planner with large text is taller than the window: it scrolls, the field stays.
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .fillMaxWidth()
                            .padding(vertical = AppDimens.SpacingXs),
                    ) { chips() }
                    return@Column
                }
                ComposerCard(
                    focused = cardFocused,
                    modifier = Modifier
                        .adaptiveContentWidth(maxWidthDp = DockMaxWidthDp)
                        .padding(
                            start = AppDimens.SpacingMd,
                            end = AppDimens.SpacingMd,
                            top = AppDimens.SpacingMd,
                        )
                        // `hasFocus`, not `isFocused`: the focus lives on the text field INSIDE the
                        // card, and the ring is the card's statement about it.
                        .onFocusChanged { cardFocused = it.hasFocus },
                ) {
                    if (attachments != null) {
                        Box(
                            modifier = Modifier.padding(
                                start = AppDimens.SpacingMd,
                                end = AppDimens.SpacingMd,
                                top = AppDimens.SpacingMd,
                            ),
                        ) { attachments() }
                    }
                    AddItemInputField(
                        text = text,
                        onTextChange = onTextChange,
                        onAdd = onAdd,
                        placeholder = placeholder,
                        highlightRange = highlightRange,
                        focusRequester = focusRequester,
                        trailingToggle = trailingToggle,
                        style = AddItemFieldStyle.Embedded,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (attributes != null) {
                        // Inset both ends: the divider separates the card's two ROWS, it does not cut
                        // the card in half — the same rule the Inbox's grouped rows follow.
                        HorizontalDivider(
                            thickness = AppDimens.DividerThickness,
                            color = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.padding(horizontal = AppDimens.SpacingLg),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = AppDimens.MinTouchTarget),
                            contentAlignment = Alignment.CenterStart,
                        ) { attributes() }
                    }
                }
                if (belowInput != null) {
                    Box(
                        modifier = Modifier
                            .adaptiveContentWidth(maxWidthDp = DockMaxWidthDp)
                            .fillMaxWidth()
                            .padding(
                                start = AppDimens.SpacingMd,
                                end = AppDimens.SpacingMd,
                                top = AppDimens.SpacingSm,
                            ),
                    ) { belowInput() }
                }
                // The source pills draw a 44dp body inside a 48dp target, so the visible gap to the
                // plate's bottom edge is this plus their 2dp of touch margin.
                Spacer(
                    Modifier.height(
                        if (belowInput != null) ComposerBottomGapWithSources else AppDimens.SpacingMd,
                    ),
                )
            }
        }
    }
}

/**
 * The composer card (redesign B pass 2, variant B): one cream container holding the task field and
 * everything that configures that task.
 *
 * `AppSurface.card()`, NOT `bottomChromeRaised()`: in dark the latter equals `recessed()`, and the
 * recessed chips inside the card would vanish into it (spec §0, found on the canvas). Its content is
 * provided the PAGE tone, so every `AppChatColors` accessor inside resolves as it does on a page
 * card — [AppChatColors.chipFill] gives `recessed`, a real step in both themes.
 *
 * The ring is the focus statement: 1dp `outline` at rest, 2dp `primary` while the field has focus.
 * `Surface`'s border is drawn over the content without insetting it, so the ring changing width never
 * moves the text under the caret.
 */
@Composable
private fun ComposerCard(
    focused: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        color = AppSurface.card(),
        shape = AppShapeTokens.Group,
        border = if (focused) {
            BorderStroke(ComposerFocusRing, MaterialTheme.colorScheme.primary)
        } else {
            BorderStroke(AppDimens.DividerThickness, MaterialTheme.colorScheme.outline)
        },
        modifier = modifier.fillMaxWidth(),
    ) {
        CompositionLocalProvider(LocalChatSurfaceTone provides ChatSurfaceTone.Page) {
            Column(modifier = Modifier.fillMaxWidth(), content = content)
        }
    }
}

/** [gap] above the content, but only while there is content. */
private fun Modifier.topGapIfAny(gap: Dp): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    // As tall as the content while it grows in, so that the gap does not come with a jump.
    val top = minOf(gap.roundToPx(), placeable.height)
    layout(placeable.width, placeable.height + top) { placeable.placeRelative(0, top) }
}

/** Width of the composer card's ring while its field has focus. */
private val ComposerFocusRing = 2.dp

/** The card ends up as wide as the shell's 640dp pill the dock stands in for; the rest is its side padding. */
private const val DockMaxWidthDp = 664

/** Plate padding under the source row (spec: 6dp; the pills' own 2dp touch margin adds the rest). */
private val ComposerBottomGapWithSources = 6.dp

/**
 * Dictation in the capture dock's field, as the dock sees it: the host records and recognises, the dock
 * draws. A tap on the microphone records until the check or the cross; a hold records until the release.
 */
@Immutable
class CaptureVoice(
    val isRecording: Boolean,
    val isTranscribing: Boolean,
    val onStart: () -> Unit,
    val onStop: () -> Unit,
    val onCancel: () -> Unit,
    /** Loudness 0..1 while recording; null = no bars. */
    val level: (() -> Float)? = null,
)

/**
 * The field of the light dock: a pill whose end holds the one action it needs now, the microphone while it
 * is empty and Send once there is text. The keyboard stays up through a recording, so nothing jumps.
 */
@Composable
private fun CaptureField(
    text: String,
    onTextChange: (String) -> Unit,
    onAdd: () -> Unit,
    placeholder: String,
    highlightRange: IntRange?,
    focusRequester: FocusRequester,
    voice: CaptureVoice?,
    attachments: (@Composable () -> Unit)?,
    leading: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val recording = voice?.isRecording == true
    val transcribing = voice?.isTranscribing == true
    // The 48dp action stands in the middle of one line and at the end of the last one.
    val lineHeight = with(LocalDensity.current) { 24.sp.toDp() } + 32.dp
    val inset = (lineHeight.coerceAtLeast(56.dp) - AppDimens.MinTouchTarget) / 2
    Surface(color = AppSurface.bottomChromeRaised(), shape = RoundedCornerShape(28.dp), modifier = modifier.fillMaxWidth()) {
        CompositionLocalProvider(LocalChatSurfaceTone provides ChatSurfaceTone.Page) {
            Column {
                if (attachments != null) {
                    Box(Modifier.padding(start = AppDimens.SpacingLg, end = AppDimens.SpacingLg, top = AppDimens.SpacingMd)) { attachments() }
                }
                Row(verticalAlignment = Alignment.Bottom) {
                    if (recording) {
                        ToolDisc(
                            icon = GistiIcons.Close,
                            contentDescription = stringResource(Res.string.chat_record_cancel),
                            enabled = true,
                            onClick = { voice?.onCancel?.invoke() },
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = inset).testTag("capture_voice_cancel"),
                        )
                    } else if (leading != null) {
                        // Above the field, whose own start padding lies under the end of this target: the
                        // text then follows the glyph closely and the target stays whole.
                        Box(
                            Modifier
                                .zIndex(1f)
                                .padding(start = 4.dp, top = inset, bottom = inset)
                                .overlapNext(LeadingOverlap),
                        ) { leading() }
                    }
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        AppTextField(
                            value = text,
                            onValueChange = onTextChange,
                            placeholder = when {
                                recording -> null
                                transcribing -> stringResource(Res.string.chat_input_transcribing_placeholder)
                                else -> placeholder
                            },
                            singleLine = false,
                            maxLines = ComposerMaxLines,
                            borderless = true,
                            highlightRange = highlightRange,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { if (text.isNotBlank()) onAdd() }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = if (recording || leading != null) 0.dp else AppDimens.SpacingXs)
                                // The meter takes its place; the field stays focused, so the keyboard does not leave.
                                .alpha(if (recording && text.isBlank()) 0f else 1f)
                                .testTag("capture_field")
                                .focusRequester(focusRequester),
                        )
                        if (recording && text.isBlank()) CaptureRecording(voice?.level)
                    }
                    CaptureFieldAction(text.isNotBlank(), onAdd, voice, Modifier.padding(horizontal = 4.dp, vertical = inset))
                }
            }
        }
    }
}

/** Takes [overlap] less of the row than it draws, so the next element starts under its end. */
private fun Modifier.overlapNext(overlap: Dp): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    layout(placeable.width - overlap.roundToPx(), placeable.height) { placeable.placeRelative(0, 0) }
}

private val LeadingOverlap = 14.dp

@Composable
private fun CaptureRecording(level: (() -> Float)?) {
    val elapsed by produceState(0L) {
        val started = TimeSource.Monotonic.markNow()
        while (true) {
            value = started.elapsedNow().inWholeMilliseconds
            delay(RecordingTickMs)
        }
    }
    val name = stringResource(Res.string.chat_recording)
    Box(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite; contentDescription = name }) {
        Box(Modifier.clearAndSetSemantics {}) { RecordingMeter(elapsed, level, Modifier.fillMaxWidth()) }
    }
}

@Composable
private fun CaptureFieldAction(hasText: Boolean, onAdd: () -> Unit, voice: CaptureVoice?, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    Box(modifier) {
        val dictating = voice != null && (voice.isRecording || voice.isTranscribing)
        if (voice != null && (dictating || !hasText)) {
            // Stays under the check while recording: the press that started it may still be on this node.
            MicDisc(
                enabled = !voice.isTranscribing,
                isRecording = voice.isRecording,
                isTranscribing = voice.isTranscribing,
                onStarted = voice.onStart,
                onStopped = voice.onStop,
                onCancelled = voice.onCancel,
                onDragCancelChanged = null,
                tag = "capture_mic",
            )
        }
        if (voice?.isRecording == true) {
            MainDisc(ComposerMainAction.Finish, enabled = true, onClick = voice.onStop, tag = "capture_voice_finish")
        } else if (!dictating && (hasText || voice == null)) {
            Surface(
                onClick = onAdd,
                enabled = hasText,
                shape = CircleShape,
                color = if (hasText) scheme.primary else scheme.onSurface.copy(alpha = 0.12f),
                contentColor = if (hasText) scheme.onPrimary else scheme.onSurface.copy(alpha = 0.38f),
                modifier = Modifier.size(AppDimens.MinTouchTarget).testTag("capture_send"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(GistiIcons.Send, contentDescription = stringResource(Res.string.add_item), modifier = Modifier.size(24.dp))
                }
            }
        }
    }
}

private const val RecordingTickMs = 200L

/** Lines before the composer's field scrolls inside itself. */
private const val ComposerMaxLines = 4
