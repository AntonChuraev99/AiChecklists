package com.antonchuraev.homesearchchecklist.feature.paywall.di

import com.antonchuraev.homesearchchecklist.feature.paywall.data.billing.BillingPlatformPreCheck
import com.antonchuraev.homesearchchecklist.feature.paywall.data.billing.IosBillingPlatformPreCheck
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.PlayStoreVersionProvider
import org.koin.core.module.Module
import org.koin.dsl.module

internal actual fun paywallPlatformModule(): Module = module {
    single<BillingPlatformPreCheck> { IosBillingPlatformPreCheck() }
    // No Play Store on iOS.
    single<PlayStoreVersionProvider> { PlayStoreVersionProvider { null } }
}
