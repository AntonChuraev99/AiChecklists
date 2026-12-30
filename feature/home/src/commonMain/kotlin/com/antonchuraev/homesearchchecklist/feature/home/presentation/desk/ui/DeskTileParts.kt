package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import aichecklists.core.designsystem.generated.resources.*
import aichecklists.core.designsystem.generated.resources.item_priority_action
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.ParentDataModifier
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDeskShapes
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppMotion
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTileColors
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTilePalette
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.stringResource

/** True while the tile is drawn inside Edit Home: it goes inert and leaves its top end to the ⋮. */
internal val LocalDeskTileEditing = compositionLocalOf { false }

/**
 * Whether the tile's page shows now. The desk stays composed under the list and takes its data there: what
 * changes unseen must not ask for frames, it is simply so when the desk comes back.
 *
 * Asked anew when the caller recomposes, that is with its new data; the page's coming and going does not
 * recompose the caller.
 */
@Composable
internal fun isTileShown(): Boolean = LocalLifecycleOwner.current.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)

// ─── Field and text ─────────────────────────────────────────────────────────

/** A tile: one saturated field, no border, no shadow. */
@Composable
internal fun DeskTileField(colors: AppTileColors, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.clip(AppDeskShapes.Tile).background(colors.ground)) {
        // Not a Surface: provide the content colour, or un-coloured text and ripples are black on the field.
        CompositionLocalProvider(LocalContentColor provides AppTilePalette.Ink) { content() }
    }
}

/** A tile's text: [size], tabular digits, lines 1.25 apart with nothing trimmed — the canvas's metrics. */
@Composable
internal fun deskText(size: TextUnit, weight: FontWeight = FontWeight.Medium, lineHeight: Float = 1.25f): TextStyle =
    MaterialTheme.typography.bodyMedium.copy(
        fontSize = size,
        lineHeight = size * lineHeight,
        fontWeight = weight,
        letterSpacing = 0.sp,
        fontFeatureSettings = "tnum",
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    )

/** [size] sp that stops growing at [max]× — text whose box the grid fixes. */
@Composable
internal fun deskCappedSp(size: Float, max: Float = PhraseMaxScale): TextUnit {
    val scale = LocalDensity.current.fontScale
    return (size * minOf(scale, max) / scale).sp
}

private const val PhraseMaxScale = 1.15f

/** How far the text of a two-row and of a one-row tile grows; past it the box, fixed by the grid, is the limit. */
internal const val DeskTallScale = 1.5f
internal const val DeskLowScale = 1.3f

/** The smallest a Square's phrase gets: the size its 14sp header has at [DeskLowScale], to a fraction of an sp. */
internal const val SquarePhraseMin = 15.7f

/**
 * The one big phrase of a tile ("4 left", "All clear"): Bold, one line, as large as [size] and as small
 * as its width demands — a long translation shrinks before it is cut. [min] is the smallest it gets;
 * with [maxLines] over one it then wraps between words instead of losing its end.
 */
@Composable
internal fun DeskPhrase(
    text: String,
    size: Float,
    modifier: Modifier = Modifier,
    color: Color = AppTilePalette.Ink,
    min: Float = size * 0.55f,
    maxLines: Int = 1,
) {
    val max = deskCappedSp(size)
    val floor = deskCappedSp(min)
    BasicText(
        text = text,
        style = deskText(max, FontWeight.Bold, lineHeight = 1.18f).copy(color = color, letterSpacing = (-0.3).sp, lineHeight = 1.18.em),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        autoSize = if (maxLines == 1) {
            TextAutoSize.StepBased(minFontSize = floor, maxFontSize = max, stepSize = 0.5.sp)
        } else {
            remember(max, floor) { OneLineThenWords(max, floor.value / max.value) }
        },
        modifier = modifier,
    )
}

/** One line that gets smaller before it loses its end: a fixed label in a box the grid fixes. */
@Composable
internal fun DeskShrinkText(text: String, size: TextUnit, color: Color, modifier: Modifier = Modifier, weight: FontWeight = FontWeight.Medium) {
    BasicText(
        text = text,
        style = deskText(size, weight).copy(color = color),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        autoSize = TextAutoSize.StepBased(minFontSize = size * 0.68f, maxFontSize = size, stepSize = 0.5.sp),
        modifier = modifier,
    )
}

/**
 * A phrase over up to [maxLines] lines that gets smaller until every word stands whole and nothing is cut:
 * an invitation or a message beside an object, in a box the grid fixes.
 */
@Composable
internal fun DeskWordPhrase(text: String, size: Float, maxLines: Int, modifier: Modifier = Modifier, lineHeight: Float = 1.18f) {
    val max = deskCappedSp(size)
    BasicText(
        text = text,
        style = deskText(max, FontWeight.Bold).copy(color = AppTilePalette.Ink, letterSpacing = (-0.3).sp, lineHeight = lineHeight.em),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        autoSize = remember(max) { WholeWords(max) },
        modifier = modifier,
    )
}

/** One line at the largest size down to [floor] of [max]; past it, whole words over the lines allowed. */
private data class OneLineThenWords(val max: TextUnit, val floor: Float) : TextAutoSize {
    private val words = WholeWords(max)

    override fun TextAutoSizeLayoutScope.getFontSize(constraints: Constraints, text: AnnotatedString): TextUnit {
        var share = 1f
        while (share >= floor) {
            val layout = performLayout(constraints, text, max * share)
            if (layout.lineCount == 1 && !layout.hasVisualOverflow) return max * share
            share -= 0.02f
        }
        return with(words) { getFontSize(constraints, text) }
    }
}

