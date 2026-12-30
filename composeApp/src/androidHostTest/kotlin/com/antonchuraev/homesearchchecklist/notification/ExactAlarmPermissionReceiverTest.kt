package com.antonchuraev.homesearchchecklist.notification

import android.app.AlarmManager
import android.app.Application
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Looper
import android.util.SizeF
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.RemoteViews
import android.widget.TextView
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkManager
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppLanguage
import com.antonchuraev.homesearchchecklist.core.datastore.api.LanguageRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistDao
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistEntity
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistFillDao
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistFillEntity
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistReminderInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistRepeatInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ItemReminderInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.usecase.RecoverRecurringRemindersUseCase
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.widget.data.WidgetRepository
import com.antonchuraev.homesearchchecklist.widget.data.WidgetStateManager
import com.antonchuraev.homesearchchecklist.widget.desk.DeskWidgetAlarm
import com.antonchuraev.homesearchchecklist.widget.desk.DeskWidgetKinds
import com.antonchuraev.homesearchchecklist.widget.desk.updateDeskWidgets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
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
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowAlarmManager
import org.robolectric.shadows.ShadowAppWidgetManager
import java.lang.reflect.Proxy
import java.time.Duration
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The user allows exact alarms while reminders are already set: each of them must ring on time from then on.
 * SDK 33 keeps this widget's Glance session apart from those of the widget tests, which run on 34 and outlive them.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "en-rUS-w411dp-h891dp-xhdpi", application = Application::class, shadows = [ExactAlarmPermissionReceiverTest.Launcher::class])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ExactAlarmPermissionReceiverTest {

    /** Keeps what the app sends: Robolectric's own shadow shows the smallest size only. */
    @Implements(AppWidgetManager::class)
    class Launcher : ShadowAppWidgetManager() {
        @Implementation
        override fun updateAppWidget(appWidgetId: Int, views: RemoteViews) {
            sent = views
        }
    }

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val alarms = Shadows.shadowOf(context.getSystemService(Context.ALARM_SERVICE) as AlarmManager)
    private val errors = CopyOnWriteArrayList<Pair<String, Throwable?>>()
    private var listsFail = false

    // The real clock: whoever sets the alarms skips what has passed.
    private val start = System.currentTimeMillis()
    private val dentist = ChecklistFillItem(text = "Call the dentist", checked = false).withReminderAt(start + 30 * MINUTE)
    private val plants = ChecklistFillItem(text = "Water the plants", checked = false).withRepeatRule(DAILY, 0, start + 5 * HOUR)
    private val passed = ChecklistFillItem(text = "Pay the rent", checked = false).withReminderAt(start - HOUR)

    private val repository = fake<ChecklistRepository> { name ->
        when (name) {
            "getActiveReminders" -> if (listsFail) error("no lists") else listOf(ChecklistReminderInfo(1L, "Home", start + 3 * HOUR))
            "getPastDueRepeatSchedules" -> emptyList<ChecklistRepeatInfo>()
            "reopenDoneRepeats" -> false
            "getActiveRepeatSchedules" -> listOf(ChecklistRepeatInfo(1L, "Home", start + 4 * HOUR, DAILY, 0))
            "getAllItemRemindersForRescheduling" -> listOf(dentist, plants, passed).map {
                ItemReminderInfo(1L, 11L, it.id, it.reminderAt, it.repeatRule, it.repeatNextAt, it.repeatOccurrenceCount)
            }
            else -> error("ChecklistRepository.$name")
        }
    }
    private val scheduler = ReminderScheduler(context, repository)
    private val receiver = ExactAlarmPermissionReceiver()

    @Before
    fun setUp() {
        sent = null
        Locale.setDefault(Locale.US)
        val list = ChecklistEntity(id = 1L, name = "Home", items = emptyList())
        val fill = ChecklistFillEntity(id = 11L, checklistId = 1L, name = "Home", coverImagePath = null, createdAt = 0L, isDefault = true, items = listOf(dentist))
        startKoin {
            modules(
                module {
                    single<ChecklistRepository> { repository }
                    single<ChecklistReminderScheduler> { scheduler }
                    single { RecoverRecurringRemindersUseCase(get(), get()) }
                    single<AppLogger> { Logger() }
                    single { WidgetStateManager(context) }
                    single<LanguageRepository> { English }
                    single {
                        WidgetRepository(
                            fake<ChecklistDao> { if (it == "getById") list else if (it == "observeChecklistById") flowOf(list) else flowOf(listOf(list)) },
                            fake<ChecklistFillDao> { if (it == "observeAllDefaultFills") flowOf(listOf(fill)) else flowOf(fill) },
                            scheduler,
                        )
                    }
                },
            )
        }
        context.registerReceiver(receiver, IntentFilter(AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED), Context.RECEIVER_NOT_EXPORTED)
        // Set without the permission, as the app does it.
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        scheduler.scheduleReminder(1L, start + 3 * HOUR)
        scheduler.scheduleRepeat(1L, start + 4 * HOUR)
        scheduler.scheduleItemReminder(1L, 11L, dentist.id, start + 30 * MINUTE)
        scheduler.scheduleItemRepeat(1L, 11L, plants.id, start + 5 * HOUR)
        assertEquals(ALL.map { "$it inexact" }, set())
    }

    @After
    fun tearDown() {
        context.unregisterReceiver(receiver)
        stopKoin()
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
    }

    @Test
    fun everyReminderIsSetAnewAsExact() {
        allow()
        waitWhile { set() != ALL.map { "$it exact" } }
        assertEquals(ALL.map { "$it exact" }, set())
        assertEquals(emptyList(), errors)
    }

    /** One part that fails is reported, and does not keep the others inexact. */
    @Test
    fun aFailureIsReportedAndStopsNothingElse() {
        listsFail = true
        allow()
        val expected = listOf("item exact", "list inexact", "list repeat exact", "item repeat exact")
        waitWhile { set() != expected || errors.isEmpty() }
        assertEquals(expected, set())
        assertEquals("no lists", errors.single().second?.message)
    }

    /** Taking the permission away cancels the exact alarms and kills the process; its next start does this. */
    @Test
    fun theNextStartWithoutThePermissionSetsThemInexact() = runBlocking {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        rescheduleAllReminders(GlobalContext.get())
        assertEquals(ALL.map { "$it exact" }, set())
        assertTrue(ExactItemAlarms.current.value.rings(dentist.id, start + 30 * MINUTE))

        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        alarms.scheduledAlarms.toList().forEach { (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(it.operation!!) }
        assertEquals(emptyList(), set())
        rescheduleAllReminders(GlobalContext.get())
        assertEquals(ALL.map { "$it inexact" }, set())
        assertFalse(ExactItemAlarms.current.value.rings(dentist.id, start + 30 * MINUTE))
    }

    @Test
    fun theWidgetStartsTheCountdownByItself() {
        if (!WorkManager.isInitialized()) {
            WorkManager.initialize(context, Configuration.Builder().setDefaultProcessName(Application.getProcessName()).build())
        }
        val manager = AppWidgetManager.getInstance(context)
        Shadows.shadowOf(manager).addBoundWidget(1, AppWidgetProviderInfo().apply { provider = ComponentName(context, DeskWidgetKinds.receiverFor(DeskTileKind.NextReminder)) })
        CoroutineScope(Dispatchers.Default).launch { updateDeskWidgets(context, GlanceAppWidgetManager(context).getGlanceIdBy(1)) }
        waitWhile { "Call the dentist" !in texts() }
        assertTrue("Call the dentist" in texts() && texts().none { it.startsWith("in ") }, texts().toString())

        allow()
        waitWhile { texts().none { it.startsWith("in ") } }
        assertTrue(texts().any { it.startsWith("in 29:") || it.startsWith("in 30:") }, texts().toString())

        // The permission is taken away, and the process starts anew.
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        CoroutineScope(Dispatchers.Default).launch {
            val items = rescheduleAllReminders(GlobalContext.get())
            DeskWidgetAlarm.startedWithoutExactAlarms(context, items.mapNotNull { it.reminderAt })
        }
        waitWhile { texts().any { it.startsWith("in ") } }
        assertTrue("Call the dentist" in texts() && texts().none { it.startsWith("in ") }, texts().toString())
    }

    private fun allow() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        context.sendBroadcast(Intent(AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED))
    }

    /** The reminders' alarms by the time they ring at, without the widgets' own. */
    private fun set(): List<String> = alarms.scheduledAlarms
        .filter { Shadows.shadowOf(it.operation).savedIntent.component?.className == ReminderReceiver::class.java.name }
        .sortedBy { it.triggerAtMs }
        .map { alarm ->
            val name = when (Shadows.shadowOf(alarm.operation).savedIntent.action) {
                ReminderReceiver.ACTION_REMINDER_FIRE -> "list"
                ReminderReceiver.ACTION_REPEAT_FIRE -> "list repeat"
                ReminderReceiver.ACTION_ITEM_REMINDER_FIRE -> "item"
                else -> "item repeat"
            }
            "$name ${if (alarm.windowLengthMs == 0L) "exact" else "inexact"}"
        }

    /** As a launcher shows it on two rows of four columns. */
    private fun texts(): List<String> {
        val views = sent ?: return emptyList()
        val apply = RemoteViews::class.java.methods.first { it.name == "apply" && it.parameterTypes.lastOrNull() == SizeF::class.java && it.parameterCount == 4 }
        return (apply.invoke(views, context, FrameLayout(context), null, SizeF(270f, 180f)) as View).texts()
    }

    private fun View.texts(): List<String> = when (this) {
        is ViewGroup -> (0 until childCount).flatMap { getChildAt(it).texts() }
        is TextView -> listOf(text.toString())
        else -> emptyList()
    }

    /** The receiver's work and the widget's session need the main thread, which is this one. */
    private fun waitWhile(waiting: () -> Boolean) {
        val until = System.nanoTime() + 15_000_000_000L
        while (System.nanoTime() < until) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
            if (!waiting()) return
            Thread.sleep(50)
        }
    }

    private inner class Logger : AppLogger {
        override fun debug(tag: String, message: String) = Unit
        override fun info(tag: String, message: String) = Unit
        override fun warning(tag: String, message: String) = Unit
        override fun error(tag: String, message: String, throwable: Throwable?) {
            errors += "$tag: $message" to throwable
        }
    }

    private object English : LanguageRepository {
        override val language: Flow<AppLanguage> = flowOf(AppLanguage.System)
        override suspend fun setLanguage(language: AppLanguage) = Unit
    }

    private companion object {
        const val MINUTE = 60_000L
        const val HOUR = 60 * MINUTE
        val DAILY = ReminderRepeatRule(RepeatType.DAILY)
        val ALL = listOf("item", "list", "list repeat", "item repeat")

        @Volatile
        var sent: RemoteViews? = null

        inline fun <reified T : Any> fake(crossinline answer: (String) -> Any?): T =
            Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, _ -> answer(method.name) } as T
    }
}
