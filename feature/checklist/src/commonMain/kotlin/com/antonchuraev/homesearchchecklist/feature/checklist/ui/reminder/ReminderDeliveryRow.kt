package com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.reminder_arrives_both
import aichecklists.core.designsystem.generated.resources.reminder_arrives_phone
import aichecklists.core.designsystem.generated.resources.reminder_arrives_telegram
import aichecklists.core.designsystem.generated.resources.reminder_change
import aichecklists.core.designsystem.generated.resources.reminder_channel_caption
import aichecklists.core.designsystem.generated.resources.reminder_channel_collapsed_sd
import aichecklists.core.designsystem.generated.resources.reminder_channel_connect_body
import aichecklists.core.designsystem.generated.resources.reminder_channel_connect_title
import aichecklists.core.designsystem.generated.resources.reminder_channel_expanded_sd
import aichecklists.core.designsystem.generated.resources.reminder_channel_hide_options
import aichecklists.core.designsystem.generated.resources.reminder_channel_save_failed_short
import aichecklists.core.designsystem.generated.resources.reminder_channel_show_options
import aichecklists.core.designsystem.generated.resources.telegram_reminders_option_both
import aichecklists.core.designsystem.generated.resources.telegram_reminders_option_push
import aichecklists.core.designsystem.generated.resources.telegram_reminders_option_telegram
import aichecklists.core.designsystem.generated.resources.telegram_reminders_option_telegram_body
import aichecklists.core.designsystem.generated.resources.telegram_reminders_saving_cd
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.core.common.api.ReminderChannel
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppRoundCheckbox
import com.antonchuraev.homesearchchecklist.desingsystem.components.TelegramLogo
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppMotion
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Android / iOS option order — the same as the Telegram screen. */
private val ChannelOptions = listOf(ReminderChannel.Push, ReminderChannel.Telegram, ReminderChannel.Both)

/**
 * Where reminders arrive. Without Telegram it is the offer to connect it; with it, "Arrives on this
 * phone" + "Change", which opens the three channels in place. [expanded] is the sheet's UI-local state.
 *
 * @param glyphs false on the "More" page, where no row has a glyph.
 */
@Composable
internal fun ReminderDeliveryRow(
    row: ReminderDeliveryRowUi,
    glyphs: Boolean,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    callbacks: ReminderDeliveryCallbacks,
) {
    when (row) {
        is ReminderDeliveryRowUi.Connect -> ReminderRow(
            title = stringResource(Res.string.reminder_channel_connect_title),
            supporting = stringResource(Res.string.reminder_channel_connect_body),
            leading = if (glyphs) ({ TelegramLogo(size = 24.dp) }) else null,
            modifier = Modifier
                .testTag("reminder_sheet_delivery_connect")
                .clickable(role = Role.Button, onClick = callbacks.onConnectClick),
            trailing = { FirstLine { RowChevron() } },
        )
        is ReminderDeliveryRowUi.Choice -> Column(modifier = Modifier.fillMaxWidth().testTag("reminder_sheet_delivery_card")) {
            ArrivesRow(row, glyphs, expanded, onToggle = { onExpandedChange(!expanded) })
            val still = LocalReducedMotion.current
            AnimatedVisibility(
                visible = expanded,
                enter = if (still) {
                    EnterTransition.None
                } else {
                    expandVertically(AppMotion.spatialDefaultTween()) + fadeIn(AppMotion.effectsDefaultTween())
                },
                exit = if (still) {
                    ExitTransition.None
                } else {
                    shrinkVertically(AppMotion.spatialDefaultTween()) + fadeOut(AppMotion.effectsDefaultTween())
                },
            ) {
                ChannelOptionRows(row, callbacks.onChannelClick)
            }
        }
    }
}

/** While a save runs a small progress stands in the place of "Change"; a failed one is a red line under it. */
@Composable
private fun ArrivesRow(row: ReminderDeliveryRowUi.Choice, glyphs: Boolean, expanded: Boolean, onToggle: () -> Unit) {
    val clickLabel = stringResource(
        if (expanded) Res.string.reminder_channel_hide_options else Res.string.reminder_channel_show_options,
    )
    val stateText = stringResource(
        if (expanded) Res.string.reminder_channel_expanded_sd else Res.string.reminder_channel_collapsed_sd,
    )
    val action: @Composable () -> Unit = {
        if (row.saving != null) SavingMark() else ChangeWord()
    }
    // At a large font "Change" would take the width the title needs.
    val stacked = isLargeFont()
    ReminderRow(
        title = stringResource(row.confirmed.arrivesRes()),
        icon = Icons.Outlined.NotificationsNone.takeIf { glyphs },
        supporting = if (row.failed) stringResource(Res.string.reminder_channel_save_failed_short) else null,
        supportingColor = MaterialTheme.colorScheme.error,
        supportingIsLive = true,
        below = action.takeIf { stacked },
        modifier = Modifier
            .testTag("reminder_sheet_delivery_header")
            .clickable(role = Role.Button, onClickLabel = clickLabel, onClick = onToggle)
            .semantics { stateDescription = stateText },
        trailing = if (stacked) null else ({ FirstLine { action() } }),
    )
}

@Composable
private fun ChangeWord() = Text(
    text = stringResource(Res.string.reminder_change),
    style = MaterialTheme.typography.labelLarge,
    color = MaterialTheme.colorScheme.primary,
    maxLines = 1,
    softWrap = false,
)

@Composable
private fun SavingMark() {
    val saving = stringResource(Res.string.telegram_reminders_saving_cd)
    CircularProgressIndicator(
        modifier = Modifier.size(20.dp).semantics { contentDescription = saving },
        strokeWidth = 2.dp,
        color = MaterialTheme.colorScheme.primary,
    )
}

/** The tapped channel is ticked at once; [ArrivesRow] says that it is still being saved, or was not. */
@Composable
private fun ChannelOptionRows(row: ReminderDeliveryRowUi.Choice, onChannelClick: (ReminderChannel) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(Res.string.reminder_channel_caption),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = AppDimens.SpacingLg),
        )
        Column(modifier = Modifier.fillMaxWidth().selectableGroup()) {
            ChannelOptions.forEach { option ->
                val selected = (row.saving ?: row.confirmed) == option
                ReminderChoiceRow(
                    title = stringResource(option.optionRes()),
                    supporting = if (option == ReminderChannel.Telegram) {
                        stringResource(Res.string.telegram_reminders_option_telegram_body)
                    } else {
                        null
                    },
                    selected = selected,
                    onClick = { onChannelClick(option) },
                    tag = "reminder_sheet_delivery_${option.name.lowercase()}",
                    trailing = { AppRoundCheckbox(checked = selected) },
                )
            }
        }
    }
}

private fun ReminderChannel.arrivesRes(): StringResource = when (this) {
    ReminderChannel.Push -> Res.string.reminder_arrives_phone
    ReminderChannel.Telegram -> Res.string.reminder_arrives_telegram
    ReminderChannel.Both -> Res.string.reminder_arrives_both
}

private fun ReminderChannel.optionRes(): StringResource = when (this) {
    ReminderChannel.Push -> Res.string.telegram_reminders_option_push
    ReminderChannel.Telegram -> Res.string.telegram_reminders_option_telegram
    ReminderChannel.Both -> Res.string.telegram_reminders_option_both
}
