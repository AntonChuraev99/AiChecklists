package com.antonchuraev.homesearchchecklist.widget.desk

import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsParams
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Launcher ticks are parked on disk and reported from the next foreground (FEATURE_SPEC §10.2). Pins:
 * the event a tick becomes (full parameter map), order, the queue cap, that a flush empties the queue,
 * and that unreadable lines are dropped with a warning instead of blocking the rest.
 */
class PendingWidgetTicksTest {

    private class MemoryStorage : PendingWidgetTickStorage {
        var stored: String? = null
        override suspend fun append(line: String) { stored = PendingWidgetTickCodec.appendCapped(stored, line) }
        override suspend fun drain(): List<String> = PendingWidgetTickCodec.split(stored).also { stored = null }
    }

    private class RecordingTracker : AnalyticsTracker {
        val events = mutableListOf<Pair<String, Map<String, Any>>>()
        override fun setUserId(userId: String) = Unit
        override fun setUserProperties(properties: Map<String, Any>) = Unit
        override fun screenView(name: String) = Unit
        override fun event(name: String, params: Map<String, Any>) { events += name to params }
    }

    private class RecordingLogger : AppLogger {
        val warnings = mutableListOf<String>()
        val errors = mutableListOf<String>()
        override fun debug(tag: String, message: String) = Unit
        override fun info(tag: String, message: String) = Unit
        override fun warning(tag: String, message: String) { warnings += message }
        override fun error(tag: String, message: String, throwable: Throwable?) { errors += message }
    }

    @Test
    fun codecRoundTripsAndRejectsGarbage() {
        val tick = PendingWidgetTick(checked = true, surfaceKind = "Today", checklistId = 12L, occurredAtMillis = 1_700_000_000_000L)
        assertEquals(tick, PendingWidgetTickCodec.decode(PendingWidgetTickCodec.encode(tick)))
        val unchecked = tick.copy(checked = false, surfaceKind = SURFACE_KIND_CHECKLIST_WIDGET)
        assertEquals(unchecked, PendingWidgetTickCodec.decode(PendingWidgetTickCodec.encode(unchecked)))
        listOf("", "t2|1|Today|1|2", "t1|2|Today|1|2", "t1|1||1|2", "t1|1|Today|x|2", "t1|1|Today|1").forEach {
            assertNull(PendingWidgetTickCodec.decode(it), it)
        }
        // A separator or newline in the kind cannot break the line format.
        val odd = PendingWidgetTickCodec.decode(PendingWidgetTickCodec.encode(tick.copy(surfaceKind = "a|b\nc")))
        assertEquals("a_b_c", odd?.surfaceKind)
    }

    @Test
    fun queueKeepsTheNewestUpToTheCap() {
        var stored: String? = null
        repeat(5) { stored = PendingWidgetTickCodec.appendCapped(stored, "line$it", cap = 3) }
        assertEquals(listOf("line2", "line3", "line4"), PendingWidgetTickCodec.split(stored))
    }

    @Test
    fun flushReportsEachTickInOrderWithTheFullParameterMap_andEmptiesTheQueue() = runTest {
        val storage = MemoryStorage()
        val tracker = RecordingTracker()
        storage.append(PendingWidgetTickCodec.encode(PendingWidgetTick(true, "Today", 1L, 100L)))
        storage.append(PendingWidgetTickCodec.encode(PendingWidgetTick(false, SURFACE_KIND_CHECKLIST_WIDGET, 2L, 200L)))

        val sent = PendingWidgetTickFlusher(storage, tracker, RecordingLogger()).flush()

        assertEquals(2, sent)
        assertEquals(
            listOf(
                AnalyticsEvents.Item.CHECKED to mapOf<String, Any>(
                    AnalyticsEvents.Desk.PARAM_SURFACE to "widget",
                    AnalyticsEvents.Desk.PARAM_KIND to "Today",
                    AnalyticsParams.CHECKLIST_ID to "1",
                    PARAM_OCCURRED_AT to 100L,
                ),
                AnalyticsEvents.Item.UNCHECKED to mapOf<String, Any>(
                    AnalyticsEvents.Desk.PARAM_SURFACE to "widget",
                    AnalyticsEvents.Desk.PARAM_KIND to SURFACE_KIND_CHECKLIST_WIDGET,
                    AnalyticsParams.CHECKLIST_ID to "2",
                    PARAM_OCCURRED_AT to 200L,
                ),
            ),
            tracker.events,
        )
        assertNull(storage.stored, "a flush empties the queue")
        assertEquals(0, PendingWidgetTickFlusher(storage, tracker, null).flush(), "a second flush sends nothing")
    }

    @Test
    fun unreadableLineIsDroppedWithAWarning_andTheRestStillGoOut() = runTest {
        val storage = MemoryStorage()
        val tracker = RecordingTracker()
        val logger = RecordingLogger()
        storage.append("not-a-tick")
        storage.append(PendingWidgetTickCodec.encode(PendingWidgetTick(true, "Checklist", 3L, 300L)))

        assertEquals(1, PendingWidgetTickFlusher(storage, tracker, logger).flush())
        assertEquals(listOf(AnalyticsEvents.Item.CHECKED), tracker.events.map { it.first })
        assertTrue(logger.warnings.single().contains("not-a-tick"))
    }

    @Test
    fun drainFailureIsLoggedAndSendsNothing() = runTest {
        val broken = object : PendingWidgetTickStorage {
            override suspend fun append(line: String) = Unit
            override suspend fun drain(): List<String> = error("disk")
        }
        val tracker = RecordingTracker()
        val logger = RecordingLogger()
        assertEquals(0, PendingWidgetTickFlusher(broken, tracker, logger).flush())
        assertTrue(tracker.events.isEmpty())
        assertEquals(1, logger.errors.size)
    }
}
