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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppRoundCheckbox
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppAccentColors
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDeskColors
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDeskShapes
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapeTokens

/** True while the tile is drawn inside Edit Home: rows go inert and the header status gives way to ⋮. */
internal val LocalDeskTileEditing = compositionLocalOf { false }

/** The tile container: white tile, 1dp warm border, no shadow (DESIGN_SPEC R4.1). */
@Composable
internal fun DeskTileSurface(
    modifier: Modifier = Modifier,
    shape: Shape = AppDeskShapes.Tile,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(AppDeskColors.tile())
            .border(1.dp, AppDeskColors.tileBorder(), shape),
    ) {
        // Not a Surface: provide the content colour, or un-coloured text is black in dark theme.
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.material3.LocalContentColor provides MaterialTheme.colorScheme.onSurface,
            content = content,
        )
    }
}

// ─── R4 type scale of a tile (DESIGN_SPEC R4.3) ─────────────────────────────────

/** Tile title: 15sp SemiBold `onSurface`. */
@Composable
internal fun deskTitleStyle(): TextStyle = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold)

/** Row title: 16sp Medium. */
@Composable
internal fun deskRowTitleStyle(): TextStyle = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium)

/** A row title that leads its tile (reminder title, empty-state title, "All 9 done"): 16sp SemiBold. */
@Composable
internal fun deskRowTitleStrongStyle(): TextStyle = deskRowTitleStyle().copy(fontWeight = FontWeight.SemiBold)

/** The coloured relative time beside a reminder's time ("In 25 min"): 12sp Bold. */
@Composable
internal fun deskWhenStyle(): TextStyle = deskMetaStyle().copy(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold)

/** Meta line: 13sp. */
@Composable
internal fun deskMetaStyle(): TextStyle = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp)

/** Row time and status numbers: 14sp SemiBold, tabular. */
@Composable
internal fun deskNumberStyle(): TextStyle =
    MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum")

/** A hero value: Bold, tabular, [size]. */
@Composable
internal fun deskHeroStyle(size: TextUnit): TextStyle =
    MaterialTheme.typography.displaySmall.copy(fontSize = size, lineHeight = size * 1.12f, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum")

/** The accent plate behind a header icon: tint ground, accent icon (R4.3). */
@Composable
internal fun DeskIconPlate(icon: ImageVector, accent: AppAccentColors, size: Dp = 32.dp, iconSize: Dp = 18.dp) {
    Box(
        Modifier.size(size).background(accent.tint, AppDeskShapes.IconPlate),
        contentAlignment = Alignment.Center,
    ) {
        // The icon takes the accent's TEXT tone, as on the approved canvas: the ink alone is under
        // 3:1 on its own tint for peach and amber.
        Icon(icon, contentDescription = null, tint = accent.text, modifier = Modifier.size(iconSize))
    }
}

/**
 * A 12sp SemiBold pill: tint ground + accent text, or [solid] (accent ground + its on-colour).
 * [maxLines] > 1 is for a status chip that must never ellipsize: it wraps instead (the pill becomes a
 * rounded block — [AppDeskShapes.Control] radius, so two lines do not turn into a stadium).
 */
@Composable
internal fun DeskChip(text: String, accent: AppAccentColors, modifier: Modifier = Modifier, solid: Boolean = false, maxLines: Int = 1) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = if (solid) FontWeight.Bold else FontWeight.SemiBold),
        color = if (solid) accent.onText else accent.text,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .background(if (solid) accent.text else accent.tint, if (maxLines > 1) AppDeskShapes.Control else AppShapeTokens.Pill)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

/**
 * The plate + status chip of a header (the Square reminder): the chip is the fact, the plate is
 * decoration. Both when they fit; otherwise the plate goes and the chip takes the whole width; a chip
 * wider than even that wraps (never an ellipsis on a status). Measured, so it holds in every locale
 * and font scale without a per-language width guess.
 */
