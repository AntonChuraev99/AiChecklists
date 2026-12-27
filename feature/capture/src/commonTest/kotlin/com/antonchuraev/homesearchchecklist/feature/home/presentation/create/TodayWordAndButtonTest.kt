package com.antonchuraev.homesearchchecklist.feature.home.presentation.create

import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.parser.SmartDateParserImpl
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/** "Today" typed in the new task and "Today" tapped under it are one answer. */
class TodayWordAndButtonTest {

    private val zone = TimeZone.of("Europe/Moscow")

    @Test
    fun theWordAndTheButtonSetTheSameTime() {
        listOf(0 to 5, 8 to 0, 13 to 34, 18 to 59, 19 to 0, 21 to 40, 22 to 59).forEach { (hour, minute) ->
            val now = LocalDateTime(2026, 12, 25, hour, minute, 17).toInstant(zone)
            val button = computePresetReminderAt(assertNotNull(todayPreset(now, zone)), now, zone)
            listOf("сегодня", "today").forEach { word ->
                val typed = SmartDateParserImpl(Silent).parse(word, now.toEpochMilliseconds(), zone)?.reminderAt
                assertEquals(button, typed, "$word at $hour:$minute")
            }
        }
    }

    private object Silent : AppLogger {
        override fun debug(tag: String, message: String) = Unit
        override fun info(tag: String, message: String) = Unit
        override fun warning(tag: String, message: String) = Unit
        override fun error(tag: String, message: String, throwable: Throwable?) = Unit
    }
}
