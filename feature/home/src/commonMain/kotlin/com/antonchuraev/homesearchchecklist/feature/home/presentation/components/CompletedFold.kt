package com.antonchuraev.homesearchchecklist.feature.home.presentation.components

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.collapse
import aichecklists.core.designsystem.generated.resources.detail_completed_count
import aichecklists.core.designsystem.generated.resources.expand
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDensity
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppMotion
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapeTokens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTextStyles
import org.jetbrains.compose.resources.stringResource

/** "Completed · 2": one quiet line on the page that folds a project's done tasks. */
@Composable
internal fun CompletedFold(count: Int, expanded: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) = FoldLine(
    text = stringResource(Res.string.detail_completed_count, count),
    expanded = expanded,
    onToggle = onToggle,
    modifier = modifier.clip(AppShapeTokens.Group),
    chevronDescription = stringResource(if (expanded) Res.string.collapse else Res.string.expand),
)

/**
 * A quiet line with a chevron that folds a part of a list.
 *
 * @param chevronDescription null where [text] itself says what the tap does.
 */
@Composable
internal fun FoldLine(
    text: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    startPadding: Dp = AppDensity.GroupRowPaddingHorizontal,
    chevronDescription: String? = null,
) {
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 0f else 180f,
        animationSpec = AppMotion.spatialDefault,
        label = "completed_chevron",
    )
    Row(
        modifier = modifier
            .toggleable(value = expanded, role = Role.Button, onValueChange = { onToggle() })
            .heightIn(min = AppDimens.MinTouchTarget)
            .padding(start = startPadding, end = AppDensity.GroupRowPaddingHorizontal),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingXs),
    ) {
        Text(
            text = text,
            style = AppTextStyles.sectionHeader,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f, fill = false),
        )
        Icon(
            imageVector = Icons.Filled.ExpandLess,
            contentDescription = chevronDescription,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp).graphicsLayer { rotationZ = chevronRotation },
        )
    }
}
