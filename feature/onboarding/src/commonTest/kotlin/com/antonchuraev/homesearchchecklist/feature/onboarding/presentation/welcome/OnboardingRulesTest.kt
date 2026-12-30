package com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome

import com.antonchuraev.homesearchchecklist.core.common.api.AnalyzeInputKind
import com.antonchuraev.homesearchchecklist.core.filepicker.api.recorder.AudioRecorderErrorCodes
import com.antonchuraev.homesearchchecklist.feature.aichat.api.repository.TranscriptionOutcome
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.model.AiFailureReason
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.resolveDueOutcome
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.CreditsBadge
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.toLocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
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
        val (questions, steps) = OnboardingStep.entries.partition { it.isPath }
        assertEquals(listOf(1, 1, 2, 2, 2), steps.map { it.index })
        assertEquals(2, OnboardingStep.count)
        assertEquals(listOf("first_task", "example", "write", "attach", "talk"), steps.map { it.wire })
        assertEquals(listOf("when" to 2, "morning" to 3, "pact" to 4, "widget" to 5), questions.map { it.wire to it.index })
        assertEquals(5, OnboardingStep.PATH_COUNT)
        assertEquals(
            listOf(OnboardingStep.FirstTask, OnboardingStep.Write, OnboardingStep.Talk),
            OnboardingStep.entries.filter { it.hasComposer },
        )
        assertEquals(OnboardingMode.entries.map { it.step }, steps.filter { it.index == 2 }, "one row of the start sheet per branch")
    }

    // ── several tasks in one text ──────────────────────────────────────────────

    @Test
    fun severalTasks_threeParts_orALongText() {
        listOf(
            "Pack the suitcase, buy tickets, water the plants",
            "milk and eggs and bread",
            "молоко\nяйца\nхлеб",
            "Собрать чемодан, купить билеты и полить цветы",
            "दूध, अंडे और ब्रेड",
            "x".repeat(81),
        ).forEach { assertTrue(looksLikeSeveralTasks(it), it) }
    }

    @Test
    fun oneTask_isNotTakenApart() {
        listOf(
            "",
            "  \n\n ",
            "Call mom tomorrow at 7 pm",
            "Buy milk, eggs",
            "Pay 1,500,000 to the landlord",
            "Andrew and Sandra",
            "Milk, ,, ",
            "x".repeat(80),
        ).forEach { assertFalse(looksLikeSeveralTasks(it), it) }
    }

    @Test
    fun aiBreakdowns_countTheWalletInRunsOfTheServersPrice() {
        assertEquals(AiBreakdowns.Left(5), aiBreakdownsOf(CreditsBadge(100, isPremium = false), cost = 20))
        assertEquals(AiBreakdowns.Left(3), aiBreakdownsOf(CreditsBadge(100, isPremium = false), cost = 30))
        assertEquals(AiBreakdowns.Left(0), aiBreakdownsOf(CreditsBadge(19, isPremium = false), cost = 20))
        assertEquals(AiBreakdowns.Premium, aiBreakdownsOf(CreditsBadge(0, isPremium = true), cost = null))
        assertEquals(AiBreakdowns.Unknown, aiBreakdownsOf(CreditsBadge(100, isPremium = false), cost = null))
        assertEquals(AiBreakdowns.Unknown, aiBreakdownsOf(CreditsBadge(0, isPremium = false, isBalanceKnown = false), cost = 20))
    }

    // ── the example's note ─────────────────────────────────────────────────────

    /** Whatever the day, no date of the picture is today or behind, and each is the nearest of its kind. */
    @Test
    fun exampleRows_datesAreAlwaysAhead() {
        (0 until 400).forEach { day ->
            val now = Instant.parse("2026-12-25T23:30:00Z") + day.days
            val today = now.toLocalDateTime(TimeZone.UTC).date
            val dated = exampleRows(now, TimeZone.UTC, "en").filter { it.dueAt != null }
                .map { it to Instant.fromEpochMilliseconds(it.dueAt!!).toLocalDateTime(TimeZone.UTC) }

            assertEquals(3, dated.size)
            dated.forEach { (row, at) -> assertTrue(at.date > today, "$row on $today") }
            val (dentist, bill, yoga) = dated.map { it.second }
            assertEquals(DayOfWeek.TUESDAY to 15, dentist.dayOfWeek to dentist.hour)
            assertEquals(15, bill.day)
            assertEquals(DayOfWeek.THURSDAY, yoga.dayOfWeek)
            assertTrue(today.daysUntil(dentist.date) <= 7 && today.daysUntil(yoga.date) <= 7 && today.daysUntil(bill.date) <= 31)
        }
        assertEquals(listOf(0, 1, 1, 1, 2, 3, 4, 5), exampleRows(Instant.parse("2026-12-25T10:00:00Z"), TimeZone.UTC, "en").map { it.line })
    }

    /** The real reader does not take a date out of Hindi text, so the picture must not promise one. */
    @Test
    fun exampleRows_hindi_noDates() {
        val now = Instant.parse("2026-12-25T10:00:00Z")
        val rows = exampleRows(now, TimeZone.UTC, "hi")
        assertEquals(exampleRows(now, TimeZone.UTC, "en").map { it.line }, rows.map { it.line })
        assertTrue(rows.all { it.dueAt == null && !it.hasTime })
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
