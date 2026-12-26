package com.antonchuraev.homesearchchecklist.core.datastore.api

/**
 * The language the operating system keeps for this app (Android 13+: system settings → the app → Language).
 * Bound on Android only.
 */
interface SystemAppLanguage {
    /** BCP-47 tags, comma-separated; empty = the app follows the phone; null = this system has no such setting. */
    fun tags(): String?

    /** Null [tag] = follow the phone. May recreate the Activity. */
    fun set(tag: String?)
}

/** Keeps the app's own language setting and [SystemAppLanguage] at one value: the latest one the person chose. */
interface AppLanguageSync {
    /** Writes to the system only a choice made in the app; a choice made in the system is taken over as it is. */
    suspend fun syncWithSystem()
}
