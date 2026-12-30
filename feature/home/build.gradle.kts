@file:Suppress("DEPRECATION", "OPT_IN_USAGE")


plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.roborazzi)
}

kotlin {
    android {
        namespace = "com.antonchuraev.homesearchchecklist.feature.home"
        compileSdk { version = release(libs.versions.android.compileSdk.get().toInt()) { minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt() } }
        minSdk = libs.versions.android.minSdk.get().toInt()
        // isIncludeAndroidResources lets Robolectric resolve the Compose-Resources strings the
        // folder UI reads from core/designsystem (Res.string.folder_*) during screenshot tests.
        withHostTest {
            isIncludeAndroidResources = true
        }
}

    listOf(iosArm64(), iosSimulatorArm64()).forEach {
        it.binaries.framework {
            baseName = "FeatureHome"
            isStatic = true
        }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(projects.core.common.api)
            implementation(projects.core.common.mvi)
            implementation(projects.core.datastore.api)
            implementation(projects.core.navigation.api)
            implementation(projects.core.designsystem)
            implementation(projects.core.auth.api)
            implementation(projects.core.filepicker.api)

            // The capture dock's draft, chips and dictation; api: the public UI of this module speaks its types.
            api(projects.feature.capture)
            implementation(projects.feature.aichat.api)
            implementation(projects.feature.checklist)
            implementation(projects.feature.paywall)
            implementation(projects.feature.user)

            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.materialIconsExtended)
            implementation(compose.ui)
            implementation(compose.components.resources)
            // @Preview / @PreviewLightDark annotations for MainScreenContentPreviews.kt.
            // CMP-aligned annotation lib (maps to androidx.compose.ui:ui-tooling-preview on Android,
            // which carries @PreviewLightDark). Lightweight, release-safe. Mirrors composeApp.
            implementation(compose.components.uiToolingPreview)

            implementation(libs.androidx.lifecycle.runtimeCompose)
            implementation(libs.androidx.lifecycle.viewmodelCompose)
            implementation(libs.bundles.koin.feature)
            implementation(libs.kotlinx.datetime)
            // The AI widget recipe is read and written as JsonObject by hand: no serialization plugin here.
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.reorderable)
            implementation(libs.coil3.compose)
            // Haze — rememberHazeState + hazeSource for the ChecklistDetail backdrop captured by the chat dock.
            implementation(libs.haze)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.datastore.preferences.core)
            implementation(libs.androidx.navigation.compose)
            implementation(projects.core.remoteconfig.api)
        }
        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
        }

        // androidHostTest source set: JVM/Robolectric screenshot tests (Roborazzi) for the folder UI.
        // Task: ./gradlew :feature:home:recordRoborazziAndroidHostTest  (record golden)
        //       ./gradlew :feature:home:verifyRoborazziAndroidHostTest  (verify)
        getByName("androidHostTest").dependencies {
            implementation(libs.junit)
            implementation(libs.robolectric)
            implementation(libs.roborazzi)
            implementation(libs.roborazzi.compose)
            implementation(libs.roborazzi.junit.rule)
            implementation(libs.androidx.compose.ui.tooling)
            implementation(libs.androidx.compose.ui.test.junit4)
            implementation(libs.androidx.compose.ui.test.manifest)
        }
    }
}

// DeskAiContractTest reads the case file it shares with the server: without this a change in that file alone would
// leave the test up to date and not run.
tasks.withType<Test>().configureEach {
    inputs.file(rootProject.file("firebase-functions/contracts/desk_ai_recipe_v1.cases.json"))
        .withPathSensitivity(PathSensitivity.NONE)
}

roborazzi {
    // Store golden PNGs under src/ so they are versioned alongside the test code.
    // Verify task compares against these files; record task writes them.
    outputDir.set(file("src/androidHostTest/roborazzi"))
}

// Compose UI tooling for Android debug builds only — restores interactive @Preview rendering in
// Android Studio without shipping the tooling runtime to release. androidRuntimeClasspath is the
// AGP9 replacement for debugImplementation(compose.uiTooling) in KMP library modules (mirrors
// composeApp). Uses the CMP-version-aligned compose.uiTooling, NOT Google's androidx ui-tooling.
dependencies {
    add("androidRuntimeClasspath", compose.uiTooling)
}
