package com.antonchuraev.homesearchchecklist.desingsystem.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppMotion
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapes
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.project_look_title
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.stringResource

/**
 * One tab of [AppPageTabRow]: a page title and an optional [count] of what is left on that page.
 * Primitives only — the feature maps its pages onto it. A count of zero is not drawn: "0" next to a
 * list name reads as a value to act on, an absent number reads as "nothing left".
 *
 * @param mark the project's look; null = the page is not a project (the Inbox) and has none to change.
 */
data class PageTab(
    val title: String,
    val count: Int? = null,
    val mark: PageTabMark? = null,
)

/** What the user chose for the page's project. Both null draws nothing, see [ProjectMarkInline]. */
data class PageTabMark(
    val colorIndex: Int? = null,
    val emoji: String? = null,
)

/** Sizing for [AppPageTabRow]. */
object AppPageTabRowDefaults {
    /** A long list name ellipsises here. */
    val TitleMaxWidth: Dp = 180.dp

    /** Row height floor and the touch target of every tab. */
    val RowMinHeight: Dp = 48.dp
    val TabGap: Dp = 24.dp
    val CountGap: Dp = 6.dp
    val MarkGap: Dp = 8.dp
    val UnderlineHeight: Dp = 3.dp
    val UnderlineBottomInset: Dp = 5.dp
    val StartInset: Dp = 20.dp
    const val UnderlineMillis: Int = 280

    /** How far the titles dissolve at an edge that has more to scroll to, next to a trailing slot. */
    val EdgeFade: Dp = 24.dp

    /** What must show of the next tab, [EdgeFade] included, for the row to say that it scrolls. */
    internal val Peek: Dp = 32.dp

    /** A tab cut by the edge hides at least this much: one that only just fits looks like the last one. */
    internal val Cut: Dp = 8.dp
    internal val TabGapMin: Dp = 12.dp
    internal val TabGapMax: Dp = 64.dp
}

/**
 * The gap that leaves a tab across the row's end, so tabs beyond it announce themselves: the one closest to
 * [AppPageTabRowDefaults.TabGap]. Without it an edge falling between two tabs hides the rest without a hint.
 *
 * @param widths of the tabs from the first on, at least up to the first one past [viewport].
 */
internal fun tabGapWithPeek(widths: List<Dp>, viewport: Dp, startInset: Dp, endInset: Dp, more: Boolean = false): Dp {
    fun says(gap: Dp): Boolean {
        var start = startInset
        widths.forEach { width ->
            if (start <= viewport - AppPageTabRowDefaults.Peek && start + width >= viewport + AppPageTabRowDefaults.Cut) return true
            start += width + gap
        }
        return !more && start - gap + endInset <= viewport
    }
    val base = AppPageTabRowDefaults.TabGap
    return (0..(AppPageTabRowDefaults.TabGapMax - base).value.toInt()).firstNotNullOfOrNull { step ->
        listOf(base - step.dp, base + step.dp).firstOrNull { it >= AppPageTabRowDefaults.TabGapMin && says(it) }
    } ?: base
}

/**
 * Horizontally scrolling page tabs: plain titles, the selected one in ink with a rounded underline.
 *
 *  - hidden when there is one page or none (a lone tab implies a second page exists), unless there is
 *    a [trailing] control: then the row is the page's title line and stays;
 *  - a LAZY row, so 12+ lists scroll instead of collapsing to zero width (a plain `Row` measures
 *    overflowing children against 0 and the selected tab can vanish);
 *  - packed from the start; when a selected tab is not wholly in view, it is centred, so its neighbours
 *    on both sides stay one tap away. A tab already in view moves nothing;
 *  - every tab is a `Role.Tab` with `selected`, inside a `selectableGroup()`;
 *  - tap → [onSelect] (the host animates its pager). Swipe stays the primary way to change page;
 *  - long press on a project's tab → [onLongSelect], its "Colour and emoji"; also a TalkBack action.
 *
 * The underline grows from its centre and the title cross-fades to its bolder self; both are read in the
 * draw phase. The size never changes with selection.
 *
 * @param trailing a control pinned at the end of the row, outside the scroll (the page's menu).
 */
@Composable
fun AppPageTabRow(
    pages: List<PageTab>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onLongSelect: ((Int) -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = AppPageTabRowDefaults.StartInset),
    trailing: (@Composable () -> Unit)? = null,
) {
    if (pages.isEmpty() || (pages.size == 1 && trailing == null)) return
    if (trailing == null) {
        PageTabs(pages, selectedIndex, onSelect, onLongSelect, contentPadding, modifier.fillMaxWidth())
        return
    }
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        PageTabs(pages, selectedIndex, onSelect, onLongSelect, contentPadding, Modifier.weight(1f), fadeEdges = true)
        trailing()
    }
}

