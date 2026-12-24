package com.antonchuraev.homesearchchecklist.widget.desk

import android.content.Context
import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import androidx.test.core.app.ApplicationProvider
import com.antonchuraev.aichecklists.R
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTask
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowAlarmManager
import java.util.TimeZone
import kotlin.test.assertEquals

/** "Next reminder" with a large font setting: the time stays its main thing, and the round button stands clear of the name. */
@OptIn(ExperimentalGlanceRemoteViewsApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DeskWidgetReminderFontTest {

    private lateinit var context: Context

    @After
    fun tearDown() {
        DeskWidgetMoment.clock = System::currentTimeMillis
        RuntimeEnvironment.setFontScale(1f)
    }

    private fun setUp(language: String, fontScale: Float) {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        RuntimeEnvironment.setQualifiers("$language-w411dp-h923dp-xhdpi")
        RuntimeEnvironment.setFontScale(fontScale)
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        context = ApplicationProvider.getApplicationContext()
    }

    private suspend fun show(now: Long, title: String, w: Int, h: Int): View {
        DeskWidgetMoment.clock = { now }
        val cell = DpSize(w.dp, h.dp)
        val task = DeskTask(ChecklistFillItem(text = title, checked = false).withReminderAt(DUE), checklistId = 1L, listTitle = "Home")
        val views = GlanceRemoteViews().compose(context, requireNotNull(deskStepOf(cell))) {
            DeskWidgetContent(DeskTileKind.NextReminder, DeskWidgetTarget.Global, DeskWidgetData.Tasks(listOf(task)), now, listOf(cell))
        }.remoteViews
        val parent = FrameLayout(context)
        parent.addView(views.apply(context, parent), ViewGroup.LayoutParams(-1, -1))
        parent.measure(View.MeasureSpec.makeMeasureSpec(w * DENSITY, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h * DENSITY, View.MeasureSpec.EXACTLY))
        parent.layout(0, 0, w * DENSITY, h * DENSITY)
        return parent
    }

    private fun View.all(): List<View> = listOf(this) + if (this is ViewGroup) (0 until childCount).flatMap { getChildAt(it).all() } else emptyList()

    @Test
    fun theTimeIsNotSmallerWithLargerLetters() = runBlocking {
        val problems = mutableListOf<String>()
        for (language in listOf("en-rUS", "ru-rRU")) for ((state, now) in STATES) for (title in TITLES) for ((w, h) in CELLS) {
            suspend fun timeDp(fontScale: Float): Float {
                setUp(language, fontScale)
                val time = breakable(timeLabel(context, DUE))
                return show(now, title, w, h).all().filterIsInstance<TextView>().single { time in breakable(it.text.toString()) }.textSize / DENSITY
            }
            val (plain, large) = timeDp(1f) to timeDp(1.3f)
            if (large < plain) problems += "$language ${w}x$h, $state, '$title': $plain dp, with large letters $large dp"
        }
        assertEquals("", problems.joinToString("\n"))
    }

    /** Two columns by one row: the button stands under the end of a long name. */
    @Test
    fun theButtonStandsClearOfTheName() = runBlocking {
        val problems = mutableListOf<String>()
        for (language in listOf("en-rUS", "ru-rRU")) for (fontScale in listOf(1f, 1.3f)) for ((state, now) in STATES) for ((w, h) in listOf(126 to 81, 164 to 86)) {
            setUp(language, fontScale)
            val root = show(now, TITLES.last(), w, h) as ViewGroup
            val name = root.all().filterIsInstance<TextView>().single { it.text.toString() == TITLES.last() }
            val nameBottom = Rect().also { root.offsetDescendantRectToMyCoords(name, it) }.top + name.baseline + name.paint.fontMetrics.descent
            val check = root.all().single { it.contentDescription?.toString() == context.getString(R.string.desk_widget_mark_done, TITLES.last()) }
            val button = generateSequence(check) { it.parent as? View }.first { it.isClickable }
            val top = Rect().also { root.offsetDescendantRectToMyCoords(button, it) }.top
            val gap = (top - nameBottom) / DENSITY
            val where = "$language x$fontScale ${w}x$h, $state"
            if (gap < 4f) problems += "$where: $gap dp between the name and the button"
            if (minOf(button.width, button.height) < 48 * DENSITY) problems += "$where: the button is ${button.width}x${button.height} px"
            if (top + button.height > root.height) problems += "$where: the button is cut"
        }
        assertEquals("", problems.joinToString("\n"))
    }

    private companion object {
        const val DENSITY = 2
        const val HOUR = 3_600_000L
        const val DUE = 20_808L * 24 * HOUR + 18 * HOUR + HOUR / 2
        val STATES = listOf("today" to DUE - 4 * HOUR, "last hour" to DUE - HOUR / 2, "missed" to DUE + HOUR)
        val TITLES = listOf("Call Ann", "Позвонить в авиакомпанию насчёт багажа")
        val CELLS = listOf(126 to 81, 126 to 180, 164 to 86, 164 to 110, 164 to 180, 164 to 274, 253 to 180, 341 to 86, 341 to 180, 341 to 274, 341 to 368)
    }
}