/** The largest size, down to [floor] of [max], at which no word is broken and, unless [mayCut], no line is cut. */
private data class WholeWords(val max: TextUnit, val floor: Float = 0.5f, val mayCut: Boolean = false) : TextAutoSize {
    override fun TextAutoSizeLayoutScope.getFontSize(constraints: Constraints, text: AnnotatedString): TextUnit {
        var share = 1f
        while (share > floor) {
            val layout = performLayout(constraints, text, max * share)
            val broken = (0 until layout.lineCount - 1).any { line ->
                val end = layout.getLineEnd(line)
                end in 1 until text.length && !text[end - 1].isWhitespace() && !text[end].isWhitespace() && text[end - 1] != '-'
            }
            if (!broken && (mayCut || !layout.hasVisualOverflow && !layout.isLineEllipsized(layout.lineCount - 1))) break
            share -= 0.04f
        }
        return max * share
    }
}

/** A quiet line on the field: "3 of 7 done", "this week". */
@Composable
internal fun DeskCaption(text: String, colors: AppTileColors, modifier: Modifier = Modifier, size: Float = 13.5f, maxLines: Int = 1) {
    DeskWordSafeText(text, deskText(size.sp), maxLines, modifier, colors.soft)
}

/**
 * The quiet label over a tile's phrase: an 18dp line icon and the tile's name in the soft tone. The icon
 * yields first when the name does not fit beside it. In Edit Home the end is left free for the ⋮, unless
 * the header stands in a column of its own that the ⋮ does not reach ([underMenu] = false).
 */
@Composable
internal fun DeskQuietHeader(
    icon: ImageVector?,
    title: String,
    modifier: Modifier = Modifier,
    colors: AppTileColors = AppTilePalette.Graphite,
    titleMaxLines: Int = 1,
    underMenu: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
) {
    val editing = LocalDeskTileEditing.current
    Layout(
        content = {
            if (icon != null) Icon(icon, contentDescription = null, tint = colors.soft, modifier = Modifier.layoutId(HeaderIcon).size(18.dp))
            DeskWordSafeText(title, deskText(14.sp), titleMaxLines, Modifier.layoutId(HeaderTitle), colors.soft)
            if (trailing != null && !editing) Box(Modifier.layoutId(HeaderTrailing)) { trailing() }
        },
        modifier = modifier.fillMaxWidth().padding(end = if (editing && underMenu) 32.dp else 0.dp),
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val titleM = measurables.first { it.layoutId == HeaderTitle }
        val iconP = measurables.firstOrNull { it.layoutId == HeaderIcon }?.measure(loose)
        val trailingP = measurables.firstOrNull { it.layoutId == HeaderTrailing }?.measure(loose)
        val iconW = iconP?.let { it.width + 7.dp.roundToPx() } ?: 0
        val trailingW = trailingP?.let { it.width + 8.dp.roundToPx() } ?: 0
        val need = titleM.maxIntrinsicWidth(constraints.maxHeight)
        val word = titleM.minIntrinsicWidth(constraints.maxHeight)
        val showTrailing = trailingP != null && iconW + minOf(need, word * 2) + trailingW <= width
        val room = width - if (showTrailing) trailingW else 0
        val showIcon = iconP != null && need + iconW <= room || iconP != null && need > room && word + iconW <= room
        val titleP = titleM.measure(loose.copy(maxWidth = (room - if (showIcon) iconW else 0).coerceAtLeast(0)))
        val height = maxOf(titleP.height, if (showIcon) iconP!!.height else 0, if (showTrailing) trailingP!!.height else 0)
            .coerceIn(constraints.minHeight, constraints.maxHeight)
        layout(width, height) {
            if (showIcon) iconP!!.placeRelative(0, (height - iconP.height) / 2)
            titleP.placeRelative(if (showIcon) iconW else 0, (height - titleP.height) / 2)
            if (showTrailing) trailingP!!.placeRelative(width - trailingP.width, (height - trailingP.height) / 2)
        }
    }
}

private const val HeaderIcon = "icon"
private const val HeaderTitle = "title"
private const val HeaderTrailing = "trailing"

// ─── Buttons ────────────────────────────────────────────────────────────────

/**
 * The tile's one action: a 40dp cream pill in a 48dp target. The icon yields before the label is cut.
 * [description] names the object ("Mark Call the dentist done"); null = the label says it all.
 */
