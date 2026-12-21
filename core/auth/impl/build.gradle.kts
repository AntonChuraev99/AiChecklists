@file:Suppress("DEPRECATION", "OPT_IN_USAGE")

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidLibrary)
    alias(libs.plugins.jetbrains.kotlin.serialization)
}

kotlin {
    android {
        namespace = "com.antonchuraev.homesearchchecklist.core.auth.impl"
        compileSdk { version = release(libs.versions.android.compileSdk.get().toInt()) { minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt() } }
        minSdk = libs.versions.android.minSdk.get().toInt()
    }

    listOf(iosArm64(), iosSimulatorArm64()).forEach {
        it.binaries.framework {
            baseName = "AuthImpl"
            isStatic = true
        }
    }

    @OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)
    wasmJs {
        browser()
    }

    sourceSets {
        commonMain.dependencies {
            implementation(projects.core.auth.api)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.bundles.koin.library)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}

dependencies {
    // Firebase BOM + Auth — Android only (KMP platform() workaround)
    add("androidMainImplementation", platform(libs.firebase.bom))
    add("androidMainImplementation", libs.firebase.auth)
    add("androidMainImplementation", libs.credentials)
    add("androidMainImplementation", libs.credentials.play.services)
    add("androidMainImplementation", libs.googleid)
    // AppLogger (Crashlytics-backed) for the Android provider — no cycle: core.common.api has no auth dep
    add("androidMainImplementation", projects.core.common.api)
    // Legacy GoogleSignInClient fallback (Identity Services unavailable) + ActivityResult bridge
    add("androidMainImplementation", libs.play.services.auth)
    add("androidMainImplementation", libs.androidx.activity)
    add("androidMainImplementation", libs.kotlinx.coroutines.play.services)
}
