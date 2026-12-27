package com.antonchuraev.homesearchchecklist.feature.home.presentation.reminder

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.core.common.api.ReminderChannel
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatEndCondition
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.PendingRepeatConfig
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.ReminderDeliveryRowUi
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.ReminderSheetCallbacks
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.ReminderSheetContent
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.ReminderSheetState
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.ReminderTab
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale

/**
 * The reminder sheet, every state of `docs/designs/weak-screens-2026-12-26/SPEC.md` §3, drawn inline on
 * the sheet's own colour. The windows are as tall as a phone, so a pinned Save shows as it stands.
 *
 *   ./gradlew :feature:home:recordRoborazziAndroidHostTest --tests "*ReminderSheetScreenshotTest*"
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReminderSheetScreenshotTest(private val window: Window, private val fixture: Fixture) {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val previousLocale = Locale.getDefault()

    @After
    fun restore() {
        Locale.setDefault(previousLocale)
        RuntimeEnvironment.setFontScale(1f)
    }

    enum class Window(val qualifiers: String, val lang: String, val fontScale: Float = 1f, val dark: Boolean = false) {
        En360("w360dp-h780dp-xhdpi", "en"),
        Ru360("w360dp-h780dp-xhdpi", "ru"),

        /** The owner's phone. */
        Ru360Font13("w360dp-h780dp-xhdpi", "ru", fontScale = 1.3f),
        Dark360("w360dp-h780dp-xhdpi", "ru", dark = true),
        Ru320Font13("w320dp-h640dp-xhdpi", "ru", fontScale = 1.3f),
        Ru320Font20("w320dp-h640dp-xhdpi", "ru", fontScale = 2f),

        /** The same narrow window without an end, to see what the scroll hides. */
        Ru320Font20Tall("w320dp-h2400dp-hdpi", "ru", fontScale = 2f),
        Hi412("w412dp-h915dp-xhdpi", "hi"),
        En800("w800dp-h1000dp-hdpi", "en"),
    }

    enum class Fixture(val state: ReminderSheetState, val hour: Int = 14, val more: Boolean = false) {
        OnceEmpty(ReminderSheetState(showFullScreenOption = true, delivery = phone)),
        OnceSet(ReminderSheetState(currentReminder = on(25, 19), showFullScreenOption = true, delivery = phone)),
        OnceOwnDate(ReminderSheetState(currentReminder = on(29, 10), showFullScreenOption = true, delivery = ReminderDeliveryRowUi.Connect)),
        OnceLate(ReminderSheetState(showFullScreenOption = true, delivery = phone), hour = 21),
        RepeatDaily(repeat(PendingRepeatConfig())),
        RepeatWeekdaysSaved(
            repeat(
                PendingRepeatConfig(type = RepeatType.WEEKLY, weekDays = setOf(1, 2, 3, 4, 5), isCustom = true, resetChecks = true),
                saved = ReminderRepeatRule(type = RepeatType.WEEKLY, weekDays = setOf(1, 2, 3, 4, 5), resetChecks = true),
            ),
        ),
        RepeatOther(repeat(PendingRepeatConfig(type = RepeatType.WEEKLY, interval = 2, weekDays = setOf(1, 4), isCustom = true))),
        RepeatOtherNoDay(repeat(PendingRepeatConfig(type = RepeatType.WEEKLY, interval = 2, isCustom = true))),
        More(repeat(PendingRepeatConfig()), more = true),
        MoreEndsOnDate(
            repeat(PendingRepeatConfig(resetChecks = true, endCondition = RepeatEndCondition.UntilDate(on(31, 23)))),
            more = true,
        ),
        Limit(ReminderSheetState(lockedAtLimit = 5)),
        LimitWithDate(ReminderSheetState(lockedAtLimit = 5, currentReminder = on(24, 9))),
    }

    @Test
    fun sheet() {
        RuntimeEnvironment.setQualifiers("${window.lang}-${window.qualifiers}")
        RuntimeEnvironment.setFontScale(window.fontScale)
        // Compose Resources take the language from the JVM default locale, not from the qualifier.
        Locale.setDefault(Locale(window.lang))
        composeRule.setContent {
            AppTheme(darkTheme = window.dark) {
                Box(
                    modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceDim),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Box(
                        modifier = Modifier
                            .widthIn(max = 560.dp)
                            .fillMaxWidth()
                            .testTag(SHEET)
                            .background(AppSurface.modal())
                            .padding(top = 24.dp),
                    ) {
                        ReminderSheetContent(
                            state = fixture.state,
                            callbacks = NoCallbacks,
                            nowMillis = on(25, fixture.hour, 20),
                            initialMoreOpen = fixture.more,
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(SHEET)
            .captureRoboImage("src/androidHostTest/roborazzi/reminder_sheet/${fixture.name}_${window.name}.png")
    }

    companion object {
        private const val SHEET = "sheet"

        private val phone = ReminderDeliveryRowUi.Choice(confirmed = ReminderChannel.Push, saving = null, failed = false)

        /** December 2026; the 25th is a Friday. */
        private fun on(day: Int, hour: Int, minute: Int = 0): Long =
            LocalDateTime.of(2026, 12, day, hour, minute).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

        private fun repeat(config: PendingRepeatConfig, saved: ReminderRepeatRule? = null) = ReminderSheetState(
            activeTab = ReminderTab.REPEAT,
            currentRepeatRule = saved,
            pendingRepeatConfig = config,
            showFullScreenOption = true,
            delivery = phone,
        )

        private val NoCallbacks = ReminderSheetCallbacks(
            onTabSelected = {},
            onPresetSelected = {},
            onCustomDateRequested = {},
            onRemoveReminder = {},
            onSmartPresetSelected = {},
            onRepeatIntervalChanged = {},
            onWeekDayToggled = {},
            onResetChecksToggled = {},
            onRepeatTimeChanged = { _, _ -> },
            onEndConditionClick = {},
            onEndConditionSelected = {},
            onDismissEndCondition = {},
            onSaveRepeat = {},
            onRemoveRepeat = {},
            onAddToCalendar = {},
            onDismiss = {},
        )

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{1}_{0}")
        fun cases(): List<Array<Any>> = buildList {
            Fixture.entries.forEach { add(arrayOf(Window.En360, it)) }
            listOf(Fixture.OnceSet, Fixture.RepeatDaily, Fixture.RepeatOther, Fixture.More, Fixture.Limit)
                .forEach { add(arrayOf(Window.Ru360, it)) }
            listOf(Fixture.OnceSet, Fixture.OnceOwnDate, Fixture.RepeatDaily, Fixture.More)
                .forEach { add(arrayOf(Window.Ru360Font13, it)) }
            listOf(Fixture.OnceSet, Fixture.RepeatOther).forEach { add(arrayOf(Window.Dark360, it)) }
            listOf(Fixture.OnceSet, Fixture.RepeatOther).forEach { add(arrayOf(Window.Ru320Font13, it)) }
            listOf(Fixture.RepeatDaily, Fixture.Limit).forEach { add(arrayOf(Window.Ru320Font20, it)) }
            listOf(Fixture.OnceSet, Fixture.RepeatOther, Fixture.MoreEndsOnDate).forEach { add(arrayOf(Window.Ru320Font20Tall, it)) }
            listOf(Fixture.OnceSet, Fixture.RepeatOther, Fixture.MoreEndsOnDate, Fixture.Limit).forEach { add(arrayOf(Window.Hi412, it)) }
            listOf(Fixture.OnceSet, Fixture.RepeatOther).forEach { add(arrayOf(Window.En800, it)) }
        }
    }
}
