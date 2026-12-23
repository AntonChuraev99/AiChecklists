package com.antonchuraev.homesearchchecklist.widget.desk

import android.app.Application
import android.content.Intent
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.test.core.app.ApplicationProvider
import com.antonchuraev.homesearchchecklist.notification.ReminderReceiver
import com.antonchuraev.homesearchchecklist.widget.actions.OpenChecklistAction
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

/** A tap on the name of a list or a task opens that very list, once: from the tap's own intent to the navigation. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DeskWidgetChecklistTapTest {

    private val shell = CompletableDeferred<Unit>()
    private var exists: suspend (Long) -> Boolean = { it != DELETED }
    private val opened = mutableListOf<Long>()
    private val gone = mutableListOf<Long>()

    /** The intent the app gets when a widget's list is tapped. */
    private fun tapped(checklistId: Long): Intent {
        val app = ApplicationProvider.getApplicationContext<Application>()
        runBlocking { OpenChecklistAction().onAction(app, object : GlanceId {}, actionParametersOf(OpenChecklistAction.CHECKLIST_ID_KEY to checklistId)) }
        return shadowOf(app).nextStartedActivity
    }

    private fun TestScope.show(tap: DeskWidgetTap) = backgroundScope.launch {
        tap.openEach({ shell.await() }, open = { error("not a screen: $it") }, checklistExists = { exists(it) }, openChecklist = { opened += it }, onChecklistGone = { gone += it })
    }.also { runCurrent() }

    private fun created(intent: Intent, before: DeskWidgetTap? = null) = DeskWidgetTap().also {
        it.onCreate(DeskWidgetIntents.destinationOf(intent), restored = before != null, saved = before?.toSave(), fromHistory = false, checklistId = DeskWidgetIntents.checklistIdOf(intent))
    }

    private fun TestScope.tapAgain(tap: DeskWidgetTap, checklistId: Long) {
        val intent = tapped(checklistId)
        tap.onNewIntent(DeskWidgetIntents.destinationOf(intent), DeskWidgetIntents.checklistIdOf(intent))
        runCurrent()
    }

    @Test
    fun aColdStartOpensTheListOnceTheAppIsUp() = runTest {
        show(created(tapped(7)))
        assertEquals(emptyList(), opened, "the splash would wipe it")
        shell.complete(Unit)
        runCurrent()
        assertEquals(listOf(7L), opened)
    }

    @Test
    fun aRunningAppOpensTheTappedListEveryTime() = runTest {
        shell.complete(Unit)
        val tap = created(Intent(Intent.ACTION_MAIN))
        show(tap)
        tapAgain(tap, 7)
        tapAgain(tap, 8)
        tapAgain(tap, 8)
        assertEquals(listOf(7L, 8L, 8L), opened)
    }

    @Test
    fun aRotationDoesNotOpenItAgain() = runTest {
        shell.complete(Unit)
        val intent = tapped(7)
        val first = created(intent)
        show(first).cancel()
        show(created(intent, before = first))
        assertEquals(listOf(7L), opened)
    }

    @Test
    fun aRotationBeforeTheAppIsUpKeepsTheTap() = runTest {
        val intent = tapped(7)
        val first = created(intent)
        show(first).cancel()
        show(created(intent, before = first))
        shell.complete(Unit)
        runCurrent()
        assertEquals(listOf(7L), opened)
    }

    @Test
    fun aRotationDuringTheLookupKeepsTheTap() = runTest {
        shell.complete(Unit)
        exists = { CompletableDeferred<Boolean>().await() }
        val intent = tapped(7)
        val first = created(intent)
        show(first).cancel()
        exists = { true }
        show(created(intent, before = first))
        assertEquals(listOf(7L), opened)
    }

    @Test
    fun aDeletedListIsSaidToBeGone() = runTest {
        shell.complete(Unit)
        show(created(tapped(DELETED)))
        assertEquals(emptyList(), opened)
        assertEquals(listOf(DELETED), gone)
    }

    /** "Shopping Saturday" is a fill of its own, not the list's default one. */
    @Test
    fun theFillTheWidgetShowsTravelsWithTheTap() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val named = actionParametersOf(OpenChecklistAction.CHECKLIST_ID_KEY to 7L, ActionParameters.Key<Long>("fill_id") to 12L)
        runBlocking { OpenChecklistAction().onAction(app, object : GlanceId {}, named) }
        val intent = shadowOf(app).nextStartedActivity
        assertEquals(7, DeskWidgetIntents.checklistIdOf(intent))
        assertEquals(12, intent.getLongExtra("desk_widget_fill_id", -1L))
        assertEquals(false, tapped(7).hasExtra("desk_widget_fill_id"))
    }

    @Test
    fun aNamedFillOpensItselfAndADeletedOneItsList() = runTest {
        shell.complete(Unit)
        val fills = mutableListOf<Long>()
        fun showing(tap: DeskWidgetTap) = backgroundScope.launch {
            tap.openEach(
                { shell.await() }, open = { error("not a screen: $it") }, checklistExists = { it != DELETED }, openChecklist = { opened += it }, onChecklistGone = { gone += it },
                fillExists = { fill, list -> fill == 12L && list == 7L }, openFill = { fills += it },
            )
        }.also { runCurrent() }

        // The tap outlives a rotation before the shell is up.
        val waiting = DeskWidgetTap().apply { onCreate(null, restored = false, saved = null, fromHistory = false, checklistId = 7, fillId = 12) }
        val tap = DeskWidgetTap().apply { onCreate(null, restored = true, saved = waiting.toSave(), fromHistory = false) }
        showing(tap)
        assertEquals(listOf(12L), fills)

        tap.onNewIntent(null, checklistId = 7, fillId = 13)
        runCurrent()
        assertEquals(listOf(7L), opened)
        tap.onNewIntent(null, checklistId = DELETED, fillId = 12)
        runCurrent()
        assertEquals(listOf(DELETED), gone)
        assertEquals(listOf(12L), fills)
    }

    @Test
    fun itIsNotTakenForATapOnAReminder() {
        val intent = tapped(7)
        assertNotEquals(ReminderReceiver.ACTION_OPEN_CHECKLIST, intent.action)
        assertEquals(7, DeskWidgetIntents.checklistIdOf(intent))
    }

    private companion object {
        const val DELETED = 9L
    }
}
