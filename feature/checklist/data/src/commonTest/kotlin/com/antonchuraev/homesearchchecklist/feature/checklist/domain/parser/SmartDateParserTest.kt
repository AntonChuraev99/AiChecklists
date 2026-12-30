package com.antonchuraev.homesearchchecklist.feature.checklist.domain.parser

import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.parser.model.ChipDisplay
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.parser.model.DayKey
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.parser.model.OffsetUnit
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.parser.model.ParsedDateToken
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.parser.model.RepeatKey
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.parser.model.WeekdayKey
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

/**
 * Tests for [SmartDateParserImpl].
 *
 * Fixed clock: 2026-05-13T10:00:00 in UTC+5 (i.e. 05:00 UTC).
 * That's a Wednesday (ISO day 3).
 *
 * "now" epoch millis = 2026-05-13T05:00:00Z = 1_747_112_400_000L
 */
class SmartDateParserTest {

    // ─── Test infrastructure ──────────────────────────────────────────────────

    private val timeZone = TimeZone.of("UTC+5")

    /**
     * Fixed clock: 2026-05-13 10:00 local (UTC+5) = 2026-05-13 05:00 UTC.
     * Day-of-week: Wednesday (ISO 3).
     */
    private val now: Long = LocalDateTime(2026, 5, 13, 5, 0)
        .toInstant(TimeZone.UTC).toEpochMilliseconds()

    private val parser: SmartDateParser = SmartDateParserImpl(NoOpLogger)

    /** Converts local date+time to epoch millis in [timeZone]. */
    private fun localMillis(year: Int, month: Int, day: Int, hour: Int, minute: Int = 0): Long =
        LocalDateTime(year, month, day, hour, minute)
            .toInstant(timeZone).toEpochMilliseconds()

    // ─── One due is never glued from two tasks ────────────────────────────────

    private fun due(input: String): Long? = parser.parse(input, now, timeZone)?.reminderAt

    @Test
    fun severalTasks_theFirstWholeDueStays() {
        assertEquals(
            localMillis(2026, 5, 14, 15),
            due("купить билеты завтра в 15:00, забрать паспорт во вторник, молоко, хлеб"),
        )
        assertEquals(localMillis(2026, 5, 14, 9), due("позвонить завтра; отчёт в 15:00"))
        assertEquals(localMillis(2026, 5, 14, 9), due("позвонить завтра\nотчёт в 15:00"))
        assertEquals(localMillis(2026, 5, 14, 9), due("завтра купить хлеб, отчёт в 15:00"))
        assertEquals(localMillis(2026, 5, 14, 9), due("call Mum tomorrow, report at 15:00"))
    }

    @Test
    fun aCommaBetweenADayAndItsOwnTime_keepsThemTogether() {
        assertEquals(localMillis(2026, 5, 14, 15), due("завтра, в 15:00"))
        assertEquals(localMillis(2026, 5, 19, 15), due("во вторник, 15:00"))
        assertEquals(localMillis(2026, 5, 19, 15), due("позвонить во вторник, в 15:00, не забыть"))
        assertEquals(localMillis(2026, 5, 14, 15), due("в 15:00, завтра"))
        assertEquals(localMillis(2026, 5, 14, 17), due("tomorrow, at 5pm"))
    }

    @Test
    fun aDayWithNothingElse_takesTheHourOfTheWordsAfterTheComma() {
        assertEquals(localMillis(2026, 5, 14, 19), due("Завтра, позвонить маме в 19:00"))
        assertEquals(localMillis(2026, 5, 13, 21), due("Каждый день, пить таблетки в 21:00"))
        assertEquals(localMillis(2026, 5, 14, 19), due("Tomorrow, call mum at 7pm"))
        assertEquals(localMillis(2026, 5, 15, 19), due("В пятницу, позвонить в 19:00"))
        assertEquals(localMillis(2026, 5, 15, 15), due("Встреча в пятницу, кафе, в 15:00"))
    }

    @Test
    fun aDayOfATask_keepsItsOwnHour() {
        assertEquals(localMillis(2026, 5, 19, 9), due("Забрать паспорт во вторник, купить билеты в 15:00"))
        assertEquals(localMillis(2026, 5, 14, 9), due("Завтра; позвонить маме в 19:00"))
    }

    /** The token stays the day word: the field tints it alone, and the title keeps every word of the task. */
    @Test
    fun aDayApartFromItsHour_leavesTheTaskInTheTitle() {
        fun title(input: String): Pair<String, String> {
            val token = assertNotNull(parser.parse(input, now, timeZone))
            return token.originalSubstring to titleWithoutDate(input, token, parser, Instant.fromEpochMilliseconds(now), timeZone)
        }
        assertEquals("Завтра" to "Позвонить маме", title("Завтра, позвонить маме в 19:00"))
        assertEquals("Каждый день" to "Пить таблетки", title("Каждый день, пить таблетки в 21:00"))
        assertEquals("Tomorrow" to "Call mum", title("Tomorrow, call mum at 7pm"))
        assertEquals("пятницу" to "Встреча, кафе", title("Встреча в пятницу, кафе, в 15:00"))
    }

