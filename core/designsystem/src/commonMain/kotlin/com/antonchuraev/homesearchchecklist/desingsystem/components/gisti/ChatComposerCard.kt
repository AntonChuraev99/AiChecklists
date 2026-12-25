package com.antonchuraev.homesearchchecklist.desingsystem.components.gisti

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.chat_input_placeholder_with_attachment
import aichecklists.core.designsystem.generated.resources.chat_input_transcribing_placeholder
import aichecklists.core.designsystem.generated.resources.chat_plus_description
import aichecklists.core.designsystem.generated.resources.chat_record_cancel
import aichecklists.core.designsystem.generated.resources.chat_record_finish
import aichecklists.core.designsystem.generated.resources.chat_record_voice
import aichecklists.core.designsystem.generated.resources.chat_recording
import aichecklists.core.designsystem.generated.resources.chat_send_action
import aichecklists.core.designsystem.generated.resources.chat_stop
import aichecklists.core.designsystem.generated.resources.chat_voice_release_cancel_hint
import aichecklists.core.designsystem.generated.resources.chat_working
import aichecklists.core.designsystem.generated.resources.nav_ask_pill_call_description
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppChatColors
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalIsDarkTheme
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

/** What the blue disc of [ChatComposerCard] does. The disc itself never moves, only its glyph changes. */
enum class ComposerMainAction { Send, Call, Finish, Stop }

/** One rule for the disc: recording → finish it, an answer on the way → stop, else send or call. */
fun composerMainAction(
    isRecording: Boolean,
    isWorking: Boolean,
    canSend: Boolean,
    hasCallEntry: Boolean,
): ComposerMainAction = when {
    isRecording -> ComposerMainAction.Finish
    isWorking -> ComposerMainAction.Stop
    canSend || !hasCallEntry -> ComposerMainAction.Send
    else -> ComposerMainAction.Call
}

/**
 * The two-line composer of the full-height chat (WAVE2-NEW §4): the field on the first line, three
 * discs under it.
 *
 * ```
 * ┌──────────────────────────────┐  raised card, r28, 12dp from the screen edges
 * │ Ask or add a task            │
 * │ (+)                 (mic)(●) │  ● = call while empty · send · finish a recording · stop an answer
 * └──────────────────────────────┘
 * ```
 *
 * A VARIANT, not a replacement: the docks, the project screen and onboarding keep [ChatInputRow].
 *
 * The mic takes a tap (records until the check or the cross) and the old press-and-hold (release
 * finishes, drag up cancels). It stays beside a draft: a transcript is appended to the typed text.
 * Applies no window insets, the host owns them.
 *
 * @param onPlusClick Opens the source sheet.
 * @param attachments Picked files, drawn above the text inside the card.
 * @param isWorking An answer is on the way: the field stays editable, the disc is "stop" ([onStop]).
 * @param voiceLevel Loudness 0..1 while recording; null → no bars, only the time.
 * @param highlight Range of [text] shown as recognised (a date).
 * @param onCallClick Starts a voice call; null → no call here, the disc is a disabled send while empty.
 */
