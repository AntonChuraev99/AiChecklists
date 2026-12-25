package com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox

import aichecklists.core.designsystem.generated.resources.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.FillOptionsSheet
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.AddFillDialog
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.DisableFoldersConfirmationDialog
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.FillLimitDialog
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.FillTargetBottomSheet
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.OverflowMenuRow
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.OverflowMenuSheet
import com.antonchuraev.homesearchchecklist.feature.home.presentation.projectmenu.ProjectMenuAction
import com.antonchuraev.homesearchchecklist.feature.home.presentation.projectmenu.ProjectMenuSettings
import com.antonchuraev.homesearchchecklist.feature.home.presentation.projectmenu.ProjectMenuStep
import org.jetbrains.compose.resources.stringResource

/** The settings sheet of the project [step] was opened for, and what its rows lead to. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProjectMenuHost(step: ProjectMenuStep, settings: ProjectMenuSettings, onIntent: (InboxIntent) -> Unit) {
    fun send(action: ProjectMenuAction) = onIntent(InboxIntent.OnProjectMenu(action))
    val dismiss = { send(ProjectMenuAction.Dismiss) }
    when (step) {
        is ProjectMenuStep.Menu -> OverflowMenuSheet(
            separateCompleted = settings.separateCompleted,
            autoDeleteCompleted = settings.autoDeleteCompleted,
            hasCompletedItems = settings.hasCompleted,
            foldersEnabled = settings.foldersEnabled,
            insideFolder = false,
            isWeeklyMode = settings.weekly,
            onEditClick = { send(ProjectMenuAction.Edit) },
            onLookClick = { onIntent(InboxIntent.OnProjectLookClick()) },
            onFillClick = { send(ProjectMenuAction.Fill) },
            onShareClick = { send(ProjectMenuAction.Share) },
            onCreateFolder = { send(ProjectMenuAction.CreateFolder) },
            onToggleFoldersEnabled = { send(ProjectMenuAction.ToggleFolders) },
            onDeleteCompletedItems = { send(ProjectMenuAction.DeleteCompleted) },
            onToggleAutoDeleteCompleted = { send(ProjectMenuAction.ToggleAutoDelete) },
            onToggleSeparateCompleted = { send(ProjectMenuAction.ToggleSeparate) },
            onDeleteClick = { onIntent(InboxIntent.OnDeleteChecklistClick) },
            onDismiss = dismiss,
        ) {
            OverflowMenuRow(
                icon = Icons.AutoMirrored.Outlined.OpenInNew,
                label = stringResource(Res.string.inbox_open_project_action),
                onClick = { onIntent(InboxIntent.OnOpenCurrentChecklist) },
            )
            OverflowMenuRow(
                icon = Icons.Outlined.Tune,
                label = stringResource(Res.string.inbox_display_options),
                onClick = {
                    dismiss()
                    onIntent(InboxIntent.OnDisplayOptionsClick)
                },
            )
            OverflowMenuRow(
                icon = Icons.Outlined.DriveFileRenameOutline,
                label = stringResource(Res.string.checklist_rename),
                onClick = { onIntent(InboxIntent.OnRenameChecklistClick) },
            )
        }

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
