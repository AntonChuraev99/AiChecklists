package com.antonchuraev.homesearchchecklist.feature.home.presentation.detail

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.back
import aichecklists.core.designsystem.generated.resources.detail_progress_all_done
import aichecklists.core.designsystem.generated.resources.detail_progress_short
import aichecklists.core.designsystem.generated.resources.more_options
import aichecklists.core.designsystem.generated.resources.project_look_title
import aichecklists.core.designsystem.generated.resources.reminder_set_reminder
import aichecklists.core.designsystem.generated.resources.share
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.components.ProjectMark
import com.antonchuraev.homesearchchecklist.desingsystem.components.SegmentedProgress
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapeTokens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import com.antonchuraev.homesearchchecklist.desingsystem.theme.GistiColors
import org.jetbrains.compose.resources.stringResource

/** The round "back" of the v2 project screen. */
@Composable
internal fun DetailBackButton(onClick: () -> Unit) {
    BarPlate(CircleShape, Modifier.padding(start = BarEdge)) {
        BarIcon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.back), onClick)
    }
}

/** Share, reminder and "more" in one capsule. */
@Composable
internal fun DetailActions(hasSchedule: Boolean, onShare: () -> Unit, onReminder: () -> Unit, onMore: () -> Unit) {
    BarPlate(AppShapeTokens.Pill, Modifier.padding(end = BarEdge)) {
        Row {
            BarIcon(Icons.Outlined.Share, stringResource(Res.string.share), onShare)
            BarIcon(
                icon = if (hasSchedule) Icons.Filled.Notifications else Icons.Outlined.Notifications,
                label = stringResource(Res.string.reminder_set_reminder),
                onClick = onReminder,
                tint = if (hasSchedule) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
            BarIcon(Icons.Filled.MoreVert, stringResource(Res.string.more_options), onMore)
        }
    }
}

@Composable
private fun BarPlate(shape: Shape, modifier: Modifier, content: @Composable () -> Unit) {
    Surface(
        color = AppSurface.card(),
        shape = shape,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier,
        content = content,
    )
}

@Composable
private fun BarIcon(icon: ImageVector, label: String, onClick: () -> Unit, tint: Color = MaterialTheme.colorScheme.onSurface) {
    IconButton(onClick = onClick, modifier = Modifier.size(48.dp)) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
    }
}

/**
 * The large title of a project (or of one of its folders) with its progress. The name wraps in full
 * here; the bar shows it on one line once it has scrolled away.
 *
 * @param projectName drawn small above a folder's [title]; null at the project's own level.
 * @param onMarkClick opens "Colour and emoji"; the mark is drawn only for a chosen colour or emoji.
 * @param onTitleBottomChanged bottom edge of the title inside this header, px.
 */
@Composable
internal fun DetailHeader(
    checklistId: Long,
    title: String,
    projectName: String?,
    colorIndex: Int?,
    emoji: String?,
    done: Int,
    total: Int,
    onMarkClick: (() -> Unit)?,
    onTitleBottomChanged: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 4dp over the list's own 16dp: the title stands on the 20dp edge of every large header.
    Column(modifier.fillMaxWidth().padding(horizontal = AppDimens.SpacingXs)) {
        if (projectName != null) {
            Text(
                text = projectName,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMd),
            modifier = Modifier.onGloballyPositioned {
                onTitleBottomChanged((it.positionInParent().y + it.size.height).toInt())
            },
        ) {
            if (onMarkClick != null && (colorIndex != null || !emoji.isNullOrBlank())) {
                val label = stringResource(Res.string.project_look_title)
                ProjectMark(
                    colorIndex = colorIndex,
                    emoji = emoji,
                    autoKey = checklistId,
                    size = 48.dp,
                    modifier = Modifier
                        .clip(MaterialTheme.shapes.medium)
                        .clickable(role = Role.Button, onClick = onMarkClick)
                        .semantics { contentDescription = label },
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
        }
        if (total > 0) {
            Text(
                text = if (done == total) {
                    stringResource(Res.string.detail_progress_all_done, total)
                } else {
                    stringResource(Res.string.detail_progress_short, total - done, done)
                },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp),
            )
            SegmentedProgress(
                done = done,
                total = total,
                color = GistiColors.projectContent(checklistId, colorIndex),
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                height = 12.dp,
                gap = 5.dp,
                // The line above says the same in words.
                modifier = Modifier.padding(top = 10.dp, bottom = 4.dp).clearAndSetSemantics {},
            )
        }
    }
}

/** With the app bar's own 4dp this puts the plates on the 12dp edge. */
private val BarEdge = 8.dp