@Composable
fun ChatComposerCard(
    text: String,
    onTextChange: (String) -> Unit,
    onSend: () -> Unit,
    placeholder: String,
    onPlusClick: () -> Unit,
    onVoiceRecordingStarted: () -> Unit,
    onVoiceRecordingStopped: () -> Unit,
    onVoiceRecordingCancelled: () -> Unit,
    modifier: Modifier = Modifier,
    attachments: (@Composable () -> Unit)? = null,
    hasAttachments: Boolean = false,
    canSend: Boolean = false,
    isRecording: Boolean = false,
    isTranscribing: Boolean = false,
    isWorking: Boolean = false,
    onStop: () -> Unit = {},
    recordingDurationMs: Long = 0L,
    voiceLevel: (() -> Float)? = null,
    isDragCancel: Boolean = false,
    onDragCancelChanged: ((Boolean) -> Unit)? = null,
    highlight: IntRange? = null,
    focusRequester: FocusRequester? = null,
    onCallClick: (() -> Unit)? = null,
) {
    var isFieldFocused by remember { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    val toolsEnabled = !isTranscribing && !isWorking
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = AppChatColors.raised(),
        border = if (isFieldFocused || isRecording) {
            BorderStroke(2.dp, scheme.primary)
        } else {
            BorderStroke(1.dp, AppChatColors.contentOutline())
        },
        modifier = modifier
            .fillMaxWidth()
            .padding(start = AppDimens.SpacingMd, end = AppDimens.SpacingMd, top = AppDimens.SpacingSm, bottom = AppDimens.SpacingMd),
    ) {
        Column {
            attachments?.invoke()
            ComposerField(
                text = text,
                onTextChange = onTextChange,
                onSend = onSend,
                hint = when {
                    isRecording && isDragCancel -> stringResource(Res.string.chat_voice_release_cancel_hint)
                    isRecording -> stringResource(Res.string.chat_recording)
                    isTranscribing -> stringResource(Res.string.chat_input_transcribing_placeholder)
                    isWorking -> stringResource(Res.string.chat_working)
                    hasAttachments -> stringResource(Res.string.chat_input_placeholder_with_attachment)
                    else -> placeholder
                },
                hintColor = when {
                    isRecording && isDragCancel -> scheme.error
                    // A status, not an invitation to type: full strength.
                    isTranscribing || isRecording -> scheme.onSurface
                    else -> scheme.onSurfaceVariant
                },
                hintIsStatus = isTranscribing || isRecording,
                canSend = canSend,
                enabled = !isRecording && !isTranscribing,
                highlight = highlight,
                focusRequester = focusRequester,
                onFocusChanged = { isFieldFocused = it },
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                // 4dp here + 4dp inside the 48dp target = the disc 8dp from the card's edge.
                modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, bottom = 4.dp),
            ) {
                ToolDisc(
                    icon = if (isRecording) GistiIcons.Close else GistiIcons.Plus,
                    contentDescription = stringResource(
                        if (isRecording) Res.string.chat_record_cancel else Res.string.chat_plus_description,
                    ),
                    enabled = !isTranscribing,
                    onClick = if (isRecording) onVoiceRecordingCancelled else onPlusClick,
                    modifier = Modifier.testTag(if (isRecording) "chat_composer_cancel" else "chat_composer_plus"),
                )
                Box(modifier = Modifier.weight(1f).height(TargetSize)) {
                    // Never leaves the tree while recording: the press that started it is still on this node.
                    MicDisc(
                        enabled = toolsEnabled,
                        isRecording = isRecording,
                        isTranscribing = isTranscribing,
                        onStarted = onVoiceRecordingStarted,
                        onStopped = onVoiceRecordingStopped,
                        onCancelled = onVoiceRecordingCancelled,
                        onDragCancelChanged = onDragCancelChanged,
                        modifier = Modifier.align(Alignment.CenterEnd),
                    )
                    if (isRecording) {
                        RecordingMeter(recordingDurationMs, voiceLevel, Modifier.align(Alignment.Center).fillMaxWidth())
                    }
                }
                val action = composerMainAction(isRecording, isWorking, canSend, onCallClick != null)
                MainDisc(
                    action = action,
                    enabled = when (action) {
                        ComposerMainAction.Finish, ComposerMainAction.Stop -> true
                        ComposerMainAction.Send -> canSend && !isTranscribing
                        ComposerMainAction.Call -> !isTranscribing
                    },
                    onClick = {
                        when (action) {
                            ComposerMainAction.Finish -> onVoiceRecordingStopped()
                            ComposerMainAction.Stop -> onStop()
                            ComposerMainAction.Send -> onSend()
                            ComposerMainAction.Call -> onCallClick?.invoke()
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun ComposerField(
    text: String,
    onTextChange: (String) -> Unit,
    onSend: () -> Unit,
    hint: String,
    hintColor: Color,
    hintIsStatus: Boolean,
    canSend: Boolean,
    enabled: Boolean,
    highlight: IntRange?,
    focusRequester: FocusRequester?,
    onFocusChanged: (Boolean) -> Unit,
) {
    // An outside change (prefill, transcript, clear after send) puts the caret at the end; a plain String
    // field would drop it to the start. Typing round-trips the same string, so this never moves the caret.
    var value by remember { mutableStateOf(TextFieldValue(text, TextRange(text.length))) }
    LaunchedEffect(text) {
        if (text != value.text) value = TextFieldValue(text, TextRange(text.length))
    }
    val highlightColor = MaterialTheme.colorScheme.primaryContainer
    val transformation = remember(highlight, highlightColor) { HighlightTransformation(highlight, highlightColor) }
    val style = MaterialTheme.typography.bodyLarge
    BasicTextField(
        value = value,
        onValueChange = { new ->
            value = new
            if (new.text != text) onTextChange(new.text)
        },
        enabled = enabled,
        maxLines = 4,
        textStyle = style.copy(color = MaterialTheme.colorScheme.onSurface),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        visualTransformation = transformation,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            imeAction = if (canSend) ImeAction.Send else ImeAction.Default,
        ),
        keyboardActions = KeyboardActions(onSend = { onSend() }),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("chat_composer_field")
            .let { base -> focusRequester?.let { base.focusRequester(it) } ?: base }
            .onFocusChanged { onFocusChanged(it.isFocused) },
        decorationBox = { field ->
            // The padding is inside the field: a tap anywhere on the first line focuses it.
            Box(modifier = Modifier.fillMaxWidth().padding(start = 20.dp, top = 16.dp, end = 20.dp, bottom = 8.dp)) {
                if (value.text.isEmpty()) {
                    ChatInputPlaceholder(
                        text = hint,
                        color = hintColor,
                        modifier = if (hintIsStatus) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier,
                    )
                }
                field()
            }
        },
    )
}

/** Marks a recognised range without touching the text, so offsets map one to one. */
private class HighlightTransformation(private val range: IntRange?, private val color: Color) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        // The range belongs to the last parsed text; a shorter one may already be in the field.
        val shown = if (range == null || range.isEmpty() || range.last >= text.length) {
            text
        } else {
            AnnotatedString.Builder(text).apply {
                addStyle(SpanStyle(background = color), range.first, range.last + 1)
            }.toAnnotatedString()
        }
        return TransformedText(shown, OffsetMapping.Identity)
    }
}

@Composable
private fun toolFill(): Color =
    if (LocalIsDarkTheme.current) MaterialTheme.colorScheme.surfaceContainerHighest else AppSurface.recessed()

@Composable
private fun Disc(fill: Color, glyphColor: Color, icon: ImageVector) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(DiscSize).background(fill, CircleShape)) {
        Crossfade(targetState = icon, animationSpec = tween(GLYPH_FADE_MS), label = "composer_disc_glyph") {
            Icon(imageVector = it, contentDescription = null, tint = glyphColor, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
internal fun ToolDisc(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(TargetSize)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
    ) {
        Disc(toolFill(), MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else DISABLED_GLYPH), icon)
    }
}

@Composable
internal fun MainDisc(
    action: ComposerMainAction,
    enabled: Boolean,
    onClick: () -> Unit,
    tag: String = "chat_composer_${action.name.lowercase()}",
) {
    val scheme = MaterialTheme.colorScheme
    val label = stringResource(
        when (action) {
            ComposerMainAction.Send -> Res.string.chat_send_action
            ComposerMainAction.Call -> Res.string.nav_ask_pill_call_description
            ComposerMainAction.Finish -> Res.string.chat_record_finish
            ComposerMainAction.Stop -> Res.string.chat_stop
        },
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .testTag(tag)
            .size(TargetSize)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
    ) {
        Disc(
            fill = if (enabled) scheme.primary else scheme.onSurface.copy(alpha = 0.12f),
            glyphColor = if (enabled) scheme.onPrimary else scheme.onSurface.copy(alpha = DISABLED_GLYPH),
            icon = when (action) {
                ComposerMainAction.Send -> GistiIcons.Send
                ComposerMainAction.Call -> GistiIcons.Call
                ComposerMainAction.Finish -> GistiIcons.Check
                ComposerMainAction.Stop -> GistiIcons.Stop
            },
        )
    }
}

/**
 * Tap or press-and-hold. The cancel distance is measured in WINDOW coordinates: the keyboard leaves when
 * recording starts, so this node slides under a still finger (see [GistiMicSendButton]).
 */
@Composable
internal fun MicDisc(
    enabled: Boolean,
    isRecording: Boolean,
    isTranscribing: Boolean,
    onStarted: () -> Unit,
    onStopped: () -> Unit,
    onCancelled: () -> Unit,
    onDragCancelChanged: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    tag: String = "chat_composer_mic",
) {
    val label = stringResource(Res.string.chat_record_voice)
    val enabledLatest by rememberUpdatedState(enabled && !isRecording)
    val onStartedLatest by rememberUpdatedState(onStarted)
    val onStoppedLatest by rememberUpdatedState(onStopped)
    val onCancelledLatest by rememberUpdatedState(onCancelled)
    val onDragCancelLatest by rememberUpdatedState(onDragCancelChanged)
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .testTag(tag)
            .size(TargetSize)
            // Invisible under the meter while recording, but alive: the gesture ends on this node.
            .alpha(if (isRecording) 0f else 1f)
            .onGloballyPositioned { coordinates = it }
            // The key must not change while recording, that would cancel the press in flight.
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    if (!enabledLatest) return@awaitEachGesture
                    fun windowY(local: Offset): Float =
                        coordinates?.takeIf { it.isAttached }?.localToWindow(local)?.y ?: local.y
                    val downY = windowY(down.position)
                    var releasedAt = down.uptimeMillis
                    var cancelArmed = false
                    onStartedLatest()
                    onDragCancelLatest?.invoke(false)
                    do {
                        val change = awaitPointerEvent().changes.firstOrNull() ?: break
                        releasedAt = change.uptimeMillis
                        val armed = windowY(change.position) - downY < -CancelDrag.toPx()
                        if (armed != cancelArmed) {
                            cancelArmed = armed
                            onDragCancelLatest?.invoke(armed)
                        }
                        change.consume()
                    } while (change.pressed)
                    onDragCancelLatest?.invoke(false)
                    when {
                        cancelArmed -> onCancelledLatest()
                        // A tap: keep recording, the check and the cross end it.
                        releasedAt - down.uptimeMillis < TAP_MAX_MS -> Unit
                        else -> onStoppedLatest()
                    }
                }
            }
            .then(
                if (isRecording) {
                    Modifier.clearAndSetSemantics {}
                } else {
                    Modifier.semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = label
                        if (enabled) onClick { onStarted(); true } else disabled()
                    }
                },
            ),
    ) {
        if (isTranscribing) {
            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
        } else {
            Disc(toolFill(), MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else DISABLED_GLYPH), GistiIcons.Mic)
        }
    }
}

