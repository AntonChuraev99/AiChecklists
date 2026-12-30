package com.antonchuraev.homesearchchecklist.core.datastore.impl

import com.antonchuraev.homesearchchecklist.core.datastore.api.AppDatastore
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppLanguage
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppLanguageSync
import com.antonchuraev.homesearchchecklist.core.datastore.api.LanguageRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.SystemAppLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first

private const val KEY_LANGUAGE = "language"

/** What the app and the system had at the last sync, `AppLanguage|tags`; empty = never synced. */
private const val KEY_LANGUAGE_SYNCED = "language_synced"

/**
 * The language can be chosen in the app and, on Android 13+, in the system settings. Whichever side moved
 * since the last sync is the person's latest choice, and [language] already says so before the sync writes it:
 * a reminder or a widget may read it before the app is opened.
 */
class LanguageRepositoryImpl(
    private val dataStore: AppDatastore,
    private val system: SystemAppLanguage? = null,
) : LanguageRepository, AppLanguageSync {

    override val language: Flow<AppLanguage> = combine(
        dataStore.observeString(KEY_LANGUAGE, "").distinctUntilChanged(),
        dataStore.observeString(KEY_LANGUAGE_SYNCED, "").distinctUntilChanged(),
    ) { stored, synced -> latestChoice(languageNamed(stored), system?.tags(), SyncedLanguage.parse(synced)).language }

    override suspend fun setLanguage(language: AppLanguage) {
        dataStore.saveString(KEY_LANGUAGE, language.name)
    }

    override suspend fun syncWithSystem() {
        val system = system ?: return
        val tags = system.tags() ?: return
        val stored = dataStore.observeString(KEY_LANGUAGE, "").first()
        val synced = dataStore.observeString(KEY_LANGUAGE_SYNCED, "").first()
        val choice = latestChoice(languageNamed(stored), tags, SyncedLanguage.parse(synced))
        // Before the writes below: setting it recreates the Activity and may cancel them. The next sync then
        // sees the system moved to the very language the app has, and only writes that down.
        if (choice.tellSystem) system.set(choice.language.tag)
        if (choice.language != languageNamed(stored)) dataStore.saveString(KEY_LANGUAGE, choice.language.name)
        val now = SyncedLanguage(choice.language, system.tags() ?: tags).toString()
        if (now != synced) dataStore.saveString(KEY_LANGUAGE_SYNCED, now)
    }
}

/** An absent or unknown name reads as System: the app was never told a language. */
private fun languageNamed(name: String): AppLanguage =
    AppLanguage.entries.firstOrNull { it.name == name } ?: AppLanguage.System

internal data class SyncedLanguage(val language: AppLanguage, val tags: String) {
    override fun toString(): String = "${language.name}|$tags"

    companion object {
        fun parse(text: String): SyncedLanguage? =
            if (text.isEmpty()) null else SyncedLanguage(languageNamed(text.substringBefore('|')), text.substringAfter('|', ""))
    }
}

internal data class LanguageChoice(val language: AppLanguage, val tellSystem: Boolean)

/**
 * The person's latest choice.
 *
 * Without [synced] (the first run of this version) a language set in the system wins: every earlier version
 * overwrote it at each start, so one that differs was chosen after the last start. An empty one may simply
 * never have been set, so the app's own choice is handed over.
 *
 * @param systemTags see [SystemAppLanguage.tags].
 */
internal fun latestChoice(stored: AppLanguage, systemTags: String?, synced: SyncedLanguage?): LanguageChoice {
    if (systemTags == null) return LanguageChoice(stored, tellSystem = false)
    val before = synced ?: SyncedLanguage(AppLanguage.System, "")
    if (systemTags != before.tags) return LanguageChoice(languageOf(systemTags), tellSystem = false)
    return LanguageChoice(stored, tellSystem = stored != before.language)
}

/** A language the app has no translation for is System: the app shows what the system gives it. */
private fun languageOf(tags: String): AppLanguage =
    tags.split(',').firstNotNullOfOrNull { tag ->
        val language = tag.trim().substringBefore('-').lowercase()
        AppLanguage.entries.firstOrNull { it.tag == language }
    } ?: AppLanguage.System
