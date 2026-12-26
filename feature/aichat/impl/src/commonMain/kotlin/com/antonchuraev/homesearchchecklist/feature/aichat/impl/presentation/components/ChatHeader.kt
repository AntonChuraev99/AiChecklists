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
import androidx.compose.ui.unit.dp
import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.back
import aichecklists.core.designsystem.generated.resources.chat_header_credits
import aichecklists.core.designsystem.generated.resources.chat_panel_collapse
import aichecklists.core.designsystem.generated.resources.chat_pricing_cost
import aichecklists.core.designsystem.generated.resources.chat_settings_open
import aichecklists.core.designsystem.generated.resources.today_open_menu
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import org.jetbrains.compose.resources.pluralStringResource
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
 * Top row of the full-height AI chat (lighter screens, 2026-12-25): the way out and one quiet button.
 *
 * ```
 * (v)                       80 credits v
 * ```
 *
 * The balance opens the chat's settings ([onSettingsClick]); what a message costs is one row further.
 * Applies the status-bar and side insets itself.
 *
 * @param creditBalance null while it is not known: the button then says "Credits", never a zero.
 */
@Composable
fun ChatHeader(
    navigation: ChatHeaderNavigation,
    onNavigationClick: () -> Unit,
    creditBalance: Int?,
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
        CreditsButton(balance = creditBalance, onClick = onSettingsClick)
    }
}

@Composable
private fun HeaderButton(icon: ImageVector, label: String, tag: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(48.dp).testTag(tag)) {
        Icon(imageVector = icon, contentDescription = label, tint = MaterialTheme.colorScheme.onSurface)
    }
}

/** Spoken as its own words with the action "Chat settings". */
@Composable
private fun CreditsButton(balance: Int?, onClick: () -> Unit) {
    val clickLabel = stringResource(Res.string.chat_settings_open)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingXs),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .clickable(onClickLabel = clickLabel, role = Role.Button, onClick = onClick)
            .testTag("chat_credits")
            .padding(horizontal = AppDimens.SpacingMd),
    ) {
        Text(
            text = if (balance == null) {
                stringResource(Res.string.chat_header_credits)
            } else {
                pluralStringResource(Res.plurals.chat_pricing_cost, balance, balance)
            },
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        Icon(
            imageVector = Icons.Outlined.KeyboardArrowDown,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}
