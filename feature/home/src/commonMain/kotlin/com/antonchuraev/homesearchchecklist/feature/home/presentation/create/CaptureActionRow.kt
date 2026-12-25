package com.antonchuraev.homesearchchecklist.feature.home.presentation.create

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.add_item
import aichecklists.core.designsystem.generated.resources.analyze_source_link_short
import aichecklists.core.designsystem.generated.resources.analyze_source_photo
import aichecklists.core.designsystem.generated.resources.analyze_source_text_file_short
import aichecklists.core.designsystem.generated.resources.analyze_source_voice
import aichecklists.core.designsystem.generated.resources.capture_ask_gisti
import aichecklists.core.designsystem.generated.resources.capture_ask_gisti_a11y
import aichecklists.core.designsystem.generated.resources.capture_picker_title
import aichecklists.core.designsystem.generated.resources.capture_project_a11y
import aichecklists.core.designsystem.generated.resources.capture_sources_inline
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyzeInputKind
import com.antonchuraev.homesearchchecklist.desingsystem.components.ProjectMark
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiCloud
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiIcons
import com.antonchuraev.homesearchchecklist.desingsystem.containers.AdaptiveSheetOrDialog
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.checklistDisplayName
import org.jetbrains.compose.resources.stringResource

/** Where a captured task goes: what the dock's project chip and its picker need to draw a project. */
data class CaptureTarget(
    val checklistId: Long,
    val title: String,
    val isInbox: Boolean = false,
    val colorIndex: Int? = null,
    val emoji: String? = null,
)

/**
 * The dock's action row (WAVE2-NEW 2.2), for `QuickCaptureDock(actionRow = …)`: [start], "Ask Gisti",
 * and the add button. Shared by the Inbox, My day, Calendar and the project screen.
 *
 * @param canAdd the field has text.
 * @param onAskGisti closes the dock and hands the text to the chat; null hides the button (files are staged).
 * @param start [CaptureProjectChip] on the tabs, the attach button on the project screen.
 */
@Composable
fun CaptureActionRow(
    canAdd: Boolean,
    onAdd: () -> Unit,
    onAskGisti: (() -> Unit)?,
    modifier: Modifier = Modifier,
    start: @Composable () -> Unit,
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val compactAsk = maxWidth < AskLabelFrom || LocalDensity.current.fontScale >= AskLabelMaxFontScale
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = AppDimens.MinTouchTarget),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSm),
        ) {
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) { start() }
            if (onAskGisti != null) AskGistiPill(aboutText = canAdd, compact = compactAsk, onClick = onAskGisti)
            AddDisc(enabled = canAdd, onClick = onAdd)
        }
    }
}

