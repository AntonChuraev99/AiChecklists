@file:Suppress("DEPRECATION", "OPT_IN_USAGE")

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.jetbrains.kotlin.serialization)
    // Screenshot tests for the chrome this module OWNS (the v2 navigation shell). core:designsystem
    // already carries the same stack, but it cannot photograph this shell: the dependency runs
    // composeApp -> core:designsystem, never back.
    alias(libs.plugins.roborazzi)
}

kotlin {
    android {
        namespace = "com.antonchuraev.aichecklists"
        compileSdk { version = release(libs.versions.android.compileSdk.get().toInt()) { minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt() } }
        minSdk = libs.versions.android.minSdk.get().toInt()
        // isIncludeAndroidResources lets Robolectric resolve the Compose-Resources strings the
        // navigation shells read from core/designsystem (Res.string.nav_*) during host tests.
        // Mirrors feature/home.
        withHostTest {
            isIncludeAndroidResources = true
        }
        androidResources {
            enable = true
        }
    }

    listOf(
        iosArm64(),
        iosSimulatorArm64()
    ).forEach { iosTarget ->
        iosTarget.binaries.framework {
            //todo rename
            baseName = "ComposeApp"
            isStatic = true
        }
    }

    sourceSets {
        androidMain.dependencies {
            implementation(compose.preview)
            implementation(libs.androidx.activity.compose)

            // Koin Android — required for androidContext() / androidLogger() in GistiApplication
            implementation(libs.koin.android)

            // Glance for App Widgets — needed for InAppReviewLauncher.android.kt and widget actuals
            implementation(libs.glance)
            implementation(libs.glance.appwidget)

            // WorkManager for widget sync
            implementation(libs.workmanager)

            // Google Play In-App Review — needed for InAppReviewLauncher.android.kt actual
            implementation(libs.play.review.ktx)

            // Google Play In-App Updates — needed for AppUpdateController + AppUpdateLauncher.android.kt actual
            implementation(libs.play.app.update.ktx)

            // Amplitude Analytics — needed for Analytics.kt (actual platform code)
            implementation(libs.amplitude.analytics)
            implementation(libs.play.services.appset)

            // Play Install Referrer — install-time UTM/gclid attribution for InstallReferrerCapture.
            // Amplitude's Android/Kotlin SDK has no UTM/referrer autocapture (Browser-SDK-only).
            implementation(libs.installreferrer)

            // Firebase — Analytics, Crashlytics, ConsentManager actuals stay in composeApp/androidMain
            // (runtime init via google-services plugin happens in androidApp)
            // BOM is added via dependencies { add(...) } below — KMP DSL deprecates platform() in sourceSet blocks
            implementation(libs.firebase.analytics)
            implementation(libs.firebase.crashlytics)
            implementation(libs.firebase.config)
            implementation(libs.firebase.firestore)
            // FCM client for re-engagement push. firebase-messaging-ktx is gone in BOM 34+ —
            // the base artifact ships the Kotlin APIs. Version resolved by firebase-bom below.
            implementation(libs.firebase.messaging)
        }
        commonMain.dependencies {
            // The data layer: the single data Koin graph (sharedDataModule) and the Compose-free
            // app code moved out of this module in step 3.1b (sync, CSAT manager, deep-link handling,
            // the chat tool dispatcher).
            implementation(projects.shared)

            implementation(projects.core.common.api)
            implementation(projects.core.common.mvi)
            implementation(projects.core.common.impl)
            implementation(projects.core.filepicker.api)
            implementation(projects.core.datastore.api)
            implementation(projects.core.designsystem)
            implementation(projects.core.datastore.api)
            implementation(projects.core.navigation.api)
            implementation(projects.core.navigation.impl)
            implementation(projects.core.remoteconfig.api)
            implementation(projects.core.remoteconfig.impl)
            // Voice call with the agent: contracts + platform audio (Android) / "unavailable" stub (web, iOS).
            implementation(projects.core.voice.api)
            implementation(projects.core.voice.impl)
            implementation(projects.feature.voicecall)
            implementation(projects.core.auth.api)
            implementation(projects.core.auth.impl)

            implementation(projects.feature.splash)
            implementation(projects.feature.checklist)
            implementation(projects.feature.create)
            implementation(projects.feature.onboarding)
            implementation(projects.feature.debug)
            implementation(projects.feature.home)
            implementation(projects.feature.user)
            implementation(projects.feature.analyze)
            implementation(projects.feature.paywall)
            implementation(projects.feature.sharing)
            implementation(projects.feature.updatefeed)
            implementation(projects.feature.settings)
            implementation(projects.feature.aichat.impl)
            implementation(projects.core.datastore.impl)

            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.materialIconsExtended)
            implementation(compose.ui)
            implementation(compose.components.resources)
            implementation(compose.components.uiToolingPreview)
            implementation(libs.androidx.lifecycle.viewmodelCompose)
            implementation(libs.androidx.lifecycle.runtimeCompose)
            // Navigation 3 — NavDisplay + entryProvider DSL + NavBackStack for App.kt.
            // Replaces androidx.navigation.compose (Nav 2). NavDisplay lives in
            // navigation3-ui which is pulled transitively; adaptive-navigation3 is the
            // KMP umbrella artifact.
            implementation(libs.compose.adaptive.navigation3)
            implementation(libs.kotlinx.serialization.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.koin.core)
            implementation(libs.koin.compose)
            implementation(libs.koin.compose.viewmodel)

            implementation(libs.kotlinx.datetime)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
            @OptIn(org.jetbrains.compose.ExperimentalComposeLibrary::class)
            implementation(compose.uiTest)
            // Okio FakeFileSystem is used by CsatViewModelTest. datastore-core-okio
            // re-exports okio so we pull it transitively without adding a new version pin.
            implementation(libs.datastore.core.okio)
        }

        // JVM/host unit tests over androidMain symbols (e.g. FullScreenIntentGateTest exercising
        // the internal shouldUseFullScreenIntent gate). kotlin.test is not inherited from
        // commonTest for this source set, so declare it explicitly.
        getByName("androidHostTest").dependencies {
            implementation(libs.kotlin.test)
            // Robolectric + Compose UI test: the v2 navigation shell's contract is positional
            // ("the AI button sits in the middle of the bar", "no floating create FAB on Compact"),
            // which only a composed tree can answer. Same stack feature/home already uses.
            implementation(libs.junit)
            implementation(libs.robolectric)
            implementation(libs.androidx.compose.ui.test.junit4)
            implementation(libs.androidx.compose.ui.test.manifest)
            // Roborazzi: JVM screenshots of the v2 shell's own chrome. Same versions and the same
            // record/verify task pair core:designsystem uses.
            implementation(libs.roborazzi)
            implementation(libs.roborazzi.compose)
            implementation(libs.roborazzi.junit.rule)
        }
    }
}

roborazzi {
    // Golden PNGs live under src/ so they are versioned next to the test that records them —
    // mirrors core:designsystem.
    // Task: ./gradlew :composeApp:recordRoborazziAndroidHostTest
    //       ./gradlew :composeApp:verifyRoborazziAndroidHostTest
    outputDir.set(file("src/androidHostTest/roborazzi"))
}

// Compose UI tooling for Android debug builds — androidRuntimeClasspath is the AGP9 replacement
// for debugImplementation(compose.uiTooling) in KMP library modules
dependencies {
    add("androidRuntimeClasspath", compose.uiTooling)

    // Firebase BOM — pins versions of firebase-analytics/crashlytics/config in androidMain.
    // platform() is deprecated in KMP source-set blocks (KT-58759), so we pin via dependencies{}.
    add("androidMainImplementation", platform(libs.firebase.bom))
}
