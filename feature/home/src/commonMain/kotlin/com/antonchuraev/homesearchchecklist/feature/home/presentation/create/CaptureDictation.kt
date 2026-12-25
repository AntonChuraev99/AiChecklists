package com.antonchuraev.homesearchchecklist.feature.home.presentation.create

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.chat_insufficient_credits
import aichecklists.core.designsystem.generated.resources.chat_mic_hold_to_record
import aichecklists.core.designsystem.generated.resources.chat_mic_permission_denied
import aichecklists.core.designsystem.generated.resources.chat_recording_failed
import aichecklists.core.designsystem.generated.resources.chat_transcribe_empty
import aichecklists.core.designsystem.generated.resources.chat_transcribe_error
import aichecklists.core.designsystem.generated.resources.capture_words_wait
import aichecklists.core.designsystem.generated.resources.chat_voice_too_short
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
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
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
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
    data class Text(val transcript: String, val listId: Long? = null, val listName: String = "") : DictationResult
    data class Problem(val message: StringResource) : DictationResult
}

/**
 * Words waiting for the dock of the list they were spoken for. Recognition outlives the dock, and the next
 * dock to open may be another list's. One for the app: a project's own screen and its Inbox page share it.
 */
class SpokenWords {
    private val waiting = MutableStateFlow<Map<Long?, String>>(emptyMap())

    fun add(listId: Long?, words: String) =
        waiting.update { it + (listId to joinDictation(it[listId].orEmpty(), words)) }

    fun isWaiting(listId: Long?): Boolean = listId in waiting.value

    /** Each word once, to whoever takes it first. */
    fun takeFor(listId: Long?): Flow<String> = waiting.mapNotNull { take(listId) }

    private fun take(listId: Long?): String? {
        while (true) {
            val now = waiting.value
            val words = now[listId] ?: return null
            if (waiting.compareAndSet(now, now - listId)) return words
        }
    }
}

/** Dictation of a task into the capture dock. The recorder itself lives in [rememberCaptureDictation]. */
class CaptureDictationViewModel(
    private val transcriber: CaptureTranscriber,
    private val analytics: AnalyticsTracker,
    private val logger: AppLogger,
    val spoken: SpokenWords = SpokenWords(),
) : ViewModel() {

    private val _phase = MutableStateFlow(DictationPhase.Idle)
    val phase: StateFlow<DictationPhase> = _phase.asStateFlow()

    private val _results = Channel<DictationResult>(Channel.BUFFERED)
    val results: Flow<DictationResult> = _results.receiveAsFlow()

    /** Whom the recording in progress is for. One at a time: the microphone is busy until the words come. */
    private var dock: Any? = null
    private var listId: Long? = null
    private var listName: String = ""

    fun onPressStarted(dock: Any? = null, listId: Long? = null, listName: String = "") {
        this.dock = dock
        this.listId = listId
        this.listName = listName
        _phase.value = DictationPhase.Recording
    }

    /** The task of [dock] was sent to another list meanwhile: its words go along, a closed dock's do not. */
    fun onDockList(dock: Any, listId: Long?, listName: String) {
        if (dock !== this.dock) return
        this.listId = listId
        this.listName = listName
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
                    if (transcript.isEmpty()) DictationResult.Problem(Res.string.chat_transcribe_empty) else DictationResult.Text(transcript, listId, listName)
                TranscriptionOutcome.EmptyTranscript -> DictationResult.Problem(Res.string.chat_transcribe_empty)
                TranscriptionOutcome.InsufficientCredits -> DictationResult.Problem(Res.string.chat_insufficient_credits)
                else -> DictationResult.Problem(Res.string.chat_transcribe_error)
            }
            if (result is DictationResult.Problem) logger.warning(TAG, "no words from a dictation: $outcome")
            report(surface, if (result is DictationResult.Text) "text" else "no_text")
            if (result is DictationResult.Text) spoken.add(result.listId, result.transcript)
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
 * The microphone of one capture dock. Compose it for as long as the screen is: closing the dock cancels a
 * recording in progress, and never a recognition, whose words wait for the dock of [listId] (see
 * [SpokenWords]) and are told about.
 *
 * @param open the dock is up; null is returned while it is not.
 * @param listId the list the task goes to now.
 * @param onText the whole new text of the field; the task is not sent, the user reads it first.
 */
@Composable
internal fun rememberCaptureDictation(
    surface: String,
    open: Boolean,
    listId: Long?,
    listName: String,
    draft: String,
    onText: (String) -> Unit,
    snackbars: SnackbarHostState,
): CaptureVoice? {
    // A screen whose dock was never up has nothing to hear.
    var wasOpen by rememberSaveable { mutableStateOf(open) }
    if (open && !wasOpen) wasOpen = true
    if (!open && !wasOpen) return null
    val viewModel: CaptureDictationViewModel = koinViewModel(key = "capture_dictation_$surface")

    val openList by rememberUpdatedState(if (open) DockList(listId) else null)
    LaunchedEffect(viewModel) {
        viewModel.results.collect { result ->
            val message = when (result) {
                is DictationResult.Problem -> getString(result.message)
                // The open dock of that list takes them itself, right below.
                is DictationResult.Text -> if (openList == DockList(result.listId) || !viewModel.spoken.isWaiting(result.listId)) {
                    null
                } else {
                    getString(Res.string.capture_words_wait, result.listName)
                }
            }
            if (message != null) launch { snackbars.showSnackbar(message) }
        }
    }
    return if (open) openDockVoice(surface, listId, listName, draft, onText, viewModel) else null
}

/** A list may have no id yet, so "no dock" needs a value of its own. */
private data class DockList(val id: Long?)

@Composable
private fun openDockVoice(
    surface: String,
    listId: Long?,
    listName: String,
    draft: String,
    onText: (String) -> Unit,
    viewModel: CaptureDictationViewModel,
): CaptureVoice {
    val phase by viewModel.phase.collectAsStateWithLifecycle()
    val draftNow by rememberUpdatedState(draft)
    val onTextNow by rememberUpdatedState(onText)
    val dock = remember { Any() }
    LaunchedEffect(viewModel, listId, listName) {
        viewModel.onDockList(dock, listId, listName)
        viewModel.spoken.takeFor(listId).collect { words -> onTextNow(joinDictation(draftNow, words)) }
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
            viewModel.onPressStarted(dock, listId, listName)
            recorder.start()
        },
        onStop = { endVoicePress(gate, recorder, cancel = false, onReleasedBeforeStart = viewModel::onReleasedBeforeStart) },
        onCancel = { endVoicePress(gate, recorder, cancel = true, onReleasedBeforeStart = viewModel::onReleasedBeforeStart) },
        level = recorder.level,
    )
}