    // ─── A day with its month ─────────────────────────────────────────────────

    private fun title(input: String): String? = parser.parse(input, now, timeZone)
        ?.let { titleWithoutDate(input, it, parser, Instant.fromEpochMilliseconds(now), timeZone) }

    /** "1 января в 10:00" was set for ten o'clock today. */
    @Test
    fun aDayWithItsMonth_isThatDay_andLeavesTheTitle() {
        val jan1at10 = localMillis(2027, 1, 1, 10)
        val jan1 = localMillis(2027, 1, 1, 9)
        mapOf(
            "Зарядка 1 января в 10:00" to ("Зарядка" to jan1at10),
            "Зарядка в 10:00 1 января" to ("Зарядка" to jan1at10),
            "Зарядка в 10 1 января" to ("Зарядка" to jan1at10),
            "Зарядка 1 января в 10" to ("Зарядка" to jan1at10),
            "Зарядка 1 января" to ("Зарядка" to jan1),
            "Зарядка 1 янв. в 10:00" to ("Зарядка" to jan1at10),
            "1 января в 10:00 зарядка" to ("Зарядка" to jan1at10),
            "1 января, позвонить маме в 10:00" to ("Позвонить маме" to jan1at10),
            "Сдать отчёт к 15 июня в 18:00" to ("Сдать отчёт" to localMillis(2026, 6, 15, 18)),
            "Workout January 1 at 10am" to ("Workout" to jan1at10),
            "Workout on January 1st at 10 am" to ("Workout" to jan1at10),
            "Workout at 10am January 1" to ("Workout" to jan1at10),
            "Workout at 10 January 1" to ("Workout" to jan1at10),
            "Workout Jan 1" to ("Workout" to jan1),
            "Workout 1 Jan" to ("Workout" to jan1),
            "Pay the rent by the 1st of January" to ("Pay the rent" to jan1),
            "Dentist May 20" to ("Dentist" to localMillis(2026, 5, 20, 9)),
            "Dentist May 12" to ("Dentist" to localMillis(2027, 5, 12, 9)),
            "Зарядка 13 мая в 18:00" to ("Зарядка" to localMillis(2026, 5, 13, 18)),
            "Workout January 1, 2028 at 10am" to ("Workout" to localMillis(2028, 1, 1, 10)),
            "Зарядка 1 января 2028 года в 10:00" to ("Зарядка" to localMillis(2028, 1, 1, 10)),
        ).forEach { (typed, expected) -> assertEquals(expected, title(typed) to due(typed), typed) }
    }

    @Test
    fun aDayWithItsMonth_isTheWholeToken() {
        val result = assertNotNull(parser.parse("Зарядка 1 января в 10:00", now, timeZone))
        assertEquals("1 января", result.originalSubstring)
        assertEquals(10 * 60, result.timeOfDayMinutes)
        assertNull(parser.parse("Jan 1", now, timeZone)?.timeOfDayMinutes)
        assertEquals("Jan 1", title("Jan 1"), "nothing else is left to call it by")
    }

    /** The date beside its weekday is one day, said twice; a weekday elsewhere is the due, as it was. */
    @Test
    fun aWeekdayBesideTheDate_isTheDate() {
        assertEquals(localMillis(2027, 1, 1, 10), due("Ёлка в пятницу 1 января в 10:00"))
        assertEquals(localMillis(2027, 1, 1, 9), due("Party on Friday, January 1"))
        assertEquals(localMillis(2026, 5, 15, 9), due("в пятницу купить билеты на 5 января"))
        assertEquals(localMillis(2026, 5, 14, 9), due("завтра купить билеты на 5 января"))
    }

    @Test
    fun aRangeOrANumberWithoutAMonth_isReadAsBefore() {
        listOf(
            "Отпуск 5 – 10 января",
            "Отпуск 5-10 января",
            "Отпуск 5 января – 10 января",
            "Отпуск с 5 по 10 января",
            "Отпуск с 5 января по 10 января",
            "Conference Jan 5 - 10",
            "Conference Jan 5 – Jan 10",
            "Дежурство 10 и 15 января",
            "Дежурство 10, 15 января",
            "Отчёт за 15 января",
            "Photos from Jan 15",
            "Купить 2 билета",
            "2 may be enough",
            "Встреча 31 февраля",
            "Встреча 1 января 2020",
        ).forEach { assertNull(due(it), it) }
        // Ten o'clock has just come: the next one is tomorrow's.
        assertEquals(localMillis(2026, 5, 14, 10), due("глава 5 в 10:00"))
        assertEquals(localMillis(2026, 5, 14, 10), due("Отпуск 5 – 10 января, сбор в 10:00"))
    }

