package com.antonchuraev.homesearchchecklist.widget.desk

import android.app.Application
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.os.Looper
import android.util.SizeF
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.RemoteViews
import android.widget.TextView
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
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
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTilePalette
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskExportSpec
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileBinding
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.notification.ExactItemAlarms
import com.antonchuraev.homesearchchecklist.notification.ReminderReceiver
import com.antonchuraev.homesearchchecklist.widget.data.WidgetRepository
import com.antonchuraev.homesearchchecklist.widget.data.WidgetStateManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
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
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowAlarmManager
import org.robolectric.shadows.ShadowAppWidgetManager
import java.lang.reflect.Proxy
import java.time.Duration
import java.util.Locale
import java.util.TimeZone
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Widgets redrawn on another day show that day, though the Glance sessions that drew them yesterday still live. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-rUS-w411dp-h891dp-xhdpi", shadows = [DeskWidgetNewDayTest.Launcher::class])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DeskWidgetNewDayTest {

    /** Keeps what the app sends: Robolectric's own shadow shows the smallest size only. */
    @Implements(AppWidgetManager::class)
    class Launcher : ShadowAppWidgetManager() {
        @Implementation
        override fun updateAppWidget(appWidgetId: Int, views: RemoteViews) {
            sent[appWidgetId] = views
        }
    }

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val manager = AppWidgetManager.getInstance(context)
    private var now = at(1, 8)
    private val ids = listOf(DeskTileKind.Today, DeskTileKind.NextReminder, DeskTileKind.Checklist, DeskTileKind.WeekAhead).withIndex().associate { (i, kind) -> kind to i + 1 }

    @Before
    fun setUp() {
        sent.clear()
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        Locale.setDefault(Locale.US)
        DeskWidgetMoment.clock = { now }
        if (!WorkManager.isInitialized()) {
            WorkManager.initialize(context, Configuration.Builder().setDefaultProcessName(Application.getProcessName()).build())
        }
        startKoin {
            modules(
                module {
                    single { WidgetRepository(checklistDao, fillDao, noReminders) }
                    single { WidgetStateManager(context) }
                    single<AppLogger> { Logger }
                    single { checklists }
                    single<LanguageRepository> { English }
                },
            )
        }
        ids.forEach { (kind, id) ->
            Shadows.shadowOf(manager).addBoundWidget(id, AppWidgetProviderInfo().apply { provider = ComponentName(context, DeskWidgetKinds.receiverFor(kind)) })
        }
        context.registerReceiver(DeskWidgetAlarmReceiver(), IntentFilter(DeskWidgetAlarm.ACTION_NEW_DAY), Context.RECEIVER_NOT_EXPORTED)
        context.registerReceiver(DeskWidgetClockChangeReceiver(), IntentFilter(Intent.ACTION_TIMEZONE_CHANGED).apply { addAction(Intent.ACTION_TIME_CHANGED) }, Context.RECEIVER_NOT_EXPORTED)
        // The quarter's alarm has no action of its own.
        context.registerReceiver(DeskWidgetAlarmReceiver(), IntentFilter(QUARTER), Context.RECEIVER_NOT_EXPORTED)
        context.registerReceiver(ReminderReceiver(), IntentFilter(ReminderReceiver.ACTION_ITEM_REMINDER_FIRE), Context.RECEIVER_NOT_EXPORTED)
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        // As the app does it when it sets the reminder.
        ExactItemAlarms.set(fillId = 11L, itemId = fill.items.single().id, repeat = false, atMillis = at(1, 18))
        // A list's widget knows its list from its recipe.
        CoroutineScope(Dispatchers.Default).launch {
            val placed = ids.mapValues { GlanceAppWidgetManager(context).getGlanceIdBy(it.value) }
            writeDeskSpec(context, placed.getValue(DeskTileKind.Checklist), DeskExportSpec(DeskTileKind.Checklist, DeskTileKind.Checklist.defaultSize, DeskTileBinding.Checklist(1L), sourceTileId = null))
            updateDeskWidgets(context, *placed.values.toTypedArray())
        }
    }

    @After
    fun tearDown() {
        stopKoin()
        DeskWidgetMoment.clock = System::currentTimeMillis
    }

    /** One test: the sessions, and the files they keep open, outlive it. */
    @Test
    fun aNewDayTurnsEveryWidgetWithADate() {
        waitFor(*THE_DAY)

        now = at(2, 0) + 5 * 60_000L
        context.sendBroadcast(Intent(DeskWidgetAlarm.ACTION_NEW_DAY))
        waitFor(*THE_NEXT_DAY)

        // The user sets the clock back.
        now = at(1, 8)
        context.sendBroadcast(Intent(Intent.ACTION_TIME_CHANGED))
        waitFor(*THE_DAY)

        theDayAsItGoes()

        // The user sets the clock back.
        now = at(1, 8)
        context.sendBroadcast(Intent(Intent.ACTION_TIME_CHANGED))
        waitFor(*THE_DAY)

        // Eight in the morning in London is ten in the evening on Kiritimati, and the reminder rings there tomorrow.
        now += 1_000L
        TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Kiritimati"))
        context.sendBroadcast(Intent(Intent.ACTION_TIMEZONE_CHANGED))
        waitFor(DeskTileKind.Today to "1 task", DeskTileKind.NextReminder to "tomorrow")

        // Not a day but a taller cell of the same step: the week gets room for its nearest thing.
        val week = ids.getValue(DeskTileKind.WeekAhead)
        assertEquals(false, "Book a hotel" in sent.getValue(week).texts())
        val options = Bundle().apply { putParcelableArrayList("appWidgetSizes", arrayListOf(SizeF(270f, 245f))) }
        manager.updateAppWidgetOptions(week, options)
        context.registerReceiver(DeskWeekAheadWidgetReceiver(), IntentFilter(AppWidgetManager.ACTION_APPWIDGET_OPTIONS_CHANGED), Context.RECEIVER_NOT_EXPORTED)
        context.sendBroadcast(
            Intent(AppWidgetManager.ACTION_APPWIDGET_OPTIONS_CHANGED)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, week)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_OPTIONS, options),
        )
        waitFor(DeskTileKind.WeekAhead to "Book a hotel")
    }

    /** The quarter's alarm turns the sky and starts the countdown; the reminder's own alarm ends it on the second. */
    private fun theDayAsItGoes() {
        now = at(1, 17) + 20 * 60_000L
        context.sendBroadcast(Intent(QUARTER))
        waitForMinutesLeft(40)

        // The user sets the clock forward, and back: the time left follows both.
        now = at(1, 17) + 40 * 60_000L
        context.sendBroadcast(Intent(Intent.ACTION_TIME_CHANGED))
        waitForMinutesLeft(20)
        now = at(1, 17) + 20 * 60_000L
        context.sendBroadcast(Intent(Intent.ACTION_TIME_CHANGED))
        waitForMinutesLeft(40)

        now = at(1, 17) + 45 * 60_000L
        context.sendBroadcast(Intent(QUARTER))
        waitUntil(DeskTileKind.NextReminder) { texts -> texts.any { it.startsWith("in 1") } }
        waitForGround(AppTilePalette.Blue.ground)

        now = at(1, 18) + 20L
        context.sendBroadcast(
            Intent(ReminderReceiver.ACTION_ITEM_REMINDER_FIRE)
                .putExtra(ReminderReceiver.EXTRA_CHECKLIST_ID, 1L)
                .putExtra(ReminderReceiver.EXTRA_FILL_ID, 11L)
                .putExtra(ReminderReceiver.EXTRA_ITEM_ID, fill.items.single().id),
        )
        waitUntil(DeskTileKind.NextReminder) { texts -> "Missed" in texts && texts.none { it.startsWith("in ") } }
        waitForGround(AppTilePalette.BlueEvening.ground)

        now = at(1, 22)
        context.sendBroadcast(Intent(QUARTER))
        waitForGround(AppTilePalette.BlueNight.ground)

        now = at(2, 7)
        context.sendBroadcast(Intent(QUARTER))
        waitForGround(AppTilePalette.Blue.ground)
    }

    private fun waitUntil(kind: DeskTileKind, shown: (List<String>) -> Boolean) {
        var texts = emptyList<String>()
        waitWhile { texts = sent[ids[kind]]?.texts().orEmpty(); !shown(texts) }
        assertTrue(shown(texts), "$kind: $texts")
    }

    /** The countdown goes on while the test waits, so it may stand in the minute below. */
    private fun waitForMinutesLeft(minutes: Int) {
        waitUntil(DeskTileKind.NextReminder) { texts -> texts.any { it.startsWith("in $minutes:") || it.startsWith("in ${minutes - 1}:") } }
    }

    private fun waitForGround(ground: Color) {
        var shown = 0
        waitWhile { shown = sent.getValue(ids.getValue(DeskTileKind.Today)).ground(); shown != ground.toArgb() }
        assertEquals(Integer.toHexString(ground.toArgb()), Integer.toHexString(shown))
    }

    private fun waitWhile(waiting: () -> Boolean) {
        val until = System.nanoTime() + 15_000_000_000L
        while (System.nanoTime() < until) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(200))
            if (!waiting()) return
            Thread.sleep(100)
        }
    }

    /** The colour of the tile's field, in the middle of its upper edge. */
    private fun RemoteViews.ground(): Int {
        val view = shown()
        view.measure(View.MeasureSpec.makeMeasureSpec(540, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(360, View.MeasureSpec.EXACTLY))
        view.layout(0, 0, 540, 360)
        return Bitmap.createBitmap(540, 360, Bitmap.Config.ARGB_8888).also { view.draw(Canvas(it)) }.getPixel(270, 6)
    }

    /** The sessions run on the main thread, which is this one. */
    private fun waitFor(vararg expected: Pair<DeskTileKind, String>) {
        val until = System.nanoTime() + 15_000_000_000L
        var shown = emptyMap<DeskTileKind, List<String>>()
        while (System.nanoTime() < until) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(200))
            shown = expected.associate { (kind, _) -> kind to sent[ids[kind]]?.texts().orEmpty() }
            if (expected.all { (kind, text) -> text in shown.getValue(kind) }) return
            Thread.sleep(100)
        }
        assertEquals(expected.toMap().toString(), shown.toString())
    }

    /** As a launcher shows it on two rows of four columns. */
    private fun RemoteViews.texts(): List<String> = shown().texts()

    private fun RemoteViews.shown(): View {
        val apply = RemoteViews::class.java.methods.first { it.name == "apply" && it.parameterTypes.lastOrNull() == SizeF::class.java && it.parameterCount == 4 }
        return (apply.invoke(this, context, FrameLayout(context), null, SizeF(270f, 180f)) as View)
    }

    private fun View.texts(): List<String> = when (this) {
        is ViewGroup -> (0 until childCount).flatMap { getChildAt(it).texts() }
        is TextView -> listOf(text.toString())
        else -> emptyList()
    }

    private object English : LanguageRepository {
        override val language: Flow<AppLanguage> = flowOf(AppLanguage.System)
        override suspend fun setLanguage(language: AppLanguage) = Unit
    }

    private object Logger : AppLogger {
        override fun debug(tag: String, message: String) = Unit
        override fun info(tag: String, message: String) = Unit
        override fun warning(tag: String, message: String) = Unit
        override fun error(tag: String, message: String, throwable: Throwable?) {
            throw AssertionError("$tag: $message", throwable)
        }
    }

    private companion object {
        val THE_DAY = arrayOf(
            DeskTileKind.Today to "1 task left", DeskTileKind.NextReminder to "today",
            DeskTileKind.Checklist to "0 of 1 done", DeskTileKind.WeekAhead to "1 task",
        )
        val THE_NEXT_DAY = arrayOf(
            DeskTileKind.Today to "1 overdue", DeskTileKind.NextReminder to "Nothing coming up",
            DeskTileKind.Checklist to "Yesterday", DeskTileKind.WeekAhead to "Free week",
        )
        val sent = java.util.concurrent.ConcurrentHashMap<Int, RemoteViews>()
        const val HOUR = 3_600_000L

        fun at(day: Int, hour: Int) = (20_808L + day) * 24 * HOUR + hour * HOUR

        val list = ChecklistEntity(id = 1L, name = "Trip", items = emptyList())
        val fill = ChecklistFillEntity(
            id = 11L, checklistId = 1L, name = "Trip", coverImagePath = null, createdAt = 0L, isDefault = true,
            items = listOf(ChecklistFillItem(text = "Book a hotel", checked = false).withReminderAt(at(1, 18))),
        )
        val checklistDao = dao<ChecklistDao> {
            when (it) {
                "getById" -> list
                "observeChecklistById" -> flowOf(list)
                else -> flowOf(listOf(list))
            }
        }
        val fillDao = dao<ChecklistFillDao> { if (it == "observeAllDefaultFills") flowOf(listOf(fill)) else flowOf(fill) }
        val checklists = dao<ChecklistRepository> {
            when (it) {
                "getFillById" -> ChecklistFill(id = 11L, checklistId = 1L, name = "Trip", items = fill.items, createdAt = 0L, isDefault = true)
                "getChecklistById" -> null
                "reopenDoneRepeats" -> false
                else -> error("ChecklistRepository.$it")
            }
        }
        const val QUARTER = "quarter"
        val noReminders = dao<ChecklistReminderScheduler> { error("ChecklistReminderScheduler.$it") }

        inline fun <reified T : Any> dao(crossinline answer: (String) -> Any?): T =
            Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, _ -> answer(method.name) } as T
    }
}
