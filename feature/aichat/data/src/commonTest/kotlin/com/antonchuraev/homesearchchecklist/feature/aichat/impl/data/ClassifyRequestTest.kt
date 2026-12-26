package com.antonchuraev.homesearchchecklist.feature.aichat.impl.data

import com.antonchuraev.homesearchchecklist.feature.aichat.api.parser.ChatLocale
import io.ktor.client.*
import io.ktor.client.engine.mock.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.http.*
import io.ktor.http.content.*
import io.ktor.serialization.kotlinx.json.*
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

/** `checklist_names` of `classify_chat_intent`: without it the server cannot return the credit of an unknown list. */
class ClassifyRequestTest {

    private suspend fun sentNames(listNames: List<String>?): JsonElement? {
        var body = ""
        val service = ChatClassifierApiServiceImpl(
            logger = NoOpLogger,
            httpClient = HttpClient(MockEngine { request ->
                body = (request.body as TextContent).text
                respond("""{"success":true,"intent":"free_form"}""", headers = headersOf(HttpHeaders.ContentType, "application/json"))
            }) { install(ContentNegotiation) { json(Json { encodeDefaults = true }) } },
        )
        service.classify("user-123", "добавь молоко", ChatLocale.Ru, listNames)
        return Json.parseToJsonElement(body).jsonObject["checklist_names"]
    }

    @Test
    fun namesAreSentAsTheyAre_andAnEmptyAccountIsNotAnUnreadOne() = runTest {
        assertEquals<JsonElement?>(JsonArray(listOf(JsonPrimitive("Продукты"), JsonPrimitive("Work"))), sentNames(listOf("Продукты", "Work")))
        assertEquals<JsonElement?>(JsonArray(emptyList()), sentNames(emptyList()))
        assertEquals<JsonElement?>(JsonNull, sentNames(null))
    }

    @Test
    fun namesAreCappedByCountAndLength() = runTest {
        val sent = sentNames(List(ChatClassifierApiServiceImpl.MAX_LIST_NAMES + 5) { "x".repeat(5_000) })!!.jsonArray
        assertEquals(ChatClassifierApiServiceImpl.MAX_LIST_NAMES, sent.size)
        assertEquals(ChatClassifierApiServiceImpl.MAX_LIST_NAME_LEN, sent.first().jsonPrimitive.content.length)
    }
}
