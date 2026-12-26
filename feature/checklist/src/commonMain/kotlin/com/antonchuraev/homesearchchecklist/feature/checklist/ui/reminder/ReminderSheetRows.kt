package com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppRoundCheckbox
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDensity
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens

/**
 * From this font scale on a row gives its width to the words: no glyph in front of the title, and an
 * action word goes under it. At 320dp × 2.0 «Напоминание» does not fit next to them in one piece.
 */
private const val LARGE_FONT_SCALE = 1.5f

private val GlyphSize = 24.dp

/** (52dp row − 24dp first line) / 2. */
private val RowPaddingVertical = 14.dp

@Composable
internal fun isLargeFont(): Boolean = LocalDensity.current.fontScale >= LARGE_FONT_SCALE

/** Height of the title's first line: ticks and glyphs are centred on it, also when the title wraps. */
@Composable
private fun firstLineHeight(): Dp {
    val style = MaterialTheme.typography.bodyLarge
    // Android scales large sp values less than small ones; text keeps the ratio of its size instead.
    val ratio = style.lineHeight.value / style.fontSize.value
    return (with(LocalDensity.current) { style.fontSize.toDp() } * ratio).coerceAtLeast(GlyphSize)
}

/** Puts [content] on the middle of the title's first line. For what is at most one line tall. */
@Composable
internal fun FirstLine(modifier: Modifier = Modifier, content: @Composable () -> Unit) =
    Box(modifier.heightIn(min = firstLineHeight()), contentAlignment = Alignment.Center) { content() }

/**
 * One row of the reminder sheet, in the group and outside it. [modifier] carries the tap.
 *
 * @param leading glyph in front of the title, dropped at a large font.
 * @param supporting a second line; [supportingIsLive] = a screen reader says it when it appears.
 * @param trailing time, tick, chevron, switch. Wrap a one-line thing in [FirstLine].
 */
@Composable
internal fun ReminderRow(
    title: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    leading: (@Composable () -> Unit)? = null,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    supporting: String? = null,
    supportingColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    supportingIsLive: Boolean = false,
    below: (@Composable () -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = AppDensity.GroupRowMinHeight)
            .padding(horizontal = AppDimens.SpacingLg, vertical = RowPaddingVertical),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMd),
    ) {
        if (!isLargeFont()) {
            if (leading != null) {
                FirstLine { leading() }
            } else if (icon != null) {
                FirstLine {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (titleColor == MaterialTheme.colorScheme.error) titleColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(GlyphSize),
                    )
                }
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge, color = titleColor)
            if (supporting != null) {
                Text(
                    text = supporting,
                    style = MaterialTheme.typography.bodyMedium,
                    color = supportingColor,
                    modifier = if (supportingIsLive) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier,
                )
            }
            below?.invoke()
        }
        trailing?.invoke(this)
    }
}

/** One of a single choice: a circle to look at, a radio to a screen reader. Inside a `selectableGroup()`. */
@Composable
internal fun ReminderChoiceRow(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String,
    supporting: String? = null,
    trailing: @Composable () -> Unit = { AppRoundCheckbox(checked = selected) },
) = ReminderRow(
    title = title,
    supporting = supporting,
    modifier = Modifier
        .testTag(tag)
        .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
    trailing = { FirstLine { trailing() } },
)

@Composable
internal fun RowChevron() = Icon(
    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
    contentDescription = null,
    tint = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.size(GlyphSize),
)
