@file:Suppress("DEPRECATION", "OPT_IN_USAGE")


plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidLibrary)
    alias(libs.plugins.jetbrains.kotlin.serialization)
}

kotlin {
    android {
        namespace = "com.antonchuraev.homesearchchecklist.core.common.api"
        compileSdk = libs.versions.android.compileSdk.get().toInt()
        minSdk = libs.versions.android.minSdk.get().toInt()
        withHostTest {}
}

    listOf(iosArm64(), iosSimulatorArm64()).forEach {
        it.binaries.framework {
            baseName = "CommonApi"
            isStatic = true
        }
    }

    @OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)
    wasmJs {
        browser()
    }

    // Kotlin/JS (IR) — consumed only by :shared, the React web app's data library (ADR 2026-11-18).
    js {
        browser()
    }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)

            implementation(libs.androidx.lifecycle.runtimeCompose)
            implementation(libs.androidx.lifecycle.viewmodelCompose)

            // Room 3.0 runtime — supports all KMP targets (Android, iOS, wasmJs)
            implementation(libs.room3.runtime)
        }

        androidMain.dependencies {
            // BundledSQLiteDriver for Android (non-framework SQLite, matches sqlite-bundled KMP)
            implementation(libs.sqlite3.bundled)
            // AndroidSQLiteDriver (OS SQLite) — SqliteDriverSelector falls back to it when the
            // bundled driver's libsqliteJni.so cannot be loaded on the device.
            implementation(libs.sqlite3.framework)

            // Firebase Storage SDK for AttachmentCloudStorage.android.kt (cross-device attachment sync).
            // firebase-storage-ktx is gone in BOM 34+ — the base artifact ships the Kotlin APIs.
            // Version pinned by the Firebase BOM added via dependencies{} below.
            implementation(libs.firebase.storage)

            // .await() on Play Services Task<T> for Storage put/get/delete (import kotlinx.coroutines.tasks.await).
            implementation(libs.kotlinx.coroutines.play.services)
        }

        val iosMain by creating {
            dependsOn(commonMain.get())
            dependencies {
                // BundledSQLiteDriver for iOS
                implementation(libs.sqlite3.bundled)
            }
        }
        iosArm64Main {
            dependsOn(iosMain)
        }
        iosSimulatorArm64Main {
            dependsOn(iosMain)
        }

        wasmJsMain.dependencies {
            // WebWorkerSQLiteDriver for web — OPFS persistence via sqlite-wasm worker
            implementation(libs.sqlite3.web)
            // org.w3c.dom.Worker (WebWorkerSQLiteDriver's ctor param). sqlite-web 2.7.1 moved the
            // browser declarations to kotlinx-browser and exposes it only on its RUNTIME variant,
            // so the compile classpath needs it declared explicitly.
            implementation(libs.kotlinx.browser)
        }

        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
    }
}

dependencies {
    // Firebase BOM — pins the firebase-storage version in androidMain.
    // platform() is deprecated in KMP source-set blocks (KT-58759), so we pin via dependencies{}.
    add("androidMainImplementation", platform(libs.firebase.bom))
}