/** Loudness bars and the time, in the row between the cross and the check. */
@Composable
internal fun RecordingMeter(durationMs: Long, level: (() -> Float)?, modifier: Modifier = Modifier) {
    val seconds = durationMs / 1_000L
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier.padding(start = 12.dp, end = 8.dp)) {
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
            if (level != null) LevelBars(level)
        }
        Text(
            text = "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}

/** The last [BAR_COUNT] loudness samples, newest at the end. With reduced motion the row stands still. */
@Composable
private fun LevelBars(level: () -> Float) {
    val still = LocalReducedMotion.current
    val levelLatest by rememberUpdatedState(level)
    val samples = remember { mutableStateListOf<Float>().apply { repeat(BAR_COUNT) { add(0f) } } }
    LaunchedEffect(still) {
        while (!still) {
            samples.removeAt(0)
            samples.add(levelLatest().coerceIn(0f, 1f))
            delay(SAMPLE_MS)
        }
    }
    val color = MaterialTheme.colorScheme.primary
    Canvas(modifier = Modifier.fillMaxWidth().height(28.dp)) {
        val bar = 3.dp.toPx()
        val step = bar + 4.dp.toPx()
        val count = ((size.width + step - bar) / step).toInt().coerceIn(0, BAR_COUNT)
        val start = (size.width - (count * step - (step - bar))) / 2
        val minHeight = 6.dp.toPx()
        repeat(count) { i ->
            val height = minHeight + (size.height - minHeight) * samples[BAR_COUNT - count + i]
            drawRoundRect(
                color = color,
                topLeft = Offset(start + i * step, (size.height - height) / 2),
                size = Size(bar, height),
                cornerRadius = CornerRadius(bar / 2),
            )
        }
    }
}

private val DiscSize = 40.dp
private val TargetSize = 48.dp
private val CancelDrag = 80.dp
private const val TAP_MAX_MS = 400L
private const val SAMPLE_MS = 90L
private const val BAR_COUNT = 16
private const val GLYPH_FADE_MS = 150
private const val DISABLED_GLYPH = 0.38f
