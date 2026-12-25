package com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.carry_over_choose
import aichecklists.core.designsystem.generated.resources.carry_over_hide
import aichecklists.core.designsystem.generated.resources.carry_over_move
import aichecklists.core.designsystem.generated.resources.carry_over_sheet_title
import aichecklists.core.designsystem.generated.resources.carry_over_someday
import aichecklists.core.designsystem.generated.resources.carry_over_title
import aichecklists.core.designsystem.generated.resources.carry_over_today
import aichecklists.core.designsystem.generated.resources.carry_over_tomorrow
import aichecklists.core.designsystem.generated.resources.notif_banner_dismiss
import aichecklists.core.designsystem.generated.resources.notif_banner_title
import aichecklists.core.designsystem.generated.resources.notif_cta_settings
import aichecklists.core.designsystem.generated.resources.remind_ask_body
import aichecklists.core.designsystem.generated.resources.remind_ask_date
import aichecklists.core.designsystem.generated.resources.remind_ask_not_now
import aichecklists.core.designsystem.generated.resources.remind_ask_today
import aichecklists.core.designsystem.generated.resources.remind_ask_tomorrow
import aichecklists.core.designsystem.generated.resources.remind_ask_yes
import aichecklists.core.designsystem.generated.resources.remind_denied_add_widget
import aichecklists.core.designsystem.generated.resources.remind_denied_body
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppRoundCheckbox
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiIcons
import com.antonchuraev.homesearchchecklist.desingsystem.containers.AdaptiveSheetOrDialog
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapeTokens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.usecase.CarryOverTarget
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.checklistDisplayName
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.deskShortDate
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.TodayViewModel
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** "3 things stayed from yesterday": move them all, or pick. */
@Composable
internal fun CarryOverCard(
    count: Int,
    onMoveAll: () -> Unit,
    onChoose: () -> Unit,
    onHide: () -> Unit,
    modifier: Modifier = Modifier,
) {
    QuestionCard(
        title = pluralStringResource(Res.plurals.carry_over_title, count, count),
        body = null,
        primary = stringResource(Res.string.carry_over_move) to onMoveAll,
        secondary = stringResource(Res.string.carry_over_choose) to onChoose,
        close = stringResource(Res.string.carry_over_hide) to onHide,
        modifier = modifier,
    )
}

/** "Remind you at 20:00?", about the task that has just got its time. The reminder rings at that time. */
@Composable
internal fun ReminderAskCard(
    dueAt: Long,
    nowMillis: Long,
    onYes: () -> Unit,
    onNotNow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val time = TodayViewModel.formatTime(dueAt)
    QuestionCard(
        title = when (val day = reminderAskDay(dueAt, nowMillis)) {
            ReminderAskDay.Today -> stringResource(Res.string.remind_ask_today, time)
            ReminderAskDay.Tomorrow -> stringResource(Res.string.remind_ask_tomorrow, time)
            is ReminderAskDay.On -> stringResource(Res.string.remind_ask_date, deskShortDate(day.date), time)
        },
        body = stringResource(Res.string.remind_ask_body),
        primary = stringResource(Res.string.remind_ask_yes) to onYes,
        secondary = stringResource(Res.string.remind_ask_not_now) to onNotNow,
        close = null,
        modifier = modifier,
    )
}

/** Notifications can only be allowed in settings now. [onAddWidget] null = no launcher widgets here. */
@Composable
internal fun RemindersDeniedCard(
    onOpenSettings: () -> Unit,
    onAddWidget: (() -> Unit)?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    QuestionCard(
        title = stringResource(Res.string.notif_banner_title),
        body = stringResource(Res.string.remind_denied_body),
        primary = stringResource(Res.string.notif_cta_settings) to onOpenSettings,
        secondary = onAddWidget?.let { stringResource(Res.string.remind_denied_add_widget) to it },
        close = stringResource(Res.string.notif_banner_dismiss) to onDismiss,
        modifier = modifier,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuestionCard(
    title: String,
    body: String?,
    primary: Pair<String, () -> Unit>,
    secondary: Pair<String, () -> Unit>?,
    close: Pair<String, () -> Unit>?,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = AppSurface.card(),
        shape = AppShapeTokens.Group,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(bottom = AppDimens.SpacingLg)) {
            Row {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = CardInset, top = AppDimens.SpacingLg, end = if (close == null) CardInset else 0.dp)
                        .semantics { heading() },
                )
                if (close != null) {
                    IconButton(onClick = close.second, modifier = Modifier.padding(top = AppDimens.SpacingXs, end = AppDimens.SpacingXs)) {
                        Icon(
                            imageVector = GistiIcons.Close,
                            contentDescription = close.first,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
            if (body != null) {
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = CardInset, end = CardInset, top = AppDimens.SpacingXs),
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSm),
                verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingSm),
                modifier = Modifier.padding(start = AppDimens.SpacingLg, end = AppDimens.SpacingLg, top = AppDimens.SpacingMd),
            ) {
                CardPill(primary.first, primary = true, onClick = primary.second)
                secondary?.let { CardPill(it.first, primary = false, onClick = it.second) }
            }
        }
    }
}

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
    onDismiss: () -> Unit,
) {
    AdaptiveSheetOrDialog(onDismiss = onDismiss, scrollable = false) {
        CarryOverSheetContent(ui, onToggle, onMove)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CarryOverSheetContent(ui: CarryOverUi, onToggle: (String) -> Unit, onMove: (CarryOverTarget) -> Unit) {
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
    }
}

private val CardInset = 20.dp
