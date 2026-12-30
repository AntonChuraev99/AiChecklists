package com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.chat_features_help_action
import aichecklists.core.designsystem.generated.resources.chat_pricing_sheet_title
import aichecklists.core.designsystem.generated.resources.chat_settings_balance
import aichecklists.core.designsystem.generated.resources.chat_settings_clear_chat
import aichecklists.core.designsystem.generated.resources.chat_settings_data_note
import aichecklists.core.designsystem.generated.resources.chat_settings_deep_thinking_subtitle
import aichecklists.core.designsystem.generated.resources.chat_settings_deep_thinking_title
import aichecklists.core.designsystem.generated.resources.chat_settings_default_list_reset
import aichecklists.core.designsystem.generated.resources.chat_settings_default_list_subtitle
import aichecklists.core.designsystem.generated.resources.credits_get_more
import aichecklists.core.designsystem.generated.resources.chat_settings_response_language_auto
import aichecklists.core.designsystem.generated.resources.chat_settings_response_language_subtitle_auto
import aichecklists.core.designsystem.generated.resources.chat_settings_response_language_subtitle_fixed
import aichecklists.core.designsystem.generated.resources.chat_settings_response_language_title
import aichecklists.core.designsystem.generated.resources.chat_settings_title
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButtonText
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppSkeletonLine
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppSwitch
import com.antonchuraev.homesearchchecklist.desingsystem.components.GroupPosition
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiCloud
import com.antonchuraev.homesearchchecklist.desingsystem.components.groupSegment
import com.antonchuraev.homesearchchecklist.desingsystem.containers.AppModalBottomSheet
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.ChatLanguageOption
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The chat's settings, behind the balance in [ChatHeader]: the balance on top, then plain rows.
 *
 * What goes to the server is said at the foot, whatever the Deep thinking switch is set to: list names
 * travel with every message. The switch speaks only of answers and their price.
 *
 * @param creditBalance null while it is not known: the row then shows a skeleton, not a zero.
 * @param onGetMoreClick Leads to the paywall; offered on Free only.
 * @param onPricingHelpClick What a message costs: the balance row.
 * @param defaultChecklistName The list the user asked the chat to remember, or null while the chat asks
 *   every time. Its row is the only way back from "Remember my choice".
 * @param onFeaturesHelpClick null draws no "What Gisti can do" row.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatSettingsSheet(
    creditBalance: Int?,
    isPremium: Boolean,
    deepThinkingEnabled: Boolean,
    onDeepThinkingToggle: (Boolean) -> Unit,
    onGetMoreClick: () -> Unit,
    onClearChat: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    responseLanguageCode: String? = null,
    onResponseLanguageClick: () -> Unit = {},
    defaultChecklistName: String? = null,
    onResetDefaultChecklist: () -> Unit = {},
    onFeaturesHelpClick: (() -> Unit)? = null,
    onPricingHelpClick: () -> Unit = {},
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
) {
    AppModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppDimens.SpacingLg)
                .padding(top = AppDimens.SpacingSm, bottom = AppDimens.SpacingLg),
        ) {
            Text(
                text = stringResource(Res.string.chat_settings_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = AppDimens.SpacingXs),
            )
            Spacer(modifier = Modifier.height(AppDimens.SpacingMd))
            BalanceRow(
                creditBalance = creditBalance,
                onClick = onPricingHelpClick,
                onGetMoreClick = onGetMoreClick.takeIf { !isPremium },
            )
            Spacer(modifier = Modifier.height(AppDimens.SpacingSm))

            // The text takes the full width under the title and the switch.
            Column(
                modifier = Modifier
                    .settingsRow()
                    .toggleable(value = deepThinkingEnabled, role = Role.Switch, onValueChange = onDeepThinkingToggle)
                    .testTag("chat_settings_deep_thinking")
                    .padding(horizontal = AppDimens.SpacingLg, vertical = AppDimens.SpacingSm),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMd),
                ) {
                    RowTitle(stringResource(Res.string.chat_settings_deep_thinking_title), Modifier.weight(1f))
                    // null: the row takes the tap.
                    AppSwitch(checked = deepThinkingEnabled, onCheckedChange = null)
                }
                RowSubtitle(stringResource(Res.string.chat_settings_deep_thinking_subtitle))
            }

            val endonym = ChatLanguageOption.endonymFor(responseLanguageCode)
            NavigationRow(
                title = stringResource(Res.string.chat_settings_response_language_title),
                subtitle = if (endonym == null) {
                    stringResource(Res.string.chat_settings_response_language_subtitle_auto)
                } else {
                    stringResource(Res.string.chat_settings_response_language_subtitle_fixed, endonym)
                },
                // A pinned language is already named in the subtitle.
                value = if (endonym == null) stringResource(Res.string.chat_settings_response_language_auto) else null,
                onClick = onResponseLanguageClick,
                modifier = Modifier.testTag("chat_settings_language"),
            )

            if (defaultChecklistName != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = AppDimens.SpacingLg, top = AppDimens.SpacingSm),
                ) {
                    RowTitle(stringResource(Res.string.chat_settings_default_list_subtitle, defaultChecklistName))
                    AppButtonText(
                        text = stringResource(Res.string.chat_settings_default_list_reset),
                        onClick = onResetDefaultChecklist,
                        modifier = Modifier.outdentText().heightIn(min = 48.dp).testTag("chat_settings_default_list_reset"),
                    )
                }
            }

            if (onFeaturesHelpClick != null) {
                NavigationRow(
                    title = stringResource(Res.string.chat_features_help_action),
                    onClick = onFeaturesHelpClick,
                    modifier = Modifier.testTag("chat_settings_features"),
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .settingsRow()
                    .clickable(role = Role.Button, onClick = onClearChat)
                    .testTag("chat_settings_clear")
                    .padding(horizontal = AppDimens.SpacingLg, vertical = AppDimens.SpacingSm),
            ) {
                Text(
                    text = stringResource(Res.string.chat_settings_clear_chat),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Text(
                text = stringResource(Res.string.chat_settings_data_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(horizontal = AppDimens.SpacingLg)
                    .padding(top = AppDimens.SpacingSm)
                    .testTag("chat_settings_data_note"),
            )
        }
    }
}

/** The balance opens what a message costs; "Get more" beside it is a button of its own. */
@Composable
private fun BalanceRow(creditBalance: Int?, onClick: () -> Unit, onGetMoreClick: (() -> Unit)?) {
    // Large text: the button goes under the number, both keep the full width.
    val stacked = LocalDensity.current.fontScale >= STACK_FONT_SCALE
    val getMore: @Composable (Modifier) -> Unit = { modifier ->
        if (onGetMoreClick != null) {
            AppButtonText(
                text = stringResource(Res.string.credits_get_more),
                onClick = onGetMoreClick,
                modifier = modifier.heightIn(min = 48.dp).testTag("chat_settings_get_more"),
            )
        }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .groupSegment(GroupPosition.Single)
            .clickable(
                onClickLabel = stringResource(Res.string.chat_pricing_sheet_title),
                role = Role.Button,
                onClick = onClick,
            )
            .testTag("chat_settings_balance"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMd),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 60.dp)
                .padding(vertical = AppDimens.SpacingSm)
                .padding(start = AppDimens.SpacingLg, end = if (onGetMoreClick == null || stacked) AppDimens.SpacingLg else 0.dp),
        ) {
            GistiCloud(width = 28.dp)
            Row(modifier = Modifier.weight(1f)) {
                if (creditBalance == null) {
                    AppSkeletonLine(widthFraction = 0.6f)
                } else {
                    RowTitle(pluralStringResource(Res.plurals.chat_settings_balance, creditBalance, creditBalance))
                }
            }
            if (!stacked) getMore(Modifier)
            if (onGetMoreClick == null) Chevron()
        }
        // Under the number, past the cloud.
        if (stacked) getMore(Modifier.padding(start = 40.dp))
    }
}

@Composable
private fun NavigationRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    value: String? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSm),
        modifier = modifier
            .settingsRow()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = AppDimens.SpacingLg, vertical = AppDimens.SpacingSm),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            RowTitle(title)
            if (subtitle != null) RowSubtitle(subtitle)
        }
        if (value != null) {
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
            )
        }
        Chevron()
    }
}

@Composable
private fun RowTitle(text: String, modifier: Modifier = Modifier) {
    Text(text = text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, modifier = modifier)
}

@Composable
private fun RowSubtitle(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Chevron() {
    Icon(
        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(20.dp),
    )
}

private fun Modifier.settingsRow(): Modifier = fillMaxWidth().clip(RoundedCornerShape(12.dp)).heightIn(min = 52.dp)

private const val STACK_FONT_SCALE = 1.3f
