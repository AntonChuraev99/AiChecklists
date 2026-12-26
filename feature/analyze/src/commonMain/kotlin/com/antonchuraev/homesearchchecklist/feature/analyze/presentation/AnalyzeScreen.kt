package com.antonchuraev.homesearchchecklist.feature.analyze.presentation

import aichecklists.core.designsystem.generated.resources.*
import aichecklists.core.designsystem.generated.resources.Res
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.antonchuraev.homesearchchecklist.core.common.api.AiEntrySource
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsScreens
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyzeEntryArgs
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyzeInputKind
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.filepicker.api.recorder.AudioRecorderErrorCodes
import com.antonchuraev.homesearchchecklist.core.filepicker.api.recorder.rememberAudioPlayerLauncher
import com.antonchuraev.homesearchchecklist.core.filepicker.api.recorder.rememberAudioRecorderLauncher
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButton
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButtonSecondary
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButtonText
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppCard
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppTextField
import com.antonchuraev.homesearchchecklist.desingsystem.components.PlatformBackHandler
import com.antonchuraev.homesearchchecklist.desingsystem.containers.AppScaffold
import com.antonchuraev.homesearchchecklist.desingsystem.containers.plateContentWidth
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppMotion
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.model.InputDataType
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@OptIn(ExperimentalMaterial3Api::class, ExperimentalUuidApi::class)
@Composable
fun AnalyzeScreen(
    checklistId: Long? = null,
    fillDefault: Boolean = false,
    initialText: String? = null,
    autoAnalyze: Boolean = false,
    /** Material chosen at the door, so this screen opens ON it instead of on its source picker. */
    initialInputKind: AnalyzeInputKind? = null,
    /** Which affordance opened this screen — stamped onto the `ai_analyze_*` events. */
    entrySource: AiEntrySource? = null,
    /** Starts the app's sign-in: the way to credits for a web guest ([CreditsWayOut.SignIn]). */
    onRequestSignIn: () -> Unit = {},
    viewModel: AnalyzeViewModel = koinViewModel(
        // Both new arguments are part of the KEY. Without them, opening Photo and then Voice from
        // the dock would resolve the SAME cached ViewModel and the second tap would land on the
        // photo picker — the very "tapped Voice, got the wrong screen" dead end this work removes.
        key = "analyze_${checklistId}_${fillDefault}_${initialText?.hashCode()}_${autoAnalyze}_${initialInputKind}_$entrySource"
    ) {
        parametersOf(
            checklistId,
            fillDefault,
            initialText,
            autoAnalyze,
            AnalyzeEntryArgs(inputKind = initialInputKind, source = entrySource),
        )
    }
) {
    val analyticsTracker: AnalyticsTracker = koinInject()
    LaunchedEffect(Unit) { analyticsTracker.screenView(AnalyticsScreens.ANALYZE) }

    val screenState by viewModel.screenState.collectAsStateWithLifecycle()

    // Visit lifecycle for the background analysis: the token survives rotation (same visit) and is
    // new after this entry was popped and pushed again (new visit → fresh form, see AnalyzeViewModel).
    // Leaving composition detaches the screen, so a finished job is delivered by the app snackbar
    // instead of yanking the user back here.
    val visitToken = rememberSaveable { Uuid.random().toString() }
    DisposableEffect(viewModel, visitToken) {
        viewModel.sendIntent(AnalyzeJobIntent.OnScreenEntered(visitToken))
        onDispose { viewModel.sendIntent(AnalyzeJobIntent.OnScreenLeft) }
    }

    // Opened ON a material → open that material's picker, don't ask for the material a second time.
    // The door already said what the source is; the row underneath is then a tap for a decision the
    // user has already made.
    //
    // Resolved from THIS SCREEN'S ARGUMENTS by [resolveEntryMaterial] — the same function that seeds
    // the ViewModel — so the prefill precedence still rules (shared text opens as RAW_TEXT even when
    // the door said PHOTO) without the screen having to read the live selection.
    //
    // ⚠️ No `remember` and no state read on purpose. This used to be
    // `remember(viewModel) { screenState.selectedInputType }`, and a plain `remember` dies where the
    // ViewModel survives — a back-stack return or a configuration change. Entering by the Link door
    // (nothing auto-opens, so no saveable latch is ever registered), switching to Photo on screen and
    // coming back re-evaluated it as PHOTO and opened the system file picker with no tap. Arguments
    // are constant for the screen's lifetime, so there is nothing to freeze and nothing to go stale.
    AnalyzeEntryMaterialPicker(
        initialText = initialText,
        initialInputKind = initialInputKind,
        onFileSelected = { path, name ->
            viewModel.sendIntent(AnalyzeScreenIntent.OnFileSelected(path, name))
        },
    )

    // Owner decision 3: ask for notifications once, when the first analysis starts. The system dialog
    // goes up after the first Waiting frame (the screen is drawn under it, no artificial delay); the
    // dock shows the rationale until the answer arrives. The analysis runs whatever the answer.
    val requestNotificationPermission = rememberAnalyzeNotificationPermissionRequest { granted ->
        viewModel.sendIntent(AnalyzeJobIntent.OnNotificationPermissionResult(granted))
    }
    val currentRequest by rememberUpdatedState(requestNotificationPermission)
    LaunchedEffect(screenState.askNotificationPermission) {
        if (screenState.askNotificationPermission) {
            withFrameNanos { }
            currentRequest()
        }
    }

    AnalyzeScreenContent(
        screenState = screenState,
        onIntent = viewModel::sendIntent,
        onRequestSignIn = onRequestSignIn,
    )
}