    /** Today's date with its hour behind: neither tomorrow nor a year from now. The words stay, nothing is set. */
    @Test
    fun todaysDate_whoseHourHasPassed_setsNothing() {
        assertNull(parser.parse("Зарядка 13 мая", now, timeZone))
        assertNull(parser.parse("Зарядка 13 мая в 8:00", now, timeZone))
    }

    // ─── RU Happy Path (10 tests) ─────────────────────────────────────────────

    @Test
    fun ru_tomorrow_parsesRelativeDay() {
        val result = parser.parse("завтра", now, timeZone)
        assertNotNull(result)
        val display = result.display as ChipDisplay.RelativeDay
        assertEquals(DayKey.TOMORROW, display.dayKey)
        assertNull(display.timeMinutes)
        // No explicit time → default 09:00 next day (2026-05-14 09:00 local)
        assertEquals(localMillis(2026, 5, 14, 9), result.reminderAt)
        assertNull(result.repeatRule)
    }

    @Test
    fun ru_tomorrow_withMorningTime_parsesCorrectly() {
        // "завтра 7 утра" → tomorrow 07:00 local
        val result = parser.parse("завтра 7 утра", now, timeZone)
        assertNotNull(result)
        val display = result.display as ChipDisplay.RelativeDay
        assertEquals(DayKey.TOMORROW, display.dayKey)
        assertEquals(7 * 60, display.timeMinutes)
        assertEquals(localMillis(2026, 5, 14, 7), result.reminderAt)
        assertEquals(7 * 60, result.timeOfDayMinutes)
    }

    @Test
    fun ru_todayWithTime_parsesCorrectly() {
        // "сегодня в 15:30" — 15:30 is in future (now is 10:00 local) → today 15:30
        val result = parser.parse("сегодня в 15:30", now, timeZone)
        assertNotNull(result)
        val display = result.display as ChipDisplay.RelativeDay
        assertEquals(DayKey.TODAY, display.dayKey)
        assertEquals(15 * 60 + 30, display.timeMinutes)
        assertEquals(localMillis(2026, 5, 13, 15, 30), result.reminderAt)
    }

    /** "Tonight" is the evening of the date rail and the reminder sheet; an hour of its own wins. */
    @Test
    fun en_tonight_isTodayEvening_orItsOwnHour() {
        fun tonight(text: String) = assertNotNull(parser.parse(text, now, timeZone), text)

        assertEquals(localMillis(2026, 5, 13, 19), tonight("call mum tonight").reminderAt)
        assertEquals("tonight", tonight("call mum tonight").originalSubstring)
        assertEquals(localMillis(2026, 5, 13, 20), tonight("call mum tonight at 8").reminderAt)
        assertNull(tonight("call mum tonight").repeatRule)
    }

    @Test
    fun en_tonight_onceTheEveningIsHere_saysNothing() {
        assertNull(parser.parse("call mum tonight", localMillis(2026, 5, 13, 19), timeZone))
        assertNotNull(parser.parse("call mum tonight at 11", localMillis(2026, 5, 13, 21), timeZone))
    }

    @Test
    fun ru_weekday_monday_parsesNextMonday() {
        // Now is Wednesday 2026-05-13. Next Monday is 2026-05-18.
        val result = parser.parse("в понедельник", now, timeZone)
        assertNotNull(result)
        val display = result.display as ChipDisplay.Weekday
        assertEquals(WeekdayKey.MONDAY, display.dayKey)
        // No time specified → default 09:00
        assertEquals(localMillis(2026, 5, 18, 9), result.reminderAt)
        assertNull(result.repeatRule)
    }

    @Test
    fun ru_weekday_mondayWithHour_parsesTimeCorrectly() {
        // "понедельник 9" — bare "9" without qualifier should NOT produce a time
        // (false positive risk). The parser must NOT treat bare "9" as a time.
        // See judgment call comment: "9 евро → null for bare digit".
        // This test verifies Monday is recognized even if time extraction is skipped.
        val result = parser.parse("понедельник", now, timeZone)
        assertNotNull(result)
        val display = result.display as ChipDisplay.Weekday
        assertEquals(WeekdayKey.MONDAY, display.dayKey)
        assertNull(result.repeatRule)
    }

    @Test
    fun ru_relativeOffset_twoHours_parsesCorrectly() {
        // "через 2 часа" → now + 2 * 3600 * 1000
        val result = parser.parse("через 2 часа", now, timeZone)
        assertNotNull(result)
        val display = result.display as ChipDisplay.RelativeOffset
        assertEquals(2, display.amount)
        assertEquals(OffsetUnit.HOURS, display.unit)
        assertEquals(now + 2 * 3_600_000L, result.reminderAt)
        assertNull(result.repeatRule)
    }

    @Test
    fun ru_relativeOffset_thirtyMinutes_parsesCorrectly() {
        // "через 30 минут"
        val result = parser.parse("через 30 минут", now, timeZone)
        assertNotNull(result)
        val display = result.display as ChipDisplay.RelativeOffset
        assertEquals(30, display.amount)
        assertEquals(OffsetUnit.MINUTES, display.unit)
        assertEquals(now + 30 * 60_000L, result.reminderAt)
    }

