package com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome

import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.TaskDraft
import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.reminderChoices
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant

/**
 * One [OnboardingUiState] per state the onboarding UI must render (FEATURE_SPEC 2026-11-17 §3,
 * DESIGN_SPEC §4). State only — the previews and the screenshot matrix over them belong to the layout.
 *
 * In commonMain because the module has no debug source set and a preview in main cannot see one.
 * The typed texts are fixture data, not UI copy (the UI never renders them on its own).
 */
internal object OnboardingPreviewFixtures {
    private const val TYPED = "Pack for a beach trip"
    private const val TYPED_LONG =
        "Plan the move to the new flat: book the van for Saturday morning, pack the kitchen and the books, " +
            "cancel the old internet contract, change the address at the bank and tell the landlord the date"

    /** The moment every first-screen fixture is drawn at: a Friday, 14:20 where the test runs. */
    val now = LocalDateTime(2026, 12, 25, 14, 20).toInstant(TimeZone.currentSystemDefault())

    // ── First task ──
    val firstTaskEmpty = OnboardingUiState(isCallAvailable = true, aiBreakdowns = AiBreakdowns.Left(5))
    val firstTaskTyped = firstTask("Book a dentist appointment")
    val firstTaskExample = firstTaskExample("Call Mom")
    val firstTaskSheet = firstTaskEmpty.copy(isStartSheetOpen = true)
    val firstTaskSigningIn = firstTaskEmpty.copy(isSigningIn = true)
    val firstTaskSignedIn = firstTaskEmpty.copy(isSignedIn = true)
    val firstTaskSaving = firstTaskExample.copy(phase = OnboardingPhase.Creating(OnboardingSeed.FirstTask))
    val firstTaskRecording = firstTaskEmpty.copy(phase = OnboardingPhase.Recording(OnboardingStep.FirstTask))
    val firstTaskSkipPending = firstTaskEmpty.copy(
        phase = OnboardingPhase.Transcribing(OnboardingStep.FirstTask),
        isSkipPending = true,
    )

    /** The person's own text; no time on it yet. */
    fun firstTask(text: String): OnboardingUiState = firstTaskEmpty.copy(inputText = text, draft = TaskDraft(text = text))

    /** The first example as it stands in the field after its tap. */
    fun firstTaskExample(text: String): OnboardingUiState = firstTaskEmpty.copy(
        inputText = text,
        draft = OnboardingExample.CallMum.toDraft(text, now, TimeZone.currentSystemDefault()),
        example = OnboardingExample.CallMum,
    )

    // ── Write ──
    val writeDefault = OnboardingUiState(step = OnboardingStep.Write, isCallAvailable = true)
    val writeTyped = writeDefault.copy(inputText = TYPED)
    val writeTypedLong = writeDefault.copy(inputText = TYPED_LONG)
    val writeEmptyHint = writeDefault.copy(showEmptyInputHint = true)
    val writeAiError = writeDefault.copy(inputText = TYPED, aiError = OnboardingAiError.Unavailable)
    val writeChipCreating = writeDefault.copy(phase = OnboardingPhase.Creating(OnboardingSeed.Chip))
    val writeRecording = writeDefault.copy(phase = OnboardingPhase.Recording(OnboardingStep.Write))
    val writeTranscribing = writeTyped.copy(phase = OnboardingPhase.Transcribing(OnboardingStep.Write))
    val writeVoiceTooShort = writeDefault.copy(showVoiceTooShortHint = true)

    // ── Attach ──
    val attachDefault = OnboardingUiState(step = OnboardingStep.Attach, isCallAvailable = true)

    // ── Talk ──
    val talkDefault = OnboardingUiState(step = OnboardingStep.Talk, isCallAvailable = true)
    val talkCallOff = talkDefault.copy(isCallAvailable = false)
    val talkTyped = talkDefault.copy(inputText = TYPED)
    val talkRecording = talkDefault.copy(phase = OnboardingPhase.Recording(OnboardingStep.Talk))
    val talkTranscribing = talkDefault.copy(phase = OnboardingPhase.Transcribing(OnboardingStep.Talk))
    val talkLeaving = talkTyped.copy(phase = OnboardingPhase.Leaving(OnboardingSeed.Chat))

    // ── Example ──
    val exampleReading = OnboardingUiState(step = OnboardingStep.Example, isCallAvailable = true)
    val exampleRead = exampleReading.copy(isExampleRead = true)

    // ── Overlays ──
    val aiGenerating = writeTyped.copy(phase = OnboardingPhase.AiGenerating(prompt = TYPED))
    val aiGeneratingSlowLongPrompt =
        writeTypedLong.copy(phase = OnboardingPhase.AiGenerating(prompt = TYPED_LONG, isSlow = true))

    // ── The questions after the first task ──
    private val evening = LocalDateTime(2026, 12, 25, 19, 0).toInstant(TimeZone.currentSystemDefault())

    /** @param list an AI list instead of the one task. */
    fun path(step: OnboardingStep, task: String, hasTime: Boolean = false, hasPlan: Boolean = false, list: PathList? = null) = OnboardingUiState(
        step = step,
        path = OnboardingPath(
            task = PathTask(task, evening.toEpochMilliseconds().takeIf { hasTime }, list = list),
            choices = reminderChoices(now, TimeZone.currentSystemDefault()).toList(),
            morning = if (hasPlan) MorningDecision.Yes else MorningDecision.No,
        ),
    )

    /** Every fixture with its name — for a parameterised preview / screenshot test. */
    val all: List<Pair<String, OnboardingUiState>> = listOf(
        "firstTaskEmpty" to firstTaskEmpty,
        "firstTaskTyped" to firstTaskTyped,
        "firstTaskExample" to firstTaskExample,
        "firstTaskSheet" to firstTaskSheet,
        "firstTaskSigningIn" to firstTaskSigningIn,
        "firstTaskSignedIn" to firstTaskSignedIn,
        "firstTaskSaving" to firstTaskSaving,
        "firstTaskRecording" to firstTaskRecording,
        "firstTaskSkipPending" to firstTaskSkipPending,
        "writeDefault" to writeDefault,
        "writeTyped" to writeTyped,
        "writeTypedLong" to writeTypedLong,
        "writeEmptyHint" to writeEmptyHint,
        "writeAiError" to writeAiError,
        "writeChipCreating" to writeChipCreating,
        "writeRecording" to writeRecording,
        "writeTranscribing" to writeTranscribing,
        "writeVoiceTooShort" to writeVoiceTooShort,
        "attachDefault" to attachDefault,
        "talkDefault" to talkDefault,
        "talkCallOff" to talkCallOff,
        "talkTyped" to talkTyped,
        "talkRecording" to talkRecording,
        "talkTranscribing" to talkTranscribing,
        "talkLeaving" to talkLeaving,
        "exampleReading" to exampleReading,
        "exampleRead" to exampleRead,
        "aiGenerating" to aiGenerating,
        "aiGeneratingSlowLongPrompt" to aiGeneratingSlowLongPrompt,
    )
}
