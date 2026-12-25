package com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.analyze_source_pdf
import aichecklists.core.designsystem.generated.resources.analyze_source_photo
import aichecklists.core.designsystem.generated.resources.chat_attachment_source_audio
import aichecklists.core.designsystem.generated.resources.chat_attachment_source_text
import aichecklists.core.designsystem.generated.resources.chat_plus_link
import aichecklists.core.designsystem.generated.resources.chat_plus_link_reason
import aichecklists.core.designsystem.generated.resources.chat_plus_new_list_reason
import aichecklists.core.designsystem.generated.resources.chat_plus_title
import aichecklists.core.designsystem.generated.resources.main_prompt_new_list
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiIcons
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.AttachmentSource
import org.jetbrains.compose.resources.stringResource

/**
 * What the composer's "+" opens (WAVE2-NEW §4.3): four sources to attach, then a link and a new list.
 * Every tap closes the sheet first ([onDismiss]), then acts.
 *
 * "Audio" picks an EXISTING file; the mic records a new one. Both on purpose.
 *
 * @param onLink Prepares the composer for a link; null → no row.
 * @param onNewList Opens the manual "new list" screen; null → no row.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatAttachmentSourceSheet(
    onSourceSelected: (AttachmentSource) -> Unit,
    onDismiss: () -> Unit,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    onLink: (() -> Unit)? = null,
    onNewList: (() -> Unit)? = null,
) {
    fun pick(source: AttachmentSource) {
        onDismiss()
        onSourceSelected(source)
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(bottom = AppDimens.SpacingLg),
        ) {
            Text(
                text = stringResource(Res.string.chat_plus_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 20.dp).semantics { heading() },
            )
            SourceTileGrid(
                tiles = listOf(
                    SourceTile(GistiIcons.Photo, stringResource(Res.string.analyze_source_photo), "chat_plus_photo") {
                        pick(AttachmentSource.Image)
                    },
                    SourceTile(GistiIcons.File, stringResource(Res.string.analyze_source_pdf), "chat_plus_pdf") {
                        pick(AttachmentSource.Pdf)
                    },
                    SourceTile(GistiIcons.Text, stringResource(Res.string.chat_attachment_source_text), "chat_plus_text") {
                        pick(AttachmentSource.Text)
                    },
                    SourceTile(GistiIcons.Audio, stringResource(Res.string.chat_attachment_source_audio), "chat_plus_audio") {
                        pick(AttachmentSource.Audio)
                    },
                ),
                fill = AppSurface.card(),
                modifier = Modifier.padding(horizontal = 20.dp, vertical = AppDimens.SpacingMd),
            )
            if (onLink != null) {
                PlusRow(
                    icon = GistiIcons.Link,
                    title = stringResource(Res.string.chat_plus_link),
                    reason = stringResource(Res.string.chat_plus_link_reason),
                    testTag = "chat_plus_link",
                ) {
                    onDismiss()
                    onLink()
                }
            }
            if (onNewList != null) {
                PlusRow(
                    icon = Icons.Outlined.Edit,
                    title = stringResource(Res.string.main_prompt_new_list),
                    reason = stringResource(Res.string.chat_plus_new_list_reason),
                    testTag = "chat_plus_new_list",
                ) {
                    onDismiss()
                    onNewList()
                }
            }
        }
    }
}

@Composable
private fun PlusRow(icon: ImageVector, title: String, reason: String, testTag: String, onClick: () -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingLg),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 64.dp)
            .padding(horizontal = 20.dp, vertical = AppDimens.SpacingSm),
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(24.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            Text(reason, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
