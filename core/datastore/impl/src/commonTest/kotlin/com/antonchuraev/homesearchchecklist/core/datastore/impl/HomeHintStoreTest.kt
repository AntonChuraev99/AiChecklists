package com.antonchuraev.homesearchchecklist.core.datastore.impl

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppDatastore
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeHintGroup
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeHintRecord
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeOffer
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeOfferDay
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
import kotlin.test.assertTrue

/** The Home hints' record and the one offer per day (DESIGN_SPEC home-hints-2026-12-23 §5). */
class HomeHintStoreTest {

    private val full = HomeHintRecord()
        .withGroup(HomeHintGroup.New, 20_000)
        .afterShown("switch", 20_001).afterShown("switch", 20_002).afterShown("add", 20_003)
        .afterClosed("add").afterDone("phone").afterDone("switch")

    @Test
    fun record_survivesTheStore() = runTest {
        val store = InMemoryStore()
        assertEquals(full, repo(store).updateHomeHints { full })
        assertEquals(full, repo(store).homeHints.first())
    }

    @Test
    fun record_unknownPartsAreLeftOut_theRestStays() {
        assertEquals(full, decodeHomeHintRecord(full.encode() + "|later=1"))
        assertEquals(HomeHintRecord(dismissStreak = 1), decodeHomeHintRecord("group=vip|group_day=soon|shown=broken|streak=1"))
        assertEquals(HomeHintRecord(), decodeHomeHintRecord(""))
    }

    @Test
    fun offer_firstOfTheDayWins_itselfIsNotRefused_tomorrowIsFree() = runTest {
        val repo = repo(InMemoryStore())
        assertTrue(repo.claimHomeOffer(HomeOffer.WidgetOffer, 20_000))
        assertFalse(repo.claimHomeOffer(HomeOffer.Hint, 20_000))
        assertTrue(repo.claimHomeOffer(HomeOffer.WidgetOffer, 20_000))
        assertTrue(repo.claimHomeOffer(HomeOffer.Hint, 20_001))
        assertEquals(HomeOfferDay(20_001, setOf(HomeOffer.Hint)), repo.homeOfferDay.first(), "a refused claim leaves no mark")
    }

    @Test
    fun offer_markNeverAsks_andBothStay() = runTest {
        val repo = repo(InMemoryStore())
        repo.markHomeOffer(HomeOffer.Hint, 20_000)
        repo.markHomeOffer(HomeOffer.NotificationsBanner, 20_000)
        assertEquals(HomeOfferDay(20_000, setOf(HomeOffer.Hint, HomeOffer.NotificationsBanner)), repo.homeOfferDay.first())
    }

    @Test
    fun unreadable_noGroup_andLogged() = runTest {
        val logger = Logger()
        val repo = HintsRepositoryImpl(AppDatastore(BrokenStore(), StandardTestDispatcher(testScheduler)), logger)
        assertEquals(HomeHintRecord(), repo.homeHints.first())
        assertEquals(HomeOfferDay(), repo.homeOfferDay.first())
        assertEquals(2, logger.errors)
        assertFailsWith<IllegalStateException> { repo.updateHomeHints { full } }
    }

    private fun TestScope.repo(store: DataStore<Preferences>) =
        HintsRepositoryImpl(AppDatastore(store, StandardTestDispatcher(testScheduler)), Logger())

    private class InMemoryStore : DataStore<Preferences> {
        private val state = MutableStateFlow<Preferences>(mutablePreferencesOf())
        override val data: Flow<Preferences> get() = state
        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
            transform(state.value).also { state.value = it }
    }

    private class BrokenStore : DataStore<Preferences> {
        override val data: Flow<Preferences> = flow { throw IllegalStateException("corrupt") }
        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences = error("read only")
    }

    private class Logger : AppLogger {
        var errors = 0
        override fun debug(tag: String, message: String) = Unit
        override fun info(tag: String, message: String) = Unit
        override fun warning(tag: String, message: String) = Unit
        override fun error(tag: String, message: String, throwable: Throwable?) { errors++ }
    }
}
