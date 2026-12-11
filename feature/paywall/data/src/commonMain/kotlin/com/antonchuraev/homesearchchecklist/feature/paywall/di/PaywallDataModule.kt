package com.antonchuraev.homesearchchecklist.feature.paywall.di

import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.feature.paywall.data.billing.BillingPlatformPreCheck
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.gate.AttachmentLimitGate
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.gate.ChecklistLimitGate
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.gate.FillLimitGate
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.gate.OneShotReminderLimitGate
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.gate.RecurringReminderLimitGate
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.premium.CreditsBadgeProvider
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.premium.CreditsBadgeProviderImpl
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.repository.PaywallRepository
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.session.BootUseCase
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.usecase.GetOfferingsUseCase
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.usecase.GetPaywallConfigUseCase
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.usecase.GetSubscriptionStatusUseCase
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.usecase.GetUserLimitsUseCase
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.usecase.PurchaseProductUseCase
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.usecase.RestorePurchasesUseCase
import com.antonchuraev.homesearchchecklist.feature.user.domain.repository.StoreEntitlementSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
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

    // Store half of `premium = revenueCat || firestore`, exposed through feature/user so the AI
    // chat can read it without depending on feature/paywall.
    factory<StoreEntitlementSource> {
        val repository = get<PaywallRepository>()
        object : StoreEntitlementSource {
            override val isEntitled: Flow<Boolean> = repository.subscriptionStatus.map { it.isActive }
        }
    }

    // Use cases
    factory { GetSubscriptionStatusUseCase(get()) }
    factory { GetPaywallConfigUseCase(get(), getOrNull()) }
    factory { GetOfferingsUseCase(get(), get()) }
    factory { PurchaseProductUseCase(get(), get()) }
    factory { RestorePurchasesUseCase(get(), get()) }
    factory { GetUserLimitsUseCase(get(), get(), get(), get()) }

    // App boot (registration, background refresh, onboarding RC fetch). The coordinator of the rest
    // of the session is a `single` in `:shared`'s sharedDataModule.
    factory {
        BootUseCase(
            userDataRepository = get(),
            paywallRepository = get(),
            restorePurchasesUseCase = get(),
            remoteConfigProvider = get(),
            analyticsTracker = get(),
            appScope = get(),
            logger = get(),
        )
    }

    // One-shot free-tier gates (stateless; the premium flag is a call parameter).
    factory { ChecklistLimitGate(get(), get()) }
    factory { AttachmentLimitGate(get()) }
    factory { OneShotReminderLimitGate(get()) }
    factory { FillLimitGate(get()) }
    factory { RecurringReminderLimitGate(get()) }
}
