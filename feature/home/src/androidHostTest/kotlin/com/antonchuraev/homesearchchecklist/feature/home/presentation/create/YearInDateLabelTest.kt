package com.antonchuraev.homesearchchecklist.feature.home.presentation.create

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.parser.SmartDateParserImpl
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.DueLabelStyle
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.dayPart
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.label
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.resolveDueLabel
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.ReminderSheetCallbacks
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.ReminderSheetContent
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.ReminderSheetState
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.smartadd.resolveChipLabel
import kotlinx.datetime.TimeZone
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale
import kotlin.test.assertEquals

/** A date of another year says its year in every place that draws one; a date of this year never does. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
class YearInDateLabelTest(
    private val language: String,
    private val labels: List<String>,
    private val typed: List<Pair<String, String>>,
    private val onTheSheet: String,
) {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val previous = Locale.getDefault()

    @Before
    fun setLanguage() = Locale.setDefault(Locale.forLanguageTag(language))

    @After
    fun restoreLanguage() = Locale.setDefault(previous)

    private val now = at(2026, 12, 27, 13)

    private fun at(year: Int, month: Int, day: Int, hour: Int): Long =
        LocalDateTime.of(year, month, day, hour, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    @Composable
    private fun label(at: Long, style: DueLabelStyle = DueLabelStyle.Relative): String =
        resolveDueLabel(reminderAt = at, repeatRule = null, nowMillis = now, style = style)?.label().orEmpty()

    @Composable
    private fun day(at: Long): String =
        resolveDueLabel(reminderAt = at, repeatRule = null, nowMillis = now)?.form?.dayPart().orEmpty()

    @Test
    fun theLabelsSayTheYear() {
        var actual = emptyList<String>()
        composeRule.setContent {
            actual = listOf(
                label(at(2027, 12, 22, 9)),
                label(at(2025, 12, 22, 9)),
                label(at(2027, 1, 24, 8), DueLabelStyle.Absolute),
                day(at(2025, 12, 22, 9)),
                // This year: as before.
                label(at(2026, 12, 22, 9)),
            )
        }
        composeRule.waitForIdle()
        assertEquals(labels, actual)
    }

    /** The chip of a typed date, through the parser that reads it. */
    @Test
    fun theTypedDateSaysTheYear() {
        val parser = SmartDateParserImpl(Silent)
        val actual = arrayOfNulls<String>(typed.size)
        composeRule.setContent {
            typed.forEachIndexed { i, (words, _) ->
                actual[i] = parser.parse(words, now, TimeZone.currentSystemDefault())?.let { resolveChipLabel(it.display) }
            }
        }
        composeRule.waitForIdle()
        assertEquals(typed.map { it.second }, actual.toList())
    }

    /** Four weeks ahead, over the New Year. */
    @Test
    fun theReminderSheetSaysTheYear() {
        composeRule.setContent {
            AppTheme(darkTheme = false) {
                ReminderSheetContent(ReminderSheetState(currentReminder = at(2027, 1, 24, 8)), callbacks, nowMillis = now)
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reminder_sheet_now").assertTextContains(onTheSheet, substring = true)
    }

    private val callbacks = ReminderSheetCallbacks(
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
        onDismiss = {},
    )

    private object Silent : AppLogger {
        override fun debug(tag: String, message: String) = Unit
        override fun info(tag: String, message: String) = Unit
        override fun warning(tag: String, message: String) = Unit
        override fun error(tag: String, message: String, throwable: Throwable?) = Unit
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun languages(): List<Array<Any>> = listOf(
            arrayOf(
                "en",
                listOf("Dec 22, 2027", "Overdue Dec 22, 2025", "Jan 24, 2027, 08:00", "Dec 22, 2025", "Overdue Dec 22"),
                listOf("Dec 22, 2027" to "Dec 22, 2027", "January 24" to "Jan 24, 2027", "December 30" to "Dec 30"),
                "Jan 24, 2027",
            ),
            arrayOf(
                "ru",
                listOf("22 дек. 2027", "Просрочено 22 дек. 2025", "24 янв. 2027, 08:00", "22 дек. 2025", "Просрочено 22 дек."),
                listOf("22 декабря 2027" to "22 дек. 2027", "24 января" to "24 янв. 2027", "30 декабря" to "30 дек."),
                "24 янв. 2027",
            ),
            arrayOf(
                "hi",
                listOf("22 दिस 2027", "समय बीता 22 दिस 2025", "24 जन 2027, 08:00", "22 दिस 2025", "समय बीता 22 दिस"),
                listOf("Dec 22, 2027" to "22 दिस 2027"),
                "24 जन 2027",
            ),
        )
    }
}