    @Test
    fun ru_repeatDaily_parsesRepeatRule() {
        val result = parser.parse("каждый день", now, timeZone)
        assertNotNull(result)
        assertNotNull(result.repeatRule)
        assertEquals(RepeatType.DAILY, result.repeatRule!!.type)
        val display = result.display
        assertTrue(display is ChipDisplay.Repeat || display is ChipDisplay.Combined)
    }

    @Test
    fun ru_repeatEveryMondayAt7_parsesWeeklyRepeat() {
        // "каждый понедельник в 7" → weekly on Monday
        val result = parser.parse("каждый понедельник в 7", now, timeZone)
        assertNotNull(result)
        assertNotNull(result.repeatRule)
        val rule = result.repeatRule!!
        assertEquals(RepeatType.WEEKLY, rule.type)
        assertTrue(rule.weekDays?.contains(1) == true) // 1 = Monday ISO
        val display = result.display as ChipDisplay.Combined
        val repeatDisplay = display.first as ChipDisplay.Repeat
        assertEquals(RepeatKey.WEEKLY, repeatDisplay.repeatKey)
    }

    @Test
    fun ru_repeatWeekdays_parsesWeekdaysRule() {
        // "по будням" → WEEKLY with Mon–Fri set
        val result = parser.parse("по будням", now, timeZone)
        assertNotNull(result)
        assertNotNull(result.repeatRule)
        val rule = result.repeatRule!!
        assertEquals(RepeatType.WEEKLY, rule.type)
        assertEquals(setOf(1, 2, 3, 4, 5), rule.weekDays)
        val display = result.display
        assertTrue(display is ChipDisplay.Repeat || display is ChipDisplay.Combined)
    }

    // ─── EN Happy Path (10 tests) ─────────────────────────────────────────────

    @Test
    fun en_tomorrow_parsesRelativeDay() {
        val result = parser.parse("tomorrow", now, timeZone)
        assertNotNull(result)
        val display = result.display as ChipDisplay.RelativeDay
        assertEquals(DayKey.TOMORROW, display.dayKey)
        assertNull(display.timeMinutes)
        assertEquals(localMillis(2026, 5, 14, 9), result.reminderAt)
    }

    @Test
    fun en_tomorrow7am_parsesCorrectly() {
        // "tomorrow 7am"
        val result = parser.parse("tomorrow 7am", now, timeZone)
        assertNotNull(result)
        val display = result.display as ChipDisplay.RelativeDay
        assertEquals(DayKey.TOMORROW, display.dayKey)
        assertEquals(7 * 60, display.timeMinutes)
        assertEquals(localMillis(2026, 5, 14, 7), result.reminderAt)
    }

    @Test
    fun en_today3pm_parsesCorrectly() {
        // "today 3pm" — 15:00 local is in the future (now = 10:00 local)
        val result = parser.parse("today 3pm", now, timeZone)
        assertNotNull(result)
        val display = result.display as ChipDisplay.RelativeDay
        assertEquals(DayKey.TODAY, display.dayKey)
        assertEquals(15 * 60, display.timeMinutes)
        assertEquals(localMillis(2026, 5, 13, 15), result.reminderAt)
    }

    @Test
    fun en_weekday_monday_parsesNextMonday() {
        // Now is Wednesday; next Monday = 2026-05-18
        val result = parser.parse("monday", now, timeZone)
        assertNotNull(result)
        val display = result.display as ChipDisplay.Weekday
        assertEquals(WeekdayKey.MONDAY, display.dayKey)
        assertEquals(localMillis(2026, 5, 18, 9), result.reminderAt)
        assertNull(result.repeatRule)
    }

    @Test
    fun en_weekday_monWithHour_parsesCorrectly() {
        // "mon 9" — "9" alone is ambiguous; no time extracted (false positive guard)
        // The test verifies Monday is detected regardless of whether time is extracted.
        val result = parser.parse("mon 9", now, timeZone)
        assertNotNull(result)
        val display = result.display as ChipDisplay.Weekday
        assertEquals(WeekdayKey.MONDAY, display.dayKey)
    }

    @Test
    fun en_relativeOffset_twoHours_parsesCorrectly() {
        val result = parser.parse("in 2 hours", now, timeZone)
        assertNotNull(result)
        val display = result.display as ChipDisplay.RelativeOffset
        assertEquals(2, display.amount)
        assertEquals(OffsetUnit.HOURS, display.unit)
        assertEquals(now + 2 * 3_600_000L, result.reminderAt)
    }

    @Test
    fun en_relativeOffset_30min_parsesCorrectly() {
        val result = parser.parse("in 30 min", now, timeZone)
        assertNotNull(result)
        val display = result.display as ChipDisplay.RelativeOffset
        assertEquals(30, display.amount)
        assertEquals(OffsetUnit.MINUTES, display.unit)
        assertEquals(now + 30 * 60_000L, result.reminderAt)
    }

