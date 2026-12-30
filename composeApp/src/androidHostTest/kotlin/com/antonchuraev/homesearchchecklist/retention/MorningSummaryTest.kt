package com.antonchuraev.homesearchchecklist.retention

import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Looper
import android.provider.Settings
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.test.core.app.ApplicationProvider
import com.antonchuraev.homesearchchecklist.MainActivity
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppDatastore
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppLanguage
import com.antonchuraev.homesearchchecklist.core.datastore.api.LanguageRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.MorningSummaryMessage
import com.antonchuraev.homesearchchecklist.core.datastore.api.MorningSummaryRepository
import com.antonchuraev.homesearchchecklist.core.datastore.impl.MorningSummaryRepositoryImpl
import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.RemoteConfigProvider
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistNodeType
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.TodayReminderInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.isReminderActive
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.reopenedIfDue
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.UserLimits
import com.antonchuraev.homesearchchecklist.notification.ReminderReceiver
import com.antonchuraev.homesearchchecklist.push.PushAnalytics
import com.antonchuraev.homesearchchecklist.push.PushNotificationChannels
import com.antonchuraev.homesearchchecklist.widget.inLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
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
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class MorningSummaryTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val notifications = context.getSystemService(NotificationManager::class.java)
    private val before = TimeZone.getDefault()

    private var now = at("2026-12-25T08:00")
    private var minutes: Int? = 480
    private var language = AppLanguage.English
    private var rearmed = 0
    private var limits: UserLimits? = null
    private var brokenWrite = false
    private val errors = CopyOnWriteArrayList<String>()
    private val inSession = CopyOnWriteArrayList<String>()
    private val background = CopyOnWriteArrayList<Pair<String, Map<String, Any>>>()
    private val alarms = mutableMapOf<String, Long>()
    private var fill = ChecklistFill(id = 10L, checklistId = 1L, name = "", items = emptyList(), isDefault = true)
    private var lists = emptyList<Checklist>()
    private var inbox: Checklist? = null
    private var inboxTasks = emptyList<ChecklistFillItem>()

    private val prefs = RetentionPrefs(AppDatastore(InMemoryStore()))

    private val repository = proxy<ChecklistRepository> { name, args ->
        when (name) {
            "observeRemindersInRange" -> flowOf(infos().filter { it.reminderAt in (args[0] as Long)..(args[1] as Long) })
            "getFillById" -> fill
            "updateFill" -> if (brokenWrite) error("disk full") else fill = args[0] as ChecklistFill
            "getProjects" -> flowOf(lists)
            "observeInbox" -> flowOf(inbox)
            "getDefaultFillOneShot" -> when (args[0]) {
                INBOX -> ChecklistFill(id = 70L, checklistId = INBOX, name = "", items = inboxTasks, isDefault = true)
                PROJECT -> ChecklistFill(id = 80L, checklistId = PROJECT, name = "", items = listOf(task("Paint", null)), isDefault = true)
                else -> null
            }
            "countActiveReminders" -> fill.items.count { it.isReminderActive(now.toEpochMilliseconds()) }
            "countActiveRepeatSchedules" -> 0
            "reopenDoneRepeats" -> true.also { fill = fill.copy(items = fill.items.map { it.reopenedIfDue(args[0] as Long) }) }
            else -> error(name)
        }
    }

    private val scheduler = proxy<ChecklistReminderScheduler> { name, args ->
        when (name) {
            "scheduleItemReminder" -> alarms[args[2] as String] = args[3] as Long
            "cancelItemReminder" -> alarms.remove(args[2] as String)
        }
        Unit
    }

    private val settings = object : MorningSummaryRepository {
        override val isSupported = true
        override val timeMinutes: Flow<Int?> get() = flowOf(minutes)
        override val chosenTimeMinutes: Flow<Int> = flowOf(480)
        override suspend fun setTimeMinutes(minutes: Int?) = Unit
        override suspend fun changedAtMillis() = 0L
    }

    private val analytics = object : AnalyticsTracker {
        override fun setUserId(userId: String) {}
        override fun setUserProperties(properties: Map<String, Any>) {}
        override fun screenView(name: String) {}
        override fun event(name: String, params: Map<String, Any>) {
            inSession += name
        }
        override fun eventOutOfSession(name: String, params: Map<String, Any>) {
            background += name to params
        }
    }

    private val logger = object : AppLogger {
        override fun debug(tag: String, message: String) {}
        override fun info(tag: String, message: String) {}
        override fun warning(tag: String, message: String) {}
        override fun error(tag: String, message: String, throwable: Throwable?) {
            errors += message
        }
    }

    private val languages = object : LanguageRepository {
        override val language get() = flowOf(this@MorningSummaryTest.language)
        override suspend fun setLanguage(language: AppLanguage) = Unit
    }

    private val summary = MorningSummary(
        context = context,
        repository = repository,
        reminderScheduler = scheduler,
        settings = settings,
        alarm = { rearmed++ },
        prefs = prefs,
        languages = languages,
        analytics = analytics,
        logger = logger,
        limits = { limits },
        clock = { now },
    )

    @Before
    fun setUp() {
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Berlin"))
        now = at("2026-12-25T08:00")
        Settings.System.putString(context.contentResolver, Settings.System.TIME_12_24, "24")
        ReminderReceiver.createNotificationChannel(context)
        PushNotificationChannels.createAll(context)
        Shadows.shadowOf(context.packageManager).addActivityIfNotPresent(ComponentName(context, MainActivity::class.java))
        Shadows.shadowOf(context as Application).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
    }

    @After
    fun tearDown() = TimeZone.setDefault(before)

    // ─── The text ───

    @Test
    fun text_countsInEveryLanguage() {
        fun stayed(language: AppLanguage) = listOf(1, 2, 5).map {
            morningSummaryText(context.inLanguage(language), listOf(info("Dentist", "2026-12-25T10:00")), it)!!.body
        }
        assertEquals(
            listOf(
                "1 task left from yesterday. Move it to today?",
                "2 tasks left from yesterday. Move them to today?",
                "5 tasks left from yesterday. Move them to today?",
            ),
            stayed(AppLanguage.English),
        )
        assertEquals(
            listOf(
                "1 задача осталась со вчера. Перенести на сегодня?",
                "2 задачи остались со вчера. Перенести на сегодня?",
                "5 задач осталось со вчера. Перенести на сегодня?",
            ),
            stayed(AppLanguage.Russian),
        )
        assertEquals(
            listOf(
                "कल का 1 टास्क बाकी है। इसे आज पर ले जाएँ?",
                "कल के 2 टास्क बाकी हैं। इन्हें आज पर ले जाएँ?",
                "कल के 5 टास्क बाकी हैं। इन्हें आज पर ले जाएँ?",
            ),
            stayed(AppLanguage.Hindi),
        )
    }

    @Test
    fun text_namesTheNearestTask_thenTheNextOne() {
        val tasks = listOf(info("Present", "2026-12-25T17:00"), info("Dentist", "2026-12-25T10:00"), info("Call", "2026-12-25T19:00"))
        fun title(language: AppLanguage, count: Int) = morningSummaryText(context.inLanguage(language), tasks.take(count), 0)!!.title

        assertEquals("Dentist at 10:00, then Present", title(AppLanguage.English, 3))
        assertEquals("Dentist в 10:00, потом Present", title(AppLanguage.Russian, 3))
        assertEquals("Dentist 10:00 पर, फिर Present", title(AppLanguage.Hindi, 3))
        assertEquals("Present at 17:00", title(AppLanguage.English, 1))
        assertEquals("3 tasks for today", morningSummaryText(context.inLanguage(AppLanguage.English), tasks, 0)!!.body)
    }

    @Test
    fun text_onlyStayed_orNothing() {
        val english = context.inLanguage(AppLanguage.English)
        assertEquals(
            MorningSummaryText("2 tasks left from yesterday", "Move them to today?", stayed = 2),
            morningSummaryText(english, emptyList(), 2),
        )
        assertNull(morningSummaryText(english, emptyList(), 0))
        assertNull(morningSummaryText(english, listOf(info("Folder", "2026-12-25T10:00").copy(isFolder = true)), 0))
    }

    @Test
    fun text_shortensALongName_withoutCuttingAnEmoji() {
        val name = "a".repeat(39) + "\uD83D\uDED2 and more"
        val title = morningSummaryText(context.inLanguage(AppLanguage.English), listOf(info(name, "2026-12-25T10:00")), 0)!!.title
        assertEquals("a".repeat(39) + "… at 10:00", title)
    }

    @Test
    fun text_untimedTasks_inEveryLanguage() {
        val call = listOf(info("Call", "2026-12-25T19:00"))
        val names = listOf("Batteries", "Milk", "Eggs", "Bread", "Tea")
        fun text(language: AppLanguage, ahead: List<TodayReminderInfo>, untimed: Int) =
            morningSummaryText(context.inLanguage(language), ahead, stayed = 0, untimed = names.take(untimed))!!.let { it.title to it.body }

        assertEquals(
            listOf(
                "Batteries" to "1 task without a time",
                "Batteries, and 2 more" to "3 tasks without a time",
                "Call at 19:00" to "1 task for today, and 2 more without a time",
            ),
            listOf(text(AppLanguage.English, emptyList(), 1), text(AppLanguage.English, emptyList(), 3), text(AppLanguage.English, call, 2)),
        )
        assertEquals(
            listOf(
                "Batteries" to "1 задача без времени",
                "Batteries и ещё 2" to "3 задачи без времени",
                "Batteries и ещё 4" to "5 задач без времени",
                "Call в 19:00" to "На сегодня 1 задача, и ещё 2 без времени",
            ),
            listOf(1, 3, 5).map { text(AppLanguage.Russian, emptyList(), it) } + text(AppLanguage.Russian, call, 2),
        )
        assertEquals(
            listOf(
                "Batteries" to "1 टास्क, बिना समय के",
                "Batteries, और 2" to "3 टास्क, बिना समय के",
                "Call 19:00 पर" to "आज 1 टास्क, और 2 बिना समय के",
            ),
            listOf(text(AppLanguage.Hindi, emptyList(), 1), text(AppLanguage.Hindi, emptyList(), 3), text(AppLanguage.Hindi, call, 2)),
        )
    }

    @Test
    fun text_whatStayed_isAskedAbout_beforeUntimedTasks() {
        val english = context.inLanguage(AppLanguage.English)
        assertEquals(
            morningSummaryText(english, emptyList(), 2),
            morningSummaryText(english, emptyList(), 2, untimed = listOf("Batteries")),
        )
    }

    // ─── The word given in the onboarding: open tasks bring a summary, also without a time ───

    @Test
    fun untimedInboxTask_bringsTheSummary_atWhateverTimeItWasChosen() = runBlocking {
        for (time in listOf("08:00", "21:30")) {
            now = at("2026-12-25T$time").also { minutes = time.take(2).toInt() * 60 + time.takeLast(2).toInt() }
            prefs.markMorningHandled("")
            notifications.cancelAll()
            putInInbox(task("Buy batteries", null), task("Milk", null), task("Eggs", null))
            summary.onAlarm()
            assertEquals("Buy batteries, and 2 more" to "3 tasks without a time", shown().title() to shown().text(), time)
            assertEquals(listOf("Open Inbox"), shown().actions.map { it.title.toString() })
            assertEquals("MorningSummaryInbox", destinationOfTap(), "the plan says tasks without a date, Today shows none")
        }
    }

    @Test
    fun timedTask_isCountedWithTheUntimedOnes_evenRightBeforeItsReminder() = runBlocking {
        put(task("Dentist", "2026-12-25T09:00"))
        putInInbox(task("Buy batteries", null))
        summary.onAlarm()
        assertEquals("Dentist at 09:00" to "1 task for today, and 1 more without a time", shown().title() to shown().text())
    }

    @Test
    fun inbox_onlyDoneDatedAndFolderRows_isAnEmptyDay_theFirstOneToo() = runBlocking {
        val repeating = task("Tablets", null)
            .withRepeatRule(ReminderRepeatRule(RepeatType.DAILY), 9 * 60, ms("2026-12-26T09:00"))
        putInInbox(
            task("Done", null).withChecked(true, 5L),
            task("Tomorrow", "2026-12-26T09:00"),
            repeating,
            ChecklistFillItem(text = "Folder", checked = false, templateItemId = "folder"),
        )
        inbox = inbox!!.copy(items = listOf(ChecklistItem(text = "Folder", type = ChecklistNodeType.FOLDER).withId("folder")))
        summary.onAlarm()
        assertEquals(0, notifications.activeNotifications.size)
        assertEquals(emptyList(), errors.toList())
    }

    @Test
    fun singleTask_thatRingsWithinTwoHours_isNotAnnouncedTwice() = runBlocking {
        for ((time, due) in listOf("2026-12-25T08:00" to "2026-12-25T10:00", "2026-12-26T06:30" to "2026-12-26T07:00")) {
            now = at(time)
            put(task("Dentist", due))
            summary.onAlarm()
            assertEquals(0, notifications.activeNotifications.size, time)
            assertTrue(!prefs.canShowOn(time.take(10)), "its own reminder is the message of this morning")
        }
    }

    @Test
    fun singleTask_laterThanTwoHours_orWithItsAlarmOff_isAnnounced() = runBlocking {
        put(task("Dentist", "2026-12-25T10:01"))
        summary.onAlarm()
        assertEquals("Dentist at 10:01", shown().title())

        notifications.cancelAll()
        now = at("2026-12-26T08:00")
        put(task("Silent", "2026-12-26T09:00").withAlarmEnabled(false))
        summary.onAlarm()
        assertEquals("Silent at 09:00", shown().title())
    }

    @Test
    fun sample_isTheRealNotification() = runBlocking {
        val sample = AndroidMorningSummarySample(context, languages)
        for (choice in listOf(AppLanguage.English, AppLanguage.Russian, AppLanguage.Hindi)) {
            language = choice
            prefs.markMorningHandled("")
            put()
            putInInbox(task("Buy batteries", null))
            summary.onAlarm()
            assertEquals(shown().title() to shown().text(), sample.of("Buy batteries", null).let { it.title to it.body })

            prefs.markMorningHandled("")
            putInInbox()
            put(task("Call Mum", "2026-12-25T19:00"))
            summary.onAlarm()
            assertEquals(shown().title() to shown().text(), sample.of("Call Mum", ms("2026-12-25T19:00")).let { it.title to it.body })
        }
        language = AppLanguage.English
        assertEquals(MorningSummaryMessage("Call Mum at 19:00", "1 task for today"), sample.of("Call Mum", ms("2026-12-25T19:00")))
    }

    // ─── The alarm ───

    @Test
    fun alarm_showsTheSummaryOnce_andTakesTheDay() = runBlocking {
        put(task("Dentist", "2026-12-25T10:00"), task("Old", "2026-12-24T09:00"), task("Older", "2026-12-23T09:00"))
        summary.onAlarm()
        summary.onAlarm()

        val shown = shown()
        assertEquals("Dentist at 10:00", shown.title())
        assertEquals(listOf("Move all 2", "Open today"), shown.actions.map { it.title.toString() })
        assertEquals(listOf("push_received"), background.map { it.first })
        assertEquals("morning_summary", background.single().second["push_type"])
        assertTrue(!prefs.canShowOn("2026-12-25"), "no nudge of ours today")
        assertEquals(2, rearmed)
    }

    @Test
    fun alarm_namesATaskTickedYesterday_thatIsDueAgain() = runBlocking {
        now = at("2027-01-15T08:00")
        val tablets = task("Tablets", null)
            .withRepeatRule(ReminderRepeatRule(RepeatType.DAILY), 21 * 60, at("2027-01-15T21:00").toEpochMilliseconds())
        put(tablets.withChecked(true, at("2027-01-14T21:05").toEpochMilliseconds()))
        summary.onAlarm()
        assertEquals("Tablets at 21:00", shown().title())
        assertEquals(emptyList(), errors.toList())
    }

    @Test
    fun alarm_emptyDay_sendsNothing_andLeavesTheDayFree() = runBlocking {
        put(task("Tomorrow", "2026-12-26T09:00"), task("Undated", null))
        summary.onAlarm()
        assertEquals(0, notifications.activeNotifications.size)
        assertTrue(prefs.canShowOn("2026-12-25"))
        assertTrue(prefs.isMorningHandledOn("2026-12-25"))
        assertEquals(emptyList(), background.toList())
    }

    @Test
    fun alarm_turnedOffMeanwhile_showsNothing() = runBlocking {
        put(task("Dentist", "2026-12-25T17:00"))
        minutes = null
        summary.onAlarm()
        assertEquals(0, notifications.activeNotifications.size)
    }

    @Test
    fun alarm_afterANudgeOfTheSameDay_takesItsPlace() = runBlocking {
        put(task("Dentist", "2026-12-25T17:00"))
        notifications.notify(
            RetentionPushReceiver.RETENTION_NOTIFICATION_ID,
            Notification.Builder(context, ReminderReceiver.CHANNEL_ID).setSmallIcon(android.R.drawable.ic_dialog_info).build(),
        )
        prefs.markShown("2026-12-25")
        summary.onAlarm()
        assertEquals("Dentist at 17:00", shown().title())
    }

    // ─── The buttons ───

    @Test
    fun moveAll_movesThem_setsTheirAlarms_andASecondTapChangesNothing() = runBlocking {
        val old = task("Old", "2026-12-24T18:00")
        val older = task("Older", "2026-12-23T09:00")
        put(old, older)
        summary.onAlarm()
        val batch = now.toEpochMilliseconds()

        summary.onMoveAll(batch)
        val moved = mapOf(old.id to ms("2026-12-25T18:00"), older.id to ms("2026-12-25T09:00"))
        assertEquals(moved, fill.items.associate { it.id to it.reminderAt!! })
        assertEquals(moved, alarms)
        summary.onMoveAll(batch)

        assertEquals(moved, alarms)
        assertEquals("Moved to today" to "2 tasks are in today's list", shown().title() to shown().text())
        assertEquals(listOf("Undo", "Open today"), shown().actions.map { it.title.toString() })
        assertEquals(emptyList(), inSession.toList(), "no Activity here: an in-session event starts a phantom session")
        assertEquals(listOf(2, 0), background.filter { it.first == "push_action_tapped" }.map { it.second["item_count"] })
    }

    @Test
    fun undo_putsThemBack_andShowsTheSummaryAgain_alsoAfterASecondTap() = runBlocking {
        val old = task("Old", "2026-12-24T18:00")
        val older = task("Older", "2026-12-23T09:00")
        put(old, older)
        val batch = now.toEpochMilliseconds()
        summary.onMoveAll(batch)

        summary.onUndo(batch)
        assertEquals(listOf(old, older), fill.items)
        assertEquals(emptyMap(), alarms)
        summary.onUndo(batch)

        assertEquals("2 tasks left from yesterday", shown().title())
        assertEquals("Move all 2", shown().actions.first().title.toString())
        assertEquals(emptyList(), errors.toList())
    }

    @Test
    fun undo_ofTasksChangedSince_saysSo() = runBlocking {
        val old = task("Old", "2026-12-24T18:00")
        put(old)
        val batch = now.toEpochMilliseconds()
        summary.onMoveAll(batch)
        put(fill.items.single().withChecked(true, 5L))
        summary.onUndo(batch)
        assertEquals("Couldn't undo", shown().title())
    }

    @Test
    fun moveAll_ofTasksDoneMeanwhile_orFailed_isAnswered() = runBlocking {
        val old = task("Old", "2026-12-24T18:00")
        val batch = now.toEpochMilliseconds()
        put(old.withChecked(true, 5L))
        summary.onMoveAll(batch)
        assertEquals("Nothing left to move", shown().title())

        put(old)
        brokenWrite = true
        summary.onMoveAll(batch)
        assertEquals("Couldn't move the tasks", shown().title())
        assertEquals(listOf("Move to today", "Open today"), shown().actions.map { it.title.toString() })
    }

    @Test
    fun openToday_isAPushTap_onTheTodayScreen() = runBlocking {
        put(task("Dentist", "2026-12-25T17:00"))
        summary.onAlarm()
        val intent = Shadows.shadowOf(shown().contentIntent)
        assertTrue(intent.isImmutable)
        assertTrue(PushAnalytics.isPushIntent(intent.savedIntent))
        assertEquals(MainActivity::class.java.name, intent.savedIntent.component?.className)
        assertEquals("MorningSummary", destinationOfTap())
    }

    private fun destinationOfTap(): String? =
        Shadows.shadowOf(shown().contentIntent).savedIntent.getStringExtra("desk_widget_destination")

    // ─── The free reminder limit ───

    private fun freeLimit(limit: Int) {
        limits = UserLimits(5, 5, 0, isPremium = false, maxRecurringReminders = limit)
    }

    private fun putOneAheadAndTwoStayed() =
        put(task("Dentist", "2026-12-25T10:00"), task("Old", "2026-12-24T09:00"), task("Older", "2026-12-23T09:00"))

    @Test
    fun alarm_withoutRoomForAll_doesNotOfferToMove() = runBlocking {
        putOneAheadAndTwoStayed()
        freeLimit(2)
        summary.onAlarm()
        assertEquals("2 tasks left from yesterday", shown().text())
        assertEquals(listOf("Open today"), shown().actions.map { it.title.toString() })
    }

    @Test
    fun alarm_withRoomForAll_offersToMove() = runBlocking {
        putOneAheadAndTwoStayed()
        freeLimit(3)
        summary.onAlarm()
        assertEquals(listOf("Move all 2", "Open today"), shown().actions.map { it.title.toString() })
    }

    @Test
    fun moveAll_withoutRoom_movesNothingAndSaysSo_untilThereIsRoom() = runBlocking {
        putOneAheadAndTwoStayed()
        val before = fill.items
        val batch = now.toEpochMilliseconds()
        freeLimit(2)
        summary.onMoveAll(batch)

        assertEquals(before, fill.items)
        assertEquals(emptyMap(), alarms)
        assertEquals("Not enough free reminders", shown().title())
        assertEquals(listOf("Open today"), shown().actions.map { it.title.toString() })
        assertEquals("move_all_limit" to 2, background.last().second.let { it["action"] to it["item_count"] })

        limits = UserLimits(5, 5, 0, isPremium = true)
        summary.onMoveAll(batch)
        assertEquals("Moved to today", shown().title())
        assertEquals(2, alarms.size)
    }

    @Test
    fun text_withoutRoom_doesNotAsk() {
        val english = context.inLanguage(AppLanguage.English)
        assertEquals("Open the app to choose what to move.", morningSummaryText(english, emptyList(), 2, canMove = false)!!.body)
    }

    // ─── The weekly digest ───

    @Test
    fun digest_isReplacedWhileTheSummaryIsOn_andUnchangedWhileOff() {
        lists = listOf(Checklist(id = 1L, name = "Home", items = emptyList()))
        withReceiver {
            // Handled today, so that only the replacement can hold the digest back.
            runBlocking { prefs.markMorningHandled(localDayKey(Clock.System.now())) }
            minutes = 480
            send(RetentionPushReceiver.ACTION_RETENTION_DIGEST)
            assertEquals(0, notifications.activeNotifications.size)
            minutes = null
            send(RetentionPushReceiver.ACTION_RETENTION_DIGEST)
            assertEquals(1, notifications.activeNotifications.size)
        }
    }

    // ─── The day-one comeback ───

    @Test
    fun comeback_withoutASummary_isShown() = comeback(at = null) {
        assertEquals("comeback", background.last { it.first == "push_received" }.second["push_type"])
        assertEquals(1, notifications.activeNotifications.size)
    }

    @Test
    fun comeback_beforeTheSummary_isNotSent() = comeback(at = 14 * 60) {
        assertEquals(0, notifications.activeNotifications.size)
        assertEquals("frequency_cap", background.last().second["reason"])
    }

    @Test
    fun comeback_afterTheSummary_isNotSent() = comeback(
        at = 11 * 60,
        before = {
            putInInbox(task("Buy batteries", null))
            summary.onAlarm()
        },
    ) {
        assertEquals("Buy batteries", shown().title())
        assertEquals("frequency_cap", background.last().second["reason"])
    }

    /** The receiver reads the real clock: the zone is moved so that it is between 12:00 and 13:00 there. */
    private fun comeback(at: Int?, before: suspend () -> Unit = {}, then: () -> Unit) {
        val utcHour = (System.currentTimeMillis() / 3_600_000L % 24).toInt()
        TimeZone.setDefault(TimeZone.getTimeZone("GMT%+03d:00".format(12 - utcHour)))
        now = Clock.System.now()
        minutes = at
        lists = listOf(Checklist(id = PROJECT, name = "Flat", items = emptyList()))
        withReceiver {
            runBlocking {
                prefs.markComebackScheduled(PROJECT, armedAtMs = 1L, fireAtMs = 1L)
                before()
            }
            send(RetentionPushReceiver.ACTION_RETENTION_COMEBACK)
            then()
        }
    }

    private fun withReceiver(work: () -> Unit) {
        val timing = PushTimingResolver(NoRemoteConfig, prefs, analytics, logger)
        startKoin {
            modules(
                module {
                    single { context }
                    single<ChecklistRepository> { repository }
                    single { prefs }
                    single { timing }
                    single<MorningSummaryRepository> { settings }
                    single { RetentionPushScheduler(context, timing, settings, prefs) }
                    single<AnalyticsTracker> { analytics }
                    single<AppLogger> { this@MorningSummaryTest.logger }
                },
            )
        }
        val receiver = RetentionPushReceiver()
        val actions = IntentFilter(RetentionPushReceiver.ACTION_RETENTION_DIGEST).apply { addAction(RetentionPushReceiver.ACTION_RETENTION_COMEBACK) }
        context.registerReceiver(receiver, actions, Context.RECEIVER_NOT_EXPORTED)
        try {
            work()
        } finally {
            context.unregisterReceiver(receiver)
            stopKoin()
        }
    }

    private fun send(action: String) {
        context.sendBroadcast(Intent(action).setPackage(context.packageName))
        repeat(20) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(25)
        }
    }

    // ─── The scheduler ───

    @Test
    fun rearm_setsOneAlarm_atTheChosenTime_andOffCancelsIt() = runBlocking {
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        fun set() = Shadows.shadowOf(alarmManager).scheduledAlarms.map { Instant.fromEpochMilliseconds(it.triggerAtMs) }
        val scheduler = RetentionPushScheduler(context, PushTimingResolver(NoRemoteConfig, prefs, analytics, logger), settings, prefs)
        prefs.markMorningHandled(localDayKey(Clock.System.now()))
        scheduler.rearm()
        scheduler.rearm()
        val alarm = set().single()
        assertTrue(alarm > Clock.System.now() && alarm < Clock.System.now() + 49.hours)
        val local = java.time.Instant.ofEpochMilli(alarm.toEpochMilliseconds()).atZone(java.time.ZoneId.systemDefault())
        assertEquals(8 to 0, local.hour to local.minute)
        minutes = null
        scheduler.rearm()
        assertEquals(emptyList(), set())
    }

    @Test
    fun turningItOn_isOneCall_thatSetsTheAlarmToTheChosenTime() = runBlocking {
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        lateinit var scheduler: RetentionPushScheduler
        val repository = MorningSummaryRepositoryImpl(AppDatastore(InMemoryStore()), logger) { scheduler }
        scheduler = RetentionPushScheduler(context, PushTimingResolver(NoRemoteConfig, prefs, analytics, logger), repository, prefs)
        for (time in listOf(8 * 60, 21 * 60 + 30)) {
            repository.setTimeMinutes(time)
            assertEquals(time, repository.timeMinutes.first())
            val alarm = Shadows.shadowOf(alarmManager).scheduledAlarms.single().triggerAtMs
            assertTrue(alarm > System.currentTimeMillis())
            val local = java.time.Instant.ofEpochMilli(alarm).atZone(java.time.ZoneId.systemDefault())
            assertEquals(time, local.hour * 60 + local.minute)
        }
        assertEquals(emptyList(), errors.toList())
    }

    // ─── Helpers ───

    private fun at(local: String): Instant = LocalDateTime.parse(local).toInstant(kotlinx.datetime.TimeZone.of("Europe/Berlin"))
    private fun ms(local: String) = at(local).toEpochMilliseconds()
    private fun task(text: String, due: String?) = ChecklistFillItem(text = text, checked = false).withReminderAt(due?.let(::ms))
    private fun put(vararg items: ChecklistFillItem) {
        fill = fill.copy(items = items.toList())
    }

    private fun putInInbox(vararg items: ChecklistFillItem) {
        inbox = Checklist(id = INBOX, name = "Inbox", items = emptyList(), isInbox = true)
        inboxTasks = items.toList()
    }

    private fun infos(): List<TodayReminderInfo.ItemLevel> = fill.items.filter { !it.checked && it.dueAt() != null }.map {
        TodayReminderInfo.ItemLevel(1L, "Home", fill.id, it.id, it.text, it.dueAt()!!, isRecurring = false, alarmEnabled = it.alarmEnabled)
    }

    private fun ChecklistFillItem.dueAt() = reminderAt ?: repeatNextAt

    private fun info(text: String, due: String) =
        TodayReminderInfo.ItemLevel(1L, "Home", 10L, text, text, ms(due), isRecurring = false)

    private fun shown(): Notification = assertNotNull(notifications.activeNotifications.singleOrNull()).notification
    private fun Notification.title() = extras.getCharSequence(Notification.EXTRA_TITLE).toString()
    private fun Notification.text() = extras.getCharSequence(Notification.EXTRA_TEXT).toString()

    private inline fun <reified T> proxy(crossinline answer: (String, Array<Any?>) -> Any?): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { self, method, args ->
            when (method.name) {
                "hashCode" -> System.identityHashCode(self)
                "equals" -> self === args[0]
                "toString" -> T::class.java.simpleName
                else -> answer(method.name, args ?: emptyArray())
            }
        } as T

    private companion object {
        const val INBOX = 7L
        const val PROJECT = 8L
    }

    private object NoRemoteConfig : RemoteConfigProvider {
        override suspend fun fetchAndActivate() = true
        override fun getBoolean(key: String, defaultValue: Boolean) = defaultValue
        override fun getString(key: String, defaultValue: String) = defaultValue
        override fun getLong(key: String, defaultValue: Long) = defaultValue
    }

    private class InMemoryStore : DataStore<Preferences> {
        private val state = MutableStateFlow<Preferences>(mutablePreferencesOf())
        override val data: Flow<Preferences> get() = state
        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
            transform(state.value).also { state.value = it }
    }
}
