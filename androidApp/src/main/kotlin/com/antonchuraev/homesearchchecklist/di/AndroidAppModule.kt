package com.antonchuraev.homesearchchecklist.di

import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.CompletedItemsRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskWidgetPinner
import com.antonchuraev.homesearchchecklist.widget.desk.AndroidDeskWidgetPinner
import com.antonchuraev.homesearchchecklist.notification.ReminderScheduler
import com.antonchuraev.homesearchchecklist.widget.data.WidgetRepository
import com.antonchuraev.homesearchchecklist.widget.data.WidgetStateManager
import org.koin.dsl.module

/**
 * Koin module for androidApp-specific bindings.
 *
 * These bindings reference classes that live in :androidApp (widget, notification)
 * to avoid circular dependency with :composeApp.
 *
 * Loaded by GistiAndroidApplication in addition to the base appModule.
 */
val androidAppModule = module {
    // Widget dependencies
    single { WidgetRepository(get(), get(), get(), completedItems = get<CompletedItemsRepository>()) }
    single { WidgetStateManager(get()) }
    // Desk → launcher pin port (FEATURE_SPEC §10). Overrides appModule's UnsupportedDeskWidgetPinner:
    // this module is loaded after appModule (GistiAndroidApplication), with allowOverride(true).
    single<DeskWidgetPinner> { AndroidDeskWidgetPinner(context = get(), stateManager = get(), logger = get()) }

    // Reminder scheduler — Android AlarmManager impl of ChecklistReminderScheduler
    single<ChecklistReminderScheduler> { ReminderScheduler(get(), get()) }
}
