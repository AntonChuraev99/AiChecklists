package com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder

import aichecklists.core.designsystem.generated.resources.*
import aichecklists.core.designsystem.generated.resources.Res
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.core.common.api.currentTimeMillis
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButton
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButtonText
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppPageTabRow
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppSwitch
import com.antonchuraev.homesearchchecklist.desingsystem.components.GroupPosition
import com.antonchuraev.homesearchchecklist.desingsystem.components.PageTab
import com.antonchuraev.homesearchchecklist.desingsystem.components.PlatformBackHandler
import com.antonchuraev.homesearchchecklist.desingsystem.components.groupEdgePadding
import com.antonchuraev.homesearchchecklist.desingsystem.components.groupSegment
import com.antonchuraev.homesearchchecklist.desingsystem.containers.AdaptiveSheetOrDialog
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import kotlinx.coroutines.delay
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Instant

/** Where the title and the tabs start: 4dp inside the edge of the group under them. */
private val TitleInset = 20.dp

private const val MINUTE_MILLIS = 60_000L

/**
 * The one reminder sheet: a list, a task, a task being written and a list being created all open it.
 * Two tabs, Once (every row says when it rings, a tap saves) and Repeat; the rare settings of a repeat
 * stand on the second page of the same sheet, "More".
 *
 * Remove rows show only when there is something to remove. Permission handling is NOT included — each
 * caller resolves permission before opening.
 *
 * @param covered another sheet raised from this one is up: the window goes and comes back on the same page.
 *   Leaving the call out instead would start it over.
 */
@Composable
fun ReminderSheet(
    state: ReminderSheetState,
    callbacks: ReminderSheetCallbacks,
    covered: Boolean = false,
) {
    val pages = rememberSaveableStateHolder()
    if (covered) return
    // Save stays in sight; what is above it scrolls.
    AdaptiveSheetOrDialog(onDismiss = callbacks.onDismiss, scrollable = false) {
        pages.SaveableStateProvider("reminder") {
            ReminderSheetContent(state = state, callbacks = callbacks)
        }
    }
}

/**
 * The body of [ReminderSheet] without its window. Public only so screenshot tests in other modules can
 * render it inline (a sheet window captures unreliably under Robolectric); production code calls
 * [ReminderSheet].
 *
 * @param initialDeliveryExpanded the "Arrives on…" options open on the first frame. Production always
 *   starts collapsed.
 * @param nowMillis the clock behind every time on the sheet. Drawings pin it.
 * @param initialMoreOpen the first frame is the "More" page. For drawings, like the one above.
 */
@Composable
fun ReminderSheetContent(
    state: ReminderSheetState,
    callbacks: ReminderSheetCallbacks,
    initialDeliveryExpanded: Boolean = false,
    nowMillis: Long = rememberMinuteClock(),
    initialMoreOpen: Boolean = false,
) {
    val timeZone = remember { TimeZone.currentSystemDefault() }
    // Hoisted to the sheet body so switching tabs and pages keeps them; both start over on every open.
    var deliveryExpanded by rememberSaveable { mutableStateOf(initialDeliveryExpanded) }
    var moreOpen by rememberSaveable { mutableStateOf(initialMoreOpen) }

    SeedRepeatDefault(state, callbacks)

    val extras = ReminderExtras(
        fullScreen = state.fullScreenEnabled.takeIf { state.showFullScreenOption },
        onFullScreenToggled = callbacks.onFullScreenToggled,
        onAddToCalendar = callbacks.onAddToCalendar,
        delivery = {
            state.delivery?.let { row ->
                ReminderDeliveryRow(
                    row = row,
                    expanded = deliveryExpanded,
                    onExpandedChange = { expanded ->
                        deliveryExpanded = expanded
                        callbacks.delivery.onExpandedChange(expanded)
                    },
                    callbacks = callbacks.delivery,
                )
            }
        },
    )
    val header: @Composable () -> Unit = {
        SheetTitle(nowLine = nowText(state, nowMillis, timeZone))
        AppPageTabRow(
            pages = listOf(
                PageTab(stringResource(Res.string.reminder_tab_once)),
                PageTab(stringResource(Res.string.reminder_tab_repeat)),
            ),
            selectedIndex = state.activeTab.ordinal,
            onSelect = { callbacks.onTabSelected(ReminderTab.entries[it]) },
            contentPadding = PaddingValues(horizontal = TitleInset),
            modifier = Modifier.testTag("reminder_sheet_tabs"),
        )
        Spacer(modifier = Modifier.height(AppDimens.SpacingMd))
    }

    when {
        state.lockedAtLimit != null -> LockedPage(state.lockedAtLimit, state, callbacks)
        state.activeTab == ReminderTab.ONCE -> OncePage(state, callbacks, nowMillis, timeZone, header, extras)
        moreOpen -> {
            PlatformBackHandler(enabled = true) { moreOpen = false }
            RepeatMorePage(
                config = state.pendingRepeatConfig ?: PendingRepeatConfig(),
                showCountDialog = state.showEndConditionPicker,
                callbacks = callbacks,
                nowMillis = nowMillis,
                timeZone = timeZone,
                extras = extras,
                onBack = { moreOpen = false },
            )
        }
        else -> RepeatPage(
            config = state.pendingRepeatConfig ?: PendingRepeatConfig(),
            saved = state.currentRepeatRule,
            callbacks = callbacks,
            nowMillis = nowMillis,
            timeZone = timeZone,
            header = header,
            onMoreClick = { moreOpen = true },
        )
    }
}

