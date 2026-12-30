package com.antonchuraev.homesearchchecklist.core.datastore.impl.di

import com.antonchuraev.homesearchchecklist.core.common.api.DeskOnboardingPicksStore
import com.antonchuraev.homesearchchecklist.core.datastore.api.ActivationPrefsRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.CaptureHandoffRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.DeskAiDraftStore
import com.antonchuraev.homesearchchecklist.core.datastore.api.DeskPrefsRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeViewPrefsRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.WidgetOfferGate
import com.antonchuraev.homesearchchecklist.core.datastore.impl.CaptureHandoffRepositoryImpl
import com.antonchuraev.homesearchchecklist.core.datastore.impl.DeskAiDraftStoreImpl
import com.antonchuraev.homesearchchecklist.core.datastore.impl.DeskOnboardingPicksStoreImpl
import com.antonchuraev.homesearchchecklist.core.datastore.impl.DeskPrefsRepositoryImpl
import com.antonchuraev.homesearchchecklist.core.datastore.impl.HomeViewPrefsRepositoryImpl
import com.antonchuraev.homesearchchecklist.core.datastore.impl.WidgetOfferGateImpl
import com.antonchuraev.homesearchchecklist.core.datastore.api.AiChatPreferencesRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.AiExperimentPrefsRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.FirstChecklistRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.HintsRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.InboxDisplayPrefsRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppLanguageSync
import com.antonchuraev.homesearchchecklist.core.datastore.api.LanguageRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.SystemAppLanguage
import com.antonchuraev.homesearchchecklist.core.datastore.api.MorningSummaryAlarm
import com.antonchuraev.homesearchchecklist.core.datastore.api.MorningSummaryRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.NavExperimentPrefsRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.ReminderDeliveryPrefsRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.TelegramLinkCacheRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.TelegramPromoPrefsRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.ThemeRepository
import com.antonchuraev.homesearchchecklist.core.datastore.impl.ActivationPrefsRepositoryImpl
import com.antonchuraev.homesearchchecklist.core.datastore.impl.AiChatPreferencesRepositoryImpl
import com.antonchuraev.homesearchchecklist.core.datastore.impl.AiExperimentPrefsRepositoryImpl
import com.antonchuraev.homesearchchecklist.core.datastore.impl.FirstChecklistRepositoryImpl
import com.antonchuraev.homesearchchecklist.core.datastore.impl.HintsRepositoryImpl
import com.antonchuraev.homesearchchecklist.core.datastore.impl.InboxDisplayPrefsRepositoryImpl
import com.antonchuraev.homesearchchecklist.core.datastore.impl.LanguageRepositoryImpl
import com.antonchuraev.homesearchchecklist.core.datastore.impl.MorningSummaryRepositoryImpl
import com.antonchuraev.homesearchchecklist.core.datastore.impl.NavExperimentPrefsRepositoryImpl
import com.antonchuraev.homesearchchecklist.core.datastore.impl.ReminderDeliveryPrefsRepositoryImpl
import com.antonchuraev.homesearchchecklist.core.datastore.impl.TelegramLinkCacheRepositoryImpl
import com.antonchuraev.homesearchchecklist.core.datastore.impl.TelegramPromoPrefsRepositoryImpl
import com.antonchuraev.homesearchchecklist.core.datastore.impl.ThemeRepositoryImpl
import org.koin.dsl.binds
import org.koin.dsl.module

val datastoreModule = module {
    single<ThemeRepository> { ThemeRepositoryImpl(dataStore = get()) }
    // SystemAppLanguage is bound on Android only (platformModule).
    single { LanguageRepositoryImpl(dataStore = get(), system = getOrNull<SystemAppLanguage>()) } binds
        arrayOf(LanguageRepository::class, AppLanguageSync::class)
    single<AiChatPreferencesRepository> { AiChatPreferencesRepositoryImpl(dataStore = get()) }
    single<HintsRepository> { HintsRepositoryImpl(dataStore = get(), logger = get()) }
    single<FirstChecklistRepository> { FirstChecklistRepositoryImpl(dataStore = get()) }
    single<ActivationPrefsRepository> { ActivationPrefsRepositoryImpl(dataStore = get()) }
    single<AiExperimentPrefsRepository> { AiExperimentPrefsRepositoryImpl(dataStore = get()) }
    single<NavExperimentPrefsRepository> { NavExperimentPrefsRepositoryImpl(dataStore = get()) }
    // logger: the read path degrades to defaults instead of throwing (a throw would pin the Inbox
    // tab on Loading forever), so the reason has to reach Crashlytics or the fallback is invisible.
    single<InboxDisplayPrefsRepository> {
        InboxDisplayPrefsRepositoryImpl(dataStore = get(), logger = get())
    }
    // logger: read failures degrade to Push (ReminderReceiver must still notify) and are reported.
    single<ReminderDeliveryPrefsRepository> {
        ReminderDeliveryPrefsRepositoryImpl(dataStore = get(), logger = get())
    }
    single<TelegramLinkCacheRepository> {
        TelegramLinkCacheRepositoryImpl(dataStore = get(), logger = get())
    }
    single<TelegramPromoPrefsRepository> {
        TelegramPromoPrefsRepositoryImpl(dataStore = get(), logger = get())
    }
    // MorningSummaryAlarm is bound on Android only (platformModule); without it the setting is not offered.
    single<MorningSummaryRepository> {
        MorningSummaryRepositoryImpl(dataStore = get(), logger = get(), alarm = { getOrNull<MorningSummaryAlarm>() })
    }
    // The first screen's text on its way to the task field.
    single<CaptureHandoffRepository> { CaptureHandoffRepositoryImpl(dataStore = get(), logger = get()) }
    // Home Deck per-device flags (FEATURE_SPEC §5.2).
    single<HomeViewPrefsRepository> { HomeViewPrefsRepositoryImpl(dataStore = get(), logger = get()) }
    single<DeskPrefsRepository> { DeskPrefsRepositoryImpl(dataStore = get(), logger = get()) }
    single<DeskOnboardingPicksStore> { DeskOnboardingPicksStoreImpl(dataStore = get(), logger = get()) }
    // single, not factory: tryClaim's Mutex must be shared by both offer triggers.
    single<WidgetOfferGate> { WidgetOfferGateImpl(dataStore = get(), logger = get()) }
    single<DeskAiDraftStore> { DeskAiDraftStoreImpl(dataStore = get(), logger = get()) }
}
