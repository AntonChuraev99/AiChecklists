package com.antonchuraev.homesearchchecklist.feature.home.presentation.create

import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatEndCondition
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.PendingRepeatConfig
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class DraftChipsWireTest {

    private val tz = TimeZone.of("Europe/Moscow")
    private val now = LocalDateTime(2026, 8, 19, 14, 0).toInstant(tz)
    private val text = TaskDraft(text = "Call Mum")

    private fun assertSurvives(draft: TaskDraft) {
        val wire = draft.chipsToWire()!!
        assertFalse('\n' in wire, "the wire form is stored as one line")
        assertEquals(draft, text.withChipsFromWire(wire, now, tz))
    }

    @Test
    fun everyAnswerToWhen_survives() {
        assertSurvives(text.withPreset(ItemCreateReminderPreset.TONIGHT, now, tz))
        assertSurvives(text.withCustomReminder(now.toEpochMilliseconds() + 5_000))
        assertSurvives(text.withRepeat(PendingRepeatConfig(type = RepeatType.WEEKLY, weekDays = setOf(6, 1), isCustom = true, timeHour = 10, timeMinute = 30)))
        assertSurvives(text.withRepeat(PendingRepeatConfig(interval = 3, resetChecks = true, endCondition = RepeatEndCondition.UntilDate(99L))))
        assertSurvives(text.withRepeat(PendingRepeatConfig(endCondition = RepeatEndCondition.AfterCount(4))))
        assertSurvives(text.withCustomReminder(null))
    }

    @Test
    fun theStar_survivesAloneAndWithADate() {
        assertSurvives(text.withImportantToggled())
        assertSurvives(text.withImportantToggled().withPreset(ItemCreateReminderPreset.WEEKEND, now, tz))
    }

    @Test
    fun noChips_isNull() {
        assertNull(text.chipsToWire())
    }

    /** "Tonight" kept at 14:00 and opened at 20:00 means the next evening, never a moment gone by. */
    @Test
    fun aPreset_isResolvedAgainWhenRead() {
        val wire = text.withPreset(ItemCreateReminderPreset.TONIGHT, now, tz).chipsToWire()!!
        val late = LocalDateTime(2026, 8, 19, 20, 0).toInstant(tz)
        assertEquals(
            LocalDateTime(2026, 8, 20, 19, 0).toInstant(tz).toEpochMilliseconds(),
            text.withChipsFromWire(wire, late, tz)?.reminderAt,
        )
    }

    @Test
    fun anUnreadableWire_isNull() {
        for (broken in listOf("at:soon", "preset:SOMEDAY", "repeat:WEEKLY,1", "repeat:HOURLY,1,,9,0,false,false,", "repeat:DAILY,1,,25,0,false,false,", "later")) {
            assertNull(text.withChipsFromWire(broken, now, tz), broken)
        }
    }
}
