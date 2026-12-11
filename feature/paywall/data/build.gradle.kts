@file:Suppress("DEPRECATION", "OPT_IN_USAGE")

// :feature:paywall:data — paywall domain (limits, subscription status, use cases), the RevenueCat
// repository and billing pre-check, and their Koin wiring, with NO Compose. :feature:paywall
// re-exports it with `api`; the app's data Koin graph in :shared aggregates it
// (ADR docs/decisions/2026-11-18-web-react-shared-kotlin-js-library.md, phase 3 step 3.1b).
//
// No `js` target yet: feature:user and core:datastore:api declare platform functions that have no
// `js` actual until step 3.3, so this module cannot compile for `js` before then.

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidLibrary)
    alias(libs.plugins.jetbrains.kotlin.serialization)
}

kotlin {
    android {
        namespace = "com.antonchuraev.homesearchchecklist.feature.paywall.data"
        compileSdk { version = release(libs.versions.android.compileSdk.get().toInt()) { minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt() } }
        minSdk = libs.versions.android.minSdk.get().toInt()
        withHostTest {}
    }

    listOf(iosArm64(), iosSimulatorArm64()).forEach {
        it.binaries.framework {
            baseName = "FeaturePaywallData"
            isStatic = true
        }
    }

    @OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)
    wasmJs {
        browser()
    }

    sourceSets {
        commonMain.dependencies {
            implementation(projects.core.common.api)
            implementation(projects.core.remoteconfig.api)
            implementation(projects.feature.user)
            implementation(projects.feature.checklist.data)

            // koin-core only (no Compose).
            implementation(libs.bundles.koin.library)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }

        // mobileMain: shared by Android + iOS — where RevenueCat lives
        val mobileMain by creating {
            dependsOn(commonMain.get())
            dependencies {
                implementation(libs.revenuecat.purchases.core)
                implementation(libs.revenuecat.purchases.result)
            }
        }
        androidMain {
            dependsOn(mobileMain)
            dependencies {
                // BillingClient for AndroidBillingPlatformPreCheck pre-flight check.
                // Version and the RevenueCat-sync rule: `billing` in gradle/libs.versions.toml.
                implementation(libs.billing)
            }
        }
        val iosMain by creating {
            dependsOn(mobileMain)
        }
        iosArm64Main {
            dependsOn(iosMain)
        }
        iosSimulatorArm64Main {
            dependsOn(iosMain)
        }
        // wasmJs: no RevenueCat — stub PaywallRepository provided
    }
}
