@file:Suppress("DEPRECATION", "OPT_IN_USAGE")


plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidLibrary)
    alias(libs.plugins.jetbrains.kotlin.serialization)
}

kotlin {
    android {
        namespace = "com.antonchuraev.homesearchchecklist.core.common.api"
        compileSdk { version = release(libs.versions.android.compileSdk.get().toInt()) { minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt() } }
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

            // Two androidx.core uses, both of which used to arrive transitively through the
            // lifecycle-compose artifacts that moved to :core:common:mvi:
            //  - `String.toUri()` (AttachmentStorage.android.kt) — an inline core-ktx extension,
            //    compiled into the caller, so no core-ktx class is touched at runtime;
            //  - `androidx.core.content.FileProvider` (AttachmentOpener.android.kt) — a regular class
            //    of androidx.core:core, on the compile classpath through core-ktx's transitive dep.
            // At runtime both rely on the androidx.core the app already ships (resolved by the app's
            // own graph). compileOnly on purpose: the catalog's core-ktx is newer than the
            // androidx.core the app resolves today, and an `implementation` here would silently bump
            // it for the whole app.
            compileOnly(libs.androidx.core.ktx)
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
