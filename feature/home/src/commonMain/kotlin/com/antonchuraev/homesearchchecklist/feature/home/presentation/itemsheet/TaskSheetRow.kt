package com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens

/**
 * One row of the task sheet: glyph, label, value at the end. Hosts build their own rows with it, so a
 * host row looks like a built-in one.
 *
 * @param onClick null = the row only tells.
 * @param mark drawn right before [value]: the project's colour or emoji.
 * @param supporting a quieter second line under the label.
 * @param clickLabel what a tap does, for a screen reader, when the label alone does not say it.
 * @param trailing a control of its own at the end (switch, button); it keeps its own tap.
 */
@Composable
internal fun TaskSheetRow(
    icon: ImageVector?,
    label: String,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    value: String? = null,
    supporting: String? = null,
    clickLabel: String? = null,
    iconTint: Color = MaterialTheme.colorScheme.onSurface,
    labelColor: Color = MaterialTheme.colorScheme.onSurface,
    valueColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .then(
                if (onClick == null) Modifier else Modifier.clickable(onClickLabel = clickLabel, role = Role.Button, onClick = onClick),
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(imageVector = icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(22.dp))
        // Side by side, two large words would break each other in the middle.
        val stacked = value != null && LocalDensity.current.fontScale >= LargeFontScale
        Column(
            modifier = Modifier.weight(1f).padding(
                start = if (icon == null) 0.dp else 14.dp,
                top = AppDimens.SpacingSm,
                bottom = AppDimens.SpacingSm,
            ),
        ) {
            Text(text = label, style = taskSheetText(), color = labelColor)
            if (supporting != null) {
                Text(text = supporting, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (stacked) Text(text = value.orEmpty(), style = taskSheetText(), color = valueColor)
        }
        if (value != null && !stacked) {
            Text(
                text = value,
                style = taskSheetText(),
                color = valueColor,
                textAlign = TextAlign.End,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(start = AppDimens.SpacingSm),
            )
        }
        trailing?.invoke()
    }
}

/** At the end of a row that opens something. */
@Composable
internal fun SheetChevron() = Icon(
    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
    contentDescription = null,
    tint = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.padding(start = AppDimens.SpacingXs).size(24.dp),
)

internal const val LargeFontScale = 1.5f

/** 17 / 24: the sheet's reading size. */
@Composable
internal fun taskSheetText(): TextStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, lineHeight = 24.sp)

