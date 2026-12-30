package com.antonchuraev.homesearchchecklist.core.datastore.api

/**
 * What the first screen hands to the task field of the app, kept on the device so a process death in
 * between loses nothing. Per device, never synced.
 */
interface CaptureHandoffRepository {

    /** Keeps the typed text until the task field shows it. Throws when the write does not land. */
    suspend fun keep(draft: KeptDraft)

    /** The kept text, or null (also when unreadable: logged). */
    suspend fun kept(): KeptDraft?

    /** The task field shows the text now. Throws when the write does not land. */
    suspend fun drop()

    /** Unreadable = [FirstInputPrompt.Done], logged: a field that does not open is better than one on every launch. */
    suspend fun inputPrompt(): FirstInputPrompt

    /** Throws when the write does not land. */
    suspend fun setInputPrompt(prompt: FirstInputPrompt)
}

/** [due] is the wire form of the draft's chips (date, star); null = none is on. */
data class KeptDraft(val text: String, val due: String? = null)

/** The task field opens by itself over an empty Inbox once per install. */
enum class FirstInputPrompt {
    /** Never asked for: every install from before the first screen took a task. */
    None,

    /** The next launch opens it if the Inbox is still empty. */
    Armed,

    /** Opened, or no longer needed. */
    Done,
}
