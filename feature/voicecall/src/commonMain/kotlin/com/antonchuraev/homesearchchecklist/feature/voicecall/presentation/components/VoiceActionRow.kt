package com.antonchuraev.homesearchchecklist.feature.voicecall.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapeTokens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import kotlin.math.max

/** One thing Gisti did, as a cream card over the call. */
@Composable
fun VoiceActionCard(
    title: String,
    mark: String,
    a11yLabel: String,
    compact: Boolean,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) = CallCardTheme {
    VoiceActionRow(
        title = title,
        mark = mark,
        a11yLabel = a11yLabel,
        compact = compact,
        onClick = onClick,
        minHeight = VoiceCallDefaults.ActionCardMinHeight,
        horizontalPadding = AppDimens.SpacingLg,
        modifier = modifier.clip(AppShapeTokens.Group).background(AppSurface.card()),
    )
}

/**
 * «Water the plants · New»: the object's name and what happened to it under the highlighter.
 *
 * The whole row is the target (D1: opening the object ends the call); TalkBack reads one merged label
 * that says so. The mark goes under the title when both do not fit on one line.
 *
 * @param compact `fontScale ≥ 1.5` on a < 360dp window: a one-line title.
 */
@Composable
fun VoiceActionRow(
    title: String,
    mark: String,
    a11yLabel: String,
    compact: Boolean,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    minHeight: Dp = VoiceCallDefaults.ActionRowMinHeight,
    horizontalPadding: Dp = 0.dp,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .testTag("voicecall_action_card")
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .clearAndSetSemantics {
                contentDescription = a11yLabel
                if (onClick != null) {
                    role = Role.Button
                    onClick { onClick(); true }
                }
            }
            .heightIn(min = minHeight)
            .padding(horizontal = horizontalPadding, vertical = AppDimens.SpacingSm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TitleAndMark(title, mark, if (compact) 1 else 2, Modifier.weight(1f))
        if (onClick != null) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = AppDimens.SpacingXs).size(20.dp),
            )
        }
    }
}

@Composable
private fun TitleAndMark(title: String, mark: String, titleLines: Int, modifier: Modifier) {
    Layout(
        modifier = modifier,
        content = {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = titleLines,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = mark,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = AppCallColors.OnMarker,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .background(AppCallColors.Marker, RoundedCornerShape(5.dp))
                    .padding(horizontal = 5.dp),
            )
        },
    ) { (titleM, markM), constraints ->
        val w = constraints.maxWidth
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val gap = AppDimens.SpacingMd.roundToPx()
        val markP = markM.measure(loose)
        val inline = titleM.maxIntrinsicWidth(constraints.maxHeight) + gap + markP.width <= w
        val titleP = titleM.measure(loose)
        if (inline) {
            val h = max(titleP.height, markP.height)
            layout(w, h) {
                titleP.place(0, (h - titleP.height) / 2)
                markP.placeRelative(w - markP.width, (h - markP.height) / 2)
            }
        } else {
            val markY = titleP.height + 2.dp.roundToPx()
            layout(w, markY + markP.height) {
                titleP.placeRelative(0, 0)
                markP.placeRelative(0, markY)
            }
        }
    }
}
