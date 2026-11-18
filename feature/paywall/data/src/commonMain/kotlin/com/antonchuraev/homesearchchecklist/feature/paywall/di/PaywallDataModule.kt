package com.antonchuraev.homesearchchecklist.feature.paywall.di

import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.feature.paywall.data.billing.BillingPlatformPreCheck
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.premium.CreditsBadgeProvider
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.premium.CreditsBadgeProviderImpl
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.repository.PaywallRepository
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.usecase.GetOfferingsUseCase
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.usecase.GetPaywallConfigUseCase
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.usecase.GetSubscriptionStatusUseCase
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.usecase.GetUserLimitsUseCase
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.usecase.PurchaseProductUseCase
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.usecase.RestorePurchasesUseCase
import org.koin.core.module.Module
import org.koin.dsl.module

/**
 * Platform [PaywallRepository]: RevenueCat on Android and iOS, a stub on the web.
 * Its dependencies come from the Koin definition below, never from the global Koin context.
 */
internal expect fun createPaywallRepository(
    logger: AppLogger?,
    preCheck: BillingPlatformPreCheck,
): PaywallRepository

/**
 * Platform bindings of the paywall data layer: [BillingPlatformPreCheck] and
 * [com.antonchuraev.homesearchchecklist.feature.paywall.domain.PlayStoreVersionProvider].
 */
internal expect fun paywallPlatformModule(): Module

/**
 * Data bindings of the paywall feature (no ViewModels — those live in `paywallFeatureModule` of the
 * Compose module). Aggregated into the app's data graph by `:shared`.
 */
val paywallDataModule = module {
    includes(paywallPlatformModule())
    single<PaywallRepository> { createPaywallRepository(logger = getOrNull(), preCheck = get()) }

    // Premium read projection shared by every credits affordance (v2 toolbars today).
    // `factory`, not `single`: stateless over repositories that are already singletons, so there is
    // nothing to share and nothing to leak into a dead composition.
    factory<CreditsBadgeProvider> { CreditsBadgeProviderImpl(get(), get(), getOrNull()) }

    // Use cases
    factory { GetSubscriptionStatusUseCase(get()) }
    factory { GetPaywallConfigUseCase(get(), getOrNull()) }
    factory { GetOfferingsUseCase(get(), get()) }
    factory { PurchaseProductUseCase(get(), get()) }
    factory { RestorePurchasesUseCase(get(), get()) }
    factory { GetUserLimitsUseCase(get(), get(), get(), get()) }
}
