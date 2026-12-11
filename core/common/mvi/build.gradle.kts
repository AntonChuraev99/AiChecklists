@file:Suppress("DEPRECATION", "OPT_IN_USAGE")

// :core:common:mvi — AppViewModel and the State / Intent / SideEffect markers of the MVI screens.
// Split out of :core:common:api so that module carries no lifecycle / Compose dependency and stays
// consumable by the Kotlin/JS library :shared. The package is still `core.common.api` on purpose:
// moving the file must not touch any of its importers.

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidLibrary)
}

kotlin {
    android {
        namespace = "com.antonchuraev.homesearchchecklist.core.common.mvi"
        compileSdk { version = release(libs.versions.android.compileSdk.get().toInt()) { minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt() } }
        minSdk = libs.versions.android.minSdk.get().toInt()
    }

    listOf(iosArm64(), iosSimulatorArm64()).forEach {
        it.binaries.framework {
            baseName = "CommonMvi"
            isStatic = true
        }
    }

    @OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)
    wasmJs {
        browser()
    }

    sourceSets {
        commonMain.dependencies {
            // `api`: androidx.lifecycle.ViewModel is the public supertype of AppViewModel.
            api(libs.androidx.lifecycle.viewmodel)
            implementation(libs.kotlinx.coroutines.core)
        }
    }
}
