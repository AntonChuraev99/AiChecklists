package com.antonchuraev.homesearchchecklist.desingsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppChatColors
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import com.antonchuraev.homesearchchecklist.desingsystem.theme.GistiColors

/**
 * The one line of chips under the field of [QuickCaptureDock]. It scrolls and dissolves at an edge that has
 * more; a plain Row, so a screen reader reaches every chip.
 *
 * @param end stands at the far end of the line, away from [content]; it joins the scroll when both do not
 *   fit. Its chips are [CaptureChipShape.Circle], whose 48dp targets already hold the gaps between them.
 */
@Composable
fun CaptureChipStrip(
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = AppDimens.SpacingMd,
    end: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val scroll = rememberScrollState()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .scrollableEdgeFade(scroll)
            .horizontalScroll(scroll)
            .padding(start = horizontalPadding, end = if (end == null) horizontalPadding else horizontalPadding - CircleInset),
        verticalAlignment = Alignment.CenterVertically,
        // The scroll keeps the strip's own width as the minimum, so there is room to push the two apart.
        horizontalArrangement = if (end == null) Arrangement.spacedBy(ChipGap) else Arrangement.SpaceBetween,
    ) {
        if (end == null) {
            content()
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ChipGap), content = content)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = AppDimens.SpacingSm - CircleInset),
                content = end,
            )
        }
    }
}

/**
 * Chips of one meaning as the segments of one pill: give each its [CaptureChipShape] and put a
 * [CaptureChipDivider] between two that hold no value.
 */
@Composable
fun CaptureChipGroup(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) = Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = modifier.background(AppChatColors.raised(), CenteredBandShape(roundStart = true, roundEnd = true, visualHeight = ChipHeight)),
    content = content,
)

/** @param active both neighbours hold a value, and their fill goes on under the line. */
@Composable
fun CaptureChipDivider(active: Boolean = false) = Box(
    contentAlignment = Alignment.Center,
    modifier = Modifier
        .height(ChipHeight)
        .background(if (active) MaterialTheme.colorScheme.primaryContainer else Color.Transparent),
) {
    VerticalDivider(modifier = Modifier.height(20.dp), color = MaterialTheme.colorScheme.outlineVariant)
}

/**
 * One chip of [CaptureChipStrip]: 40dp of paint in a 48dp target.
 *
 * @param label null = the glyph alone; [description] then names it.
 * @param active the chip holds a value of the task, not an offer.
 * @param note goes after [label], quieter: a time.
 * @param onClear a second target at the end, with [clearLabel], that takes the value back.
 * @param toggled non-null makes it an on / off control.
 * @param state what a screen reader says after the name ("Expanded").
 * @param look on a sheet a value is filled and an offer is only an outline.
 * @param mark drawn in place of [icon] (the cloud).
 * @param shape a segment of a [CaptureChipGroup], or a circle for a glyph alone.
 */
