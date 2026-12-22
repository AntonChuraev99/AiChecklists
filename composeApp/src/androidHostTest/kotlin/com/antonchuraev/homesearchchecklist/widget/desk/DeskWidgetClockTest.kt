package com.antonchuraev.homesearchchecklist.widget.desk

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.widget.AnalogClock
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import androidx.test.core.app.ApplicationProvider
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTilePalette
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskHeroDay
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTask
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.deskSkyStep
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.sun
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.util.ReflectionHelpers
import java.io.File
import java.util.Locale
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.roundToInt
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What on the launcher widgets shows the time of day: the clock of "Next reminder" and the sun of "Today". */
@OptIn(ExperimentalGlanceRemoteViewsApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30, 34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DeskWidgetClockTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        Locale.setDefault(Locale.ENGLISH)
        RuntimeEnvironment.setQualifiers("en-w411dp-h891dp-xxhdpi")
        context = ApplicationProvider.getApplicationContext()
    }

    // ─── The clock ───────────────────────────────────────────────────────────

    @Test
    fun theMarkStandsWhereTheHourHandWillBe() {
        fun degrees(hour: Int, minute: Int) = DeskClockMark(hour, minute, missed = false).degrees
        assertEquals(195f, degrees(18, 30))
        assertEquals(270f, degrees(9, 0))
        assertEquals(0f, degrees(0, 0))
        assertEquals(0f, degrees(12, 0))
        assertEquals(352.5f, degrees(23, 45))
    }

    /** At the reminder's time the hour hand points at its mark; no hand ever covers the mark, and no size cuts the face. */
    @Test
    fun theHourHandComesToTheMarkAndNoHandCoversIt() = runBlocking {
        val problems = mutableListOf<String>()
        for (size in SIZES) for ((hour, minute) in listOf(0 to 0, 9 to 0, 15 to 15, 18 to 30)) for (missed in listOf(false, true)) {
            val where = "${size}dp at $hour:$minute, missed $missed"
            val view = inflate(size, size) { ReminderClock(AppTilePalette.Peach, DeskClockMark(hour, minute, missed), size.toFloat()) }
            val clock = view.all<AnalogClock>().single()
            val mark = (if (missed) AppTilePalette.Alert else AppTilePalette.Sun).toArgb()
            clock.visibility = View.INVISIBLE
            val face = view.picture()
            clock.visibility = View.VISIBLE
            (0 until 60).forEach { m ->
                clock.set(hour, m)
                if (view.picture().pixels(mark).size < face.pixels(mark).size) problems += "$where: a hand covers the mark at minute $m"
            }
            // The minute hand laid over the hour hand: only an hour hand elsewhere moves the white off the line.
            clock.set(hour, minute)
            ReflectionHelpers.setField(clock, "mMinutes", face.direction(mark) / 6f)
            val off = abs((view.picture().direction(Color.WHITE) - face.direction(mark) + 540f) % 360f - 180f)
            if (off > 6f) problems += "$where: the hour hand is $off degrees from the mark"
            val last = face.width - 1
            val edge = (0..last).flatMap { listOf(face.getPixel(it, 0), face.getPixel(it, last), face.getPixel(0, it), face.getPixel(last, it)) }
            if (edge.any { Color.alpha(it) > 128 }) problems += "$where: the face is cut"
        }
        assertEquals("", problems.joinToString("\n"))
    }

    @Test
    fun onlyAReminderHasRunningHands_andATapAndTalkBackGoToTheTile() = runBlocking {
        val clock = tile(DeskTileKind.NextReminder, listOf(task(18, 30)), at(9, 0), 270, 180).all<AnalogClock>().single()
        assertTrue(!clock.isImportantForAccessibility && !clock.isClickable)
        assertEquals(0, tile(DeskTileKind.NextReminder, emptyList(), at(9, 0), 270, 180).all<AnalogClock>().size)
    }

    // ─── The sun ─────────────────────────────────────────────────────────────

    @Test
    fun theSunStandsAtTheHourWhateverIsLeft_andIsDownOnTomorrow() = runBlocking {
        val states = mapOf(
            "open" to listOf(task(16, 0)),
            "all clear" to listOf(task(9, 0, checked = true)),
            "free" to emptyList(),
            "overdue" to listOf(task(-20, 0)),
        )
        states.forEach { (state, tasks) ->
            listOf(9 to 30, 13 to 0, 17 to 30).forEach { (hour, minute) ->
                assertEquals(hour + minute / 60f, sunHour(tasks, at(hour, minute)), SUN_TOLERANCE_HOURS, "$state at $hour:$minute")
            }
        }
        // The evening turns to tomorrow, unless nothing is planned for it either.
        val evening = deskSkyStep(21, DeskHeroDay.Today).sun
        listOf(evening, AppTilePalette.Sun).forEach { sun ->
            assertTrue(sunHour(listOf(task(24 + 9, 0)), at(21, 0), sun).isNaN(), "tomorrow is a night, it has no sun")
        }
        assertEquals(21f, sunHour(emptyList(), at(21, 0), evening), SUN_TOLERANCE_HOURS, "a free evening")
    }

    /** The hour the sun of [color] stands at, read off the picture of the arc, 7 to 22 across it; NaN = there is no such sun. */
    private suspend fun sunHour(tasks: List<DeskTask>, now: Long, color: androidx.compose.ui.graphics.Color = AppTilePalette.Sun): Float {
        val sun = color.toArgb()
        val arc = tile(DeskTileKind.Today, tasks, now, 270, 180).all<ImageView>()
            .mapNotNull { (it.drawable as? BitmapDrawable)?.bitmap }.maxBy { it.pixels(sun).size }
        if (arc.pixels(sun).isEmpty()) return Float.NaN
        val scale = listOf(3f, 2f, 1.5f).first { deskBitmapScale(arc.width / it, arc.height / it, 3f) == it }
        // The nearest task's ring has the sun's colour too, but nowhere a square of it.
        val filled = arc.pixels(sun).toSet()
        val part = (2 * scale).toInt()
        val x = filled.filter { p -> listOf(p - part, p + part, p - 2 * part * arc.width).all { it in filled } }.map { it % arc.width + 0.5f }.average().toFloat()
        // The path begins and ends a sun and 3dp from the picture's sides; the sun of a low picture is smaller.
        val side = (if (arc.height / scale < 56f) 10f else 11.5f) * scale
        return 7f + 15f * (x - side) / (arc.width - 2 * side)
    }

    // ─── Pictures ────────────────────────────────────────────────────────────

    /** For `DESK_WIDGET_SHOTS` only: the clock and the arc through the day, on every cell that has them. */
    @Test
    fun shots() = runBlocking {
        val dir = System.getenv("DESK_WIDGET_SHOTS")?.takeIf { Build.VERSION.SDK_INT == 34 } ?: return@runBlocking
        val evening = listOf(task(18, 30))
        listOf(
            Triple("1-0900", evening, at(9, 0)), Triple("2-1200", evening, at(12, 0)), Triple("3-1830", evening, at(18, 30)),
            Triple("4-2345", listOf(task(24 + 8, 15)), at(23, 45)), Triple("5-missed", listOf(task(9, 0)), at(14, 5)),
            Triple("6-tomorrow", listOf(task(24 + 9, 0)), at(15, 20)), Triple("7-none", emptyList(), at(14, 5)),
        ).forEach { (name, tasks, now) ->
            val mark = deskNextReminder(tasks, now, kotlinx.datetime.TimeZone.UTC)?.let {
                DeskClockMark(((it.dueAtMillis - DAY) / HOUR % 24).toInt(), ((it.dueAtMillis - DAY) / MINUTE % 60).toInt(), it.missed)
            }
            SIZES.forEach { size -> inflate(size, size) { ReminderClock(AppTilePalette.Peach, mark, size.toFloat()) }.at(now).save(dir, "clock_${name}_$size") }
            CELLS.forEach { (w, h) -> tile(DeskTileKind.NextReminder, tasks, now, w, h).at(now).save(dir, "rem_${name}_${w}x$h") }
        }
        val day = listOf(task(9, 0), task(12, 30), task(16, 0), task(19, 0))
        fun List<DeskTask>.done() = map { it.copy(item = it.item.withChecked(true, DAY + 7 * HOUR)) }
        listOf(
            Triple("1-0730", day, at(7, 30)), Triple("2-1300", day.take(2).done() + day.drop(2), at(13, 0)),
            Triple("3-2130", day.take(3).done() + task(21, 45), at(21, 30)), Triple("4-clear", day.done(), at(17, 0)),
            Triple("5-free", emptyList(), at(10, 30)), Triple("6-tomorrow", listOf(task(24 + 9, 0), task(24 + 18, 0)), at(21, 30)),
        ).forEach { (name, tasks, now) ->
            CELLS.forEach { (w, h) -> tile(DeskTileKind.Today, tasks, now, w, h).save(dir, "arc_${name}_${w}x$h") }
        }
    }

    // ─── Tools ───────────────────────────────────────────────────────────────

    private suspend fun tile(kind: DeskTileKind, tasks: List<DeskTask>, now: Long, w: Int, h: Int): View {
        val step = DESK_WIDGET_SIZES.filter { it.width.value <= w && it.height.value <= h }.maxBy { it.width.value * it.height.value }
        return inflate(w, h, step) { DeskWidgetContent(kind, DeskWidgetTarget.Global, DeskWidgetData.Tasks(tasks), now) }
    }

    private suspend fun inflate(w: Int, h: Int, size: DpSize = DpSize(w.dp, h.dp), content: @Composable () -> Unit): View {
        val views = GlanceRemoteViews().compose(context, size, content = content).remoteViews
        val parent = FrameLayout(context)
        parent.addView(views.apply(context, parent), ViewGroup.LayoutParams(-1, -1))
        val density = context.resources.displayMetrics.density
        val (pw, ph) = (w * density).roundToInt() to (h * density).roundToInt()
        parent.measure(View.MeasureSpec.makeMeasureSpec(pw, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(ph, View.MeasureSpec.EXACTLY))
        parent.layout(0, 0, pw, ph)
        return parent
    }

    private inline fun <reified V : View> View.all(): List<V> = views().filterIsInstance<V>()

    private fun View.views(): List<View> = listOf(this) + ((this as? ViewGroup)?.let { g -> (0 until g.childCount).flatMap { g.getChildAt(it).views() } }.orEmpty())

    /** AnalogClock reads the system's time when it comes to a window, and these views never do. */
    private fun AnalogClock.set(hour: Int, minute: Int) {
        ReflectionHelpers.setField(this, "mHour", hour + minute / 60f)
        ReflectionHelpers.setField(this, "mMinutes", minute.toFloat())
    }

    private fun View.at(now: Long): View = also {
        all<AnalogClock>().forEach { it.set(((now - DAY) / HOUR).toInt(), ((now - DAY) / MINUTE % 60).toInt()) }
    }

    private fun View.picture(): Bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { draw(Canvas(it)) }

    private fun View.save(dir: String, name: String) =
        File(dir, "$name.png").outputStream().use { picture().compress(Bitmap.CompressFormat.PNG, 100, it) }

    /** Places of [color], as indexes in rows. */
    private fun Bitmap.pixels(color: Int): List<Int> =
        IntArray(width * height).also { getPixels(it, 0, width, 0, 0, width, height) }.let { all -> all.indices.filter { all[it] == color } }

    /** Degrees from twelve at which [color] lies, seen from the middle. */
    private fun Bitmap.direction(color: Int): Float {
        val places = pixels(color)
        val x = places.map { it % width + 0.5f }.average() - width / 2.0
        val y = places.map { it / width + 0.5f }.average() - height / 2.0
        return (atan2(x, -y) * 180 / PI).toFloat()
    }

    private fun task(hour: Int, minute: Int, checked: Boolean = false) = DeskTask(
        item = ChecklistFillItem(text = TITLES[(hour + 48) % TITLES.size], checked = checked).withReminderAt(at(hour, minute)),
        checklistId = 1L,
        listTitle = "Health",
    )

    private fun at(hour: Int, minute: Int) = DAY + hour * HOUR + minute * MINUTE

    private companion object {
        const val MINUTE = 60_000L
        const val HOUR = 60 * MINUTE
        const val DAY = 20_808L * 24 * HOUR
        const val SUN_TOLERANCE_HOURS = 0.35f
        val SIZES = listOf(28, 34, 40, 42, 46, 48, 52, 56, 72)
        val CELLS = listOf(126 to 81, 198 to 81, 270 to 81, 330 to 84, 126 to 180, 198 to 180, 270 to 110, 270 to 180, 270 to 279)
        val TITLES = listOf("Call the dentist", "Water the plants", "Pick up dry cleaning", "Submit lab report", "Buy milk")
    }
}
