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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
 * The one line of chips under the field of [QuickCaptureDock]: when, important, where to, and the other
 * ways to fill the task. It scrolls and dissolves at an edge that has more; a plain Row, so a screen reader
 * reaches every chip.
 */
@Composable
fun CaptureChipStrip(
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = AppDimens.SpacingMd,
    content: @Composable RowScope.() -> Unit,
) {
    val scroll = rememberScrollState()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .scrollableEdgeFade(scroll)
            .horizontalScroll(scroll)
            .padding(horizontal = horizontalPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        content = content,
    )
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
 * @param mark drawn in place of [icon] (a project's look, the cloud).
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
) {
    val scheme = MaterialTheme.colorScheme
    val onSheet = look == CaptureChipLook.Sheet
    val content = if (active && !onSheet) scheme.onPrimaryContainer else scheme.onSurface
    val wholeShape = CenteredBandShape(roundStart = true, roundEnd = true, visualHeight = ChipHeight)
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
                .clip(CenteredBandShape(roundStart = true, roundEnd = onClear == null, visualHeight = ChipHeight))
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
                    start = if (label == null) 0.dp else ChipPadding,
                    end = if (label == null || onClear != null) 0.dp else ChipPadding,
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
                    .clip(CenteredBandShape(roundStart = false, roundEnd = true, visualHeight = ChipHeight))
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

/** "Important" as a chip of the strip: the star alone, gold when it is on. */
@Composable
fun CaptureImportantChip(selected: Boolean, label: String, onClick: () -> Unit, icon: ImageVector, iconOn: ImageVector) {
    CaptureChip(
        label = null,
        description = label,
        icon = if (selected) iconOn else icon,
        iconTint = if (selected) GistiColors.star else null,
        toggled = selected,
        onClick = onClick,
        tag = "capture_important",
    )
}

private val ChipHeight = 40.dp
private val ChipPadding = 12.dp

/** A long project name ends here. */
private val LabelMaxWidth = 200.dp
