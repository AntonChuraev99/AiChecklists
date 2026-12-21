@file:Suppress("DEPRECATION", "OPT_IN_USAGE")


plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.jetbrains.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room3)
}

kotlin {
    android {
        namespace = "com.antonchuraev.homesearchchecklist.feature.checklist"
        compileSdk { version = release(libs.versions.android.compileSdk.get().toInt()) { minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt() } }
        minSdk = libs.versions.android.minSdk.get().toInt()
        withHostTest {}
}

    listOf(iosArm64(), iosSimulatorArm64()).forEach {
        it.binaries.framework {
            baseName = "FeatureChecklist"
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
            implementation(projects.core.auth.api)
            implementation(projects.core.designsystem)
            // Interfaces only (no DataStore runtime pulled into this module's public surface).
            implementation(libs.bundles.koin.library)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.kotlinx.datetime)

            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.materialIconsExtended)
            implementation(compose.ui)
            implementation(compose.components.resources)

            // Room 3.0 runtime — supports all KMP targets (Android, iOS, wasmJs)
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
        wasmJsMain.dependencies {
            // WebWorkerSQLiteDriver for OPFS persistence on web
            implementation(libs.sqlite3.web)
            implementation(npm("sqlite-wasm-worker", rootProject.layout.projectDirectory.dir("sqlite-wasm-worker").asFile))
        }
    }
}

dependencies {
    // KSP for Room 3.0 — all targets including wasmJs
    add("kspAndroid", libs.room3.compiler)
    add("kspIosArm64", libs.room3.compiler)
    add("kspIosSimulatorArm64", libs.room3.compiler)
    add("kspWasmJs", libs.room3.compiler)
}

// Sync sqlite-wasm-worker sources into webpack node_modules.
// npm() copies on initial install but never re-syncs — edits to worker.js
// are silently ignored without this task.
val syncSqliteWasmWorker = tasks.register<Copy>("syncSqliteWasmWorker") {
    group = "build"
    from(rootProject.layout.projectDirectory.dir("sqlite-wasm-worker")) {
        include("worker.js", "package.json")
    }
    into(rootProject.layout.buildDirectory.dir("wasm/node_modules/sqlite-wasm-worker"))
}

rootProject.allprojects.forEach { project ->
    project.tasks.matching { task ->
        task.name.startsWith("wasmJsBrowser") || task.name == "wasmJsBrowserDevelopmentRun"
    }.configureEach {
        dependsOn(syncSqliteWasmWorker)
    }
}
syncSqliteWasmWorker.configure {
    mustRunAfter(rootProject.tasks.matching { it.name == "kotlinNpmInstall" })
}

room3 {
    schemaDirectory(layout.projectDirectory.dir("schemas"))
}
