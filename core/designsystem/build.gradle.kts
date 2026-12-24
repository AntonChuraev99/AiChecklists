@file:Suppress("DEPRECATION", "OPT_IN_USAGE")


plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.roborazzi)
}

compose.resources {
    publicResClass = true
    generateResClass = always
}

kotlin {
    android {
        namespace = "com.antonchuraev.homesearchchecklist.core.designsystem"
        compileSdk { version = release(libs.versions.android.compileSdk.get().toInt()) { minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt() } }
        minSdk = libs.versions.android.minSdk.get().toInt()
        withHostTest {
            isIncludeAndroidResources = true
        }
        androidResources {
            enable = true
        }
    }

    listOf(iosArm64(), iosSimulatorArm64()).forEach {
        it.binaries.framework {
            baseName = "CoreDesignsystem"
            isStatic = true
        }
    }

    @OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)
    wasmJs {
        browser()
    }

    sourceSets {
        commonMain.dependencies {
            // `api`, not `implementation`, for the same reason as `haze` below: this module's
            // PUBLIC signatures carry core:common:api types — `SourceRow(onSelect: (AnalyzeInputKind) -> Unit)`
            // is the live one. Under `implementation` the type is leaked without being exported, and
            // it only compiles while every host happens to declare core:common:api itself; the first
            // host that does not fails with "Cannot access class …AnalyzeInputKind", exactly as the
            // v2 shell did over HazeState.
            api(projects.core.common.api)

            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.materialIconsExtended)
            implementation(compose.ui)
            implementation(compose.components.resources)
            implementation(libs.compose.adaptive)
            implementation(libs.compose.ui.tooling.preview)
            // Haze 1.7.2 (stable) — backdrop blur for the glass chat dock (Android + wasmJs/Skiko, KMP, no
            // expect/actual). Single module: blur + HazeStyle/HazeTint live in core `haze`. (2.0-alpha split
            // blur into haze-blur + blurEffect{} but did not render the backdrop in this project — reverted.)
            //
            // `api`, not `implementation`: HazeState appears in the PUBLIC signature of
            // GistiGlassChatDock, so every module that hosts the dock needs the type on its compile
            // classpath. Under `implementation` the type was leaked without being exported, and the
            // first host outside feature/home (the v2 shell in composeApp) failed to compile with
            // "Cannot access class dev.chrisbanes.haze.HazeState".
            api(libs.haze)
        }
        androidMain.dependencies {
            implementation(libs.androidx.window)
            // BackHandler actual backing the shared PlatformBackHandler navigation-lock shim.
            implementation(libs.androidx.activity.compose)
        }
        // Pure-logic unit tests (e.g. the shell's BottomChromeOverrideState stack). Test-only.
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }

        // androidHostTest source set: JVM/Robolectric screenshot tests (Roborazzi)
        // Task: ./gradlew :core:designsystem:recordRoborazziAndroidHostTest  (record golden)
        //       ./gradlew :core:designsystem:verifyRoborazziAndroidHostTest  (verify)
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

roborazzi {
    // Store golden PNGs under src/ so they are versioned alongside the test code.
    // Verify task compares against these files; record task writes them.
    outputDir.set(file("src/androidHostTest/roborazzi"))
}
