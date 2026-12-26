package com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome

import com.antonchuraev.homesearchchecklist.core.filepicker.api.recorder.AudioRecorderErrorCodes
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.model.AiFailureReason
import com.antonchuraev.homesearchchecklist.feature.aichat.api.repository.TranscriptionOutcome
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.reminder.EVENING_HOUR
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.PendingRepeatConfig
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.ItemCreateReminderPreset
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.TaskDraft
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.withCustomReminder
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.withPreset
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.withRepeat
import kotlin.time.Instant
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

/** Longest name "Save as a plain list" gives a checklist (FEATURE_SPEC §4.9), ellipsis included. */
internal const val PLAIN_LIST_NAME_MAX = 60

private const val ELLIPSIS = "…"
private val WHITESPACE_RUN = Regex("\\s+")

/**
 * The name of the plain list saved from the typed text when AI failed: the text with whitespace runs
 * (the field takes 4 lines) collapsed to one space, untouched if it fits [max], otherwise cut on the
 * last word boundary before the limit with an ellipsis — the result never exceeds [max] characters.
 * A single word longer than the limit is cut mid-word (there is no boundary to use).
 */
internal fun plainListName(text: String, max: Int = PLAIN_LIST_NAME_MAX): String {
    val flat = text.trim().replace(WHITESPACE_RUN, " ")
    if (flat.length <= max) return flat
    val room = max - ELLIPSIS.length
    val head = flat.substring(0, room)
    // The character right after the cut is a space: the cut already sits on a word boundary.
    val cut = if (flat[room] == ' ') head else head.substringBeforeLast(' ', missingDelimiterValue = head)
    return cut.trimEnd() + ELLIPSIS
}

/** What "Save as a plain list" writes: several lines are the items, one line is the name of an empty list. */
internal data class PlainList(val name: String?, val items: List<String>)

/** [PlainList.name] is null when the lines are the items: such a list gets the default name. */
internal fun plainListOf(text: String): PlainList {
    val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
    return if (lines.size > 1) PlainList(name = null, items = lines) else PlainList(plainListName(text), emptyList())
}

/**
 * The draft an example leaves in the field: its text with the time set as a chip, not read from the words
 * (the date parser has no Hindi). The call is for this evening, from [LAST_CALL_TODAY] on for the next one.
 */
internal fun OnboardingExample.toDraft(text: String, now: Instant, timeZone: TimeZone): TaskDraft {
    val draft = TaskDraft(text = text)
    return when (this) {
        OnboardingExample.CallMum -> {
            val local = now.toLocalDateTime(timeZone)
            val day = if (local.time < LAST_CALL_TODAY) local.date else local.date.plus(1, DateTimeUnit.DAY)
            draft.withCustomReminder(LocalDateTime(day, CALL_TIME).toInstant(timeZone).toEpochMilliseconds())
        }
        OnboardingExample.PayBill -> draft.withPreset(ItemCreateReminderPreset.TOMORROW_MORNING, now, timeZone)
        OnboardingExample.WaterPlants -> draft.withRepeat(
            PendingRepeatConfig(
                type = RepeatType.WEEKLY,
                weekDays = setOf(DayOfWeek.SATURDAY.isoDayNumber),
                timeHour = PLANTS_HOUR,
            ),
        )
    }
}

private val CALL_TIME = LocalTime(EVENING_HOUR, 0)
private val LAST_CALL_TODAY = LocalTime(EVENING_HOUR - 1, 30)
private const val PLANTS_HOUR = 10

/**
 * Which AI-failure box Try it shows (FEATURE_SPEC §5.3): "nothing found" when the AI was reached,
 * otherwise "can't reach the AI right now".
 */
internal fun resolveAiError(reason: AiFailureReason): OnboardingAiError =
    if (reason == AiFailureReason.NOTHING_FOUND) {
        // The AI WAS reached and found nothing in the text: "try describing it differently", never
        // "can't reach the AI" (that sends the user away from a working feature).
        OnboardingAiError.NothingFound
    } else {
        OnboardingAiError.Unavailable
    }

/**
 * Maps a recorder `onError` code to why the press ended without audio. Anything that is not a known
 * [AudioRecorderErrorCodes] constant is a recorder failure message. Both "denied" codes are one case
 * here: onboarding offers no settings shortcut, only "type instead".
 */
internal fun voiceStopReasonFor(errorCode: String): OnboardingVoiceStop = when (errorCode) {
    AudioRecorderErrorCodes.PERMISSION_DENIED,
    AudioRecorderErrorCodes.PERMISSION_DENIED_PERMANENTLY,
    -> OnboardingVoiceStop.PermissionDenied
    AudioRecorderErrorCodes.PERMISSION_GRANTED_PRESS_AGAIN -> OnboardingVoiceStop.PermissionJustGranted
    AudioRecorderErrorCodes.RECORDING_TOO_SHORT -> OnboardingVoiceStop.TooShort
    else -> OnboardingVoiceStop.RecorderError
}

/** A transcript goes AFTER what is already in the field (dictating twice appends), like the chat. */
internal fun appendTranscript(current: String, transcript: String): String {
    val head = current.trimEnd()
    val tail = transcript.trim()
    return if (head.isEmpty()) tail else "$head $tail"
}

/**
 * The snackbar for a transcription that produced no text. Null only for [TranscriptionOutcome.Success]
 * (the text in the field is the feedback). Out of credits keeps the chat's wording.
 */
internal fun transcriptionFailureSnackbar(outcome: TranscriptionOutcome): String? = when (outcome) {
    is TranscriptionOutcome.Success -> null
    TranscriptionOutcome.EmptyTranscript -> OnboardingSnackbar.TRANSCRIBE_EMPTY
    TranscriptionOutcome.InsufficientCredits -> OnboardingSnackbar.NO_CREDITS
    TranscriptionOutcome.FileMissing,
    TranscriptionOutcome.NetworkError,
    TranscriptionOutcome.NotRegistered,
    TranscriptionOutcome.ServiceError,
    -> OnboardingSnackbar.TRANSCRIBE_ERROR
}

/** `outcome` of `onboarding_voice_recorded` for a finished transcription. */
internal fun transcriptionOutcomeWire(outcome: TranscriptionOutcome): String = when (outcome) {
    is TranscriptionOutcome.Success -> "transcribed"
    TranscriptionOutcome.EmptyTranscript -> "empty"
    TranscriptionOutcome.InsufficientCredits -> "insufficient_credits"
    TranscriptionOutcome.FileMissing -> "file_missing"
    TranscriptionOutcome.NetworkError -> "network_error"
    TranscriptionOutcome.NotRegistered -> "not_registered"
    TranscriptionOutcome.ServiceError -> "service_error"
}