/** On-screen time after which the Waiting subtitle switches once to "Large files can take up to a minute". */
internal const val SLOW_WAITING_HINT_AFTER_MS = 15_000L

/** What the page shows; the body crossfades only between these. */
private data class AnalyzePage(val kind: Kind, val shown: InputDataType? = null) {
    enum class Kind { Form, Job, Failed }
}

private fun AnalyzeScreenState.page(): AnalyzePage = when (jobPhase) {
    AnalyzeJobPhase.Editing -> AnalyzePage(AnalyzePage.Kind.Form, shownInput)
    is AnalyzeJobPhase.Waiting, AnalyzeJobPhase.Delivering -> AnalyzePage(AnalyzePage.Kind.Job)
    is AnalyzeJobPhase.Failed -> AnalyzePage(AnalyzePage.Kind.Failed)
}

/** What is pinned under the page; Waiting(network → online) keeps its dock. */
private enum class AnalyzeDockKind { None, MakeList, CreditsWayOut, Waiting, Failed }

private fun AnalyzeScreenState.dockKind(): AnalyzeDockKind = when (jobPhase) {
    AnalyzeJobPhase.Editing -> when {
        // The recorder's own check mark is the one thing to press.
        shownInput == InputDataType.VOICE && isRecording -> AnalyzeDockKind.None
        creditsWayOut != null -> AnalyzeDockKind.CreditsWayOut
        shownInput != null -> AnalyzeDockKind.MakeList
        else -> AnalyzeDockKind.None
    }
    is AnalyzeJobPhase.Waiting -> AnalyzeDockKind.Waiting
    // Less than a second until the navigation lands: nothing to press.
    AnalyzeJobPhase.Delivering -> AnalyzeDockKind.None
    is AnalyzeJobPhase.Failed -> AnalyzeDockKind.Failed
}

/** The last state that belonged to this page: a page fading out must not redraw itself as the next one. */
@Composable
private fun rememberOwnState(state: AnalyzeScreenState, own: Boolean): AnalyzeScreenState {
    val last = remember { arrayOf(state) }
    if (own) last[0] = state
    return last[0]
}

