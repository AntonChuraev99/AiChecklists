package com.antonchuraev.homesearchchecklist.core.datastore.impl

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppDatastore
import com.antonchuraev.homesearchchecklist.core.datastore.api.MorningSummaryAlarm
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MorningSummaryRepositoryImplTest {

    private val logger = Logger()

    @Test
    fun untouched_isOff_andOffersEight() = runTest {
        val repo = repo(alarm = null)
        assertNull(repo.timeMinutes.first())
        assertEquals(480, repo.chosenTimeMinutes.first())
        assertEquals(0L, repo.changedAtMillis())
    }

    @Test
    fun turnedOff_remembersTheTime_midnightIncluded() = runTest {
        val repo = repo(alarm = null)
        for (minutes in listOf(420, 0, 1439)) {
            repo.setTimeMinutes(minutes)
            assertEquals(minutes, repo.timeMinutes.first())
            repo.setTimeMinutes(null)
            repo.setTimeMinutes(null)
            assertNull(repo.timeMinutes.first())
            assertEquals(minutes, repo.chosenTimeMinutes.first())
        }
    }

    @Test
    fun everyChange_rearmsAfterTheWrite_andIsStamped() = runTest {
        val seen = mutableListOf<Int?>()
        lateinit var repo: MorningSummaryRepositoryImpl
        repo = repo(alarm = { seen += repo.timeMinutes.first() })
        repo.setTimeMinutes(540)
        repo.setTimeMinutes(null)
        assertEquals(listOf(540, null), seen)
        assertEquals(NOW, repo.changedAtMillis())
    }

    @Test
    fun aFailedAlarm_keepsTheSetting_andIsLogged() = runTest {
        val repo = repo(alarm = { error("no alarm service") })
        repo.setTimeMinutes(540)
        assertEquals(540, repo.timeMinutes.first())
        assertEquals(1, logger.errors)
    }

    @Test
    fun supported_onlyWithAnAlarm() = runTest {
        assertFalse(repo(alarm = null).isSupported)
        assertTrue(repo(alarm = {}).isSupported)
    }

    @Test
    fun notATimeOfDay_isRefused() = runTest {
        assertFailsWith<IllegalArgumentException> { repo(alarm = null).setTimeMinutes(1440) }
    }

    @Test
    fun unreadableStore_isOff_andLogged() = runTest {
        val broken = object : DataStore<Preferences> {
            override val data: Flow<Preferences> = flow { throw IllegalStateException("corrupt") }
            override suspend fun updateData(transform: suspend (Preferences) -> Preferences) = error("read only")
        }
        val repo = MorningSummaryRepositoryImpl(AppDatastore(broken), logger, { NOW }) { null }
        assertNull(repo.timeMinutes.first())
        assertEquals(1, logger.errors)
    }

    private fun TestScope.repo(alarm: MorningSummaryAlarm?) = MorningSummaryRepositoryImpl(
        AppDatastore(InMemoryStore(), StandardTestDispatcher(testScheduler)),
        logger,
        { NOW },
    ) { alarm }

    private class InMemoryStore : DataStore<Preferences> {
        private val state = MutableStateFlow<Preferences>(mutablePreferencesOf())
        override val data: Flow<Preferences> get() = state
        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
            transform(state.value).also { state.value = it }
    }

    private class Logger : AppLogger {
        var errors = 0
        override fun debug(tag: String, message: String) {}
        override fun info(tag: String, message: String) {}
        override fun warning(tag: String, message: String) {}
        override fun error(tag: String, message: String, throwable: Throwable?) {
            errors++
        }
    }

    private companion object {
        const val NOW = 1_800_000_000_000L
    }
}
