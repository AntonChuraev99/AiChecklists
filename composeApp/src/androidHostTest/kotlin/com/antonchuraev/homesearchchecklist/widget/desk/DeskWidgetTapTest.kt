package com.antonchuraev.homesearchchecklist.widget.desk

import com.antonchuraev.homesearchchecklist.widget.desk.DeskWidgetIntents.Destination
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** One tap on a launcher widget opens its screen once, whatever Android does with the activity around it. */
@OptIn(ExperimentalCoroutinesApi::class)
class DeskWidgetTapTest {

    private val shell = CompletableDeferred<Unit>()
    private val opened = mutableListOf<Destination>()

    private fun TestScope.show(tap: DeskWidgetTap) = backgroundScope.launch { tap.openEach({ shell.await() }, opened::add) }.also { runCurrent() }

    private fun launched(destination: Destination?) =
        DeskWidgetTap().apply { onCreate(destination, restored = false, saved = null, fromHistory = false) }

    /** The activity is recreated with the same intent and what the old one saved. */
    private fun DeskWidgetTap.recreated(destination: Destination?) =
        DeskWidgetTap().also { it.onCreate(destination, restored = true, saved = toSave(), fromHistory = false) }

    @Test
    fun aColdStartWaitsForTheAppShell() = runTest {
        show(launched(Destination.CapturePhoto))
        assertEquals(emptyList(), opened, "the splash would wipe it")
        shell.complete(Unit)
        runCurrent()
        assertEquals(listOf(Destination.CapturePhoto), opened)
    }

    @Test
    fun aRotationDoesNotOpenItAgain() = runTest {
        shell.complete(Unit)
        val first = launched(Destination.CapturePhoto)
        val screen = show(first)
        screen.cancel()
        show(first.recreated(Destination.CapturePhoto))
        assertEquals(listOf(Destination.CapturePhoto), opened)
    }

    @Test
    fun aRotationBeforeTheShellKeepsTheTap() = runTest {
        val first = launched(Destination.CapturePdf)
        val screen = show(first)
        screen.cancel()
        show(first.recreated(Destination.CapturePdf))
        shell.complete(Unit)
        runCurrent()
        assertEquals(listOf(Destination.CapturePdf), opened)
    }

    @Test
    fun aReturnFromRecentsIsNotATap() = runTest {
        shell.complete(Unit)
        show(DeskWidgetTap().apply { onCreate(Destination.CaptureLink, restored = false, saved = null, fromHistory = true) })
        assertEquals(emptyList(), opened)
    }

    @Test
    fun everyTapOnARunningAppOpens() = runTest {
        shell.complete(Unit)
        val tap = launched(null)
        show(tap)
        repeat(2) {
            tap.onNewIntent(Destination.Today)
            runCurrent()
        }
        tap.onNewIntent(null)
        runCurrent()
        assertEquals(listOf(Destination.Today, Destination.Today), opened)
    }

    @Test
    fun theLastTapBeforeTheShellWins() = runTest {
        val tap = launched(Destination.Calendar)
        show(tap)
        tap.onNewIntent(Destination.CaptureLink)
        shell.complete(Unit)
        runCurrent()
        assertEquals(listOf(Destination.CaptureLink), opened)
    }
}