/** What stands under the group on Once and on the "More" page of Repeat. Null / empty = no such row. */
internal class ReminderExtras(
    val fullScreen: Boolean?,
    val onFullScreenToggled: (Boolean) -> Unit,
    val onAddToCalendar: (() -> Unit)?,
    val delivery: @Composable () -> Unit,
)

/**
 * "Every day" is ticked before anyone touches it, so it has to be savable. The task sheet of a list opens
 * the Repeat tab with no config for a task without a series, and Save did nothing there. A stored rule is
 * left to the host, which seeds it itself, possibly a moment later.
 */
@Composable
private fun SeedRepeatDefault(state: ReminderSheetState, callbacks: ReminderSheetCallbacks) {
    val untouched = state.activeTab == ReminderTab.REPEAT && state.pendingRepeatConfig == null &&
        state.currentRepeatRule == null && !state.isLocked
    LaunchedEffect(untouched) {
        if (untouched) callbacks.onSmartPresetSelected(PendingRepeatConfig())
    }
}

/** The time now, moved on every minute: a sheet left open must not offer an hour that has passed. */
@Composable
private fun rememberMinuteClock(): Long {
    var now by remember { mutableLongStateOf(currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(MINUTE_MILLIS - currentTimeMillis() % MINUTE_MILLIS)
            now = currentTimeMillis()
        }
    }
    return now
}

/** What is stored: the date or the rule of the open tab, else of the other one. Null = nothing is set. */
@Composable
private fun nowText(state: ReminderSheetState, nowMillis: Long, timeZone: TimeZone): String? {
    val rule = state.currentRepeatRule
    val savedConfig = state.pendingRepeatConfig?.takeIf { it.toRule() == rule }
    // The rule carries no time of its own; the config does while it is still the stored one.
    var savedTime by rememberSaveable(rule) { mutableStateOf<String?>(null) }
    if (savedTime == null && savedConfig != null) savedTime = clockTime(savedConfig.timeHour, savedConfig.timeMinute)

    val date = state.currentReminder?.let { reminderWhenText(it, nowMillis, timeZone) }
    val repeat = rule?.let {
        val label = fullRepeatLabel(PendingRepeatConfig(it.type, it.interval, it.weekDays.orEmpty()))
        savedTime?.let { time -> stringResource(Res.string.due_absolute_date_time, label, time) } ?: label
    }
    return if (state.activeTab == ReminderTab.ONCE) date ?: repeat else repeat ?: date
}

// ─── Page frame ───────────────────────────────────────────────────