@Composable
internal fun DeskPlateAndStatus(plate: @Composable () -> Unit, status: (@Composable () -> Unit)?, modifier: Modifier = Modifier, gap: Dp = 8.dp) {
    Layout(
        content = {
            Box(Modifier.layoutId("plate")) { plate() }
            if (status != null) Box(Modifier.layoutId("status")) { status() }
        },
        modifier = modifier,
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val plate = measurables.first { it.layoutId == "plate" }.measure(loose)
        val status = measurables.firstOrNull { it.layoutId == "status" }?.measure(loose)
        val gapPx = gap.roundToPx()
        val showPlate = status == null || plate.width + gapPx + status.width <= width
        val height = maxOf(if (showPlate) plate.height else 0, status?.height ?: 0)
        layout(width, height) {
            if (showPlate) plate.placeRelative(0, (height - plate.height) / 2)
            // Alone, the chip takes the plate's place at the start rather than floating at the end.
            status?.placeRelative(if (showPlate) width - status.width else 0, (height - status.height) / 2)
        }
    }
}

/**
 * Plate · title · status of a narrow header, measured: all three when they fit whole; otherwise the
 * plate (decoration) yields first, then the status — which is never left as a lone "…". The title
 * ellipsizes only when it does not fit even alone. The status is measured on every pass, shown or not.
 */
@Composable
internal fun DeskHeaderFit(
    plate: @Composable () -> Unit,
    title: @Composable () -> Unit,
    status: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
    plateGap: Dp = 10.dp,
    statusGap: Dp = 12.dp,
) {
    Layout(
        content = {
            Box(Modifier.layoutId(HeaderPlate)) { plate() }
            Box(Modifier.layoutId(HeaderTitle)) { title() }
            if (status != null) Box(Modifier.layoutId(HeaderStatus)) { status() }
        },
        modifier = modifier,
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val plateP = measurables.first { it.layoutId == HeaderPlate }.measure(loose)
        val titleM = measurables.first { it.layoutId == HeaderTitle }
        val statusM = measurables.firstOrNull { it.layoutId == HeaderStatus }
        val titleNeed = titleM.maxIntrinsicWidth(constraints.maxHeight)
        val statusNeed = statusM?.maxIntrinsicWidth(constraints.maxHeight) ?: 0
        val plateW = plateP.width + plateGap.roundToPx()
        val statusW = if (statusNeed > 0) statusNeed + statusGap.roundToPx() else 0
        val (showPlate, showStatus) = when {
            plateW + titleNeed + statusW <= width -> true to true
            titleNeed + statusW <= width -> false to true
            plateW + titleNeed <= width -> true to false
            else -> false to false
        }
        val statusP = statusM?.measure(loose.copy(maxWidth = statusNeed.coerceAtMost(width)))
        val titleMax = (width - (if (showPlate) plateW else 0) - (if (showStatus) statusW else 0)).coerceAtLeast(0)
        val titleP = titleM.measure(loose.copy(maxWidth = titleMax))
        val height = maxOf(titleP.height, if (showPlate) plateP.height else 0, if (showStatus) statusP?.height ?: 0 else 0)
            .coerceIn(constraints.minHeight, constraints.maxHeight)
        layout(width, height) {
            var x = 0
            if (showPlate) {
                plateP.placeRelative(0, (height - plateP.height) / 2)
                x = plateW
            }
            titleP.placeRelative(x, (height - titleP.height) / 2)
            if (showStatus && statusP != null) statusP.placeRelative(width - statusP.width, (height - statusP.height) / 2)
        }
    }
}

/**
 * A row title with its trailing flag and list chip (Today rows). The chip is the expendable part: it
 * shows only when the title fits WHOLE beside the flag and the chip; otherwise it drops and the title
 * gets the room — a row never truncates the title and the chip at once ("Submit lab rep… · Biol…").
 */