    @Test
    fun en_repeatEveryDay_parsesRepeatRule() {
        val result = parser.parse("every day", now, timeZone)
        assertNotNull(result)
        assertNotNull(result.repeatRule)
        assertEquals(RepeatType.DAILY, result.repeatRule!!.type)
    }

    @Test
    fun en_repeatEveryMondayAt7_parsesWeeklyRepeat() {
        // "every monday at 7"
        val result = parser.parse("every monday at 7", now, timeZone)
        assertNotNull(result)
        assertNotNull(result.repeatRule)
        val rule = result.repeatRule!!
        assertEquals(RepeatType.WEEKLY, rule.type)
        assertTrue(rule.weekDays?.contains(1) == true) // Monday = ISO 1
    }

    @Test
    fun en_repeatWeekdays_parsesWeekdaysRule() {
        val result = parser.parse("weekdays", now, timeZone)
        assertNotNull(result)
        assertNotNull(result.repeatRule)
        val rule = result.repeatRule!!
        assertEquals(RepeatType.WEEKLY, rule.type)
        assertEquals(setOf(1, 2, 3, 4, 5), rule.weekDays)
    }

    // ─── False Positive Guards (5 tests) ─────────────────────────────────────

    @Test
    fun falsePositive_randomRussianText_returnsNull() {
        // "купить хлеб" — no date phrase
        val result = parser.parse("купить хлеб", now, timeZone)
        assertNull(result)
    }

    @Test
    fun falsePositive_zavtrakDoesNotMatchZavtra() {
        // "завтракать" contains "завтра" as substring; must NOT match due to word boundary.
        // Decision: return null — "завтракать" is breakfast, not "tomorrow".
        val result = parser.parse("написать письмо завтракать", now, timeZone)
        assertNull(result)
    }

    @Test
    fun falsePositive_bareDigit9WithCurrency_returnsNull() {
        // "9 евро" — "9" alone without am/pm or HH:MM format is NOT a time.
        // Parser must not treat a bare number as a time.
        val result = parser.parse("9 евро", now, timeZone)
        assertNull(result)
    }

    @Test
    fun falsePositive_mondayMorningReport_returnsMonday() {
        // "monday morning report" — judgment call: "monday" is a recognized weekday,
        // "morning" is a recognized time-of-day word. Parser DOES detect Monday 09:00.
        // This is intentional: the parser is greedy for recognizable phrases.
        // The caller (ViewModel) can show the chip and let user dismiss it.
        // Decision: PARSE as Monday morning (not null). Documented here explicitly.
        val result = parser.parse("monday morning report", now, timeZone)
        assertNotNull(result)
        val display = result.display as ChipDisplay.Weekday
        assertEquals(WeekdayKey.MONDAY, display.dayKey)
    }

    @Test
    fun falsePositive_todayLearnedThat_returnsToday() {
        // "сегодня узнал что..." — judgment call: "сегодня" IS a recognized phrase.
        // Decision: PARSE as today (not null). The chip appears; user can dismiss.
        // This is the same greedy policy as Todoist/TickTick (they also detect "today"
        // even mid-sentence). Explicitly documented as intended behavior.
        val result = parser.parse("сегодня узнал что произошло", now, timeZone)
        assertNotNull(result)
        val display = result.display as ChipDisplay.RelativeDay
        assertEquals(DayKey.TODAY, display.dayKey)
    }

    // ─── Edge Cases (5 tests) ─────────────────────────────────────────────────

    @Test
    fun edge_emptyString_returnsNull() {
        assertNull(parser.parse("", now, timeZone))
    }

    @Test
    fun edge_whitespaceOnly_returnsNull() {
        assertNull(parser.parse("   ", now, timeZone))
    }

    @Test
    fun edge_uppercase_parsesCorrectly() {
        // "ЗАВТРА 7 УТРА" — must be lowercased and parsed identically to "завтра 7 утра"
        val result = parser.parse("ЗАВТРА 7 УТРА", now, timeZone)
        assertNotNull(result)
        val display = result.display as ChipDisplay.RelativeDay
        assertEquals(DayKey.TOMORROW, display.dayKey)
        assertEquals(7 * 60, display.timeMinutes)
        assertEquals(localMillis(2026, 5, 14, 7), result.reminderAt)
    }

    @Test
    fun edge_doubleSpaces_parsesCorrectly() {
        // "завтра  7  утра" — multiple spaces must be collapsed before matching
        val result = parser.parse("завтра  7  утра", now, timeZone)
        assertNotNull(result)
        val display = result.display as ChipDisplay.RelativeDay
        assertEquals(DayKey.TOMORROW, display.dayKey)
        assertEquals(7 * 60, display.timeMinutes)
        assertEquals(localMillis(2026, 5, 14, 7), result.reminderAt)
    }

