package com.antonchuraev.homesearchchecklist.feature.home.presentation.hints

import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.datastore.api.HintsRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeHintGroup
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeHintRecord
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeOffer
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeOfferDay
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.epochDayOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.datetime.TimeZone
import kotlin.coroutines.cancellation.CancellationException

/**
 * What happened to the Home hints and to every other offer on Home, day by day. The places that offer something write
 * here, so a failed write is logged and never stops them.
 *
 * @param enabled false = no hints on this platform: nothing is stored, and the other offers keep their own rules.
 */
class HomeHintJournal(
    private val hints: HintsRepository,
    private val logger: AppLogger,
    val enabled: Boolean,
    private val nowMs: () -> Long,
    private val timeZone: () -> TimeZone = { TimeZone.currentSystemDefault() },
) {
    val offers: Flow<HomeOfferDay> = if (enabled) hints.homeOfferDay else flowOf(HomeOfferDay())

    fun today(): Long = epochDayOf(nowMs(), timeZone())

    suspend fun record(): HomeHintRecord = hints.homeHints.first()

    suspend fun fixGroup(newInstall: Boolean) =
        update("group") { it.withGroup(if (newInstall) HomeHintGroup.New else HomeHintGroup.LongTime, today()) }

    /** Called by the action itself, whoever started it. */
    suspend fun done(id: HomeHintId) = update("${id.key} done") { it.afterDone(id.key) }

    suspend fun shown(id: HomeHintId) = update("${id.key} shown") { it.afterShown(id.key, today()) }
    suspend fun closed(id: HomeHintId) = update("${id.key} closed") { it.afterClosed(id.key) }
    suspend fun tapped() = update("tap") { it.afterTapped() }

    /** For an offer that can wait: true = nothing else was offered today, and the day is now [offer]'s. */
    suspend fun claim(offer: HomeOffer): Boolean {
        if (!enabled) return true
        return guarded("claim ${offer.key}", default = false) { hints.claimHomeOffer(offer, today()) }
    }

    /** For an offer that cannot wait: it shows anyway, and the later ones see it. */
    suspend fun mark(offer: HomeOffer) {
        if (enabled) guarded("mark ${offer.key}", Unit) { hints.markHomeOffer(offer, today()) }
    }

    private suspend fun update(what: String, transform: (HomeHintRecord) -> HomeHintRecord) {
        if (enabled) guarded(what, Unit) { hints.updateHomeHints(transform) }
    }

    private suspend fun <T> guarded(what: String, default: T, block: suspend () -> T): T = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logger.error(TAG, "$what not stored: ${e.message}", e)
        default
    }

    private companion object {
        const val TAG = "HomeHints"
    }
}
