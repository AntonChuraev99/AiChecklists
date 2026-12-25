package com.antonchuraev.homesearchchecklist.feature.updatefeed.di

import com.antonchuraev.homesearchchecklist.feature.updatefeed.domain.deeplink.UpdateFeedDeepLinkHandler
import com.antonchuraev.homesearchchecklist.feature.updatefeed.presentation.UpdateFeedViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/**
 * UI bindings of the Updates feed. The data bindings live in [updateFeedDataModule]
 * (`:feature:updatefeed:data`); it is included here so this module stays self-contained, and Koin
 * loads a module included from several places once.
 */
val updateFeedFeatureModule = module {
    includes(updateFeedDataModule)
    single { UpdateFeedDeepLinkHandler(get()) }
    // get() order: repository, navigator, deepLinkHandler, getSubscriptionStatusUseCase,
    //              getUserLimitsUseCase, analyticsTracker, logger
    viewModel { UpdateFeedViewModel(get(), get(), get(), get(), get(), get(), get()) }
}
