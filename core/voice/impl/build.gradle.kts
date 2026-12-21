@file:Suppress("DEPRECATION", "OPT_IN_USAGE")


plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidLibrary)
}

// Voice call implementation: platform audio (androidMain: SpeechRecognizer, TextToSpeech, AudioRecord barge-in,
// audio focus, output route) and the pure helpers they share with the call engine (commonMain). The call is
// Android only; wasmJs and iOS bind an honest "unavailable" VoiceCapabilities. Only the Android SDK
// (android.speech.*, android.media.*) is used: no extra audio library.
kotlin {
    android {
        namespace = "com.antonchuraev.homesearchchecklist.core.voice.impl"
        compileSdk { version = release(libs.versions.android.compileSdk.get().toInt()) { minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt() } }
        minSdk = libs.versions.android.minSdk.get().toInt()
        withHostTest {}
}

    listOf(iosArm64(), iosSimulatorArm64()).forEach {
        it.binaries.framework {
            baseName = "VoiceImpl"
            isStatic = true
        }
    }

    @OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)
    wasmJs {
        browser()
    }

    sourceSets {
        commonMain.dependencies {
            implementation(projects.core.voice.api)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.bundles.koin.library)
        }
        androidMain.dependencies {
            // AppLogger for the platform audio's error paths (Crashlytics via the app's logger binding).
            implementation(projects.core.common.api)
            // Gemini Live channel (FirebaseLiveAudioChannel): firebase-ai session, App Check pre-check, and the
            // tool parameter JSON schemas parsed into firebase-ai Schema. Versions from the BOM below.
            implementation(libs.firebase.ai)
            implementation(libs.firebase.appcheck)
            implementation(libs.kotlinx.serialization.json)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
        // JVM tests of the Live channel's pure parts (schema mapping, turn tracker, playback; ported from AiTeacher).
        getByName("androidHostTest").dependencies {
            implementation(libs.junit)
        }
    }
}

dependencies {
    // platform() is deprecated in KMP source-set blocks (KT-58759), so the BOM is pinned via dependencies{}.
    add("androidMainImplementation", platform(libs.firebase.bom))
}
