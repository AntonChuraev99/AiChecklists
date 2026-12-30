package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import aichecklists.core.designsystem.generated.resources.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskDensity
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskHeadline
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskMessage
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskOpKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskSnackbar
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileSize
import com.antonchuraev.homesearchchecklist.feature.home.presentation.nexttask.nearestHours
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Instant
import aichecklists.core.designsystem.generated.resources.desk_msg_item_gone
import aichecklists.core.designsystem.generated.resources.due_date_year

// Words and numbers the desk renders. Pure mapping from contract values to `core/designsystem`
// strings — no decisions about WHAT to show live here (that is the ViewModel's job).

/** Row unit R of DESIGN_SPEC §1.2 — the only place the three heights live. */
internal fun deskRowUnit(density: DeskDensity): Dp = when (density) {
    DeskDensity.Regular -> 100.dp
    DeskDensity.Large -> 116.dp
    DeskDensity.Huge -> 132.dp
}

/** Gutter between tiles (`SpacingSm`, §1.1). */
internal val DeskGutter: Dp = 8.dp

/** Page padding around the grid (§1.1). */
internal val DeskPagePadding: Dp = 16.dp

/** Medium/Expanded content cap (§1.1). */
internal val DeskMaxContentWidth: Dp = 560.dp

@Composable
internal fun DeskTileSize.label(): String = stringResource(
    when (this) {
        DeskTileSize.Small -> Res.string.desk_size_small
        DeskTileSize.Square -> Res.string.desk_size_square
        DeskTileSize.Wide -> Res.string.desk_size_wide
        DeskTileSize.Large -> Res.string.desk_size_large
    },
)

@Composable
internal fun DeskTileKind.label(): String = stringResource(kindLabelRes())

internal fun DeskTileKind.kindLabelRes(): StringResource = when (this) {
    DeskTileKind.Today -> Res.string.desk_kind_today
    DeskTileKind.NextReminder -> Res.string.desk_kind_next_reminder
    DeskTileKind.Checklist -> Res.string.desk_kind_checklist
    DeskTileKind.Progress -> Res.string.desk_kind_progress
    DeskTileKind.WeekAhead -> Res.string.desk_kind_week
    DeskTileKind.QuickCapture -> Res.string.desk_kind_capture
    DeskTileKind.Projects -> Res.string.desk_kind_projects
    DeskTileKind.AiWidget -> Res.string.desk_ai_place_title
}

internal fun DeskTileKind.galleryDescriptionRes(): StringResource = when (this) {
    DeskTileKind.Today -> Res.string.desk_gallery_desc_today
    DeskTileKind.NextReminder -> Res.string.desk_gallery_desc_next_reminder
    DeskTileKind.Checklist -> Res.string.desk_gallery_desc_checklist
    DeskTileKind.Progress -> Res.string.desk_gallery_desc_progress
    DeskTileKind.WeekAhead -> Res.string.desk_gallery_desc_week
    DeskTileKind.QuickCapture -> Res.string.desk_gallery_desc_capture
    DeskTileKind.Projects -> Res.string.desk_gallery_desc_projects
    // Never shown: the gallery lists DeskTileKind.catalog.
    DeskTileKind.AiWidget -> Res.string.desk_ai_row_line
}

@Composable
internal fun DeskHeadline.text(): String = when (this) {
    is DeskHeadline.ItemsLeft -> pluralStringResource(Res.plurals.desk_headline_left, count, count)
    DeskHeadline.AllDone -> stringResource(Res.string.desk_headline_all_done)
    is DeskHeadline.Tomorrow -> pluralStringResource(Res.plurals.desk_headline_tomorrow, count, count)
    DeskHeadline.NothingPlanned -> stringResource(Res.string.desk_headline_nothing)
}

/** The year [date] has to say when seen on [today]: null for the current one. */
internal fun yearToShow(date: LocalDate, today: LocalDate): Int? = date.year.takeIf { it != today.year }

/** "Thu, Nov 27" — order of the date parts comes from the translation (`due_date`). [today] as in [deskShortDate]. */
@Composable
internal fun deskHeaderDate(epochDay: Long, today: Long): String {
    val date = LocalDate.fromEpochDays(epochDay.toInt())
    return stringResource(
        Res.string.desk_header_date,
        stringResource(weekdayAbbrRes(date.dayOfWeek.isoDayNumber)),
        deskShortDate(date, today),
    )
}

