package com.antonchuraev.homesearchchecklist.feature.voicecall.data

import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.voice.api.CallEndReason
import com.antonchuraev.homesearchchecklist.core.voice.api.SpeechLocale
import com.antonchuraev.homesearchchecklist.core.voice.api.VoiceCallEntry
import com.antonchuraev.homesearchchecklist.core.voice.api.VoiceCallError
import com.antonchuraev.homesearchchecklist.core.voice.api.VoiceHeartbeat
import com.antonchuraev.homesearchchecklist.core.voice.api.VoicePlan
import com.antonchuraev.homesearchchecklist.core.voice.api.VoiceQuota
import com.antonchuraev.homesearchchecklist.core.voice.api.VoiceResult
import com.antonchuraev.homesearchchecklist.core.voice.api.VoiceSessionEnd
import com.antonchuraev.homesearchchecklist.core.voice.api.VoiceSessionEndReason
import com.antonchuraev.homesearchchecklist.core.voice.api.VoiceSessionEndRequest
import com.antonchuraev.homesearchchecklist.core.voice.api.VoiceSessionId
import com.antonchuraev.homesearchchecklist.core.voice.api.VoiceSessionStart
import com.antonchuraev.homesearchchecklist.core.voice.api.VoiceSessionStartRequest
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import com.antonchuraev.homesearchchecklist.feature.aichat.api.repository.AgentRequestContextProvider
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VoiceSessionGatewayImplTest {

    private object NoLog : AppLogger {
        override fun debug(tag: String, message: String) = Unit
        override fun info(tag: String, message: String) = Unit
        override fun warning(tag: String, message: String) = Unit
        override fun error(tag: String, message: String, throwable: Throwable?) = Unit
    }

    private val bodies = mutableListOf<String>()

    private fun gateway(userId: String = "user-1", handler: MockRequestHandler) = VoiceSessionGatewayImpl(
        userId = { userId },
        logger = NoLog,
        httpClient = HttpClient(MockEngine { request ->
            bodies += request.body.toByteArray().decodeToString()
            handler(request)
        }) {
            install(ContentNegotiation) { json(VoiceSessionGatewayImpl.wireJson) }
        },
    )

    private fun answer(status: HttpStatusCode, body: String): MockRequestHandler = {
        respond(body, status, headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()))
    }

    private val startRequest = VoiceSessionStartRequest(
        sessionId = VoiceSessionId("client-1"),
        entry = VoiceCallEntry("home"),
        listenLocale = SpeechLocale("en-US"),
        sttOnDevice = true,
    )

    private val endRequest = VoiceSessionEndRequest(
        sessionId = VoiceSessionId("srv-1"),
        reason = CallEndReason.HangUp,
        elapsedSec = 30,
        turns = 2,
        interruptions = 0,
        interrupted = null,
    )

    @Test
    fun start200_isStarted_withAccountAndCallSecondsAndHeartbeat() = runTest {
        val result = gateway(
            handler = answer(
                HttpStatusCode.OK,
                """{"success":true,"session_id":"srv-1","remaining_seconds":300,"call_remaining_seconds":300,"max_call_seconds":600,"heartbeat_interval_seconds":15,"is_premium":false}""",
            ),
        ).start(startRequest)

        assertEquals(
            VoiceResult.Success(
                VoiceSessionStart.Started(
                    sessionId = VoiceSessionId("srv-1"),
                    quota = VoiceQuota(VoicePlan.Free, secondsLeft = 300, secondsTotal = 300, resetsAtEpochMs = null, callSecondsLeft = 300),
                    heartbeatSec = 15,
                    stream = false,
                ),
            ),
            result,
        )
        val body = Json.parseToJsonElement(bodies.single()).jsonObject
        assertEquals("user-1", body["user_id"]?.jsonPrimitive?.content)
        assertEquals("start", body["action"]?.jsonPrimitive?.content)
        assertEquals("client-1", body["client_session_id"]?.jsonPrimitive?.content)
    }

    @Test
    fun start402_isLimitReached_withThePlan() = runTest {
        val result = gateway(
            handler = answer(HttpStatusCode.PaymentRequired, """{"error":"voice_quota_exhausted","is_premium":true,"remaining_seconds":0}"""),
        ).start(startRequest)

        assertEquals(
            VoiceResult.Success(
                VoiceSessionStart.LimitReached(VoiceQuota(VoicePlan.Premium, secondsLeft = 0, secondsTotal = 0, resetsAtEpochMs = null)),
            ),
            result,
        )
    }

    @Test
    fun start503_isDisabled() = runTest {
        val result = gateway(handler = answer(HttpStatusCode.ServiceUnavailable, """{"error":"voice_disabled"}""")).start(startRequest)
        assertEquals(VoiceResult.Success(VoiceSessionStart.Disabled), result)
    }

    @Test
    fun start404UserNotFound_isNotEntitled() = runTest {
        val result = gateway(handler = answer(HttpStatusCode.NotFound, """{"error":"user_not_found"}""")).start(startRequest)
        assertEquals(VoiceResult.Failure(VoiceCallError.NotEntitled("user_not_found")), result)
    }

    @Test
    fun start409_isOtherWithTheServerError() = runTest {
        val result = gateway(handler = answer(HttpStatusCode.Conflict, """{"error":"voice_session_closed"}""")).start(startRequest)
        assertEquals(VoiceResult.Failure(VoiceCallError.Other(code = "voice_session_closed")), result)
    }

    @Test
    fun start500_isUnavailable() = runTest {
        val result = gateway(handler = answer(HttpStatusCode.InternalServerError, """{"error":"boom"}""")).start(startRequest)
        assertEquals(VoiceResult.Failure(VoiceCallError.Unavailable), result)
    }

    @Test
    fun transportFailure_isUnreachable() = runTest {
        val result = gateway(handler = { error("socket closed") }).start(startRequest)
        assertEquals(VoiceResult.Failure(VoiceCallError.Unreachable), result)
    }

    @Test
    fun blankUser_failsWithoutARequest() = runTest {
        val result = gateway(userId = "", handler = answer(HttpStatusCode.OK, "{}")).start(startRequest)
        assertEquals(VoiceResult.Failure(VoiceCallError.NotEntitled("user_not_registered")), result)
        assertTrue(bodies.isEmpty())
    }

    @Test
    fun heartbeatEnded_carriesQuotaAndEnded_andSendsTheSessionId() = runTest {
        val result = gateway(
            handler = answer(
                HttpStatusCode.OK,
                """{"success":true,"ended":true,"reason":"quota_exhausted","remaining_seconds":0,"call_remaining_seconds":250,"charged_seconds":15}""",
            ),
        ).heartbeat(VoiceSessionId("srv-1"), elapsedSec = 45)

        assertEquals(
            VoiceResult.Success(
                VoiceHeartbeat(VoiceQuota(VoicePlan.Free, 0, 0, null, callSecondsLeft = 250), ended = true),
            ),
            result,
        )
        val body = Json.parseToJsonElement(bodies.single()).jsonObject
        assertEquals("heartbeat", body["action"]?.jsonPrimitive?.content)
        assertEquals("srv-1", body["session_id"]?.jsonPrimitive?.content)
    }

    private suspend fun heartbeatReason(json: String, logger: AppLogger = NoLog): VoiceSessionEndReason? {
        val result = VoiceSessionGatewayImpl(
            userId = { "user-1" },
            logger = logger,
            httpClient = HttpClient(MockEngine { answer(HttpStatusCode.OK, json)(it) }) {
                install(ContentNegotiation) { json(VoiceSessionGatewayImpl.wireJson) }
            },
        ).heartbeat(VoiceSessionId("srv-1"), elapsedSec = 15)
        return assertIs<VoiceResult.Success<VoiceHeartbeat>>(result).value.endReason
    }

    @Test
    fun heartbeatEnded_parsesEveryServerReason() = runTest {
        fun ended(reason: String) = """{"success":true,"ended":true,"reason":"$reason","remaining_seconds":1080}"""
        assertEquals(VoiceSessionEndReason.QuotaExhausted, heartbeatReason(ended("quota_exhausted")))
        assertEquals(VoiceSessionEndReason.MaxCallDuration, heartbeatReason(ended("max_call_duration")))
        assertEquals(VoiceSessionEndReason.Idle, heartbeatReason(ended("idle")))
        assertEquals(VoiceSessionEndReason.ClientEnd, heartbeatReason(ended("client_end")))
        assertEquals(VoiceSessionEndReason.Disabled, heartbeatReason(ended("disabled")))
    }

    @Test
    fun heartbeatEnded_unknownOrMissingReason_isNull_andWarns() = runTest {
        val warnings = mutableListOf<String>()
        val log = object : AppLogger {
            override fun debug(tag: String, message: String) = Unit
            override fun info(tag: String, message: String) = Unit
            override fun warning(tag: String, message: String) {
                warnings += message
            }
            override fun error(tag: String, message: String, throwable: Throwable?) = Unit
        }
        assertNull(heartbeatReason("""{"success":true,"ended":true,"reason":"closed","remaining_seconds":60}""", log))
        assertNull(heartbeatReason("""{"success":true,"ended":true,"remaining_seconds":60}""", log))
        assertEquals(2, warnings.size)
        assertTrue("closed" in warnings.first())
    }

    @Test
    fun heartbeatOpen_hasNoEndReason_evenIfTheServerSentOne() = runTest {
        assertNull(heartbeatReason("""{"success":true,"ended":false,"reason":"idle","remaining_seconds":60}"""))
    }

    @Test
    fun heartbeat404_isOther() = runTest {
        val result = gateway(handler = answer(HttpStatusCode.NotFound, """{"error":"voice_session_not_found"}"""))
            .heartbeat(VoiceSessionId("srv-1"), elapsedSec = 15)
        assertEquals(VoiceResult.Failure(VoiceCallError.Other(code = "voice_session_not_found")), result)
    }

    @Test
    fun end200_carriesChargedSecondsAndQuota() = runTest {
        val result = gateway(
            handler = answer(
                HttpStatusCode.OK,
                """{"success":true,"ended":true,"reason":"client_end","remaining_seconds":270,"call_remaining_seconds":570,"charged_seconds":30,"already_closed":false}""",
            ),
        ).end(endRequest)

        assertEquals(
            VoiceResult.Success(VoiceSessionEnd(VoiceQuota(VoicePlan.Free, 270, 270, null, callSecondsLeft = 570), secondsCharged = 30)),
            result,
        )
        assertEquals("end", Json.parseToJsonElement(bodies.single()).jsonObject["action"]?.jsonPrimitive?.content)
    }

    // ─── Gemini Live ────────────────────────────────────────────────────────────

    private class RecordingContext : AgentRequestContextProvider {
        val languages = mutableListOf<String>()
        override suspend fun contextFields(language: String): JsonObject {
            languages += language
            return buildJsonObject {
                put("locale", "ru")
                put("timezone_offset_minutes", 180)
                put("response_language", language)
                put("checklists_summary", buildJsonArray { add(buildJsonObject { put("name", "Trip") }) })
            }
        }
    }

    private class Warnings : AppLogger {
        val warnings = mutableListOf<String>()
        override fun debug(tag: String, message: String) = Unit
        override fun info(tag: String, message: String) = Unit
        override fun warning(tag: String, message: String) {
            warnings += message
        }
        override fun error(tag: String, message: String, throwable: Throwable?) = Unit
    }

    private fun liveGateway(
        json: String,
        context: AgentRequestContextProvider? = RecordingContext(),
        logger: AppLogger = NoLog,
    ) = VoiceSessionGatewayImpl(
        userId = { "user-1" },
        logger = logger,
        httpClient = HttpClient(MockEngine { request ->
            bodies += request.body.toByteArray().decodeToString()
            answer(HttpStatusCode.OK, json)(request)
        }) {
            install(ContentNegotiation) { json(VoiceSessionGatewayImpl.wireJson) }
        },
        contextProvider = context,
    )

    private val liveStart = startRequest.copy(listenLocale = SpeechLocale("ru-RU"), liveCapable = true)

    private suspend fun started(json: String, logger: AppLogger = NoLog): VoiceSessionStart.Started {
        val result = liveGateway(json, logger = logger).start(liveStart)
        return assertIs<VoiceSessionStart.Started>(assertIs<VoiceResult.Success<VoiceSessionStart>>(result).value)
    }

    private val okPrefix = """{"success":true,"session_id":"srv-1","remaining_seconds":300,"heartbeat_interval_seconds":15"""

    @Test
    fun startLiveCapable_sendsTheFlagAndTheChatContext() = runTest {
        val context = RecordingContext()
        liveGateway("$okPrefix}", context).start(liveStart)

        val body = Json.parseToJsonElement(bodies.single()).jsonObject
        assertEquals("true", body["live_capable"]?.jsonPrimitive?.content)
        assertEquals("start", body["action"]?.jsonPrimitive?.content)
        assertEquals("user-1", body["user_id"]?.jsonPrimitive?.content)
        assertEquals("ru", body["locale"]?.jsonPrimitive?.content)
        assertEquals("180", body["timezone_offset_minutes"]?.jsonPrimitive?.content)
        assertEquals("ru", body["response_language"]?.jsonPrimitive?.content)
        assertEquals(1, body["checklists_summary"]?.jsonArray?.size)
        assertEquals(listOf("ru"), context.languages)
    }

    @Test
    fun startNotLiveCapable_sendsNeitherTheFlagNorTheContext() = runTest {
        val context = RecordingContext()
        liveGateway("$okPrefix}", context).start(startRequest)

        val body = Json.parseToJsonElement(bodies.single()).jsonObject
        assertEquals(setOf("user_id", "action", "client_session_id"), body.keys)
        assertTrue(context.languages.isEmpty())
    }

    @Test
    fun startLiveCapable_withoutAContextProvider_stillSendsTheFlag() = runTest {
        liveGateway("$okPrefix}", context = null).start(liveStart)
        val body = Json.parseToJsonElement(bodies.single()).jsonObject
        assertEquals("true", body["live_capable"]?.jsonPrimitive?.content)
        assertNull(body["checklists_summary"])
    }

    @Test
    fun startWithAFullLiveBlock_isParsedIntoLiveConfig() = runTest {
        val start = started(
            okPrefix + ""","live":{"model":"gemini-live-2.5-flash-native-audio","location":"europe-west1","voice":"Aoede",
                "system_instruction":"You are Gisti.",
                "tools":[{"name":"add_items","description":"Add items","parameters":{"type":"object","properties":{"item_texts":{"type":"array","items":{"type":"string"}}},"required":["item_texts"]}},
                         {"name":"read_checklist","description":"Read","parameters":{"type":"object","properties":{},"required":[]}}]}}""",
        )

        val live = assertNotNull(start.live)
        assertEquals("gemini-live-2.5-flash-native-audio", live.model)
        assertEquals("europe-west1", live.location)
        assertEquals("Aoede", live.voice)
        assertEquals("You are Gisti.", live.systemInstruction)
        assertEquals(listOf("add_items", "read_checklist"), live.tools.map { it.name })
        assertEquals("Add items", live.tools.first().description)
        // parametersJson is the schema object itself, re-serialized.
        val schema = Json.parseToJsonElement(live.tools.first().parametersJson).jsonObject
        assertEquals("object", schema["type"]?.jsonPrimitive?.content)
        assertEquals("item_texts", schema["required"]?.jsonArray?.single()?.jsonPrimitive?.content)
        assertEquals(VoiceSessionId("srv-1"), start.sessionId)
    }

    @Test
    fun startWithoutVoiceOrTools_isLiveWithDefaults() = runTest {
        val live = assertNotNull(
            started(okPrefix + ""","live":{"model":"m","location":"l","system_instruction":"s"}}""").live,
        )
        assertNull(live.voice)
        assertTrue(live.tools.isEmpty())
    }

    @Test
    fun startWithoutLiveBlock_isTheCascade() = runTest {
        assertNull(started("$okPrefix}").live)
        assertNull(started(okPrefix + ""","live":null}""").live)
    }

    @Test
    fun startWithAMalformedLiveBlock_isTheCascade_andWarns_butStillStarts() = runTest {
        val malformed = listOf(
            // no model
            ""","live":{"location":"l","system_instruction":"s"}}""",
            // live is not an object
            ""","live":"yes"}""",
            // a tool without a parameters object
            ""","live":{"model":"m","location":"l","system_instruction":"s","tools":[{"name":"add_items","description":"d"}]}}""",
            // tools is not an array
            ""","live":{"model":"m","location":"l","system_instruction":"s","tools":{"name":"x"}}}""",
            // model is a number
            ""","live":{"model":5,"location":"l","system_instruction":"s"}}""",
        )
        malformed.forEach { tail ->
            val log = Warnings()
            val start = started(okPrefix + tail, log)
            assertNull(start.live, "expected the cascade for $tail")
            assertEquals(1, log.warnings.count { "live" in it }, "expected one warning for $tail")
            assertEquals(VoiceSessionId("srv-1"), start.sessionId)
        }
    }

    @Test
    fun unreadable2xx_isUnavailable() = runTest {
        val result = gateway(handler = answer(HttpStatusCode.OK, "<html>oops</html>")).end(endRequest)
        assertEquals(VoiceResult.Failure(VoiceCallError.Unavailable), result)
    }
}
