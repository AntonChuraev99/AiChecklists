package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.ParentDataModifier
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppRoundCheckbox
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapes
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface

/** True while the tile is drawn inside Edit Home: rows go inert and the header status gives way to ⋮. */
internal val LocalDeskTileEditing = compositionLocalOf { false }

/** The tile container: card tone, 1dp `outlineVariant`, no shadow (DESIGN_SPEC §2). */
@Composable
internal fun DeskTileSurface(
    modifier: Modifier = Modifier,
    shape: Shape = AppShapes.medium,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(AppSurface.card())
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
    ) {
        // Not a Surface: provide the content colour, or un-coloured text is black in dark theme.
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.material3.LocalContentColor provides MaterialTheme.colorScheme.onSurface,
            content = content,
        )
    }
}

/**
 * The quiet header: icon 16 · title `labelMedium` onSurfaceVariant · spacer · ONE status element.
 * In edit mode the status slot is left free for the tile's ⋮ (drawn by the grid wrapper).
 */
@Composable
internal fun DeskQuietHeader(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    status: (@Composable RowScope.() -> Unit)? = null,
) {
    val editing = LocalDeskTileEditing.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 24.dp)
            .padding(end = if (editing) 32.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (status != null && !editing) {
            Spacer(Modifier.width(8.dp))
            status()
        }
    }
}

/** A tabular status number such as "6/9". */
@Composable
internal fun DeskStatusText(text: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
        fontWeight = FontWeight.Medium,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** The 48dp footer action row with its divider inset 16dp (§3 anatomy). */
@Composable
internal fun DeskFooterAction(
    icon: ImageVector?,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Box(modifier.fillMaxWidth()) {
        HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant,
            modifier = Modifier.padding(horizontal = 16.dp).align(Alignment.TopStart),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(enabled = enabled && !LocalDeskTileEditing.current, role = Role.Button, onClick = onClick)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(12.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * One task line inside a tile with the project-wide 30/70 split (rule `ui-card-patterns`): the left 30%
 * toggles (`Role.Checkbox` + state on that zone), the right 70% opens the item. No long-press on rows —
 * the long-press belongs to the tile (DESIGN_SPEC §13 trap 2). In edit mode the row is inert.
 *
 * Not `TaskRow`: that row is a 2-line card with a due chip under the title; the desk row is the
 * spec's one-line 48dp anatomy with a fixed 64dp time column (§3.1). The hit-zone split and the
 * round checkbox are the same.
 *
 * @param trailing the meta block drawn at the end of a single-line row (flag, list name, time).
 * @param meta the second line of a two-line row (narrow tiles, fontScale > 1.3).
 */
@Composable
internal fun DeskTaskRow(
    title: String,
    checked: Boolean,
    important: Boolean,
    onToggle: (() -> Unit)?,
    onOpen: (() -> Unit)?,
    modifier: Modifier = Modifier,
    struck: Boolean = false,
    tint: Color = Color.Transparent,
    meta: (@Composable () -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    toggleTag: String? = null,
) {
    val editing = LocalDeskTileEditing.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .background(tint),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .align(Alignment.Center),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppRoundCheckbox(checked = checked, important = important)
            Spacer(Modifier.width(12.dp))
            androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (struck) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    textDecoration = if (struck) TextDecoration.LineThrough else null,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                meta?.invoke()
            }
            trailing?.invoke(this)
        }
        if (!editing && (onToggle != null || onOpen != null)) {
            val a = remember { MutableInteractionSource() }
            val b = remember { MutableInteractionSource() }
            Row(Modifier.matchParentSize()) {
                Box(
                    Modifier
                        .weight(0.30f)
                        .fillMaxHeight()
                        .then(if (toggleTag != null) Modifier.testTag(toggleTag) else Modifier)
                        .clickable(interactionSource = a, indication = null, enabled = onToggle != null) { onToggle?.invoke() }
                        .semantics {
                            role = Role.Checkbox
                            toggleableState = ToggleableState(checked)
                        },
                )
                Box(
                    Modifier
                        .weight(0.70f)
                        .fillMaxHeight()
                        .clickable(interactionSource = b, indication = null, enabled = onOpen != null) { onOpen?.invoke() },
                )
            }
        }
    }
}

/** Inset divider between rows (16dp each side). */
@Composable
internal fun DeskRowDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant,
        modifier = Modifier.padding(horizontal = 16.dp),
    )
}

/**
 * Caps the font scale of [content] at [max] — "the big number is capped at 1.3×" (§2) and the in-tile
 * buttons whose box is fixed by the grid.
 */
@Composable
internal fun CappedFontScale(max: Float, content: @Composable () -> Unit) {
    val d = LocalDensity.current
    if (d.fontScale <= max) {
        content()
    } else {
        androidx.compose.runtime.CompositionLocalProvider(
            LocalDensity provides Density(d.density, max),
            content = content,
        )
    }
}

// ─── FitColumn ────────────────────────────────────────────────────────────────

