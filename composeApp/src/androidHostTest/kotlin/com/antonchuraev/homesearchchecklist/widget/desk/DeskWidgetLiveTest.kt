package com.antonchuraev.homesearchchecklist.widget.desk

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.Chronometer
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import androidx.test.core.app.ApplicationProvider
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTileColors
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTilePalette
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTask
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.notification.ReminderScheduler
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowAlarmManager
import java.lang.reflect.Proxy
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale
import java.util.TimeZone
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** What moves on the launcher widgets by itself: the sky by the hour, the closed day, the last hour's countdown. */
@OptIn(ExperimentalGlanceRemoteViewsApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-rUS-w411dp-h923dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DeskWidgetLiveTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    /** The one that sets the reminders' alarms in the app; setting one takes nothing from the repository. */
    private val scheduler = ReminderScheduler(
        context,
        Proxy.newProxyInstance(javaClass.classLoader, arrayOf(ChecklistRepository::class.java)) { _, method, _ -> error(method.name) } as ChecklistRepository,
    )

    @Before
    fun setUp() {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        Locale.setDefault(Locale.US)
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
    }

    @After
    fun tearDown() {
        DeskWidgetMoment.clock = System::currentTimeMillis
    }

    private fun at(hour: Int, minute: Int = 0) = DAY + hour * HOUR + minute * 60_000L

    private fun task(text: String, at: Long, doneAt: Long? = null) = DeskTask(
        item = ChecklistFillItem(text = text, checked = false).withReminderAt(at).let { if (doneAt == null) it else it.withChecked(true, doneAt) },
        checklistId = 1L,
        listTitle = "Home",
    )

    private suspend fun show(kind: DeskTileKind, tasks: List<DeskTask>, now: Long, w: Int, h: Int, alarmsSet: Boolean = true): View {
        if (alarmsSet) tasks.forEach { task -> task.dueAtMillis?.let { scheduler.scheduleItemReminder(task.checklistId, 11L, task.item.id, it) } }
        DeskWidgetMoment.clock = { now }
        val cell = DpSize(w.dp, h.dp)
        val views = GlanceRemoteViews().compose(context, requireNotNull(deskStepOf(cell))) {
            DeskWidgetContent(kind, DeskWidgetTarget.Global, DeskWidgetData.Tasks(tasks), now, listOf(cell))
        }.remoteViews
        val parent = FrameLayout(context)
        parent.addView(views.apply(context, parent), ViewGroup.LayoutParams(-1, -1))
        parent.measure(View.MeasureSpec.makeMeasureSpec(w * 2, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h * 2, View.MeasureSpec.EXACTLY))
        parent.layout(0, 0, w * 2, h * 2)
        return parent
    }

    private fun View.picture(): Bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { draw(Canvas(it)) }
    private fun View.all(): List<View> = listOf(this) + if (this is ViewGroup) (0 until childCount).flatMap { getChildAt(it).all() } else emptyList()
    private fun View.texts() = all().filterIsInstance<TextView>().map { it.text.toString() }

    @Test
    fun theFieldFollowsTheHourInEverySize() = runBlocking {
        val open = listOf(task("Water the plants", at(20)))
        val done = listOf(task("Water the plants", at(9), doneAt = at(9)), task("Gym", at(24 + 9)))
        val problems = mutableListOf<String>()
        fun expect(what: String, view: View, colors: AppTileColors) {
            val shown = view.picture().getPixel(view.width / 2, 3)
            if (shown != colors.ground.toArgb()) problems += "$what: ${Integer.toHexString(shown)}"
        }
        // The smallest are 2x1 and one line, without an arc.
        listOf(126 to 81, 341 to 86, 250 to 40, 164 to 180, 341 to 180, 341 to 368).forEach { (w, h) ->
            listOf(
                at(6, 59) to AppTilePalette.BlueNight, at(7) to AppTilePalette.Blue, at(17, 59) to AppTilePalette.Blue,
                at(18) to AppTilePalette.BlueEvening, at(21, 59) to AppTilePalette.BlueEvening, at(22) to AppTilePalette.BlueNight, at(1) to AppTilePalette.BlueNight,
            ).forEach { (now, colors) -> expect("${w}x$h at ${(now - DAY) / 60_000L} min", show(DeskTileKind.Today, open, now, w, h), colors) }
            expect("${w}x$h closed, 19:59", show(DeskTileKind.Today, done, at(19, 59), w, h), AppTilePalette.BlueEvening)
            expect("${w}x$h tomorrow, 20:00", show(DeskTileKind.Today, done, at(20), w, h), AppTilePalette.BlueNight)
        }
        assertEquals("", problems.joinToString("\n"))
    }

    /** "2 things" with the moon over them could be today's. */
    @Test
    fun tomorrowIsNamedWhereItsNightIsDrawn() = runBlocking {
        val tasks = listOf(task("Water the plants", at(9), doneAt = at(9)), task("Gym", at(24 + 9)), task("Call Ann", at(24 + 12)))
        listOf(164 to 180, 164 to 274, 253 to 180, 341 to 180, 341 to 274).forEach { (w, h) ->
            assertEquals(true, "tomorrow" in show(DeskTileKind.Today, tasks, at(20, 5), w, h).texts(), "${w}x$h")
        }
    }

    /** What the stars say is said aloud while the phrase is about today, and not twice. */
    @Test
    fun tomorrowsThingsAreSpokenWhileTodayIsOpen() = runBlocking {
        val open = listOf(task("Water the plants", at(23)), task("Gym", at(24 + 9)), task("Call Ann", at(24 + 12)))
        suspend fun spoken(tasks: List<DeskTask>) = show(DeskTileKind.Today, tasks, at(22, 5), 341, 180).all().filterIsInstance<ImageView>().mapNotNull { it.contentDescription?.toString() }.filter { "tomorrow" in it }
        assertEquals(listOf("2 things tomorrow"), spoken(open))
        assertEquals(emptyList(), spoken(open.drop(1)))
    }

    /** The 15-minute alarm strikes on every step of the sky, in the zones with an odd offset too. */
    @Test
    fun theSkyTurnsOnAQuarterOfTheAlarm() {
        listOf("UTC", "Europe/Moscow", "Asia/Kolkata", "Asia/Kathmandu", "Australia/Lord_Howe", "Pacific/Chatham", "America/St_Johns").forEach { zone ->
            listOf(7, 18, 20, 22).forEach { hour ->
                val turn = LocalDateTime.of(2026, 12, 22, hour, 0).atZone(ZoneId.of(zone)).toInstant().toEpochMilli()
                assertEquals(0L, turn % DeskWidgetAlarm.PERIOD_MILLIS, "$zone $hour:00")
            }
        }
    }

    @Test
    fun theLastHourIsCountedDown_noOtherIs() = runBlocking {
        val due = at(18, 17)
        suspend fun shown(before: Long, w: Int, h: Int) = show(DeskTileKind.NextReminder, listOf(task("Call the dentist", due)), due - before, w, h)
        fun View.countdown() = all().filterIsInstance<Chronometer>().singleOrNull()

        listOf(164 to 180, 164 to 274, 253 to 180, 341 to 180, 341 to 274, 341 to 110).forEach { (w, h) ->
            listOf(HOUR - 1, 25 * 60_000L, 41_000L, 1L).forEach { before ->
                val view = shown(before, w, h)
                val countdown = assertNotNull(view.countdown(), "${w}x$h, $before ms before")
                assertEquals(before, countdown.base - SystemClock.elapsedRealtime())
                assertEquals(true, countdown.isCountDown)
                assertEquals(false, "today" in view.texts(), "${w}x$h: it stands instead of the word")
                assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO, countdown.importantForAccessibility)
                assertEquals("Due at 6:17 PM", (countdown.parent as View).contentDescription.toString().replace('\u202F', ' '))
            }
            listOf(HOUR, 2 * HOUR).forEach { before ->
                val view = shown(before, w, h)
                assertNull(view.countdown(), "${w}x$h, $before ms before")
                assertEquals(true, "today" in view.texts(), "${w}x$h, $before ms before: ${view.texts()}")
            }
            val late = shown(-1L, w, h)
            assertNull(late.countdown(), "${w}x$h, it is late")
            assertEquals(true, "Missed" in late.texts(), "${w}x$h")
        }
        assertEquals("in 25:00", shown(25 * 60_000L, 341, 180).countdown()?.text.toString())
        // The name and the time need the room there.
        listOf(164 to 86, 341 to 86, 250 to 40).forEach { (w, h) -> assertNull(shown(25 * 60_000L, w, h).countdown(), "${w}x$h") }
    }

    /** Its alarm may then ring minutes late, and the countdown would run below zero. */
    @Test
    fun nothingIsCountedWithoutExactAlarms() = runBlocking {
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        val view = show(DeskTileKind.NextReminder, listOf(task("Call the dentist", at(15))), at(14, 30), 341, 180)
        assertEquals(emptyList(), view.all().filterIsInstance<Chronometer>())
        assertEquals(true, "today" in view.texts())
    }

    /** The permission says nothing of an alarm that was never set (a muted reminder) or was set before it was given. */
    @Test
    fun nothingIsCountedForAnAlarmThatIsNotExact() = runBlocking {
        val muted = listOf(task("Call the dentist", at(15)))
        val view = show(DeskTileKind.NextReminder, muted, at(14, 30), 341, 180, alarmsSet = false)
        assertEquals(emptyList(), view.all().filterIsInstance<Chronometer>())
        assertEquals(true, "today" in view.texts())
    }

    /** The rest of a closed day's path is a solid line: ahead of the sun there is more of the line's colour than its dots have. */
    @Test
    fun aClosedDayIsDrawnToItsEnd() = runBlocking {
        val mark = AppTilePalette.Blue.mark.toArgb()
        fun View.ahead(): Int = picture().let { p -> (p.width * 3 / 4 until p.width).sumOf { x -> (0 until p.height).count { y -> p.getPixel(x, y) == mark } } }
        val closed = show(DeskTileKind.Today, listOf(task("Gym", at(9), doneAt = at(9))), at(15, 30), 164, 180)
        val free = show(DeskTileKind.Today, emptyList(), at(15, 30), 164, 180)
        assertEquals(listOf("All clear", "1 done today"), closed.texts())
        assertEquals(listOf("Free day", "today"), free.texts())
        assertEquals(0, free.ahead())
        assertEquals(true, closed.ahead() > 100, "${closed.ahead()} px of line")
    }

    private companion object {
        const val HOUR = 3_600_000L
        const val DAY = 20_808L * 24 * HOUR
    }
}
