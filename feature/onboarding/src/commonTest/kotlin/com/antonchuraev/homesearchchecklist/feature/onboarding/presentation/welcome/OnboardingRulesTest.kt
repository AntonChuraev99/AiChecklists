package com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome

import com.antonchuraev.homesearchchecklist.core.common.api.AnalyzeInputKind
import com.antonchuraev.homesearchchecklist.core.filepicker.api.recorder.AudioRecorderErrorCodes
import com.antonchuraev.homesearchchecklist.feature.aichat.api.repository.TranscriptionOutcome
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.model.AiFailureReason
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.resolveDueOutcome
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

/** Pure rules of the onboarding (FEATURE_SPEC §11.1, first paragraph). */
class OnboardingRulesTest {

    // ── voice (FEATURE_SPEC 2026-11-17 §4) ──────────────────────────────────────

    @Test
    fun voiceStopReasonFor_mapsEveryRecorderCode() {
        assertEquals(OnboardingVoiceStop.PermissionDenied, voiceStopReasonFor(AudioRecorderErrorCodes.PERMISSION_DENIED))
        assertEquals(
            OnboardingVoiceStop.PermissionDenied,
            voiceStopReasonFor(AudioRecorderErrorCodes.PERMISSION_DENIED_PERMANENTLY),
        )
        assertEquals(
            OnboardingVoiceStop.PermissionJustGranted,
            voiceStopReasonFor(AudioRecorderErrorCodes.PERMISSION_GRANTED_PRESS_AGAIN),
        )
        assertEquals(OnboardingVoiceStop.TooShort, voiceStopReasonFor(AudioRecorderErrorCodes.RECORDING_TOO_SHORT))
        assertEquals(OnboardingVoiceStop.RecorderError, voiceStopReasonFor("MediaRecorder: start failed -38"))
    }

    @Test
    fun appendTranscript_emptyField_takesTheTranscriptTrimmed() {
        assertEquals("buy milk", appendTranscript("", "  buy milk \n"))
        assertEquals("buy milk", appendTranscript("   ", "buy milk"))
    }

    @Test
    fun appendTranscript_typedField_appendsWithOneSpace() {
        assertEquals("Groceries for Sunday", appendTranscript("Groceries  ", " for Sunday"))
    }

    @Test
    fun transcriptionFailureSnackbar_successHasNone_everyFailureHasOne() {
        assertEquals(null, transcriptionFailureSnackbar(TranscriptionOutcome.Success("x")))
        assertEquals(OnboardingSnackbar.TRANSCRIBE_EMPTY, transcriptionFailureSnackbar(TranscriptionOutcome.EmptyTranscript))
        assertEquals(OnboardingSnackbar.NO_CREDITS, transcriptionFailureSnackbar(TranscriptionOutcome.InsufficientCredits))
        listOf(
            TranscriptionOutcome.FileMissing,
            TranscriptionOutcome.NetworkError,
            TranscriptionOutcome.NotRegistered,
            TranscriptionOutcome.ServiceError,
        ).forEach { assertEquals(OnboardingSnackbar.TRANSCRIBE_ERROR, transcriptionFailureSnackbar(it), "$it") }
    }

    @Test
    fun steps_branchesShareStepIndex2_countStays2() {
        assertEquals(listOf(1, 2, 2, 2), OnboardingStep.entries.map { it.index })
        assertEquals(2, OnboardingStep.count)
        assertEquals(listOf("first_task", "write", "attach", "talk"), OnboardingStep.entries.map { it.wire })
        assertEquals(
            listOf(OnboardingStep.FirstTask, OnboardingStep.Write, OnboardingStep.Talk),
            OnboardingStep.entries.filter { it.hasComposer },
        )
        assertEquals(OnboardingMode.entries.map { it.step }, OnboardingStep.entries.drop(1), "one row of the start sheet per branch")
    }

    // ── plainListName ──────────────────────────────────────────────────────────

    @Test
    fun plainListName_shortText_untouchedButTrimmed() {
        assertEquals("Pack for a beach trip", plainListName("  Pack for a beach trip \n"))
    }

    @Test
    fun plainListName_multiLineText_collapsesWhitespace() {
        assertEquals("Pack bags and book taxi", plainListName("Pack bags\nand   book\ttaxi"))
    }

    @Test
    fun plainListName_exactlyAtLimit_untouched() {
        val sixty = "a".repeat(PLAIN_LIST_NAME_MAX)
        assertEquals(sixty, plainListName(sixty))
    }

    @Test
    fun plainListName_longText_cutOnWordBoundaryWithEllipsis_withinLimit() {
        val text = "Plan the move to the new flat: book the van for Saturday morning and pack the kitchen"

        val name = plainListName(text)

        assertTrue(name.length <= PLAIN_LIST_NAME_MAX, "got ${name.length}: $name")
        assertTrue(name.endsWith("…"))
        val body = name.removeSuffix("…")
        assertFalse(body.endsWith(" "), "no trailing space before the ellipsis: '$name'")
        assertTrue(text.startsWith(body), "the kept part is a prefix of the text")
        // The cut lands on a boundary: the next character of the original text is a space.
        assertEquals(' ', text[body.length])
    }

