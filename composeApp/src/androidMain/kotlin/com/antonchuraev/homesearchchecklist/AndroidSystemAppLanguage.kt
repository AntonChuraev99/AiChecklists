package com.antonchuraev.homesearchchecklist

import android.app.LocaleManager
import android.content.Context
import android.os.Build
import android.os.LocaleList
import com.antonchuraev.homesearchchecklist.core.datastore.api.SystemAppLanguage

/** The per-app language of Android 13+. Below it there is none: [tags] is null and [set] does nothing. */
class AndroidSystemAppLanguage(private val context: Context) : SystemAppLanguage {

    override fun tags(): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        return context.getSystemService(LocaleManager::class.java)?.applicationLocales?.toLanguageTags()
    }

    override fun set(tag: String?) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        context.getSystemService(LocaleManager::class.java)?.applicationLocales =
            tag?.let(LocaleList::forLanguageTags) ?: LocaleList.getEmptyLocaleList()
    }
}
