package com.antonchuraev.homesearchchecklist.widget.desk

import android.app.PendingIntent
import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import androidx.test.core.app.ApplicationProvider
import com.antonchuraev.aichecklists.R
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTask
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class)
@OptIn(ExperimentalGlanceRemoteViewsApi::class, ExperimentalCoroutinesApi::class)
class DeskWidgetTickTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private var now = 10_000L
    private val hold = DeskTickHold { now }

    private val items = listOf("a", "b").associateWith { ChecklistFillItem(text = it, checked = false) }

    private fun tick(name: String): PendingIntent? =
        liveTick(context, DeskTask(items.getValue(name), checklistId = 1, listTitle = "L"), DeskTileKind.Checklist, fillId = 10)

    @Test
    fun theHoldEndsAMomentAfterTheLastTap_butNotLaterThanThreeSecondsAfterTheFirst() {
        assertEquals(true, hold.leftMillis() <= 0)
        hold.tapped()
        assertEquals(900, hold.leftMillis())
        now += 800
        hold.tapped()
        assertEquals(900, hold.leftMillis())
        repeat(2) { now += 800; hold.tapped() }
        assertEquals(600, hold.leftMillis())
        now += 600
        assertEquals(0, hold.leftMillis())
        // A tap after that is a new series.
        hold.tapped()
        assertEquals(900, hold.leftMillis())
    }

    /** Three rows ticked in a row: each is saved at once, the widget is redrawn once and has all three. */
    @Test
    fun severalTicks_areAllSaved_andRedrawnOnce() = runTest {
        val hold = DeskTickHold { currentTime }
        val stored = mutableSetOf<String>()
        val drawn = mutableListOf<Pair<Long, Set<String>>>()
        // The first save is the slowest, as in a process that has just started: it ends after the hold of the others.
        listOf("a" to 2_500L, "b" to 0L, "c" to 0L).forEach { (item, saving) ->
            hold.tapped()
            launch { hold.settle(save = { delay(saving); stored += item }, failed = { throw it }, saved = {}, redraw = { drawn += currentTime to stored.toSet() }) }
            delay(400)
        }
        advanceUntilIdle()
        assertEquals(listOf(2_500L to setOf("a", "b", "c")), drawn)
    }

    /** The launcher has filled the ring by itself: only a redraw empties it. */
    @Test
    fun aFailedSave_isToldAtOnce_andRedrawnAfterTheHold() = runTest {
        val hold = DeskTickHold { currentTime }
        val log = mutableListOf<String>()
        hold.tapped()
        hold.settle(
            save = { error("disk full") },
            failed = { log += "${it.message} at $currentTime" },
            saved = { log += "let the next tap in at $currentTime" },
            redraw = { log += "redraw at $currentTime" },
        )
        assertEquals(listOf("disk full at 0", "let the next tap in at 0", "redraw at 900"), log)
    }

    /** What a live session hears during the hold it draws after it, and only the latest of it. */
    @Test
    fun aLiveWidgetStandsStillDuringTheHold() = runTest {
        val hold = DeskTickHold { currentTime }
        val data = MutableStateFlow(3)
        val drawn = mutableListOf<Pair<Long, Int>>()
        val session = launch { data.afterHold(hold).collect { drawn += currentTime to it } }
        delay(100)
        listOf(2, 1).forEach { left ->
            hold.tapped()
            data.value = left
            delay(500)
        }
        advanceUntilIdle()
        session.cancel()
        assertEquals(listOf(0L to 3, 1_500L to 1), drawn)
    }

    /** Every open row answers under the finger, on every size, and each sends its own tick. */
    @Test
    fun everyOpenRowOfTodayAndChecklistIsALiveCheckbox() = runBlocking {
        // The cases are written in UTC; in another zone their night is a morning with other rows.
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("UTC"))
        val cases = listOf(
            DeskWidgetRenderTest.Case.Today, DeskWidgetRenderTest.Case.TodayOverdue, DeskWidgetRenderTest.Case.TodayNight,
            DeskWidgetRenderTest.Case.Checklist, DeskWidgetRenderTest.Case.ChecklistOverdue,
        )
        cases.forEach { case ->
            var most = 0
            DESK_WIDGET_SIZES.forEach { size ->
                val views = GlanceRemoteViews().compose(context, size) { DeskWidgetContent(case.kind, case.target, case.data, case.now) }.remoteViews
                val all = views.apply(context, FrameLayout(context)).tree()
                val boxes = all.filterIsInstance<CheckBox>()
                most = maxOf(most, boxes.size)
                assertEquals(boxes.size, boxes.map { it.contentDescription }.toSet().size, "$case $size")
                boxes.forEach { assertEquals(false, it.isChecked) }
                val rings = all.filter { it.contentDescription?.toString()?.startsWith(context.getString(R.string.desk_widget_mark_done, "")) == true }
                assertEquals(emptyList(), rings, "$case $size: a row kept its still ring")
            }
            // At 22:35 one task of the day is still open.
            val open = if (case == DeskWidgetRenderTest.Case.TodayNight) 1 else 2
            assertTrue(most >= open, "$case: at most $most live rows")
        }
    }

    private fun View.tree(): List<View> = listOf(this) + ((this as? ViewGroup)?.let { g -> (0 until g.childCount).flatMap { g.getChildAt(it).tree() } }.orEmpty())

    /** The launcher adds the checked state to the intent, so it must be mutable; two items must not share one. */
    @Test
    fun aTapSendsTheStateOfItsOwnItem() {
        val (a, b) = listOf("a", "b").map { assertNotNull(tick(it)) }
        assertNotEquals(a, b)
        assertEquals(tick("a"), a)
        // The same item in another fill of the list, and on another widget.
        val task = DeskTask(items.getValue("a"), checklistId = 1, listTitle = "L")
        assertNotEquals(a, liveTick(context, task, DeskTileKind.Checklist, fillId = 11))
        assertNotEquals(a, liveTick(context, task, DeskTileKind.Today, fillId = null))
        val sent = Shadows.shadowOf(a)
        assertEquals(PendingIntent.FLAG_MUTABLE, sent.flags and PendingIntent.FLAG_MUTABLE)
        assertEquals(DeskWidgetTickReceiver::class.java.name, sent.savedIntent.component?.className)
    }

    @Test
    @Config(sdk = [30])
    fun beforeAndroid12TheRowKeepsItsRing() = assertNull(tick("a"))

    /** Ring, disc and check are all found, and the box takes the state it is given. */
    @Test
    fun theLayoutTicks() {
        val box = RemoteViews(context.packageName, R.layout.desk_widget_check)
            .apply { setCompoundButtonChecked(R.id.desk_widget_check, true) }
            .apply(context, FrameLayout(context)).findViewById<View>(R.id.desk_widget_check) as CheckBox
        assertEquals(true, box.isChecked)
        assertNotNull(box.background)
        assertNotNull(box.buttonDrawable)
    }
}
