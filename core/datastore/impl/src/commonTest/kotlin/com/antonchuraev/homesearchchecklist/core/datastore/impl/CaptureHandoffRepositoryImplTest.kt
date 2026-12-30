package com.antonchuraev.homesearchchecklist.core.datastore.impl

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppDatastore
import com.antonchuraev.homesearchchecklist.core.datastore.api.FirstInputPrompt
import com.antonchuraev.homesearchchecklist.core.datastore.api.KeptDraft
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

class CaptureHandoffRepositoryImplTest {

    private val logger = Logger()

    private fun TestScope.repo(store: DataStore<Preferences>) =
        CaptureHandoffRepositoryImpl(AppDatastore(store, StandardTestDispatcher(testScheduler)), logger)

    @Test
    fun aDraft_isKeptWithItsTime_untilDropped() = runTest {
        val repo = repo(Store())
        assertNull(repo.kept())
        val draft = KeptDraft("Milk\nBread", "at:5")
        repo.keep(draft)
        assertEquals(draft, repo.kept())
        repo.keep(KeptDraft("Milk"))
        assertEquals(KeptDraft("Milk", due = null), repo.kept())
        repo.drop()
        assertNull(repo.kept())
    }

    @Test
    fun thePrompt_isNoneOnAnOldInstall_andKeepsItsValue() = runTest {
        val repo = repo(Store())
        assertEquals(FirstInputPrompt.None, repo.inputPrompt())
        repo.setInputPrompt(FirstInputPrompt.Armed)
        assertEquals(FirstInputPrompt.Armed, repo.inputPrompt())
    }

    @Test
    fun anUnreadableStore_opensNothing_andSaysSo() = runTest {
        val repo = repo(Broken)
        assertNull(repo.kept())
        assertEquals(FirstInputPrompt.Done, repo.inputPrompt())
        assertEquals(2, logger.errors)
        assertFailsWith<IllegalStateException> { repo.keep(KeptDraft("Milk")) }
    }

    @Test
    fun anUnknownPromptValue_opensNothing() = runTest {
        val store = Store(mutablePreferencesOf(stringPreferencesKey(KEY_FIRST_INPUT_PROMPT) to "Later"))
        assertEquals(FirstInputPrompt.Done, repo(store).inputPrompt())
    }

    private class Store(initial: Preferences = emptyPreferences()) : DataStore<Preferences> {
        override val data = MutableStateFlow(initial)
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            transform(data.value).also { data.value = it }
    }

    private object Broken : DataStore<Preferences> {
        override val data: Flow<Preferences> = flow { error("unreadable") }
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences = error("disk full")
    }

    private class Logger : AppLogger {
        var errors = 0
        override fun debug(tag: String, message: String) = Unit
        override fun info(tag: String, message: String) = Unit
        override fun warning(tag: String, message: String) = Unit
        override fun error(tag: String, message: String, throwable: Throwable?) {
            errors++
        }
    }
}
