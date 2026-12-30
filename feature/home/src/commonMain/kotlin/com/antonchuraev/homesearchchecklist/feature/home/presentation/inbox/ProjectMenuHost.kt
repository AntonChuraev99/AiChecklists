package com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox

import aichecklists.core.designsystem.generated.resources.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import com.antonchuraev.homesearchchecklist.core.datastore.api.InboxDisplayOptions
import com.antonchuraev.homesearchchecklist.core.datastore.api.InboxLayout
import com.antonchuraev.homesearchchecklist.core.datastore.api.InboxSort
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.FillOptionsSheet
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.AddFillDialog
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.DisableFoldersConfirmationDialog
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.FillLimitDialog
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.FillTargetBottomSheet
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.OverflowMenuSheet
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.ProjectSheetChoiceRow
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.ProjectSheetHeader
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.ProjectSheetSection
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.ProjectSheetSwitchRow
import com.antonchuraev.homesearchchecklist.feature.home.presentation.projectmenu.ProjectMenuAction
import com.antonchuraev.homesearchchecklist.feature.home.presentation.projectmenu.ProjectMenuSettings
import com.antonchuraev.homesearchchecklist.feature.home.presentation.projectmenu.ProjectMenuStep
import org.jetbrains.compose.resources.stringResource

/** The settings sheet of the project [step] was opened for, and what its rows lead to. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProjectMenuHost(
    step: ProjectMenuStep,
    page: InboxPage,
    displayOptions: InboxDisplayOptions,
    onIntent: (InboxIntent) -> Unit,
) {
    val settings: ProjectMenuSettings = page.menu
    fun send(action: ProjectMenuAction) = onIntent(InboxIntent.OnProjectMenu(action))
    val dismiss = { send(ProjectMenuAction.Dismiss) }
    when (step) {
        is ProjectMenuStep.Menu -> OverflowMenuSheet(
            header = ProjectSheetHeader(page.checklistId, page.title, page.colorIndex, page.emoji),
            separateCompleted = settings.separateCompleted,
            autoDeleteCompleted = settings.autoDeleteCompleted,
            completedCount = settings.completedCount,
            foldersEnabled = settings.foldersEnabled,
            insideFolder = false,
            isWeeklyMode = settings.weekly,
            onEditClick = { send(ProjectMenuAction.Edit) },
            onLookClick = { onIntent(InboxIntent.OnProjectLookClick()) },
            onRenameClick = { onIntent(InboxIntent.OnRenameChecklistClick) },
            onOpenClick = { onIntent(InboxIntent.OnOpenCurrentChecklist) },
            onFillClick = { send(ProjectMenuAction.Fill) },
            onReminderClick = { send(ProjectMenuAction.Remind) },
            onShareClick = { send(ProjectMenuAction.Share) },
            onCreateFolder = { send(ProjectMenuAction.CreateFolder) },
            onToggleFoldersEnabled = { send(ProjectMenuAction.ToggleFolders) },
            onDeleteCompletedItems = { send(ProjectMenuAction.DeleteCompleted) },
            onToggleAutoDeleteCompleted = { send(ProjectMenuAction.ToggleAutoDelete) },
            onToggleSeparateCompleted = { send(ProjectMenuAction.ToggleSeparate) },
            onDeleteClick = { onIntent(InboxIntent.OnDeleteChecklistClick) },
            onDismiss = dismiss,
            hostView = { InboxViewRows(displayOptions, onIntent) },
        )

        is ProjectMenuStep.FillOptions -> FillOptionsSheet(
            onFillManually = { send(ProjectMenuAction.FillManually) },
            onFillViaAi = { send(ProjectMenuAction.FillViaAi) },
            onDismiss = dismiss,
            title = stringResource(Res.string.fill_options_title),
            fillManuallyLabel = stringResource(Res.string.fill_manually_title),
            fillManuallyDescription = stringResource(Res.string.fill_manually_desc),
            fillViaAiLabel = stringResource(Res.string.fill_via_ai_title),
            fillViaAiDescription = stringResource(Res.string.fill_via_ai_desc),
        )

        is ProjectMenuStep.FillTarget -> FillTargetBottomSheet(
            onFillMainChecklist = { send(ProjectMenuAction.FillMainViaAi) },
            onCreateNewFill = { send(ProjectMenuAction.FillNewViaAi) },
            onDismiss = dismiss,
        )

        is ProjectMenuStep.NewFill -> AddFillDialog(
            fillName = step.name,
            error = if (step.nameMissing) stringResource(Res.string.fill_error_name_required) else null,
            isLoading = step.creating,
            onNameChanged = { send(ProjectMenuAction.NewFillName(it)) },
            onDismiss = dismiss,
            onConfirm = { send(ProjectMenuAction.CreateFill) },
        )

        is ProjectMenuStep.FillLimit -> FillLimitDialog(
            maxFills = step.maxFills,
            onDismiss = dismiss,
            onUpgrade = { send(ProjectMenuAction.UpgradeFills) },
        )

        is ProjectMenuStep.ConfirmFlatten -> DisableFoldersConfirmationDialog(
            onConfirm = { send(ProjectMenuAction.FlattenFolders) },
            onDismiss = dismiss,
        )
    }
}

/**
 * How the Inbox tab draws every page of it: the same values as in [InboxDisplayOptionsSheet], stored once
 * for the app and not in the project, so they stand under a heading of their own.
 */
@Composable
private fun InboxViewRows(options: InboxDisplayOptions, onIntent: (InboxIntent) -> Unit) {
    ProjectSheetSection(stringResource(Res.string.project_sheet_section_inbox))
    ProjectSheetChoiceRow(
        label = stringResource(Res.string.inbox_display_sort),
        choices = listOf(
            InboxSort.MANUAL to stringResource(Res.string.inbox_display_sort_manual),
            InboxSort.NAME to stringResource(Res.string.inbox_display_sort_name),
            InboxSort.PRIORITY to stringResource(Res.string.inbox_display_sort_priority),
        ),
        selected = options.sort,
        onSelect = { onIntent(InboxIntent.OnSortSelected(it)) },
        tag = "project_sheet_sort",
    )
    ProjectSheetChoiceRow(
        label = stringResource(Res.string.inbox_display_layout),
        choices = listOf(
            InboxLayout.CARDS to stringResource(Res.string.inbox_display_layout_cards),
            InboxLayout.COMPACT to stringResource(Res.string.inbox_display_layout_compact),
        ),
        selected = options.layout,
        onSelect = { onIntent(InboxIntent.OnLayoutSelected(it)) },
        tag = "project_sheet_layout",
    )
    ProjectSheetSwitchRow(
        label = stringResource(Res.string.inbox_display_group_by_date),
        checked = options.groupByDate,
        onToggle = { onIntent(InboxIntent.OnGroupByDateChanged(!options.groupByDate)) },
        tag = "project_sheet_by_date",
    )
    ProjectSheetSwitchRow(
        label = stringResource(Res.string.inbox_display_show_completed),
        checked = options.showCompleted,
        onToggle = { onIntent(InboxIntent.OnShowCompletedChanged(!options.showCompleted)) },
        tag = "project_sheet_show_completed",
    )
}
