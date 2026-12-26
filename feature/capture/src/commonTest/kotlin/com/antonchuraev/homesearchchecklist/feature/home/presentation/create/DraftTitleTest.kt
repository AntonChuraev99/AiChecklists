package com.antonchuraev.homesearchchecklist.feature.home.presentation.create

import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.parser.SmartDateParserImpl
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

/** The words a date was read from leave the title; everything else stays. The real parser, Friday noon. */
class DraftTitleTest {

    private val now = Instant.parse("2026-12-25T12:00:00Z")
    private val parser = SmartDateParserImpl(
        object : AppLogger {
            override fun debug(tag: String, message: String) = Unit
            override fun info(tag: String, message: String) = Unit
            override fun warning(tag: String, message: String) = Unit
            override fun error(tag: String, message: String, throwable: Throwable?) = Unit
        },
    )

    private fun draft(text: String) = TaskDraft(text = text, parsedToken = parser.parse(text, now.toEpochMilliseconds(), TimeZone.UTC))
    private fun TaskDraft.title() = titleWithoutDate(parser, now, TimeZone.UTC)

    private fun check(vararg cases: Pair<String, String>) = cases.forEach { (typed, title) ->
        assertEquals(title, draft(typed).title(), typed)
    }

    @Test
    fun theDateLeavesTheTitle() = check(
        "Позвонить маме завтра в 9" to "Позвонить маме",
        "Позвонить маме завтра в 15" to "Позвонить маме",
        "Завтра в 9 позвонить маме" to "Позвонить маме",
        "Позвонить в 9 завтра" to "Позвонить",
        "Завтра позвонить маме в 9:30 и купить торт" to "Позвонить маме и купить торт",
        "Позвонить маме завтра в 9 утра" to "Позвонить маме",
        "Сдать отчёт в пятницу в 18:00" to "Сдать отчёт",
        "Торт на завтра" to "Торт",
        "Позвонить завтра вечером" to "Позвонить",
        "Позвонить в 15:00" to "Позвонить",
        "Достать пирог через 40 минут" to "Достать пирог",
        "Call Mum tomorrow at 9" to "Call Mum",
        "Call Mum tomorrow, then rest" to "Call Mum, then rest",
        "Call  Mum on Friday at 5pm" to "Call Mum",
        "Gym tomorrow morning" to "Gym",
        "Dinner tonight at 8" to "Dinner",
    )

    /** A date said twice is a small flaw, a lost word is not. */
    @Test
    fun aWordThatMeansMoreThanTheDateStays() = check(
        "Приготовить обед завтра" to "Приготовить обед",
        "Завтра обед с Ирой" to "Обед с Ирой",
        "Приготовить обед" to "Приготовить обед",
        "Report before Friday" to "Report before Friday",
        "Read today's news" to "Read today's news",
        "Buy sun cream" to "Buy sun cream",
        "Зайти в 2 магазина с мамой завтра" to "Зайти в 2 магазина с мамой",
        "Дежурство с 15:00 завтра" to "Дежурство с 15:00",
        "Завтра" to "Завтра",
        "Завтра в 9" to "Завтра в 9",
        "Buy milk" to "Buy milk",
    )

    @Test
    fun aDateThatIsNotFromTheTextLeavesItAlone() {
        val typed = "Позвонить маме завтра в 9"
        assertEquals(typed, draft(typed).withCustomReminder(null).title(), "dismissed")
        assertEquals(typed, draft(typed).withPreset(ItemCreateReminderPreset.ONE_HOUR, now, TimeZone.UTC).title(), "a chip")
        assertEquals(typed, TaskDraft(text = typed).title(), "not read yet")
        // The date was read before "в 15" was typed: the task gets nine o'clock, the words say otherwise.
        assertEquals("Завтра врач в 15", TaskDraft("Завтра врач в 15", parsedToken = draft("Завтра врач").parsedToken).title())
    }
}
