@file:Suppress("DEPRECATION", "OPT_IN_USAGE")

// :shared — the app's data layer as ONE module (ADR docs/decisions/2026-11-18-web-react-shared-kotlin-js-library.md,
// phase 3 step 3.1b): the single data Koin graph (`sharedDataModule`) and the Compose-free code that
// used to live in composeApp (sync, activation applier, CSAT manager, gallery deep-link handling, the
// AI chat tool dispatcher). composeApp depends on it; the React web app imports its `js` build as one
// ESM package (`gisti-shared`).
//
// Source sets:
// - commonMain — what every target, `js` included, compiles: the data graph
//                (`sharedCommonDataModule`) and the moved composeApp code (step 3.3a).
// - appMain    — android + iOS + wasmJs (the Compose apps): `sharedDataModule` = the common graph
//                plus the Remote Config and Google auth SDK providers (core:*:impl).
// - jsMain     — the React web app: TypeScript ports (`ports/`), the port-backed Remote Config,
//                auth, Firestore and analytics implementations, and `sharedJsDataModule`.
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
        compilerOptions {
            // The browser services are TypeScript classes implementing the `@JsExport` port
            // interfaces of jsMain `ports/` (ADR §4). Kotlin 2.3.20+ allows that only with this
            // flag; the generated `.d.mts` then types each port, and TypeScript marks an
            // implementation with `readonly [Port.Symbol] = true`.
            freeCompilerArgs.add("-Xenable-implementing-interfaces-from-typescript")
        }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(projects.feature.checklist.data)
            implementation(projects.core.common.api)
            implementation(projects.core.common.impl)
            implementation(projects.core.auth.api)
            implementation(projects.core.datastore.api)
            implementation(projects.core.datastore.impl)
            implementation(projects.core.remoteconfig.api)
            implementation(projects.feature.user)
            implementation(projects.feature.paywall.data)
            implementation(projects.feature.create.data)
            implementation(projects.feature.analyze.data)
            implementation(projects.feature.updatefeed.data)
            implementation(projects.feature.aichat.data)
            implementation(libs.bundles.koin.library)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.kotlinx.datetime)
            implementation(libs.room3.runtime)
            implementation(libs.datastore.preferences.core)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }

        // android + iOS + wasmJs: the SDK-backed Remote Config and Google auth providers.
        val appMain by creating {
            dependsOn(commonMain.get())
            dependencies {
                implementation(projects.core.remoteconfig.impl)
                implementation(projects.core.auth.impl)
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
        }
    }
}
