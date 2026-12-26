package com.antonchuraev.homesearchchecklist.feature.analyze.presentation

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.dates.FoundItemDate
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.dates.ReminderRoom
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.model.ReviewSource
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.model.ReviewSourceKind
import com.antonchuraev.homesearchchecklist.feature.analyze.presentation.preview.AnalyzeResultPreviewScreenState
import com.antonchuraev.homesearchchecklist.feature.analyze.presentation.preview.AnalyzeReviewScreen
import com.antonchuraev.homesearchchecklist.feature.analyze.presentation.preview.LocalReviewNow
import com.antonchuraev.homesearchchecklist.feature.analyze.presentation.preview.ReviewProjectPickerContent
import com.antonchuraev.homesearchchecklist.feature.analyze.presentation.preview.matchKey
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/**
 * Boards `Scan` (review of a new list) and `Voice` (recording card) of the design refresh.
 *
 *   ./gradlew :feature:analyze:recordRoborazziAndroidHostTest --tests "*AnalyzeReviewScreenshotTest*"
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AnalyzeReviewScreenshotTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val koinRule = NoOpLoggerKoinRule()

    private val defaultLocale: Locale = Locale.getDefault()

    @After
    fun restoreLocale() = Locale.setDefault(defaultLocale)

    private val ru = Locale("ru")
    private val hi = Locale("hi")

    private val items = listOf("Oat milk", "Eggs", "Bread", "Tomatoes", "Dish soap", "Coffee")
    private val itemsRu = listOf("Овсяное молоко", "Яйца", "Хлеб", "Помидоры черри для салата", "Средство для посуды", "Кофе")
    private val itemsHi = listOf("ओट मिल्क", "अंडे", "ब्रेड", "टमाटर", "बर्तन का साबुन", "कॉफ़ी")

    private fun review(
        texts: List<String>,
        project: String?,
        kind: ReviewSourceKind = ReviewSourceKind.Photo,
        label: String? = null,
        maxItems: Int = 100,
    ): AnalyzeResultPreviewScreenState {
        val target = project?.let { Checklist(id = 3L, name = it, items = emptyList(), emoji = "🛒") }
        return AnalyzeResultPreviewScreenState(
            editableItems = texts,
            checklistName = "Weekend shopping",
            reviewSource = ReviewSource("job", kind, label),
            photo = if (kind == ReviewSourceKind.Photo) notePhoto() else null,
            projects = listOfNotNull(target, Checklist(id = 4L, name = "Trip to Rome", items = emptyList())),
            targetProject = target,
            targetOpenKeys = if (target == null) emptySet() else setOf(matchKey(texts.first())),
            maxItems = maxItems,
        )
    }

    @Test fun review_project_360() = shoot(PHONE) { Review(review(items, "Groceries")) }
    @Test fun review_project_360_dark() = shoot(PHONE, dark = true) { Review(review(items, "Groceries")) }
    @Test fun review_project_320_ru_fs13() =
        shoot(SMALL, fontScale = 1.3f, locale = ru) { Review(review(itemsRu, "Продукты на неделю")) }
    @Test fun review_project_412_hi() = shoot(LARGE, locale = hi) { Review(review(itemsHi, "किराना")) }
    @Test fun review_newList_link_360() = shoot(PHONE) {
        Review(review(items, null, ReviewSourceKind.Link, "example.com"))
    }
    @Test fun review_newList_voice_320_ru_fs13() = shoot(SMALL, fontScale = 1.3f, locale = ru) {
        Review(review(itemsRu, null, ReviewSourceKind.Voice))
    }
    @Test fun review_overLimit_360() = shoot(PHONE) { Review(review(items, "Groceries", maxItems = 3)) }
    @Test fun review_leaveDialog_360() = shoot(PHONE) {
        Review(review(items, null).copy(isLeaveDialogOpen = true))
    }
    @Test fun review_picker_360() = shoot(PHONE) {
        Box(Modifier.background(MaterialTheme.colorScheme.surface).padding(top = 24.dp)) {
            ReviewProjectPickerContent("Where do they go?", review(items, "Groceries").projects) {}
        }
    }

    /** Three dates found, room for two: the third keeps its words and the screen says why. */
    @Test fun review_dates_360_ru() = shoot(PHONE, locale = ru) { Dated() }
    @Test fun review_dates_320_ru_fs15() = shoot(SMALL, fontScale = 1.5f, locale = ru) { Dated() }

    @Composable
    private fun Dated() = CompositionLocalProvider(LocalReviewNow provides NOW) {
        val texts = listOf("Стоматолог завтра в 15:00", "Молоко", "Оплатить электричество до 15-го", "Йога в четверг")
        Review(
            review(texts, null).copy(
                foundDates = mapOf(
                    texts[0] to FoundItemDate("Стоматолог", NOW + 22 * HOUR),
                    texts[2] to FoundItemDate("Оплатить электричество до 15-го", NOW + 500 * HOUR),
                    texts[3] to FoundItemDate("Йога", NOW + 90 * HOUR),
                ),
                reminderRoom = ReminderRoom(limit = 5, left = 2),
            ),
        )
    }

    @Test fun voice_idle_360() = shoot(PHONE) { Voice(recording = false) }
    @Test fun voice_recording_360() = shoot(PHONE) { Voice(recording = true) }
    @Test fun voice_recording_360_dark() = shoot(PHONE, dark = true) { Voice(recording = true) }
    @Test fun voice_recording_noLevel_360() = shoot(PHONE) { Voice(recording = true, withLevel = false) }
    @Test fun voice_recording_320_ru_fs13() = shoot(SMALL, fontScale = 1.3f, locale = ru) { Voice(recording = true) }
    @Test fun voice_recording_412_hi() = shoot(LARGE, locale = hi) { Voice(recording = true) }

    @Composable
    private fun Review(state: AnalyzeResultPreviewScreenState) = AnalyzeReviewScreen(state = state, onIntent = {})

    @Composable
    private fun Voice(recording: Boolean, withLevel: Boolean = true) {
        var tick = 0
        val levels = floatArrayOf(0.2f, 0.45f, 0.9f, 0.6f, 0.3f, 0.75f, 0.5f, 0.15f)
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(16.dp)) {
            VoiceRecordingCard(
                isRecording = recording,
                elapsedMs = 8_000L,
                level = if (withLevel) ({ levels[tick++ % levels.size] }) else null,
                onStart = {},
                onDone = {},
                onCancel = {},
            )
        }
    }

    /** A handwritten note drawn on the spot: no binary fixture in the repo. */
    private fun notePhoto() = Bitmap.createBitmap(900, 1200, Bitmap.Config.ARGB_8888).also { bitmap ->
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.rgb(203, 187, 164))
        val paper = Paint().apply { color = Color.rgb(255, 253, 246) }
        canvas.rotate(-3f, 450f, 600f)
        canvas.drawRect(170f, 90f, 730f, 1100f, paper)
        val ink = Paint().apply {
            color = Color.rgb(44, 62, 107)
            textSize = 64f
            isAntiAlias = true
        }
        items.forEachIndexed { index, text -> canvas.drawText(text.lowercase(), 240f, 220f + index * 110f, ink) }
    }.asImageBitmap()

    private fun shoot(
        qualifiers: String,
        dark: Boolean = false,
        fontScale: Float = 1f,
        locale: Locale = Locale.ENGLISH,
        content: @Composable () -> Unit,
    ) {
        Locale.setDefault(locale)
        RuntimeEnvironment.setQualifiers(qualifiers)
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale)) {
                AppTheme(darkTheme = dark) { content() }
            }
        }
        // Long enough for the wave to fill and for a dialog to finish opening.
        composeTestRule.mainClock.advanceTimeBy(2_000L)
        composeTestRule.waitForIdle()
        captureScreenRoboImage()
    }

    private companion object {
        const val HOUR = 3_600_000L
        const val NOW = 1_798_300_860_000L
        const val PHONE = "w360dp-h800dp"
        const val SMALL = "w320dp-h640dp"
        const val LARGE = "w412dp-h915dp"
    }
}
