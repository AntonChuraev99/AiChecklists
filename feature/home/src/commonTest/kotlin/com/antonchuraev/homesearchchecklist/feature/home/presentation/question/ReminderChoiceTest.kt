package com.antonchuraev.homesearchchecklist.feature.home.presentation.question

import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.ReminderChoiceDay.InOneHour
import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.ReminderChoiceDay.Today
import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.ReminderChoiceDay.Tomorrow
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** Which two times the question offers at which hour (SPEC first-minutes-2026-12-25, section 4). */
class ReminderChoiceTest {

    private val zone = TimeZone.of("Asia/Kolkata")

    private fun at(time: String) = Instant.parse("2026-12-25T$time:00+05:30")

    private fun offered(time: String): List<String> = reminderChoices(at(time), zone).toList().map {
        "${it.day} ${Instant.fromEpochMilliseconds(it.at).toLocalDateTime(zone)}"
    }

    private fun assertOffered(time: String, vararg expected: String) = assertEquals(expected.toList(), offered(time), "at $time")

    @Test
    fun theTwoTimesFollowTheHour() {
        assertOffered("00:00", "$Today 2026-12-25T09:00", "$Today 2026-12-25T19:00")
        assertOffered("04:59", "$Today 2026-12-25T09:00", "$Today 2026-12-25T19:00")
        assertOffered("05:00", "$Today 2026-12-25T19:00", "$Tomorrow 2026-12-26T09:00")
        assertOffered("18:29", "$Today 2026-12-25T19:00", "$Tomorrow 2026-12-26T09:00")
        assertOffered("18:30", "$InOneHour 2026-12-25T19:30", "$Tomorrow 2026-12-26T09:00")
        assertOffered("21:29", "$InOneHour 2026-12-25T22:29", "$Tomorrow 2026-12-26T09:00")
        assertOffered("21:30", "$Tomorrow 2026-12-26T09:00", "$Tomorrow 2026-12-26T19:00")
        assertOffered("23:59", "$Tomorrow 2026-12-26T09:00", "$Tomorrow 2026-12-26T19:00")
    }

    @Test
    fun atAnyMinuteBothAreAheadAndInOrder() {
        val midnight = at("00:00")
        for (minute in 0 until 24 * 60) {
            val now = midnight + minute.minutes
            val (first, second) = reminderChoices(now, zone)
            assertTrue(first.at > now.toEpochMilliseconds() && second.at > first.at, "minute $minute")
        }
    }
}
