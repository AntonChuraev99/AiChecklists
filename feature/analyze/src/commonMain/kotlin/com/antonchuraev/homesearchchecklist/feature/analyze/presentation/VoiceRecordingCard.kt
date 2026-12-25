package com.antonchuraev.homesearchchecklist.feature.analyze.presentation

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.analyze_voice_done
import aichecklists.core.designsystem.generated.resources.analyze_voice_idle_title
import aichecklists.core.designsystem.generated.resources.analyze_voice_recording
import aichecklists.core.designsystem.generated.resources.analyze_voice_tap_to_record
import aichecklists.core.designsystem.generated.resources.cancel
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButtonText
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiCloud
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiCloudMood
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

private const val WaveBars = 14
private const val WaveSampleMs = 90L
private val WaveHeight = 44.dp
private val BarWidth = 5.dp
private val MinBarHeight = 5.dp

/**
 * Recording a voice note: Gisti listening, the time, and ONE round button, a microphone before the
 * recording and a check while it runs. "Cancel" throws the recording away.
 *
 * [level] is the microphone's loudness, 0..1. Null = the recorder does not report it; no wave is
 * drawn then, a made-up one would say "I hear you" to a dead microphone.
 */
@Composable
internal fun VoiceRecordingCard(
    isRecording: Boolean,
    elapsedMs: Long,
    level: (() -> Float)?,
    onStart: () -> Unit,
    onDone: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(32.dp),
        color = AppSurface.card(),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(start = 20.dp, top = 20.dp, end = 20.dp, bottom = 12.dp)) {
            Text(
                text = stringResource(
                    if (isRecording) Res.string.analyze_voice_recording else Res.string.analyze_voice_idle_title,
                ),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            Text(
                text = if (isRecording) formatDuration(elapsedMs) else stringResource(Res.string.analyze_voice_tap_to_record),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMd),
                modifier = Modifier.fillMaxWidth().padding(top = AppDimens.SpacingXl, bottom = AppDimens.SpacingSm),
            ) {
                GistiCloud(
                    width = 76.dp,
                    mood = if (isRecording) GistiCloudMood.Listen else GistiCloudMood.Idle,
                    animated = isRecording,
                )
                Box(Modifier.weight(1f).height(WaveHeight), contentAlignment = Alignment.Center) {
                    if (isRecording && level != null) LevelWave(level)
                }
                Surface(
                    onClick = if (isRecording) onDone else onStart,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(60.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isRecording) Icons.Outlined.Check else Icons.Outlined.Mic,
                            contentDescription = stringResource(
                                if (isRecording) Res.string.analyze_voice_done else Res.string.analyze_voice_tap_to_record,
                            ),
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }
            }
            if (isRecording) {
                AppButtonText(text = stringResource(Res.string.cancel), onClick = onCancel)
            }
        }
    }
}

/** The last [WaveBars] loudness samples, newest on the right. Drawn only, nothing recomposes. */
@Composable
private fun LevelWave(level: () -> Float) {
    val samples = remember { mutableStateListOf<Float>().apply { repeat(WaveBars) { add(0f) } } }
    val currentLevel by rememberUpdatedState(level)
    LaunchedEffect(Unit) {
        while (true) {
            samples.removeAt(0)
            samples.add(currentLevel().coerceIn(0f, 1f))
            delay(WaveSampleMs)
        }
    }
    val color = MaterialTheme.colorScheme.primary
    Canvas(Modifier.fillMaxWidth().height(WaveHeight)) {
        val bar = BarWidth.toPx()
        val step = (size.width - bar) / (WaveBars - 1)
        samples.forEachIndexed { index, value ->
            val height = MinBarHeight.toPx() + (size.height - MinBarHeight.toPx()) * value
            drawRoundRect(
                color = color,
                topLeft = Offset(index * step, (size.height - height) / 2f),
                size = Size(bar, height),
                cornerRadius = CornerRadius(bar / 2f),
            )
        }
    }
}

internal fun formatDuration(durationMs: Long): String {
    val totalSeconds = durationMs / 1000
    return "${totalSeconds / 60}:${(totalSeconds % 60).toString().padStart(2, '0')}"
}