@Composable
private fun DeskTitleWithChip(title: @Composable () -> Unit, flag: (@Composable () -> Unit)?, chip: (@Composable () -> Unit)?, modifier: Modifier = Modifier) {
    Layout(
        content = {
            Box(Modifier.layoutId("title")) { title() }
            if (flag != null) Box(Modifier.layoutId("flag")) { flag() }
            if (chip != null) Box(Modifier.layoutId("chip")) { chip() }
        },
        modifier = modifier,
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val titleM = measurables.first { it.layoutId == "title" }
        val flag = measurables.firstOrNull { it.layoutId == "flag" }?.measure(loose)
        val chipFull = measurables.firstOrNull { it.layoutId == "chip" }?.measure(loose)
        val flagW = flag?.width ?: 0
        val titleNeeds = titleM.maxIntrinsicWidth(constraints.maxHeight)
        val chip = chipFull?.takeIf { titleNeeds + flagW + it.width <= width }
        val titleMax = (width - flagW - (chip?.width ?: 0)).coerceAtLeast(0)
        val titleP = titleM.measure(loose.copy(maxWidth = titleMax))
        val height = maxOf(titleP.height, flag?.height ?: 0, chip?.height ?: 0)
        layout(width, height) {
            titleP.placeRelative(0, (height - titleP.height) / 2)
            // Flag and chip sit together at the end of the title block, beside the time column.
            val chipW = chip?.width ?: 0
            flag?.placeRelative(width - chipW - flagW, (height - flag.height) / 2)
            chip?.placeRelative(width - chipW, (height - chip.height) / 2)
        }
    }
}

/**
 * The tile header (R4.3): [icon] on a 32dp accent plate when the tile has an [accent] · title 15sp
 * SemiBold `onSurface` · spacer · ONE status element. In edit mode the status slot is left free for the
 * tile's ⋮ (drawn by the grid wrapper).
 */
@Composable
internal fun DeskQuietHeader(
    icon: ImageVector?,
    title: String,
    modifier: Modifier = Modifier,
    accent: AppAccentColors? = null,
    titleMaxLines: Int = 1,
    status: (@Composable RowScope.() -> Unit)? = null,
) {
    val editing = LocalDeskTileEditing.current
    val showStatus = status != null && !editing
    // The title is the fact, the plate decoration: on a narrow tile at a large font scale ("Next re…" on
    // a 2-column tile at 1.3×) the plate yields its 42dp when that is what lets the title fit whole.
    // Measured, so it holds in every locale and font scale without a per-language width guess.
    Layout(
        content = {
            if (icon != null && accent != null) Box(Modifier.layoutId(HeaderPlate)) { DeskIconPlate(icon, accent) }
            Text(
                text = title,
                style = deskTitleStyle(),
                color = MaterialTheme.colorScheme.onSurface,
                // A 2-column tile names itself in two lines rather than "New checklis…" (QA 2026-12-10).
                maxLines = titleMaxLines,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.layoutId(HeaderTitle),
            )
            if (showStatus) Row(Modifier.layoutId(HeaderStatus), verticalAlignment = Alignment.CenterVertically) { status!!.invoke(this) }
        },
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 24.dp)
            .padding(end = if (editing) 32.dp else 0.dp),
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val titleM = measurables.first { it.layoutId == HeaderTitle }
        val statusP = measurables.firstOrNull { it.layoutId == HeaderStatus }?.measure(loose)
        val statusW = statusP?.let { it.width + 8.dp.roundToPx() } ?: 0
        val plateM = measurables.firstOrNull { it.layoutId == HeaderPlate }
        val plateP = plateM?.measure(loose)
        val plateW = plateP?.let { it.width + 10.dp.roundToPx() } ?: 0
        val titleNeed = titleM.maxIntrinsicWidth(constraints.maxHeight)
        val showPlate = plateP != null && !(titleNeed + plateW + statusW > width && titleNeed + statusW <= width)
        val titleMax = (width - statusW - (if (showPlate) plateW else 0)).coerceAtLeast(0)
        val titleP = titleM.measure(loose.copy(maxWidth = titleMax))
        val height = maxOf(titleP.height, statusP?.height ?: 0, if (showPlate) plateP!!.height else 0)
            .coerceIn(constraints.minHeight, constraints.maxHeight)
        layout(width, height) {
            var x = 0
            if (showPlate) {
                plateP!!.placeRelative(0, (height - plateP.height) / 2)
                x = plateW
            }
            titleP.placeRelative(x, (height - titleP.height) / 2)
            statusP?.placeRelative(width - statusP.width, (height - statusP.height) / 2)
        }
    }
}

