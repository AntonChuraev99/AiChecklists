package com.antonchuraev.homesearchchecklist.notification

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/**
 * The full-screen reminder and its buttons.
 *
 *   ./gradlew :composeApp:recordRoborazziAndroidHostTest --tests "*FullScreenReminderScreenshotTest*"
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
internal class FullScreenReminderScreenshotTest(private val shot: Shot) {

    internal data class Shot(
        val name: String,
        val kind: ReminderKind = ReminderKind.Task,
        val title: String = "Call Mum",
        val text: String = "Inbox",
        val screen: String = "w360dp-h800dp-xxhdpi",
        val font: Float = 1f,
        val dark: Boolean = false,
    ) {
        override fun toString() = name
    }

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @OptIn(ExperimentalRoborazziApi::class)
    @Test
    fun reminder() {
        RuntimeEnvironment.setQualifiers(shot.screen)
        RuntimeEnvironment.setFontScale(shot.font)
        // Compose Resources resolve the language from the JVM default locale, not the qualifier.
        val previous = Locale.getDefault()
        Locale.setDefault(Locale(shot.screen.substringBefore('-').takeIf { it.length == 2 } ?: "en"))
        try {
            composeTestRule.setContent {
                AppTheme(darkTheme = shot.dark) {
                    FullScreenReminderContent(
                        title = shot.title,
                        text = shot.text,
                        actions = reminderActions(shot.kind, canMove = true),
                        onAction = {},
                        onOpen = {},
                        onDismiss = {},
                    )
                }
            }
            composeTestRule.waitForIdle()
            captureScreenRoboImage("src/androidHostTest/roborazzi/full_screen_reminder/${shot.name}.png")
        } finally {
            Locale.setDefault(previous)
        }
    }

    companion object {
        private const val LONG = "Позвонить в поликлинику и перенести приём у стоматолога на следующую неделю"

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun shots() = listOf(
            Shot("task_360_light"),
            Shot("task_360_dark", dark = true),
            Shot("task_ru_360_fs1.5_light", title = LONG, text = "Входящие", screen = "ru-w360dp-h800dp-xxhdpi", font = 1.5f),
            Shot("task_ru_360_fs2.0_dark", title = "Позвонить маме", text = "Входящие", screen = "ru-w360dp-h800dp-xxhdpi", font = 2f, dark = true),
            Shot("repeating_ru_320_fs2.0_light", ReminderKind.RepeatingTask, LONG, "Входящие · каждую субботу", "ru-w320dp-h640dp-xxhdpi", 2f),
            Shot("list_360_light", ReminderKind.List, "Weekend trip packing", "6 of 10 left"),
            Shot("task_hi_360_light", title = "माँ को फ़ोन", text = "इनबॉक्स", screen = "hi-w360dp-h800dp-xxhdpi"),
            Shot("task_landscape_light", screen = "w800dp-h360dp-land-xxhdpi"),
        )
    }
}
