package com.antonchuraev.homesearchchecklist.di

import com.antonchuraev.homesearchchecklist.core.auth.impl.googleAuthModule
import com.antonchuraev.homesearchchecklist.core.remoteconfig.impl.di.remoteConfigModule
import org.koin.dsl.module

/**
 * THE data Koin graph of the Compose apps (Android, iOS, the wasm web app): [sharedCommonDataModule]
 * plus the platform SDK providers of Remote Config and Google auth, which the React web app's `js`
 * graph implements on TypeScript ports instead (`sharedJsDataModule`).
 *
 * composeApp's `appModule` includes this module FIRST and `platformModule()` LAST, so the platform
 * AppLogger still overrides `commonCoreModule`'s, exactly as before the split.
 */
val sharedDataModule = module {
    includes(
        sharedCommonDataModule,
        remoteConfigModule,
        googleAuthModule,
    )
}
