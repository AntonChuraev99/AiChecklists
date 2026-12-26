package com.antonchuraev.homesearchchecklist.core.datastore.impl

import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppDatastore
import com.antonchuraev.homesearchchecklist.core.datastore.api.CaptureHandoffRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.FirstInputPrompt
import com.antonchuraev.homesearchchecklist.core.datastore.api.KeptDraft
import kotlinx.coroutines.flow.first
import kotlin.coroutines.cancellation.CancellationException

internal const val KEY_CAPTURE_KEPT_DRAFT = "capture_kept_draft"
internal const val KEY_FIRST_INPUT_PROMPT = "first_input_prompt"

class CaptureHandoffRepositoryImpl(
    private val dataStore: AppDatastore,
    private val logger: AppLogger,
) : CaptureHandoffRepository {

    // One value, so text and time cannot come apart: the time's wire form on the first line (it has no
    // line breaks), the text after it.
    override suspend fun keep(draft: KeptDraft) {
        dataStore.saveString(KEY_CAPTURE_KEPT_DRAFT, "${draft.due.orEmpty()}\n${draft.text}")
    }

    override suspend fun kept(): KeptDraft? {
        val stored = read(KEY_CAPTURE_KEPT_DRAFT, default = "")
        val text = stored.substringAfter('\n', missingDelimiterValue = "")
        if (text.isBlank()) return null
        return KeptDraft(text = text, due = stored.substringBefore('\n').ifEmpty { null })
    }

    override suspend fun drop() = dataStore.saveString(KEY_CAPTURE_KEPT_DRAFT, "")

    override suspend fun inputPrompt(): FirstInputPrompt {
        val stored = read(KEY_FIRST_INPUT_PROMPT, default = FirstInputPrompt.Done.name)
        if (stored.isEmpty()) return FirstInputPrompt.None
        return FirstInputPrompt.entries.firstOrNull { it.name == stored } ?: FirstInputPrompt.Done
    }

    override suspend fun setInputPrompt(prompt: FirstInputPrompt) = dataStore.saveString(KEY_FIRST_INPUT_PROMPT, prompt.name)

    private suspend fun read(key: String, default: String): String = try {
        dataStore.observeString(key, "").first()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logger.error(TAG, "$key read failed, using '$default': ${e.message}", e)
        default
    }

    private companion object {
        const val TAG = "CaptureHandoff"
    }
}
