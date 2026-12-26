package com.antonchuraev.homesearchchecklist.notification

import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Looper
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.test.core.app.ApplicationProvider
import com.antonchuraev.homesearchchecklist.MainActivity
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppLanguage
import com.antonchuraev.homesearchchecklist.core.datastore.api.LanguageRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistNodeType
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.toInstant
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.lang.reflect.Proxy
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

/** The buttons of a reminder, tapped through their real intents and the real receiver. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ReminderActionsTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val before = TimeZone.getDefault()
    private val receiver = ReminderActionReceiver()

    private var now = at("2026-12-25T19:00")
    private var language = AppLanguage.English
    private var brokenWrite = false
    private var brokenSync = false
    private var brokenAnalytics = false
    private val errors = CopyOnWriteArrayList<String>()
    private val inSession = CopyOnWriteArrayList<String>()
    private val background = CopyOnWriteArrayList<Pair<String, Map<String, Any>>>()
    private val steps = CopyOnWriteArrayList<String>()
    private val alarms = ConcurrentHashMap<String, Long>()
    private val lists = ConcurrentHashMap<Long, Checklist>()
    private val fills = ConcurrentHashMap<Long, ChecklistFill>()

    private val repository = proxy<ChecklistRepository> { name, args ->
        when (name) {
            "getChecklistById" -> lists[args[0]]
            "getFillById" -> fills[args[0]]
            "getDefaultFillOneShot" -> fills.values.find { it.checklistId == args[0] && it.isDefault }
            "updateFill" -> (args[0] as ChecklistFill).let { if (brokenWrite) error("disk full") else fills[it.id] = it }
            "updateChecklistTemplate" -> (args[0] as Checklist).let { lists[it.id] = it }
            "setReminder" -> if (brokenWrite) error("disk full") else lists.computeIfPresent(args[0] as Long) { _, l -> l.copy(reminderAt = args[1] as Long?) }.let { }
            else -> error(name)
        }
    }

    private val scheduler = proxy<ChecklistReminderScheduler> { name, args ->
        when (name) {
            "scheduleReminder" -> alarms["list ${args[0]}"] = args[1] as Long
            "cancelReminder" -> alarms.remove("list ${args[0]}")
            "scheduleItemReminder" -> alarms["once ${args[2]}"] = args[3] as Long
            "cancelItemReminder" -> alarms.remove("once ${args[2]}")
            "scheduleItemRepeat" -> alarms["repeat ${args[2]}"] = args[3] as Long
            "cancelItemRepeat" -> alarms.remove("repeat ${args[2]}")
            else -> error(name)
        }
        Unit
    }

    private val analytics = object : AnalyticsTracker {
        override fun setUserId(userId: String) {}
        override fun setUserProperties(properties: Map<String, Any>) {}
        override fun screenView(name: String) {}
        override fun event(name: String, params: Map<String, Any>) {
            inSession += name
        }
        override fun eventOutOfSession(name: String, params: Map<String, Any>) {
            if (brokenAnalytics) error("analytics")
            background += name to params
        }
    }

    private val logger: AppLogger = object : AppLogger {
        override fun debug(tag: String, message: String) {}
        override fun info(tag: String, message: String) {}
        override fun warning(tag: String, message: String) {}
        override fun error(tag: String, message: String, throwable: Throwable?) {
            errors += message
        }
    }

    private val languages = object : LanguageRepository {
        override val language get() = flowOf(this@ReminderActionsTest.language)
        override suspend fun setLanguage(language: AppLanguage) = Unit
    }

    private fun handler() = ReminderActions(
        context = context,
        repository = repository,
        scheduler = scheduler,
        languages = languages,
        analytics = analytics,
        logger = logger,
        refreshWidgets = { steps += "widgets" },
        sync = { if (brokenSync) error("offline") else steps += "sync" },
        rearm = { steps += "rearm" },
        clock = { now },
        zone = { berlin },
    )

    private val call = ChecklistItem(text = "Call Mum")
    private val task = ChecklistFillItem(text = "Call Mum", checked = false, templateItemId = call.id).withReminderAt(ms("2026-12-25T19:00"))
    private val other = ChecklistFillItem(text = "Milk", checked = false)
    private val target = ReminderTarget(1L, 10L, task.id)
    private val saturdays = ReminderRepeatRule(RepeatType.WEEKLY, weekDays = setOf(6))

    @Before
    fun setUp() {
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Berlin"))
        Settings.System.putString(context.contentResolver, Settings.System.TIME_12_24, "24")
        ReminderReceiver.createNotificationChannel(context)
        Shadows.shadowOf(context.packageManager).addActivityIfNotPresent(ComponentName(context, MainActivity::class.java))
        Shadows.shadowOf(context as Application).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        start()
        val filter = IntentFilter().apply {
            ReminderAction.entries.forEach { addAction(intent(it).action) }
            addAction(ReminderActionReceiver.closeIntent(context, target, 0L).action)
            addDataScheme(target.toUri().scheme)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(receiver, filter)
        }
        lists[1L] = Checklist(id = 1L, name = "Home", items = listOf(call, ChecklistItem(text = "Milk")))
        put(task, other)
    }

    @After
    fun tearDown() {
        context.unregisterReceiver(receiver)
        stopKoin()
        TimeZone.setDefault(before)
    }

    private fun start() = startKoin { modules(module { single { handler() }; single { logger } }) }

    // ─── What it says and offers ───

    @Test
    fun buttons_ofEveryKind() {
        fun of(kind: ReminderKind) = reminderActions(kind, canMove = true)
        assertEquals(listOf(ReminderAction.Done, ReminderAction.InAnHour, ReminderAction.Tomorrow), of(ReminderKind.Task))
        assertEquals(listOf(ReminderAction.Done, ReminderAction.InAnHour), of(ReminderKind.RepeatingTask))
        assertEquals(listOf(ReminderAction.InAnHour, ReminderAction.Tomorrow), of(ReminderKind.List))
        assertEquals(listOf(ReminderAction.InAnHour), of(ReminderKind.RepeatingList))
        assertEquals(listOf(ReminderAction.InAnHour, ReminderAction.Tomorrow), of(ReminderKind.Folder))
        assertEquals(listOf(ReminderAction.InAnHour), of(ReminderKind.RepeatingFolder))
        assertEquals(listOf(ReminderAction.Done), reminderActions(ReminderKind.Task, canMove = false))
        assertEquals(emptyList(), reminderActions(ReminderKind.List, canMove = false))
    }

    @Test
    fun aTask_isTheTitle_andItsListTheText() {
        show()
        assertEquals("Call Mum" to "Home", said())
        assertEquals(listOf("Done", "In 1 hour", "Tomorrow"), buttons())
        val public = shown().publicVersion
        assertEquals(Notification.VISIBILITY_PRIVATE, shown().visibility)
        assertEquals("Reminder", public.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
        assertNull(public.extras.getCharSequence(Notification.EXTRA_TEXT))
        assertNull(public.actions)
    }

    @Test
    fun aRepeatingTask_inTheAppsLanguage() {
        language = AppLanguage.Russian
        lists[1L] = lists.getValue(1L).copy(isInbox = true)
        put(repeating())
        show()
        assertEquals("Call Mum" to "Входящие · каждую субботу", said())
        assertEquals(listOf("Готово", "Через час"), buttons())
        assertEquals("Напоминание", shown().publicVersion.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
    }

    @Test
    fun aRepeat_inWords() {
        fun of(rule: ReminderRepeatRule) = listOf(AppLanguage.English, AppLanguage.Russian).map {
            runBlocking { language = it; repeatText(ReminderNotifications(context, repository, languages).localized(), rule) }
        }
        assertEquals(listOf("every day", "каждый день"), of(ReminderRepeatRule(RepeatType.DAILY)))
        assertEquals(listOf("every 2 days", "каждые 2 дня"), of(ReminderRepeatRule(RepeatType.DAILY, interval = 2)))
        assertEquals(listOf("every 5 days", "каждые 5 дней"), of(ReminderRepeatRule(RepeatType.DAILY, interval = 5)))
        assertEquals(listOf("every Sunday", "каждое воскресенье"), of(ReminderRepeatRule(RepeatType.WEEKLY, weekDays = setOf(7))))
        assertEquals(listOf("Mon, Sun", "пн, вс"), of(ReminderRepeatRule(RepeatType.WEEKLY, weekDays = setOf(7, 1))))
        assertEquals(listOf("Mon–Fri", "пн–пт"), of(ReminderRepeatRule(RepeatType.WEEKLY, weekDays = setOf(1, 2, 3, 4, 5))))
        assertEquals(listOf("every 3 months", "каждые 3 месяца"), of(ReminderRepeatRule(RepeatType.MONTHLY, interval = 3)))
        assertEquals(listOf("every year", "каждый год"), of(ReminderRepeatRule(RepeatType.YEARLY)))
    }

    @Test
    fun aList_countsItsTasks_withoutItsFolders() {
        val folder = ChecklistItem(text = "Shop").withType(ChecklistNodeType.FOLDER)
        lists[1L] = lists.getValue(1L).copy(items = listOf(folder, call))
        put(ChecklistFillItem(text = "Shop", checked = false, templateItemId = folder.id), task, other.withChecked(true, 1L))
        show(ReminderTarget(1L))
        assertEquals("Home" to "1 of 2 left", said())
        assertEquals(listOf("In 1 hour", "Tomorrow"), buttons())
    }

    @Test
    fun aListWithEverythingDone_hasNothingToMove() {
        put(task.withChecked(true, 1L))
        show(ReminderTarget(1L))
        assertEquals("Home" to "All items done", said())
        assertEquals(emptyList(), buttons())
    }

    @Test
    fun aFolder_cannotBeTicked() {
        val folder = ChecklistItem(text = "Shop").withType(ChecklistNodeType.FOLDER)
        lists[1L] = lists.getValue(1L).copy(items = listOf(folder))
        put(task.withText(folder.text).withTemplateItemId(folder.id))
        show()
        assertEquals(listOf("In 1 hour", "Tomorrow"), buttons())
    }

    @Test
    fun aLongTask_isCutBetweenSigns() {
        val content = taskReminderContent(context, lists.getValue(1L), ChecklistFillItem(text = "a".repeat(199) + "😀 b", checked = false), 0L)
        assertEquals("a".repeat(199), content.title)
        assertEquals("a b", taskReminderContent(context, lists.getValue(1L), ChecklistFillItem(text = " a\n\n b ", checked = false), 0L).title)
    }

    // ─── Done ───

    @Test
    fun done_ticks_andAnswersInTheSamePlace() {
        show()
        tap("Done")
        assertTrue(stored().checked)
        assertEquals("Done: Call Mum" to null, said())
        assertEquals(listOf("Put back"), buttons())
        assertEquals(15_000L, shown().timeoutAfter)
        assertTrue(shown().flags and Notification.FLAG_ONLY_ALERT_ONCE != 0)
        assertEquals(listOf("widgets", "sync"), steps)
        assertEquals("reminder_action" to mapOf<String, Any>("action" to "done", "target" to "task"), background.last())
        assertTrue(background.none { (_, params) -> params.values.any { "Call Mum" in it.toString() } })
        assertEquals(emptyList(), inSession)
    }

    @Test
    fun putBack_unticks_andShowsTheReminderAgain() {
        show()
        tap("Done")
        // Android kills the process between the two taps.
        stopKoin()
        start()
        tap("Put back")
        assertFalse(stored().checked)
        assertEquals("Call Mum" to "Home", said())
        assertEquals(listOf("Done", "In 1 hour", "Tomorrow"), buttons())
        // The 15 seconds of the answer must not close the reminder.
        assertTrue(shown().timeoutAfter > 60 * 60_000L)
        assertTrue(shown().flags and Notification.FLAG_ONLY_ALERT_ONCE != 0)
        assertEquals("put_back", background.last().second["action"])
    }

    @Test
    fun putBack_ofARemovedTask_returnsItToItsPlace_withItsRepeat() {
        lists[1L] = lists.getValue(1L).copy(autoDeleteCompleted = true)
        val weekly = repeating()
        put(weekly, other)
        val rows = lists.getValue(1L).items
        show()
        tap("Done")
        assertEquals(listOf(other), fills.getValue(10L).items)
        assertEquals(1, lists.getValue(1L).items.size)
        assertEquals(emptyMap(), alarms.toMap())

        stopKoin()
        start()
        tap("Put back")
        assertEquals(listOf(weekly, other), fills.getValue(10L).items)
        assertEquals(rows, lists.getValue(1L).items)
        assertEquals(mapOf("repeat ${task.id}" to weekly.repeatNextAt), alarms.toMap<String, Long?>())
    }

    @Test
    fun doneAndPutBack_ofARepeatingTask_inAListThatDeletesDoneOnes() {
        lists[1L] = lists.getValue(1L).copy(autoDeleteCompleted = true)
        // It rang this Saturday, after the date from which ticks come back.
        now = at("2027-01-16T09:05")
        val weekly = repeating().withRepeatAdvanced(ms("2027-01-23T09:00"), 4)
        put(weekly, other)
        show()
        tap("Done")
        assertTrue(stored().checked, "done for its day only, so not deleted")
        assertEquals(mapOf("repeat ${task.id}" to weekly.repeatNextAt), alarms.toMap<String, Long?>())

        stopKoin()
        start()
        tap("Put back")
        assertEquals(listOf(weekly, other), fills.getValue(10L).items)
        assertEquals(mapOf("repeat ${task.id}" to weekly.repeatNextAt), alarms.toMap<String, Long?>())
    }

    @Test
    fun aSecondTap_doesNothing() {
        show()
        val done = button("Done")
        val later = button("In 1 hour")
        send(done)
        send(done)
        send(later)
        assertTrue(stored().checked)
        assertEquals(task.reminderAt, stored().reminderAt)
        assertEquals(1, background.count { it.first == "reminder_action" })
        assertEquals("Done: Call Mum", said().first)
        // The process of the first tap is dead: the shade still tells.
        stopKoin()
        start()
        send(later)
        assertEquals(task.reminderAt, stored().reminderAt)
    }

    @Test
    fun doneOrDeletedElsewhere_justCloses() {
        listOf<() -> Unit>(
            { put(task.withChecked(true, 1L)) },
            { put(other) },
            { fills.clear() },
            { lists.clear() },
        ).forEach { change ->
            lists[1L] = Checklist(id = 1L, name = "Home", items = listOf(call))
            put(task)
            listOf("Done", "In 1 hour").forEach { button ->
                put(task)
                lists[1L] = Checklist(id = 1L, name = "Home", items = listOf(call))
                show()
                change()
                tap(button)
                assertEquals(0, manager.activeNotifications.size)
            }
        }
        assertEquals(emptyList(), background)
        assertEquals(emptyList(), errors)
        assertEquals(emptyMap(), alarms.toMap())
    }

    // ─── Later ───

    @Test
    fun inOneHour_movesTheDate_andUndoBringsItBack() {
        now = at("2026-12-25T19:00") + (1.minutes / 2)
        show()
        tap("In 1 hour")
        assertEquals(ms("2026-12-25T20:00"), stored().reminderAt)
        assertEquals(mapOf("once ${task.id}" to ms("2026-12-25T20:00")), alarms.toMap())
        assertEquals("Call Mum" to "I'll remind you at 20:00", said())
        assertEquals(listOf("Undo"), buttons())
        assertEquals(15_000L, shown().timeoutAfter)

        stopKoin()
        start()
        tap("Undo")
        assertEquals(task, stored())
        assertEquals(emptyMap(), alarms.toMap())
        assertEquals("Call Mum" to "Home", said())
        assertEquals(listOf("in_1_hour", "undo"), background.mapNotNull { it.second["action"] })
    }

    @Test
    fun inOneHour_pastMidnight_namesTheDay() {
        now = at("2026-12-25T23:30")
        show()
        tap("In 1 hour")
        assertEquals("I'll remind you tomorrow at 00:30", said().second)
    }

    @Test
    fun theTime_inHindi_hasThePartOfTheDayBeforeIt() {
        language = AppLanguage.Hindi
        Settings.System.putString(context.contentResolver, Settings.System.TIME_12_24, "12")
        show()
        tap("1 घंटे में")
        assertEquals("रात 8:00 बजे याद दिलाऊँगा", said().second)
    }

    @Test
    fun tomorrow_isNine_alsoWhenTheClocksChange() {
        show()
        tap("Tomorrow")
        assertEquals(ms("2026-12-26T09:00"), stored().reminderAt)
        assertEquals("I'll remind you tomorrow at 09:00", said().second)
        assertEquals(at("2027-03-28T09:00"), ReminderAction.Tomorrow.movesTo(at("2027-03-27T20:00"), berlin))
        // After midnight tomorrow is still the next day of the calendar.
        assertEquals(at("2026-12-27T09:00"), ReminderAction.Tomorrow.movesTo(at("2026-12-26T00:10"), berlin))
    }

    @Test
    fun aRepeatingTask_movesOnlyThisOccurrence() {
        val weekly = repeating()
        put(weekly, other)
        alarms["repeat ${task.id}"] = weekly.repeatNextAt!!
        show()
        tap("In 1 hour")
        assertEquals(weekly.withReminderAt(ms("2026-12-25T20:00")), stored())
        assertEquals(mapOf("once ${task.id}" to ms("2026-12-25T20:00"), "repeat ${task.id}" to weekly.repeatNextAt), alarms.toMap<String, Long?>())
        tap("Undo")
        assertEquals(weekly, stored())
        assertEquals(mapOf("repeat ${task.id}" to weekly.repeatNextAt), alarms.toMap<String, Long?>())
    }

    @Test
    fun aList_moves_andUndoBringsBackItsButtons() {
        val list = ReminderTarget(1L)
        show(list)
        tap("Tomorrow", list)
        assertEquals(ms("2026-12-26T09:00"), lists.getValue(1L).reminderAt)
        assertEquals(mapOf("list 1" to ms("2026-12-26T09:00")), alarms.toMap())
        assertEquals("Home" to "I'll remind you tomorrow at 09:00", said())
        assertEquals("list", background.single().second["target"])
        tap("Undo", list)
        assertNull(lists.getValue(1L).reminderAt)
        assertEquals(emptyMap(), alarms.toMap())
        assertEquals(listOf("In 1 hour", "Tomorrow"), buttons())
    }

    @Test
    fun aDateSetMeanwhile_isNotOverwritten() {
        show()
        put(task.withReminderAt(ms("2026-12-30T10:00")))
        tap("Tomorrow")
        assertEquals(ms("2026-12-30T10:00"), stored().reminderAt)
        assertEquals(0, manager.activeNotifications.size)

        put(task)
        show()
        tap("In 1 hour")
        put(task.withReminderAt(ms("2026-12-30T10:00")))
        tap("Undo")
        assertEquals(ms("2026-12-30T10:00"), stored().reminderAt)
        assertEquals(0, manager.activeNotifications.size)
    }

    // ─── Failures ───

    @Test
    fun aFailedWrite_isSaid() {
        brokenWrite = true
        show()
        tap("Done")
        assertEquals("Couldn't mark the task" to "Open Gisti and try again.", said())
        assertEquals(emptyList(), buttons())
        assertFalse(stored().checked)
        show()
        tap("Tomorrow")
        assertEquals("Couldn't move the reminder" to "Open Gisti and try again.", said())
        assertEquals(listOf("rearm", "rearm"), steps)
        assertEquals(2, errors.size)
        assertEquals(emptyList(), background)
    }

    @Test
    fun withoutNetworkOrAnalytics_theTickStays() {
        brokenSync = true
        brokenAnalytics = true
        show()
        tap("Done")
        assertTrue(stored().checked)
        assertEquals("Done: Call Mum", said().first)
        assertTrue(errors.isNotEmpty())
    }

    // ─── Intents ───

    @Test
    fun buttonsOfTwoTasks_areTwoIntents_evenInOnePlace() {
        // Two texts with one hash.
        val first = ReminderTarget(1L, 10L, "Aa")
        val second = ReminderTarget(1L, 10L, "BB")
        assertEquals(first.notificationId, second.notificationId)
        assertNotEquals(pending(first), pending(second))
        assertEquals(pending(first), pending(first))
        assertTrue(pending(first).isImmutable)
        assertEquals(ReminderActionReceiver::class.java.name, Shadows.shadowOf(pending(first)).savedIntent.component?.className)
    }

    @Test
    fun theWatcherLeavesAnAnswerAlone_butNotTheNextReminder() {
        show()
        assertFalse(target.notificationId in AnsweredReminders)
        tap("Done")
        assertTrue(target.notificationId in AnsweredReminders)
        assertFalse(shown().extras.containsKey(ReminderReceiver.EXTRA_CHECKLIST_ID))
        put(task)
        show()
        assertFalse(target.notificationId in AnsweredReminders)
    }

    @Test
    @Config(sdk = [25])
    fun beforeAndroid8_anAlarmClosesTheAnswer_andOnlyIt() {
        show()
        tap("Done")
        val alarm = assertNotNull(Shadows.shadowOf(context.getSystemService(AlarmManager::class.java)).scheduledAlarms.singleOrNull())
        val close = Shadows.shadowOf(alarm.operation).savedIntent
        tap("Put back")
        send(close)
        assertEquals("Call Mum", said().first)
        tap("Done")
        send(Shadows.shadowOf(Shadows.shadowOf(context.getSystemService(AlarmManager::class.java)).scheduledAlarms.last().operation).savedIntent)
        assertEquals(0, manager.activeNotifications.size)
    }

    // ─── Helpers ───

    private fun repeating() = task.withReminderAt(null).withRepeatRule(saturdays, 9 * 60, ms("2026-12-26T09:00"))

    private fun put(vararg items: ChecklistFillItem) {
        fills[10L] = ChecklistFill(id = 10L, checklistId = 1L, name = "", items = items.toList(), isDefault = true)
    }

    private fun stored() = fills.getValue(10L).items.first { it.id == task.id }

    private fun show(what: ReminderTarget = target) =
        runBlocking { ReminderNotifications(context, repository, languages) { now.toEpochMilliseconds() }.show(what) }

    private fun shown(): Notification = assertNotNull(manager.activeNotifications.singleOrNull()).notification
    private fun said() = shown().extras.let {
        it.getCharSequence(Notification.EXTRA_TITLE).toString() to it.getCharSequence(Notification.EXTRA_TEXT)?.toString()
    }
    private fun buttons() = (0 until NotificationCompat.getActionCount(shown())).map { NotificationCompat.getAction(shown(), it)!!.title.toString() }

    private fun button(title: String): Intent = Shadows.shadowOf(shown().actions.first { it.title.toString() == title }.actionIntent).savedIntent

    private fun tap(title: String, what: ReminderTarget = target) {
        assertEquals(what.notificationId, manager.activeNotifications.single().id)
        send(button(title))
    }

    /** The receiver is not in the manifest of these tests, so the tap finds it by its action. */
    private fun send(intent: Intent) {
        context.sendBroadcast(Intent(intent).setComponent(null))
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        runBlocking { ReminderActionReceiver.scope.coroutineContext.job.children.toList().forEach { it.join() } }
    }

    private fun intent(action: ReminderAction) = ReminderActionReceiver.intent(context, target, action, 1L, undo = null)
    private fun pending(what: ReminderTarget) = PendingIntent.getBroadcast(
        context,
        what.notificationId,
        ReminderActionReceiver.intent(context, what, ReminderAction.Done, 1L, undo = null),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private val berlin get() = kotlinx.datetime.TimeZone.of("Europe/Berlin")
    private fun at(local: String) = LocalDateTime.parse(local).toInstant(kotlinx.datetime.TimeZone.of("Europe/Berlin"))
    private fun ms(local: String) = at(local).toEpochMilliseconds()

    private inline fun <reified T> proxy(crossinline answer: (String, Array<Any?>) -> Any?): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, args -> answer(method.name, args ?: emptyArray()) } as T
}
