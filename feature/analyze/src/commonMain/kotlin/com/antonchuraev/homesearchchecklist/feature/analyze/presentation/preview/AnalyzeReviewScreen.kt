package com.antonchuraev.homesearchchecklist.feature.analyze.presentation.preview

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.analyze_dates_left_in_text
import aichecklists.core.designsystem.generated.resources.analyze_preview_add_item_hint
import aichecklists.core.designsystem.generated.resources.analyze_preview_creating
import aichecklists.core.designsystem.generated.resources.analyze_preview_folder_hint
import aichecklists.core.designsystem.generated.resources.analyze_preview_name_label
import aichecklists.core.designsystem.generated.resources.analyze_review_add_to
import aichecklists.core.designsystem.generated.resources.analyze_review_add_to_project
import aichecklists.core.designsystem.generated.resources.analyze_review_already_in
import aichecklists.core.designsystem.generated.resources.analyze_review_change_project
import aichecklists.core.designsystem.generated.resources.analyze_review_from
import aichecklists.core.designsystem.generated.resources.analyze_review_from_photo
import aichecklists.core.designsystem.generated.resources.analyze_review_from_voice
import aichecklists.core.designsystem.generated.resources.analyze_review_leave_discard
import aichecklists.core.designsystem.generated.resources.analyze_review_leave_save
import aichecklists.core.designsystem.generated.resources.analyze_review_leave_text
import aichecklists.core.designsystem.generated.resources.analyze_review_leave_title
import aichecklists.core.designsystem.generated.resources.analyze_review_make_list
import aichecklists.core.designsystem.generated.resources.analyze_review_make_new_instead
import aichecklists.core.designsystem.generated.resources.analyze_review_no_room
import aichecklists.core.designsystem.generated.resources.analyze_review_note_new
import aichecklists.core.designsystem.generated.resources.analyze_review_note_one_there
import aichecklists.core.designsystem.generated.resources.analyze_review_note_project
import aichecklists.core.designsystem.generated.resources.analyze_review_note_some_there
import aichecklists.core.designsystem.generated.resources.analyze_review_photo_description
import aichecklists.core.designsystem.generated.resources.analyze_review_picker_new
import aichecklists.core.designsystem.generated.resources.analyze_review_picker_title
import aichecklists.core.designsystem.generated.resources.analyze_review_room_left
import aichecklists.core.designsystem.generated.resources.analyze_review_title_file
import aichecklists.core.designsystem.generated.resources.analyze_review_title_link
import aichecklists.core.designsystem.generated.resources.analyze_review_title_photo
import aichecklists.core.designsystem.generated.resources.analyze_review_title_voice
import aichecklists.core.designsystem.generated.resources.attachment_fullscreen_close_cd
import aichecklists.core.designsystem.generated.resources.due_chip_clear_a11y
import aichecklists.core.designsystem.generated.resources.items_count
import aichecklists.core.designsystem.generated.resources.ok
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.core.common.api.currentTimeMillis
import com.antonchuraev.homesearchchecklist.desingsystem.components.AddItemInputField
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButton
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButtonText
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppRoundCheckbox
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppTextField
import com.antonchuraev.homesearchchecklist.desingsystem.components.GroupPosition
import com.antonchuraev.homesearchchecklist.desingsystem.components.PlatformBackHandler
import com.antonchuraev.homesearchchecklist.desingsystem.components.ProjectMark
import com.antonchuraev.homesearchchecklist.desingsystem.components.StartActionRow
import com.antonchuraev.homesearchchecklist.desingsystem.components.groupPositionOf
import com.antonchuraev.homesearchchecklist.desingsystem.components.groupSegment
import com.antonchuraev.homesearchchecklist.desingsystem.containers.AdaptiveSheetOrDialog
import com.antonchuraev.homesearchchecklist.desingsystem.containers.adaptiveContentWidth
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.dates.FoundItemDate
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.model.ReviewSource
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.model.ReviewSourceKind
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.tree.ChecklistTree
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.label
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.resolveDueLabel
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private val MaxPhotoHeight = 272.dp
private val MinPhotoHeight = 132.dp

/** Title, destination, the first items and the buttons: the photo gets what is left of the screen. */
private val RoomUnderPhoto = 528.dp
private val SheetCorner = 32.dp
private val MainButtonHeight = 60.dp
private val LeadingSlot = 56.dp
private val DateIconSize = 18.dp