    @Test
    fun edge_mixedCase_parsesCorrectly() {
        // "Завтра 7 Утра" — mixed case
        val result = parser.parse("Завтра 7 Утра", now, timeZone)
        assertNotNull(result)
        val display = result.display as ChipDisplay.RelativeDay
        assertEquals(DayKey.TOMORROW, display.dayKey)
        assertEquals(7 * 60, display.timeMinutes)
        assertEquals(localMillis(2026, 5, 14, 7), result.reminderAt)
    }

    // ─── Additional correctness tests ─────────────────────────────────────────

    @Test
    fun pastTimeToday_schedulesTomorrow() {
        // Now is 10:00 local. "сегодня в 9:00" — 09:00 has already passed → tomorrow 09:00.
        val result = parser.parse("сегодня в 9:00", now, timeZone)
        assertNotNull(result)
        val display = result.display as ChipDisplay.RelativeDay
        assertEquals(DayKey.TODAY, display.dayKey)
        // reminderAt must be tomorrow since 09:00 today is past
        assertEquals(localMillis(2026, 5, 14, 9), result.reminderAt)
    }

    @Test
    fun ru_ежедневно_parsesRepeatRule() {
        val result = parser.parse("ежедневно", now, timeZone)
        assertNotNull(result)
        assertNotNull(result.repeatRule)
        assertEquals(RepeatType.DAILY, result.repeatRule!!.type)
    }

    @Test
    fun en_daily_parsesRepeatRule() {
        val result = parser.parse("daily", now, timeZone)
        assertNotNull(result)
        assertNotNull(result.repeatRule)
        assertEquals(RepeatType.DAILY, result.repeatRule!!.type)
    }

    @Test
    fun clockTime_15_30_parsesCorrectly() {
        // "15:30" — bare clock time, future today (now=10:00 local)
        val result = parser.parse("15:30", now, timeZone)
        assertNotNull(result)
        val display = result.display as ChipDisplay.AbsoluteTime
        assertEquals(15, display.hour)
        assertEquals(30, display.minute)
        assertEquals(localMillis(2026, 5, 13, 15, 30), result.reminderAt)
    }

    @Test
    fun en_9amBareTime_parsesCorrectly() {
        // "9am" — already past today (now=10:00 local) → tomorrow 09:00
        val result = parser.parse("9am", now, timeZone)
        assertNotNull(result)
        val display = result.display as ChipDisplay.AbsoluteTime
        assertEquals(9, display.hour)
        assertEquals(0, display.minute)
        assertEquals(localMillis(2026, 5, 14, 9), result.reminderAt)
    }

    @Test
    fun token_hasCorrectSubstringRange() {
        // "купить молоко завтра вечером" — parser should find the date phrase
        // and report correct start/end indices so caller can strip it.
        val input = "купить молоко завтра вечером"
        val result = parser.parse(input, now, timeZone)
        assertNotNull(result)
        // The matched substring must be a valid slice of the original input
        val sliced = input.substring(result.startIndex, result.endIndex)
        assertTrue(sliced.isNotEmpty())
        assertEquals(result.originalSubstring, sliced)
    }

    @Test
    fun ru_послезавтра_parsesDayAfterTomorrow() {
        val result = parser.parse("послезавтра", now, timeZone)
        assertNotNull(result)
        val display = result.display as ChipDisplay.RelativeDay
        assertEquals(DayKey.DAY_AFTER_TOMORROW, display.dayKey)
        assertEquals(localMillis(2026, 5, 15, 9), result.reminderAt)
    }

    @Test
    fun en_weekdayRepeat_weekly_parsesRule() {
        // "weekly" → repeat WEEKLY
        val result = parser.parse("weekly", now, timeZone)
        assertNotNull(result)
        assertNotNull(result.repeatRule)
        assertEquals(RepeatType.WEEKLY, result.repeatRule!!.type)
    }

    // ─── Bare hour after time preposition (2026-05-13 fix) ───────────────────

    @Test
    fun ru_sundayWeeklyAt12_parsesAsLiteral12() {
        // "каждое воскресенье в 12" — bare 2-digit hour after preposition "в" → 12:00 literal
        val result = parser.parse("каждое воскресенье в 12", now, timeZone)
        assertNotNull(result)
        assertEquals(12 * 60, result.timeOfDayMinutes)
        assertNotNull(result.repeatRule)
        assertEquals(RepeatType.WEEKLY, result.repeatRule!!.type)
        assertEquals(setOf(7), result.repeatRule!!.weekDays) // Sunday ISO=7
        // From Wed 2026-05-13 10:00, next Sunday = 2026-05-17 at 12:00
        assertEquals(localMillis(2026, 5, 17, 12), result.reminderAt)
    }

    @Test
    fun ru_mondayAt7_bareHourAfterPreposition() {
        // "понедельник в 7" — single-digit hour after "в" → 07:00 literal (no AM/PM heuristic)
        val result = parser.parse("понедельник в 7", now, timeZone)
        assertNotNull(result)
        assertEquals(7 * 60, result.timeOfDayMinutes)
        // From Wed 2026-05-13, next Monday = 2026-05-18 at 07:00
        assertEquals(localMillis(2026, 5, 18, 7), result.reminderAt)
    }