/**
 * Stateless Analyze screen: top bar, pinned actions, body and message dialog, rendered from [screenState]
 * with every action reported through [onIntent].
 *
 * [AnalyzeScreen] is the production caller and passes its ViewModel's `sendIntent`; this entry exists
 * so the screen can be drawn from fixed state (store-listing screenshots) without Koin.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalTime::class)
@Composable
fun AnalyzeScreenContent(
    screenState: AnalyzeScreenState,
    onIntent: (AnalyzeScreenIntent) -> Unit,
    /** Previews pass 0 to draw the "slow" Waiting subtitle without waiting 15 s. */
    slowWaitingHintAfterMs: Long = SLOW_WAITING_HINT_AFTER_MS,
    onRequestSignIn: () -> Unit = {},
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val phase = screenState.jobPhase
    val pickers = rememberSourcePickers(onIntent)

    // The Waiting subtitle switches ONCE to "Large files can take up to a minute" after 15 s on screen.
    // The phase-entry time is saveable, so a rotation does not restart the count.
    val jobRunning = screenState.isAnalyzing
    val jobEnteredAtMs = rememberSaveable(jobRunning) { Clock.System.now().toEpochMilliseconds() }
    var slowHint by remember(jobRunning) {
        mutableStateOf(Clock.System.now().toEpochMilliseconds() - jobEnteredAtMs >= slowWaitingHintAfterMs)
    }
    LaunchedEffect(jobRunning, slowHint) {
        if (jobRunning && !slowHint) {
            val elapsed = Clock.System.now().toEpochMilliseconds() - jobEnteredAtMs
            delay((slowWaitingHintAfterMs - elapsed).coerceAtLeast(0L))
            slowHint = true
        }
    }

    // The system back makes the same step as the arrow, where that step stays on this screen.
    PlatformBackHandler(
        enabled = phase is AnalyzeJobPhase.Failed ||
            (phase == AnalyzeJobPhase.Editing && screenState.shownInput != null),
        onBack = { onIntent(AnalyzeScreenIntent.OnBackClick) },
    )

    AppScaffold(
        title = stringResource(if (screenState.isFillMode) Res.string.analyze_fill_title else Res.string.analyze_title),
        subtitle = screenState.targetChecklist?.name?.takeIf { screenState.isFillMode && it.isNotBlank() },
        startAlignedTitle = true,
        titleOnPlate = true,
        onBackButtonClick = { onIntent(AnalyzeScreenIntent.OnBackClick) },
        scrollBehavior = scrollBehavior,
        bottomBar = {
            AnimatedContent(
                targetState = screenState.dockKind(),
                transitionSpec = {
                    fadeIn(AppMotion.effectsDefault) togetherWith fadeOut(AppMotion.effectsDefault)
                },
                label = "analyze-dock",
            ) { dock ->
                val state = rememberOwnState(screenState, own = screenState.dockKind() == dock)
                when (dock) {
                    AnalyzeDockKind.None -> Unit
                    AnalyzeDockKind.MakeList, AnalyzeDockKind.CreditsWayOut -> EditingDock(state, onIntent, onRequestSignIn)
                    AnalyzeDockKind.Waiting -> AnalyzeDock { WaitingDockContent(state, onIntent) }
                    AnalyzeDockKind.Failed -> AnalyzeDock { FailedDockContent(state, onIntent) }
                }
            }
        }
    ) {
        Crossfade(
            targetState = screenState.page(),
            animationSpec = AppMotion.effectsDefault,
            label = "analyze-body",
        ) { page ->
            val state = rememberOwnState(screenState, own = screenState.page() == page)
            if (page.kind == AnalyzePage.Kind.Form) {
                AnalyzeContent(
                    screenState = state,
                    onIntent = onIntent,
                    onPickPhoto = pickers.photo,
                    onPickDocument = pickers.document,
                )
            } else {
                JobStatusBody(state = state, slowHint = slowHint, onIntent = onIntent)
            }
        }

        // Error dialog. A Failed phase is drawn by the body + dock above; its `error` mirror is for the
        // dialog-only callers and must not stack a second rendering of the same failure.
        screenState.error?.takeIf { phase !is AnalyzeJobPhase.Failed }?.let { error ->
            AnalyzeMessageDialog(
                message = error,
                onDismiss = { onIntent(AnalyzeScreenIntent.OnDismissError) },
                // A hint (4th parallel start) is not a failure: no "Error" title.
                title = if (screenState.errorIsHint) null else stringResource(Res.string.error),
            )
        }
    }
}

