package com.antonchuraev.homesearchchecklist.feature.home.presentation.detail

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.chat_dock_mic_description
import aichecklists.core.designsystem.generated.resources.detail_ask_about_list
import aichecklists.core.designsystem.generated.resources.nav_ask_pill_add_to
import aichecklists.core.designsystem.generated.resources.nav_ask_pill_call_description
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.AskPillDefaults
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiCallButton
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiCloud
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiIcons
import com.antonchuraev.homesearchchecklist.desingsystem.containers.adaptiveContentWidth
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppChatColors
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapeTokens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import org.jetbrains.compose.resources.stringResource

/**
 * The bottom plate of the v2 project screen: "Ask Gisti about this list" over the pill that adds a
 * task. It lives in the screen's own layout (the scaffold's bottom slot), so the list ends above it;
 * the capture dock opens as an overlay on top of it.
 *
 * @param onAsk null draws no Ask line. [onMicClick] and [onCallClick]: null draws no button.
 */
@Composable
internal fun DetailBottomPlate(
    listName: String,
    onAsk: (() -> Unit)?,
    onAdd: () -> Unit,
    onMicClick: (() -> Unit)?,
    onCallClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Surface(color = AppSurface.bottomChrome(), shape = AppShapeTokens.SheetTop, modifier = modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .wrapContentWidth(Alignment.CenterHorizontally)
                .adaptiveContentWidth()
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, top = if (onAsk != null) 4.dp else 12.dp, bottom = 12.dp),
        ) {
            if (onAsk != null) AskLine(onAsk)
            AddPill(listName, onAdd, onMicClick, onCallClick)
        }
    }
}

@Composable
private fun AskLine(onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSm),
        modifier = Modifier
            .fillMaxWidth()
            .clip(AppShapeTokens.Pill)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 14.dp),
    ) {
        GistiCloud(width = 32.dp)
        Text(
            text = stringResource(Res.string.detail_ask_about_list),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f).padding(vertical = AppDimens.SpacingXs),
        )
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

/** The shell's Ask pill ([AskPillDefaults]) with a "+" in place of the cloud: here it only adds. */
@Composable
private fun AddPill(listName: String, onAdd: () -> Unit, onMicClick: (() -> Unit)?, onCallClick: (() -> Unit)?) {
    Surface(
        color = AppSurface.bottomChromeRaised(),
        shape = AppShapeTokens.Pill,
        border = BorderStroke(1.dp, AppChatColors.controlOutline()),
        modifier = Modifier.fillMaxWidth().heightIn(min = AskPillDefaults.PillMinHeight),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onAdd)
                .heightIn(min = AskPillDefaults.PillMinHeight)
                .padding(start = 12.dp, end = if (onMicClick != null || onCallClick != null) 8.dp else 16.dp),
        ) {
            Box(Modifier.size(40.dp).background(AppSurface.recessed(), CircleShape), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = GistiIcons.Plus,
                    contentDescription = null, // the pill is one button, named by its text
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(22.dp),
                )
            }
            Text(
                text = stringResource(Res.string.nav_ask_pill_add_to, listName),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(start = AppDimens.SpacingMd, end = AppDimens.SpacingXs),
            )
            if (onMicClick != null) {
                IconButton(onClick = onMicClick, modifier = Modifier.size(AskPillDefaults.TouchTarget).testTag("ask_pill_mic")) {
                    Icon(
                        imageVector = GistiIcons.Mic,
                        contentDescription = stringResource(Res.string.chat_dock_mic_description),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(AppDimens.IconSizeMd),
                    )
                }
            }
            if (onCallClick != null) {
                GistiCallButton(
                    onClick = onCallClick,
                    contentDescription = stringResource(Res.string.nav_ask_pill_call_description),
                    modifier = Modifier.testTag("ask_pill_call"),
                )
            }
        }
    }
}
