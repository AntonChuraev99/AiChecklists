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
import com.antonchuraev.homesearchchecklist.core.datastore.api.ReminderChannel
import com.antonchuraev.homesearchchecklist.core.datastore.api.ReminderDeliveryPrefsRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistDao
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistEntity
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistFillDao
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistFillEntity
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistTransactionRunner
import com.antonchuraev.homesearchchecklist.feature.checklist.data.repository.ChecklistRepositoryImpl
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistNodeType
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistReminderInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistRepeatInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.usecase.RecoverRecurringRemindersUseCase
import com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet.ItemCheckWriter
import com.antonchuraev.homesearchchecklist.widget.data.WidgetRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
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
import java.lang.reflect.Method
import java.lang.reflect.Proxy
import java.time.Duration
import java.time.ZoneOffset
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** A sync writes dates straight into the tables and knows no alarms: these must follow it, and an old alarm must do no harm. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class RemindersAfterSyncTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val notifications = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    private val errors = CopyOnWriteArrayList<String>()
    private val receiver = ReminderReceiver()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // The real clock: the code under test reads it.
    private val now = System.currentTimeMillis()

    // The tables; as in Room, any write to one makes its queries emit again, whether their rows changed or not.
    private val lists = ConcurrentHashMap(mapOf(LIST to ChecklistEntity(id = LIST, name = "Home", items = emptyList())))
    private val rows = ConcurrentHashMap<Long, ChecklistFillEntity>()
    private val listWrites = MutableStateFlow(0)
    private val rowWrites = MutableStateFlow(0)

    /** What happens, once, right after the list or the fills have been read, or while the way of delivery is looked up. */
    private val afterListRead = AtomicReference<(() -> Unit)?>()
    private val afterFillsRead = AtomicReference<(() -> Unit)?>()
    private val beforeNotify = AtomicReference<(() -> Unit)?>()
    private fun AtomicReference<(() -> Unit)?>.run() = getAndSet(null)?.invoke()

    private val checklistDao = proxy<ChecklistDao> { method, args ->
        val active = lists.values.filterNot { it.isDeleted }
        when (method.name) {
            "observeChecklistById" -> listWrites.map { lists[args[0]] }
            "getById" -> active.find { it.id == args[0] }.also { afterListRead.run() }
            "getAllActive" -> active
            "getDeletedIds" -> lists.values.filter { it.isDeleted }.map { it.id }
            "getActiveReminders" -> active.filter { (it.reminderAt ?: 0L) > args[0] as Long }.map { ChecklistReminderInfo(it.id, it.name, it.reminderAt!!) }
            "getActiveRepeatSchedules" -> active.repeats { it > args[0] as Long }
            "getPastDueRepeatSchedules" -> active.repeats { it <= args[0] as Long }
            "updateReminder" -> write(args[0]) { it.copy(reminderAt = args[1] as Long?) }
            "advanceRepeatSchedule" -> write(args[0]) { it.copy(repeatNextAt = args[1] as Long?, repeatOccurrenceCount = args[2] as Int) }
            "clearRepeatSchedule" -> write(args[0]) { it.copy(repeatRule = null, repeatNextAt = null) }
            "touchForSync" -> write(args[0]) { it }
            // Fields of the repository; nobody collects them here.
            "observeChecklistRows", "observeProjectRows", "observeWeeklyChecklistCount" -> emptyFlow<Any>()
            else -> error("ChecklistDao.${method.name}")
        }
    }
    private val fillDao = proxy<ChecklistFillDao> { method, args ->
        when (method.name) {
            "observeFillsByChecklistId" -> rowWrites.map { rows.values.filter { it.checklistId == args[0] } }
            "getById" -> rows[args[0]]
            "getAllDefaultFills" -> rows.values.filter { it.isDefault }.also { afterFillsRead.run() }
            "getAllLiveFills" -> rows.values.filterNot { it.isDeleted }.also { afterFillsRead.run() }
            "getDefaultFillByChecklistId" -> rows.values.find { it.checklistId == args[0] && it.isDefault }
            "deleteById" -> { rows.remove(args[0]); rowWrites.value++; Unit }
            "insert" -> (args[0] as ChecklistFillEntity).let { rows[it.id] = it; rowWrites.value++; it.id }
            else -> error("ChecklistFillDao.${method.name}")
        }
    }
    private val repository = ChecklistRepositoryImpl(checklistDao, fillDao, proxy { _, _ -> Unit }, proxy { _, _ -> Unit }, ChecklistTransactionRunner { it() }, Logger())
    private val scheduler = ReminderScheduler(context, repository)
    private val widgets = WidgetRepository(checklistDao, fillDao, scheduler)

    private fun write(id: Any?, change: (ChecklistEntity) -> ChecklistEntity) {
        lists.computeIfPresent(id as Long) { _, list -> change(list) }
        listWrites.value++
    }

    private fun List<ChecklistEntity>.repeats(due: (Long) -> Boolean) =
        filter { list -> list.repeatRule != null && list.repeatNextAt?.let(due) == true }.map { ChecklistRepeatInfo(it.id, it.name, it.repeatNextAt!!, it.repeatRule, it.repeatOccurrenceCount) }

    @Before
    fun setUp() {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        startKoin {
            modules(
                module {
                    single<ChecklistDao> { checklistDao }
                    single<ChecklistFillDao> { fillDao }
                    single<ChecklistRepository> { repository }
                    single<ChecklistReminderScheduler> { scheduler }
                    single { RecoverRecurringRemindersUseCase(get(), get()) }
                    single<AppLogger> { Logger() }
                    single<ReminderDeliveryPrefsRepository> { proxy { _, _ -> beforeNotify.run(); ReminderChannel.Push } }
                },
            )
        }
        ReminderReceiver.createNotificationChannel(context)
        // The notification opens it.
        Shadows.shadowOf(context.packageManager).addActivityIfNotPresent(ComponentName(context, MainActivity::class.java))
        Shadows.shadowOf(context as Application).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        context.registerReceiver(receiver, IntentFilter().apply { ACTIONS.forEach(::addAction) }, Context.RECEIVER_NOT_EXPORTED)
    }

    @After
    fun tearDown() {
        scope.cancel()
        context.unregisterReceiver(receiver)
        stopKoin()
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        assertEquals(emptyList(), errors)
    }

    // ─── The alarms follow the tables ───

    @Test
    fun aDateMovedOnAnotherDeviceMovesItsAlarm() {
        val dentist = task("Dentist").withReminderAt(now + 3 * HOUR)
        val gym = task("Gym").withRepeatRule(DAILY, 0, now + 4 * HOUR)
        syncItems(dentist, gym)
        syncList { it.copy(reminderAt = now + 5 * HOUR, repeatRule = DAILY, repeatNextAt = now + 6 * HOUR) }
        follow()
        assertEquals(listOf(3, 4, 5, 6).map { now + it * HOUR }, alarms())

        // Two to an earlier hour, two to a later one.
        syncItems(dentist.withReminderAt(now + HOUR), gym.withRepeatRule(DAILY, 0, now + 9 * HOUR))
        syncList { it.copy(reminderAt = now + 2 * HOUR, repeatNextAt = now + 10 * HOUR) }
        settle()
        assertEquals(listOf(1, 2, 9, 10).map { now + it * HOUR }, alarms())
    }

    @Test
    fun whatIsRemovedOrDoneOnAnotherDeviceHasNoAlarm() {
        val dentist = task("Dentist").withReminderAt(now + 3 * HOUR)
        val gym = task("Gym").withRepeatRule(DAILY, 0, now + 4 * HOUR)
        syncItems(dentist, gym)
        syncList { it.copy(reminderAt = now + 5 * HOUR, repeatRule = DAILY, repeatNextAt = now + 6 * HOUR) }
        follow()

        syncItems(dentist.withChecked(true, now), gym.withReminderCleared())
        syncList { it.copy(reminderAt = null, repeatRule = null, repeatNextAt = null) }
        settle()
        assertEquals(emptyList(), alarms())

        syncItems(dentist, gym)
        settle()
        assertEquals(listOf(3, 4).map { now + it * HOUR }, alarms())

        syncList { it.copy(isDeleted = true) }
        settle()
        assertEquals(emptyList(), alarms())
    }

    /** The start sets what is there already; what comes later only [followReminders] can set. */
    @Test
    fun tasksOfAnAdditionalFillHaveTheirAlarmsToo() {
        val passport = task("Passport").withReminderAt(now + 3 * HOUR)
        syncOtherFill(passport)
        follow()
        assertEquals(listOf(now + 3 * HOUR), alarms(), "after the start")

        val tickets = task("Tickets").withRepeatRule(DAILY, 0, now + 4 * HOUR)
        syncOtherFill(passport.withReminderAt(now + HOUR), tickets)
        settle()
        assertEquals(listOf(1, 4).map { now + it * HOUR }, alarms(), "moved and added")
    }

    @Test
    fun aDeletedAdditionalFillHasNoAlarms() {
        syncOtherFill(task("Passport").withReminderAt(now + 3 * HOUR), task("Tickets").withRepeatRule(DAILY, 0, now + 4 * HOUR))
        follow()
        assertEquals(listOf(3, 4).map { now + it * HOUR }, alarms())

        runBlocking { repository.deleteFill(checkNotNull(repository.getFillById(OTHER_FILL))) }
        settle()
        assertEquals(emptyList(), alarms())
    }

    /** A device without alarms (the web) sends the occurrence that has passed: here it has rung, or it is too late for it. */
    @Test
    fun aRepeatThatComesBackWithAPassedDateMovesOnInSilence() {
        val gym = task("Gym").withRepeatRule(DAILY, 0, now + 4 * HOUR)
        syncItems(gym)
        syncList { it.copy(repeatRule = DAILY, repeatNextAt = now + 6 * HOUR) }
        follow()

        syncItems(gym.withRepeatRule(DAILY, 0, now - 2 * HOUR))
        syncList { it.copy(repeatNextAt = now - 3 * HOUR) }
        settle()
        assertEquals(now + DAY - 2 * HOUR, items().single().repeatNextAt)
        assertEquals(now + DAY - 3 * HOUR, lists.getValue(LIST).repeatNextAt)
        assertEquals(listOf(now + DAY - 3 * HOUR, now + DAY - 2 * HOUR), alarms())
        assertEquals(0, notifications.activeNotifications.size)
    }

    /** Android may put off an inexact alarm: nothing that is written meanwhile takes it away. */
    @Test
    fun aLateAlarmIsLeftToRing() {
        val due = now - 5 * MINUTE
        val gym = task("Gym").withRepeatRule(DAILY, 0, due)
        syncItems(gym, task("Milk"))
        scheduler.scheduleItemRepeat(LIST, FILL, gym.id, due)
        follow()
        syncItems(gym, task("Milk").withChecked(true, now), task("Bread"))
        settle()
        assertEquals(listOf(due), alarms())
        assertEquals(due, items().first().repeatNextAt)
    }

    /** The start of the process has just read the old date; an app function writes the new one and sets its alarm. */
    @Test
    fun aDateMovedDuringTheStartIsNotSetBack() {
        val dentist = task("Dentist").withReminderAt(now + 3 * HOUR)
        syncItems(dentist)
        follow {
            afterFillsRead.set {
                syncItems(dentist.withReminderAt(now + HOUR))
                scheduler.scheduleItemReminder(LIST, FILL, dentist.id, now + HOUR)
            }
        }
        assertEquals(listOf(now + HOUR), alarms())
    }

    @Test
    fun aNewRoundKeepsTheRepeatOfADoneTaskAndSetsIt() {
        val gym = task("Gym").withRepeatRule(DAILY, 0, now + 4 * HOUR).withChecked(true, now)
        val milk = task("Milk").withReminderAt(now - HOUR).withChecked(true, now)
        syncItems(gym, milk)
        syncList { it.copy(repeatRule = DAILY.copy(resetChecks = true), repeatNextAt = now - 1_000L) }
        scheduler.scheduleRepeat(LIST, now - 1_000L)
        follow()
        ring(ReminderReceiver.ACTION_REPEAT_FIRE)
        assertEquals(listOf(false, false), items().map { it.checked })
        assertEquals(listOf(now + 4 * HOUR, null), items().map { it.repeatNextAt ?: it.reminderAt })
        assertEquals(listOf(now + 4 * HOUR, now - 1_000L + DAY), alarms())
    }

    // ─── A repeating task comes back after its tick ───

    /** "Tablets, every day", ticked yesterday through the write of the screens; the app was not opened since. */
    @Test
    fun aRepeatTickedYesterdayIsOpenTodayAndRings() {
        itIsTwoInTheNight()
        val tablets = task("Tablets").withRepeatRule(DAILY, 0, now - DAY + HOUR)
        syncItems(tablets)
        tickInTheApp(tablets, at = yesterday)
        assertEquals(listOf(true), items().map { it.checked }, "done for the rest of its day")
        assertEquals(listOf(now + HOUR), alarms(), "the next one is set by the tick")

        follow()
        assertEquals(listOf(false), items().map { it.checked })
        assertEquals(now + HOUR, items().single().repeatNextAt)
        assertEquals(listOf(now + HOUR), alarms())
    }

    @Test
    fun aRepeatTickedTodayStaysDoneUntilTomorrow() {
        itIsNoon()
        val tablets = task("Tablets").withRepeatRule(DAILY, 0, now + HOUR)
        syncItems(tablets)
        follow()
        tickInTheApp(tablets, at = now)
        settle()
        assertEquals(listOf(true), items().map { it.checked })
        assertEquals(listOf(now + HOUR + DAY), alarms(), "not today any more")

        runBlocking { itemChecks(now).setChecked(LIST, FILL, tablets.id, checked = false, source = "test") }
        settle()
        assertEquals(listOf(tablets), items())
        assertEquals(listOf(now + HOUR), alarms())
    }

    @Test
    fun theAlarmOpensTheTaskByItself() {
        itIsTwoInTheNight()
        val tablets = task("Tablets").withRepeatRule(DAILY, 0, now - DAY - 1_000L).withChecked(true, yesterday)
        syncItems(tablets)
        ring(ReminderReceiver.ACTION_ITEM_REPEAT_FIRE, tablets)
        assertEquals(listOf(false), items().map { it.checked })
        assertEquals(1, notifications.activeNotifications.size)
        assertEquals(listOf(now + DAY - 1_000L), alarms())
    }

    /** An alarm of an older version, or one that a sync has overtaken. */
    @Test
    fun anAlarmBeforeTheNextDayLeavesTheTaskDone() {
        itIsNoon()
        val tablets = task("Tablets").withRepeatRule(DAILY, 0, now - 1_000L).withChecked(true, now - HOUR)
        syncItems(tablets)
        ring(ReminderReceiver.ACTION_ITEM_REPEAT_FIRE, tablets)
        assertEquals(listOf(tablets), items())
        assertEquals(0, notifications.activeNotifications.size)
        assertEquals(listOf(now + DAY - 1_000L), alarms())
    }

    /** An older version left the tick, and possibly an alarm. */
    @Test
    fun aRepeatDoneLongAgoStaysDoneAndSilent_untilItIsUntickedByHand() {
        itIsNoon()
        // From before the date on which ticks begin to come back.
        val days = (now - TICKS_COME_BACK_SINCE) / DAY + 2
        val tablets = task("Tablets").withRepeatRule(DAILY, 0, now - days * DAY + HOUR).withChecked(true, now - days * DAY)
        syncItems(tablets)
        follow()
        ring(ReminderReceiver.ACTION_ITEM_REPEAT_FIRE, tablets)
        assertEquals(listOf(tablets), items())
        assertEquals(0, notifications.activeNotifications.size)
        assertEquals(emptyList(), alarms())

        runBlocking { itemChecks(now).setChecked(LIST, FILL, tablets.id, checked = false, source = "test") }
        settle()
        assertEquals(listOf(false), items().map { it.checked })
        assertEquals(now + HOUR, items().single().repeatNextAt)
        assertEquals(listOf(now + HOUR), alarms())
    }

    /** An older version or another device sends yesterday's tick again: the same day opens the task the same way. */
    @Test
    fun yesterdaysTickFromTheCloudDoesNotStay() {
        itIsTwoInTheNight()
        val tablets = task("Tablets").withRepeatRule(DAILY, 0, now - DAY - HOUR)
        syncItems(tablets.withRepeatAdvanced(now + DAY - HOUR, 2))
        follow()
        syncItems(tablets.withChecked(true, yesterday))
        settle()
        assertEquals(listOf(false), items().map { it.checked })
        assertEquals(now + DAY - HOUR, items().single().repeatNextAt, "today's has passed: in silence to tomorrow")
        assertEquals(listOf(now + DAY - HOUR), alarms())
        assertEquals(0, notifications.activeNotifications.size)
    }

    /** The process lives over midnight, or somebody sets the clock. */
    @Test
    fun aNewDayOpensTheTaskInARunningProcess() {
        itIsTwoInTheNight()
        val tablets = task("Tablets").withRepeatRule(DAILY, 0, now + 10 * HOUR).withChecked(true, now)
        syncItems(tablets)
        var redrawn = 0
        followNewDays { redrawn++ }
        assertEquals(listOf(true), items().map { it.checked })
        assertEquals(0, redrawn)

        // The next occurrence, tomorrow at 1:00 here, is today at 23:00 two hours further west.
        syncItems(tablets.withChecked(false, null).withChecked(true, yesterday).withRepeatAdvanced(now + 23 * HOUR, 1))
        settle()
        assertEquals(listOf(true), items().map { it.checked })
        setZone(((TimeZone.getDefault().rawOffset - 2 * HOUR) / MINUTE).toInt())
        context.sendBroadcast(Intent(Intent.ACTION_TIMEZONE_CHANGED))
        settle()
        assertEquals(listOf(false), items().map { it.checked })
        assertEquals(1, redrawn)
    }

    @Test
    fun openingATaskIsNotAnEditToUpload() {
        itIsTwoInTheNight()
        syncItems(task("Tablets").withRepeatRule(DAILY, 0, now - DAY).withChecked(true, yesterday))
        val before = rows.getValue(FILL)
        runBlocking { assertEquals(true, repository.reopenDoneRepeats(now)) }
        assertEquals(before.copy(items = items()), rows.getValue(FILL))
        assertEquals(false, items().single().checked)
        assertEquals(0, listWrites.value)
        runBlocking { assertEquals(false, repository.reopenDoneRepeats(now)) }
    }

    // ─── An old alarm comes before the process has followed anything ───

    @Test
    fun theOldAlarmOfAMovedTaskIsSetToTheNewDate() {
        val dentist = task("Dentist").withReminderAt(now + 3 * HOUR)
        syncItems(dentist)
        ring(ReminderReceiver.ACTION_ITEM_REMINDER_FIRE, dentist)
        assertEquals(0, notifications.activeNotifications.size)
        assertEquals(listOf(now + 3 * HOUR), alarms())
        assertEquals(listOf(dentist), items())
    }

    @Test
    fun theOldAlarmOfAMovedListKeepsTheNewDate() {
        syncList { it.copy(reminderAt = now + 3 * HOUR) }
        ring(ReminderReceiver.ACTION_REMINDER_FIRE)
        assertEquals(now + 3 * HOUR, lists.getValue(LIST).reminderAt)
        assertEquals(0, notifications.activeNotifications.size)
        assertEquals(listOf(now + 3 * HOUR), alarms())
    }

    @Test
    fun theOldAlarmOfAMovedFolderKeepsTheNewDate() {
        val folder = ChecklistItem("Kitchen", type = ChecklistNodeType.FOLDER)
        syncList { it.copy(items = listOf(folder)) }
        val row = task("Kitchen").withTemplateItemId(folder.id).withReminderAt(now + 3 * HOUR)
        syncItems(row)
        ring(ReminderReceiver.ACTION_ITEM_REMINDER_FIRE, row)
        assertEquals(now + 3 * HOUR, items().single().reminderAt)
        assertEquals(0, notifications.activeNotifications.size)
        assertEquals(listOf(now + 3 * HOUR), alarms())
    }

    @Test
    fun theOldAlarmOfARemovedListReminderIsSilent() {
        ring(ReminderReceiver.ACTION_REMINDER_FIRE)
        assertEquals(0, notifications.activeNotifications.size)
    }

    @Test
    fun aDateThatHasComeStillRings() {
        val dentist = task("Dentist").withReminderAt(now - 1_000L)
        syncItems(dentist)
        syncList { it.copy(reminderAt = now - 1_000L) }
        ring(ReminderReceiver.ACTION_ITEM_REMINDER_FIRE, dentist)
        ring(ReminderReceiver.ACTION_REMINDER_FIRE)
        assertEquals(2, notifications.activeNotifications.size)
        assertEquals(now - 1_000L, items().single().reminderAt)
        assertNull(lists.getValue(LIST).reminderAt)
    }

    // ─── Something is written while the receiver works ───

    @Test
    fun aDateThatComesWhileAListRingsStays() {
        syncList { it.copy(reminderAt = now - 1_000L) }
        follow()
        afterListRead.set { syncList { it.copy(reminderAt = now + 3 * HOUR) } }
        ring(ReminderReceiver.ACTION_REMINDER_FIRE)
        assertEquals(now + 3 * HOUR, lists.getValue(LIST).reminderAt)
        assertEquals(listOf(now + 3 * HOUR), alarms())
    }

    @Test
    fun aTickMadeWhileARepeatRingsStays() {
        val gym = task("Gym").withRepeatRule(DAILY, 0, now - 1_000L)
        val milk = task("Milk")
        syncItems(gym, milk)
        afterListRead.set { tick(milk) }
        ring(ReminderReceiver.ACTION_ITEM_REPEAT_FIRE, gym)
        assertEquals(listOf(false, true), items().map { it.checked })
        assertEquals(now - 1_000L + DAY, items().first().repeatNextAt)
        assertEquals(1, notifications.activeNotifications.size)
    }

    @Test
    fun aTaskDoneRightBeforeItsNotificationLeavesNone() {
        val dentist = task("Dentist").withReminderAt(now - 1_000L)
        val gym = task("Gym").withRepeatRule(DAILY, 0, now - 1_000L)
        syncItems(dentist, gym)
        watchGone()
        beforeNotify.set { tick(dentist); Thread.sleep(300) }
        ring(ReminderReceiver.ACTION_ITEM_REMINDER_FIRE, dentist)
        beforeNotify.set { tick(gym); Thread.sleep(300) }
        ring(ReminderReceiver.ACTION_ITEM_REPEAT_FIRE, gym)
        assertEquals(0, notifications.activeNotifications.size)
    }

    @Test
    fun aListDeletedRightBeforeItsNotificationLeavesNone() {
        syncList { it.copy(reminderAt = now - 1_000L) }
        watchGone()
        beforeNotify.set { syncList { it.copy(isDeleted = true) }; Thread.sleep(300) }
        ring(ReminderReceiver.ACTION_REMINDER_FIRE)
        assertEquals(0, notifications.activeNotifications.size)
    }

    // ───

    /** As GistiApplication does on every start of the process. */
    private fun follow(duringTheStart: () -> Unit = {}) {
        scope.launch {
            followReminders(GlobalContext.get()) {
                duringTheStart()
                rescheduleAllReminders(GlobalContext.get())
            }
        }
        settle()
    }

    /** Local noon, so that a few hours to either side are the same day. */
    private fun itIsNoon() = setZone(12 * 60 - (now % DAY / MINUTE).toInt())

    /** Yesterday evening is a few hours ago then, and never before the date from which ticks come back. */
    private fun itIsTwoInTheNight() = setZone((2 * 60 - (now % DAY / MINUTE).toInt()).let { if (it < -12 * 60) it + 24 * 60 else it })
    private val yesterday = now - 3 * HOUR

    private fun setZone(offsetMinutes: Int) {
        TimeZone.setDefault(TimeZone.getTimeZone(ZoneOffset.ofTotalSeconds(offsetMinutes * 60)))
    }

    private fun itemChecks(at: Long) = ItemCheckWriter(repository, scheduler, proxy { _, _ -> Unit }, Logger()) { at }

    private fun tickInTheApp(item: ChecklistFillItem, at: Long) {
        runBlocking { itemChecks(at).setChecked(LIST, FILL, item.id, checked = true, source = "test") }
    }

    private fun followNewDays(onReopened: () -> Unit) {
        scope.launch {
            followReminders(GlobalContext.get(), newDays(context), { onReopened() }) { rescheduleAllReminders(GlobalContext.get()) }
        }
        settle()
    }

    private fun watchGone() {
        scope.launch { takeDownGoneReminders(context, checklistDao, fillDao, Logger()) }
        settle()
    }

    /** As SyncRepositoryImpl writes: past the repository and the scheduler. */
    private fun syncItems(vararg items: ChecklistFillItem) {
        rows[FILL] = ChecklistFillEntity(id = FILL, checklistId = LIST, name = "", coverImagePath = null, items = items.toList(), createdAt = 0L, isDefault = true)
        rowWrites.value++
    }

    private fun syncOtherFill(vararg items: ChecklistFillItem) {
        rows[OTHER_FILL] = ChecklistFillEntity(id = OTHER_FILL, checklistId = LIST, name = "June", coverImagePath = null, items = items.toList(), createdAt = 0L, isDefault = false)
        rowWrites.value++
    }

    private fun syncList(change: (ChecklistEntity) -> ChecklistEntity) = write(LIST, change)

    private fun tick(item: ChecklistFillItem) {
        runBlocking { widgets.toggleItem(LIST, FILL, -1, item.id, checked = true) }
    }

    private fun ring(action: String, item: ChecklistFillItem? = null) {
        context.sendBroadcast(
            Intent(action).putExtra(ReminderReceiver.EXTRA_CHECKLIST_ID, LIST)
                .putExtra(ReminderReceiver.EXTRA_FILL_ID, FILL).putExtra(ReminderReceiver.EXTRA_ITEM_ID, item?.id),
        )
        settle()
    }

    private fun items() = rows.getValue(FILL).items

    private fun alarms(): List<Long> = Shadows.shadowOf(alarmManager).scheduledAlarms.map { it.triggerAtMs }.sorted()

    /** The code works on other threads, and what must not happen gives nothing to wait for. */
    private fun settle() = repeat(16) {
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(10))
        Thread.sleep(50)
    }

    private fun task(text: String) = ChecklistFillItem(text = text, checked = false)

    private inline fun <reified T> proxy(crossinline answer: (Method, Array<Any?>) -> Any?): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, args -> answer(method, args ?: emptyArray()) } as T

    private inner class Logger : AppLogger {
        override fun debug(tag: String, message: String) = Unit
        override fun info(tag: String, message: String) = Unit
        override fun warning(tag: String, message: String) = Unit
        override fun error(tag: String, message: String, throwable: Throwable?) {
            errors += "$tag: $message"
        }
    }

    private companion object {
        const val LIST = 1L
        const val FILL = 11L
        const val OTHER_FILL = 12L
        const val MINUTE = 60_000L
        const val HOUR = 60 * MINUTE
        const val DAY = 24 * HOUR
        const val TICKS_COME_BACK_SINCE = 1_798_243_200_000L // 2026-12-26T00:00:00Z
        val DAILY = ReminderRepeatRule(RepeatType.DAILY)
        val ACTIONS = listOf(
            ReminderReceiver.ACTION_REMINDER_FIRE,
            ReminderReceiver.ACTION_REPEAT_FIRE,
            ReminderReceiver.ACTION_ITEM_REMINDER_FIRE,
            ReminderReceiver.ACTION_ITEM_REPEAT_FIRE,
        )
    }
}
