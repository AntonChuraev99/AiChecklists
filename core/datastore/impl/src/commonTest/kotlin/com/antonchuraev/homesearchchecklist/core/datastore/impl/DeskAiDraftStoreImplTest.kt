package com.antonchuraev.homesearchchecklist.core.datastore.impl

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppDatastore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/** The saved draft of an AI widget (ai-widget FEATURE_SPEC §4.2): opaque text, one key. */
class DeskAiDraftStoreImplTest {

    @Test
    fun whatIsWrittenComesBack_andNullRemovesIt() = runTest {
        val drafts = store(MemoryStore())
        assertNull(drafts.read())
        drafts.write("""{"draft":{"prompt":"книги"}}""")
        assertEquals("""{"draft":{"prompt":"книги"}}""", drafts.read())
        drafts.write(null)
        assertNull(drafts.read())
    }

    @Test
    fun aBrokenStoreReadsAsEmpty_andIsReported() = runTest {
        val logger = Logger()
        assertNull(store(BrokenStore(), logger).read())
        assertEquals(1, logger.errors)
    }

    /** A request that was not saved must not be sent, so the caller has to know. */
    @Test
    fun aFailedWriteIsThrown() = runTest {
        val drafts = store(BrokenStore())
        assertFailsWith<IllegalStateException> { drafts.write("x") }
    }

    private fun TestScope.store(store: DataStore<Preferences>, logger: AppLogger = Logger()) =
        DeskAiDraftStoreImpl(AppDatastore(store, StandardTestDispatcher(testScheduler)), logger)

    private class MemoryStore : DataStore<Preferences> {
        private val state = MutableStateFlow<Preferences>(mutablePreferencesOf())
        override val data: Flow<Preferences> get() = state
        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
            transform(state.value).also { state.value = it }
    }

    private class BrokenStore : DataStore<Preferences> {
        override val data: Flow<Preferences> = flow { throw IllegalStateException("corrupt") }
        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
            throw IllegalStateException("disk full")
    }

    private class Logger : AppLogger {
        var errors = 0
        override fun debug(tag: String, message: String) = Unit
        override fun info(tag: String, message: String) = Unit
        override fun warning(tag: String, message: String) = Unit
        override fun error(tag: String, message: String, throwable: Throwable?) { errors++ }
    }
}
