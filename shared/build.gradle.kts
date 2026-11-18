@file:Suppress("DEPRECATION", "OPT_IN_USAGE")

// :shared — the Kotlin/JS (`js` IR) data library the React web app imports as ONE ESM package
// (ADR docs/decisions/2026-11-18-web-react-shared-kotlin-js-library.md, phase 3).
// The checklist data + domain layer (and its Room database + KSP-generated constructor) comes from
// :feature:checklist:data through that module's `js` target; this module only adds the JS facade.

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.jetbrains.kotlin.serialization)
}

kotlin {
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
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.kotlinx.datetime)
            implementation(libs.room3.runtime)
        }
        jsMain.dependencies {
            // WebWorkerSQLiteDriver — the TS side creates the sqlite-wasm Worker and passes it in.
            implementation(libs.sqlite3.web)
            // ADR pass criterion 5: DataStore preferences-core must resolve and compile for js.
            implementation(libs.datastore.preferences.core)
        }
    }
}
