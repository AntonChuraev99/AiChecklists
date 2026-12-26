package com.antonchuraev.homesearchchecklist.feature.analyze.presentation

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.analyze_error_analysis_failed
import aichecklists.core.designsystem.generated.resources.analyze_error_empty_url
import aichecklists.core.designsystem.generated.resources.analyze_error_network
import aichecklists.core.designsystem.generated.resources.analyze_error_nothing_found
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.model.InputDataType
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.jetbrains.compose.resources.stringResource
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/** The "Make a list" screen page by page: sources, each given input, short credits, waiting, failure. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AnalyzeMakeListScreenshotTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val koinRule = NoOpLoggerKoinRule()

    private val defaultLocale: Locale = Locale.getDefault()

    @After
    fun restoreLocale() = Locale.setDefault(defaultLocale)

    private val ru = Locale("ru")
    private val hi = Locale("hi")

    private val sources = AnalyzeScreenState(aiCredits = 60, aiActionCost = 20)
    private val short = sources.copy(aiCredits = 8)
    private val photo by lazy {
        sources.copy(
            selectedInputType = InputDataType.PHOTO,
            selectedFilePath = "/n.jpg",
            selectedFileName = "note.jpg",
            photoPreview = notePhoto(),
        )
    }

    private fun file(name: String) = sources.copy(
        selectedInputType = InputDataType.PDF,
        selectedFilePath = "/f",
        selectedFileName = name,
    )

    private fun waiting(type: InputDataType, network: Boolean = false) = sources.copy(
        selectedInputType = type,
        selectedFilePath = "/f",
        jobPhase = AnalyzeJobPhase.Waiting(waitingForNetwork = network, canCancel = network),
        isAnalyzing = true,
    )

    // Sources
    @Test fun sources_360() = shoot(PHONE) { Screen(sources) }
    @Test fun sources_360_ru() = shoot(PHONE, locale = ru) { Screen(sources) }
    @Test fun sources_360_dark() = shoot(PHONE, dark = true) { Screen(sources.copy(otherJobsInProgress = 1)) }
    @Test fun sources_360_ru_fs20() = shoot(PHONE, fontScale = 2f, locale = ru) { Screen(sources) }
    @Test fun sources_412_hi() = shoot(LARGE, locale = hi) { Screen(sources) }
    @Test fun sources_320_ru_fs15() = shoot(SMALL, fontScale = 1.5f, locale = ru) { Screen(sources) }
    @Test fun sources_840() = shoot(TABLET) { Screen(sources) }
    @Test fun sources_running_360() = shoot(PHONE) {
        Screen(sources.copy(otherJobsInProgress = 1, creditsReservedByRunningJobs = 20))
    }
    @Test fun sources_running3_320_ru_fs13() = shoot(SMALL, fontScale = 1.3f, locale = ru) {
        Screen(sources.copy(aiCredits = 100, otherJobsInProgress = 3, creditsReservedByRunningJobs = 60))
    }
    @Test fun sources_fill_360() = shoot(PHONE) {
        Screen(sources.copy(isFillMode = true, targetChecklist = Checklist(id = 1L, name = "Trip to Rome", items = emptyList())))
    }

    // Given input
    @Test fun photo_360() = shoot(PHONE) { Screen(photo) }
    @Test fun photo_360_dark() = shoot(PHONE, dark = true) { Screen(photo) }
    @Test fun photo_320_ru_fs15() = shoot(SMALL, fontScale = 1.5f, locale = ru) { Screen(photo) }
    @Test fun photo_320_ru_fs20() = shoot(SMALL, fontScale = 2f, locale = ru) { Screen(photo) }
    @Test fun photo_840() = shoot(TABLET) { Screen(photo) }
    @Test fun photo_portrait_360() = shoot(PHONE) { Screen(photo.copy(photoPreview = notePhoto(900, 1200))) }
    @Test fun photo_unreadable_360() = shoot(PHONE) { Screen(photo.copy(photoPreview = null, photoPreviewFailed = true)) }
    @Test fun file_360_ru() = shoot(PHONE, locale = ru) { Screen(file("Договор аренды.pdf")) }
    @Test fun file_longName_320_fs13() = shoot(SMALL, fontScale = 1.3f) { Screen(file("a".repeat(60) + ".pdf")) }
    @Test fun link_empty_360() = shoot(PHONE, liveClock = true) { Screen(sources.copy(selectedInputType = InputDataType.WEB_LINK)) }
    @Test fun link_error_412_hi() = shoot(LARGE, locale = hi) {
        Screen(
            sources.copy(
                selectedInputType = InputDataType.WEB_LINK,
                inputError = stringResource(Res.string.analyze_error_empty_url),
            ),
        )
    }
    @Test fun text_360_ru() = shoot(PHONE, locale = ru) {
        Screen(
            sources.copy(
                selectedInputType = InputDataType.RAW_TEXT,
                inputText = "Купить молоко, яйца и хлеб, позвонить бабушке, забрать посылку, полить цветы",
            ),
        )
    }
    @Test fun voice_idle_360() = shoot(PHONE) { Screen(sources.copy(selectedInputType = InputDataType.VOICE)) }
    @Test fun voice_recording_360_ru() = shoot(PHONE, locale = ru) {
        Screen(sources.copy(selectedInputType = InputDataType.VOICE, isRecording = true))
    }
    @Test fun voice_recorded_320_ru_fs13() = shoot(SMALL, fontScale = 1.3f, locale = ru) {
        Screen(
            sources.copy(
                selectedInputType = InputDataType.VOICE,
                recordedAudioPath = "/v.m4a",
                recordedAudioDuration = 42_000L,
            ),
        )
    }

    // Short credits
    @Test fun credits_free_360() = shoot(PHONE) { Screen(short) }
    @Test fun credits_free_320_ru_fs15() = shoot(SMALL, fontScale = 1.5f, locale = ru) { Screen(short) }
    @Test fun credits_free_320_ru_fs20() = shoot(SMALL, fontScale = 2f, locale = ru) { Screen(short) }
    @Test fun credits_free_412_hi() = shoot(LARGE, locale = hi) { Screen(short) }
    @Test fun credits_free_photo_360_dark() = shoot(PHONE, dark = true) { Screen(photo.copy(aiCredits = 8)) }
    @Test fun credits_premium_360() = shoot(PHONE) { Screen(short.copy(isPremium = true)) }
    @Test fun credits_premium_320_ru_fs15() =
        shoot(SMALL, fontScale = 1.5f, locale = ru) { Screen(short.copy(isPremium = true)) }
    @Test fun credits_premium_320_ru_fs20() =
        shoot(SMALL, fontScale = 2f, locale = ru) { Screen(short.copy(isPremium = true)) }
    @Test fun credits_guest_360_ru() = shoot(PHONE, locale = ru) { Screen(short.copy(aiCredits = 0, isWebGuest = true)) }

    // Waiting
    @Test fun waiting_photo_360() = shoot(PHONE) { Screen(waiting(InputDataType.PHOTO)) }
    @Test fun waiting_file_slow_360_ru() = shoot(PHONE, locale = ru) { Screen(waiting(InputDataType.PDF), slowAfterMs = 0L) }
    @Test fun waiting_voice_412_hi() = shoot(LARGE, locale = hi) { Screen(waiting(InputDataType.VOICE)) }
    @Test fun waiting_rationale_320_ru_fs20() = shoot(SMALL, fontScale = 2f, locale = ru) {
        Screen(waiting(InputDataType.WEB_LINK).copy(askNotificationPermission = true))
    }
    @Test fun network_360() = shoot(PHONE) { Screen(waiting(InputDataType.PHOTO, network = true)) }
    @Test fun network_320_ru_fs20() = shoot(SMALL, fontScale = 2f, locale = ru) {
        Screen(waiting(InputDataType.RAW_TEXT, network = true))
    }

    // Failure
    @Test fun failed_network_360() = shoot(PHONE) { Failed(stringResource(Res.string.analyze_error_network), FailedCta.Retry) }
    @Test fun failed_plain_360_ru() = shoot(PHONE, locale = ru) {
        Failed(stringResource(Res.string.analyze_error_analysis_failed), FailedCta.Retry)
    }
    @Test fun failed_nothing_412_hi() = shoot(LARGE, locale = hi) {
        Failed(stringResource(Res.string.analyze_error_nothing_found), FailedCta.ChangeInput)
    }
    @Test fun failed_network_320_ru_fs20() = shoot(SMALL, fontScale = 2f, locale = ru) {
        Failed(stringResource(Res.string.analyze_error_network), FailedCta.Retry)
    }

    @Composable
    private fun Screen(state: AnalyzeScreenState, slowAfterMs: Long = SLOW_WAITING_HINT_AFTER_MS) =
        AnalyzeScreenContent(screenState = state, onIntent = {}, slowWaitingHintAfterMs = slowAfterMs)

    @Composable
    private fun Failed(message: String, cta: FailedCta) =
        Screen(photo.copy(jobPhase = AnalyzeJobPhase.Failed(message, cta), error = message))

    /** A handwritten note on a table, landscape like most kitchen snapshots: no binary fixture in the repo. */
    private fun notePhoto(width: Int = 1200, height: Int = 800) = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { bitmap ->
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.rgb(203, 187, 164))
        canvas.translate((width - 1200) / 2f, (height - 800) / 2f)
        canvas.rotate(-3f, 600f, 400f)
        canvas.drawRect(260f, 50f, 940f, 750f, Paint().apply { color = Color.rgb(255, 253, 246) })
        val ink = Paint().apply {
            color = Color.rgb(44, 62, 107)
            textSize = 64f
            isAntiAlias = true
        }
        listOf("milk, eggs, bread", "call grandma", "pick up the parcel", "water the plants").forEachIndexed { i, text ->
            canvas.drawText(text, 320f, 190f + i * 140f, ink)
        }
    }.asImageBitmap()

    private fun shoot(
        qualifiers: String,
        dark: Boolean = false,
        fontScale: Float = 1f,
        locale: Locale = Locale.ENGLISH,
        liveClock: Boolean = false,
        content: @Composable () -> Unit,
    ) {
        Locale.setDefault(locale)
        RuntimeEnvironment.setQualifiers(qualifiers)
        composeTestRule.mainClock.autoAdvance = liveClock
        composeTestRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale)) {
                AppTheme(darkTheme = dark) { content() }
            }
        }
        composeTestRule.mainClock.advanceTimeBy(1_000L)
        composeTestRule.waitForIdle()
        captureScreenRoboImage()
    }

    private companion object {
        const val PHONE = "w360dp-h800dp"
        const val SMALL = "w320dp-h640dp"
        const val LARGE = "w412dp-h915dp"
        const val TABLET = "w840dp-h900dp"
    }
}
