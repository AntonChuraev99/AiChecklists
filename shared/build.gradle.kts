@file:Suppress("DEPRECATION", "OPT_IN_USAGE")

// :shared — the app's data layer as ONE module (ADR docs/decisions/2026-11-18-web-react-shared-kotlin-js-library.md,
// phase 3 step 3.1b): the single data Koin graph (`sharedDataModule`) and the Compose-free code that
// used to live in composeApp (sync, activation applier, CSAT manager, gallery deep-link handling, the
// AI chat tool dispatcher). composeApp depends on it; the React web app imports its `js` build as one
// ESM package (`gisti-shared`).
//
// Source sets:
// - commonMain — what every target, `js` included, compiles: only `js`-ready dependencies.
// - appMain    — android + iOS + wasmJs (the Compose apps): the data graph and the moved composeApp
//                code. The feature data modules join `js` in step 3.3, together with the `js` actuals
//                of the six wasm-only interop files they still lack.
// - jsMain     — the TypeScript facade and the `js` Koin module with the SQLite Worker port.
// No Compose, Navigation 3, lifecycle-compose or Compose Resources anywhere in this module.

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidLibrary)
    alias(libs.plugins.jetbrains.kotlin.serialization)
}

kotlin {
    android {
        namespace = "com.antonchuraev.homesearchchecklist.shared"
        compileSdk { version = release(libs.versions.android.compileSdk.get().toInt()) { minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt() } }
        minSdk = libs.versions.android.minSdk.get().toInt()
        withHostTest {}
    }

    listOf(iosArm64(), iosSimulatorArm64()).forEach {
        it.binaries.framework {
            baseName = "Shared"
            isStatic = true
        }
    }

    @OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)
    wasmJs {
        browser()
    }

    js {
        // npm package name of the produced library — must be lowercase.
        outputModuleName.set("gisti-shared")
        browser()
        binaries.library()
        useEsModules()
        generateTypeScriptDefinitions()
    }

    sourceSets {
        commonMain.dependencies {
            implementation(projects.feature.checklist.data)
            implementation(projects.core.common.api)
            implementation(projects.core.auth.api)
            implementation(libs.bundles.koin.library)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.kotlinx.datetime)
            implementation(libs.room3.runtime)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }

        // android + iOS + wasmJs: the data Koin graph and the code moved out of composeApp.
        val appMain by creating {
            dependsOn(commonMain.get())
            dependencies {
                implementation(projects.core.common.impl)
                implementation(projects.core.datastore.api)
                implementation(projects.core.datastore.impl)
                implementation(projects.core.remoteconfig.api)
                implementation(projects.core.remoteconfig.impl)
                implementation(projects.core.auth.impl)
                implementation(projects.feature.user)
                implementation(projects.feature.paywall.data)
                implementation(projects.feature.create.data)
                implementation(projects.feature.analyze.data)
                implementation(projects.feature.updatefeed.data)
                implementation(projects.feature.aichat.data)
                implementation(libs.datastore.preferences.core)
            }
        }
        val appTest by creating {
            dependsOn(commonTest.get())
            dependencies {
                // CsatManagerScoredTest drives a real Preferences DataStore.
                implementation(libs.datastore.preferences.core)
            }
        }
        androidMain {
            dependsOn(appMain)
        }
        getByName("androidHostTest") {
            dependsOn(appTest)
        }
        val iosMain by creating {
            dependsOn(appMain)
        }
        val iosTest by creating {
            dependsOn(appTest)
        }
        iosArm64Main {
            dependsOn(iosMain)
        }
        iosSimulatorArm64Main {
            dependsOn(iosMain)
        }
        iosArm64Test {
            dependsOn(iosTest)
        }
        iosSimulatorArm64Test {
            dependsOn(iosTest)
        }
        wasmJsMain {
            dependsOn(appMain)
        }
        wasmJsTest {
            dependsOn(appTest)
        }
        jsMain.dependencies {
            // WebWorkerSQLiteDriver — the TS side creates the sqlite-wasm Worker and passes it in.
            implementation(libs.sqlite3.web)
            // ADR pass criterion 5: DataStore preferences-core must resolve and compile for js.
            implementation(libs.datastore.preferences.core)
        }
    }
}
