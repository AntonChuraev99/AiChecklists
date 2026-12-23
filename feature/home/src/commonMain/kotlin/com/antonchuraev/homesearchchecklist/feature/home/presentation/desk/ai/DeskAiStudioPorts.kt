package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai

import androidx.compose.ui.text.intl.Locale
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.datastore.api.DeskAiDraftStore
import com.antonchuraev.homesearchchecklist.core.datastore.api.LanguageRepository
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskMessage
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPlacement
import com.antonchuraev.homesearchchecklist.feature.user.domain.repository.CreditsConfigProvider
import com.antonchuraev.homesearchchecklist.feature.user.domain.repository.UserDataRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** Served numbers; null = not known, so the text goes without a number. */
data class DeskAiPrices(val build: Int? = null, val edit: Int? = null)

/** The wallet that pays for a widget. */
interface DeskAiWallet {
    /** Blank while the device has no server user, or before it is read. */
    val userId: Flow<String>

    /** null = unknown. It is only shown: the server decides who can pay. */
    val balance: Flow<Int?>
    val prices: Flow<DeskAiPrices>

    suspend fun currentUserId(): String

    /** Registers the device user; its id, or null when that failed (logged). */
    suspend fun register(): String?

    /** The balance from an answer of the server. */
    suspend fun setBalance(credits: Int)

    /** The last good prices stay after a failure. */
    suspend fun refreshPrices()
}

class DeskAiWalletImpl(
    private val users: UserDataRepository,
    private val credits: CreditsConfigProvider,
    private val logger: AppLogger,
) : DeskAiWallet {

    override val userId: Flow<String> = users.getUserDataFlow().map { it.userId }.distinctUntilChanged()

    override val balance: Flow<Int?> =
        users.getUserDataFlow().map { user -> user.aiCredits.takeIf { user.userId.isNotBlank() } }.distinctUntilChanged()

    override val prices: Flow<DeskAiPrices> = credits.config.map { DeskAiPrices(build = it?.actionCost, edit = it?.aiWidgetEditCost) }

    override suspend fun currentUserId(): String = users.getUserData().userId

    override suspend fun register(): String? = users.ensureUserRegistered().fold(
        onSuccess = { it.userData.userId.takeIf { id -> id.isNotBlank() } },
        onFailure = { e ->
            if (e is CancellationException) throw e
            logger.error(TAG, "no server user for an AI widget: ${e.message}", e)
            null
        },
    )

    override suspend fun setBalance(credits: Int) {
        try {
            users.setAiCredits(credits)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Only the number on screen is old then; the server keeps the real one.
            logger.error(TAG, "balance not stored: ${e.message}", e)
        }
    }

    override suspend fun refreshPrices() {
        // The provider logs its own failure and keeps the last good value.
        credits.refresh()
    }

    private companion object {
        const val TAG = "DeskAi"
    }
}

/** The language chosen in the app, or the device's own: it decides the title's language when the wish does not. */
suspend fun deskAiLanguage(languages: LanguageRepository): String =
    languages.language.first().tag ?: Locale.current.toLanguageTag()

/**
 * What the AI widget needs from the app.
 *
 * @property available the entries show and requests are sent. While false nothing is read or sent; kept tiles are
 *   drawn all the same.
 */
class DeskAiDeps(
    val api: DeskAiWidgetApi,
    val drafts: DeskAiDraftStore,
    val wallet: DeskAiWallet,
    val language: suspend () -> String,
    val available: Boolean = false,
)

/** What the controller needs from the desk it works on. */
internal interface DeskAiStudioHost {
    /** The lists as they are now. */
    suspend fun requestData(): DeskAiRequestData

    /** The stored tiles, read when the desk has not loaded them yet. */
    suspend fun placements(): List<DeskPlacement>
    fun placement(tileId: Long): DeskPlacement?
    fun isHomeFull(): Boolean

    /** The Free limit of lists. */
    suspend fun canCreateList(): Boolean

    /** An empty list through the ordinary creation path. */
    suspend fun createList(name: String): Long

    /**
     * Writes [widget] as one undoable op: a new tile, or a new recipe in [tileId]. False = nothing was written, and
     * the user has been told.
     */
    suspend fun keep(widget: DeskAiDraftWidget, tileId: Long?): Boolean

    fun show(message: DeskMessage)
    fun openListLimit()
    fun openPaywall()
}
