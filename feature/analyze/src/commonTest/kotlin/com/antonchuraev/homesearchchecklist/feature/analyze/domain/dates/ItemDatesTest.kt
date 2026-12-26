package com.antonchuraev.homesearchchecklist.feature.analyze.domain.dates

import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.RemoteConfigKeys
import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.RemoteConfigProvider
import com.antonchuraev.homesearchchecklist.feature.analyze.data.job.SilentAppLogger
import com.antonchuraev.homesearchchecklist.feature.analyze.presentation.preview.AnalyzeResultPreviewViewModelTest.ProjectsRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.parser.SmartDateParserImpl
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.reminder.ReminderCoordinator
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone

/** A Friday afternoon. */
internal val FRIDAY = Instant.parse("2026-12-25T14:20:00Z")
internal val TOMORROW_15 = millis("2026-12-26T15:00:00Z")

private fun millis(at: String) = Instant.parse(at).toEpochMilliseconds()

private fun reader(at: Instant = FRIDAY) = ItemDateReader(SmartDateParserImpl(SilentAppLogger), { at }, { TimeZone.UTC })

internal fun itemDatesOver(
    repo: ChecklistRepository,
    alarms: ChecklistReminderScheduler,
    limit: Long = 5,
    premium: Boolean = false,
) = ItemDates(
    reader = reader(),
    checklistRepository = repo,
    reminderCoordinator = ReminderCoordinator(repo, alarms, { FRIDAY }, { TimeZone.UTC }),
    remoteConfigProvider = object : RemoteConfigProvider {
        override suspend fun fetchAndActivate(): Boolean = true
        override fun getBoolean(key: String, defaultValue: Boolean): Boolean = defaultValue
        override fun getString(key: String, defaultValue: String): String = defaultValue
        override fun getLong(key: String, defaultValue: Long): Long =
            if (key == RemoteConfigKeys.MAX_RECURRING_REMINDERS_FREE) limit else defaultValue
    },
    isPremium = { premium },
    logger = SilentAppLogger,
)

internal class RecordingAlarms : ChecklistReminderScheduler {
    val at = mutableListOf<Long>()

    override fun scheduleItemReminder(checklistId: Long, fillId: Long, itemId: String, triggerAtMillis: Long) {
        at += triggerAtMillis
    }
    override fun scheduleItemRepeat(checklistId: Long, fillId: Long, itemId: String, triggerAtMillis: Long) {}
    override fun cancelItemReminder(checklistId: Long, fillId: Long, itemId: String) {}
    override fun cancelItemRepeat(checklistId: Long, fillId: Long, itemId: String) {}
    override fun scheduleReminder(checklistId: Long, triggerAtMillis: Long) {}
    override fun cancelReminder(checklistId: Long) {}
    override suspend fun rescheduleAllActiveReminders() {}
    override fun scheduleRepeat(checklistId: Long, triggerAtMillis: Long) {}
    override fun cancelRepeat(checklistId: Long) {}
    override suspend fun rescheduleAllActiveRepeats() {}
}

class ItemDatesTest {

    // ── reading ────────────────────────────────────────────────────────────────

    @Test
    fun aDateThatIsClearlyADate_leavesTheTitle() {
        mapOf(
            "Dentist tomorrow at 15:00" to FoundItemDate("Dentist", TOMORROW_15),
            "Стоматолог завтра в 15:00" to FoundItemDate("Стоматолог", TOMORROW_15),
            "Pay the rent by the 15th" to FoundItemDate("Pay the rent", millis("2027-01-15T09:00:00Z")),
            "Оплатить свет к 15-му" to FoundItemDate("Оплатить свет", millis("2027-01-15T09:00:00Z")),
            "Pay for electricity before the 15th" to
                FoundItemDate("Pay for electricity before the 15th", millis("2027-01-15T09:00:00Z")),
            "Оплатить свет до 15-го" to FoundItemDate("Оплатить свет до 15-го", millis("2027-01-15T09:00:00Z")),
        ).forEach { (text, expected) -> assertEquals(expected, reader().read(text), text) }
    }

    @Test
    fun wordsThatOnlyMentionADay_stayWords() {
        listOf(
            "Milk",
            "",
            "Prepare the Friday meeting slides",
            "Every day take vitamins",
            "9:00 breakfast",
            "Bus number 15",
            "Read chapters 1 to 15",
        ).forEach { assertNull(reader().read(it), it) }
    }

    /** Every form a note or the AI writes a date in; the words of a deadline stay in the title. */
    @Test
    fun aDayWithItsMonth_isADate() {
        val jan15 = millis("2027-01-15T09:00:00Z")
        mapOf(
            "Оплатить до 15 января" to FoundItemDate("Оплатить до 15 января", jan15),
            "Стоматолог 15 января" to FoundItemDate("Стоматолог", jan15),
            "Стоматолог, 15 янв" to FoundItemDate("Стоматолог", jan15),
            "Сдать отчёт к 15 янв." to FoundItemDate("Сдать отчёт", jan15),
            "Dentist Jan 15" to FoundItemDate("Dentist", jan15),
            "Dentist 15 Jan" to FoundItemDate("Dentist", jan15),
            "Pay the rent by January 15th" to FoundItemDate("Pay the rent", jan15),
            "Pay the rent before 15 January" to FoundItemDate("Pay the rent before 15 January", jan15),
            "Pay the rent by the 15th of January" to FoundItemDate("Pay the rent", jan15),
            "Поздравить Иру 31 декабря" to FoundItemDate("Поздравить Иру", millis("2026-12-31T09:00:00Z")),
        ).forEach { (text, expected) -> assertEquals(expected, reader().read(text), text) }
    }

