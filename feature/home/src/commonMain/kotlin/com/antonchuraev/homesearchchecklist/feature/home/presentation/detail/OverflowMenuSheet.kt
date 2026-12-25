package com.antonchuraev.homesearchchecklist.feature.home.presentation.detail

import aichecklists.core.designsystem.generated.resources.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.NoteAdd
import androidx.compose.material.icons.outlined.RemoveDone
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppSwitch
import com.antonchuraev.homesearchchecklist.desingsystem.components.PlatformBackHandler
import com.antonchuraev.homesearchchecklist.desingsystem.components.ProjectMark
import com.antonchuraev.homesearchchecklist.desingsystem.containers.AdaptiveSheetOrDialog
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet.LargeFontScale
import com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet.SheetChevron
import com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet.TaskSheetIcons
import com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet.TaskSheetRow
import com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet.taskSheetText
import org.jetbrains.compose.resources.stringResource

/** The project a sheet is about. @property mark false for the system Inbox and for an open folder. */
internal data class ProjectSheetHeader(
    val checklistId: Long,
    val name: String,
    val colorIndex: Int? = null,
    val emoji: String? = null,
    val mark: Boolean = true,
)

/**
 * The project sheet, behind ⋮ on the project's own screen and on its page of the Inbox tab. The ONE sheet
 * for both: its name and look, three things done to the whole list, "List view" and the ways to remove.
 * How the list is drawn stands on the "List view" page of the same sheet.
 *
 * @param completedCount 0 leaves "Delete completed" disabled.
 * @param insideFolder the last row deletes the open folder instead of the whole project.
 * @param onEditClick the editor: name, colour, emoji and the tasks.
 * @param onLookClick a tap on the mark; null = the mark is only drawn.
 * @param onRenameClick a tap on the name; null = the name leads to [onEditClick] as the pencil does.
 * @param onOpenClick "Open project"; null = the sheet stands over the project's own screen.
 * @param hostView rows of "List view" that only one host has, drawn first ([ProjectSheetSection],
 *   [ProjectSheetChoiceRow], [ProjectSheetSwitchRow]).
 */
