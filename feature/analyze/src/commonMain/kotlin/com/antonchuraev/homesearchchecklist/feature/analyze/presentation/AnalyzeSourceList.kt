package com.antonchuraev.homesearchchecklist.feature.analyze.presentation

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.analyze_source_file_hint
import aichecklists.core.designsystem.generated.resources.analyze_source_link_hint
import aichecklists.core.designsystem.generated.resources.analyze_source_link_short
import aichecklists.core.designsystem.generated.resources.analyze_source_photo
import aichecklists.core.designsystem.generated.resources.analyze_source_photo_hint
import aichecklists.core.designsystem.generated.resources.analyze_source_text_file_short
import aichecklists.core.designsystem.generated.resources.analyze_source_text_hint
import aichecklists.core.designsystem.generated.resources.analyze_source_text_short
import aichecklists.core.designsystem.generated.resources.analyze_source_voice
import aichecklists.core.designsystem.generated.resources.analyze_source_voice_hint
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import com.antonchuraev.homesearchchecklist.core.filepicker.api.picker.FilePickerLauncher
import com.antonchuraev.homesearchchecklist.core.filepicker.api.picker.FilePickerResult
import com.antonchuraev.homesearchchecklist.core.filepicker.api.picker.FilePickerType
import com.antonchuraev.homesearchchecklist.core.filepicker.api.picker.rememberFilePickerLauncher
import com.antonchuraev.homesearchchecklist.desingsystem.components.StartActionRow
import com.antonchuraev.homesearchchecklist.desingsystem.components.groupPositionOf
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.model.InputDataType
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

private class SourceRow(
    val icon: ImageVector,
    val title: StringResource,
    val hint: StringResource,
    val testTag: String,
    val onClick: () -> Unit,
)

/** What a list can be made from: one tap opens the picker itself, the field or the recorder. */
@Composable
internal fun AnalyzeSourceList(
    onPickPhoto: () -> Unit,
    onPickDocument: () -> Unit,
    onTypeSelected: (InputDataType) -> Unit,
    modifier: Modifier = Modifier,
) {
    val rows = listOf(
        SourceRow(
            icon = Icons.Outlined.PhotoCamera,
            title = Res.string.analyze_source_photo,
            hint = Res.string.analyze_source_photo_hint,
            testTag = "analyze_source_photo",
            onClick = onPickPhoto,
        ),
        SourceRow(
            icon = Icons.Outlined.Description,
            title = Res.string.analyze_source_text_file_short,
            hint = Res.string.analyze_source_file_hint,
            testTag = "analyze_source_file",
            onClick = onPickDocument,
        ),
        SourceRow(
            icon = Icons.Outlined.Link,
            title = Res.string.analyze_source_link_short,
            hint = Res.string.analyze_source_link_hint,
            testTag = "analyze_source_link",
            onClick = { onTypeSelected(InputDataType.WEB_LINK) },
        ),
        SourceRow(
            icon = Icons.AutoMirrored.Outlined.Notes,
            title = Res.string.analyze_source_text_short,
            hint = Res.string.analyze_source_text_hint,
            testTag = "analyze_source_text",
            onClick = { onTypeSelected(InputDataType.RAW_TEXT) },
        ),
        SourceRow(
            icon = Icons.Outlined.Mic,
            title = Res.string.analyze_source_voice,
            hint = Res.string.analyze_source_voice_hint,
            testTag = "analyze_source_voice",
            onClick = { onTypeSelected(InputDataType.VOICE) },
        ),
    )
    Column(modifier) {
        rows.forEachIndexed { index, row ->
            StartActionRow(
                icon = row.icon,
                text = stringResource(row.title),
                supporting = stringResource(row.hint),
                onClick = row.onClick,
                position = groupPositionOf(index, rows.size),
                modifier = Modifier.testTag(row.testTag),
            )
        }
    }
}

/** Opens the system pickers of the list. */
internal class SourcePickers(val photo: () -> Unit, val document: () -> Unit)

/** Two taps in one breath open one picker. */
private val PickerDoubleTapWindow = 800.milliseconds

/**
 * The launchers behind the "Photo" and "File" rows. They belong to the screen, not to the list: a file
 * picked while the process was away still has a launcher to come back to, whatever the page shows by then.
 *
 * [rememberLauncher] is the same test seam as in [EntryMaterialPickerOneShot].
 */
@Composable
internal fun rememberSourcePickers(
    onIntent: (AnalyzeScreenIntent) -> Unit,
    rememberLauncher: @Composable (
        type: FilePickerType,
        onResult: (FilePickerResult?) -> Unit,
    ) -> FilePickerLauncher = { type, onResult -> rememberFilePickerLauncher(type, onResult) },
): SourcePickers {
    val send by rememberUpdatedState(onIntent)
    val photo = rememberLauncher(FilePickerType.IMAGE) { result ->
        send(
            if (result != null) {
                AnalyzeScreenIntent.OnPhotoPicked(result.filePath, result.fileName)
            } else {
                AnalyzeScreenIntent.OnPickerCancelled(setOf(InputDataType.PHOTO))
            },
        )
    }
    val document = rememberLauncher(FilePickerType.DOCUMENT) { result ->
        send(
            if (result != null) {
                AnalyzeScreenIntent.OnDocumentPicked(result.filePath, result.fileName, result.mimeType)
            } else {
                AnalyzeScreenIntent.OnPickerCancelled(setOf(InputDataType.PDF, InputDataType.TEXT_FILE))
            },
        )
    }
    return remember(photo, document) {
        var opened: TimeMark? = null
        fun open(launcher: FilePickerLauncher) {
            if (opened?.let { it.elapsedNow() < PickerDoubleTapWindow } == true) return
            opened = TimeSource.Monotonic.markNow()
            launcher.launch()
        }
        SourcePickers(photo = { open(photo) }, document = { open(document) })
    }
}
