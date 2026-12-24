package com.antonchuraev.homesearchchecklist.aichat

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.notif_banner_title_reminder
import aichecklists.core.designsystem.generated.resources.notif_cta_settings
import aichecklists.core.designsystem.generated.resources.reminder_notification_permission_skip
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.NotificationPermissionLedger
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import org.jetbrains.compose.resources.stringResource
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * The assistant set a reminder, and the user has refused notifications for good: the system shows no
 * dialog any more, so the app itself has to say that the reminder will not ring.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReminderPermissionHostTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val requests = ReminderPermissionRequests()
    private var title = ""
    private var openSettings = ""
    private var notNow = ""

    @Before
    fun setUp() {
        stopKoin()
        startKoin {
            modules(
                module {
                    single { requests }
                    single<AnalyticsTracker> { NoopAnalyticsTracker }
                    single<AppLogger> { NoopAppLogger }
                },
            )
        }
        val notifications = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        shadowOf(notifications).setNotificationsEnabled(false)
        NotificationPermissionLedger.setPermanentlyDenied(app, true)
        composeTestRule.setContent {
            title = stringResource(Res.string.notif_banner_title_reminder)
            openSettings = stringResource(Res.string.notif_cta_settings)
            notNow = stringResource(Res.string.reminder_notification_permission_skip)
            AppTheme(darkTheme = false) { ReminderPermissionHost() }
        }
        composeTestRule.waitForIdle()
    }

    @After
    fun tearDown() {
        stopKoin()
    }

    private fun setAReminder() {
        composeTestRule.runOnIdle { requests.request() }
        composeTestRule.waitForIdle()
    }

    @Test
    fun afterAPermanentRefusal_theUserIsToldAndCanOpenTheSettings() {
        composeTestRule.onNodeWithText(title).assertDoesNotExist()

        setAReminder()

        composeTestRule.onNodeWithText(title).assertIsDisplayed()
        assertNull(shadowOf(app).peekNextStartedActivity(), "nothing may open before the user asks for it")

        composeTestRule.onNodeWithText(openSettings).performClick()
        composeTestRule.waitForIdle()

        assertEquals(Settings.ACTION_APP_NOTIFICATION_SETTINGS, shadowOf(app).nextStartedActivity?.action)
        composeTestRule.onNodeWithText(title).assertDoesNotExist()
    }

    @Test
    fun notNow_closesTheDialog_andTheNextReminderSaysItAgain() {
        setAReminder()
        composeTestRule.onNodeWithText(notNow).performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText(title).assertDoesNotExist()
        assertNull(shadowOf(app).nextStartedActivity)

        setAReminder()
        composeTestRule.onNodeWithText(title).assertIsDisplayed()
    }

    private object NoopAppLogger : AppLogger {
        override fun debug(tag: String, message: String) {}
        override fun info(tag: String, message: String) {}
        override fun warning(tag: String, message: String) {}
        override fun error(tag: String, message: String, throwable: Throwable?) {}
    }

    private object NoopAnalyticsTracker : AnalyticsTracker {
        override fun setUserId(userId: String) {}
        override fun setUserProperties(properties: Map<String, Any>) {}
        override fun screenView(name: String) {}
        override fun event(name: String, params: Map<String, Any>) {}
    }
}