/**
 * A column that DROPS whole children instead of clipping them when the tile is too short — the fit
 * decision has to be taken in measure, because the tile's height comes from the grid and the rows'
 * height from the font scale. Children are dropped lowest [fitPriority] first, the LAST of equal
 * priority first; the order of what stays is the order of declaration. A child with
 * [fitFill] takes the space left (at most one).
 */
@Composable
internal fun FitColumn(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val loose = constraints.copy(minHeight = 0, maxHeight = androidx.compose.ui.unit.Constraints.Infinity)
        val data = measurables.map { (it.parentData as? FitData) ?: FitData() }
        val placeables = measurables.mapIndexed { i, m -> if (data[i].fill) null else m.measure(loose) }
        val keep = BooleanArray(measurables.size) { true }
        fun used() = placeables.indices.filter { keep[it] && placeables[it] != null }.sumOf { placeables[it]!!.height }
        val maxH = if (constraints.hasBoundedHeight) constraints.maxHeight else Int.MAX_VALUE
        // dp → px rounds each child on its own: header + 3 × 48dp rows is exactly 184dp, the tile is
        // 184dp, yet at 2.625 they come to 484 px against 483. Without the slack the last row is dropped
        // over one pixel and a 48dp band is left empty (device check, step 4). The overshoot is clipped
        // off the last child's bottom padding by the tile — invisible.
        val slack = if (maxH == Int.MAX_VALUE) 0 else FitSlack.roundToPx()
        // A fill that holds rows (DeskFitRows) claims its wanted height at its priority: children
        // ranked below it go before it is squeezed — "Add an item" never pushes a list row out.
        val fill = data.firstOrNull { it.fill }
        val fillWant = fill?.minHeight?.roundToPx() ?: 0
        if (fill != null && fillWant > 0 && maxH != Int.MAX_VALUE) {
            while (used() + fillWant > maxH + slack) {
                val victim = placeables.indices
                    .filter { keep[it] && placeables[it] != null && data[it].priority < fill.priority }
                    .minWithOrNull(compareBy<Int> { data[it].priority }.thenByDescending { it })
                    ?: break
                keep[victim] = false
            }
        }
        while (used() > maxH + slack) {
            val victim = placeables.indices
                .filter { keep[it] && placeables[it] != null }
                .minWithOrNull(compareBy<Int> { data[it].priority }.thenByDescending { it })
                ?: break
            keep[victim] = false
        }
        val fillIndex = data.indexOfFirst { it.fill }
        val fillPlaceable = if (fillIndex >= 0) {
            val left = (maxH - used()).coerceAtLeast(0)
            val h = if (maxH == Int.MAX_VALUE) 0 else left
            measurables[fillIndex].measure(loose.copy(minHeight = h, maxHeight = h))
        } else {
            null
        }
        val height = if (constraints.hasBoundedHeight) constraints.maxHeight else used() + (fillPlaceable?.height ?: 0)
        layout(constraints.maxWidth, height) {
            var y = 0
            measurables.indices.forEach { i ->
                val p = if (i == fillIndex) fillPlaceable else placeables[i].takeIf { keep[i] }
                if (p != null) {
                    p.placeRelative(0, y)
                    y += p.height
                }
            }
        }
    }
}

private data class FitData(val priority: Int = 0, val fill: Boolean = false, val minHeight: Dp = 0.dp)

private class FitDataModifier(val data: FitData) : ParentDataModifier {
    override fun Density.modifyParentData(parentData: Any?): Any = data
}

/** Drop order inside [FitColumn]: higher survives longer. */
internal fun Modifier.fitPriority(priority: Int): Modifier = this.then(FitDataModifier(FitData(priority = priority)))

/**
 * The one flexible child of a [FitColumn]. [minHeight] > 0 is the height it wants at [priority]:
 * lower-priority siblings are dropped before the fill is squeezed below it.
 */
internal fun Modifier.fitFill(minHeight: Dp = 0.dp, priority: Int = FitPriority.Row): Modifier =
    this.then(FitDataModifier(FitData(priority = priority, fill = true, minHeight = minHeight)))

internal object FitPriority {
    const val Header = 100
    const val Footer = 90
    const val Overflow = 80
    const val Row = 50
    const val Extra = 20
    const val Hint = 10
}

/** How far a fit may overshoot its box: per-child dp→px rounding, never a real row. */
internal val FitSlack: Dp = 2.dp

/** How much taller than its measured height a row may grow to take up the tile's leftover space. */
private val RowMaxGrow: Dp = 16.dp

// ─── DeskFitRows ──────────────────────────────────────────────────────────────

/**
 * How many of [rowHeights] to show in [available] px (the fit decision of [DeskFitRows], pure so it is
 * unit-tested). All required rows when they fit and nothing is hidden beyond them — then the last
 * [optionalTail] rows too, as many as still fit, with no overflow line for the ones that do not;
 * otherwise as many REQUIRED rows as fit together with the overflow line of [overflowHeight].
 */
