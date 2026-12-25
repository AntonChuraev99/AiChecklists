package com.antonchuraev.homesearchchecklist.feature.home.presentation.projects

import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.ProjectLookUi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.lang.reflect.Proxy
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The optimistic write of a project's colour and emoji, shared by the Projects tab and the project screen. */
class ProjectLookEditorTest {

    private val gate = CompletableDeferred<Unit>()
    private val written = mutableListOf<Triple<Long, Int?, String?>>()
    private var fails = false
    private var failures = 0
    private val errors = mutableListOf<Throwable?>()

    private val unused = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(ChecklistRepository::class.java)) { _, method, _ ->
        error("not expected: ${method.name}")
    } as ChecklistRepository

    private val repository = object : ChecklistRepository by unused {
        override suspend fun updateChecklistAppearance(checklistId: Long, colorIndex: Int?, emoji: String?) {
            gate.await()
            if (fails) error("disk is full")
            written += Triple(checklistId, colorIndex, emoji)
        }
    }

    private val logger = object : AppLogger {
        override fun debug(tag: String, message: String) = Unit
        override fun info(tag: String, message: String) = Unit
        override fun warning(tag: String, message: String) = Unit
        override fun error(tag: String, message: String, throwable: Throwable?) {
            errors += throwable
        }
    }

    private val editor = ProjectLookEditor(CoroutineScope(UnconfinedTestDispatcher()), repository, logger) { failures++ }
    private val start = ProjectLookUi(checklistId = 7, name = "Trip", colorIndex = null, emoji = null)

    @Test
    fun `a choice shows before the write and both land in order`() = runTest {
        editor.open(start)
        editor.setColor(3)
        editor.setEmoji("A")
        assertEquals(start.copy(colorIndex = 3, emoji = "A"), editor.look.value)
        assertEquals(emptyList(), written)

        gate.complete(Unit)
        assertEquals(listOf<Triple<Long, Int?, String?>>(Triple(7L, 3, null), Triple(7L, 3, "A")), written)
    }

    @Test
    fun `a failed write puts the previous look back, logs and reports`() = runTest {
        fails = true
        editor.open(start)
        editor.setColor(3)
        gate.complete(Unit)

        assertEquals(start, editor.look.value)
        assertEquals(1, failures)
        assertEquals("disk is full", errors.single()?.message)
    }

    @Test
    fun `a failure after the sheet closed does not open it again`() = runTest {
        fails = true
        editor.open(start)
        editor.setColor(3)
        editor.dismiss()
        gate.complete(Unit)

        assertNull(editor.look.value)
        assertEquals(1, failures)
    }
}
