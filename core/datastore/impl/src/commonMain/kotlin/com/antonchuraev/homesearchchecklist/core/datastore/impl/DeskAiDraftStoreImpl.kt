package com.antonchuraev.homesearchchecklist.core.datastore.impl

import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppDatastore
import com.antonchuraev.homesearchchecklist.core.datastore.api.DeskAiDraftStore
import kotlinx.coroutines.flow.first
import kotlin.coroutines.cancellation.CancellationException

internal const val KEY_DESK_AI_DRAFT = "desk_ai_draft"

private const val TAG = "DeskAiDraftStore"

/** An empty string is "nothing saved": `AppDatastore` has no removal, and an encoded draft is never empty. */
class DeskAiDraftStoreImpl(
    private val dataStore: AppDatastore,
    private val logger: AppLogger,
) : DeskAiDraftStore {

    override suspend fun read(): String? = try {
        dataStore.observeString(KEY_DESK_AI_DRAFT, defaultValue = "").first().takeIf { it.isNotEmpty() }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logger.error(TAG, "$KEY_DESK_AI_DRAFT read failed, treated as empty: ${e.message}", e)
        null
    }

    override suspend fun write(value: String?) = dataStore.saveString(KEY_DESK_AI_DRAFT, value.orEmpty())
}
