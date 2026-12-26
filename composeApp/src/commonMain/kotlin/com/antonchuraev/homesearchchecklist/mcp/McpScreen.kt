package com.antonchuraev.homesearchchecklist.mcp

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.mcp_copy_button
import aichecklists.core.designsystem.generated.resources.mcp_cta_guide
import aichecklists.core.designsystem.generated.resources.mcp_endpoint_copied
import aichecklists.core.designsystem.generated.resources.mcp_intro
import aichecklists.core.designsystem.generated.resources.mcp_step_copy
import aichecklists.core.designsystem.generated.resources.mcp_step_paste
import aichecklists.core.designsystem.generated.resources.mcp_step_paste_hint
import aichecklists.core.designsystem.generated.resources.mcp_step_signin
import aichecklists.core.designsystem.generated.resources.mcp_step_signin_hint
import aichecklists.core.designsystem.generated.resources.mcp_title
import aichecklists.core.designsystem.generated.resources.open_link_failed
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButton
import com.antonchuraev.homesearchchecklist.desingsystem.components.GroupPosition
import com.antonchuraev.homesearchchecklist.desingsystem.components.groupEdgePadding
import com.antonchuraev.homesearchchecklist.desingsystem.components.groupSegment
import com.antonchuraev.homesearchchecklist.desingsystem.containers.AppScaffold
import com.antonchuraev.homesearchchecklist.desingsystem.containers.plateContentWidth
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapeTokens
import com.antonchuraev.homesearchchecklist.integrations.NumberedStep
import com.antonchuraev.homesearchchecklist.navigation.safeOpenUriResult
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/**
 * "Claude and other apps": what connecting gives, then three numbered steps. The page is static, so
 * there is no ViewModel, no loading and no error state.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun McpScreen(onBack: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    val uriHandler = LocalUriHandler.current
    val logger: AppLogger = koinInject()
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val copiedMessage = stringResource(Res.string.mcp_endpoint_copied)
    val openFailedMessage = stringResource(Res.string.open_link_failed)

    fun say(message: String) {
        // A second tap answers at once instead of queueing behind the first message.
        snackbarHostState.currentSnackbarData?.dismiss()
        scope.launch { snackbarHostState.showSnackbar(message, duration = SnackbarDuration.Short) }
    }

    AppScaffold(
        title = stringResource(Res.string.mcp_title),
        startAlignedTitle = true,
        titleOnPlate = true,
        onBackButtonClick = onBack,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) {
        McpContent(
            onCopyEndpoint = {
                clipboard.setText(AnnotatedString(McpConfig.MCP_ENDPOINT_URL))
                say(copiedMessage)
            },
            // A device without a browser throws from openUri (Crashlytics c1aeb170).
            onOpenGuide = {
                if (!safeOpenUriResult(uriHandler, logger, McpConfig.CONNECTION_GUIDE_URL, TAG)) say(openFailedMessage)
            },
        )
    }
}

@Composable
internal fun McpContent(
    onCopyEndpoint: () -> Unit,
    onOpenGuide: () -> Unit,
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Column(
            Modifier
                .plateContentWidth()
                .padding(horizontal = AppDimens.ScreenPaddingHorizontal, vertical = AppDimens.SpacingSm),
        ) {
            Text(
                text = stringResource(Res.string.mcp_intro),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = AppDimens.SpacingXs, end = AppDimens.SpacingXs, bottom = AppDimens.SpacingLg),
            )
            Column(Modifier.fillMaxWidth().groupSegment(GroupPosition.Single).groupEdgePadding(GroupPosition.Single)) {
                NumberedStep(number = 1, title = stringResource(Res.string.mcp_step_copy)) {
                    Address(onCopyEndpoint)
                    AppButton(
                        text = stringResource(Res.string.mcp_copy_button),
                        onClick = onCopyEndpoint,
                        icon = Icons.Outlined.ContentCopy,
                        modifier = Modifier.fillMaxWidth().padding(top = AppDimens.SpacingSm).testTag("mcp_copy_address"),
                    )
                }
                NumberedStep(number = 2, title = stringResource(Res.string.mcp_step_paste)) {
                    StepHint(stringResource(Res.string.mcp_step_paste_hint))
                }
                NumberedStep(number = 3, title = stringResource(Res.string.mcp_step_signin)) {
                    StepHint(stringResource(Res.string.mcp_step_signin_hint))
                }
            }
            GuideLink(onOpenGuide)
        }
    }
}

/** The whole address, never cut. It breaks after the scheme and, where it still does not fit, after a dot or a slash. */
@Composable
private fun Address(onCopy: () -> Unit) {
    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = stringResource(Res.string.mcp_copy_button), role = Role.Button, onClick = onCopy)
            .heightIn(min = AppDimens.MinTouchTarget)
            .testTag("mcp_address"),
    ) {
        Text(
            text = McpConfig.MCP_ENDPOINT_URL.replace(".", ".\u200B").replace("dev/", "dev/\u200B").replace("://", "://\n"),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun StepHint(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun GuideLink(onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSm),
        modifier = Modifier
            .padding(top = AppDimens.SpacingSm)
            .clip(AppShapeTokens.Button)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = AppDimens.MinTouchTarget)
            .padding(horizontal = AppDimens.SpacingXs)
            .testTag("mcp_guide"),
    ) {
        Text(
            text = stringResource(Res.string.mcp_cta_guide),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f, fill = false),
        )
        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
    }
}

private const val TAG = "Mcp"
