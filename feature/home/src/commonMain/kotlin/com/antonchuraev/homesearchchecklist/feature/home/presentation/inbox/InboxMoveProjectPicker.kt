package com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.inbox_move_picker_empty
import aichecklists.core.designsystem.generated.resources.inbox_move_picker_title
import androidx.compose.runtime.Composable
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.CaptureProjectPicker
import org.jetbrains.compose.resources.stringResource

/**
 * Target picker for the item sheet's "Move to project" row.
 *
 * Rendered as a REPLACEMENT sheet rather than a second sheet stacked on top of the item sheet: two
 * simultaneous `ModalBottomSheet`s fight over the scrim and the predictive-back gesture on Android.
 * Dismissing it returns to the item sheet because [InboxScreenState.Content.sheetForTaskId] is
 * untouched by [InboxIntent.OnMovePickerDismiss] — the same shape every other sub-surface this
 * screen raises (reminder sheet, note dialog, date picker) now uses.
 *
 * This file is what remains of the old `InboxTaskSheet`. The rest of that sheet — a four-row
 * reimplementation of the checklist detail screen's `ItemDetailsSheet` — is gone: the Inbox now hosts
 * the real one, so the Inbox is no longer the weaker surface of the two.
 */
@Composable
internal fun InboxMoveProjectPicker(
    moveTargets: List<InboxPage>,
    onIntent: (InboxIntent) -> Unit,
) {
    CaptureProjectPicker(
        targets = moveTargets.map { it.toCaptureTarget() },
        title = stringResource(Res.string.inbox_move_picker_title),
        empty = stringResource(Res.string.inbox_move_picker_empty),
        onSelect = { onIntent(InboxIntent.OnMoveToProject(it)) },
        onDismiss = { onIntent(InboxIntent.OnMovePickerDismiss) },
        onCreate = { onIntent(InboxIntent.OnMoveNewProjectOpen) }.takeIf { moveTargets.isEmpty() },
    )
}
