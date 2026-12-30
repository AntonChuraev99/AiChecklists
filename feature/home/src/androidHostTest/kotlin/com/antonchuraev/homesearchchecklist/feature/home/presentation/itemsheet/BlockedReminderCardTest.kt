package com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.AttachmentOpener
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.NoOpAppLogger
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.NotificationPermissionAction
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureScreenRoboImage
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/** The task card never promises a reminder the phone will not show; frames in `build/blocked-reminder`. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BlockedReminderCardTest {

    @get:Rule
    val rule = createEmptyComposeRule()

    private val defaultLocale = Locale.getDefault()

    private val timed = ChecklistFillItem(text = "Вызвать сантехника", checked = false)
        .withReminderAt(NOW + 7 * 3_600_000L)

    @Before
    fun setUp() {
        stopKoin()
        startKoin {
            modules(module {
                single<AppLogger> { NoOpAppLogger }
                single { AttachmentOpener() }
            })
        }
        Locale.setDefault(Locale.forLanguageTag("ru"))
        RuntimeEnvironment.setQualifiers("ru-w360dp-h780dp-port-notnight-xhdpi")
    }

    @After
    fun tearDown() {
        Locale.setDefault(defaultLocale)
        RuntimeEnvironment.setFontScale(1f)
        stopKoin()
    }

    @Test
    fun onlyAReminderThatWillRingIsWarnedAbout() {
        val settings = NotificationPermissionAction.Settings
        assertEquals(settings, blockedReminderFix(timed, settings, NOW))
        assertEquals(
            NotificationPermissionAction.SystemDialog,
            blockedReminderFix(timed, NotificationPermissionAction.SystemDialog, NOW),
        )
        assertNull(blockedReminderFix(timed, NotificationPermissionAction.AlreadyEnabled, NOW))
        assertNull("no time, no promise", blockedReminderFix(ChecklistFillItem(text = "a", checked = false), settings, NOW))
        assertNull("done", blockedReminderFix(timed.withChecked(true, NOW), settings, NOW))
        assertNull("muted", blockedReminderFix(timed.withAlarmEnabled(false), settings, NOW))
        assertNull("passed: the card says so already", blockedReminderFix(timed, settings, NOW + 8 * 3_600_000L))
    }

    @Test
    fun card_notificationsOff_saysSoAndOffersToTurnThemOn() {
        notifications(on = false)
        show()
        assertEquals(1, count("task_sheet_reminder_blocked"))
        assertEquals(1, count("task_sheet_reminder_allow"))
        assertEquals("the switch stays", 1, count("task_sheet_alarm"))
        shoot("card_off_ru_360")
    }

    @Test
    fun card_notificationsOff_largeFont() {
        notifications(on = false)
        RuntimeEnvironment.setFontScale(1.5f)
        show()
        assertEquals(1, count("task_sheet_reminder_allow"))
        shoot("card_off_ru_360_font15")
    }

    @Test
    fun card_notificationsOn_saysNothing() {
        notifications(on = true)
        show()
        assertEquals(0, count("task_sheet_reminder_blocked"))
    }

    private fun notifications(on: Boolean) {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        if (on) {
            shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        }
        shadowOf(app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).setNotificationsEnabled(on)
    }

    private fun show() {
        ActivityScenario.launch(ComponentActivity::class.java).onActivity { activity ->
            activity.setContent {
                AppTheme(darkTheme = false) {
                    ItemDetailsSheet(
                        item = timed,
                        onReminderClick = {},
                        onNoteClick = {},
                        onTogglePriority = {},
                        onDelete = {},
                        onDismiss = {},
                        onCheckedChange = {},
                        dueActions = ItemSheetDueActions({}, {}, {}, {}, {}),
                        nowMillis = NOW,
                    )
                }
            }
        }
        rule.waitForIdle()
    }

    private fun count(tag: String) = rule.onAllNodesWithTag(tag).fetchSemanticsNodes().size

    private fun shoot(name: String) = captureScreenRoboImage(
        "build/blocked-reminder/$name.png",
        RoborazziOptions(taskType = RoborazziTaskType.Record),
    )

    private companion object {
        val NOW = LocalDateTime(2026, 12, 25, 12, 5).toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds()
    }
}
