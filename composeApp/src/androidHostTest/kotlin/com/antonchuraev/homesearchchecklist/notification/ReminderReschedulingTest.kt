package com.antonchuraev.homesearchchecklist.notification

import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.antonchuraev.homesearchchecklist.MainActivity
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistRepeatInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ItemReminderInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatEndCondition
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.usecase.RecoverRecurringRemindersUseCase
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.lang.reflect.Proxy
import java.time.Duration
import java.util.TimeZone
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** A repeat whose time passed while it had no alarm goes on: what a start of the process does, and the receiver beside it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class ReminderReschedulingTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    private val notifications = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val errors = CopyOnWriteArrayList<String>()
    private val receiver = ReminderReceiver()

    // The real clock: the code under test reads it.
    private val now = System.currentTimeMillis()

    // The tables.
    @Volatile private var fill = ChecklistFill(id = 11L, checklistId = 1L, name = "Home", items = emptyList(), createdAt = 0L, isDefault = true)
    @Volatile private var list = Checklist(id = 1L, name = "Home", items = emptyList())
    @Volatile private var writes = 0

    /** What the user does right after the start has read all the reminders. */
    private var meanwhile: () -> Unit = {}

    private val repository = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(ChecklistRepository::class.java)) { _, method, args ->
        when (method.name) {
            "getActiveReminders" -> emptyList<Any>()
            "reopenDoneRepeats" -> false
            "getActiveRepeatSchedules" -> repeats { it > System.currentTimeMillis() }
            "getPastDueRepeatSchedules" -> repeats { it <= args[0] as Long }
            "advanceRepeatSchedule" -> { list = list.copy(repeatNextAt = args[1] as Long, repeatOccurrenceCount = args[2] as Int); writes++; Unit }
            "clearFinishedRepeatSchedule" -> { list = list.copy(repeatRule = null, repeatNextAt = null); writes++; Unit }
            "getChecklistById" -> list
            "getDefaultFillOneShot", "getFillById" -> fill
            "updateFillLocalOnlyFromAlarm" -> { fill = args[0] as ChecklistFill; writes++; Unit }
            "updateItemLocalOnlyFromAlarm" -> changeItem(args[1] as String, args[2])
            // As ChecklistRepositoryImpl picks them.
            "getAllItemRemindersForRescheduling" -> fill.items.filter { it.hasActiveReminder && it.alarmEnabled && !it.checked }.map {
                ItemReminderInfo(1L, 11L, it.id, it.reminderAt, it.repeatRule, it.repeatNextAt, it.repeatOccurrenceCount)
            }.also { meanwhile(); meanwhile = {} }
            else -> error("ChecklistRepository.${method.name}")
        }
    } as ChecklistRepository
    private val scheduler = ReminderScheduler(context, repository)

    @Suppress("UNCHECKED_CAST")
    private fun changeItem(id: String, change: Any?): ChecklistFillItem? {
        val old = fill.items.find { it.id == id } ?: return null
        val new = (change as (ChecklistFillItem) -> ChecklistFillItem)(old)
        if (new != old) { fill = fill.copy(items = fill.items.map { if (it.id == id) new else it }); writes++ }
        return new
    }

    private fun repeats(due: (Long) -> Boolean) =
        listOfNotNull(list.repeatNextAt?.takeIf { list.repeatRule != null && due(it) }?.let { ChecklistRepeatInfo(1L, "Home", it, list.repeatRule, list.repeatOccurrenceCount) })

    @Before
    fun setUp() {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        startKoin {
            modules(
                module {
                    single<ChecklistRepository> { repository }
                    single<ChecklistReminderScheduler> { scheduler }
                    single { RecoverRecurringRemindersUseCase(get(), get()) }
                    single<AppLogger> { Logger() }
                },
            )
        }
        ReminderReceiver.createNotificationChannel(context)
        // The notification opens it.
        Shadows.shadowOf(context.packageManager).addActivityIfNotPresent(ComponentName(context, MainActivity::class.java))
        Shadows.shadowOf(context as Application).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val filter = IntentFilter(ReminderReceiver.ACTION_ITEM_REPEAT_FIRE).apply { addAction(ReminderReceiver.ACTION_REPEAT_FIRE) }
        context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
    }

    @After
    fun tearDown() {
        context.unregisterReceiver(receiver)
        stopKoin()
    }

    private fun start() = runBlocking { rescheduleAllReminders(GlobalContext.get()); assertEquals(emptyList(), errors) }

    @Test
    fun aPassedRepeatMovesToItsFirstOccurrenceAhead() {
        // Yesterday's, the day's before and today's have all been missed.
        val item = task("Gym").withRepeatRule(DAILY, 0, now - 2 * DAY - HOUR)
        fill = fill.copy(items = listOf(task("Milk"), item))
        start()
        assertEquals(listOf(null, now + DAY - HOUR), fill.items.map { it.repeatNextAt })
        assertEquals(1, fill.items[1].repeatOccurrenceCount)
        assertEquals(listOf(now + DAY - HOUR), alarms())

        // It is ahead now: the next starts write nothing.
        start()
        assertEquals(1, writes)
        assertEquals(listOf(now + DAY - HOUR), alarms())
    }

    @Test
    fun aSeriesWithNothingLeftIsNotSet() {
        val byCount = DAILY.copy(endCondition = RepeatEndCondition.AfterCount(1))
        val byDate = DAILY.copy(endCondition = RepeatEndCondition.UntilDate(now + HOUR))
        fill = fill.copy(items = listOf(byCount, byDate).map { task("Pills").withRepeatRule(it, 0, now - 2 * HOUR) })
        start()
        assertEquals(emptyList(), alarms())
        // Plain tasks of that day.
        assertEquals(listOf(null, null), fill.items.map { it.repeatRule })
        assertEquals(listOf(now - 2 * HOUR, now - 2 * HOUR), fill.items.map { it.reminderAt })
    }

    @Test
    fun nothingElseThatHasPassedIsTouched() {
        val passed = task("Gym").withRepeatRule(DAILY, 0, now - 2 * HOUR)
        val items = listOf(task("Rent").withReminderAt(now - DAY), passed.withChecked(true, now - HOUR), passed.withAlarmEnabled(false))
        fill = fill.copy(items = items)
        start()
        assertEquals(items, fill.items)
        assertEquals(0, writes)
        assertEquals(emptyList(), alarms())
    }

    @Test
    fun whatTheUserDoesMeanwhileStays() {
        val gym = task("Gym").withRepeatRule(DAILY, 0, now - 2 * HOUR)
        val run = task("Run").withRepeatRule(DAILY, 0, now - 2 * HOUR)
        val milk = task("Milk")
        fill = fill.copy(items = listOf(gym, run, milk))
        meanwhile = { fill = fill.copy(items = listOf(gym, run.withChecked(true, now), milk.withChecked(true, now), task("Bread"))) }
        start()
        assertEquals(listOf("Gym" to false, "Run" to true, "Milk" to true, "Bread" to false), fill.items.map { it.text to it.checked })
        assertEquals(listOf(now + DAY - 2 * HOUR, now - 2 * HOUR, null, null), fill.items.map { it.repeatNextAt })
        assertEquals(listOf(now + DAY - 2 * HOUR), alarms())
    }

    /** The process may have been started for this very alarm, or an inexact one is late: the start leaves the ring to it. */
    @Test
    fun anAlarmThatStillWaitsRingsOnceAndMovesOnce() {
        val due = now - 5 * MINUTE
        val item = task("Gym").withRepeatRule(DAILY, 0, due)
        fill = fill.copy(items = listOf(item))
        scheduler.scheduleItemRepeat(1L, 11L, item.id, due)
        start()
        assertEquals(due, fill.items.single().repeatNextAt)
        assertEquals(listOf(due), alarms())

        val ring = Intent(ReminderReceiver.ACTION_ITEM_REPEAT_FIRE).putExtra(ReminderReceiver.EXTRA_CHECKLIST_ID, 1L)
            .putExtra(ReminderReceiver.EXTRA_FILL_ID, 11L).putExtra(ReminderReceiver.EXTRA_ITEM_ID, item.id)
        ringsOnce(ring) { fill.items.single().run { repeatNextAt to repeatOccurrenceCount } }
    }

    @Test
    fun aListsPassedRepeatMovesOnToo() {
        list = list.copy(repeatRule = DAILY, repeatNextAt = now - 2 * HOUR)
        start()
        assertEquals(now + DAY - 2 * HOUR, list.repeatNextAt)
        assertEquals(1, list.repeatOccurrenceCount)
        assertEquals(listOf(now + DAY - 2 * HOUR), alarms())
    }

    @Test
    fun aListsAlarmThatStillWaitsRingsOnceAndMovesOnce() {
        val due = now - 5 * MINUTE
        list = list.copy(repeatRule = DAILY, repeatNextAt = due)
        scheduler.scheduleRepeat(1L, due)
        start()
        assertEquals(due, list.repeatNextAt)
        assertEquals(listOf(due), alarms())
        ringsOnce(Intent(ReminderReceiver.ACTION_REPEAT_FIRE).putExtra(ReminderReceiver.EXTRA_CHECKLIST_ID, 1L)) { list.repeatNextAt to list.repeatOccurrenceCount }
    }

    /** Another device has moved the repeat, and the sync that brought the new date sets no alarm: the old one still comes. */
    @Test
    fun anAlarmOfAnOldDateIsSetToTheNewOne() {
        val movedTo = now + 11 * HOUR
        val item = task("Gym").withRepeatRule(DAILY, 0, movedTo)
        fill = fill.copy(items = listOf(item))
        scheduler.scheduleItemRepeat(1L, 11L, item.id, now)
        sendItemRepeat(item)
        assertEquals(listOf(movedTo), alarms())
        assertEquals(movedTo to 0, fill.items.single().run { repeatNextAt to repeatOccurrenceCount })
        assertEquals(0, notifications.activeNotifications.size)
        assertEquals(0, writes)
    }

    /** That device has turned the sound off too. */
    @Test
    fun anAlarmOfAnOldDateIsNotSetForAMutedItem() {
        val item = task("Gym").withRepeatRule(DAILY, 0, now + 11 * HOUR).withAlarmEnabled(false)
        fill = fill.copy(items = listOf(item))
        sendItemRepeat(item)
        assertEquals(emptyList(), alarms())
        assertEquals(0, notifications.activeNotifications.size)
    }

    @Test
    fun aListsAlarmOfAnOldDateIsSetToTheNewOne() {
        val movedTo = now + 11 * HOUR
        list = list.copy(repeatRule = DAILY, repeatNextAt = movedTo)
        scheduler.scheduleRepeat(1L, now)
        context.sendBroadcast(Intent(ReminderReceiver.ACTION_REPEAT_FIRE).putExtra(ReminderReceiver.EXTRA_CHECKLIST_ID, 1L))
        settle()
        assertEquals(listOf(movedTo), alarms())
        assertEquals(movedTo to 0, list.repeatNextAt to list.repeatOccurrenceCount)
        assertEquals(0, notifications.activeNotifications.size)
        assertEquals(0, writes)
    }

    private fun sendItemRepeat(item: ChecklistFillItem) {
        context.sendBroadcast(
            Intent(ReminderReceiver.ACTION_ITEM_REPEAT_FIRE).putExtra(ReminderReceiver.EXTRA_CHECKLIST_ID, 1L)
                .putExtra(ReminderReceiver.EXTRA_FILL_ID, 11L).putExtra(ReminderReceiver.EXTRA_ITEM_ID, item.id),
        )
        settle()
    }

    /** The start sets a waiting alarm again, so one that is already on its way comes twice. */
    private fun ringsOnce(ring: Intent, stored: () -> Pair<Long?, Int>) {
        val moved = now + DAY - 5 * MINUTE to 1
        context.sendBroadcast(ring)
        settle()
        assertEquals(moved, stored())
        assertEquals(1, notifications.activeNotifications.size)
        notifications.cancelAll()

        start()
        context.sendBroadcast(ring)
        settle()
        assertEquals(moved, stored())
        assertEquals(0, notifications.activeNotifications.size)
        assertEquals(listOf(moved.first), alarms())
        assertNull(errors.firstOrNull())
    }

    /** The receiver works on another thread, and in the second run there is nothing to wait for. */
    private fun settle() = repeat(20) {
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(10))
        Thread.sleep(50)
    }

    private fun alarms(): List<Long> = Shadows.shadowOf(alarmManager).scheduledAlarms.map { it.triggerAtMs }.sorted()

    private fun task(text: String) = ChecklistFillItem(text = text, checked = false)

    private inner class Logger : AppLogger {
        override fun debug(tag: String, message: String) = Unit
        override fun info(tag: String, message: String) = Unit
        override fun warning(tag: String, message: String) = Unit
        override fun error(tag: String, message: String, throwable: Throwable?) {
            errors += "$tag: $message"
        }
    }

    private companion object {
        const val MINUTE = 60_000L
        const val HOUR = 60 * MINUTE
        const val DAY = 24 * HOUR
        val DAILY = ReminderRepeatRule(RepeatType.DAILY)
    }
}
