package com.antonchuraev.homesearchchecklist.feature.voicecall.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.HourglassBottom
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapeTokens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTextStyles

/**
 * Call timer: «● 0:42 of 5:00 free». In the last minute it turns into a yellow pill with an hourglass.
 *
 * [variants] go from the fullest text to the shortest; the measure phase takes the first one that fits
 * the width (59:59 on 320dp×1.5 RU). Font scale is capped at 1.3. Semantics are static ([a11y], spoken
 * form) and never live: a ticking text in a live region would be announced every second.
 *
 * @param live the «on air» dot; hidden while muted / paused / reconnecting / connecting.
 */
@Composable
fun CallTimerPill(
    variants: List<String>,
    live: Boolean,
    warning: Boolean,
    a11y: String,
    modifier: Modifier = Modifier,
) {
    FontScaleCap {
        Layout(
            modifier = modifier.clearAndSetSemantics { contentDescription = a11y },
            content = { variants.forEach { PillRow(live, warning, it) } },
        ) { measurables, constraints ->
            val height = constraints.maxHeight
            var chosen = measurables.first().measure(Constraints(maxHeight = height))
            var i = 1
            while (chosen.width > constraints.maxWidth && i < measurables.size) {
                chosen = measurables[i].measure(
                    if (i == measurables.lastIndex) constraints.copy(minWidth = 0, minHeight = 0) else Constraints(maxHeight = height),
                )
                i++
            }
            layout(chosen.width, chosen.height) { chosen.place(0, 0) }
        }
    }
}

@Composable
private fun PillRow(live: Boolean, warning: Boolean, text: String) {
    val ink = if (warning) AppCallColors.OnMarker else AppCallColors.InkVariant
    Row(
        modifier = Modifier
            .then(
                if (warning) {
                    Modifier
                        .heightIn(min = 32.dp)
                        .background(AppCallColors.Marker, AppShapeTokens.Pill)
                        .padding(horizontal = AppDimens.SpacingMd, vertical = AppDimens.SpacingXs)
                } else {
                    Modifier
                },
            ),
        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            warning -> Icon(
                Icons.Outlined.HourglassBottom,
                contentDescription = null,
                tint = ink,
                modifier = Modifier.size(14.dp),
            )
            live -> Canvas(Modifier.size(VoiceCallDefaults.LiveDot)) { drawCircle(AppCallColors.LiveDot) }
        }
        Text(
            text = text,
            style = AppTextStyles.monoTime,
            color = ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
