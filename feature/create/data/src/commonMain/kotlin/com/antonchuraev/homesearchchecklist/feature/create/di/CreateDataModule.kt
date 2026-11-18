package com.antonchuraev.homesearchchecklist.feature.create.di

import com.antonchuraev.homesearchchecklist.feature.create.data.repository.TemplatesRepositoryImpl
import com.antonchuraev.homesearchchecklist.feature.create.domain.repository.TemplatesRepository
import com.antonchuraev.homesearchchecklist.feature.create.domain.usecase.CreateChecklistFromGalleryTemplateUseCase
import com.antonchuraev.homesearchchecklist.feature.create.domain.usecase.CreateWeeklyChecklistUseCase
import org.koin.core.module.dsl.factoryOf
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.bind
import org.koin.dsl.module

/**
 * Data bindings of the create feature (no ViewModels — those live in `createFeatureModule` of the
 * Compose module). [TemplatesRepositoryImpl] needs a
 * [com.antonchuraev.homesearchchecklist.feature.create.data.repository.TemplatesJsonSource], which
 * the Compose module binds (the catalog is a Compose Resource).
 */
val createDataModule = module {
    // Repository
    singleOf(::TemplatesRepositoryImpl) bind TemplatesRepository::class

    // Use cases
    factoryOf(::CreateWeeklyChecklistUseCase)
    // Gallery deep-link create-as-is. Resolves FirestoreSyncDataSource (single, platformModule),
    // ChecklistRepository (checklistFeatureModule) and AppLogger (commonCoreModule) automatically.
    factoryOf(::CreateChecklistFromGalleryTemplateUseCase)
}
