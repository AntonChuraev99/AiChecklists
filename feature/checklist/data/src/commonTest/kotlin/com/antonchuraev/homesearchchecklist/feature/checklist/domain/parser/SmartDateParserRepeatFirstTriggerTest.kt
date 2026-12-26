package com.antonchuraev.homesearchchecklist.feature.checklist.domain.parser

import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

/** A parsed repeat phrase carries its first trigger (Smart-Add arms it as the one-shot). */
class SmartDateParserRepeatFirstTriggerTest {

    private val parser: SmartDateParser = SmartDateParserImpl(SilentLogger)

    // 2026-12-11 is a Friday.
    private val fridayEvening = Instant.parse("2026-12-11T20:00:00Z").toEpochMilliseconds()

    private fun millis(iso: String): Long = Instant.parse(iso).toEpochMilliseconds()

    @Test
    fun `every weekday typed on Friday evening starts on Monday`() {
        val token = parser.parse("weekdays at 9:00", fridayEvening, TimeZone.UTC)
        assertEquals(millis("2026-12-14T09:00:00Z"), token?.reminderAt)
    }

    @Test
    fun `russian weekdays typed on Friday evening start on Monday`() {
        val token = parser.parse("по будням в 9:00", fridayEvening, TimeZone.UTC)
        assertEquals(millis("2026-12-14T09:00:00Z"), token?.reminderAt)
    }

    private object SilentLogger : AppLogger {
        override fun debug(tag: String, message: String) = Unit
        override fun info(tag: String, message: String) = Unit
        override fun warning(tag: String, message: String) = Unit
        override fun error(tag: String, message: String, throwable: Throwable?) = Unit
    }
}
