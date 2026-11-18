@file:Suppress("DEPRECATION", "OPT_IN_USAGE")

// :shared — the Kotlin/JS (`js` IR) data library the React web app imports as ONE ESM package
// (ADR docs/decisions/2026-11-18-web-react-shared-kotlin-js-library.md, phase 3 step 3.0 spike).
// `js` target only for now; Android/iOS targets arrive with the module split in step 3.1.

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.jetbrains.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room3)
}

// Spike: the checklist data + domain code is compiled straight from feature:checklist (no copy),
// so feature:checklist itself — and its Compose UI — gets no `js` target. Only these two package
// trees are taken; ui/ and di/ (Compose, designsystem, Koin) are excluded. Step 3.1 moves the
// code to its single home and drops this cross-module source reference.
val checklistSources = rootProject.layout.projectDirectory.dir("feature/checklist/src/commonMain/kotlin")
val checklistPackage = "com/antonchuraev/homesearchchecklist/feature/checklist"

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
        commonMain {
            kotlin.srcDir(checklistSources)
            kotlin.include("$checklistPackage/data/**", "$checklistPackage/domain/**")
            dependencies {
                implementation(projects.core.common.api)
                implementation(projects.core.auth.api)
                implementation(libs.kotlinx.coroutines.core)
                implementation(libs.kotlinx.serialization.json)
                implementation(libs.kotlinx.datetime)
                implementation(libs.room3.runtime)
            }
        }
        jsMain.dependencies {
            // WebWorkerSQLiteDriver — the TS side creates the sqlite-wasm Worker and passes it in.
            implementation(libs.sqlite3.web)
            // ADR pass criterion 5: DataStore preferences-core must resolve and compile for js.
            implementation(libs.datastore.preferences.core)
        }
    }
}

dependencies {
    add("kspJs", libs.room3.compiler)
}

room3 {
    // Same @Database as feature:checklist (version 19, manual migrations only — no autoMigrations
    // read this directory). Exported into build/ so the spike does not commit a duplicate schema set.
    schemaDirectory(layout.buildDirectory.dir("room-schemas"))
}
