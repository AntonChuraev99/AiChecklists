package com.antonchuraev.homesearchchecklist.shared.facade

import com.antonchuraev.homesearchchecklist.feature.analyze.domain.model.AiAnalyzeError
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.model.AiFailureReason
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.model.AnalyzeResult
import com.antonchuraev.homesearchchecklist.shared.FakeAnalyticsPort
import com.antonchuraev.homesearchchecklist.shared.RecordingLogger
import com.antonchuraev.homesearchchecklist.shared.web.PortAnalyticsTracker
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** `ai_analyze_started` is followed by exactly one `completed` or `failed`. */
class AnalyzeFunnelTest {

    private val port = FakeAnalyticsPort()
    private val logger = RecordingLogger()
    private val result = AnalyzeResult(suggestedItems = emptyList())

    private suspend fun analysis(analyze: suspend () -> AnalysisStep): JsonObject = runTrackedAnalysis(
        inputType = "raw_text",
        analytics = PortAnalyticsTracker(port, logger),
        logger = logger,
        appState = { "foreground" },
        analyze = analyze,
    )

    private fun names() = port.events.map { it.first }

    private fun params(index: Int): Map<String, String> =
        Json.parseToJsonElement(port.events[index].second).jsonObject.mapValues { it.value.jsonPrimitive.content }

    @Test
    fun aDeliveredResultIsStartedThenCompleted() = runTest {
        val answer = analysis { AnalysisStep.Analyzed(result) { okJson() } }

        assertEquals("""{"ok":true}""", answer.toString())
        assertEquals(listOf("ai_analyze_started", "ai_analyze_completed"), names())
        assertEquals(mapOf("input_type" to "raw_text", "source" to "none"), params(0))
        assertEquals(
            mapOf("input_type" to "raw_text", "source" to "none", "app_state" to "foreground", "item_count" to "0"),
            params(1),
        )
    }

    @Test
    fun anAiErrorIsStartedThenFailedWithItsReason() = runTest {
        val answer = analysis {
            AnalysisStep.Failed(AiFailureReason.SERVER_5XX, IllegalStateException("http_500"), failJson("ai_unavailable"))
        }

        assertEquals("""{"ok":false,"reason":"ai_unavailable"}""", answer.toString())
        assertEquals(listOf("ai_analyze_started", "ai_analyze_failed"), names())
        assertEquals(
            mapOf(
                "input_type" to "raw_text",
                "source" to "none",
                "app_state" to "foreground",
                "failure_reason" to "server_5xx",
                "error" to "http_500",
            ),
            params(1),
        )
    }

    @Test
    fun aFailedWriteIsFailedNotCompleted() = runTest {
        val answer = analysis { AnalysisStep.Analyzed(result) { error("disk full") } }

        assertEquals("""{"ok":false,"reason":"error","error":{"kind":"unknown","detail":"disk full"}}""", answer.toString())
        assertEquals(listOf("ai_analyze_started", "ai_analyze_failed"), names())
        assertEquals("unknown", params(1)["failure_reason"])
    }

    @Test
    fun aCancelDuringTheAiCallIsFailedCancelledOnce() = runTest {
        val job = launch { analysis { CompletableDeferred<AnalysisStep>().await() } }
        runCurrent()

        job.cancelAndJoin()

        assertEquals(listOf("ai_analyze_started", "ai_analyze_failed"), names())
        assertEquals("cancelled", params(1)["failure_reason"])
    }

    @Test
    fun aCancelSwallowedByTheCallIsStillCancelled() = runTest {
        val job = launch {
            analysis {
                val swallowed = runCatching { CompletableDeferred<Unit>().await() }.exceptionOrNull()
                AnalysisStep.Failed(AiFailureReason.UNKNOWN, checkNotNull(swallowed), failJson("ai_unavailable"))
            }
        }
        runCurrent()

        job.cancelAndJoin()

        assertEquals(listOf("ai_analyze_started", "ai_analyze_failed"), names())
        assertEquals("cancelled", params(1)["failure_reason"])
    }

    @Test
    fun aCancelDuringTheWriteStillCompletes() = runTest {
        val write = CompletableDeferred<Unit>()
        val job = launch {
            analysis {
                AnalysisStep.Analyzed(result) {
                    write.await()
                    okJson()
                }
            }
        }
        runCurrent()

        job.cancel()
        write.complete(Unit)
        job.join()

        assertEquals(listOf("ai_analyze_started", "ai_analyze_completed"), names())
    }

    @Test
    fun aSecondRunOverTheFirstGivesEachStartItsOwnEnd() = runTest {
        val first = launch { analysis { CompletableDeferred<AnalysisStep>().await() } }
        runCurrent()

        first.cancel()
        analysis { AnalysisStep.Analyzed(result) { okJson() } }
        first.join()

        assertEquals(2, names().count { it == "ai_analyze_started" })
        assertEquals(1, names().count { it == "ai_analyze_completed" })
        assertEquals(1, names().count { it == "ai_analyze_failed" })
    }
}
