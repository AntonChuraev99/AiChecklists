package com.antonchuraev.homesearchchecklist.core.datastore.api

/**
 * The unfinished AI widget of this device: one opaque JSON string under the key `desk_ai_draft`
 * (`docs/designs/ai-widget-2026-12-23/FEATURE_SPEC.md` §4.2). Never synced. The value holds the user's words and
 * list names, so it is never logged.
 */
interface DeskAiDraftStore {

    /** null = nothing saved, or the store cannot be read (logged). Never throws. */
    suspend fun read(): String?

    /** null removes the value. Throws on failure: a request must not be sent before it is saved. */
    suspend fun write(value: String?)
}
