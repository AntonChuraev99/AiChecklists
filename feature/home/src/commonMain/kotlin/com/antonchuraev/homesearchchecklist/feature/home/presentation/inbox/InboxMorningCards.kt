package com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.carry_over_hide
import aichecklists.core.designsystem.generated.resources.carry_over_sheet_title
import aichecklists.core.designsystem.generated.resources.carry_over_someday
import aichecklists.core.designsystem.generated.resources.carry_over_today
import aichecklists.core.designsystem.generated.resources.carry_over_tomorrow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButtonText
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppRoundCheckbox
import com.antonchuraev.homesearchchecklist.desingsystem.containers.AdaptiveSheetOrDialog
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.usecase.CarryOverTarget
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.checklistDisplayName
import org.jetbrains.compose.resources.stringResource

@Composable
private fun CardPill(text: String, primary: Boolean, onClick: () -> Unit, enabled: Boolean = true) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = when {
            !enabled -> scheme.onSurface.copy(alpha = 0.12f)
            primary -> scheme.primary
            else -> AppSurface.recessed()
        },
        contentColor = when {
            !enabled -> scheme.onSurface.copy(alpha = 0.38f)
            primary -> scheme.onPrimary
            else -> scheme.onSurface
        },
        modifier = Modifier.semantics { role = Role.Button },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget).padding(horizontal = 20.dp, vertical = AppDimens.SpacingSm),
        ) {
            Text(text = text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
        }
    }
}

/** Tick some of the tasks that stayed and give them a day. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CarryOverSheet(
    ui: CarryOverUi,
    onToggle: (String) -> Unit,
    onMove: (CarryOverTarget) -> Unit,
    onHide: () -> Unit,
    onDismiss: () -> Unit,
) {
    AdaptiveSheetOrDialog(onDismiss = onDismiss, scrollable = false) {
        CarryOverSheetContent(ui, onToggle, onMove, onHide)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CarryOverSheetContent(ui: CarryOverUi, onToggle: (String) -> Unit, onMove: (CarryOverTarget) -> Unit, onHide: () -> Unit) {
    val chosen = ui.chosen.orEmpty()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = AppDimens.ScreenPaddingHorizontal)
            .padding(bottom = AppDimens.SpacingLg),
    ) {
        Text(
            text = stringResource(Res.string.carry_over_sheet_title),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(bottom = AppDimens.SpacingSm).semantics { heading() },
        )
        Column(modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            ui.tasks.forEach { task ->
                val ticked = task.itemId in chosen
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMd),
                    modifier = Modifier
                        .fillMaxWidth()
                        .toggleable(value = ticked, role = Role.Checkbox, onValueChange = { onToggle(task.itemId) })
                        .heightIn(min = 56.dp)
                        .padding(vertical = AppDimens.SpacingSm),
                ) {
                    AppRoundCheckbox(checked = ticked)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = task.text,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = checklistDisplayName(task.listName, task.listIsInbox),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSm),
            verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingSm),
            modifier = Modifier.padding(top = AppDimens.SpacingMd),
        ) {
            val enabled = chosen.isNotEmpty()
            CardPill(stringResource(Res.string.carry_over_today), true, { onMove(CarryOverTarget.Today) }, enabled)
            CardPill(stringResource(Res.string.carry_over_tomorrow), false, { onMove(CarryOverTarget.Tomorrow) }, enabled)
            CardPill(stringResource(Res.string.carry_over_someday), false, { onMove(CarryOverTarget.Someday) }, enabled)
        }
        AppButtonText(stringResource(Res.string.carry_over_hide), onHide, Modifier.fillMaxWidth().testTag("inbox_carry_over_hide"))
    }
}