/** The price over the one button; a price that does not fit in two lines stands on the page instead. */
@Composable
private fun EditingDock(
    state: AnalyzeScreenState,
    onIntent: (AnalyzeScreenIntent) -> Unit,
    onRequestSignIn: () -> Unit,
) {
    val lines = creditsLines(state)
    val pinned = staysPinned(lines.all)
    // Premium out of credits has no button at all: without its lines there is nothing to pin.
    if (!pinned && state.creditsWayOut == CreditsWayOut.DailyRefill) return
    AnalyzeDock {
        if (pinned) CreditsText(lines)
        EditingButton(state, onIntent, onRequestSignIn)
    }
}

/** The form: the list of sources, or the one input given, with its way back to the list. */
@Composable
internal fun AnalyzeContent(
    screenState: AnalyzeScreenState,
    onIntent: (AnalyzeScreenIntent) -> Unit,
    onPickPhoto: () -> Unit = {},
    onPickDocument: () -> Unit = {},
) {
    val shown = screenState.shownInput
    val credits = creditsLines(screenState)
    val creditsPinned = (shown != null || screenState.creditsWayOut != null) && staysPinned(credits.all)

    val creditsOnPage: @Composable () -> Unit = {
        CreditsText(
            lines = credits,
            modifier = Modifier.padding(horizontal = AppDimens.SpacingLg),
            textAlign = TextAlign.Start,
        )
    }
    // A shortage is told before the list, a price after it.
    val creditsFirst = shown == null && screenState.creditsWayOut != null

    BoxWithConstraints(Modifier.fillMaxSize()) {
        // The photo gives up its height first, so the page under it needs no scrolling.
        val photoHeight = (maxHeight - AppDimens.SpacingLg * 2 - AppDimens.SpacingSm - AppDimens.MinTouchTarget)
            .coerceIn(PhotoMinHeight, PhotoMaxHeight)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .plateContentWidth()
                .padding(horizontal = AppDimens.ScreenPaddingHorizontal)
                .padding(top = AppDimens.SpacingSm, bottom = AppDimens.SpacingLg),
        ) {
            if (shown == null) {
                JobsInProgressRow(
                    count = screenState.otherJobsInProgress,
                    onClick = { onIntent(AnalyzeJobIntent.OnRunningJobClick) },
                )
                if (creditsFirst && !creditsPinned) {
                    creditsOnPage()
                    Spacer(Modifier.height(AppDimens.SpacingMd))
                }
                AnalyzeSourceList(
                    onPickPhoto = onPickPhoto,
                    onPickDocument = onPickDocument,
                    onTypeSelected = { onIntent(AnalyzeScreenIntent.OnInputTypeSelected(it)) },
                )
            } else {
                GivenInput(shown, screenState, onIntent, photoHeight)
                // The recorder has its own Cancel; leaving under it would throw the speech away.
                if (!screenState.isRecording) {
                    AppButtonText(
                        text = stringResource(Res.string.analyze_change_input),
                        onClick = { onIntent(AnalyzeScreenIntent.OnChooseOtherClick) },
                        modifier = Modifier
                            .padding(top = AppDimens.SpacingSm)
                            // The label stands near the edge of the card above, not a button's inset away from it.
                            .offset(x = -AppDimens.SpacingMd)
                            .testTag("analyze_choose_other"),
                    )
                }
            }
            if (!creditsFirst && !creditsPinned && credits.all.isNotEmpty()) {
                Spacer(Modifier.height(AppDimens.SpacingMd))
                creditsOnPage()
            }
        }
    }
}

