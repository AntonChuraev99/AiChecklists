package com.antonchuraev.homesearchchecklist.feature.paywall.di

import android.app.Application
import android.content.Context
import com.antonchuraev.homesearchchecklist.feature.paywall.data.billing.AndroidBillingPlatformPreCheck
import com.antonchuraev.homesearchchecklist.feature.paywall.data.billing.BillingPlatformPreCheck
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.AndroidPlayStoreVersionProvider
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.PlayStoreVersionProvider
import org.koin.core.module.Module
import org.koin.dsl.module

internal actual fun paywallPlatformModule(): Module = module {
    single<BillingPlatformPreCheck> { AndroidBillingPlatformPreCheck(context = get<Context>()) }
    // getOrNull: the version is optional analytics context — a missing Application yields null,
    // as the former global lookup did, instead of failing the paywall.
    single<PlayStoreVersionProvider> { AndroidPlayStoreVersionProvider(application = getOrNull<Application>()) }
}