@Composable
internal fun OverflowMenuSheet(
    header: ProjectSheetHeader,
    separateCompleted: Boolean,
    autoDeleteCompleted: Boolean,
    completedCount: Int,
    foldersEnabled: Boolean,
    insideFolder: Boolean,
    isWeeklyMode: Boolean,
    onEditClick: () -> Unit,
    onFillClick: () -> Unit,
    onShareClick: () -> Unit,
    onReminderClick: () -> Unit,
    onCreateFolder: () -> Unit,
    onToggleFoldersEnabled: () -> Unit,
    onDeleteCompletedItems: () -> Unit,
    onToggleAutoDeleteCompleted: () -> Unit,
    onToggleSeparateCompleted: () -> Unit,
    onDeleteClick: () -> Unit,
    onDismiss: () -> Unit,
    onLookClick: (() -> Unit)? = null,
    onRenameClick: (() -> Unit)? = null,
    onOpenClick: (() -> Unit)? = null,
    hostView: (@Composable () -> Unit)? = null,
) {
    var listView by rememberSaveable { mutableStateOf(false) }
    AdaptiveSheetOrDialog(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SheetPadding)
                .padding(bottom = AppDimens.SpacingXl),
        ) {
            if (listView) {
                PlatformBackHandler(enabled = true) { listView = false }
                ListViewTitle(onBack = { listView = false })
                hostView?.invoke()
                if (hostView != null) ProjectSheetSection(stringResource(Res.string.project_sheet_section_project))
                ProjectSheetSwitchRow(
                    label = stringResource(Res.string.separate_completed),
                    checked = separateCompleted,
                    onToggle = onToggleSeparateCompleted,
                    tag = "project_sheet_separate",
                )
                // Folders and the Weekly view are two groupings of the same flat list, never both.
                ProjectSheetSwitchRow(
                    label = stringResource(Res.string.folders_toggle),
                    checked = foldersEnabled,
                    onToggle = onToggleFoldersEnabled,
                    tag = "project_sheet_folders",
                    enabled = !isWeeklyMode,
                    hint = if (isWeeklyMode) stringResource(Res.string.folders_toggle_weekly_hint) else null,
                )
                if (foldersEnabled) {
                    TaskSheetRow(
                        icon = Icons.Outlined.CreateNewFolder,
                        label = stringResource(Res.string.folder_create),
                        onClick = onCreateFolder,
                        modifier = Modifier.testTag("project_sheet_new_folder"),
                    )
                }
                // Last and apart: the only switch here that destroys something.
                ProjectSheetSection(stringResource(Res.string.project_sheet_section_delete))
                ProjectSheetSwitchRow(
                    label = stringResource(Res.string.auto_delete_completed),
                    checked = autoDeleteCompleted,
                    onToggle = onToggleAutoDeleteCompleted,
                    tag = "project_sheet_auto_delete",
                    hint = stringResource(Res.string.auto_delete_completed_hint),
                )
            } else {
                Header(header, onLookClick, onRenameClick, onEditClick)
                Tiles(onShareClick, onReminderClick, onFillClick)
                if (onOpenClick != null) {
                    TaskSheetRow(
                        icon = Icons.AutoMirrored.Outlined.OpenInNew,
                        label = stringResource(Res.string.inbox_open_project_action),
                        onClick = onOpenClick,
                        modifier = Modifier.testTag("project_sheet_open"),
                    )
                }
                TaskSheetRow(
                    icon = Icons.AutoMirrored.Outlined.Sort,
                    label = stringResource(Res.string.project_sheet_view),
                    onClick = { listView = true },
                    modifier = Modifier.testTag("project_sheet_view"),
                    trailing = { SheetChevron() },
                )
                val nothingDone = completedCount == 0
                TaskSheetRow(
                    icon = Icons.Outlined.RemoveDone,
                    label = stringResource(Res.string.delete_completed_items),
                    onClick = onDeleteCompletedItems.takeUnless { nothingDone },
                    modifier = Modifier.testTag("project_sheet_clear_done").alpha(if (nothingDone) DISABLED_ALPHA else 1f),
                    trailing = {
                        if (!nothingDone) Text(
                            text = completedCount.toString(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                )
                TaskSheetRow(
                    icon = TaskSheetIcons.Trash,
                    iconTint = MaterialTheme.colorScheme.error,
                    // The call site branches on the same flag, so the label and the action cannot drift apart.
                    label = stringResource(if (insideFolder) Res.string.folder_delete else Res.string.inbox_project_delete),
                    labelColor = MaterialTheme.colorScheme.error,
                    onClick = onDeleteClick,
                    modifier = Modifier.testTag("project_sheet_delete"),
                )
            }
        }
    }
}

@Composable
private fun Header(
    project: ProjectSheetHeader,
    onLookClick: (() -> Unit)?,
    onRenameClick: (() -> Unit)?,
    onEditClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = AppDimens.SpacingMd),
        // A long name goes down from the mark, not around it.
        verticalAlignment = Alignment.Top,
    ) {
        if (project.mark) {
            val lookLabel = stringResource(Res.string.project_look_title)
            ProjectMark(
                colorIndex = project.colorIndex,
                emoji = project.emoji,
                autoKey = project.checklistId,
                size = 48.dp,
                modifier = if (onLookClick == null) {
                    Modifier
                } else {
                    Modifier
                        .testTag("project_sheet_look")
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(role = Role.Button, onClick = onLookClick)
                        .semantics { contentDescription = lookLabel }
                },
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .testTag("project_sheet_name")
                .clip(RoundedCornerShape(12.dp))
                .clickable(
                    onClickLabel = stringResource(if (onRenameClick == null) Res.string.checklist_edit_title else Res.string.checklist_rename),
                    role = Role.Button,
                    onClick = onRenameClick ?: onEditClick,
                )
                .heightIn(min = AppDimens.MinTouchTarget)
                .padding(start = if (project.mark) 14.dp else 0.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = project.name,
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
            // In large letters it takes the room of a row, and the pencil says the same.
            if (LocalDensity.current.fontScale < LargeFontScale) Text(
                text = stringResource(if (project.mark) Res.string.project_sheet_look_hint else Res.string.project_sheet_name_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        // The glyph stands on the sheet's edge, its target reaches past it.
        IconButton(onClick = onEditClick, modifier = Modifier.offset(x = 12.dp).testTag("project_sheet_edit")) {
            Icon(
                imageVector = Icons.Outlined.Edit,
                contentDescription = stringResource(Res.string.checklist_edit_title),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

private class SheetTile(val icon: ImageVector, val label: String, val tag: String, val onClick: () -> Unit)

@Composable
private fun Tiles(onShareClick: () -> Unit, onReminderClick: () -> Unit, onFillClick: () -> Unit) {
    val tiles = listOf(
        SheetTile(Icons.Outlined.Share, stringResource(Res.string.share), "project_sheet_share", onShareClick),
        SheetTile(TaskSheetIcons.Bell, stringResource(Res.string.detail_item_action_remind), "project_sheet_remind", onReminderClick),
        SheetTile(Icons.Outlined.NoteAdd, stringResource(Res.string.project_sheet_fill), "project_sheet_fill", onFillClick),
    )
    val measurer = rememberTextMeasurer()
    val style = tileText()
    BoxWithConstraints(Modifier.fillMaxWidth().padding(bottom = AppDimens.SpacingMd)) {
        val room = (constraints.maxWidth - with(LocalDensity.current) { (AppDimens.SpacingSm * 2).roundToPx() }) / tiles.size -
            with(LocalDensity.current) { (AppDimens.SpacingXs * 2).roundToPx() }
        // Words too wide for a third of the row get all of it, the icon beside them.
        val wide = tiles.any { measurer.measure(it.label, style, softWrap = false).size.width > room }
        Column(verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingSm)) {
            tiles.chunked(if (wide) 1 else tiles.size).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSm),
                ) {
                    row.forEach { tile -> Tile(tile, wide, Modifier.weight(1f).fillMaxHeight()) }
                }
            }
        }
    }
}

@Composable
private fun tileText() = MaterialTheme.typography.labelLarge.copy(
    fontSize = 14.sp, lineHeight = 18.sp, letterSpacing = 0.sp, fontWeight = FontWeight.SemiBold,
)

@Composable
private fun Tile(tile: SheetTile, wide: Boolean, modifier: Modifier) {
    val frame = modifier
        .testTag(tile.tag)
        .clip(RoundedCornerShape(20.dp))
        .background(AppSurface.recessed())
        .clickable(role = Role.Button, onClick = tile.onClick)
    val icon = @Composable {
        Icon(tile.icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(24.dp))
    }
    val label = @Composable {
        Text(
            text = tile.label,
            style = tileText(),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
    }
    if (wide) {
        Row(
            modifier = frame.heightIn(min = 56.dp).padding(horizontal = AppDimens.SpacingLg, vertical = AppDimens.SpacingSm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            icon()
            label()
        }
    } else {
        Column(
            modifier = frame.heightIn(min = 76.dp).padding(horizontal = AppDimens.SpacingXs, vertical = AppDimens.SpacingSm),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
        ) {
            icon()
            label()
        }
    }
}

@Composable
private fun ListViewTitle(onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = AppDimens.SpacingSm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingXs),
    ) {
        IconButton(onClick = onBack, modifier = Modifier.offset(x = (-12).dp).testTag("project_sheet_back")) {
            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(Res.string.back))
        }
        Text(
            text = stringResource(Res.string.project_sheet_view),
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
    }
}

/** Whose settings the rows below are: every Inbox page's, or this project's own. */
@Composable
internal fun ProjectSheetSection(text: String) = Text(
    text = text,
    style = MaterialTheme.typography.labelLarge,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.padding(top = AppDimens.SpacingMd, bottom = AppDimens.SpacingXs).semantics { heading() },
)

/** The whole row is the switch's touch target. */
@Composable
internal fun ProjectSheetSwitchRow(
    label: String,
    checked: Boolean,
    onToggle: () -> Unit,
    tag: String,
    enabled: Boolean = true,
    hint: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch) { onToggle() }
            .heightIn(min = 56.dp)
            .padding(vertical = AppDimens.SpacingXs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMd),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = label,
                style = taskSheetText(),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.alpha(if (enabled) 1f else DISABLED_ALPHA),
            )
            if (hint != null) {
                Text(text = hint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        AppSwitch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

/** "Order: Manual ›": the choices open in a menu over the row. */
@Composable
internal fun <T> ProjectSheetChoiceRow(
    label: String,
    choices: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    tag: String,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        TaskSheetRow(
            icon = null,
            label = label,
            value = choices.first { it.first == selected }.second,
            onClick = { open = true },
            modifier = Modifier.heightIn(min = 56.dp).testTag(tag),
            trailing = { SheetChevron() },
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            choices.forEach { (choice, text) ->
                DropdownMenuItem(
                    text = { Text(text, style = MaterialTheme.typography.bodyLarge) },
                    trailingIcon = if (choice == selected) {
                        { Icon(Icons.Outlined.Check, contentDescription = null) }
                    } else {
                        null
                    },
                    onClick = {
                        open = false
                        onSelect(choice)
                    },
                    modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget).testTag("${tag}_${choice.toString().lowercase()}"),
                )
            }
        }
    }
}

private val SheetPadding = 20.dp
private const val DISABLED_ALPHA = 0.38f