/**
 * A new list before it is saved: the photo it was read from (or one quiet line naming the source),
 * the items as rows to keep or leave out, and where they go. Back asks before the list is dropped.
 */
@Composable
internal fun AnalyzeReviewScreen(
    state: AnalyzeResultPreviewScreenState,
    onIntent: (AnalyzeResultPreviewScreenIntent) -> Unit,
) {
    val source = state.reviewSource ?: return
    val listState = rememberLazyListState()

    PlatformBackHandler(enabled = true) { onIntent(AnalyzeResultPreviewScreenIntent.OnBackClick) }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                contentPadding = PaddingValues(bottom = AppDimens.SpacingLg),
            ) {
                item(key = "header") {
                    ReviewHeader(state.photo, onClose = { onIntent(AnalyzeResultPreviewScreenIntent.OnBackClick) })
                }
                item(key = "title") { ReviewTitle(state, source) }
                reviewBody(state, onIntent)
            }

            // Rows must not run under the clock once the photo has scrolled away.
            val pastHeader by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 } }
            if (pastHeader) {
                Spacer(
                    Modifier
                        .fillMaxWidth()
                        .windowInsetsTopHeight(WindowInsets.statusBars)
                        .background(MaterialTheme.colorScheme.background),
                )
            }

            state.error?.let { error ->
                Snackbar(
                    modifier = Modifier.align(Alignment.BottomCenter).padding(AppDimens.SpacingLg),
                    action = {
                        TextButton(onClick = { onIntent(AnalyzeResultPreviewScreenIntent.OnDismissError) }) {
                            Text(stringResource(Res.string.ok))
                        }
                    },
                ) { Text(error) }
            }
        }
        ReviewDock(state, onIntent)
    }

    if (state.isProjectPickerOpen) {
        ReviewProjectPicker(
            projects = state.projects,
            onSelect = { onIntent(AnalyzeResultPreviewScreenIntent.OnProjectSelected(it)) },
            onDismiss = { onIntent(AnalyzeResultPreviewScreenIntent.OnDismissProjectPicker) },
        )
    }
    if (state.isLeaveDialogOpen) ReviewLeaveDialog(onIntent)
}

/** The photo under the status bar with the page rising over it, or just the round close button. */
@Composable
private fun ReviewHeader(photo: ImageBitmap?, onClose: () -> Unit) {
    val screenHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    val photoHeight = (screenHeight - RoomUnderPhoto).coerceIn(MinPhotoHeight, MaxPhotoHeight)
    Box(Modifier.fillMaxWidth()) {
        if (photo != null) {
            Image(
                bitmap = photo,
                contentDescription = stringResource(Res.string.analyze_review_photo_description),
                contentScale = ContentScale.Crop,
                // A list is read from its top.
                alignment = Alignment.TopCenter,
                modifier = Modifier.fillMaxWidth().height(photoHeight),
            )
            Spacer(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(SheetCorner)
                    .clip(RoundedCornerShape(topStart = SheetCorner, topEnd = SheetCorner))
                    .background(MaterialTheme.colorScheme.background),
            )
        }
        Surface(
            onClick = onClose,
            shape = CircleShape,
            color = AppSurface.card(),
            contentColor = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .statusBarsPadding()
                .padding(start = AppDimens.SpacingMd, top = AppDimens.SpacingSm, bottom = AppDimens.SpacingSm)
                .size(48.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Close, contentDescription = stringResource(Res.string.attachment_fullscreen_close_cd))
            }
        }
    }
}

