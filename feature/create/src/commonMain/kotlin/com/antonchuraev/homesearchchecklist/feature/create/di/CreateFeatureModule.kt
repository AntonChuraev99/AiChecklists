package com.antonchuraev.homesearchchecklist.feature.create.di

import com.antonchuraev.homesearchchecklist.feature.checklist.domain.desk.StarterChecklistCreator
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.desk.StarterTemplateCatalog
import com.antonchuraev.homesearchchecklist.feature.create.domain.usecase.CreateChecklistFromTemplateUseCase
import com.antonchuraev.homesearchchecklist.feature.create.data.repository.TemplatesRepositoryImpl
import com.antonchuraev.homesearchchecklist.feature.create.domain.repository.TemplatesRepository
import com.antonchuraev.homesearchchecklist.feature.create.domain.usecase.CreateChecklistFromGalleryTemplateUseCase
import com.antonchuraev.homesearchchecklist.feature.create.domain.usecase.CreateWeeklyChecklistUseCase
import com.antonchuraev.homesearchchecklist.feature.create.presentation.create.CreateChecklistViewModel
import com.antonchuraev.homesearchchecklist.feature.create.presentation.preview.TemplatePreviewViewModel
import com.antonchuraev.homesearchchecklist.feature.create.presentation.templates.TemplatesViewModel
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.usecase.GetUserLimitsUseCase
import org.koin.core.module.dsl.factoryOf
import org.koin.core.module.dsl.singleOf
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.core.module.dsl.bind
import org.koin.dsl.module

val createFeatureModule = module {
    // Repository
    // One instance behind both interfaces: the desk reads the same cached catalog (FEATURE_SPEC §9.1).
    singleOf(::TemplatesRepositoryImpl) {
        bind<TemplatesRepository>()
        bind<StarterTemplateCatalog>()
    }

    // Use cases
    factoryOf(::CreateWeeklyChecklistUseCase)
    // Gallery deep-link create-as-is. Resolves FirestoreSyncDataSource (single, platformModule),
    // ChecklistRepository (checklistFeatureModule) and AppLogger (commonCoreModule) automatically.
    factoryOf(::CreateChecklistFromGalleryTemplateUseCase)
    // The gallery's "Use", also the Home desk's Example materialisation (FEATURE_SPEC §9.1).
    factory<StarterChecklistCreator> {
        CreateChecklistFromTemplateUseCase(
            templatesRepository = get(),
            checklistRepository = get(),
            analyticsTracker = get(),
            activationCoordinator = get(),
        )
    }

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
            createWeeklyChecklistUseCase = get()
        )
    }
    viewModelOf(::TemplatesViewModel)
    viewModelOf(::TemplatePreviewViewModel)
}

