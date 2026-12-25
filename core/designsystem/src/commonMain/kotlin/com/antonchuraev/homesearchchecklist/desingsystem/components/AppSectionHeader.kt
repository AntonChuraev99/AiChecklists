package com.antonchuraev.homesearchchecklist.desingsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.takeOrElse
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDensity
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTextStyles

/** Sizing for [AppSectionHeader]. */
object AppSectionHeaderDefaults {
    /** Circular icon tile. */
    val TileSize: Dp = 28.dp

    /** Icon inside the tile. */
    val IconSize: Dp = 18.dp

    /** Space below the header, above the group it heads. */
    val BottomPadding: Dp = 8.dp
}

/**
 * Section header: a quiet word above its rows, "Today".
 *
 * Without an [icon] the label is `onSurfaceVariant` and starts where the rows' checkboxes start
 * ([AppDensity.GroupRowPaddingHorizontal]); this is the header of the task lists. With an [icon] it is
 * the older header with a tinted tile, `[◉] Today 3`, described below.
 *
 * Anatomy: 28dp circular tile ([iconContainer]) holding an 18dp icon ([iconContent]) · 10dp · label
 * in [AppTextStyles.sectionHeader] at `onSurface` · 6dp · optional [count] in `bodyMedium`
 * `onSurfaceVariant` · optional [trailing] slot pinned to the end (e.g. the Completed expand toggle).
 * Top padding [AppDensity.SectionHeaderTop], bottom [AppSectionHeaderDefaults.BottomPadding].
 *
 * The label is NEVER upper-cased — Devanagari has no case and an `uppercase()` mangles nothing but
 * reads as a different style next to EN/RU. It wraps (no `maxLines`) so a long RU / HI label at
 * fontScale 1.5 grows the header instead of clipping it.
 *
 * The icon is decorative (`contentDescription = null`); the row is a `heading()` so a screen reader
 * can jump section to section. [count] is read as part of the heading ("Today 3").
 *
 * Colours come from the caller as roles / palette tokens (e.g. `GistiColors.paletteTint(2)` /
 * `paletteContent(2)`), never as hex — keep icon-on-tile ≥ 3:1.
 *
 * @param labelColor the label's colour; unspecified = `onSurfaceVariant` without an icon, `onSurface`
 *   with one. The overdue section passes its terracotta.
 * @param topPadding space above the header; unspecified = the variant's own.
 */
@Composable
fun AppSectionHeader(
    label: String,
    icon: ImageVector? = null,
    iconContainer: Color = Color.Unspecified,
    iconContent: Color = Color.Unspecified,
    modifier: Modifier = Modifier,
    count: Int? = null,
    labelColor: Color = Color.Unspecified,
    topPadding: Dp = Dp.Unspecified,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (icon != null) {
                    Modifier
                        .heightIn(min = AppSectionHeaderDefaults.TileSize)
                        .padding(
                            top = topPadding.takeOrElse { AppDensity.SectionHeaderTop },
                            bottom = AppSectionHeaderDefaults.BottomPadding,
                        )
                } else {
                    Modifier.padding(
                        start = AppDensity.GroupRowPaddingHorizontal,
                        end = AppDensity.GroupRowPaddingHorizontal,
                        top = topPadding.takeOrElse { AppDensity.PlainSectionHeaderTop },
                        bottom = AppDensity.SectionHeaderBottom,
                    )
                },
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Box(
                modifier = Modifier
                    .size(AppSectionHeaderDefaults.TileSize)
                    .background(iconContainer, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconContent,
                    modifier = Modifier.size(AppSectionHeaderDefaults.IconSize),
                )
            }
            Spacer(Modifier.width(10.dp))
        }
        Row(
            modifier = Modifier
                .weight(1f)
                .semantics(mergeDescendants = true) { heading() },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = label,
                style = AppTextStyles.sectionHeader,
                color = labelColor.takeOrElse {
                    if (icon != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.weight(1f, fill = false),
            )
            if (count != null) {
                Text(
                    text = count.toString(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (trailing != null) trailing()
    }
}
