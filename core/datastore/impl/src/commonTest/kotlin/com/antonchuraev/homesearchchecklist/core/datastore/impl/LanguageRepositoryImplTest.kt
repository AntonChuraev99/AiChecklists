package com.antonchuraev.homesearchchecklist.core.datastore.impl

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppDatastore
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppLanguage
import com.antonchuraev.homesearchchecklist.core.datastore.api.SystemAppLanguage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** The latest choice wins, wherever it was made; a write to the system recreates the Activity, so each one is counted. */
class LanguageRepositoryImplTest {

    private val store = MemoryStore()
    private val system = FakeSystem()

    /** The bug: `cmd locale set-app-locales … ru-RU`, start the app → `[]`, everything in English. */
    @Test
    fun chosenInTheSystem_neverInTheApp_isKeptAndShown() = runTest {
        system.tags = "ru-RU"
        val repo = repo()
        assertEquals(AppLanguage.Russian, repo.language.first(), "a reminder reads it before the app is opened")
        repeat(3) { repo.syncWithSystem() }
        assertEquals("ru-RU", system.tags)
        assertEquals(emptyList(), system.writes)
        assertEquals(AppLanguage.Russian, repo.language.first())
    }

    @Test
    fun nothingChosenAnywhere_followsThePhone() = runTest {
        val repo = repo()
        repo.syncWithSystem()
        assertEquals(AppLanguage.System, repo.language.first())
        assertEquals(emptyList(), system.writes)
    }

    @Test
    fun chosenInTheApp_isHandedToTheSystemOnce() = runTest {
        val repo = repo()
        repo.syncWithSystem()
        repo.setLanguage(AppLanguage.Russian)
        repeat(3) { repo.syncWithSystem() }
        assertEquals(listOf<String?>("ru"), system.writes)
        assertEquals(AppLanguage.Russian, repo.language.first())
    }

    @Test
    fun theLatestChoiceWins_inBothDirections() = runTest {
        val repo = repo()
        repo.setLanguage(AppLanguage.English)
        repo.syncWithSystem()

        system.tags = "hi-IN"
        assertEquals(AppLanguage.Hindi, repo.language.first())
        repo.syncWithSystem()
        assertEquals("hi-IN", system.tags)

        repo.setLanguage(AppLanguage.Russian)
        assertEquals(AppLanguage.Russian, repo.language.first())
        repo.syncWithSystem()
        assertEquals("ru", system.tags)

        system.tags = ""
        repo.syncWithSystem()
        assertEquals(AppLanguage.System, repo.language.first(), "\"System default\" in the system settings is a choice too")

        repo.setLanguage(AppLanguage.Hindi)
        repo.syncWithSystem()
        repo.setLanguage(AppLanguage.System)
        repo.syncWithSystem()
        assertEquals("", system.tags)
        assertEquals(listOf("en", "ru", "hi", null), system.writes)
    }

    /** Updated from a version that kept no record of the last sync. */
    @Test
    fun firstRunAfterTheUpdate() = runTest {
        val repo = repo()
        repo.setLanguage(AppLanguage.English)
        system.tags = "en"
        repo.syncWithSystem()
        assertEquals(emptyList(), system.writes)

        store.clear()
        repo.setLanguage(AppLanguage.English)
        system.tags = "ru"
        assertEquals(AppLanguage.Russian, repo.language.first(), "it was overwritten at every start, so it is newer")

        store.clear()
        repo.setLanguage(AppLanguage.English)
        system.tags = ""
        repo.syncWithSystem()
        assertEquals("en", system.tags)
    }

    @Test
    fun aLanguageWithoutTranslation_isLeftToTheSystem() = runTest {
        val repo = repo()
        repo.setLanguage(AppLanguage.Russian)
        repo.syncWithSystem()
        system.tags = "de-DE"
        repeat(2) { repo.syncWithSystem() }
        assertEquals(AppLanguage.System, repo.language.first())
        assertEquals("de-DE", system.tags)
    }

    /** The write to the system recreates the Activity and cancels the sync: the next one must not start over. */
    @Test
    fun cancelledByTheRecreation_doesNotLoop() = runTest {
        val repo = repo()
        repo.setLanguage(AppLanguage.Russian)
        system.onSet = { throw CancellationException("recreated") }
        assertFailsWith<CancellationException> { repo.syncWithSystem() }
        repeat(3) { repo.syncWithSystem() }
        assertEquals(listOf<String?>("ru"), system.writes)
        assertEquals(AppLanguage.Russian, repo.language.first())
    }

    @Test
    fun withoutASystemSetting_theAppsOwnChoiceIsAllThereIs() = runTest {
        for (none in listOf(null, FakeSystem(tags = null))) {
            val repo = LanguageRepositoryImpl(AppDatastore(MemoryStore(), StandardTestDispatcher(testScheduler)), none)
            assertEquals(AppLanguage.System, repo.language.first())
            repo.setLanguage(AppLanguage.Hindi)
            repo.syncWithSystem()
            assertEquals(AppLanguage.Hindi, repo.language.first())
            assertEquals(emptyList(), none?.writes.orEmpty())
        }
    }

    private fun TestScope.repo() = LanguageRepositoryImpl(AppDatastore(store, StandardTestDispatcher(testScheduler)), system)

    private class FakeSystem(var tags: String? = "") : SystemAppLanguage {
        val writes = mutableListOf<String?>()
        var onSet: () -> Unit = {}
        override fun tags() = tags
        override fun set(tag: String?) {
            writes += tag
            tags = tag.orEmpty()
            onSet()
        }
    }

    private class MemoryStore : DataStore<Preferences> {
        override val data = MutableStateFlow<Preferences>(mutablePreferencesOf())
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            transform(data.value).also { data.value = it }

        fun clear() {
            data.value = mutablePreferencesOf()
        }
    }
}
