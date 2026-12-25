@file:Suppress("DEPRECATION", "OPT_IN_USAGE")

// :feature:create:data — templates catalog repository, the create use cases and their Koin wiring,
// with NO Compose. The bundled catalog (`files/templates.json`) stays a Compose Resource of
// :feature:create, which implements the TemplatesJsonSource port. :feature:create re-exports this
// module with `api`; the app's data Koin graph in :shared aggregates it
// (ADR docs/decisions/2026-11-18-web-react-shared-kotlin-js-library.md, phase 3 step 3.1b).

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidLibrary)
    alias(libs.plugins.jetbrains.kotlin.serialization)
}

kotlin {
    android {
        namespace = "com.antonchuraev.homesearchchecklist.feature.create.data"
        compileSdk { version = release(libs.versions.android.compileSdk.get().toInt()) { minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt() } }
        minSdk = libs.versions.android.minSdk.get().toInt()
        withHostTest {}
    }

    listOf(iosArm64(), iosSimulatorArm64()).forEach {
        it.binaries.framework {
            baseName = "FeatureCreateData"
            isStatic = true
        }
    }

    @OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)
    wasmJs {
        browser()
    }

    // Kotlin/JS (IR) — consumed by :shared, the React web app's data library (ADR 2026-11-18, step 3.3a).
    js {
        browser()
    }

    sourceSets {
        commonMain.dependencies {
            implementation(projects.core.common.api)
            implementation(projects.feature.checklist.data)
            implementation(projects.feature.paywall.data)

            // koin-core only (no Compose).
            implementation(libs.bundles.koin.library)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
            implementation(projects.core.remoteconfig.api)
            implementation(projects.feature.user)
        }
    }
}
