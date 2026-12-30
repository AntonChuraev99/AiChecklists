package com.antonchuraev.homesearchchecklist.feature.home.presentation.detail

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.chat_dock_mic_description
import aichecklists.core.designsystem.generated.resources.detail_ask_about_list
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.PlateActionRow
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.PlateRowDefaults
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapeTokens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import org.jetbrains.compose.resources.stringResource

/**
 * The bottom plate of the v2 project screen: the shell's [PlateActionRow] without tabs. It adds to THIS
 * project and its cloud opens the chat about this list. It lives in the screen's own layout (the scaffold's
 * bottom slot), so the list ends above it; the capture dock opens as an overlay on top of it.
 *
 * @param onAsk null draws no cloud.
 * @param onMicClick a long press on the cloud: the chat about this list, already listening.
 * @param onCallClick null draws no call button.
 */
@Composable
internal fun DetailBottomPlate(
    onAsk: (() -> Unit)?,
    onAdd: () -> Unit,
    onMicClick: (() -> Unit)?,
    onCallClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Surface(color = AppSurface.bottomChrome(), shape = AppShapeTokens.SheetTop, modifier = modifier.fillMaxWidth()) {
        PlateActionRow(
            onAdd = onAdd,
            onChat = onAsk,
            chatDescription = stringResource(Res.string.detail_ask_about_list),
            onChatLongClick = onMicClick,
            chatLongClickLabel = stringResource(Res.string.chat_dock_mic_description),
            onCall = onCallClick,
            modifier = Modifier.padding(
                start = PlateRowDefaults.PaddingHorizontal,
                end = PlateRowDefaults.PaddingHorizontal,
                top = PlateRowDefaults.PaddingTop,
                bottom = PlateRowDefaults.PaddingBottom,
            ),
        )
    }
}
