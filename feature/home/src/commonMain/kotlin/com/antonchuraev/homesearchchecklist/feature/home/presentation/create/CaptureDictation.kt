package com.antonchuraev.homesearchchecklist.feature.home.presentation.create

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.chat_insufficient_credits
import aichecklists.core.designsystem.generated.resources.chat_mic_hold_to_record
import aichecklists.core.designsystem.generated.resources.chat_mic_permission_denied
import aichecklists.core.designsystem.generated.resources.chat_recording_failed
import aichecklists.core.designsystem.generated.resources.chat_transcribe_empty
import aichecklists.core.designsystem.generated.resources.chat_transcribe_error
import aichecklists.core.designsystem.generated.resources.chat_voice_too_short
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsParams
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.filepicker.api.recorder.AudioRecorderErrorCodes
import com.antonchuraev.homesearchchecklist.core.filepicker.api.recorder.VoicePressTerminalGate
import com.antonchuraev.homesearchchecklist.core.filepicker.api.recorder.endVoicePress
import com.antonchuraev.homesearchchecklist.core.filepicker.api.recorder.rememberAudioRecorderLauncher
import com.antonchuraev.homesearchchecklist.desingsystem.components.CaptureVoice
import com.antonchuraev.homesearchchecklist.feature.aichat.api.repository.TranscriptionOutcome
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.koin.compose.viewmodel.koinViewModel

/** The chat's speech-to-text, one pipeline and one credit price; bound in the feature's Koin module. */
fun interface CaptureTranscriber {
    suspend fun transcribe(audioPath: String, mimeType: String): TranscriptionOutcome
}

enum class DictationPhase { Idle, Recording, Transcribing }

/** What a finished dictation leaves behind: words for the field, or the reason there are none. */
sealed interface DictationResult {
    data class Text(val transcript: String) : DictationResult
    data class Problem(val message: StringResource) : DictationResult
}

/** Dictation of a task into the capture dock. The recorder itself lives in [rememberCaptureDictation]. */
class CaptureDictationViewModel(
    private val transcriber: CaptureTranscriber,
    private val analytics: AnalyticsTracker,
    private val logger: AppLogger,
) : ViewModel() {

    private val _phase = MutableStateFlow(DictationPhase.Idle)
    val phase: StateFlow<DictationPhase> = _phase.asStateFlow()

    private val _results = Channel<DictationResult>(Channel.BUFFERED)
    val results: Flow<DictationResult> = _results.receiveAsFlow()

    fun onPressStarted() {
        _phase.value = DictationPhase.Recording
    }

    /** The finger left before the recorder ran (the permission question is up): nothing is recording. */
    fun onReleasedBeforeStart() {
        if (_phase.value == DictationPhase.Recording) _phase.value = DictationPhase.Idle
    }

    /** @param path null = the recording was cancelled, there is nothing to say about it. */
    fun onRecorded(path: String?, mimeType: String, surface: String) {
        if (path == null) {
            _phase.value = DictationPhase.Idle
            report(surface, "cancelled")
            return
        }
        _phase.value = DictationPhase.Transcribing
        viewModelScope.launch {
            val outcome = try {
                transcriber.transcribe(path, mimeType)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.error(TAG, "transcription threw: ${e.message}", e)
                null
            }
            _phase.value = DictationPhase.Idle
            val transcript = (outcome as? TranscriptionOutcome.Success)?.transcript?.trim().orEmpty()
            val result = when (outcome) {
                is TranscriptionOutcome.Success ->
                    if (transcript.isEmpty()) DictationResult.Problem(Res.string.chat_transcribe_empty) else DictationResult.Text(transcript)
                TranscriptionOutcome.EmptyTranscript -> DictationResult.Problem(Res.string.chat_transcribe_empty)
                TranscriptionOutcome.InsufficientCredits -> DictationResult.Problem(Res.string.chat_insufficient_credits)
                else -> DictationResult.Problem(Res.string.chat_transcribe_error)
            }
            if (result is DictationResult.Problem) logger.warning(TAG, "no words from a dictation: $outcome")
            report(surface, if (result is DictationResult.Text) "text" else "no_text")
            _results.send(result)
        }
    }

    fun onRecorderError(code: String, surface: String) {
        _phase.value = DictationPhase.Idle
        val message = when (code) {
            AudioRecorderErrorCodes.PERMISSION_DENIED,
            AudioRecorderErrorCodes.PERMISSION_DENIED_PERMANENTLY,
            -> Res.string.chat_mic_permission_denied
            AudioRecorderErrorCodes.PERMISSION_GRANTED_PRESS_AGAIN -> Res.string.chat_mic_hold_to_record
            AudioRecorderErrorCodes.RECORDING_TOO_SHORT -> Res.string.chat_voice_too_short
            else -> Res.string.chat_recording_failed
        }
        // The recorder module has no logger: this is where its failure reaches Crashlytics.
        if (message == Res.string.chat_recording_failed) {
            logger.error(TAG, "recorder failed: $code", IllegalStateException(code))
        } else {
            logger.warning(TAG, "recording ended without audio: $code")
        }
        report(surface, "not_recorded")
        _results.trySend(DictationResult.Problem(message))
    }

    private fun report(surface: String, outcome: String) = analytics.event(
        AnalyticsEvents.Item.CAPTURE_VOICE_RECORDED,
        mapOf(AnalyticsParams.SOURCE to surface, AnalyticsParams.OUTCOME to outcome),
    )

    private companion object {
        const val TAG = "CaptureDictation"
    }
}