/** The page scrolls, [pinned] does not. */
@Composable
internal fun SheetPage(
    pinned: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding().imePadding()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(bottom = if (pinned == null) AppDimens.SpacingLg else AppDimens.SpacingSm),
            content = content,
        )
        if (pinned != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppDimens.ScreenPaddingHorizontal)
                    .padding(top = AppDimens.SpacingXs, bottom = AppDimens.SpacingLg),
                content = pinned,
            )
        }
    }
}

/** The light card the main choice stands on. */
@Composable
internal fun ReminderGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier = modifier
        .padding(horizontal = AppDimens.ScreenPaddingHorizontal)
        .fillMaxWidth()
        .groupSegment(GroupPosition.Single)
        .groupEdgePadding(GroupPosition.Single),
    content = content,
)

/** Rows under the group: on the sheet itself, their words in line with the words of the group. */
@Composable
internal fun PlainRows(content: @Composable ColumnScope.() -> Unit) = Column(
    modifier = Modifier.fillMaxWidth().padding(horizontal = AppDimens.ScreenPaddingHorizontal).padding(top = AppDimens.SpacingSm),
    content = content,
)

@Composable
private fun SheetTitle(nowLine: String?) = Column(modifier = Modifier.fillMaxWidth().padding(horizontal = TitleInset)) {
    Text(
        text = stringResource(Res.string.reminder_full_screen_label),
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.semantics { heading() },
    )
    if (nowLine != null) {
        Text(
            text = stringResource(Res.string.reminder_now, nowLine),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("reminder_sheet_now"),
        )
    }
}

/** Title of the second page: the arrow goes back to Repeat, the sheet stays open. */
@Composable
internal fun SubPageTitle(title: String, onBack: () -> Unit) = Row(
    modifier = Modifier.fillMaxWidth().padding(horizontal = AppDimens.SpacingSm),
    verticalAlignment = Alignment.CenterVertically,
) {
    IconButton(onClick = onBack, modifier = Modifier.testTag("reminder_sheet_more_back")) {
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
            contentDescription = stringResource(Res.string.back),
            tint = MaterialTheme.colorScheme.onSurface,
        )
    }
    Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.weight(1f).padding(start = AppDimens.SpacingXs).semantics { heading() },
    )
}

// ─── Once ─────────────────────────────────────────────────────────

@Composable
private fun OncePage(
    state: ReminderSheetState,
    callbacks: ReminderSheetCallbacks,
    nowMillis: Long,
    timeZone: TimeZone,
    header: @Composable () -> Unit,
    extras: ReminderExtras,
) = SheetPage {
    val choices = remember(nowMillis, timeZone) { onceChoices(nowMillis, timeZone) }
    val chosen = choices.chosenFor(state.currentReminder)
    header()
    ReminderGroup {
        choices.forEach { choice ->
            OnceRow(
                title = stringResource(
                    when (choice.option) {
                        OnceOption.InOneHour -> Res.string.reminder_in_one_hour
                        OnceOption.Tonight -> Res.string.reminder_tonight
                        OnceOption.TomorrowMorning -> Res.string.reminder_tomorrow_morning
                        OnceOption.TomorrowEvening -> Res.string.reminder_tomorrow_evening
                    },
                ),
                time = clockTime(choice.at, timeZone),
                chosen = choice.option == chosen,
                onClick = { callbacks.onPresetSelected(choice.at) },
                tag = "reminder_sheet_once_${choice.option.name.lowercase()}",
            )
        }
        val ownDate = state.currentReminder?.takeIf { chosen == null }
        ReminderRow(
            title = stringResource(Res.string.reminder_pick_date_time),
            supporting = ownDate?.let { reminderWhenText(it, nowMillis, timeZone) },
            supportingColor = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .testTag("reminder_sheet_once_pick")
                .clickable(role = Role.Button, onClick = callbacks.onCustomDateRequested)
                .semantics { selected = ownDate != null },
            trailing = {
                if (ownDate != null) FirstLine { ChosenTick() }
                FirstLine { RowChevron() }
            },
        )
    }
    PlainRows {
        ExtraRows(extras)
        if (state.currentReminder != null) {
            RemoveRow(stringResource(Res.string.reminder_remove), callbacks.onRemoveReminder)
        }
    }
}