@Composable
private fun AskGistiPill(aboutText: Boolean, compact: Boolean, onClick: () -> Unit) {
    val label = stringResource(Res.string.capture_ask_gisti)
    val name = if (aboutText) stringResource(Res.string.capture_ask_gisti_a11y) else label
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = AppSurface.bottomChromeRaised(),
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .testTag(CaptureAskGistiTag)
            .semantics {
                role = Role.Button
                contentDescription = name
            },
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = AppDimens.MinTouchTarget)
                .widthIn(min = AppDimens.MinTouchTarget)
                .padding(start = 10.dp, end = if (compact) 10.dp else AppDimens.SpacingLg)
                .clearAndSetSemantics {},
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSm),
        ) {
            GistiCloud(width = 28.dp)
            if (!compact) Text(text = label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

@Composable
private fun AddDisc(enabled: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = if (enabled) scheme.primary else scheme.onSurface.copy(alpha = 0.12f),
        contentColor = if (enabled) scheme.onPrimary else scheme.onSurface.copy(alpha = 0.38f),
        modifier = Modifier.size(AppDimens.MinTouchTarget),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = GistiIcons.Send,
                contentDescription = stringResource(Res.string.add_item),
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

/** The project the next task goes to; a tap opens [CaptureProjectPicker]. */
@Composable
fun CaptureProjectChip(target: CaptureTarget, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val name = checklistDisplayName(target.title, target.isInbox)
    val description = stringResource(Res.string.capture_project_a11y, name)
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier
            .widthIn(min = 72.dp)
            .testTag(CaptureProjectChipTag)
            .semantics {
                role = Role.Button
                contentDescription = description
            },
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = AppDimens.MinTouchTarget)
                .padding(horizontal = AppDimens.SpacingSm)
                .clearAndSetSemantics {},
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSm),
        ) {
            CaptureTargetMark(target)
            Text(
                text = name,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Icon(
                imageVector = Icons.Outlined.ExpandMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/** 24dp mark of a target: the inbox glyph, or the project's own colour and emoji. */
@Composable
private fun CaptureTargetMark(target: CaptureTarget) {
    if (target.isInbox) {
        Icon(
            imageVector = Icons.Outlined.Inbox,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp),
        )
    } else {
        ProjectMark(
            colorIndex = target.colorIndex,
            emoji = target.emoji,
            autoKey = target.checklistId,
            size = 24.dp,
            showAuto = true,
        )
    }
}

/**
 * The project picker of the capture dock and of "Move to project": one list, one look.
 *
 * The heading is part of the content because `AdaptiveSheetOrDialog` draws its `title` only in the
 * dialog branch, and a phone user would get a bare list of names.
 *
 * @param selectedId the current target, ticked; null for a move, where nothing is chosen yet.
 * @param empty what to say when there is nothing to choose from.
 */
@Composable
fun CaptureProjectPicker(
    targets: List<CaptureTarget>,
    onSelect: (Long) -> Unit,
    onDismiss: () -> Unit,
    title: String = stringResource(Res.string.capture_picker_title),
    selectedId: Long? = null,
    empty: String? = null,
) {
    AdaptiveSheetOrDialog(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AppDimens.ScreenPaddingHorizontal)
                .navigationBarsPadding(),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = AppDimens.SpacingSm)
                    .semantics { heading() },
            )
            HorizontalDivider()
            if (targets.isEmpty() && empty != null) {
                Text(
                    text = empty,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(vertical = AppDimens.SpacingLg),
                )
            }
            targets.forEach { target ->
                val chosen = target.checklistId == selectedId
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = AppDimens.MinTouchTarget)
                        .clickable { onSelect(target.checklistId) }
                        .semantics { if (selectedId != null) selected = chosen }
                        .padding(vertical = AppDimens.SpacingMd),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMd),
                ) {
                    CaptureTargetMark(target)
                    Text(
                        text = checklistDisplayName(target.title, target.isInbox),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (chosen) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * "Or a list from" and the four Analyze doors in one scrolling 48dp row, for the dock's `belowInput`.
 * The host folds it with [CollapsibleSourceRow] once there is text or the planner is open, and emits
 * `ai_entry_tapped` with its own surface.
 */
@Composable
fun CaptureSourcesRow(onSelect: (AnalyzeInputKind) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .heightIn(min = AppDimens.MinTouchTarget),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(Res.string.capture_sources_inline),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            modifier = Modifier.padding(start = AppDimens.SpacingSm, end = AppDimens.SpacingMd),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSm)) {
            SourcePill(GistiIcons.Photo, stringResource(Res.string.analyze_source_photo)) { onSelect(AnalyzeInputKind.PHOTO) }
            SourcePill(GistiIcons.File, stringResource(Res.string.analyze_source_text_file_short)) { onSelect(AnalyzeInputKind.PDF) }
            SourcePill(GistiIcons.Link, stringResource(Res.string.analyze_source_link_short)) { onSelect(AnalyzeInputKind.WEB_LINK) }
            SourcePill(GistiIcons.Mic, stringResource(Res.string.analyze_source_voice)) { onSelect(AnalyzeInputKind.VOICE) }
        }
    }
}

@Composable
private fun SourcePill(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.semantics { role = Role.Button },
        ) {
            Row(
                modifier = Modifier
                    .heightIn(min = 40.dp)
                    .padding(start = AppDimens.SpacingMd, end = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSm),
            ) {
                Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(20.dp))
                Text(text = label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
            }
        }
    }
}

internal const val CaptureProjectChipTag = "capture_project_chip"
internal const val CaptureAskGistiTag = "capture_ask_gisti"

/** Row width from which "Ask Gisti" keeps its words: a 340dp window minus the dock's side insets. */
private val AskLabelFrom = 316.dp
private const val AskLabelMaxFontScale = 1.3f