/** `source` of `capture_voice_recorded`. */
internal object CaptureDictationSurface {
    const val INBOX = "inbox"
    const val CALENDAR = "calendar"
    const val DETAIL = "detail"
}

/** The words already in the field stay; what was said goes after them. */
internal fun joinDictation(draft: String, transcript: String): String =
    if (draft.isBlank()) transcript else "${draft.trimEnd()} $transcript"

/**
 * The microphone of one capture dock. Compose it while the dock is up: leaving the composition cancels a
 * recording in progress, and never a recognition, whose words still belong to the draft.
 *
 * @param onText the whole new text of the field; the task is not sent, the user reads it first.
 */
@Composable
internal fun rememberCaptureDictation(
    surface: String,
    draft: String,
    onText: (String) -> Unit,
    snackbars: SnackbarHostState,
    viewModel: CaptureDictationViewModel = koinViewModel(key = "capture_dictation_$surface"),
): CaptureVoice {
    val phase by viewModel.phase.collectAsStateWithLifecycle()
    val draftNow by rememberUpdatedState(draft)
    val onTextNow by rememberUpdatedState(onText)
    LaunchedEffect(viewModel) {
        viewModel.results.collect { result ->
            when (result) {
                is DictationResult.Text -> onTextNow(joinDictation(draftNow, result.transcript))
                is DictationResult.Problem -> launch { snackbars.showSnackbar(getString(result.message)) }
            }
        }
    }

    // One terminal callback per press, see [VoicePressTerminalGate].
    val gate = remember { VoicePressTerminalGate() }
    val recorder = rememberAudioRecorderLauncher(
        onResult = { recording ->
            if (gate.tryDeliver()) viewModel.onRecorded(recording?.filePath, recording?.mimeType ?: "audio/m4a", surface)
        },
        onError = { code -> if (gate.tryDeliver()) viewModel.onRecorderError(code, surface) },
    )
    val recorderNow by rememberUpdatedState(recorder)
    DisposableEffect(viewModel) {
        onDispose {
            if (viewModel.phase.value == DictationPhase.Recording) {
                viewModel.onReleasedBeforeStart()
                recorderNow.cancel()
            }
        }
    }
    return CaptureVoice(
        isRecording = phase == DictationPhase.Recording,
        isTranscribing = phase == DictationPhase.Transcribing,
        onStart = {
            gate.onPressStarted()
            viewModel.onPressStarted()
            recorder.start()
        },
        onStop = { endVoicePress(gate, recorder, cancel = false, onReleasedBeforeStart = viewModel::onReleasedBeforeStart) },
        onCancel = { endVoicePress(gate, recorder, cancel = true, onReleasedBeforeStart = viewModel::onReleasedBeforeStart) },
        level = recorder.level,
    )
}
