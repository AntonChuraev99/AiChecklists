package com.antonchuraev.homesearchchecklist.desingsystem.components

import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapeTokens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion

/** Leading slot shared by [FirstRowCard] and [StartActionRow], so their texts line up. */
private val LeadingSlot = 56.dp

private const val CursorPeriodMillis = 1000

/**
 * The first row of an empty list, drawn as a task that is about to be typed: an empty check, a
 * blinking text cursor and [placeholder]. The whole card is one button that opens the capture dock;
 * nothing inside it is a real input.
 *
 * The cursor stands still under [LocalReducedMotion].
 */
@Composable
fun FirstRowCard(
    placeholder: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cursorColor = MaterialTheme.colorScheme.primary
    val cursorAlpha: State<Float>? = if (LocalReducedMotion.current) null else rememberCursorBlink()

    Surface(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .testTag("empty_first_row")
            .semantics { role = Role.Button },
        shape = AppShapeTokens.Group,
        color = AppSurface.card(),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .heightIn(min = 64.dp)
                .padding(top = 4.dp, end = 20.dp, bottom = 4.dp),
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.width(LeadingSlot)) {
                AppRoundCheckbox(checked = false, uncheckedRingColor = MaterialTheme.colorScheme.outline)
            }
            Box(
                Modifier
                    .size(width = 2.dp, height = 26.dp)
                    // Read in draw: the blink redraws 2dp and recomposes nothing.
                    .drawBehind {
                        drawRoundRect(
                            color = cursorColor,
                            cornerRadius = CornerRadius(size.width / 2f),
                            alpha = cursorAlpha?.value ?: 1f,
                        )
                    },
            )
            Text(
                text = placeholder,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 5.dp, top = 8.dp, bottom = 8.dp),
            )
        }
    }
}

/** On for the first half of the second, off for the other half, with no fade — like a text caret. */
@Composable
private fun rememberCursorBlink(): State<Float> =
    rememberInfiniteTransition(label = "firstRowCursor").animateFloat(
        initialValue = 1f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            keyframes {
                durationMillis = CursorPeriodMillis
                1f at CursorPeriodMillis / 2 - 1
                0f at CursorPeriodMillis / 2
            },
        ),
        label = "cursorAlpha",
    )

/**
 * One row of a grouped "start here" card: an icon, what happens on tap, and an optional second line.
 * The rows of one card share a container through [position] (see [groupSegment]).
 */
@Composable
fun StartActionRow(
    icon: ImageVector,
    text: String,
    onClick: () -> Unit,
    position: GroupPosition,
    modifier: Modifier = Modifier,
    supporting: String? = null,
) {
    StartActionRow(
        leading = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
        },
        text = text,
        onClick = onClick,
        position = position,
        modifier = modifier,
        supporting = supporting,
    )
}

/** [StartActionRow] with a free [leading] mark, e.g. a 28dp `GistiCloud`. Keep it within 40dp. */
@Composable
fun StartActionRow(
    leading: @Composable () -> Unit,
    text: String,
    onClick: () -> Unit,
    position: GroupPosition,
    modifier: Modifier = Modifier,
    supporting: String? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .groupSegment(position, dividerInsetStart = LeadingSlot)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(end = 20.dp),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.width(LeadingSlot)) { leading() }
        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (supporting != null) {
                Text(
                    text = supporting,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
