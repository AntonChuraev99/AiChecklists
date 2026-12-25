package com.antonchuraev.homesearchchecklist.feature.home.presentation.detail

import aichecklists.core.designsystem.generated.resources.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.NoteAdd
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PlaylistRemove
import androidx.compose.material.icons.outlined.RemoveDone
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppSwitch
import com.antonchuraev.homesearchchecklist.desingsystem.containers.AdaptiveSheetOrDialog
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import org.jetbrains.compose.resources.stringResource

/**
 * The settings of one project, behind ⋮ on its own screen and on its page of the Inbox tab. The ONE
 * sheet for both: a new project-level action is a row here.
 *
 * @param insideFolder the last row deletes the open folder instead of the whole checklist.
 * @param onLookClick "Colour and emoji"; null = no such row (classic layout, an open folder).
 * @param onShareClick null = no such row, where Share has a button of its own.
 * @param hostRows rows only one host has, drawn first ([OverflowMenuRow] each).
 */
@Composable
internal fun OverflowMenuSheet(
    separateCompleted: Boolean,
    autoDeleteCompleted: Boolean,
    hasCompletedItems: Boolean,
    foldersEnabled: Boolean,
    insideFolder: Boolean,
    isWeeklyMode: Boolean,
    onEditClick: () -> Unit,
    onLookClick: (() -> Unit)? = null,
    onFillClick: () -> Unit,
    onShareClick: (() -> Unit)? = null,
    onCreateFolder: () -> Unit,
    onToggleFoldersEnabled: () -> Unit,
    onDeleteCompletedItems: () -> Unit,
    onToggleAutoDeleteCompleted: () -> Unit,
    onToggleSeparateCompleted: () -> Unit,
    onDeleteClick: () -> Unit,
    onDismiss: () -> Unit,
    hostRows: @Composable () -> Unit = {},
) {
    AdaptiveSheetOrDialog(
        onDismiss = onDismiss,
        title = { Text(stringResource(Res.string.more_options)) },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppDimens.ScreenPaddingHorizontal)
                .padding(bottom = AppDimens.SpacingXxl)
        ) {
            hostRows()

            OverflowMenuRow(Icons.Outlined.Edit, stringResource(Res.string.checklist_edit_title), onEditClick)
            if (onLookClick != null) {
                OverflowMenuRow(Icons.Outlined.Palette, stringResource(Res.string.project_look_title), onLookClick)
            }
            OverflowMenuRow(Icons.Outlined.NoteAdd, stringResource(Res.string.fill_options_open), onFillClick)
            if (onShareClick != null) {
                OverflowMenuRow(Icons.Outlined.Share, stringResource(Res.string.share), onShareClick)
            }

            // Folders and the Weekly view are two groupings of the same flat list, never both.
            OverflowMenuRow(
                icon = Icons.Outlined.Folder,
                label = stringResource(Res.string.folders_toggle),
                onClick = onToggleFoldersEnabled,
                enabled = !isWeeklyMode,
                hint = if (isWeeklyMode) stringResource(Res.string.folders_toggle_weekly_hint) else null,
                checked = foldersEnabled,
            )
            if (foldersEnabled) {
                OverflowMenuRow(Icons.Outlined.CreateNewFolder, stringResource(Res.string.folder_create), onCreateFolder)
            }

            OverflowMenuRow(
                icon = Icons.Outlined.PlaylistRemove,
                label = stringResource(Res.string.delete_completed_items),
                onClick = onDeleteCompletedItems,
                enabled = hasCompletedItems,
            )
            OverflowMenuRow(
                icon = Icons.Outlined.RemoveDone,
                label = stringResource(Res.string.auto_delete_completed),
                onClick = onToggleAutoDeleteCompleted,
                labelColor = Color.Unspecified,
                checked = autoDeleteCompleted,
            )
            OverflowMenuRow(
                icon = Icons.Outlined.CheckCircle,
                label = stringResource(Res.string.separate_completed),
                onClick = onToggleSeparateCompleted,
                labelColor = Color.Unspecified,
                checked = separateCompleted,
            )
            OverflowMenuRow(
                icon = Icons.Outlined.Delete,
                // The call site branches on the same flag, so the label and the action cannot drift apart.
                label = stringResource(if (insideFolder) Res.string.folder_delete else Res.string.delete_checklist),
                onClick = onDeleteClick,
                iconColor = MaterialTheme.colorScheme.error,
                labelColor = MaterialTheme.colorScheme.error,
                divider = false,
            )
        }
    }
}

/** @param checked non-null draws a switch at the end; the whole row is its touch target. */
@Composable
internal fun OverflowMenuRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    iconColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    labelColor: Color = MaterialTheme.colorScheme.onSurface,
    hint: String? = null,
    checked: Boolean? = null,
    divider: Boolean = true,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = AppDimens.SpacingMd),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (enabled) iconColor else iconColor.copy(alpha = DISABLED_ALPHA),
            modifier = Modifier.size(24.dp),
        )
        Spacer(modifier = Modifier.width(AppDimens.SpacingMd))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) labelColor else labelColor.copy(alpha = DISABLED_ALPHA),
            )
            if (hint != null) {
                Text(
                    text = hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (checked != null) AppSwitch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
    if (divider) HorizontalDivider()
}

private const val DISABLED_ALPHA = 0.38f
