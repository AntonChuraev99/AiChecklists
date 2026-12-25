package com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.back
import aichecklists.core.designsystem.generated.resources.chat_credits_label
import aichecklists.core.designsystem.generated.resources.chat_panel_collapse
import aichecklists.core.designsystem.generated.resources.chat_pricing_caption_action
import aichecklists.core.designsystem.generated.resources.chat_settings_open
import aichecklists.core.designsystem.generated.resources.today_open_menu
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiCloud
import org.jetbrains.compose.resources.stringResource

/** What the leading button of [ChatHeader] does — it picks the glyph and the spoken label. */
enum class ChatHeaderNavigation {
    /** The chat covers the screen it was opened from: a chevron down puts it away. */
    Collapse,

    /** The chat is a destination of its own (drawer route). */
    Back,

    /** The chat is a top-level drawer destination: opens the drawer. */
    Menu,
}

/**
 * Top row of the full-height AI chat (design refresh 2026-12-24 §3): no title, no plate.
 *
 * ```
 * (v)                    cloud 80  (settings)
 * ```
 *
 * The cloud with the balance opens the pricing sheet ([onCreditsClick]) — the entry the composer's
 * credits chip used to be. Applies the status-bar and side insets itself.
 */
@Composable
fun ChatHeader(
    navigation: ChatHeaderNavigation,
    onNavigationClick: () -> Unit,
    creditBalance: Int,
    onCreditsClick: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .heightIn(min = 56.dp)
            .padding(horizontal = 8.dp),
    ) {
        when (navigation) {
            ChatHeaderNavigation.Collapse ->
                HeaderButton(Icons.Outlined.KeyboardArrowDown, stringResource(Res.string.chat_panel_collapse), "chat_collapse", onNavigationClick)
            ChatHeaderNavigation.Back ->
                HeaderButton(Icons.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.back), "chat_back", onNavigationClick)
            ChatHeaderNavigation.Menu ->
                HeaderButton(Icons.Outlined.Menu, stringResource(Res.string.today_open_menu), "chat_menu", onNavigationClick)
        }
        Spacer(modifier = Modifier.weight(1f))
        CreditsButton(balance = creditBalance, onClick = onCreditsClick)
        HeaderButton(Icons.Outlined.Settings, stringResource(Res.string.chat_settings_open), "chat_settings", onSettingsClick)
    }
}

@Composable
private fun HeaderButton(icon: ImageVector, label: String, tag: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(48.dp).testTag(tag)) {
        Icon(imageVector = icon, contentDescription = label, tint = MaterialTheme.colorScheme.onSurface)
    }
}

/** One button spoken as "80 credits left" with the action "Why?"; the bare digit is not announced. */
@Composable
private fun CreditsButton(balance: Int, onClick: () -> Unit) {
    val description = stringResource(Res.string.chat_credits_label, balance)
    val clickLabel = stringResource(Res.string.chat_pricing_caption_action)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .clickable(onClickLabel = clickLabel, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description }
            .testTag("chat_credits")
            .padding(horizontal = 12.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.clearAndSetSemantics {},
        ) {
            GistiCloud(width = 24.dp)
            Text(
                text = balance.toString(),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
    }
}