private val PhotoMaxHeight = 200.dp
private val PhotoMinHeight = 96.dp

@Composable
private fun GivenInput(
    type: InputDataType,
    state: AnalyzeScreenState,
    onIntent: (AnalyzeScreenIntent) -> Unit,
    photoHeight: Dp,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    when (type) {
        InputDataType.PHOTO, InputDataType.PDF, InputDataType.TEXT_FILE ->
            if (type == InputDataType.PHOTO && !state.photoPreviewFailed) {
                GivenPhoto(state.photoPreview, photoHeight)
            } else {
                GivenFile(type, state.selectedFileName ?: state.selectedFilePath.orEmpty().substringAfterLast('/'))
            }

        InputDataType.WEB_LINK -> GivenField(
            value = state.inputUrl,
            onValueChange = { onIntent(AnalyzeScreenIntent.OnUrlInputChanged(it)) },
            label = stringResource(Res.string.analyze_url_label),
            placeholder = stringResource(Res.string.analyze_url_placeholder),
            error = state.inputError,
            singleLine = true,
            testTag = "analyze_url_field",
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Uri,
                autoCorrectEnabled = false,
                imeAction = ImeAction.Go,
            ),
            // Short of credits: the keyboard goes and the way out under it comes into view.
            onGo = {
                if (state.creditsWayOut == null) onIntent(AnalyzeScreenIntent.OnAnalyzeClick) else keyboard?.hide()
            },
        )

        InputDataType.RAW_TEXT -> GivenField(
            value = state.inputText,
            onValueChange = { onIntent(AnalyzeScreenIntent.OnTextInputChanged(it)) },
            label = stringResource(Res.string.analyze_text_label),
            placeholder = stringResource(Res.string.analyze_text_placeholder),
            error = state.inputError,
            singleLine = false,
            testTag = "analyze_text_field",
        )

        InputDataType.VOICE -> VoiceInputSection(
            isRecording = state.isRecording,
            recordedAudioPath = state.recordedAudioPath,
            recordedAudioDuration = state.recordedAudioDuration,
            onStartRecording = { onIntent(AnalyzeScreenIntent.OnStartRecording) },
            onStopRecording = { onIntent(AnalyzeScreenIntent.OnStopRecording) },
            onRecordingComplete = { path, ms -> onIntent(AnalyzeScreenIntent.OnRecordingComplete(path, ms)) },
            onRecordingError = { onIntent(AnalyzeScreenIntent.OnRecordingError(it)) },
            onDeleteRecording = { onIntent(AnalyzeScreenIntent.OnDeleteRecording) },
        )
    }
}

/** A field that is the page: it opens with the caret in it, unless there is already something to read. */
@Composable
private fun GivenField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String,
    error: String?,
    singleLine: Boolean,
    testTag: String,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    onGo: () -> Unit = {},
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (value.isBlank()) focus.requestFocus() }
    Text(
        text = label,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        // The field says it itself.
        modifier = Modifier.padding(start = AppDimens.SpacingXs).clearAndSetSemantics {},
    )
    Spacer(Modifier.height(AppDimens.SpacingSm))
    AppTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = placeholder,
        singleLine = singleLine,
        maxLines = if (singleLine) 1 else 10,
        showClearButton = true,
        // The next edit clears the error; the button stays enabled.
        isError = error != null,
        errorMessage = error,
        keyboardOptions = keyboardOptions,
        keyboardActions = KeyboardActions(onGo = { onGo() }),
        modifier = Modifier
            .focusRequester(focus)
            .semantics { contentDescription = label }
            .testTag(testTag),
    )
}