@Composable
private fun ReviewTitle(state: AnalyzeResultPreviewScreenState, source: ReviewSource) {
    val total = state.editableItems.size + state.overflowItems.size
    val title = pluralStringResource(
        when (source.kind) {
            ReviewSourceKind.Photo -> Res.plurals.analyze_review_title_photo
            ReviewSourceKind.Pdf -> Res.plurals.analyze_review_title_file
            ReviewSourceKind.Link -> Res.plurals.analyze_review_title_link
            ReviewSourceKind.Voice -> Res.plurals.analyze_review_title_voice
            ReviewSourceKind.Text -> Res.plurals.items_count
        },
        total,
        total,
    )
    val label = source.label
    val sourceLine = when {
        label != null -> stringResource(Res.string.analyze_review_from, label)
        // The photo itself is on the screen; words only when it could not be shown.
        source.kind == ReviewSourceKind.Photo && state.photo == null -> stringResource(Res.string.analyze_review_from_photo)
        source.kind == ReviewSourceKind.Voice -> stringResource(Res.string.analyze_review_from_voice)
        else -> null
    }
    Column(
        Modifier
            .adaptiveContentWidth()
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(top = AppDimens.SpacingXs, bottom = AppDimens.SpacingLg),
    ) {
        if (sourceLine != null) {
            Text(
                text = sourceLine,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = AppDimens.SpacingXs),
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = reviewNote(state),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp),
        )
        state.summary?.takeIf { it.isNotBlank() }?.let { summary ->
            Text(
                text = summary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = AppDimens.SpacingSm),
            )
        }
    }
}