@Composable
private fun PageTabs(
    pages: List<PageTab>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onLongSelect: ((Int) -> Unit)?,
    contentPadding: PaddingValues,
    modifier: Modifier,
    fadeEdges: Boolean = false,
) {
    val direction = LocalLayoutDirection.current
    SubcomposeLayout(modifier) { constraints ->
        // The tabs' own widths decide the gap, measured on copies nobody sees or hears.
        val viewport = constraints.maxWidth.toDp()
        val widths = mutableListOf<Dp>()
        var end = 0.dp
        pages.forEachIndexed { index, page ->
            if (end > viewport) return@forEachIndexed
            val probe = subcompose("probe$index") {
                Box(Modifier.clearAndSetSemantics {}) { PageTabItem(page, selected = false, onClick = {}, onLongClick = null) }
            }
            widths += probe.first().measure(Constraints()).width.toDp()
            end += widths.last() + AppPageTabRowDefaults.TabGapMin
        }
        val gap = tabGapWithPeek(
            widths = widths,
            viewport = viewport,
            startInset = contentPadding.calculateStartPadding(direction),
            endInset = contentPadding.calculateEndPadding(direction),
            more = widths.size < pages.size,
        )
        val row = subcompose("row") {
            PageTabList(pages, selectedIndex, onSelect, onLongSelect, contentPadding, fadeEdges, gap)
        }.first().measure(constraints)
        layout(row.width, row.height) { row.place(0, 0) }
    }
}