@Composable
internal fun DeskPill(
    label: String,
    icon: ImageVector,
    colors: AppTileColors,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    fill: Boolean = true,
    /** Drawn when [label] does not fit whole; a screen reader always gets [label]. */
    shortLabel: String? = null,
) {
    val spoken = description ?: label.takeIf { shortLabel != null }
    val source = remember { MutableInteractionSource() }
    Box(
        modifier
            .then(if (fill) Modifier.fillMaxWidth() else Modifier)
            .heightIn(min = 48.dp)
            .clickable(interactionSource = source, indication = null, enabled = !LocalDeskTileEditing.current, role = Role.Button, onClick = onClick)
            .then(
                if (spoken != null) {
                    Modifier.clearAndSetSemantics {
                        contentDescription = spoken
                        role = Role.Button
                    }
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides colors.onPaper) {
            Layout(
                content = {
                    Icon(icon, null, tint = colors.onPaper, modifier = Modifier.size(18.dp))
                    listOfNotNull(label, shortLabel).forEach {
                        Text(it, style = deskText(15.sp, FontWeight.SemiBold), color = colors.onPaper, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                },
                modifier = Modifier
                    .then(if (fill) Modifier.fillMaxWidth() else Modifier)
                    .heightIn(min = 40.dp)
                    .clip(CircleShape)
                    .background(AppTilePalette.Paper)
                    .indication(source, ripple())
                    .padding(horizontal = if (fill) 10.dp else 16.dp),
            ) { measurables, constraints ->
                val gap = 7.dp.roundToPx()
                val loose = constraints.copy(minWidth = 0, minHeight = 0)
                val iconP = measurables[0].measure(loose)
                val texts = measurables.drop(1)
                val pick = texts.indexOfFirst { it.maxIntrinsicWidth(Constraints.Infinity) <= constraints.maxWidth }.let { if (it < 0) texts.lastIndex else it }
                val withIcon = iconP.width + gap + texts[pick].maxIntrinsicWidth(Constraints.Infinity) <= constraints.maxWidth
                val lead = if (withIcon) iconP.width + gap else 0
                // Both forms are measured: another pass of an Edit Home resize may pick the other one.
                val labelP = texts.map { it.measure(loose.copy(maxWidth = (constraints.maxWidth - lead).coerceAtLeast(0))) }[pick]
                val w = maxOf(constraints.minWidth, lead + labelP.width)
                val h = maxOf(constraints.minHeight, labelP.height)
                layout(w, h) {
                    val x = (w - lead - labelP.width) / 2
                    if (withIcon) iconP.placeRelative(x, (h - iconP.height) / 2)
                    labelP.placeRelative(x + lead, (h - labelP.height) / 2)
                }
            }
        }
    }
}

/**
 * A round cream button of [disc], 48dp to the finger whatever its slot: the target hangs over the disc,
 * so the button takes no more room than it draws.
 */
@Composable
internal fun DeskRoundButton(
    icon: ImageVector,
    description: String,
    colors: AppTileColors,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    disc: Dp = 44.dp,
    ground: Color = AppTilePalette.Paper,
    tint: Color = colors.onPaper,
) {
    val source = remember { MutableInteractionSource() }
    Box(
        modifier
            .layout { m, _ ->
                val target = maxOf(48.dp, disc).roundToPx()
                val slot = disc.roundToPx()
                val p = m.measure(Constraints.fixed(target, target))
                layout(slot, slot) { p.placeRelative((slot - target) / 2, (slot - target) / 2) }
            }
            .clickable(interactionSource = source, indication = null, enabled = !LocalDeskTileEditing.current, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides tint) {
            Box(
                Modifier.size(disc).clip(CircleShape).background(ground).indication(source, ripple()),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, null, tint = tint, modifier = Modifier.size(disc / 2)) }
        }
    }
}

// ─── Rows ───────────────────────────────────────────────────────────────────

/**
 * The round check of a row: on the field or on paper, coral when overdue; the tick grows in. The [nearest]
 * task's ring is the sun's colour as on the arc, on the field only: on paper it is under 3:1.
 */
@Composable
internal fun DeskCheck(colors: AppTileColors, checked: Boolean, late: Boolean, onField: Boolean, modifier: Modifier = Modifier, nearest: Boolean = false) {
    val still = LocalReducedMotion.current || !isTileShown()
    val on = animateFloatAsState(if (checked) 1f else 0f, if (still) snap() else AppMotion.spatialFast)
    val ring = when {
        late -> AppTilePalette.Alert
        nearest && onField -> AppTilePalette.Sun
        onField -> colors.soft
        else -> colors.onPaperSoft
    }
    val fill = if (onField) colors.mark else colors.tick
    val tick = if (onField) colors.box else AppTilePalette.Paper
    Canvas(modifier.size(22.dp)) {
        val u = density
        val p = on.value
        if (p < 1f) drawCircle(ring, 9.8f * u, style = Stroke(2f * u))
        if (p > 0f) {
            drawCircle(fill, 11f * u * p.coerceAtMost(1.1f))
            val path = Path().apply {
                moveTo(6.3f * u, 11.4f * u)
                lineTo(9.5f * u, 14.5f * u)
                lineTo(15.5f * u, 8.3f * u)
            }
            drawPath(path, tick, p.coerceIn(0f, 1f), Stroke(2.2f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

/**
 * One task inside a tile with the project-wide 30/70 split (rule `ui-card-patterns`): the start 30%
 * (never under 48dp) toggles, the rest opens the item. No long press on rows — it belongs to the tile.
 * In Edit Home the row is inert.
 *
 * @param sub second line; its first variant that fits is drawn, an empty one draws nothing.
 * @param end the same choice at the row's end ("Health · 14:30", then "14:30").
 * @param onField on the tile's own colour rather than on paper.
 * @param over a quiet line above the title; its first variant that fits is drawn.
 */
@Composable
internal fun DeskTaskRow(
    title: String,
    colors: AppTileColors,
    checked: Boolean,
    onToggle: (() -> Unit)?,
    onOpen: (() -> Unit)?,
    modifier: Modifier = Modifier,
    sub: List<String> = emptyList(),
    end: List<String> = emptyList(),
    late: Boolean = false,
    important: Boolean = false,
    onField: Boolean = false,
    minHeight: Dp = DeskRowMin,
    titleMaxLines: Int = 1,
    toggleTag: String? = null,
    highlighted: Boolean = false,
    horizontalPadding: Dp = 12.dp,
    over: List<String> = emptyList(),
    nearest: Boolean = false,
) {
    val editing = LocalDeskTileEditing.current
    // What a screen reader says for the circle: "Mark Olive oil done", or the name of a ticked item.
    val toggleDescription = if (checked) title else stringResource(Res.string.desk_reminder_done_a11y, title)
    // The zones below cover these words, so the second one says them.
    val importantWord = stringResource(Res.string.item_priority_action).takeIf { important && !checked }
    val spoken = listOfNotNull(title, over.firstOrNull(), sub.firstOrNull(), end.firstOrNull(), importantWord)
        .filter { it.isNotBlank() }
        .joinToString(", ")
    val ink = if (onField) AppTilePalette.Ink else colors.onPaper
    val soft = if (onField) colors.soft else colors.onPaperSoft
    val glow = rememberHighlight(highlighted)
    Box(modifier.fillMaxWidth().heightIn(min = minHeight).drawBehind { if (glow.value > 0f) drawRect(colors.mark, alpha = glow.value * 0.45f) }) {
        Row(
            Modifier.fillMaxWidth().align(Alignment.CenterStart).padding(horizontal = horizontalPadding, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DeskCheck(colors, checked, late, onField, nearest = nearest)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                if (over.isNotEmpty()) DeskFirstFitText(over, deskText(12.5.sp), if (late) AppTilePalette.Alert else soft)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    DeskWordSafeText(
                        text = title,
                        style = deskText(14.5.sp),
                        maxLines = titleMaxLines,
                        color = if (checked) soft else ink,
                        textDecoration = if (checked) TextDecoration.LineThrough else TextDecoration.None,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (important && !checked) {
                        Icon(Icons.Outlined.Flag, null, tint = soft, modifier = Modifier.padding(start = 5.dp).size(15.dp))
                    }
                }
                if (sub.isNotEmpty()) DeskFirstFitText(sub, deskText(12.5.sp), if (late) AppTilePalette.Alert else soft)
            }
            if (end.isNotEmpty()) {
                Spacer(Modifier.width(8.dp))
                DeskFirstFitText(end, deskText(13.5.sp), if (late && !onField) AppTilePalette.Alert else soft, Modifier.widthIn(max = 132.dp))
            }
        }
        if (!editing && (onToggle != null || onOpen != null)) {
            val a = remember { MutableInteractionSource() }
            val b = remember { MutableInteractionSource() }
            Row(Modifier.matchParentSize()) {
                // widthIn first, so the 30% is coerced up to the 48dp floor.
                Box(
                    Modifier
                        .widthIn(min = 48.dp)
                        .fillMaxWidth(0.30f)
                        .fillMaxHeight()
                        .then(if (toggleTag != null) Modifier.testTag(toggleTag) else Modifier)
                        .clickable(interactionSource = a, indication = null, enabled = onToggle != null) { onToggle?.invoke() }
                        .semantics {
                            role = Role.Checkbox
                            toggleableState = ToggleableState(checked)
                            contentDescription = toggleDescription
                        },
                )
                // Without its own target the rest of the row belongs to whatever is under it.
                if (onOpen != null) {
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(interactionSource = b, indication = null) { onOpen() }
                            .semantics { contentDescription = spoken },
                    )
                }
            }
        }
    }
}

/** A row's height on a pad or a panel at 1×. */
internal val DeskRowMin: Dp = 46.dp

/** The row of an item just added from onboarding glows for 2 s, once, from when its page shows. */
@Composable
internal fun rememberHighlight(active: Boolean): State<Float> {
    val alpha = remember { Animatable(if (active) 1f else 0f) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(active) {
        if (active) {
            alpha.snapTo(1f)
            lifecycle.currentStateFlow.first { it.isAtLeast(Lifecycle.State.STARTED) }
            alpha.animateTo(0f, tween(durationMillis = 2000, easing = AppMotion.EffectsEasing))
        } else {
            alpha.snapTo(0f)
        }
    }
    return alpha.asState()
}

/** An action written on paper: "+ First item", "New round". */
@Composable
internal fun DeskPaperAction(
    icon: ImageVector,
    label: String,
    colors: AppTileColors,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    shortLabel: String? = null,
    enabled: Boolean = true,
) {
    CompositionLocalProvider(LocalContentColor provides colors.tick) {
        Row(
            modifier
                .fillMaxWidth()
                .heightIn(min = DeskRowMin)
                .clickable(enabled = enabled && !LocalDeskTileEditing.current, role = Role.Button, onClick = onClick)
                .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(icon, null, tint = colors.tick, modifier = Modifier.size(22.dp))
            DeskFirstFitText(listOfNotNull(label, shortLabel), deskText(14.5.sp, FontWeight.SemiBold), colors.tick, Modifier.weight(1f))
        }
    }
}

/** "3 more" under a pad's rows, in line with their titles; opens the list. */
@Composable
internal fun DeskPaperMore(text: String, colors: AppTileColors, onClick: () -> Unit, modifier: Modifier = Modifier) {
    CompositionLocalProvider(LocalContentColor provides colors.onPaperSoft) {
        Text(
            text,
            style = deskText(13.sp),
            color = colors.onPaperSoft,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = modifier
                .fillMaxWidth()
                .clickable(enabled = !LocalDeskTileEditing.current, role = Role.Button, onClick = onClick)
                .wrapContentHeight()
                .padding(start = 44.dp, end = 12.dp, top = 4.dp, bottom = 5.dp),
        )
    }
}

/** A ruled line of paper across the top of a row. */
internal fun Modifier.paperRule(show: Boolean = true): Modifier =
    if (!show) this else drawBehind { drawRect(AppTilePalette.PaperLine, size = Size(size.width, 1.dp.toPx())) }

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
        CompositionLocalProvider(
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
 * [fitFill] takes the space left; several share it equally. [wrapHeight] (no fill child) sizes the column to what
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
        val fills = data.indices.filter { data[it].fill }
        val fillWant = fills.sumOf { data[it].minHeight.roundToPx() }
        if (fillWant > 0 && maxH != Int.MAX_VALUE) {
            val fillPriority = fills.maxOf { data[it].priority }
            while (used() + fillWant > maxH + slack) {
                val victim = placeables.indices
                    .filter { keep[it] && placeables[it] != null && data[it].priority < fillPriority }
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
        val left = if (maxH == Int.MAX_VALUE) 0 else (maxH - used()).coerceAtLeast(0)
        val fillPlaceables = arrayOfNulls<Placeable>(measurables.size)
        fills.forEachIndexed { k, i ->
            val h = left * (k + 1) / fills.size - left * k / fills.size
            fillPlaceables[i] = measurables[i].measure(loose.copy(minHeight = h, maxHeight = h))
        }
        val height = when {
            wrapHeight && fills.isEmpty() -> used().coerceIn(constraints.minHeight, constraints.maxHeight)
            constraints.hasBoundedHeight -> constraints.maxHeight
            else -> used()
        }
        layout(constraints.maxWidth, height) {
            var y = 0
            measurables.indices.forEach { i ->
                val p = fillPlaceables[i] ?: placeables[i].takeIf { keep[i] }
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
 * A flexible child of a [FitColumn]. [minHeight] > 0 is the height it wants at [priority]:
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

/** A ruled line closer than this to the foot would double its edge. */
private val RuleClearance: Dp = 4.dp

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

/**
 * What [DeskFitRows] draws: the rows at [drawn] (ascending indices), then the "N more" line when
 * [overflowLine]. Required rows are always a prefix; an optional row that does not fit whole is skipped
 * and the smaller ones after it are still tried (R5 ladder: a two-line struck row gives way to a one-line
 * "Tomorrow" row or the add row rather than leave a band).
 */
internal data class DeskRowFit(val drawn: List<Int>, val overflowLine: Boolean, val compact: Set<Int> = emptySet()) {
    constructor(shown: Int, overflowLine: Boolean) : this(List(shown) { it }, overflowLine)

    val shown: Int get() = drawn.size
}

/**
 * [deskFitRowCount] with the overflow decision. A list tile never trades its LAST row for the overflow
 * line: "4 more projects" over zero projects (a one-row-tall tile at 1.3×, owner's device) says less
 * than one project row, and the tile header already carries the count ("Projects 4", "1/3"). So when
 * the line leaves no row, the rows that fit alone are shown and the line goes.
 *
 * [yieldsFirst] is the optional row that goes before any other: it is drawn, at its own place, only when
 * every other row is.
 */
internal fun deskFitRows(
    rowHeights: List<Int>,
    available: Int,
    hiddenBeyond: Int,
    overflowHeight: Int,
    optionalTail: Int = 0,
    compactHeights: List<Int>? = null,
    yieldsFirst: Int = -1,
): DeskRowFit {
    val required = (rowHeights.size - optionalTail.coerceAtLeast(0)).coerceAtLeast(0)
    val requiredHeight = rowHeights.take(required).sum()
    if (hiddenBeyond <= 0 && requiredHeight <= available) {
        var used = requiredHeight
        val drawn = (0 until required).toMutableList()
        for (k in required until rowHeights.size) {
            if (k != yieldsFirst && used + rowHeights[k] <= available) {
                used += rowHeights[k]
                drawn += k
            }
        }
        if (yieldsFirst in required until rowHeights.size && drawn.size == rowHeights.size - 1 && used + rowHeights[yieldsFirst] <= available) {
            drawn.add(yieldsFirst, yieldsFirst)
        }
        return DeskRowFit(drawn, overflowLine = false)
    }
    // Required rows in order; a row that does not fit at full height is drawn compact (one line, no meta —
    // R5 yield order, last resort) when that fits, before the list gives up and says "N more".
    fun fill(start: Int): DeskRowFit {
        var used = start
        val compact = mutableSetOf<Int>()
        var k = 0
        while (k < required) {
            val full = rowHeights[k]
            val small = compactHeights?.getOrNull(k)
            when {
                used + full <= available -> used += full
                small != null && used + small <= available -> {
                    used += small
                    compact += k
                }
                else -> break
            }
            k++
        }
        return DeskRowFit(List(k) { it }, overflowLine = false, compact = compact)
    }
    if (hiddenBeyond <= 0 && compactHeights != null) {
        // Compacting may let every required row fit without an overflow line.
        val all = fill(0)
        if (all.shown == required) return all
    }
    val withLine = fill(overflowHeight)
    if (withLine.shown == 0) {
        val alone = fill(0)
        if (alone.shown > 0) return alone
    }
    return withLine.copy(overflowLine = required - withLine.shown + hiddenBeyond > 0)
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
 * @param yieldsFirst the optional row that is dropped before any other one (Today's first-run hint).
 * @param centerLeftover the height the grown rows still leave is split above and below them instead of
 *   left as one band under the last row (a short list in a tall tile).
 */
@Composable
internal fun DeskFitRows(
    count: Int,
    modifier: Modifier = Modifier,
    hiddenBeyond: Int = 0,
    optionalTail: Int = 0,
    yieldsFirst: Int = -1,
    centerLeftover: Boolean = false,
    overflow: @Composable (hidden: Int) -> Unit,
    /**
     * The one-line form of a required row (title on one line with an ellipsis, no meta) — R5 yield order's
     * last resort: drawn instead of the full row when only it fits, so the tile shows one more row rather
     * than leave a band above "N more".
     */
    compactRow: (@Composable (index: Int) -> Unit)? = null,
    /**
     * Paper: rows keep their height, what is left under them stays ruled — a line every [rule] — instead
     * of the rows growing into it.
     */
    rule: Dp = Dp.Unspecified,
    /** Always on the foot, told the hidden count of this layout; replaces the overflow line. */
    footer: (@Composable (hidden: Int) -> Unit)? = null,
    row: @Composable (index: Int) -> Unit,
) {
    // A row slot outlives its row by one frame: when the list shrinks (a row ticked off), the new [row]
    // lambda recomposes EVERY slot it was composed into — the one past the new end too — before this
    // layout measures again and drops it. A slot therefore renders only while its index is in range,
    // read from state so the stale slot sees the new count (LazyLayout guards its item slots the same way).
    val liveCount = rememberUpdatedState(count)
    // The one-line form exists for the required rows only, and their number can drop while [count] stays: a
    // task ticked elsewhere moves from Today's open rows to its struck ones (emulator crash, 2026-12-21).
    val required = (count - optionalTail.coerceAtLeast(0)).coerceAtLeast(0)
    val liveRequired = rememberUpdatedState(required)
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
        // The footer keeps its height out of the rows' budget. Its probe carries the widest number.
        val footerHeight = if (footer == null) {
            0
        } else {
            subcompose(FitFooterProbe) { Box(Modifier.clearAndSetSemantics {}) { footer(count + hiddenBeyond) } }
                .maxOfOrNull { it.measure(Constraints(minWidth = width, maxWidth = width)).height } ?: 0
        }
        val available = if (bounded) (constraints.maxHeight - footerHeight).coerceAtLeast(0) else Int.MAX_VALUE
        val slack = if (bounded) FitSlack.roundToPx() else 0
        // Heights come from PROBES — the same rows with their semantics cleared, measured, never placed —
        // and only the rows the fit draws are composed for real (FitRowSlot), in their chosen form. Two live
        // copies of a row (its full and its one-line form) would put its test tag and its a11y node in the
        // tree twice; an unplaced node still sits in the semantics tree.
        val compactContent: (@Composable (Int) -> Unit)? = compactRow?.let { compose ->
            { i -> if (i < liveRequired.value) compose(i) }
        }
        val probes = (0 until count).map { i ->
            subcompose(FitProbeSlot(i)) { if (i < liveCount.value) Box(Modifier.clearAndSetSemantics {}) { row(i) } }
        }
        // Intrinsics first; the probes are measured below (a child whose intrinsics this layout reads must
        // not be left with a remeasure pending — see the lookahead note further down).
        val heights = probes.map { slot -> slot.maxOfOrNull { it.minIntrinsicHeight(width) } ?: 0 }
        val compactProbes = compactContent?.let { compose ->
            (0 until required).map { i ->
                subcompose(FitCompactProbeSlot(i)) { if (i < liveRequired.value) Box(Modifier.clearAndSetSemantics {}) { compose(i) } }
            }
        }
        val compactHeights = compactProbes?.map { slot -> slot.maxOfOrNull { it.minIntrinsicHeight(width) } ?: 0 }
        val target = lookahead.fit?.takeIf { !isLookingAhead && lookahead.count == count }
        val fit = target ?: run {
            val needOverflow = hiddenBeyond > 0 || heights.take(required).sum() > available + slack
            val probeHeight = if (needOverflow && footer == null) {
                // Measured at the largest count it can show: the widest number, the tallest line.
                // Measured as well as asked (never placed), like the hidden rows below: a child whose
                // intrinsics this layout reads must not be left with a remeasure pending.
                subcompose(FitOverflowProbe) { Box(Modifier.clearAndSetSemantics {}) { overflow(required + hiddenBeyond) } }
                    .maxOfOrNull { probe ->
                        val h = probe.minIntrinsicHeight(width)
                        probe.measure(Constraints(minWidth = width, maxWidth = width))
                        h
                    } ?: 0
            } else {
                0
            }
            deskFitRows(heights, available + slack, hiddenBeyond, probeHeight, optionalTail, compactHeights, yieldsFirst)
        }
        if (isLookingAhead) {
            lookahead.fit = fit
            lookahead.count = count
        }
        val drawn = fit.drawn.filter { it < count }
        val hidden = (required - drawn.count { it < required }).coerceAtLeast(0) + hiddenBeyond
        val overflowSlot = if (footer == null && fit.overflowLine && hidden > 0) subcompose(FitOverflowSlot) { overflow(hidden) } else emptyList()
        val overflowNeed = overflowSlot.maxOfOrNull { it.minIntrinsicHeight(width) } ?: 0
        val shown = drawn.size
        val ruled = rule != Dp.Unspecified
        val isCompact = { i: Int -> compactContent != null && i in fit.compact && i < required }
        val heightOf = { i: Int -> if (isCompact(i)) compactHeights!![i] else heights[i] }
        val rowsHeight = drawn.sumOf { heightOf(it) }
        // On paper with more to come the leftover is under a row's height: the lines share it, "N more" too.
        val share = if (ruled && bounded && hidden > 0 && shown > 0) ((available - rowsHeight - overflowNeed) / (shown + 1)).coerceAtLeast(0) else 0
        val overflowHeight = when {
            overflowSlot.isEmpty() -> 0
            share > 0 -> available - rowsHeight - share * shown
            else -> overflowNeed
        }
        val overflowPlaceables = overflowSlot.map { it.measure(Constraints.fixed(width, overflowHeight)) }
        val used = rowsHeight + overflowHeight
        // Under a pinned "N more" the leftover is less than the next row (it did not fit even compact):
        // the shown rows take all of it, centred, rather than leave a band above the line (R5 fill rule).
        val maxGrow = if (overflowPlaceables.isNotEmpty()) Int.MAX_VALUE else RowMaxGrow.roundToPx()
        val grow = if (ruled) share else if (shown > 0 && bounded) ((available - used) / shown).coerceIn(0, maxGrow) else 0
        val placed = drawn.map { i ->
            val compact = isCompact(i)
            subcompose(FitRowSlot(i)) {
                if (i < liveCount.value) {
                    if (compact) compactContent!!(i) else row(i)
                }
            }.map { it.measure(Constraints.fixed(width, heightOf(i) + grow)) }
        }
        // Every probe is measured too — never placed. A child measured on an earlier pass (Projects at
        // Large shows all 3) and only asked for intrinsics now (Square shows 1) stays "remeasure pending"
        // in the lookahead pass; its parent uses its intrinsics, so every pass hands the pending remeasure
        // back to this layout, which again does not measure it: the lookahead loops forever inside one
        // measureAndLayout — the Edit Home Projects Large → Square ANR (device repro 2026-12-10: lookahead
        // re-ran at the same 481×499 tens of thousands of times; measuring the rest stops it).
        probes.forEachIndexed { i, slot -> slot.forEach { it.measure(Constraints.fixed(width, heights[i])) } }
        compactProbes?.forEachIndexed { i, slot -> slot.forEach { it.measure(Constraints.fixed(width, compactHeights!![i])) } }
        val height = if (bounded) available + footerHeight else used + grow * shown + footerHeight
        val footerPlaceables = if (footer == null) {
            emptyList()
        } else {
            // A sliver under the last row joins the footer; a whole row's worth stays ruled paper.
            val spare = (height - footerHeight - used - grow * shown).coerceAtLeast(0)
            val h = footerHeight + if (ruled && (hidden > 0 || spare < rule.roundToPx())) spare else 0
            subcompose(FitFooterSlot) { footer(hidden) }.map { it.measure(Constraints.fixed(width, h)) }
        }
        val foot = footerPlaceables.maxOfOrNull { it.height } ?: overflowHeight
        val lines = if (ruled && bounded) {
            val step = rule.roundToPx()
            val from = rowsHeight + grow * shown
            val open = height - foot - from - RuleClearance.roundToPx()
            val n = if (step > 0 && open > 0 && hidden == 0) open / step + 1 else 0
            subcompose(FitRules(n)) { repeat(n) { Box(Modifier.background(AppTilePalette.PaperLine)) } }
                .mapIndexed { k, m -> (from + step * k) to m.measure(Constraints.fixed(width, 1.dp.roundToPx())) }
        } else {
            emptyList()
        }
        // Height the capped rows cannot take: split above and below them, not one band under the last row.
        val top = if (centerLeftover && bounded) ((height - used - grow * shown) / 2).coerceAtLeast(0) else 0
        layout(width, height) {
            var y = top
            placed.forEach { slot ->
                slot.forEach { it.placeRelative(0, y) }
                y += slot.maxOfOrNull { it.height } ?: 0
            }
            // "N more" closes the tile: it sits on the tile's foot, the rows stay at the top (R5 rule 2).
            val overflowY = if (bounded) maxOf(y, height - overflowHeight) else y
            // On paper "N more" is the next line, not the foot of the tile.
            overflowPlaceables.forEach { it.placeRelative(0, if (ruled) y else overflowY) }
            lines.forEach { (lineY, line) -> if (lineY > 0) line.placeRelative(0, lineY) }
            footerPlaceables.forEach { it.placeRelative(0, height - it.height) }
        }
    }
}

/** The lookahead pass's row decision, reused by the approach pass of the same layout (see [DeskFitRows]). */
private class FitRowsLookahead {
    var fit: DeskRowFit? = null
    var count: Int = -1
}

private data class FitRowSlot(val index: Int)
private data class FitProbeSlot(val index: Int)
private data class FitCompactProbeSlot(val index: Int)
private object FitOverflowProbe
private object FitOverflowSlot
private object FitFooterProbe
private object FitFooterSlot
private data class FitRules(val lines: Int)

/**
 * The first of [variants] that fits on one line at the given width; the last one ellipsizes when none
 * does. A meta line whose optional parts ("· Biology", "· 2 left") drop out WHOLE, never cut (R5 rule 4).
 * Measured, so it holds in every locale and font scale.
 */
@Composable
internal fun DeskFirstFitText(variants: List<String>, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    Layout(
        content = {
            variants.forEachIndexed { i, variant ->
                val silent = Modifier.clearAndSetSemantics {}
                if (i == variants.lastIndex && variant.isNotEmpty()) {
                    // The shortest form gets smaller before it is cut.
                    BasicText(
                        variant,
                        style = style.copy(color = color),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        autoSize = TextAutoSize.StepBased(minFontSize = style.fontSize * 0.75f, maxFontSize = style.fontSize, stepSize = 0.5.sp),
                        modifier = silent,
                    )
                } else {
                    Text(variant, style = style, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = silent)
                }
            }
        },
        // The full form is what a screen reader gets, once, whichever form is drawn.
        modifier = modifier.semantics { text = AnnotatedString(variants.first()) },
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val pick = measurables.indexOfFirst { it.maxIntrinsicWidth(Constraints.Infinity) <= width }
            .let { if (it < 0) measurables.lastIndex else it }
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        // Every variant is measured (the passes of an Edit Home resize may pick another one).
        val placeables = measurables.map { it.measure(loose) }
        val chosen = placeables[pick]
        // An empty last variant means "nothing": the line takes no height at all.
        // Sized to at least the incoming minimum: a layout narrower than minWidth is centred by its parent
        //.
        if (variants[pick].isEmpty()) {
            layout(constraints.minWidth, constraints.minHeight) {}
        } else {
            layout(maxOf(chosen.width, constraints.minWidth), maxOf(chosen.height, constraints.minHeight)) { chosen.placeRelative(0, 0) }
        }
    }
}

/**
 * A title that wraps to [maxLines] only at word boundaries (R5 rule 4): when its widest word is wider than
 * the room ("Загранпаспорт" in a 2-column row at 1.3×), wrapping would break mid-word ("Загранпас / порт"),
 * so the letters shrink a little to keep the word whole, and past [WordShrinkFloor] it takes one ellipsized
 * line instead. `maxLines == 1` is a plain [Text].
 */
@Composable
internal fun DeskWordSafeText(
    text: String,
    style: TextStyle,
    maxLines: Int,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    textDecoration: TextDecoration? = null,
) {
    if (maxLines <= 1) {
        Text(text, style = style, color = color, textDecoration = textDecoration, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier)
        return
    }
    Layout(
        content = {
            Text(text, style = style, color = color, textDecoration = textDecoration, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
            Text(text, style = style, color = color, textDecoration = textDecoration, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.clearAndSetSemantics {})
            BasicText(
                text,
                style = style.copy(color = color.takeOrElse { LocalContentColor.current }, textDecoration = textDecoration),
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis,
                autoSize = remember(style.fontSize) { WholeWords(style.fontSize, floor = WordShrinkFloor, mayCut = true) },
                modifier = Modifier.clearAndSetSemantics {},
            )
        },
        modifier = modifier,
        measurePolicy = WordSafeTextPolicy,
    )
}

/** How much a title may shrink to keep its widest word whole. */
private const val WordShrinkFloor = 0.78f

/** The wrapping child; the shrunk one when the widest word is a little too wide; the one-line child past that. */
private object WordSafeTextPolicy : MeasurePolicy {
    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
        val chosen = choose(measurables, if (constraints.hasBoundedWidth) constraints.maxWidth else Constraints.Infinity)
        // All children are measured, the chosen one placed: a child measured on an earlier pass and only
        // asked for intrinsics now stays "remeasure pending" under lookahead — the Edit Home resize ANR
        // class (see DeskFitRows). Same as DeskFirstFitText.
        val p = measurables.map { it.measure(constraints) }[chosen]
        return layout(p.width, p.height) { p.placeRelative(0, 0) }
    }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int) = measurables[0].minIntrinsicWidth(height)
    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int) = measurables[0].maxIntrinsicWidth(height)
    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int) = heightAt(measurables, width)
    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int) = heightAt(measurables, width)

    private fun choose(measurables: List<IntrinsicMeasurable>, width: Int): Int {
        if (width == Constraints.Infinity) return Wrap
        // minIntrinsicWidth of a text = its widest word.
        val widest = measurables[Wrap].minIntrinsicWidth(Constraints.Infinity)
        return if (widest <= width) Wrap else if (widest * WordShrinkFloor <= width - 1) Shrunk else OneLine
    }

    private fun heightAt(measurables: List<IntrinsicMeasurable>, width: Int): Int = when (val chosen = choose(measurables, width)) {
        // Shrunk by s, the text wraps as the full-size one does in a room 1/s as wide.
        Shrunk -> measurables[Wrap].minIntrinsicHeight(measurables[Wrap].minIntrinsicWidth(Constraints.Infinity))
        else -> measurables[chosen].minIntrinsicHeight(width)
    }

    private const val Wrap = 0
    private const val OneLine = 1
    private const val Shrunk = 2
}

/** Wider than its slot by [by] on both sides: a pill or a recess that stands proud of the text's margin. */
internal fun Modifier.wideBy(by: Dp): Modifier = layout { measurable, constraints ->
    val extra = by.roundToPx()
    val wide = if (constraints.hasBoundedWidth) constraints.maxWidth + 2 * extra else constraints.maxWidth
    val min = if (constraints.minWidth == constraints.maxWidth) wide else constraints.minWidth
    val p = measurable.measure(constraints.copy(minWidth = min, maxWidth = wide))
    layout((p.width - 2 * extra).coerceAtLeast(0), p.height) { p.place(-extra, 0) }
}