@Composable
fun CaptureChip(
    label: String?,
    /** Null = the chip only states something: no tap, no ripple, no button role. */
    onClick: (() -> Unit)?,
    tag: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconTint: Color? = null,
    mark: (@Composable () -> Unit)? = null,
    description: String? = null,
    active: Boolean = false,
    toggled: Boolean? = null,
    state: String? = null,
    onClear: (() -> Unit)? = null,
    clearLabel: String = "",
    look: CaptureChipLook = CaptureChipLook.Dock,
    clickLabel: String? = null,
    note: String? = null,
    shape: CaptureChipShape = CaptureChipShape.Pill,
) {
    val scheme = MaterialTheme.colorScheme
    val onSheet = look == CaptureChipLook.Sheet
    val content = if (active && !onSheet) scheme.onPrimaryContainer else scheme.onSurface
    val roundStart = shape == CaptureChipShape.Pill || shape == CaptureChipShape.Start
    val roundEnd = shape == CaptureChipShape.Pill || shape == CaptureChipShape.End
    fun outline(start: Boolean, end: Boolean): Shape =
        if (shape == CaptureChipShape.Circle) ChipCircle else CenteredBandShape(start, end, visualHeight = ChipHeight)
    val wholeShape = outline(roundStart, roundEnd)
    val padding = if (shape == CaptureChipShape.Pill) ChipPadding else SegmentPadding
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .background(
                color = when {
                    onSheet -> if (active) AppSurface.recessed() else Color.Transparent
                    active -> scheme.primaryContainer
                    else -> AppChatColors.raised()
                },
                shape = wholeShape,
            )
            .then(if (onSheet && !active) Modifier.border(1.dp, scheme.outline, wholeShape) else Modifier),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSm, Alignment.CenterHorizontally),
            modifier = Modifier
                .testTag(tag)
                .sizeIn(minWidth = AppDimens.MinTouchTarget, minHeight = AppDimens.MinTouchTarget)
                .clip(outline(roundStart, roundEnd && onClear == null))
                .then(
                    if (onClick == null) {
                        Modifier
                    } else {
                        Modifier.clickable(onClickLabel = clickLabel, role = if (toggled == null) Role.Button else Role.Checkbox, onClick = onClick)
                    },
                )
                .semantics(mergeDescendants = onClick == null) {
                    if (description != null) contentDescription = description
                    if (state != null) stateDescription = state
                    if (toggled != null) toggleableState = if (toggled) ToggleableState.On else ToggleableState.Off
                }
                .padding(
                    start = if (label == null) 0.dp else padding,
                    end = if (label == null || onClear != null) 0.dp else padding,
                ),
        ) {
            mark?.invoke()
            if (icon != null) Icon(icon, contentDescription = null, tint = iconTint ?: content, modifier = Modifier.size(20.dp))
            if (label != null) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = content,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = LabelMaxWidth),
                )
            }
            if (note != null) {
                Text(
                    text = note,
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
        if (onClear != null) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .testTag("${tag}_clear")
                    .sizeIn(minWidth = AppDimens.MinTouchTarget, minHeight = AppDimens.MinTouchTarget)
                    .clip(outline(start = false, end = roundEnd))
                    .clickable(role = Role.Button, onClick = onClear)
                    .semantics { contentDescription = clearLabel },
            ) {
                Icon(Icons.Outlined.Close, contentDescription = null, tint = content, modifier = Modifier.size(18.dp))
            }
        }
    }
}

/** Where a [CaptureChip] stands: on the capture dock, or among the properties on the task sheet. */
enum class CaptureChipLook { Dock, Sheet }

/** A chip on its own, a segment of a [CaptureChipGroup] by its place, or a 40dp circle around a glyph. */
enum class CaptureChipShape { Pill, Start, Middle, End, Circle }

/** "Important" as a chip of the strip: the star alone, gold when it is on. */
@Composable
fun CaptureImportantChip(
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
    icon: ImageVector,
    iconOn: ImageVector,
    shape: CaptureChipShape = CaptureChipShape.Pill,
) {
    CaptureChip(
        label = null,
        description = label,
        icon = if (selected) iconOn else icon,
        iconTint = if (selected) GistiColors.star else null,
        toggled = selected,
        onClick = onClick,
        tag = "capture_important",
        shape = shape,
    )
}

private val ChipHeight = 40.dp
private val ChipPadding = 12.dp

/** Tighter than a chip of its own: "Tonight", "Tomorrow" and the circles fit 360dp at font scale 1.3 by it. */
private val SegmentPadding = 10.dp
private val ChipGap = 6.dp

/** What a circle's 48dp target adds around its paint. */
private val CircleInset = (AppDimens.MinTouchTarget - ChipHeight) / 2

private val ChipCircle = GenericShape { size, _ ->
    // The target is a square of 48dp, the paint 40dp of it.
    val radius = size.minDimension * (ChipHeight / AppDimens.MinTouchTarget) / 2f
    addOval(Rect(center = size.center, radius = radius))
}

/** A long label (a date with its time) ends here. */
private val LabelMaxWidth = 200.dp
