package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai

import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.RecordingLogger
import com.antonchuraev.homesearchchecklist.feature.user.data.remote.DeskWidgetHttpReply
import com.antonchuraev.homesearchchecklist.feature.user.data.remote.DeskWidgetHttpReply.Answer
import com.antonchuraev.homesearchchecklist.feature.user.data.remote.DeskWidgetHttpReply.NoAnswer
import com.antonchuraev.homesearchchecklist.feature.user.data.remote.DeskWidgetTransport
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** What the answers of `desk_widget` mean (ai-widget FEATURE_SPEC §6.1, §6.3), and which of them are asked for again. */
class DeskAiWidgetApiImplTest {

    private val logger = RecordingLogger()
    private val job = DeskAiJob("r1", DeskAiJobKind.Build, "u1", """{"action":"build","prompt":"my secret wish"}""")

    @Test
    fun everyStatus_hasOneMeaning() {
        assertIs<DeskAiReply.Answered>(parseDeskAiReply(200, """{"outcome":"widget"}"""))
        assertEquals(DeskAiReply.Refused("invalid_request"), parseDeskAiReply(400, """{"error_code":"invalid_request"}"""))
        assertIs<DeskAiReply.NoCredits>(parseDeskAiReply(402, """{"reason":"insufficient_credits"}"""))
        assertEquals(DeskAiReply.NoUser, parseDeskAiReply(402, """{"reason":"no_user"}"""))
        assertEquals(DeskAiReply.InProgress(4000), parseDeskAiReply(409, """{"error_code":"in_progress","retry_after_ms":4000}"""))
        assertEquals(DeskAiReply.Busy(2000), parseDeskAiReply(409, """{"error_code":"busy","retry_after_ms":2000}"""))
        assertEquals(DeskAiReply.Discarded, parseDeskAiReply(410, "{}"))
        assertIs<DeskAiReply.ModelFailed>(parseDeskAiReply(502, """{"error_code":"model_failed","refunded":true}"""))
        assertEquals(DeskAiReply.Disabled, parseDeskAiReply(503, """{"error_code":"disabled"}"""))
    }

    /** Taking one of these for a final failure would lose a widget that is already paid for. */
    @Test
    fun whatDoesNotSayHowTheRequestEnded_isUnknown() {
        val unknown = DeskAiReply.Unknown(offline = false)
        assertEquals(unknown, parseDeskAiReply(500, """{"error_code":"internal","credits_charged":null}"""))
        assertEquals(unknown, parseDeskAiReply(502, "<html>Bad Gateway</html>"))
        assertEquals(unknown, parseDeskAiReply(503, "<html>Service Unavailable</html>"))
        assertEquals(unknown, parseDeskAiReply(504, ""))
        assertEquals(unknown, parseDeskAiReply(200, "{}"))
    }

    @Test
    fun theReceipt_repeatsWhatTheAnswerSays_andNothingElse() {
        val full = assertIs<DeskAiReply.Answered>(
            parseDeskAiReply(200, """{"outcome":"cannot","credits_charged":0,"refunded":true,"ai_credits":57,"model_id":"m","attempts":2}"""),
        )
        assertEquals(DeskAiReceipt(creditsCharged = 0, refunded = true, balance = 57, modelId = "m", attempts = 2), full.receipt)
        assertEquals(DeskAiReceipt(), assertIs<DeskAiReply.NoCredits>(parseDeskAiReply(402, "{}")).receipt)
    }

    @Test
    fun retryAfter_isKeptWithinReason() {
        fun wait(body: String) = assertIs<DeskAiReply.InProgress>(parseDeskAiReply(409, body)).retryAfterMillis
        assertTrue(wait("""{"retry_after_ms":0}""") > 0)
        assertTrue(wait("""{"retry_after_ms":99999999}""") <= 15_000)
        assertTrue(wait("{}") > 0)
    }

    @Test
    fun discard_answers() {
        assertEquals(true, assertIs<DeskAiDiscardReply.Done>(parseDeskAiDiscardReply(200, """{"success":true,"refunded":true}""")).refunded)
        assertEquals(false, assertIs<DeskAiDiscardReply.Done>(parseDeskAiDiscardReply(200, """{"success":true,"refunded":false}""")).refunded)
        val late = assertIs<DeskAiDiscardReply.AlreadyDone>(
            parseDeskAiDiscardReply(200, """{"success":true,"already_done":true,"refunded":false,"outcome":"widget","ai_credits":80}"""),
        )
        assertEquals(80, late.receipt.balance)
        assertEquals(DeskAiDiscardReply.Refused, parseDeskAiDiscardReply(400, "{}"))
        listOf(200, 409, 500, 503).forEach { assertEquals(DeskAiDiscardReply.NotDelivered, parseDeskAiDiscardReply(it, ""), "HTTP $it") }
    }

    @Test
    fun anUnknownEnd_isAskedForAgain_withTheSameBody() = runTest {
        val transport = Transport(NoAnswer, Answer(500, """{"error_code":"internal"}"""), Answer(200, """{"outcome":"widget"}"""))
        assertIs<DeskAiReply.Answered>(api(transport).send(job))
        assertEquals(listOf(job.body, job.body, job.body), transport.bodies)
    }

    @Test
    fun afterTwoRepeats_itGivesUp() = runTest {
        val transport = Transport(NoAnswer, NoAnswer, NoAnswer, Answer(200, """{"outcome":"widget"}"""))
        assertEquals(DeskAiReply.Unknown(offline = true), api(transport).send(job))
        assertEquals(3, transport.bodies.size)
    }

    @Test
    fun aFinalAnswer_isNotAskedForAgain_andTheLogDoesNotQuoteTheWish() = runTest {
        for ((status, code) in listOf(502 to "model_failed", 400 to "invalid_request", 503 to "disabled", 402 to "")) {
            val transport = Transport(Answer(status, """{"error_code":"$code"}"""))
            api(transport).send(job)
            assertEquals(1, transport.bodies.size, "HTTP $status")
        }
        assertEquals(2, logger.errors.size)
        assertFalse((logger.errors + logger.warnings).any { "secret" in it })
    }

    private fun api(transport: DeskWidgetTransport) = DeskAiWidgetApiImpl(transport, logger)

    private class Transport(vararg replies: DeskWidgetHttpReply) : DeskWidgetTransport {
        private val left = replies.toMutableList()
        val bodies = mutableListOf<String>()
        override suspend fun post(body: String): DeskWidgetHttpReply {
            bodies += body
            return left.removeAt(0)
        }
    }
}