@Composable
private fun reviewNote(state: AnalyzeResultPreviewScreenState): String {
    val project = state.targetProject
        ?: return stringResource(if (state.showsFolders) Res.string.analyze_preview_folder_hint else Res.string.analyze_review_note_new)
    val there = state.rows.filter { it.alreadyThere }
    return when (there.size) {
        0 -> stringResource(Res.string.analyze_review_note_project, project.name)
        1 -> stringResource(Res.string.analyze_review_note_one_there, there.first().text, project.name)
        else -> pluralStringResource(Res.plurals.analyze_review_note_some_there, there.size, there.size, project.name)
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.reviewBody(
    state: AnalyzeResultPreviewScreenState,
    onIntent: (AnalyzeResultPreviewScreenIntent) -> Unit,
) {
    val project = state.targetProject
    item(key = "destination") {
        Column(Modifier.reviewWidth().padding(bottom = AppDimens.SpacingMd)) {
            if (project != null) {
                StartActionRow(
                    leading = { ReviewProjectMark(project) },
                    text = project.name,
                    supporting = stringResource(Res.string.analyze_review_change_project),
                    onClick = { onIntent(AnalyzeResultPreviewScreenIntent.OnOpenProjectPicker) },
                    position = GroupPosition.Single,
                    modifier = Modifier.testTag("review_destination"),
                )
            } else {
                AppTextField(
                    value = state.checklistName,
                    onValueChange = { onIntent(AnalyzeResultPreviewScreenIntent.OnChecklistNameChanged(it)) },
                    label = stringResource(Res.string.analyze_preview_name_label),
                    modifier = Modifier.fillMaxWidth(),
                    showClearButton = true,
                )
                if (state.aiReturnedFolders) {
                    UseFoldersToggle(
                        checked = state.useFolders,
                        onCheckedChange = { onIntent(AnalyzeResultPreviewScreenIntent.OnUseFoldersChanged(it)) },
                        modifier = Modifier.padding(top = AppDimens.SpacingSm),
                    )
                }
            }
        }
    }

    if (state.showsFolders) {
        itemsIndexed(state.structuredItems, key = { _, item -> "node-${item.id}" }) { _, item ->
            val depth = (ChecklistTree.ancestorPath(state.structuredItems, item.id).size - 1).coerceAtLeast(0)
            val date = state.folderDates[item.id]
            StructuredItemCard(
                item = if (date == null) item else item.withText(date.title),
                depth = depth,
                modifier = Modifier.reviewWidth().padding(bottom = AppDimens.SpacingSm),
                supporting = {
                    date?.let { ReviewDate(it) { onIntent(AnalyzeResultPreviewScreenIntent.OnTakeDateOff(item.text)) } }
                },
            )
        }
        return
    }

    itemsIndexed(state.rows, key = { index, row -> "row-$index-${row.text.hashCode()}" }) { index, row ->
        ReviewItemRow(
            row = row,
            projectName = project?.name,
            position = groupPositionOf(index, state.rows.size),
            onToggle = { onIntent(AnalyzeResultPreviewScreenIntent.OnToggleItem(index)) },
            onTakeDateOff = { onIntent(AnalyzeResultPreviewScreenIntent.OnTakeDateOff(row.text)) },
            modifier = Modifier.reviewWidth(),
        )
    }
    item(key = "add") {
        Box(Modifier.reviewWidth().padding(top = AppDimens.SpacingMd)) {
            AddItemInputField(
                text = state.newItemText,
                onTextChange = { onIntent(AnalyzeResultPreviewScreenIntent.OnNewItemTextChange(it)) },
                onAdd = { onIntent(AnalyzeResultPreviewScreenIntent.OnAddItem) },
                placeholder = stringResource(Res.string.analyze_preview_add_item_hint),
            )
        }
    }
    if (state.hasOverflow) {
        item(key = "overflow") {
            OverflowHeader(
                count = state.overflowItems.size,
                expanded = state.isOverflowExpanded,
                onToggle = { onIntent(AnalyzeResultPreviewScreenIntent.OnToggleOverflowExpanded) },
                onAddAll = { onIntent(AnalyzeResultPreviewScreenIntent.OnAddAllOverflowItems) },
                modifier = Modifier.reviewWidth(),
            )
        }
        if (state.isOverflowExpanded) {
            itemsIndexed(state.overflowItems, key = { index, text -> "over-$index-${text.hashCode()}" }) { index, text ->
                OverflowItemCard(
                    text = text,
                    onAdd = { onIntent(AnalyzeResultPreviewScreenIntent.OnAddOverflowItem(index)) },
                    modifier = Modifier.reviewWidth().padding(bottom = AppDimens.SpacingSm),
                )
            }
        }
    }
}

@Composable
private fun Modifier.reviewWidth(): Modifier =
    adaptiveContentWidth().fillMaxWidth().padding(horizontal = AppDimens.SpacingMd)

/** One found item: a tap leaves it out, another one takes it back. */
@Composable
private fun ReviewItemRow(
    row: ReviewRow,
    projectName: String?,
    position: GroupPosition,
    onToggle: () -> Unit,
    onTakeDateOff: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .groupSegment(position)
            .toggleable(value = row.included, role = Role.Checkbox, onValueChange = { onToggle() })
            .heightIn(min = 56.dp)
            .padding(end = AppDimens.SpacingLg),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.width(LeadingSlot)) {
            AppRoundCheckbox(checked = row.included)
        }
        Column(Modifier.weight(1f).padding(vertical = AppDimens.SpacingSm)) {
            Text(
                text = row.title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (row.included) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                textDecoration = if (row.included) TextDecoration.None else TextDecoration.LineThrough,
            )
            if (row.alreadyThere && projectName != null) {
                Text(
                    text = stringResource(Res.string.analyze_review_already_in, projectName),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            row.date?.let { ReviewDate(it, onTakeDateOff) }
        }
    }
}

/** When the item will be due. A tap takes the date off, and its words come back into the item. */
@Composable
private fun ReviewDate(date: FoundItemDate, onTakeOff: () -> Unit) {
    val now = LocalReviewNow.current ?: remember { currentTimeMillis() }
    val label = resolveDueLabel(reminderAt = date.dueAt, repeatRule = null, nowMillis = now)?.label().orEmpty()
    val takeOff = stringResource(Res.string.due_chip_clear_a11y)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingXs),
        modifier = Modifier
            .clip(CircleShape)
            .clickable(role = Role.Button, onClickLabel = takeOff, onClick = onTakeOff)
            .heightIn(min = AppDimens.MinTouchTarget)
            .testTag("review_date"),
    ) {
        Icon(
            Icons.Outlined.Notifications,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(DateIconSize),
        )
        Text(text = label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Icon(
            Icons.Outlined.Close,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = AppDimens.SpacingXs, end = AppDimens.SpacingSm).size(DateIconSize),
        )
    }
}

/** The clock of the date labels, fixed by the screenshot tests; null = now. */
internal val LocalReviewNow = staticCompositionLocalOf<Long?> { null }

