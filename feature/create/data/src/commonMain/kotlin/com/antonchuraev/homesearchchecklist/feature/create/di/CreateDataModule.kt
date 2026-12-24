package com.antonchuraev.homesearchchecklist.feature.create.di

import com.antonchuraev.homesearchchecklist.feature.checklist.domain.desk.StarterChecklistCreator
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.desk.StarterTemplateCatalog
import com.antonchuraev.homesearchchecklist.feature.create.data.repository.TemplatesRepositoryImpl
import com.antonchuraev.homesearchchecklist.feature.create.domain.repository.TemplatesRepository
import com.antonchuraev.homesearchchecklist.feature.create.domain.usecase.CreateChecklistFromGalleryTemplateUseCase
import com.antonchuraev.homesearchchecklist.feature.create.domain.usecase.CreateChecklistFromTemplateUseCase
import com.antonchuraev.homesearchchecklist.feature.create.domain.usecase.CreateWeeklyChecklistUseCase
import org.koin.core.module.dsl.bind
import org.koin.core.module.dsl.factoryOf
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.module

/**
 * Data bindings of the create feature (no ViewModels — those live in `createFeatureModule` of the
 * Compose module). [TemplatesRepositoryImpl] needs a
 * [com.antonchuraev.homesearchchecklist.feature.create.data.repository.TemplatesJsonSource], which
 * the Compose module binds (the catalog is a Compose Resource).
 */
val createDataModule = module {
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
}
