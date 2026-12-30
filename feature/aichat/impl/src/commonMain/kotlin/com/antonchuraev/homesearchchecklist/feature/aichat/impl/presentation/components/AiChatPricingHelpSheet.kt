package com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.chat_pricing_apply_note
import aichecklists.core.designsystem.generated.resources.chat_pricing_cost
import aichecklists.core.designsystem.generated.resources.chat_pricing_got_it
import aichecklists.core.designsystem.generated.resources.chat_pricing_layer1_detail
import aichecklists.core.designsystem.generated.resources.chat_pricing_layer1_title
import aichecklists.core.designsystem.generated.resources.chat_pricing_layer2_detail
import aichecklists.core.designsystem.generated.resources.chat_pricing_layer3_detail
import aichecklists.core.designsystem.generated.resources.chat_pricing_questions
import aichecklists.core.designsystem.generated.resources.chat_pricing_quick
import aichecklists.core.designsystem.generated.resources.chat_pricing_sheet_title
import aichecklists.core.designsystem.generated.resources.chat_settings_balance
import aichecklists.core.designsystem.generated.resources.credits_get_more
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButton
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButtonText
import com.antonchuraev.homesearchchecklist.desingsystem.components.GroupPosition
import com.antonchuraev.homesearchchecklist.desingsystem.components.groupEdgePadding
import com.antonchuraev.homesearchchecklist.desingsystem.components.groupSegment
import com.antonchuraev.homesearchchecklist.desingsystem.containers.AppModalBottomSheet
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.session.ChatCreditCost
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * What a chat answer costs: the balance, two kinds of request with their price at the right edge
 * ([ChatCreditCost]) and when credits are taken. Every message goes to the AI in the cloud, so the sheet
 * must not promise a free on-device path (rule `ai-chat`).
 *
 * Opens over [ChatSettingsSheet] from its balance row; closing it comes back there.
 *
 * @param onGetMoreClick Leads to the paywall. Null (Premium) leaves only "Got it".
 * @param creditBalance null while it is not known: the line with the number is then absent.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiChatPricingHelpSheet(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onGetMoreClick: (() -> Unit)? = null,
    creditBalance: Int? = null,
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
            val inset = Modifier.padding(horizontal = AppDimens.SpacingXs)
            Text(
                text = stringResource(Res.string.chat_pricing_sheet_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = inset,
            )
            Spacer(modifier = Modifier.height(AppDimens.SpacingSm))
            Text(
                text = listOfNotNull(
                    creditBalance?.let { pluralStringResource(Res.plurals.chat_settings_balance, it, it) },
                    stringResource(Res.string.chat_pricing_layer1_title),
                ).joinToString("\n"),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = inset,
            )
            Spacer(modifier = Modifier.height(AppDimens.SpacingXs))
            Text(
                text = stringResource(Res.string.chat_pricing_layer1_detail),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = inset,
            )
            Spacer(modifier = Modifier.height(AppDimens.SpacingMd))
            PriceRow(
                title = stringResource(Res.string.chat_pricing_quick),
                detail = stringResource(Res.string.chat_pricing_layer2_detail),
                cost = ChatCreditCost.CLASSIFY,
                position = GroupPosition.First,
            )
            PriceRow(
                title = stringResource(Res.string.chat_pricing_questions),
                detail = stringResource(Res.string.chat_pricing_layer3_detail),
                cost = ChatCreditCost.AGENT_TURN,
                position = GroupPosition.Last,
            )
            Spacer(modifier = Modifier.height(AppDimens.SpacingMd))
            Text(
                text = stringResource(Res.string.chat_pricing_apply_note),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = inset,
            )
            Spacer(modifier = Modifier.height(AppDimens.SpacingLg))
            if (onGetMoreClick != null) {
                AppButton(
                    text = stringResource(Res.string.credits_get_more),
                    onClick = onGetMoreClick,
                    modifier = Modifier.fillMaxWidth(),
                )
                AppButtonText(
                    text = stringResource(Res.string.chat_pricing_got_it),
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                )
            } else {
                AppButton(
                    text = stringResource(Res.string.chat_pricing_got_it),
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** What is asked at the left, its price at the right edge; read as one phrase. */
@Composable
private fun PriceRow(title: String, detail: String, cost: Int, position: GroupPosition) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMd),
        modifier = Modifier
            .fillMaxWidth()
            .groupSegment(position)
            .groupEdgePadding(position)
            .padding(horizontal = AppDimens.SpacingLg, vertical = AppDimens.SpacingSm)
            .semantics(mergeDescendants = true) {},
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            Text(
                text = detail,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = pluralStringResource(Res.plurals.chat_pricing_cost, cost, cost),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
    }
}