/** What the main button does, the other way to save, and why saving is not possible when it is not. */
@Composable
private fun ReviewDock(
    state: AnalyzeResultPreviewScreenState,
    onIntent: (AnalyzeResultPreviewScreenIntent) -> Unit,
) {
    val project = state.targetProject
    val count = state.selectedCount
    Box(
        Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars)),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .reviewWidth()
                .padding(top = AppDimens.SpacingSm, bottom = AppDimens.SpacingSm),
        ) {
            if (state.isOverLimit) {
                Text(
                    text = if (state.roomLeft == 0) {
                        stringResource(Res.string.analyze_review_no_room)
                    } else {
                        pluralStringResource(Res.plurals.analyze_review_room_left, state.roomLeft, state.roomLeft)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(bottom = AppDimens.SpacingSm),
                )
            }
            state.datesLeftInText?.takeUnless { state.isOverLimit }?.let { left ->
                Text(
                    text = pluralStringResource(Res.plurals.analyze_dates_left_in_text, left.count, left.count, left.limit),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(bottom = AppDimens.SpacingSm),
                )
            }
            AppButton(
                text = when {
                    state.isCreating -> stringResource(Res.string.analyze_preview_creating)
                    project != null -> stringResource(Res.string.analyze_review_add_to, count, project.name)
                    else -> pluralStringResource(Res.plurals.analyze_review_make_list, count, count)
                },
                onClick = { onIntent(AnalyzeResultPreviewScreenIntent.OnCreateChecklist) },
                enabled = !state.isCreating && !state.isOverLimit && count > 0 &&
                    (project != null || state.checklistName.isNotBlank()),
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth().heightIn(min = MainButtonHeight).testTag("review_save"),
            )
            when {
                project != null -> AppButtonText(
                    text = stringResource(Res.string.analyze_review_make_new_instead),
                    onClick = { onIntent(AnalyzeResultPreviewScreenIntent.OnProjectSelected(null)) },
                )
                state.projects.isNotEmpty() -> AppButtonText(
                    text = stringResource(Res.string.analyze_review_add_to_project),
                    onClick = { onIntent(AnalyzeResultPreviewScreenIntent.OnOpenProjectPicker) },
                )
            }
        }
    }
}

@Composable
private fun ReviewProjectMark(project: Checklist) {
    ProjectMark(
        autoKey = project.id,
        colorIndex = project.colorIndex,
        emoji = project.emoji,
        size = 36.dp,
    ) { Text(project.name.trim().take(1).uppercase()) }
}

/** The project choice: a new list first, then every project. */
@Composable
private fun ReviewProjectPicker(
    projects: List<Checklist>,
    onSelect: (Long?) -> Unit,
    onDismiss: () -> Unit,
) {
    val title = stringResource(Res.string.analyze_review_picker_title)
    AdaptiveSheetOrDialog(onDismiss = onDismiss, scrollable = false) { ReviewProjectPickerContent(title, projects, onSelect) }
}

@Composable
internal fun ReviewProjectPickerContent(title: String, projects: List<Checklist>, onSelect: (Long?) -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxWidth().navigationBarsPadding(),
        contentPadding = PaddingValues(start = AppDimens.SpacingMd, end = AppDimens.SpacingMd, bottom = AppDimens.SpacingLg),
    ) {
        item(key = "title") {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .padding(horizontal = AppDimens.SpacingSm)
                    .padding(bottom = AppDimens.SpacingMd)
                    .semantics { heading() },
            )
        }
        item(key = "new") {
            StartActionRow(
                icon = Icons.Outlined.Add,
                text = stringResource(Res.string.analyze_review_picker_new),
                onClick = { onSelect(null) },
                position = groupPositionOf(0, projects.size + 1),
            )
        }
        itemsIndexed(projects, key = { _, project -> project.id }) { index, project ->
            StartActionRow(
                leading = { ReviewProjectMark(project) },
                text = project.name,
                onClick = { onSelect(project.id) },
                position = groupPositionOf(index + 1, projects.size + 1),
            )
        }
    }
}

@Composable
private fun ReviewLeaveDialog(onIntent: (AnalyzeResultPreviewScreenIntent) -> Unit) {
    AlertDialog(
        onDismissRequest = { onIntent(AnalyzeResultPreviewScreenIntent.OnDismissLeaveDialog) },
        title = { Text(stringResource(Res.string.analyze_review_leave_title)) },
        text = { Text(stringResource(Res.string.analyze_review_leave_text)) },
        confirmButton = {
            AppButtonText(
                text = stringResource(Res.string.analyze_review_leave_save),
                onClick = { onIntent(AnalyzeResultPreviewScreenIntent.OnSaveBeforeLeave) },
            )
        },
        dismissButton = {
            AppButtonText(
                text = stringResource(Res.string.analyze_review_leave_discard),
                onClick = { onIntent(AnalyzeResultPreviewScreenIntent.OnLeaveWithoutSaving) },
            )
        },
        containerColor = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.large,
    )
}
