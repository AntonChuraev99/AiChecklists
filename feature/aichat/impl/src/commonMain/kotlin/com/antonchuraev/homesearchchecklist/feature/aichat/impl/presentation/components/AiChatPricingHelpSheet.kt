package com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Toll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.chat_pricing_apply_note
import aichecklists.core.designsystem.generated.resources.chat_pricing_got_it
import aichecklists.core.designsystem.generated.resources.chat_pricing_layer1_detail
import aichecklists.core.designsystem.generated.resources.chat_pricing_layer1_title
import aichecklists.core.designsystem.generated.resources.chat_pricing_layer2_detail
import aichecklists.core.designsystem.generated.resources.chat_pricing_layer2_title
import aichecklists.core.designsystem.generated.resources.chat_pricing_layer3_detail
import aichecklists.core.designsystem.generated.resources.chat_pricing_layer3_title
import aichecklists.core.designsystem.generated.resources.chat_pricing_sheet_title
import aichecklists.core.designsystem.generated.resources.chat_settings_get_more
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButton
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButtonSecondary
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiCloud
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Pricing help bottom sheet explaining what a chat answer costs.
 *
 * - Lead row: every answer goes to AI and costs 0–3 credits. (It used to promise "standard commands
 *   free, processed on your device" — that local Layer 1 is disconnected, see rule `ai-chat`, so the
 *   row must not promise a free on-device path.)
 * - Layer 2 (Classifier): 1 credit — commands
 * - Layer 3 (FullChat): 3 credits — full AI reasoning for open questions
 *
 * Opens from the credits chip in the chat input (redesign B §2.10).
 * Dismissed via drag, scrim tap, or the "Got it" button.
 *
 * @param onDismiss  Called when the sheet should be hidden (update state to showPricingSheet=false).
 * @param onGetMoreClick When non-null, renders a secondary "Get more" button above "Got it" that
 *                   routes to the paywall (the old header chip's job).
 * @param sheetState Optional [SheetState]; callers can pass a custom state for animation control.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiChatPricingHelpSheet(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onGetMoreClick: (() -> Unit)? = null,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AppDimens.SpacingXl, vertical = AppDimens.SpacingXl),
            verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingXs),
        ) {
            Text(
                text = stringResource(Res.string.chat_pricing_sheet_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )

            Spacer(modifier = Modifier.height(AppDimens.SpacingMd))

            PricingRow(
                leading = { PricingIcon(Icons.Outlined.Toll, MaterialTheme.colorScheme.tertiary) },
                titleRes = Res.string.chat_pricing_layer1_title,
                detailRes = Res.string.chat_pricing_layer1_detail,
            )

            PricingRow(
                leading = { GistiCloud(width = PricingIconSize) },
                titleRes = Res.string.chat_pricing_layer2_title,
                detailRes = Res.string.chat_pricing_layer2_detail,
            )

            PricingRow(
                leading = { PricingIcon(Icons.Outlined.Psychology, MaterialTheme.colorScheme.secondary) },
                titleRes = Res.string.chat_pricing_layer3_title,
                detailRes = Res.string.chat_pricing_layer3_detail,
            )

            HorizontalDivider(
                modifier = Modifier.padding(vertical = AppDimens.SpacingLg),
                color = MaterialTheme.colorScheme.outlineVariant,
            )

            Text(
                text = stringResource(Res.string.chat_pricing_apply_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(modifier = Modifier.height(AppDimens.SpacingLg))

            // The paywall hop the header credits chip used to make directly (B §2.10): chip →
            // this sheet → "Get more". Same paywall source as before (the host's onNavigateToPaywall).
            if (onGetMoreClick != null) {
                AppButtonSecondary(
                    text = stringResource(Res.string.chat_settings_get_more),
                    onClick = onGetMoreClick,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(AppDimens.SpacingSm))
            }

            AppButton(
                text = stringResource(Res.string.chat_pricing_got_it),
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
            )

            // Bottom spacing so the button isn't flush with the navigation bar
            Spacer(modifier = Modifier.height(AppDimens.SpacingMd))
        }
    }
}

// ---------------------------------------------------------------------------
// Internal composables
// ---------------------------------------------------------------------------

private val PricingIconSize = 28.dp

@Composable
private fun PricingIcon(icon: ImageVector, tint: Color) {
    Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(PricingIconSize))
}

/**
 * Single row inside the pricing sheet: icon + title + supporting detail.
 * Alignment is Top so multi-line detail text starts beside the icon top edge.
 */
@Composable
private fun PricingRow(
    leading: @Composable () -> Unit,
    titleRes: StringResource,
    detailRes: StringResource,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = AppDimens.SpacingMd),
        verticalAlignment = Alignment.Top,
    ) {
        leading()

        Spacer(modifier = Modifier.width(AppDimens.SpacingLg))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingXxs),
        ) {
            Text(
                text = stringResource(titleRes),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(detailRes),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
