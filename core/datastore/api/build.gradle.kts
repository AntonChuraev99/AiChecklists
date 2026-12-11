@file:Suppress("DEPRECATION", "OPT_IN_USAGE")


plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidLibrary)
}

kotlin {
    android {
        namespace = "com.antonchuraev.homesearchchecklist.core.datastore.api"
        compileSdk { version = release(libs.versions.android.compileSdk.get().toInt()) { minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt() } }
        minSdk = libs.versions.android.minSdk.get().toInt()
}

    listOf(iosArm64(), iosSimulatorArm64()).forEach {
        it.binaries.framework {
            baseName = "DatastoreApi"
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

            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.datastore.preferences.core)
        }
        wasmJsMain.dependencies {
            // Custom DataStore<Preferences> impl backed by browser localStorage —
            // see AppDatastore.wasmJs.kt. Uses kotlinx-serialization JSON for the
            // small persisted blob format ({"key":{"t":"B|S|I|L|F|D","v":<val>}}).
            implementation(libs.kotlinx.serialization.json)
        }
        jsMain.dependencies {
            // The same localStorage-backed store as wasmJs (AppDatastore.js.kt): same keys and blob
            // format, so the React app reads the wasm app's preferences on the same origin.
            implementation(libs.kotlinx.serialization.json)
        }
    }
}
