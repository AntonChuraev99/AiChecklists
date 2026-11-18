package com.antonchuraev.homesearchchecklist.feature.updatefeed.di

import com.antonchuraev.homesearchchecklist.feature.updatefeed.data.repository.UpdateFeedRepositoryImpl
import com.antonchuraev.homesearchchecklist.feature.updatefeed.domain.repository.UpdateFeedRepository
import org.koin.dsl.module

/**
 * Data bindings of the Updates feed (no ViewModels and no deep-link handler — those navigate and
 * live in `updateFeedFeatureModule` of the Compose module). Aggregated by `:shared`.
 */
val updateFeedDataModule = module {
    single<UpdateFeedRepository> { UpdateFeedRepositoryImpl(get()) }
}
