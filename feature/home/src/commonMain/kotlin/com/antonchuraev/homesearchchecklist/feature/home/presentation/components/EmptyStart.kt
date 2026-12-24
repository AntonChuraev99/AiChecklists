package com.antonchuraev.homesearchchecklist.feature.home.presentation.components

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.empty_ask_gisti_list
import aichecklists.core.designsystem.generated.resources.empty_first_item
import aichecklists.core.designsystem.generated.resources.empty_first_row
import aichecklists.core.designsystem.generated.resources.empty_have_file
import aichecklists.core.designsystem.generated.resources.empty_have_link
import aichecklists.core.designsystem.generated.resources.empty_have_photo
import aichecklists.core.designsystem.generated.resources.empty_have_title
import aichecklists.core.designsystem.generated.resources.empty_have_voice
import aichecklists.core.designsystem.generated.resources.empty_or_start_faster
import aichecklists.core.designsystem.generated.resources.empty_try_1
import aichecklists.core.designsystem.generated.resources.empty_try_2
import aichecklists.core.designsystem.generated.resources.empty_try_3
import aichecklists.core.designsystem.generated.resources.empty_try_title
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyzeInputKind
import com.antonchuraev.homesearchchecklist.desingsystem.components.FirstRowCard
import com.antonchuraev.homesearchchecklist.desingsystem.components.StartActionRow
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiCloud
import com.antonchuraev.homesearchchecklist.desingsystem.components.groupPositionOf
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsParams
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker

/**
 * The host's ways to fill ONE project, for its empty page and its empty screen. They open the chat,
 * which is outside this module, so each is nullable: null = its row is not drawn, never a dead row.
 *
 * No photo here: both the chat and Analyze turn a file into a NEW list, and Analyze's fill mode only
 * ticks items the list already has, so on an empty project it would spend credits and add nothing.
 *
 * @property onAskGisti opens the chat about this list, asking Gisti to write it.
 * @property onVoice opens the same chat already recording; what the user says is added to this list.
 */
@Immutable
data class ProjectStartActions(
    val onAskGisti: ((checklistId: Long, name: String) -> Unit)? = null,
    val onVoice: ((checklistId: Long, name: String) -> Unit)? = null,
) {
    val isEmpty: Boolean get() = onAskGisti == null && onVoice == null
}

/** Reports a tap on a faster way to fill an empty project. [kind] is null when Gisti writes the list. */
internal fun AnalyticsTracker.projectStartTapped(kind: AnalyzeInputKind?, source: String) = event(
    AnalyticsEvents.AiEntry.TAPPED,
    buildMap {
        put(AnalyticsParams.DESTINATION, "ai_chat")
        put(AnalyticsParams.SOURCE, source)
        kind?.let { put(AnalyticsParams.INPUT_TYPE, it.wire) }
    },
)

/** These actions with [report] called before each one leaves the screen. */
internal fun ProjectStartActions.reporting(report: (AnalyzeInputKind?) -> Unit) = ProjectStartActions(
    onAskGisti = onAskGisti?.let { open ->
        { id, name ->
            report(null)
            open(id, name)
        }
    },
    onVoice = onVoice?.let { open ->
        { id, name ->
            report(AnalyzeInputKind.VOICE)
            open(id, name)
        }
    },
)

/** Heading of a group on an empty page. */
@Composable
internal fun EmptyStartHeading(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier
            .fillMaxWidth()
            .padding(top = AppDimens.SpacingXl, bottom = AppDimens.SpacingSm)
            .semantics { heading() },
    )
}

/**
 * The empty Inbox: the first row, three tasks to try, four things the user may already have.
 *
 * @param onAddTask opens the capture dock; null where the shell's "+" is the door (rail, drawer).
 * @param onExample puts the example's text into the capture dock. Nothing is saved until "Add".
 */
@Composable
internal fun InboxEmptyStart(
    onAddTask: (() -> Unit)?,
    onExample: (String) -> Unit,
    onSource: (AnalyzeInputKind) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        if (onAddTask != null) {
            FirstRowCard(placeholder = stringResource(Res.string.empty_first_row), onClick = onAddTask)
        }
        EmptyStartHeading(stringResource(Res.string.empty_try_title))
        Examples.forEachIndexed { index, example ->
            val text = stringResource(example)
            StartActionRow(
                icon = Icons.Outlined.Add,
                text = text,
                onClick = { onExample(text) },
                position = groupPositionOf(index, Examples.size),
            )
        }
        EmptyStartHeading(stringResource(Res.string.empty_have_title))
        InboxSources.forEachIndexed { index, source ->
            StartActionRow(
                icon = source.icon,
                text = stringResource(source.label),
                onClick = { onSource(source.kind) },
                position = groupPositionOf(index, InboxSources.size),
            )
        }
    }
}

/** An empty project: the first item, then the faster ways the host offers. [name] is what the chat shows. */
@Composable
internal fun ProjectEmptyStart(
    checklistId: Long,
    name: String,
    onAddItem: (() -> Unit)?,
    actions: ProjectStartActions?,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        if (onAddItem != null) {
            FirstRowCard(placeholder = stringResource(Res.string.empty_first_item), onClick = onAddItem)
        }
        if (actions == null || actions.isEmpty) return@Column
        EmptyStartHeading(stringResource(Res.string.empty_or_start_faster))
        val askGisti = actions.onAskGisti
        val onVoice = actions.onVoice
        val size = listOfNotNull(askGisti, onVoice).size
        if (askGisti != null) {
            StartActionRow(
                leading = { GistiCloud(width = 28.dp) },
                text = stringResource(Res.string.empty_ask_gisti_list),
                onClick = { askGisti(checklistId, name) },
                position = groupPositionOf(0, size),
            )
        }
        if (onVoice != null) {
            StartActionRow(
                icon = VoiceSource.icon,
                text = stringResource(VoiceSource.label),
                onClick = { onVoice(checklistId, name) },
                position = groupPositionOf(size - 1, size),
            )
        }
    }
}

private class StartSource(val kind: AnalyzeInputKind, val icon: ImageVector, val label: StringResource)

private val Examples = listOf(Res.string.empty_try_1, Res.string.empty_try_2, Res.string.empty_try_3)

private val PhotoSource =
    StartSource(AnalyzeInputKind.PHOTO, Icons.Outlined.PhotoCamera, Res.string.empty_have_photo)
private val VoiceSource =
    StartSource(AnalyzeInputKind.VOICE, Icons.Outlined.Mic, Res.string.empty_have_voice)

private val InboxSources = listOf(
    PhotoSource,
    StartSource(AnalyzeInputKind.PDF, Icons.Outlined.PictureAsPdf, Res.string.empty_have_file),
    StartSource(AnalyzeInputKind.WEB_LINK, Icons.Outlined.Link, Res.string.empty_have_link),
    VoiceSource,
)
