@file:Suppress("DEPRECATION", "OPT_IN_USAGE")

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidLibrary)
    alias(libs.plugins.jetbrains.kotlin.serialization)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.roborazzi)
}

kotlin {
    android {
        namespace = "com.antonchuraev.homesearchchecklist.feature.aichat.impl"
        compileSdk { version = release(libs.versions.android.compileSdk.get().toInt()) { minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt() } }
        minSdk = libs.versions.android.minSdk.get().toInt()
        // isIncludeAndroidResources lets Robolectric resolve the Compose-Resources strings the
        // choice chips read from core/designsystem (Res.string.chat_choice_*) in screenshot tests.
        withHostTest {
            isIncludeAndroidResources = true
        }
    }

    listOf(iosArm64(), iosSimulatorArm64()).forEach {
        it.binaries.framework {
            baseName = "FeatureAiChatImpl"
            isStatic = true
        }
    }

    @OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)
    wasmJs {
        browser()
    }

    sourceSets {
        commonMain.dependencies {
            api(projects.feature.aichat.api)
            implementation(projects.core.common.api)
            implementation(projects.core.datastore.api)
            implementation(projects.core.designsystem)
            implementation(projects.core.remoteconfig.api)
            implementation(projects.core.filepicker.api)
            implementation(projects.feature.checklist)
            implementation(projects.feature.user)
            // Voice call: the agent turn transport (VoiceTurnGateway) is implemented here, over the
            // same chat_agent loop as the text chat. Contracts only — no audio code.
            implementation(projects.core.voice.api)
            // FilePicker + AudioRecorder expect/actual for attachment + voice input (Phase 3)
            // Coil 3 for attachment image thumbnails in chat chips and message bubbles (Phase 3)
            implementation(libs.coil3.compose)

            implementation(compose.runtime)
            implementation(compose.animation)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.materialIconsExtended)
            implementation(compose.ui)
            implementation(compose.components.resources)

            implementation(libs.koin.core)
            implementation(libs.koin.compose.viewmodel)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.datetime)
            implementation(libs.androidx.lifecycle.runtimeCompose)
            implementation(libs.androidx.lifecycle.viewmodelCompose)

            // Layer 2 cloud classifier HTTP client (same pattern as feature/user)
            implementation(libs.ktor.client.core)
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.serialization.json)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.ktor.client.mock)
        }
        androidMain.dependencies {
            implementation(libs.ktor.client.okhttp)
        }
        val iosMain by creating {
            dependsOn(commonMain.get())
            dependencies {
                implementation(libs.ktor.client.darwin)
            }
        }
        iosArm64Main {
            dependsOn(iosMain)
        }
        iosSimulatorArm64Main {
            dependsOn(iosMain)
        }
        wasmJsMain.dependencies {
            implementation(libs.ktor.client.js)
        }

        // androidHostTest: JVM/Robolectric Roborazzi screenshot (golden) tests for the choice chips.
        //   ./gradlew :feature:aichat:impl:recordRoborazziAndroidHostTest  (record golden)
        //   ./gradlew :feature:aichat:impl:verifyRoborazziAndroidHostTest  (verify)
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
    // Golden PNGs versioned alongside the test code (record writes, verify compares).
    outputDir.set(file("src/androidHostTest/roborazzi"))
}