@OptIn(ExperimentalTime::class)
@Composable
private fun VoiceInputSection(
    isRecording: Boolean,
    recordedAudioPath: String?,
    recordedAudioDuration: Long,
    onStartRecording: () -> Unit,
    onStopRecording: () -> Unit,
    onRecordingComplete: (filePath: String, durationMs: Long) -> Unit,
    onRecordingError: (String) -> Unit,
    onDeleteRecording: () -> Unit
) {
    var permissionDeniedPermanently by remember { mutableStateOf(false) }
    var grantedHint by remember { mutableStateOf<String?>(null) }
    grantedHint?.let { hint ->
        AnalyzeMessageDialog(message = hint, onDismiss = { grantedHint = null })
    }

    // Pre-fetch the permission denied string for use in callback
    val permissionDeniedMessage = stringResource(Res.string.analyze_voice_permission_denied)
    val permissionGrantedMessage = stringResource(Res.string.analyze_voice_permission_granted)
    val tooShortMessage = stringResource(Res.string.analyze_voice_too_short)
    val recordingFailedMessage = stringResource(Res.string.analyze_voice_recording_failed)
    val playbackFailedMessage = stringResource(Res.string.analyze_voice_playback_failed)
    val logger: AppLogger = koinInject()

    val audioRecorderLauncher = rememberAudioRecorderLauncher(
        onResult = { result ->
            if (result != null) {
                onRecordingComplete(result.filePath, result.durationMs)
            }
        },
        onError = { error ->
            when (error) {
                AudioRecorderErrorCodes.PERMISSION_DENIED -> {
                    // User denied but can try again - don't show permanent error
                    onRecordingError(permissionDeniedMessage)
                }
                AudioRecorderErrorCodes.PERMISSION_DENIED_PERMANENTLY -> {
                    // The tap set isRecording = true; nothing will record, so reset it.
                    onStopRecording()
                    permissionDeniedPermanently = true
                }
                // Tap-to-record normally auto-starts once the permission is granted; this code
                // only arrives when the request state was lost under the dialog (activity recreated).
                // It is guidance, not a failure: no "Error" dialog. Reset the recording flag via the
                // ordinary stop intent and show the neutral hint dialog below.
                AudioRecorderErrorCodes.PERMISSION_GRANTED_PRESS_AGAIN -> {
                    onStopRecording()
                    grantedHint = permissionGrantedMessage
                }
                AudioRecorderErrorCodes.RECORDING_TOO_SHORT -> onRecordingError(tooShortMessage)
                else -> {
                    // Any other string is a raw recorder failure message — log it, show a localized text.
                    logger.error("Analyze", "Voice recorder failed: $error", IllegalStateException(error))
                    onRecordingError(recordingFailedMessage)
                }
            }
        }
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingMd)
    ) {
        if (permissionDeniedPermanently) {
            VoicePermissionBlockedCard(
                canOpenAppSettings = audioRecorderLauncher.canOpenAppSettings,
                onOpenAppSettings = { audioRecorderLauncher.openAppSettings() },
                // Back to the record button: the next tap asks / re-checks the permission.
                onTryAgain = { permissionDeniedPermanently = false },
            )
        } else if (recordedAudioPath != null) {
            // Show recorded audio info with playback controls
            var isPlayingAudio by remember { mutableStateOf(false) }

            val audioPlayerLauncher = rememberAudioPlayerLauncher(
                onPlaybackComplete = {
                    isPlayingAudio = false
                },
                onError = { error ->
                    isPlayingAudio = false
                    // The player reports a raw platform message (MediaPlayer exception text, the
                    // web "not supported" stub). Raw goes to the log only; the user sees localized text.
                    logger.error("Analyze", "Voice playback failed: $error", IllegalStateException(error))
                    onRecordingError(playbackFailedMessage)
                }
            )

            AppCard(
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(AppDimens.SpacingMd),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSm),
                        modifier = Modifier.weight(1f)
                    ) {
                        // Play/Pause button
                        androidx.compose.material3.IconButton(
                            onClick = {
                                if (isPlayingAudio) {
                                    audioPlayerLauncher.stop()
                                    isPlayingAudio = false
                                } else {
                                    audioPlayerLauncher.play(recordedAudioPath)
                                    isPlayingAudio = true
                                }
                            }
                        ) {
                            Icon(
                                imageVector = if (isPlayingAudio) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                                contentDescription = if (isPlayingAudio) {
                                    stringResource(Res.string.analyze_voice_stop)
                                } else {
                                    stringResource(Res.string.analyze_voice_play)
                                },
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Column {
                            Text(
                                text = stringResource(Res.string.analyze_voice_recorded),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = formatDuration(recordedAudioDuration),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    // Delete button
                    androidx.compose.material3.IconButton(
                        onClick = {
                            audioPlayerLauncher.stop()
                            onDeleteRecording()
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = stringResource(Res.string.analyze_voice_delete),
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        } else {
            // The time counts what the recorder really captures: it stands still under the permission dialog.
            var elapsedMs by remember { mutableStateOf(0L) }
            LaunchedEffect(isRecording) {
                elapsedMs = 0L
                var startedAt: Long? = null
                while (isRecording) {
                    if (audioRecorderLauncher.isRecording()) {
                        val now = Clock.System.now().toEpochMilliseconds()
                        elapsedMs = now - (startedAt ?: now.also { startedAt = it })
                    }
                    delay(200)
                }
            }
            VoiceRecordingCard(
                isRecording = isRecording,
                elapsedMs = elapsedMs,
                level = audioRecorderLauncher.level,
                onStart = {
                    onStartRecording()
                    audioRecorderLauncher.start()
                },
                onDone = {
                    audioRecorderLauncher.stop()
                    onStopRecording()
                },
                onCancel = {
                    audioRecorderLauncher.cancel()
                    onStopRecording()
                },
            )
        }
    }
}

/**
 * The screen's one message dialog. [title] null = a hint (e.g. "Microphone is on. Tap record to
 * start."), not a failure; the error dialog passes the "Error" title.
 */
@Composable
internal fun AnalyzeMessageDialog(message: String, onDismiss: () -> Unit, title: String? = null) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = title?.let { { Text(it) } },
        text = { Text(message) },
        confirmButton = {
            AppButtonText(
                text = stringResource(Res.string.ok),
                onClick = onDismiss,
            )
        },
        containerColor = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.large,
    )
}

/**
 * Microphone permission refused for good (Android "Don't ask again", browser "Block").
 *
 * "Open Settings" only where the recorder can open an app-settings screen (Android, iOS); the web
 * has none — site permissions live behind the lock icon in the address bar, which the text names
 * instead. "Try again" on every platform: the user may have re-allowed the microphone meanwhile,
 * and without it the card was a dead end until the screen was left.
 */
@Composable
internal fun VoicePermissionBlockedCard(
    canOpenAppSettings: Boolean,
    onOpenAppSettings: () -> Unit,
    onTryAgain: () -> Unit,
) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppDimens.SpacingLg),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingMd),
        ) {
            Icon(
                imageVector = Icons.Outlined.Mic,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(48.dp),
            )
            Text(
                text = stringResource(
                    if (canOpenAppSettings) {
                        Res.string.analyze_voice_permission_denied_settings
                    } else {
                        Res.string.analyze_voice_permission_denied_site_settings
                    }
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            if (canOpenAppSettings) {
                AppButton(
                    text = stringResource(Res.string.analyze_voice_open_settings),
                    onClick = onOpenAppSettings,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            AppButtonSecondary(
                text = stringResource(Res.string.analyze_voice_try_again),
                onClick = onTryAgain,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
