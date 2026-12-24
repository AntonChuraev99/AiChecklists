package com.antonchuraev.homesearchchecklist.widget

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.LocaleList
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.glance.GlanceComposable
import androidx.glance.LocalContext
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.provideContent
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppLanguage
import com.antonchuraev.homesearchchecklist.core.datastore.api.LanguageRepository
import kotlinx.coroutines.flow.first
import org.koin.core.Koin

/**
 * This context in the language chosen in the app: strings, plurals and dates. A widget is composed outside the
 * app's own screens, so the choice has to be applied to it by hand; `System` follows the phone.
 */
internal fun Context.inLanguage(language: AppLanguage): Context {
    val locales = language.tag?.let(LocaleList::forLanguageTags) ?: Resources.getSystem().configuration.locales
    return createConfigurationContext(Configuration(resources.configuration).apply { setLocales(locales) })
}

/** [content] whose `LocalContext` speaks [language]. */
@Composable
@GlanceComposable
internal fun InLanguage(language: AppLanguage, content: @Composable @GlanceComposable () -> Unit) {
    val context = LocalContext.current
    val localized = remember(context, language) { context.inLanguage(language) }
    CompositionLocalProvider(LocalContext provides localized, content = content)
}

/** [provideContent] in the app's language; a widget on screen follows a change of it. */
internal suspend fun GlanceAppWidget.provideContentInAppLanguage(koin: Koin, content: @Composable @GlanceComposable () -> Unit): Nothing {
    val languages = koin.get<LanguageRepository>().language
    val initial = languages.first()
    provideContent {
        val language by languages.collectAsState(initial)
        InLanguage(language, content)
    }
}
