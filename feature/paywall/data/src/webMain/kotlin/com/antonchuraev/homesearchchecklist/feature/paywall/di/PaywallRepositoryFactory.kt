package com.antonchuraev.homesearchchecklist.feature.paywall.di

import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.feature.paywall.data.billing.BillingPlatformPreCheck
import com.antonchuraev.homesearchchecklist.feature.paywall.data.billing.WebBillingPlatformPreCheck
import com.antonchuraev.homesearchchecklist.feature.paywall.data.repository.WebPaywallRepositoryStub
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.PlayStoreVersionProvider
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.repository.PaywallRepository
import org.koin.core.module.Module
import org.koin.dsl.module

@Suppress("UNUSED_PARAMETER")
internal actual fun createPaywallRepository(
    logger: AppLogger?,
    preCheck: BillingPlatformPreCheck,
): PaywallRepository = WebPaywallRepositoryStub()

internal actual fun paywallPlatformModule(): Module = module {
    single<BillingPlatformPreCheck> { WebBillingPlatformPreCheck() }
    // No Play Store on the web.
    single<PlayStoreVersionProvider> { PlayStoreVersionProvider { null } }
}
