package com.antonchuraev.homesearchchecklist.feature.user.di

import com.antonchuraev.homesearchchecklist.core.common.api.NavExperimentResolver
import com.antonchuraev.homesearchchecklist.core.datastore.api.UserAppDatastoreProvider
import com.antonchuraev.homesearchchecklist.feature.user.data.remote.DeskWidgetTransport
import com.antonchuraev.homesearchchecklist.feature.user.data.remote.DeskWidgetTransportImpl
import com.antonchuraev.homesearchchecklist.feature.user.data.remote.UserApiService
import com.antonchuraev.homesearchchecklist.feature.user.data.remote.UserApiServiceImpl
import com.antonchuraev.homesearchchecklist.feature.user.data.repository.CreditsConfigProviderImpl
import com.antonchuraev.homesearchchecklist.feature.user.data.repository.UserDataRepositoryImpl
import com.antonchuraev.homesearchchecklist.feature.user.domain.repository.CreditsConfigProvider
import com.antonchuraev.homesearchchecklist.feature.user.domain.experiment.NavExperimentResolverImpl
import com.antonchuraev.homesearchchecklist.feature.user.domain.repository.UserDataRepository
import com.antonchuraev.homesearchchecklist.feature.user.domain.usecase.CompleteOnboardingUseCase
import com.antonchuraev.homesearchchecklist.feature.user.domain.usecase.GetFirstChecklistVariantUseCase
import com.antonchuraev.homesearchchecklist.feature.user.domain.usecase.GetOnboardingVariantUseCase
import org.koin.dsl.bind
import org.koin.dsl.module

val userFeatureModule = module {
    // User API Service for registration
    single<UserApiService> { UserApiServiceImpl(logger = get()) }

    // The desk_widget function (AI widget); feature/home reads its answers.
    single<DeskWidgetTransport> { DeskWidgetTransportImpl(logger = get()) }

    // Repository with DeviceIdProvider (from platform module) and UserApiService
    single {
        UserDataRepositoryImpl(
            appScope = get(),
            deviceIdProvider = get(),
            userApiService = get(),
            logger = get(),
            appDatastore = UserAppDatastoreProvider.instance,
            analyticsTracker = get()
        )
    } bind UserDataRepository::class

    // Server credit economics (get_credits_info): one cache for Analyze and AI Chat.
    single<CreditsConfigProvider> {
        CreditsConfigProviderImpl(userApiService = get(), userDataRepository = get(), logger = get())
    }

    factory { CompleteOnboardingUseCase(get()) }
    factory { GetOnboardingVariantUseCase(remoteConfigProvider = get(), logger = get()) }
    factory { GetFirstChecklistVariantUseCase(remoteConfigProvider = get(), logger = get()) }

    // `single`, not `factory`: the resolver's stickiness lives in per-process @Volatile fields
    // (cached variant + "user property already mirrored" guard). A factory would hand out a fresh,
    // amnesiac instance to every caller and re-read DataStore on each navigation change — and, worse,
    // a variant changed in Settings would not reach the instance the shell is reading.
    single<NavExperimentResolver> {
        NavExperimentResolverImpl(
            prefs = get(),
            analytics = get(),
            logger = get(),
        )
    }
}
