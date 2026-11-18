package com.antonchuraev.homesearchchecklist.feature.paywall.di

import com.antonchuraev.homesearchchecklist.feature.paywall.domain.premium.PremiumEntryPoint
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.premium.PremiumEntryPointImpl
import com.antonchuraev.homesearchchecklist.feature.paywall.presentation.CancelReasonSessionGate
import com.antonchuraev.homesearchchecklist.feature.paywall.presentation.PaywallViewModel
import com.antonchuraev.homesearchchecklist.feature.paywall.presentation.SubscriptionStatusViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/**
 * UI bindings of the paywall feature. The data bindings live in [paywallDataModule]
 * (`:feature:paywall:data`); it is included here so this module stays self-contained, and Koin
 * loads a module included from several places once.
 */
val paywallFeatureModule = module {
    includes(paywallDataModule)

    // Once-per-app-session cap for the post-cancel reason picker. `single` so the flag is shared
    // across every PaywallViewModel instance (the paywall reopens from many sources) yet resets on
    // cold start.
    single { CancelReasonSessionGate() }

    // Premium write half of the credits affordance: opens the paywall or the subscription screen.
    // Stays in the UI module because it navigates (core:navigation:api).
    factory<PremiumEntryPoint> { PremiumEntryPointImpl(get()) }

    // ViewModels
    viewModel { params ->
        PaywallViewModel(
            savedStateHandle = get(),
            navigator = get(),
            getOfferingsUseCase = get(),
            getPaywallConfigUseCase = get(),
            purchaseProductUseCase = get(),
            restorePurchasesUseCase = get(),
            analyticsTracker = get(),
            remoteConfigProvider = get(),
            logger = getOrNull(),
            // Positional access: params[0]=source, params[1]=forceVariant. Both forwarded
            // explicitly from PaywallRoute (Nav3 savedStateHandle is unreliable).
            sourceOverride = params.values.getOrNull(0) as? String,
            forceVariantOverride = params.values.getOrNull(1) as? String,
            aiModelExperimentTracker = getOrNull(),
            cancelReasonGate = get(),
            getSubscriptionStatusUseCase = get(),
            playStoreVersionProvider = get(),
        )
    }
    viewModelOf(::SubscriptionStatusViewModel)
}