private const val HeaderPlate = "plate"
private const val HeaderTitle = "title"
private const val HeaderStatus = "status"

/** A tabular status number such as "6/9": meta by default, the widget's accent when it is the status. */
@Composable
internal fun DeskStatusText(text: String, color: Color = AppDeskColors.tileMeta(), bold: Boolean = false) {
    Text(
        text = text,
        style = deskNumberStyle().copy(fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold),
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** The 48dp footer action row with its divider inset 16dp (§3 anatomy); [color] = the widget accent. */
@Composable
internal fun DeskFooterAction(
    icon: ImageVector?,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    color: Color = MaterialTheme.colorScheme.onSurface,
) {
    Box(modifier.fillMaxWidth()) {
        HorizontalDivider(
            color = AppDeskColors.tileDivider(),
            modifier = Modifier.padding(horizontal = 16.dp).align(Alignment.TopStart),
        )
        val style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        // The label is the action, the icon decoration: when the label fits on one line only without the
        // icon ("Add reminder" on a 2-column tile at 1.3×), the icon yields its 34dp. A label that wraps
        // anyway keeps the icon, centred on its FIRST line — not floating between the two.
        Layout(
            content = {
                if (icon != null) Icon(icon, contentDescription = null, tint = color, modifier = Modifier.layoutId(HeaderPlate).size(22.dp))
                Text(text = label, style = style, color = color, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.layoutId(HeaderTitle))
            },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(enabled = enabled && !LocalDeskTileEditing.current, role = Role.Button, onClick = onClick)
                .padding(horizontal = 16.dp),
        ) { measurables, constraints ->
            val width = constraints.maxWidth
            val loose = constraints.copy(minWidth = 0, minHeight = 0)
            val labelM = measurables.first { it.layoutId == HeaderTitle }
            val iconP = measurables.firstOrNull { it.layoutId == HeaderPlate }?.measure(loose)
            val iconW = iconP?.let { it.width + 12.dp.roundToPx() } ?: 0
            val need = labelM.maxIntrinsicWidth(constraints.maxHeight)
            val showIcon = iconP != null && !(need + iconW > width && need <= width)
            val x = if (showIcon) iconW else 0
            val labelP = labelM.measure(loose.copy(maxWidth = (width - x).coerceAtLeast(0)))
            val height = maxOf(labelP.height, iconP?.height ?: 0).coerceIn(constraints.minHeight, constraints.maxHeight)
            val labelY = (height - labelP.height) / 2
            layout(width, height) {
                if (showIcon) {
                    val line = if (style.lineHeight.isSp) style.lineHeight.roundToPx().coerceAtMost(labelP.height) else labelP.height
                    iconP!!.placeRelative(0, labelY + (line - iconP.height) / 2)
                }
                labelP.placeRelative(x, labelY)
            }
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
    /** Fill of the ticked box — the widget's or the list's accent ink (R4.4). */
    checkedColor: Color = MaterialTheme.colorScheme.primary,
    /** Ring of the unticked box — `overdueRing` on an overdue row. */
    ringColor: Color = AppDeskColors.uncheckedRing(),
    meta: (@Composable () -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    toggleTag: String? = null,
    /** Drawn right after the title, never dropped (the priority flag). */
    titleFlag: (@Composable () -> Unit)? = null,
    /** Drawn after [titleFlag]; dropped whenever the title would not fit whole beside it. */
    titleChip: (@Composable () -> Unit)? = null,
    /** 2 on a narrow tile: "Call mom about the party" in two lines, not "Call mo…". */
    titleMaxLines: Int = 1,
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
            AppRoundCheckbox(checked = checked, important = important, checkedColor = checkedColor, uncheckedRingColor = ringColor)
            Spacer(Modifier.width(12.dp))
            androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                val titleText: @Composable () -> Unit = {
                    Text(
                        text = title,
                        style = if (struck) MaterialTheme.typography.bodyLarge else deskRowTitleStyle(),
                        color = if (struck) AppDeskColors.doneText() else MaterialTheme.colorScheme.onSurface,
                        textDecoration = if (struck) TextDecoration.LineThrough else null,
                        maxLines = titleMaxLines,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (titleFlag != null || titleChip != null) {
                    DeskTitleWithChip(titleText, titleFlag, titleChip, Modifier.fillMaxWidth())
                } else {
                    titleText()
                }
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
        color = AppDeskColors.tileDivider(),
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
 * [fitFill] takes the space left (at most one). [wrapHeight] (no fill child) sizes the column to what
 * it keeps instead of the whole bound, so a parent can centre it.
 */
@Composable
internal fun FitColumn(modifier: Modifier = Modifier, wrapHeight: Boolean = false, content: @Composable () -> Unit) {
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
        val height = when {
            wrapHeight && fillPlaceable == null -> used().coerceIn(constraints.minHeight, constraints.maxHeight)
            constraints.hasBoundedHeight -> constraints.maxHeight
            else -> used() + (fillPlaceable?.height ?: 0)
        }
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
): Int = deskFitRows(rowHeights, available, hiddenBeyond, overflowHeight, optionalTail).shown

/** What [DeskFitRows] draws: [shown] rows, then the "N more" line when [overflowLine]. */
internal data class DeskRowFit(val shown: Int, val overflowLine: Boolean)

/**
 * [deskFitRowCount] with the overflow decision. A list tile never trades its LAST row for the overflow
 * line: "4 more projects" over zero projects (a one-row-tall tile at 1.3×, owner's device) says less
 * than one project row, and the tile header already carries the count ("Projects 4", "1/3"). So when
 * the line leaves no row, the rows that fit alone are shown and the line goes.
 */
internal fun deskFitRows(
    rowHeights: List<Int>,
    available: Int,
    hiddenBeyond: Int,
    overflowHeight: Int,
    optionalTail: Int = 0,
): DeskRowFit {
    val required = (rowHeights.size - optionalTail.coerceAtLeast(0)).coerceAtLeast(0)
    val requiredHeight = rowHeights.take(required).sum()
    if (hiddenBeyond <= 0 && requiredHeight <= available) {
        var used = requiredHeight
        var k = required
        while (k < rowHeights.size && used + rowHeights[k] <= available) {
            used += rowHeights[k]
            k++
        }
        return DeskRowFit(k, overflowLine = false)
    }
    fun fill(start: Int): Int {
        var used = start
        var k = 0
        while (k < required && used + rowHeights[k] <= available) {
            used += rowHeights[k]
            k++
        }
        return k
    }
    val withLine = fill(overflowHeight)
    if (withLine == 0) {
        val alone = fill(0)
        if (alone > 0) return DeskRowFit(alone, overflowLine = false)
    }
    return DeskRowFit(withLine, overflowLine = required - withLine + hiddenBeyond > 0)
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
 * @param centerLeftover the height the grown rows still leave is split above and below them instead of
 *   left as one band under the last row (a short list in a tall tile).
 */
@Composable
internal fun DeskFitRows(
    count: Int,
    modifier: Modifier = Modifier,
    hiddenBeyond: Int = 0,
    optionalTail: Int = 0,
    centerLeftover: Boolean = false,
    overflow: @Composable (hidden: Int) -> Unit,
    row: @Composable (index: Int) -> Unit,
) {
    // A row slot outlives its row by one frame: when the list shrinks (a row ticked off), the new [row]
    // lambda recomposes EVERY slot it was composed into — the one past the new end too — before this
    // layout measures again and drops it. A slot therefore renders only while its index is in range,
    // read from state so the stale slot sees the new count (LazyLayout guards its item slots the same way).
    val liveCount = rememberUpdatedState(count)
    // Under animateBounds (Edit Home resize) the tile is measured twice a frame: the lookahead pass at
    // its target size, the approach pass at the animated one. Which rows show is decided ONCE, in the
    // lookahead pass, and the approach pass lays out that same set: a row the target leaves out was never
    // measured in lookahead, and placing it in approach fails ("LookaheadDelegate has not been measured")
    // or, on device, re-requests the lookahead every pass — the Large → Square resize ANR (2026-12-10).
    // A plain field, not state: it is written in measure and must not invalidate anything.
    val lookahead = remember { FitRowsLookahead() }
    SubcomposeLayout(modifier) { constraints ->
        val width = constraints.maxWidth
        val bounded = constraints.hasBoundedHeight
        val available = if (bounded) constraints.maxHeight else Int.MAX_VALUE
        val slack = if (bounded) FitSlack.roundToPx() else 0
        val rows = (0 until count).map { i -> subcompose(FitRowSlot(i)) { if (i < liveCount.value) row(i) } }
        // Intrinsics, not measure: each row is measured exactly once below, at its final height.
        val heights = rows.map { slot -> slot.maxOfOrNull { it.minIntrinsicHeight(width) } ?: 0 }
        val required = (count - optionalTail.coerceAtLeast(0)).coerceAtLeast(0)
        val target = lookahead.fit?.takeIf { !isLookingAhead && lookahead.count == count }
        val fit = target ?: run {
            val needOverflow = hiddenBeyond > 0 || heights.take(required).sum() > available + slack
            val probeHeight = if (needOverflow) {
                // Measured at the largest count it can show: the widest number, the tallest line.
                // Measured as well as asked (never placed), like the hidden rows below: a child whose
                // intrinsics this layout reads must not be left with a remeasure pending.
                subcompose(FitOverflowProbe) { overflow(required + hiddenBeyond) }
                    .maxOfOrNull { probe ->
                        val h = probe.minIntrinsicHeight(width)
                        probe.measure(Constraints(minWidth = width, maxWidth = width))
                        h
                    } ?: 0
            } else {
                0
            }
            deskFitRows(heights, available + slack, hiddenBeyond, probeHeight, optionalTail)
        }
        if (isLookingAhead) {
            lookahead.fit = fit
            lookahead.count = count
        }
        val shown = fit.shown.coerceAtMost(count)
        val hidden = (required - shown).coerceAtLeast(0) + hiddenBeyond
        val overflowPlaceables = if (fit.overflowLine && hidden > 0) {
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
        // The rows left out are measured too — never placed. A row measured on an earlier pass (Projects
        // at Large shows all 3) and only asked for intrinsics now (Square shows 1) stays "remeasure
        // pending" in the lookahead pass; its parent uses its intrinsics, so every pass hands the pending
        // remeasure back to this layout, which again does not measure the row: the lookahead loops forever
        // inside one measureAndLayout — the Edit Home Projects Large → Square ANR (device repro 2026-12-10:
        // lookahead re-ran at the same 481×499 tens of thousands of times; measuring the rest stops it).
        (shown until count).forEach { i -> rows[i].forEach { it.measure(Constraints.fixed(width, heights[i])) } }
        val height = if (bounded) available else used + grow * shown
        // Height the capped rows cannot take: split above and below them, not one band under the last row.
        val top = if (centerLeftover && bounded) ((height - used - grow * shown) / 2).coerceAtLeast(0) else 0
        layout(width, height) {
            var y = top
            placed.forEach { slot ->
                slot.forEach { it.placeRelative(0, y) }
                y += slot.maxOfOrNull { it.height } ?: 0
            }
            overflowPlaceables.forEach { it.placeRelative(0, y) }
        }
    }
}

/** The lookahead pass's row decision, reused by the approach pass of the same layout (see [DeskFitRows]). */
private class FitRowsLookahead {
    var fit: DeskRowFit? = null
    var count: Int = -1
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
        color = AppDeskColors.tileMeta(),
        // Two lines on a narrow tile ("2 more projects" at 1.3×), not "2 more proje…": the fit measures it.
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.fillMaxWidth().padding(start = start, end = 16.dp, top = 4.dp, bottom = 8.dp),
    )
}

/** A fixed vertical gap that is the first thing to go. */
@Composable
internal fun FitGap(height: Dp, priority: Int = FitPriority.Hint) {
    Spacer(Modifier.fitPriority(priority).fillMaxWidth().heightIn(min = height, max = height))
}
