@file:Suppress("DEPRECATION", "OPT_IN_USAGE")

// :feature:checklist:data — the checklist data + domain layer (Room DB, repositories, sync, use
// cases, parser) and its Koin wiring, with NO Compose. It is the single home of this code for every
// platform: the Compose UI in :feature:checklist re-exports it, and the React web app's Kotlin/JS
// library :shared consumes it through the `js` target
// (ADR docs/decisions/2026-11-18-web-react-shared-kotlin-js-library.md, phase 3 step 3.1a).

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidLibrary)
    alias(libs.plugins.jetbrains.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room3)
}

kotlin {
    android {
        namespace = "com.antonchuraev.homesearchchecklist.feature.checklist.data"
        compileSdk { version = release(libs.versions.android.compileSdk.get().toInt()) { minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt() } }
        minSdk = libs.versions.android.minSdk.get().toInt()
        withHostTest {}
    }

    listOf(iosArm64(), iosSimulatorArm64()).forEach {
        it.binaries.framework {
            baseName = "FeatureChecklistData"
            isStatic = true
        }
    }

    // Kotlin/JS (IR) — consumed only by :shared, the React web app's data library.
    js {
        browser()
    }

    sourceSets {
        commonMain.dependencies {
            implementation(projects.core.common.api)
            implementation(projects.core.auth.api)
            // koin-core only (no Compose): the bundle is the Compose-free Koin artifact set.
            implementation(libs.bundles.koin.library)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.kotlinx.datetime)

            // Room 3.0 runtime — supports all KMP targets (Android, iOS, js)
            implementation(libs.room3.runtime)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
        getByName("androidHostTest").dependencies {
            // Desktop-JVM SQLite natives so BundledSQLiteDriver loads in host tests.
            // The android sqlite-bundled artifact ships only Android-ELF .so (UnsatisfiedLinkError
            // on a desktop JVM). The -jvm variant carries Windows/Linux/macOS natives.
            implementation("androidx.sqlite:sqlite-bundled-jvm:${libs.versions.sqlite3.get()}")
        }

        androidMain.dependencies {
            implementation(libs.sqlite3.bundled)
        }
        val iosMain by creating {
            dependsOn(commonMain.get())
            dependencies {
                implementation(libs.sqlite3.bundled)
            }
        }
        iosArm64Main {
            dependsOn(iosMain)
        }
        iosSimulatorArm64Main {
            dependsOn(iosMain)
        }
    }
}

dependencies {
    // KSP for Room 3.0 — every target, including js
    add("kspAndroid", libs.room3.compiler)
    add("kspIosArm64", libs.room3.compiler)
    add("kspIosSimulatorArm64", libs.room3.compiler)
    add("kspJs", libs.room3.compiler)
}

room3 {
    schemaDirectory(layout.projectDirectory.dir("schemas"))
}