/** A moment to ring: a tap saves it. The time never wraps, the name does. */
@Composable
private fun OnceRow(title: String, time: String, chosen: Boolean, onClick: () -> Unit, tag: String) = ReminderRow(
    title = title,
    modifier = Modifier
        .testTag(tag)
        .clickable(role = Role.Button, onClick = onClick)
        .semantics { selected = chosen },
    trailing = {
        if (chosen) FirstLine { ChosenTick() }
        FirstLine {
            Text(
                text = time,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (chosen) FontWeight.Bold else null,
                color = if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
            )
        }
    },
)

/** Not a round tick box: these rows act, nothing here is waiting to be ticked. */
@Composable
private fun ChosenTick() = Icon(
    imageVector = Icons.Outlined.Check,
    contentDescription = null,
    tint = MaterialTheme.colorScheme.primary,
    modifier = Modifier.size(20.dp),
)

// ─── Rows of both tabs ────────────────────────────────────────────

/**
 * Opens the system page of precise alarms. Null (nearly always) = reminders ring on time, or the person has not been
 * asked yet: the sheet has no such row.
 */
val LocalLateReminderSettings = compositionLocalOf<(() -> Unit)?> { null }

/** Full screen, Google Calendar, where it arrives, "may be late". */
@Composable
internal fun ExtraRows(extras: ReminderExtras) {
    if (extras.fullScreen != null) {
        SwitchRow(
            title = stringResource(Res.string.reminder_fullscreen_toggle),
            supporting = stringResource(Res.string.reminder_fullscreen_toggle_desc),
            checked = extras.fullScreen,
            onToggle = extras.onFullScreenToggled,
            tag = "reminder_sheet_full_screen",
            glyph = Icons.Outlined.Fullscreen,
        )
    }
    if (extras.onAddToCalendar != null) {
        ReminderRow(
            title = stringResource(Res.string.add_to_google_calendar),
            icon = Icons.Outlined.CalendarMonth,
            modifier = Modifier
                .testTag("reminder_sheet_calendar")
                .clickable(role = Role.Button, onClick = extras.onAddToCalendar),
        )
    }
    extras.delivery()
    LocalLateReminderSettings.current?.let { openSettings ->
        ReminderRow(
            title = stringResource(Res.string.reminder_may_be_late),
            titleColor = MaterialTheme.colorScheme.onSurfaceVariant,
            icon = Icons.Outlined.Schedule,
            modifier = Modifier.testTag("reminder_sheet_may_be_late").clickable(role = Role.Button, onClick = openSettings),
            trailing = { FirstLine { RowChevron() } },
        )
    }
}

/** The whole row is the switch: the control itself has no handler, or a tap on it would toggle twice. */
@Composable
internal fun SwitchRow(
    title: String,
    checked: Boolean,
    onToggle: (Boolean) -> Unit,
    tag: String,
    supporting: String? = null,
    glyph: ImageVector? = null,
) = ReminderRow(
    title = title,
    supporting = supporting,
    icon = glyph,
    modifier = Modifier
        .testTag(tag)
        .toggleable(value = checked, role = Role.Switch, onValueChange = onToggle),
    trailing = {
        AppSwitch(checked = checked, onCheckedChange = null, modifier = Modifier.align(Alignment.CenterVertically))
    },
)

@Composable
internal fun RemoveRow(title: String, onClick: () -> Unit) = ReminderRow(
    title = title,
    titleColor = MaterialTheme.colorScheme.error,
    icon = Icons.Outlined.Delete,
    modifier = Modifier.testTag("reminder_sheet_remove").clickable(role = Role.Button, onClick = onClick),
)

// ─── Free limit ───────────────────────────────────────────────────

