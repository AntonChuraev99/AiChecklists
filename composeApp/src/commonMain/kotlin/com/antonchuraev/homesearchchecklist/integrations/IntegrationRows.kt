package com.antonchuraev.homesearchchecklist.integrations

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDensity
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface

// Shared pieces of the pages that connect Gisti to another app (Telegram, Claude and other apps).

private val StepDotSize = 28.dp

/** One numbered row of a "how to connect" group: the number stands on the first line of [title]. */
@Composable
internal fun NumberedStep(
    number: Int,
    title: String,
    modifier: Modifier = Modifier,
    details: @Composable ColumnScope.() -> Unit = {},
) {
    val titleStyle = MaterialTheme.typography.bodyLarge
    // The number grows with the letters, and so does its circle.
    val dot = maxOf(StepDotSize, (lineHeightDp(MaterialTheme.typography.labelLarge) ?: 0.dp) + 4.dp)
    val (dotPad, textPad) = firstLineCentring(dot, lineHeightDp(titleStyle))
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = AppDensity.GroupRowMinHeight)
            .padding(horizontal = AppDensity.GroupRowPaddingHorizontal, vertical = AppDensity.GroupRowPaddingVertical),
        horizontalArrangement = Arrangement.spacedBy(AppDensity.GroupRowGap),
    ) {
        Box(
            modifier = Modifier.padding(top = dotPad).size(dot).background(AppSurface.recessed(), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(number.toString(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
        }
        Column(Modifier.weight(1f).padding(top = textPad)) {
            Text(title, style = titleStyle, color = MaterialTheme.colorScheme.onSurface)
            details()
        }
    }
}

/** Line height of [style] in dp, or null when it is unspecified or in `em`. */
@Composable
internal fun lineHeightDp(style: TextStyle): Dp? {
    val lineHeight = style.lineHeight
    if (lineHeight.type != TextUnitType.Sp) return null
    return with(LocalDensity.current) { lineHeight.toDp() }
}

/**
 * Top paddings (leading element, text) that put the centre of the first text line on the centre of
 * a [leading]-tall element. Unknown line height → no padding.
 */
internal fun firstLineCentring(leading: Dp, line: Dp?): Pair<Dp, Dp> {
    if (line == null) return 0.dp to 0.dp
    val diff = (leading - line) / 2
    return if (diff >= 0.dp) 0.dp to diff else (-diff) to 0.dp
}
