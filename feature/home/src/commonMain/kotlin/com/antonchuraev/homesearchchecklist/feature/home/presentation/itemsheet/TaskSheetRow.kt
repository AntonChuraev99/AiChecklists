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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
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

/** The task sheet's own glyphs, drawn like `GistiIcons`: 24 x 24, stroke 2, round caps and joins. */
internal object TaskSheetIcons {
    val Bell: ImageVector by lazy {
        stroked("Bell", "M12 4A6 6 0 0 1 18 10V14L19.5 17H4.5L6 14V10A6 6 0 0 1 12 4ZM10 20H14")
    }
    val Star: ImageVector by lazy { star(filled = false) }
    val StarFilled: ImageVector by lazy { star(filled = true) }
    val Repeat: ImageVector by lazy {
        stroked(
            "Repeat",
            "M5 11V9.5A2.5 2.5 0 0 1 7.5 7H18M15 4L18 7L15 10M19 13V14.5A2.5 2.5 0 0 1 16.5 17H6M9 20L6 17L9 14",
        )
    }
    val Clip: ImageVector by lazy {
        stroked(
            "Clip",
            "M19 11.5L11.7 18.8A4.5 4.5 0 0 1 5.3 12.4L13.3 4.4A3 3 0 0 1 17.6 8.7L9.7 16.6A1.5 1.5 0 0 1 7.5 14.4L14.5 7.4",
        )
    }
    val Trash: ImageVector by lazy { stroked("Trash", "M5 7H19M10 7V4.5H14V7M7 7L7.8 19.5H16.2L17 7") }
    val Folder: ImageVector by lazy {
        stroked("Folder", "M4.5 18.5V6A1 1 0 0 1 5.5 5H9.5L11.5 7.5H18.5A1 1 0 0 1 19.5 8.5V18.5Z")
    }

    /** "Open project": into the list this task lives in. */
    val Open: ImageVector by lazy { stroked("Open", "M5 12H19M13 6L19 12L13 18") }

    private fun star(filled: Boolean) = stroked(
        if (filled) "StarFilled" else "Star",
        "M12 4L14.5 9.2L20.2 10L16.1 14L17.1 19.7L12 17L6.9 19.7L7.9 14L3.8 10L9.5 9.2Z",
        filled,
    )

    private fun stroked(name: String, data: String, filled: Boolean = false): ImageVector = ImageVector.Builder(
        name = "TaskSheet$name",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).addPath(
        pathData = addPathNodes(data),
        fill = if (filled) SolidColor(Color.Black) else null,
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 2f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    ).build()
}