/** The free way out first, then Pro. */
@Composable
private fun LockedPage(freeLimit: Int, state: ReminderSheetState, callbacks: ReminderSheetCallbacks) = SheetPage {
    SheetTitle(nowLine = null)
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = TitleInset).padding(top = AppDimens.SpacingSm)) {
        Text(
            text = pluralStringResource(Res.plurals.reminder_limit_message, freeLimit, freeLimit),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = stringResource(Res.string.reminder_limit_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = AppDimens.SpacingXs),
        )
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppDimens.ScreenPaddingHorizontal)
            .padding(top = AppDimens.SpacingXl),
    ) {
        AppButton(
            text = stringResource(Res.string.reminder_paywall_locked_cta),
            onClick = callbacks.onUpgradeClick,
            modifier = Modifier.fillMaxWidth().testTag("reminder_sheet_limit_upgrade"),
        )
        AppButtonText(
            text = stringResource(Res.string.reminder_full_screen_dismiss),
            onClick = callbacks.onDismiss,
            modifier = Modifier.fillMaxWidth().padding(top = AppDimens.SpacingXs).testTag("reminder_sheet_limit_close"),
        )
        // A date that already rang and a series that ran out do not lift the limit, but what is stored
        // must stay removable. One row: on a task "Remove reminder" clears the repeat as well.
        if (state.currentReminder != null) {
            RemoveRow(stringResource(Res.string.reminder_remove), callbacks.onRemoveReminder)
        } else if (state.currentRepeatRule != null) {
            RemoveRow(stringResource(Res.string.reminder_remove_repeat), callbacks.onRemoveRepeat)
        }
    }
}

// ─── Utility functions ──────────────────────────────────────────

fun formatReminderDateTime(dateTime: LocalDateTime): String {
    val month = dateTime.month.name.take(3).lowercase()
        .replaceFirstChar { it.uppercase() }
    val day = dateTime.day
    val hour = dateTime.hour.toString().padStart(2, '0')
    val minute = dateTime.minute.toString().padStart(2, '0')
    return "$month $day, $hour:$minute"
}

fun combinePickerResults(datePickerMillis: Long, hour: Int, minute: Int): Long {
    val utcMidnight = Instant.fromEpochMilliseconds(datePickerMillis)
    val localDate = utcMidnight.toLocalDateTime(TimeZone.UTC).date
    val localDateTime = LocalDateTime(localDate, LocalTime(hour, minute))
    return localDateTime.toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds()
}

// ─── Date/Time Picker ─────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReminderDateTimePicker(
    selectedDateMillis: Long?,
    minDateMillis: Long,
    initialHour: Int,
    isTimeInPast: Boolean,
    onDateSelected: (Long) -> Unit,
    onTimeChanged: (Int, Int) -> Unit,
    onTimeSelected: (Int, Int) -> Unit,
    onDismiss: () -> Unit
) {
    if (selectedDateMillis == null) {
        val currentYear = Instant.fromEpochMilliseconds(currentTimeMillis())
            .toLocalDateTime(TimeZone.currentSystemDefault()).year
        val dateState = rememberDatePickerState(
            initialSelectedDateMillis = minDateMillis,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                    return utcTimeMillis >= minDateMillis
                }

                override fun isSelectableYear(year: Int): Boolean {
                    return year >= currentYear
                }
            }
        )
        DatePickerDialog(
            onDismissRequest = onDismiss,
            confirmButton = {
                AppButtonText(
                    text = stringResource(Res.string.reminder_next),
                    onClick = { dateState.selectedDateMillis?.let(onDateSelected) }
                )
            },
            dismissButton = {
                AppButtonText(text = stringResource(Res.string.cancel), onClick = onDismiss)
            }
        ) {
            DatePicker(state = dateState)
        }
    } else {
        val timeState = rememberTimePickerState(initialHour = initialHour, initialMinute = 0)

        LaunchedEffect(timeState.hour, timeState.minute) {
            onTimeChanged(timeState.hour, timeState.minute)
        }

        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(Res.string.reminder_select_time)) },
            text = { TimePicker(state = timeState) },
            confirmButton = {
                AppButtonText(
                    text = stringResource(Res.string.ok),
                    onClick = { onTimeSelected(timeState.hour, timeState.minute) },
                    enabled = !isTimeInPast
                )
            },
            dismissButton = {
                AppButtonText(text = stringResource(Res.string.cancel), onClick = onDismiss)
            },
            containerColor = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.large
        )
    }
}