@Composable
private fun PageTabList(
    pages: List<PageTab>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onLongSelect: ((Int) -> Unit)?,
    contentPadding: PaddingValues,
    fadeEdges: Boolean,
    gap: Dp,
) {
    val listState = rememberLazyListState()
    val fadePx = with(LocalDensity.current) { AppPageTabRowDefaults.EdgeFade.roundToPx() }

    LaunchedEffect(selectedIndex, pages.size) {
        // Coerced, not trusted: a pager index read against a list another device can shorten.
        val target = selectedIndex.coerceIn(0, pages.lastIndex)
        // On first composition the effect runs BEFORE the first layout pass, so the layout info is
        // still empty and centring against it would leave the tab at the start (measured on the
        // 13-page golden). Wait for a measured viewport first.
        var layout = snapshotFlow { listState.layoutInfo }.first { it.viewportEndOffset > 0 }
        if (layout.visibleItemsInfo.none { it.index == target }) {
            // requestScrollToItem, NOT scrollToItem: `first {}` above can resume this coroutine
            // INSIDE the layout pass that produced the layout info, and `scrollToItem` forces a
            // remeasure — "performMeasureAndLayout called during measure layout" (crashed the
            // 13-page Inbox frame with the last page selected). The request is applied on the next
            // measure instead, which is exactly what the wait below observes.
            listState.requestScrollToItem(target)
            layout = snapshotFlow { listState.layoutInfo }
                .first { info -> info.visibleItemsInfo.any { it.index == target } }
        }
        val item = layout.visibleItemsInfo.first { it.index == target }
        val fade = if (fadeEdges) fadePx else 0
        val start = layout.viewportStartOffset + if (listState.canScrollBackward) fade else 0
        val end = layout.viewportEndOffset - if (listState.canScrollForward) fade else 0
        if (item.offset >= start && item.offset + item.size <= end) return@LaunchedEffect
        // Tabs have different widths, so centre on the measured item rather than an average.
        // A lazy list clamps at both ends, so a run that fits is left untouched.
        val viewportCenter = (layout.viewportStartOffset + layout.viewportEndOffset) / 2
        val delta = item.offset + item.size / 2 - viewportCenter
        if (delta != 0) listState.animateScrollBy(delta.toFloat())
    }

    LazyRow(
        state = listState,
        modifier = Modifier
            .heightIn(min = AppPageTabRowDefaults.RowMinHeight)
            .then(if (fadeEdges) Modifier.fadeEdges({ listState.canScrollBackward }, { listState.canScrollForward }) else Modifier)
            .selectableGroup(),
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(gap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        itemsIndexed(pages) { index, page ->
            PageTabItem(
                tab = page,
                selected = index == selectedIndex,
                onClick = { onSelect(index) },
                onLongClick = onLongSelect?.takeIf { page.mark != null }?.let { { it(index) } },
                modifier = Modifier.testTag("page_tab_$index"),
            )
        }
    }
}

/** Dissolves an edge while there is more behind it: a title must not look cut in the middle of a word. */
@Composable
private fun Modifier.fadeEdges(before: () -> Boolean, after: () -> Boolean): Modifier {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    return graphicsLayer {
        compositingStrategy = if (before() || after()) CompositingStrategy.Offscreen else CompositingStrategy.Auto
    }.drawWithContent {
        drawContent()
        val fade = AppPageTabRowDefaults.EdgeFade.toPx()
        fun dissolve(left: Boolean) {
            val edge = if (left) 0f else size.width
            val inner = if (left) fade else size.width - fade
            drawRect(
                Brush.horizontalGradient(
                    listOf(if (left) Color.Transparent else Color.Black, if (left) Color.Black else Color.Transparent),
                    startX = minOf(edge, inner),
                    endX = maxOf(edge, inner),
                ),
                topLeft = Offset(minOf(edge, inner), 0f),
                size = Size(fade, size.height),
                blendMode = BlendMode.DstIn,
            )
        }
        if (before()) dissolve(left = !rtl)
        if (after()) dissolve(left = rtl)
    }
}

@Composable
private fun PageTabItem(
    tab: PageTab,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val lookLabel = stringResource(Res.string.project_look_title)
    val reducedMotion = LocalReducedMotion.current
    val ink = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    // Both animated values are read ONLY in the draw phase: read in composition, every frame of a
    // pager swipe recomposed the two tabs whose selection changed.
    val chosen = animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = if (reducedMotion) {
            tween(AppMotion.ReducedMotionMillis)
        } else {
            AppMotion.effectsDefault
        },
        label = "tabTitle",
    )
    val underline = animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = if (reducedMotion) {
            snap()
        } else {
            tween(AppPageTabRowDefaults.UnderlineMillis, easing = AppMotion.SpatialEasing)
        },
        label = "tabUnderline",
    )
    Row(
        modifier = modifier
            // Before the clip: the ripple's rounded corners must not cut the underline's ends.
            .drawBehind {
                val width = size.width * underline.value
                if (width > 0f) {
                    val height = AppPageTabRowDefaults.UnderlineHeight.toPx()
                    drawRoundRect(
                        color = ink,
                        topLeft = Offset(
                            x = (size.width - width) / 2f,
                            y = size.height - AppPageTabRowDefaults.UnderlineBottomInset.toPx() - height,
                        ),
                        size = Size(width, height),
                        cornerRadius = CornerRadius(height / 2f),
                    )
                }
            }
            .clip(AppShapes.small)
            .semantics {
                this.selected = selected
                if (onLongClick != null) {
                    customActions = listOf(CustomAccessibilityAction(lookLabel) { onLongClick(); true })
                }
            }
            // The long press brings its own haptic.
            .combinedClickable(
                role = Role.Tab,
                onLongClickLabel = lookLabel.takeIf { onLongClick != null },
                onLongClick = onLongClick,
                onClick = onClick,
            )
            .heightIn(min = AppPageTabRowDefaults.RowMinHeight)
            // Keeps the underline clear of the text once a large font outgrows the 48dp floor.
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppPageTabRowDefaults.CountGap),
    ) {
        // Draws no node when nothing was chosen, so an unmarked tab gets no extra gap.
        tab.mark?.let {
            ProjectMarkInline(
                colorIndex = it.colorIndex,
                emoji = it.emoji,
                modifier = Modifier.padding(end = AppPageTabRowDefaults.MarkGap - AppPageTabRowDefaults.CountGap),
            )
        }
        Box {
            val style = MaterialTheme.typography.titleMedium
            // The bold title gives the tab its width in both states, so a selection moves no neighbour.
            BasicText(
                text = tab.title,
                style = style.copy(fontWeight = FontWeight.SemiBold),
                color = { ink.copy(alpha = chosen.value) },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = AppPageTabRowDefaults.TitleMaxWidth),
            )
            BasicText(
                text = tab.title,
                style = style.copy(fontWeight = FontWeight.Normal),
                color = { muted.copy(alpha = 1f - chosen.value) },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = AppPageTabRowDefaults.TitleMaxWidth).clearAndSetSemantics {},
            )
        }
        if (tab.count != null && tab.count > 0) {
            Text(
                text = tab.count.toString(),
                style = MaterialTheme.typography.bodyMedium,
                color = muted,
                maxLines = 1,
            )
        }
    }
}
