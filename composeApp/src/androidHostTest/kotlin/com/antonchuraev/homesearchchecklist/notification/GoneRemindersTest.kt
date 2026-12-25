package com.antonchuraev.homesearchchecklist.notification

import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.antonchuraev.homesearchchecklist.MainActivity
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistDao
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistEntity
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistFillDao
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistFillEntity
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistTransactionRunner
import com.antonchuraev.homesearchchecklist.feature.checklist.data.repository.ChecklistRepositoryImpl
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.usecase.RecoverRecurringRemindersUseCase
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
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.assertEquals

/** A reminder that has rung leaves the shade once its task is done or deleted, wherever that happens. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class GoneRemindersTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val notifications = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val errors = CopyOnWriteArrayList<String>()
    private val receiver = ReminderReceiver()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val now = System.currentTimeMillis()

    // The tables; as in Room, any write to one makes its queries emit again, whether their rows changed or not.
    private val lists = ConcurrentHashMap(listOf(1L, 2L).associateWith { ChecklistEntity(id = it, name = "List $it", items = emptyList(), reminderAt = System.currentTimeMillis() - 1_000L) })
    private val rows = ConcurrentHashMap<Long, ChecklistFillEntity>()
    private val listWrites = MutableStateFlow(0)
    private val rowWrites = MutableStateFlow(0)

    private val checklistDao = proxy<ChecklistDao> { method, args ->
        when (method.name) {
            "observeChecklistById" -> listWrites.map { lists[args[0]] }
            "getById" -> lists[args[0]]?.takeUnless { it.isDeleted }
            "softDelete" -> lists.computeIfPresent(args[0] as Long) { _, list -> list.copy(isDeleted = true) }.also { listWrites.value++ }.let { }
            "touchForSync", "updateReminder" -> { listWrites.value++; Unit }
            "getDeletedIds" -> lists.values.filter { it.isDeleted }.map { it.id }
            "getAllActive" -> lists.values.filterNot { it.isDeleted }
            "getAllProjectsOrderedByPosition", "getActiveReminders", "getActiveRepeatSchedules", "getPastDueRepeatSchedules" -> emptyList<Any>()
            // Fields of the repository; nobody collects them here.
            "observeChecklistRows", "observeProjectRows", "observeWeeklyChecklistCount" -> emptyFlow<Any>()
            else -> error("ChecklistDao.${method.name}")
        }
    }
    private val fillDao = proxy<ChecklistFillDao> { method, args ->
        when (method.name) {
            "observeFillsByChecklistId" -> rowWrites.map { rows.values.filter { it.checklistId == args[0] } }
            "getById" -> rows[args[0]]
            "getAllDefaultFills" -> rows.values.filter { it.isDefault }
            "getAllLiveFills" -> rows.values.filterNot { it.isDeleted }
            "getAllFillsByChecklistId" -> rows.values.filter { it.checklistId == args[0] }
            "getDefaultFillByChecklistId" -> rows.values.find { it.checklistId == args[0] && it.isDefault }
            "insert" -> (args[0] as ChecklistFillEntity).let { rows[it.id] = it; rowWrites.value++; it.id }
            "deleteById" -> { rows.remove(args[0]); rowWrites.value++; Unit }
            else -> error("ChecklistFillDao.${method.name}")
        }
    }
    private val repository = ChecklistRepositoryImpl(checklistDao, fillDao, proxy { _, _ -> Unit }, proxy { _, _ -> Unit }, ChecklistTransactionRunner { it() }, Logger())
    private val scheduler = ReminderScheduler(context, repository)
    private val widgets = WidgetRepository(checklistDao, fillDao, scheduler)

    private val gym = task("Gym")
    private val milk = task("Milk")
    private val bread = task("Bread")

    @Before
    fun setUp() {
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
        rows[11L] = fill(11L, 1L, gym, milk)
        rows[12L] = fill(12L, 1L, task("Eggs")).copy(isDefault = false)
        rows[21L] = fill(21L, 2L, bread)
        ReminderReceiver.createNotificationChannel(context)
        Shadows.shadowOf(context.packageManager).addActivityIfNotPresent(ComponentName(context, MainActivity::class.java))
        Shadows.shadowOf(context as Application).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val filter = IntentFilter().apply { ACTIONS.forEach(::addAction) }
        context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        // A push: none of ours to take down.
        notifications.notify(PUSH, Notification.Builder(context, ReminderReceiver.CHANNEL_ID).setSmallIcon(android.R.drawable.ic_dialog_info).setContentText("Push").build())
    }

    @After
    fun tearDown() {
        scope.cancel()
        context.unregisterReceiver(receiver)
        stopKoin()
    }

    /** As GistiApplication does on every start of the process. */
    private fun watch() {
        scope.launch { takeDownGoneReminders(context, checklistDao, fillDao, Logger()) }
        settle()
    }

    @Test
    fun aDoneTasksReminderGoesAndDoesNotComeBack() {
        watch()
        ringItems(11L to gym, 11L to milk)
        assertEquals(listOf("Gym", "Milk", "Push"), shown())

        // The launcher's tick writes past the repository, to the fills only.
        runBlocking { widgets.toggleItem(1L, 11L, -1, gym.id, checked = true) }
        settle()
        assertEquals(listOf("Milk", "Push"), shown())

        runBlocking { widgets.toggleItem(1L, 11L, -1, gym.id, checked = false) }
        settle()
        assertEquals(listOf("Milk", "Push"), shown())
    }

    /** Written the way the chat deletes: it tells the scheduler nothing. */
    @Test
    fun aDeletedTasksReminderGoes() {
        watch()
        ringItems(11L to gym, 11L to milk)
        runBlocking { repository.getFillById(11L)!!.let { f -> repository.updateFill(f.copy(items = f.items.filterNot { it.id == gym.id })) } }
        settle()
        assertEquals(listOf("Milk", "Push"), shown())
    }

    @Test
    fun aDeletedFillTakesItsReminders() {
        watch()
        ringItems(11L to gym, 12L to rows.getValue(12L).items.single())
        runBlocking { repository.deleteFill(repository.getFillById(12L)!!) }
        settle()
        assertEquals(listOf("Gym", "Push"), shown())
    }

    @Test
    fun aDeletedListTakesItsOwnAndItsTasksReminders() {
        watch()
        ringItems(11L to gym, 21L to bread)
        ring(ReminderReceiver.ACTION_REMINDER_FIRE, 1L)
        ring(ReminderReceiver.ACTION_REMINDER_FIRE, 2L)
        assertEquals(5, shown().size)
        runBlocking { repository.deleteChecklist(repository.getChecklistById(1L)!!) }
        settle()
        assertEquals(listOf("Bread", "List 2", "Push"), notifications.activeNotifications.map { it.name() }.sorted())
    }

    @Test
    fun aRepeatThatHasRungStaysWhenItMovesAndIsSetAgain() {
        rows[11L] = fill(11L, 1L, gym.withRepeatRule(ReminderRepeatRule(RepeatType.DAILY), 0, now - 1_000L), milk)
        watch()
        ring(ReminderReceiver.ACTION_ITEM_REPEAT_FIRE, 1L, 11L, gym)
        assertEquals(1, rows.getValue(11L).items.first().repeatOccurrenceCount)
        runBlocking { rescheduleAllReminders(GlobalContext.get()) }
        settle()
        assertEquals(listOf("Gym", "Push"), shown())
        assertEquals(1, Shadows.shadowOf(context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).scheduledAlarms.size)

        runBlocking { widgets.toggleItem(1L, 11L, -1, gym.id, checked = true) }
        settle()
        assertEquals(listOf("Push"), shown())
        assertEquals(emptyList(), errors)
    }

    /** The process may die between the write and the shade. */
    @Test
    fun whatIsGoneBeforeTheStartGoesAtTheStart() {
        ringItems(11L to gym, 11L to milk)
        runBlocking { widgets.toggleItem(1L, 11L, -1, gym.id, checked = true) }
        watch()
        assertEquals(listOf("Milk", "Push"), shown())
    }

    private fun ringItems(vararg items: Pair<Long, ChecklistFillItem>) =
        items.forEach { (fillId, item) -> ring(ReminderReceiver.ACTION_ITEM_REMINDER_FIRE, rows.getValue(fillId).checklistId, fillId, item) }

    private fun ring(action: String, checklistId: Long, fillId: Long = -1L, item: ChecklistFillItem? = null) {
        context.sendBroadcast(
            Intent(action).putExtra(ReminderReceiver.EXTRA_CHECKLIST_ID, checklistId)
                .putExtra(ReminderReceiver.EXTRA_FILL_ID, fillId).putExtra(ReminderReceiver.EXTRA_ITEM_ID, item?.id),
        )
        settle()
    }

    private fun shown() = notifications.activeNotifications.map { it.notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString() }.sorted()

    /** A list's own notification has the list's name as its title and a count as its text. */
    private fun android.service.notification.StatusBarNotification.name(): String {
        val extras = notification.extras
        return if (id == 1 || id == 2) extras.getCharSequence(Notification.EXTRA_TITLE).toString() else extras.getCharSequence(Notification.EXTRA_TEXT).toString()
    }

    /** The receiver and the watch work on other threads, and what must stay gives nothing to wait for. */
    private fun settle() = repeat(10) {
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(10))
        Thread.sleep(50)
    }

    private fun task(text: String) = ChecklistFillItem(text = text, checked = false).withReminderAt(now - 1_000L)

    private fun fill(id: Long, checklistId: Long, vararg items: ChecklistFillItem) =
        ChecklistFillEntity(id = id, checklistId = checklistId, name = "", coverImagePath = null, items = items.toList(), createdAt = 0L, isDefault = true)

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
        const val PUSH = 990_001
        val ACTIONS = listOf(
            ReminderReceiver.ACTION_REMINDER_FIRE,
            ReminderReceiver.ACTION_REPEAT_FIRE,
            ReminderReceiver.ACTION_ITEM_REMINDER_FIRE,
            ReminderReceiver.ACTION_ITEM_REPEAT_FIRE,
        )
    }
}