/** "Nov 25" / "25 нояб."; "Nov 25, 2027" when the year is not the one of [today] (an epoch day). */
@Composable
internal fun deskShortDate(date: LocalDate, today: Long): String {
    val day = deskMonthDay(date)
    val year = yearToShow(date, LocalDate.fromEpochDays(today.toInt()))
    return if (year == null) day else stringResource(Res.string.due_date_year, day, year.toString())
}

/** "Dec, 2028" for a narrow box that cannot hold the whole date of another year; null in the current one. */
@Composable
internal fun deskMonthYear(date: LocalDate, today: Long): String? {
    val year = yearToShow(date, LocalDate.fromEpochDays(today.toInt())) ?: return null
    return stringResource(Res.string.due_date_year, stringResource(monthAbbrRes(date.month.number)), year.toString())
}

/** "Nov 25" without a year: the ends of a week range, which its neighbours place in time. */
@Composable
private fun deskMonthDay(date: LocalDate): String = stringResource(
    Res.string.due_date,
    stringResource(monthAbbrRes(date.month.number)),
    date.day.toString(),
)

/** "Dec 21 – 27", or "Dec 28 – Jan 3" over the end of a month. */
@Composable
internal fun deskDateRange(from: LocalDate, to: LocalDate): String = if (from.month == to.month) {
    stringResource(Res.string.desk_range_same_month, stringResource(monthAbbrRes(from.month.number)), from.day, to.day)
} else {
    stringResource(Res.string.desk_range_two_months, deskMonthDay(from), deskMonthDay(to))
}

internal fun epochDayOfMillis(millis: Long, timeZone: TimeZone): Long =
    Instant.fromEpochMilliseconds(millis).toLocalDateTime(timeZone).date.toEpochDays().toLong()

/**
 * 24h "09:00", zero-padded — the project convention (no 12h toggle; see `DueLabelFormatter`). The
 * design frames show "10:30 AM"; the app keeps one clock format everywhere.
 */
internal fun deskTimeOfDay(millis: Long, timeZone: TimeZone): String {
    val t = Instant.fromEpochMilliseconds(millis).toLocalDateTime(timeZone)
    return "${t.hour.toString().padStart(2, '0')}:${t.minute.toString().padStart(2, '0')}"
}

/** The repeat word next to a reminder's countdown: "Every month". `null` for a one-shot. */
@Composable
internal fun ReminderRepeatRule.shortLabel(): String {
    if (interval > 1) {
        return when (type) {
            RepeatType.DAILY -> pluralStringResource(Res.plurals.reminder_repeat_summary_every_n_days, interval, interval)
            RepeatType.WEEKLY -> pluralStringResource(Res.plurals.reminder_repeat_summary_every_n_weeks, interval, interval)
            RepeatType.MONTHLY -> pluralStringResource(Res.plurals.reminder_repeat_summary_every_n_months, interval, interval)
            RepeatType.YEARLY -> pluralStringResource(Res.plurals.reminder_repeat_summary_every_n_years, interval, interval)
        }
    }
    return stringResource(
        when (type) {
            RepeatType.DAILY -> Res.string.desk_repeat_daily
            RepeatType.WEEKLY -> Res.string.desk_repeat_weekly
            RepeatType.MONTHLY -> Res.string.desk_repeat_monthly
            RepeatType.YEARLY -> Res.string.desk_repeat_yearly
        },
    )
}

/**
 * When a reminder is, relative to now: "in 25 min", "in 3 hours", "now", "tomorrow", "Fri", "Dec 3".
 * Missed is not decided here — [com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskReminder.missed]
 * is the ViewModel's call.
 */
@Composable
internal fun deskReminderWhen(dueAtMillis: Long, nowMillis: Long, timeZone: TimeZone): String {
    val today = epochDayOfMillis(nowMillis, timeZone)
    val dueDay = epochDayOfMillis(dueAtMillis, timeZone)
    val minutes = ((dueAtMillis - nowMillis) / MILLIS_PER_MINUTE).toInt()
    return when {
        dueDay == today && minutes <= 0 -> stringResource(Res.string.desk_reminder_now)
        dueDay == today && minutes < MINUTES_PER_HOUR ->
            pluralStringResource(Res.plurals.desk_reminder_in_min, minutes, minutes)
        dueDay == today -> {
            val hours = nearestHours(minutes)
            pluralStringResource(Res.plurals.desk_reminder_in_hours, hours, hours)
        }
        dueDay == today + 1 -> stringResource(Res.string.desk_reminder_tomorrow)
        dueDay - today in 2..WEEKDAY_HORIZON_DAYS -> {
            val date = LocalDate.fromEpochDays(dueDay.toInt())
            stringResource(weekdayAbbrRes(date.dayOfWeek.isoDayNumber))
        }
        else -> deskShortDate(LocalDate.fromEpochDays(dueDay.toInt()), today)
    }
}

