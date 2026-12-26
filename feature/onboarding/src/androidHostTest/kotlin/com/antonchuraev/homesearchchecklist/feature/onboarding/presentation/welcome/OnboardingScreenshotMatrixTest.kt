package com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ActivityScenario
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.components.LocalSampleNoteImage
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode
import java.time.Duration
import java.util.Locale

/**
 * DESIGN_SPEC §13 screenshot matrix of the refreshed onboarding: one PNG per (state × window ×
 * theme × locale × fontScale), every state from [OnboardingPreviewFixtures] plus the edge data of §13.
 *
 * Reduced motion is ON, so the demo stages show their poster (final) frame and no demo clock or orb
 * transition keeps Compose from idling. Frames with [Frame.advanceMs] > 0 idle the Robolectric main
 * looper that long — past the 300 ms spinner threshold, through the overlay's timeline.
 *
 *   ./gradlew :feature:onboarding:recordRoborazziAndroidHostTest
 *   ./gradlew :feature:onboarding:verifyRoborazziAndroidHostTest
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class OnboardingScreenshotMatrixTest(private val frame: Frame) {

    data class Frame(
        val no: Int,
        val state: String,
        val w: Int,
        val h: Int,
        val dark: Boolean,
        val lang: String,
        val fontScale: Float,
        val advanceMs: Long = 0L,
        /**
         * Draw the real sample photo; otherwise [SampleNotePlaceholder]. A photo costs ~0.5–1.3 MB
         * per golden in a public repo, so only the key frames carry it (and the small thumbnails,
         * which cost ≤ ~110 KB); every other frame checks the same crop/overlay geometry on flat
         * colours.
         */
        val realPhoto: Boolean = false,
        /**
         * Roborazzi `RecordOptions.resizeScale` of the saved golden. Below 1 only on the key frames whose
         * full-width photo would otherwise weigh most of a megabyte; verify resizes the capture by the
         * same factor before comparing (roborazzi-core 1.77.0 `processOutputImageAndReport`).
         */
        val resizeScale: Double = 1.0,
        /**
         * The AI loader's clock pinned to this many ms ([LocalAiLoaderElapsedOverride]). Its live clock
         * is a frame loop, and waitForIdle below would drain it to the end; the live clock is covered by
         * [OnboardingAiLoaderMotionScreenshotTest].
         */
        val loaderMs: Long? = null,
    ) {
        val fileName: String
            get() {
                val theme = if (dark) "dark" else "light"
                val fs = "fs" + (fontScale * 10).toInt()
                return "onboarding_%02d_%s_%dx%d_%s_%s_%s".format(no, state, w, h, theme, lang, fs)
            }

        override fun toString(): String = fileName
    }

    @get:Rule
    val composeRule = createEmptyComposeRule()

    @Test
    fun capture() {
        val state = fixtures.getValue(frame.state)
        val land = if (frame.w > frame.h) "-land" else "-port"
        RuntimeEnvironment.setQualifiers("w${frame.w}dp-h${frame.h}dp$land-xhdpi")
        RuntimeEnvironment.setFontScale(frame.fontScale)
        val placeholder = if (frame.realPhoto) null else SampleNotePlaceholder.create()
        val previous = Locale.getDefault()
        Locale.setDefault(Locale.forLanguageTag(frame.lang))
        try {
            ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
                scenario.onActivity { activity ->
                    activity.setContent {
                        AppTheme(darkTheme = frame.dark) {
                            CompositionLocalProvider(
                                LocalReducedMotion provides true,
                                LocalSampleNoteImage provides placeholder,
                                LocalAiLoaderElapsedOverride provides frame.loaderMs,
                            ) {
                                OnboardingContent(
                                    state = state,
                                    onIntent = {},
                                    snackbarHostState = SnackbarHostState(),
                                    nowMillis = OnboardingPreviewFixtures.now.toEpochMilliseconds(),
                                )
                            }
                        }
                    }
                }
                composeRule.waitForIdle()
                if (frame.advanceMs == CALM_MS) {
                    // This one wait is a plain `delay`, which does run on the rule's clock.
                    composeRule.mainClock.advanceTimeBy(CALM_MS)
                    composeRule.waitForIdle()
                } else if (frame.advanceMs > 0) {
                    // A composition set through ActivityScenario is driven by the Choreographer on the
                    // paused Robolectric main looper, not by the compose rule's clock: idling the
                    // looper for N ms runs N ms of frames. The UI's holds are frame-clock waits
                    // (awaitFrameMillis), so this lands exactly inside them.
                    shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(frame.advanceMs))
                }
                composeRule.onRoot().captureRoboImage(
                    filePath = "src/androidHostTest/roborazzi/${frame.fileName}.png",
                    roborazziOptions = RoborazziOptions(
                        recordOptions = RoborazziOptions.RecordOptions(resizeScale = frame.resizeScale),
                    ),
                )
            }
        } finally {
            Locale.setDefault(previous)
        }
    }

    companion object {
        /** Past the 300 ms threshold of the chip-creating spinner. */
        private const val SPINNER_MS = 500L

        /** Past the wait for a keyboard that does not come: the first screen takes its calm layout. */
        private const val CALM_MS = 2000L

        /** Past the reduced-motion overlay timeline (note 300 ms → crossfade → list). */
        private const val OVERLAY_MS = 1500L

        /**
         * Half-size goldens (≈ mdpi) for the four full-width real-photo frames: the handwriting stays
         * legible and each file drops from ~0.4–0.8 MB to ~0.1–0.2 MB. Their layout is also covered
         * at full scale by the placeholder frames of the same states.
         */
        private const val KEY_PHOTO_SCALE = 0.5

        private val fixtures: Map<String, OnboardingUiState> = OnboardingPreviewFixtures.all.toMap() + mapOf(
            // Edge data (DESIGN_SPEC 2026-11-17 §12): a long goal in the field AND the error box under it.
            "writeTypedLongAiError" to OnboardingPreviewFixtures.writeTypedLong.copy(
                aiError = OnboardingAiError.Unavailable,
            ),
            // AI loader edge data (§L2.14).
            "aiGeneratingSlow" to OnboardingPreviewFixtures.aiGenerating.copy(
                phase = OnboardingPhase.AiGenerating(prompt = "Pack for a beach trip", isSlow = true),
            ),
            "aiGeneratingOneWord" to OnboardingPreviewFixtures.aiGenerating.copy(
                phase = OnboardingPhase.AiGenerating(prompt = "Groceries"),
            ),
            "aiGeneratingNoSpaces" to OnboardingPreviewFixtures.aiGenerating.copy(
                phase = OnboardingPhase.AiGenerating(prompt = "A".repeat(120)),
            ),
        )

        /** Inside step 2 / step 4 of the loader, and past caption 2 (16 s) / 3 (26 s). */
        private const val LOADER_STEP_2_MS = 1_500L
        private const val LOADER_STEP_4_MS = 4_500L
        private const val LOADER_CAPTION_2_MS = 16_500L
        private const val LOADER_CAPTION_3_MS = 26_500L

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun frames(): List<Frame> {
            var n = 0
            fun f(
                state: String,
                w: Int,
                h: Int,
                dark: Boolean,
                lang: String,
                fs: Float,
                advance: Long = 0L,
                photo: Boolean = false,
                scale: Double = 1.0,
                loader: Long? = null,
            ) = Frame(++n, state, w, h, dark, lang, fs, advance, photo, scale, loader)
            // photo = true: the real sample photo (key frames + small thumbnails); else the placeholder.
            return listOf(
                // Step 1 — the first task, without a keyboard (with it: FirstTaskScreenshotTest)
                f("firstTaskEmpty", 360, 800, false, "en", 1.0f, CALM_MS),
                f("firstTaskEmpty", 360, 800, true, "en", 1.0f, CALM_MS),
                f("firstTaskEmpty", 412, 915, false, "ru", 1.0f, CALM_MS),
                f("firstTaskEmpty", 412, 915, true, "ru", 1.0f, CALM_MS),
                f("firstTaskEmpty", 360, 800, false, "en", 1.5f, CALM_MS),
                f("firstTaskEmpty", 360, 800, false, "ru", 2.0f, CALM_MS),
                f("firstTaskEmpty", 360, 800, false, "hi", 1.0f, CALM_MS),
                f("firstTaskTyped", 360, 800, false, "en", 1.0f, CALM_MS),
                f("firstTaskEmpty", 320, 640, false, "ru", 2.0f, CALM_MS),
                f("firstTaskEmpty", 1280, 800, false, "en", 1.0f, CALM_MS),
                f("firstTaskEmpty", 600, 960, true, "en", 1.3f, CALM_MS),
                f("firstTaskEmpty", 800, 360, false, "en", 1.0f, CALM_MS),
                // Step 2 — Write (DESIGN_SPEC 2026-11-17 §2.1, §3.1, §12)
                f("writeDefault", 360, 800, false, "en", 1.0f),
                f("writeDefault", 412, 915, true, "ru", 1.0f),
                f("writeDefault", 360, 800, false, "ru", 2.0f),
                f("writeDefault", 320, 640, false, "ru", 1.5f),
                f("writeDefault", 360, 800, false, "hi", 1.0f),
                f("writeDefault", 1280, 800, false, "en", 1.0f),
                f("writeDefault", 800, 360, false, "en", 1.0f),
                f("writeTyped", 360, 800, true, "en", 1.0f),
                f("writeTypedLong", 360, 800, false, "en", 1.0f),
                f("writeEmptyHint", 360, 800, false, "en", 1.0f),
                f("writeAiError", 360, 800, false, "en", 1.0f),
                f("writeAiError", 412, 915, true, "ru", 1.0f),
                f("writeChipCreating", 360, 800, false, "en", 1.0f, SPINNER_MS),
                f("writeRecording", 360, 800, false, "en", 1.0f),
                f("writeRecording", 320, 640, false, "ru", 1.0f),
                f("writeRecording", 412, 915, true, "ru", 1.0f),
                f("writeTranscribing", 360, 800, false, "en", 1.0f),
                f("writeVoiceTooShort", 360, 800, false, "en", 1.0f),
                f("writeTypedLongAiError", 360, 800, false, "ru", 1.3f),
                // Step 2 — Attach (§2.2, §3.3, §3.4)
                f("attachDefault", 360, 800, false, "en", 1.0f, photo = true, scale = KEY_PHOTO_SCALE),
                f("attachDefault", 412, 915, true, "ru", 1.0f, photo = true, scale = KEY_PHOTO_SCALE),
                f("attachDefault", 360, 800, false, "ru", 2.0f),
                f("attachDefault", 320, 640, false, "ru", 1.0f),
                f("attachDefault", 320, 640, false, "ru", 2.0f, photo = true, scale = KEY_PHOTO_SCALE),
                f("attachDefault", 360, 800, false, "hi", 1.0f),
                f("attachDefault", 1280, 800, false, "en", 1.0f),
                f("attachDefault", 600, 960, true, "en", 1.3f),
                f("attachDefault", 800, 360, false, "en", 1.0f),
                // Step 2 — Talk (§2.3, §3.2, §3.5)
                f("talkDefault", 360, 800, false, "en", 1.0f),
                f("talkDefault", 412, 915, true, "ru", 1.0f),
                f("talkDefault", 360, 800, false, "ru", 2.0f),
                f("talkDefault", 320, 640, false, "ru", 1.0f),
                f("talkDefault", 360, 800, false, "hi", 1.0f),
                f("talkDefault", 360, 800, false, "hi", 1.5f),
                f("talkDefault", 1280, 800, true, "en", 1.0f),
                f("talkCallOff", 360, 800, false, "en", 1.0f),
                f("talkTyped", 360, 800, false, "en", 1.0f),
                f("talkRecording", 360, 800, false, "en", 1.0f),
                f("talkTranscribing", 360, 800, false, "en", 1.0f),
                f("talkLeaving", 360, 800, false, "en", 1.0f),
                // Overlays
                f("sampleReading", 360, 800, false, "en", 1.0f, OVERLAY_MS, photo = true, scale = KEY_PHOTO_SCALE),
                f("sampleReading", 412, 915, true, "ru", 1.0f, OVERLAY_MS),
                f("sampleReading", 320, 640, false, "ru", 1.0f, OVERLAY_MS),
                f("sampleReady", 360, 800, false, "en", 1.0f, OVERLAY_MS, photo = true),
                f("sampleReady", 412, 915, true, "ru", 1.0f, OVERLAY_MS, photo = true),
                f("sampleReady", 320, 640, false, "ru", 1.0f, OVERLAY_MS, photo = true),
                f("sampleReady", 1280, 800, false, "en", 1.0f, OVERLAY_MS),
                // AI loader v2 (DESIGN_SPEC 2026-11-17 §L2.14). Reduced motion (static ring); the
                // advance runs the loader's own frame clock to the step / caption under test.
                f("aiGenerating", 360, 800, false, "en", 1.0f, loader = LOADER_STEP_2_MS),
                f("aiGeneratingSlowLongPrompt", 360, 800, true, "ru", 1.5f, loader = LOADER_STEP_4_MS),
                f("sampleFromStartSheet", 360, 800, false, "en", 1.0f, OVERLAY_MS),
                f("aiGenerating", 412, 915, true, "ru", 1.0f, loader = LOADER_STEP_4_MS),
                f("aiGenerating", 320, 640, false, "ru", 1.0f, loader = LOADER_STEP_2_MS),
                f("aiGenerating", 320, 640, false, "ru", 1.5f, loader = LOADER_STEP_2_MS),
                f("aiGenerating", 320, 640, false, "ru", 2.0f, loader = LOADER_STEP_4_MS),
                f("aiGeneratingSlow", 360, 800, false, "en", 1.0f, loader = LOADER_CAPTION_2_MS),
                f("aiGeneratingSlowLongPrompt", 320, 640, false, "ru", 2.0f, loader = LOADER_CAPTION_3_MS),
                f("aiGenerating", 360, 800, false, "hi", 1.5f, loader = LOADER_STEP_2_MS),
                f("aiGenerating", 800, 360, false, "en", 1.0f, loader = LOADER_STEP_2_MS),
                f("aiGenerating", 600, 960, false, "en", 1.0f, loader = LOADER_STEP_2_MS),
                f("aiGeneratingNoSpaces", 360, 800, false, "en", 1.0f, loader = LOADER_STEP_2_MS),
                f("aiGeneratingOneWord", 360, 800, true, "en", 1.0f, loader = LOADER_STEP_2_MS),
            )
        }
    }
}
