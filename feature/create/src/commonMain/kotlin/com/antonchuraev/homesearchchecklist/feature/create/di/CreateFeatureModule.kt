package com.antonchuraev.homesearchchecklist.feature.create.di

import com.antonchuraev.homesearchchecklist.feature.create.data.repository.TemplatesJsonSource
import com.antonchuraev.homesearchchecklist.feature.create.presentation.create.CreateChecklistViewModel
import com.antonchuraev.homesearchchecklist.feature.create.presentation.preview.TemplatePreviewViewModel
import com.antonchuraev.homesearchchecklist.feature.create.presentation.templates.TemplatesViewModel
import com.antonchuraev.homesearchchecklist.feature.create.resources.ComposeResourcesTemplatesJsonSource
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/**
 * UI bindings of the create feature. The data bindings live in [createDataModule]
 * (`:feature:create:data`); it is included here so this module stays self-contained, and Koin
 * loads a module included from several places once.
 */
val createFeatureModule = module {
    includes(createDataModule)

    // The templates catalog is a Compose Resource of this module — the data module reads it
    // through this port.
    single<TemplatesJsonSource> { ComposeResourcesTemplatesJsonSource }

    // ViewModels
    viewModel { params ->
        CreateChecklistViewModel(
            editChecklistId = params.getOrNull<Long>(),
            initialText = params.getOrNull<String>(),
            checklistRepository = get(),
            appNavigator = get(),
            analyticsTracker = get(),
            getUserLimitsUseCase = get(),
            reminderScheduler = get(),
            logger = get(),
            activationCoordinator = get(),
            // The nav arm, forwarded by CreateChecklistScreen. Absent (older call sites / previews)
            // means the CONTROL arm, whose form must stay exactly what it was before the redesign.
            useProjectForm = params.getOrNull<Boolean>() ?: false,
            createWeeklyChecklistUseCase = get(),
            oneShotReminderLimitGate = get(),
            reminderCoordinator = get(),
        )
    }
    viewModelOf(::TemplatesViewModel)
    viewModelOf(::TemplatePreviewViewModel)
}