    @Test
    fun plainListName_cutExactlyBeforeASpace_keepsTheFullWord() {
        // 59 chars of words followed by a space: the word at the cut is whole, keep it.
        val head = "word ".repeat(11) + "abcd" // 59 chars
        val name = plainListName("$head tail tail")

        assertEquals("$head…", name)
    }

    @Test
    fun plainListName_singleHugeWord_cutMidWord() {
        val name = plainListName("x".repeat(100))

        assertEquals(PLAIN_LIST_NAME_MAX, name.length)
        assertTrue(name.endsWith("…"))
    }

    // ── plainListOf ────────────────────────────────────────────────────────────

    @Test
    fun plainListOf_oneLine_isTheNameOfAnEmptyList() {
        assertEquals(PlainList("Birthday party", emptyList()), plainListOf("  Birthday party \n\n"))
    }

    @Test
    fun plainListOf_severalLines_areTheItems_blankOnesDropped() {
        assertEquals(PlainList(null, listOf("Milk", "Bread", "Eggs")), plainListOf("Milk\n\n  Bread \r\nEggs\n"))
    }

    // ── examples ───────────────────────────────────────────────────────────────

    private fun OnboardingExample.dueAt(now: String): Instant {
        val at = Instant.parse(now)
        val due = toDraft("text", at, TimeZone.UTC).resolveDueOutcome(at, TimeZone.UTC)
        assertFalse(due.pickedTimeExpired)
        return Instant.fromEpochMilliseconds(due.dueAtMillis!!)
    }

    @Test
    fun callExample_isForThisEvening_fromHalfPastSixOnForTheNext() {
        assertEquals(Instant.parse("2026-12-25T19:00:00Z"), OnboardingExample.CallMum.dueAt("2026-12-25T18:29:00Z"))
        assertEquals(Instant.parse("2026-12-26T19:00:00Z"), OnboardingExample.CallMum.dueAt("2026-12-25T18:30:00Z"))
        assertEquals(Instant.parse("2027-01-01T19:00:00Z"), OnboardingExample.CallMum.dueAt("2026-12-31T23:50:00Z"))
    }

    @Test
    fun billExample_isForTomorrowMorning() {
        val due = OnboardingExample.PayBill.dueAt("2026-12-25T14:20:00Z")
        assertEquals("2026-12-26", due.toString().substringBefore('T'))
        assertTrue(due < Instant.parse("2026-12-26T12:00:00Z"))
    }

    @Test
    fun plantsExample_repeatsOnSaturdays_firstOnTheNearestOne() {
        val draft = OnboardingExample.WaterPlants.toDraft("text", Instant.parse("2026-12-25T14:20:00Z"), TimeZone.UTC)
        assertEquals(RepeatType.WEEKLY, draft.repeat?.type)
        // Friday; Saturday before ten; Saturday after ten.
        assertEquals(Instant.parse("2026-12-26T10:00:00Z"), OnboardingExample.WaterPlants.dueAt("2026-12-25T14:20:00Z"))
        assertEquals(Instant.parse("2026-12-26T10:00:00Z"), OnboardingExample.WaterPlants.dueAt("2026-12-26T09:00:00Z"))
        assertEquals(Instant.parse("2027-01-02T10:00:00Z"), OnboardingExample.WaterPlants.dueAt("2026-12-26T11:00:00Z"))
    }

    // ── resolveAiError ─────────────────────────────────────────────────────────

    @Test
    fun resolveAiError_creditGate_isUnavailable() {
        assertEquals(OnboardingAiError.Unavailable, resolveAiError(AiFailureReason.CREDIT_GATE))
    }

    @Test
    fun resolveAiError_nothingFound_isNothingFound() {
        // The AI was reached and found nothing: "can't reach the AI" would send the user away from a
        // working feature.
        assertEquals(OnboardingAiError.NothingFound, resolveAiError(AiFailureReason.NOTHING_FOUND))
        assertEquals("nothing_found", OnboardingAiError.NothingFound.wire)
    }

    // ── OnboardingSeed.OwnFile.wire ────────────────────────────────────────────

    @Test
    fun ownFileSeed_wire_forEveryMaterialKind() {
        assertEquals("own_file_photo", OnboardingSeed.OwnFile(AnalyzeInputKind.PHOTO).wire)
        assertEquals("own_file_pdf", OnboardingSeed.OwnFile(AnalyzeInputKind.PDF).wire)
        assertEquals("own_file_web_link", OnboardingSeed.OwnFile(AnalyzeInputKind.WEB_LINK).wire)
        assertEquals("own_file_voice", OnboardingSeed.OwnFile(AnalyzeInputKind.VOICE).wire)
    }
}
