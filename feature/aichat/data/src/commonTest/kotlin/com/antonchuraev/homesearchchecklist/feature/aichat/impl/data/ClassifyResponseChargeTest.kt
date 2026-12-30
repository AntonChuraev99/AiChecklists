package com.antonchuraev.homesearchchecklist.feature.aichat.impl.data

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

/** `credits_charged` of `classify_chat_intent`: a zero is a price, an absent field is "not said". */
class ClassifyResponseChargeTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private fun charged(field: String): Int? =
        json.decodeFromString<ChatClassifierApiServiceImpl.ClassifyResponseDto>(
            """{"success":true,"intent":"create_item","credits_remaining":79$field}""",
        ).creditsCharged

    @Test
    fun chargeIsReadAsSent() {
        assertEquals(0, charged(""","credits_charged":0"""))
        assertEquals(1, charged(""","credits_charged":1"""))
        assertEquals(null, charged(""))
    }
}