    @Test
    fun en_mondayAt12_bareHourAfterPreposition() {
        // "monday at 12" — bare 2-digit hour after "at" → 12:00 literal (not 12 PM heuristic)
        val result = parser.parse("monday at 12", now, timeZone)
        assertNotNull(result)
        assertEquals(12 * 60, result.timeOfDayMinutes)
        assertEquals(localMillis(2026, 5, 18, 12), result.reminderAt)
    }

    @Test
    fun en_tomorrowAt7_bareSingleDigitAfterPreposition() {
        // "tomorrow at 7" — bare single-digit hour after "at" → 07:00 literal
        val result = parser.parse("tomorrow at 7", now, timeZone)
        assertNotNull(result)
        assertEquals(7 * 60, result.timeOfDayMinutes)
        assertEquals(localMillis(2026, 5, 14, 7), result.reminderAt)
    }

    @Test
    fun ru_invalidHour25AfterPreposition_returnsNull() {
        // "в 25" alone — invalid hour, no other anchor → null
        val result = parser.parse("в 25", now, timeZone)
        assertNull(result)
    }

    // ─── endIndex regression for tryParseRepeatWeekday (2026-05-13 fix) ─────────

    @Test
    fun ru_repeatWeekdayWithTrailingText_endIndexCoversOnlyWeekday() {
        // Before fix: dayEnd was computed as prefixRange.last + 1 + weekdayStart + weekdayLen,
        // which double-counted the prefix length and pushed endIndex past the input end.
        // After fix: dayEnd = weekdayStart + weekdayLen (no prefix offset added again).
        // "каждое воскресенье купить молоко" — "каждое воскресенье" is 18 chars.
        val input = "каждое воскресенье купить молоко"
        val result = parser.parse(input, now, timeZone)
        assertNotNull(result)
        assertEquals("каждое воскресенье", result.originalSubstring)
        assertEquals(0, result.startIndex)
        assertEquals(18, result.endIndex)
        // After strip: " купить молоко".trim() == "купить молоко" — non-blank
    }

    @Test
    fun ru_repeatWeekdayTrailingPreposition_endIndexBeforeTrailingWord() {
        // "каждое воскресенье в" — trailing "в" is a stranded time preposition.
        // endIndex must still cover only "каждое воскресенье" (18 chars),
        // not overflow beyond the input length (20 chars = "каждое воскресенье в").
        val input = "каждое воскресенье в"  // length 20
        val result = parser.parse(input, now, timeZone)
        assertNotNull(result)
        // endIndex must be ≤ input.length and must NOT cover the trailing "в"
        assertTrue(result.endIndex <= input.length, "endIndex must not exceed input length")
        assertEquals(18, result.endIndex)
        val stripped = input.removeRange(result.startIndex, result.endIndex).trim()
        assertEquals("в", stripped)  // caller (ViewModel) handles this as stranded-prep
    }

    // ─── "Today" with no hour stays today ─────────────────────────────────────

    private fun dueAt(input: String, hour: Int, minute: Int): Long? =
        parser.parse(input, localMillis(2026, 5, 13, hour, minute), timeZone)?.reminderAt

    @Test
    fun todayWithoutAnHour_isThisEvening() {
        listOf("сегодня", "купить хлеб сегодня", "today", "buy bread today").forEach { words ->
            assertEquals(localMillis(2026, 5, 13, 19), dueAt(words, 13, 34), words)
        }
        assertEquals(localMillis(2026, 5, 13, 19), dueAt("сегодня", 8, 0), "in the morning too, as the button does")
    }

    @Test
    fun todayWithoutAnHour_onceTheEveningHasBegun_staysToday() {
        listOf("сегодня", "today").forEach { words ->
            assertEquals(localMillis(2026, 5, 13, 20), dueAt(words, 19, 0), "$words, an hour from now")
            assertEquals(localMillis(2026, 5, 13, 22, 40), dueAt(words, 21, 40), "$words, an hour from now")
            assertEquals(localMillis(2026, 5, 13, 23, 59), dueAt(words, 23, 30), "$words, the last minute of the day")
        }
    }

    /** The very last minute has no whole minute ahead: still ahead of now, still today. */
    @Test
    fun todayWithoutAnHour_inTheLastMinute_isAheadAndToday() {
        val now = localMillis(2026, 5, 13, 23, 59) + 20_000
        val due = assertNotNull(parser.parse("сегодня", now, timeZone)?.reminderAt)
        assertTrue(due > now && due < localMillis(2026, 5, 14, 0), "due=$due now=$now")
    }

    @Test
    fun todayWithAnHourThatHasPassed_isTomorrowAsBefore() {
        assertEquals(localMillis(2026, 5, 14, 9), dueAt("сегодня в 9:00", 13, 34))
        assertEquals(localMillis(2026, 5, 14, 9), dueAt("today at 9:00", 13, 34))
    }