/** Meta of an overdue row on [today]: "Yesterday", or the original date ("Nov 25"). */
@Composable
internal fun deskOverdueMeta(dueAtMillis: Long, today: Long, timeZone: TimeZone): String {
    val dueDay = epochDayOfMillis(dueAtMillis, timeZone)
    return if (dueDay == today - 1) {
        stringResource(Res.string.desk_today_yesterday)
    } else {
        deskShortDate(LocalDate.fromEpochDays(dueDay.toInt()), today)
    }
}

/** The snackbar line for one op (FEATURE_SPEC §7). [DeskSnackbar.subject] is a tile or item name. */
@Composable
internal fun DeskSnackbar.message(): String {
    val s = subject
    return when (kind) {
        DeskOpKind.Add, DeskOpKind.AddPreset, DeskOpKind.AiAdd ->
            if (s != null) stringResource(Res.string.desk_snack_added, s) else stringResource(Res.string.desk_snack_added_generic)
        DeskOpKind.Remove ->
            if (s != null) stringResource(Res.string.desk_snack_removed, s) else stringResource(Res.string.desk_snack_removed_generic)
        DeskOpKind.Resize ->
            if (s != null) stringResource(Res.string.desk_snack_resized, s) else stringResource(Res.string.desk_snack_resized_generic)
        DeskOpKind.AiChange ->
            if (s != null) stringResource(Res.string.desk_snack_changed, s) else stringResource(Res.string.desk_snack_changed_generic)
        DeskOpKind.Move -> stringResource(Res.string.desk_snack_moved)
        DeskOpKind.ResetToDefault -> stringResource(Res.string.desk_snack_reset)
        DeskOpKind.ItemAdded ->
            if (s != null) stringResource(Res.string.desk_snack_item_added_with, s) else stringResource(Res.string.desk_snack_item_added)
        DeskOpKind.RestoredFromAccount -> stringResource(Res.string.desk_snack_restored)
    }
}

/**
 * The string for a one-shot [DeskMessage]. The Route (step 4) shows it in the snackbar host; it lives
 * here so the side-effect handler and the screen read one table.
 */
fun DeskMessage.stringRes(): StringResource = when (this) {
    DeskMessage.SaveFailed -> Res.string.desk_msg_save_failed
    DeskMessage.ItemUpdateFailed -> Res.string.desk_msg_item_update_failed
    DeskMessage.LayoutReset -> Res.string.desk_snack_reset
    DeskMessage.PinnedToHomeScreen -> Res.string.desk_msg_pinned
    DeskMessage.ExportFailed -> Res.string.desk_msg_export_failed
    DeskMessage.HomeFull -> Res.string.desk_msg_home_full
    DeskMessage.UpdatedFromAnotherDevice -> Res.string.desk_msg_updated_elsewhere
    DeskMessage.ExampleCreateFailed -> Res.string.desk_msg_example_failed
    DeskMessage.ItemGone -> Res.string.desk_msg_item_gone
}

internal fun weekdayAbbrRes(isoDay: Int): StringResource = when (isoDay) {
    1 -> Res.string.reminder_weekday_abbr_mon
    2 -> Res.string.reminder_weekday_abbr_tue
    3 -> Res.string.reminder_weekday_abbr_wed
    4 -> Res.string.reminder_weekday_abbr_thu
    5 -> Res.string.reminder_weekday_abbr_fri
    6 -> Res.string.reminder_weekday_abbr_sat
    else -> Res.string.reminder_weekday_abbr_sun
}

internal fun monthAbbrRes(month: Int): StringResource = when (month) {
    1 -> Res.string.month_abbr_jan
    2 -> Res.string.month_abbr_feb
    3 -> Res.string.month_abbr_mar
    4 -> Res.string.month_abbr_apr
    5 -> Res.string.month_abbr_may
    6 -> Res.string.month_abbr_jun
    7 -> Res.string.month_abbr_jul
    8 -> Res.string.month_abbr_aug
    9 -> Res.string.month_abbr_sep
    10 -> Res.string.month_abbr_oct
    11 -> Res.string.month_abbr_nov
    else -> Res.string.month_abbr_dec
}

private const val MILLIS_PER_MINUTE = 60_000L
private const val MINUTES_PER_HOUR = 60
private const val WEEKDAY_HORIZON_DAYS = 6L