    @Test
    fun aMonthThatIsNotADueDate_staysInTheText() {
        listOf(
            "встреча 15 января Иванова",
            "Встреча с 10 по 15 января",
            "Отчёт за 15 января",
            "Дежурство 10 и 15 января",
            "Дежурство 10, 15 января",
            "Photos from Jan 15",
            "15 января",
            // Ten days ago: a late task, not one for next December.
            "Оплатить до 15 декабря",
            "Dentist 31 February",
            "Dentist 45 January",
        ).forEach { assertNull(reader().read(it), it) }
        // This morning's nine has passed.
        assertNull(reader().read("Pay by Dec 25"))
    }

    /** From a day to a day is a stretch of time, not a deadline. */
    @Test
    fun aRange_keepsItsWordsAndHasNoDate() {
        listOf("-", "–", "—").forEach { dash ->
            listOf(
                "Отпуск 5 $dash 10 января",
                "Отпуск 5$dash 10 января",
                "Отпуск 5${dash}10 января",
                "Отпуск 5 января $dash 10 января",
                "Отпуск 5-го $dash 10-го января",
                "Conference Jan 5 $dash Jan 10",
                "Conference 5th $dash 10th January",
                "Conference Monday $dash Tuesday",
            ).forEach { assertNull(reader().read(it), it) }
            val jan15 = millis("2027-01-15T09:00:00Z")
            assertEquals(FoundItemDate("Отчёт", jan15), reader().read("Отчёт $dash 15 января"))
            assertEquals(FoundItemDate("Report", jan15), reader().read("Report $dash Jan 15"))
        }
    }

    @Test
    fun aDayOfMonth_isTheNextOneThatExists() {
        assertEquals(millis("2027-01-31T09:00:00Z"), reader(Instant.parse("2027-01-31T08:00:00Z")).read("Rent by the 31st")?.dueAt)
        assertEquals(millis("2027-03-31T09:00:00Z"), reader(Instant.parse("2027-01-31T10:00:00Z")).read("Rent by the 31st")?.dueAt)
        assertNull(reader().read("Rent by the 32nd"))
    }

    // ── setting ────────────────────────────────────────────────────────────────

    private fun list(vararg texts: String) = Checklist(id = 7L, name = "List", items = texts.map { ChecklistItem(text = it) })

    private val threeDates = list("Dentist tomorrow at 15:00", "Milk", "Gym tomorrow at 15:00", "Taxi tomorrow at 15:00")

    @Test
    fun allFit_titlesAndRemindersChangeTogether_inBothHalves() = runTest {
        val repo = ProjectsRepository(threeDates)
        val alarms = RecordingAlarms()

        assertEquals(3, itemDatesOver(repo, alarms).apply(7L))

        assertEquals(listOf("Dentist", "Milk", "Gym", "Taxi"), repo.template.items.map { it.text })
        assertEquals(listOf("Dentist", "Milk", "Gym", "Taxi"), repo.fill.items.map { it.text })
        assertEquals(listOf(TOMORROW_15, null, TOMORROW_15, TOMORROW_15), repo.fill.items.map { it.reminderAt })
        assertEquals(3, alarms.at.size)
    }

    /** Two different served limits: a number written in the code would pass one of them. */
    @Test
    fun overTheServedLimit_theRestKeepTheirWords_andItIsSaid() = runTest {
        listOf(3L to 2, 9L to 8).forEach { (limit, active) ->
            val repo = ProjectsRepository(threeDates).apply { activeReminders = active }
            val alarms = RecordingAlarms()
            val dates = itemDatesOver(repo, alarms, limit)

            assertEquals(1, dates.apply(7L), "limit $limit")

            assertEquals(listOf("Dentist", "Milk", "Gym tomorrow at 15:00", "Taxi tomorrow at 15:00"), repo.fill.items.map { it.text })
            assertEquals(1, alarms.at.size)
            val said = DatesLeftInText(count = 2, limit = limit.toInt())
            assertEquals(said, dates.leftInText.value)
            dates.onLeftInTextShown(said)
            assertNull(dates.leftInText.value)
        }
    }

    @Test
    fun premium_hasNoLimit() = runTest {
        val repo = ProjectsRepository(threeDates).apply { activeReminders = 50 }

        assertEquals(3, itemDatesOver(repo, RecordingAlarms(), limit = 1, premium = true).apply(7L))
    }

    @Test
    fun theWriteFails_theListStaysWhole_andNothingRings() = runTest {
        val repo = ProjectsRepository(threeDates).apply { failOnReorder = true }
        val alarms = RecordingAlarms()

        assertEquals(0, itemDatesOver(repo, alarms).apply(7L))

        assertEquals(threeDates, repo.template)
        assertEquals(emptyList(), alarms.at)
    }
}