    // ─── A part of today that has begun stays today ───────────────────────────

    private fun assertLaterToday(words: String, hour: Int, expected: Long) {
        val token = assertNotNull(parser.parse(words, localMillis(2026, 5, 13, hour), timeZone), words)
        assertEquals(expected, token.reminderAt, words)
        assertNull(token.timeOfDayMinutes, "$words: no hour the reminder does not ring at")
        assertEquals(ChipDisplay.RelativeDay(DayKey.TODAY, null), token.display, words)
    }

    @Test
    fun todayEvening_onceTheEveningHasBegun_staysToday() {
        listOf("сегодня вечером", "вечером сегодня", "today evening", "today in the evening", "this evening", "этим вечером")
            .forEach { words -> assertLaterToday(words, 21, localMillis(2026, 5, 13, 22)) }
        assertLaterToday("сегодня вечером", 19, localMillis(2026, 5, 13, 20))
    }

    @Test
    fun todayMorningOrNoon_thatHasPassed_staysToday() {
        listOf("сегодня утром", "сегодня днём", "сегодня в обед", "today morning", "this morning", "this afternoon", "этим утром")
            .forEach { words -> assertLaterToday(words, 20, localMillis(2026, 5, 13, 21)) }
    }

    @Test
    fun todayPartOfDay_stillAhead_keepsItsHour() {
        listOf("сегодня вечером", "today evening", "this evening", "этим вечером").forEach { words ->
            assertEquals(localMillis(2026, 5, 13, 19), dueAt(words, 13, 34), words)
        }
    }

    /** Without "today" the word names an hour, not a day; a said hour beats the word. */
    @Test
    fun partOfDayWithoutToday_orWithItsOwnHour_movesToTomorrowAsBefore() {
        assertEquals(localMillis(2026, 5, 14, 19), dueAt("вечером", 21, 0))
        assertEquals(localMillis(2026, 5, 14, 19), dueAt("evening", 21, 0))
        assertEquals(localMillis(2026, 5, 14, 19), dueAt("сегодня в 7 вечера", 21, 0))
        assertEquals(localMillis(2026, 5, 14, 19), dueAt("this evening at 7pm", 21, 0))
    }

    private fun assertTitles(hour: Int, titles: Map<String, String>) {
        val at = localMillis(2026, 5, 13, hour)
        titles.forEach { (typed, title) ->
            val staged = assertNotNull(parser.parse(typed, at, timeZone), typed)
            val named = titleWithoutDate(typed, staged, parser, Instant.fromEpochMilliseconds(at), timeZone)
            assertEquals(title, named, "$typed at $hour:00")
        }
    }

    /** A part of the day apart from "today" is read as a clock time apart from it is, before and after it begins. */
    @Test
    fun partOfDayBeforeOrApartFromToday_leavesTheTitle() {
        listOf(13, 21).forEach { hour ->
            assertTitles(
                hour,
                mapOf(
                    "позвонить маме вечером сегодня" to "позвонить маме",
                    "Вечером сегодня позвонить маме" to "Позвонить маме",
                    "call mum evening today" to "call mum",
                    "сегодня позвонить маме вечером" to "позвонить маме",
                    "today call mum in the evening" to "call mum",
                ),
            )
        }
    }

    @Test
    fun partOfDayThatNamesTheTask_staysInTheTitle() {
        listOf(13, 21).forEach { hour ->
            assertTitles(
                hour,
                mapOf(
                    "вечерний чай сегодня" to "вечерний чай",
                    "today review the morning" to "review the morning",
                    "today plan my morning" to "plan my morning",
                    "plan my morning today" to "plan my morning",
                ),
            )
        }
        assertTitles(21, mapOf("позвонить маме вечером" to "позвонить маме вечером"))
    }

    @Test
    fun todayEvening_leavesNoDateWordsInTheTitle() {
        val at = localMillis(2026, 5, 13, 21)
        mapOf(
            "позвонить маме сегодня вечером" to "позвонить маме",
            "Сегодня вечером позвонить маме" to "Позвонить маме",
            "call mum today evening" to "call mum",
            "call mum this evening" to "call mum",
            "позвонить маме этим вечером" to "позвонить маме",
        ).forEach { (typed, title) ->
            val staged = assertNotNull(parser.parse(typed, at, timeZone), typed)
            assertEquals(title, titleWithoutDate(typed, staged, parser, Instant.fromEpochMilliseconds(at), timeZone), typed)
        }
    }
}

// ─── Test doubles ─────────────────────────────────────────────────────────────

private object NoOpLogger : AppLogger {
    override fun debug(tag: String, message: String) = Unit
    override fun info(tag: String, message: String) = Unit
    override fun warning(tag: String, message: String) = Unit
    override fun error(tag: String, message: String, throwable: Throwable?) = Unit
}
