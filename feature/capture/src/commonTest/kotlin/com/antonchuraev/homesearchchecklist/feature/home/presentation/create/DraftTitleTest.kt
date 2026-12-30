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

    @Test
    fun aDayWithItsMonthLeavesTheTitle() {
        check(
            "Зарядка 1 января в 10:00" to "Зарядка",
            "Зарядка в 10:00 1 января" to "Зарядка",
            "Workout January 1 at 10am" to "Workout",
            "Отпуск 5 – 10 января" to "Отпуск 5 – 10 января",
            "Купить 2 билета" to "Купить 2 билета",
        )
        val typed = draft("Зарядка 1 января в 10:00")
        assertEquals(Instant.parse("2027-01-01T10:00:00Z").toEpochMilliseconds(), typed.resolveReminderAtNow(now, TimeZone.UTC))
        // Over the chip of the screen's own day as well.
        val onMyDay = dayScreenDraft(now, TimeZone.UTC).copy(text = typed.text, parsedToken = typed.parsedToken)
        assertEquals(Instant.parse("2027-01-01T10:00:00Z").toEpochMilliseconds(), onMyDay.resolveReminderAtNow(now, TimeZone.UTC))
        assertEquals("Зарядка", onMyDay.title())
    }

    /** The chip a screen put there gives way to the words; a chip the person tapped does not. */
    @Test
    fun aDateTypedOverTheScreensOwnChipWins() {
        val text = "Выпить таблетку сегодня в 17:36"
        val token = parser.parse(text, now.toEpochMilliseconds(), TimeZone.UTC)
        val typedAt = Instant.parse("2026-12-25T17:36:00Z").toEpochMilliseconds()

        val screens = dayScreenDraft(now, TimeZone.UTC).copy(text = text, parsedToken = token)
        assertEquals(typedAt, screens.resolveReminderAtNow(now, TimeZone.UTC))
        assertEquals("Выпить таблетку", screens.title())
        // The words erased: the screen's chip is back.
        assertEquals(
            dayScreenDraft(now, TimeZone.UTC).reminderAt,
            screens.copy(text = "Выпить таблетку", parsedToken = null).resolveReminderAtNow(now, TimeZone.UTC),
        )

        val seeded = TaskDraft(text = text, parsedToken = token).seededFor(CaptureDay.Tomorrow, now, TimeZone.UTC)
        assertEquals(typedAt, seeded.resolveReminderAtNow(now, TimeZone.UTC))

        val tapped = TaskDraft(text = text, parsedToken = token)
            .withPreset(ItemCreateReminderPreset.TOMORROW_MORNING, now, TimeZone.UTC)
        assertEquals(tapped.reminderAt, tapped.resolveReminderAtNow(now, TimeZone.UTC))
        assertEquals(text, tapped.title())
    }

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

    /** The date names something: what is left without it is another task. */
    @Test
    fun aDateFollowedByAWordStays() = check(
        "Buy tickets for Friday concert" to "Buy tickets for Friday concert",
        "Prepare Friday meeting" to "Prepare Friday meeting",
        "Prepare Friday morning meeting" to "Prepare Friday morning meeting",
        "Buy tickets for Friday 8pm concert" to "Buy tickets for Friday 8pm concert",
        "Send weekly report" to "Send weekly report",
        "Friday concert tickets" to "Friday concert tickets",
        "Pack for tomorrow trip" to "Pack for tomorrow trip",
        "Book 9:30 train tomorrow" to "Book 9:30 train",
        "Book 9:30 train" to "Book 9:30 train",
        "Swim on Friday and Saturday" to "Swim on Friday and Saturday",
        "Swim Friday & Saturday" to "Swim Friday & Saturday",
        "Move the meeting to Friday" to "Move the meeting to Friday",
        "Summary of Friday" to "Summary of Friday",
        "Buy gifts for Black Friday" to "Buy gifts for Black Friday",
        "Подготовить пятничный отчёт" to "Подготовить пятничный отчёт",
        "Отчёт за пятницу" to "Отчёт за пятницу",
        "Билеты на завтрашний концерт" to "Билеты на завтрашний концерт",
        "Билеты на пятницу вечер" to "Билеты на пятницу вечер",
        "Купить билеты на завтра маме" to "Купить билеты на завтра маме",
        "Доклад про завтра" to "Доклад про завтра",
        "शुक्रवार की मीटिंग की तैयारी" to "शुक्रवार की मीटिंग की तैयारी",
        "Friday को मीटिंग" to "Friday को मीटिंग",
    )

    @Test
    fun aDateThatClosesOrOpensTheTaskLeavesIt() = check(
        "Tomorrow call Mum" to "Call Mum",
        "Tomorrow at 9 call Mum" to "Call Mum",
        "On Friday call Mum" to "Call Mum",
        "В пятницу сдать отчёт" to "Сдать отчёт",
        "Через 2 часа позвонить маме" to "Позвонить маме",
        "Finish the slides by this Friday" to "Finish the slides",
        "Call Mum on Friday, bring a cake" to "Call Mum, bring a cake",
        "Call Mum (tomorrow)" to "Call Mum (tomorrow)",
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
