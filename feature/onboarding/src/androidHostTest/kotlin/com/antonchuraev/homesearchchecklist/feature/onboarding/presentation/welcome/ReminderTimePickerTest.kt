package com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.ReminderTimePicker
import com.github.takahirom.roborazzi.captureScreenRoboImage
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** "Other time" of the question, here and on Home: a time that has passed is said in words, not by a grey button. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-w360dp-h800dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReminderTimePickerTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun openToday(hour: Int, minute: Int) {
        val now = LocalDateTime(2026, 12, 25, hour, minute).toInstant(TimeZone.currentSystemDefault())
        compose.setContent { AppTheme { ReminderTimePicker(onPicked = { true }, onDismiss = {}, now = { now }) } }
        compose.onNodeWithText("Next").performClick()
        compose.waitForIdle()
    }

    @Test
    fun aTimeThatHasPassed_isSaid() {
        // The wheel opens on the last hour of the day, 23:00.
        openToday(23, 30)
        compose.onNodeWithText("Pick a time in the future.").assertIsDisplayed()
        compose.onNodeWithText("OK").assertIsNotEnabled()
        captureScreenRoboImage("build/time-picker/past.png")
    }

    @Test
    fun aTimeAhead_hasNothingToSay() {
        openToday(14, 30)
        compose.onNodeWithText("Pick a time in the future.").assertDoesNotExist()
        compose.onNodeWithText("OK").assertIsEnabled()
    }
}