internal fun deskFitRowCount(
    rowHeights: List<Int>,
    available: Int,
    hiddenBeyond: Int,
    overflowHeight: Int,
    optionalTail: Int = 0,
): Int {
    val required = (rowHeights.size - optionalTail.coerceAtLeast(0)).coerceAtLeast(0)
    val requiredHeight = rowHeights.take(required).sum()
    if (hiddenBeyond <= 0 && requiredHeight <= available) {
        var used = requiredHeight
        var k = required
        while (k < rowHeights.size && used + rowHeights[k] <= available) {
            used += rowHeights[k]
            k++
        }
        return k
    }
    var used = overflowHeight
    var k = 0
    while (k < required && used + rowHeights[k] <= available) {
        used += rowHeights[k]
        k++
    }
    return k
}

/**
 * The rows of a list tile, as many as the tile's measured height holds (DESIGN_SPEC §3 fill rule: no
 * empty band > 24dp). The capacity is a measure-phase decision — the box comes from the grid and the
 * rows' height from the font scale — so nothing upstream counts rows. When rows are left out, the
 * last line says how many ([overflow] gets the exact hidden count of THIS layout, so it can never
 * disagree with what is drawn). Leftover space is shared out over the shown rows (each grows by at most
 * [RowMaxGrow]); a row's content must fill the height it is given (`fillMaxSize`, centred).
 *
 * Use it as the [fitFill] child of a [FitColumn]: it needs a bounded height.
 *
 * @param hiddenBeyond items the source already left out (a capped list) — always counted as hidden.
 * @param optionalTail the last rows are extras (Today's struck-through "recently done"): shown only
 *   when every other row fits, never counted as hidden.
 */
@Composable
internal fun DeskFitRows(
    count: Int,
    modifier: Modifier = Modifier,
    hiddenBeyond: Int = 0,
    optionalTail: Int = 0,
    overflow: @Composable (hidden: Int) -> Unit,
    row: @Composable (index: Int) -> Unit,
) {
    SubcomposeLayout(modifier) { constraints ->
        val width = constraints.maxWidth
        val bounded = constraints.hasBoundedHeight
        val available = if (bounded) constraints.maxHeight else Int.MAX_VALUE
        val slack = if (bounded) FitSlack.roundToPx() else 0
        val rows = (0 until count).map { i -> subcompose(FitRowSlot(i)) { row(i) } }
        // Intrinsics, not measure: each row is measured exactly once below, at its final height.
        val heights = rows.map { slot -> slot.maxOfOrNull { it.minIntrinsicHeight(width) } ?: 0 }
        val required = (count - optionalTail.coerceAtLeast(0)).coerceAtLeast(0)
        val needOverflow = hiddenBeyond > 0 || heights.take(required).sum() > available + slack
        val probeHeight = if (needOverflow) {
            // Measured at the largest count it can show: the widest number, the tallest line.
            subcompose(FitOverflowProbe) { overflow(required + hiddenBeyond) }.maxOfOrNull { it.minIntrinsicHeight(width) } ?: 0
        } else {
            0
        }
        val shown = deskFitRowCount(heights, available + slack, hiddenBeyond, probeHeight, optionalTail)
        val hidden = (required - shown).coerceAtLeast(0) + hiddenBeyond
        val overflowPlaceables = if (hidden > 0) {
            subcompose(FitOverflowSlot) { overflow(hidden) }.map { it.measure(Constraints(minWidth = width, maxWidth = width)) }
        } else {
            emptyList()
        }
        val overflowHeight = overflowPlaceables.maxOfOrNull { it.height } ?: 0
        val used = heights.take(shown).sum() + overflowHeight
        val grow = if (shown > 0 && bounded) ((available - used) / shown).coerceIn(0, RowMaxGrow.roundToPx()) else 0
        val placed = (0 until shown).map { i ->
            rows[i].map { it.measure(Constraints.fixed(width, heights[i] + grow)) }
        }
        val height = if (bounded) available else used + grow * shown
        layout(width, height) {
            var y = 0
            placed.forEach { slot ->
                slot.forEach { it.placeRelative(0, y) }
                y += slot.maxOfOrNull { it.height } ?: 0
            }
            overflowPlaceables.forEach { it.placeRelative(0, y) }
        }
    }
}

private data class FitRowSlot(val index: Int)
private object FitOverflowProbe
private object FitOverflowSlot

/**
 * "+3 more" under the rows of a list tile: `bodyMedium` onSurfaceVariant, aligned with the row titles
 * ([start]). Not a target of its own — the tile header opens the full list.
 */
@Composable
internal fun DeskOverflowLine(text: String, modifier: Modifier = Modifier, start: Dp = 16.dp) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.fillMaxWidth().padding(start = start, end = 16.dp, top = 4.dp, bottom = 8.dp),
    )
}

/** A fixed vertical gap that is the first thing to go. */
@Composable
internal fun FitGap(height: Dp, priority: Int = FitPriority.Hint) {
    Spacer(Modifier.fitPriority(priority).fillMaxWidth().heightIn(min = height, max = height))
}
