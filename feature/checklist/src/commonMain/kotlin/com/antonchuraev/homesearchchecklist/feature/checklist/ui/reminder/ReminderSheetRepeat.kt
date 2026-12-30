package com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder

import aichecklists.core.designsystem.generated.resources.*
import aichecklists.core.designsystem.generated.resources.Res
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Tune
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButton
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButtonText
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppRoundCheckbox
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppSectionHeader
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppTextField
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppMotion
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapeTokens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatEndCondition
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private const val DEFAULT_END_COUNT = 10
private const val MAX_END_COUNT = 999

/** Seen size of a chip and of a day circle; the touch area around them is 48dp. */
private val ChipHeight = 40.dp

/** The narrowest a day may get with all seven in one row, else they stand 4 + 3. */
private val DayMinWidth = 42.dp

// ─── First page ───────────────────────────────────────────────────

/** How often, at what time, "More"; under them the first ring and Save, always in sight. */
@Composable
internal fun RepeatPage(
    config: PendingRepeatConfig,
    saved: ReminderRepeatRule?,
    callbacks: ReminderSheetCallbacks,
    nowMillis: Long,
    timeZone: TimeZone,
    header: @Composable () -> Unit,
    onMoreClick: () -> Unit,
) {
    // "Other" opened or edited by hand keeps its place while its numbers spell one of the four rows.
    var otherOpen by rememberSaveable { mutableStateOf(false) }
    val choice = if (otherOpen) RepeatChoice.Other else config.choice()
    val canSave = config.canSave(choice, saved)
    val today = config.weekSeedDay(nowMillis, timeZone)

    SheetPage(
        pinned = {
            if (canSave) {
                Text(
                    text = stringResource(
                        Res.string.reminder_first_one,
                        reminderWhenText(config.firstTriggerAt(nowMillis, timeZone), nowMillis, timeZone),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(bottom = AppDimens.SpacingSm).testTag("reminder_sheet_first"),
                )
            }
            AppButton(
                text = stringResource(Res.string.reminder_repeat_save),
                onClick = callbacks.onSaveRepeat,
                enabled = canSave,
                modifier = Modifier.fillMaxWidth().testTag("reminder_sheet_save"),
            )
        },
    ) {
        header()
        ReminderGroup {
            Column(modifier = Modifier.selectableGroup()) {
                RepeatChoice.entries.forEach { option ->
                    ReminderChoiceRow(
                        title = stringResource(
                            when (option) {
                                RepeatChoice.Daily -> Res.string.reminder_repeat_daily
                                RepeatChoice.Weekdays -> Res.string.reminder_repeat_weekdays
                                RepeatChoice.Weekly -> Res.string.reminder_repeat_weekly
                                RepeatChoice.Monthly -> Res.string.reminder_repeat_monthly
                                RepeatChoice.Other -> Res.string.reminder_repeat_other
                            },
                        ),
                        supporting = if (option == RepeatChoice.Other && choice == option) fullRepeatLabel(config) else null,
                        selected = option == choice,
                        onClick = {
                            // A second tap on the open "Other" changes nothing it holds.
                            if (option != choice) callbacks.onSmartPresetSelected(config.withChoice(option, today))
                            otherOpen = option == RepeatChoice.Other
                        },
                        tag = "reminder_sheet_repeat_${option.name.lowercase()}",
                    )
                }
            }
            val still = LocalReducedMotion.current
            AnimatedVisibility(
                visible = choice == RepeatChoice.Other,
                enter = if (still) {
                    EnterTransition.None
                } else {
                    expandVertically(AppMotion.spatialDefaultTween()) + fadeIn(AppMotion.effectsDefaultTween())
                },
                exit = if (still) {
                    ExitTransition.None
                } else {
                    shrinkVertically(AppMotion.spatialDefaultTween()) + fadeOut(AppMotion.effectsDefaultTween())
                },
            ) {
                OtherRepeat(
                    config = config,
                    onInterval = { otherOpen = true; callbacks.onRepeatIntervalChanged(it) },
                    onUnit = { otherOpen = true; callbacks.onSmartPresetSelected(config.withUnit(it, today)) },
                    onDay = { otherOpen = true; callbacks.onWeekDayToggled(it) },
                )
            }
        }
        PlainRows {
            TimeOfDayRow(config.timeHour, config.timeMinute, callbacks.onRepeatTimeChanged)
            ReminderRow(
                title = stringResource(Res.string.reminder_more),
                icon = Icons.Outlined.Tune,
                supporting = moreSummary(config, nowMillis, timeZone),
                modifier = Modifier.testTag("reminder_sheet_more").clickable(role = Role.Button, onClick = onMoreClick),
                trailing = { FirstLine { RowChevron() } },
            )
            if (saved != null) RemoveRow(stringResource(Res.string.reminder_remove_repeat), callbacks.onRemoveRepeat)
        }
    }
}

@Composable
private fun moreSummary(config: PendingRepeatConfig, nowMillis: Long, timeZone: TimeZone): String = stringResource(
    Res.string.reminder_more_summary,
    // A Russian month ends with a full stop of its own ("29 дек.").
    endText(config.endCondition, nowMillis, timeZone).removeSuffix("."),
    stringResource(if (config.resetChecks) Res.string.reminder_more_summary_reset else Res.string.reminder_more_summary_keep),
)

@Composable
private fun endText(end: RepeatEndCondition, nowMillis: Long, timeZone: TimeZone): String = when (end) {
    RepeatEndCondition.Never -> stringResource(Res.string.reminder_more_summary_never)
    is RepeatEndCondition.UntilDate ->
        stringResource(Res.string.reminder_more_summary_date, reminderDateText(end.dateMillis, nowMillis, timeZone))
    is RepeatEndCondition.AfterCount ->
        pluralStringResource(Res.plurals.reminder_more_summary_count, end.maxCount, end.maxCount)
}

// ─── "Other" ──────────────────────────────────────────────────────

@Composable
private fun OtherRepeat(
    config: PendingRepeatConfig,
    onInterval: (Int) -> Unit,
    onUnit: (RepeatType) -> Unit,
    onDay: (Int) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = AppDimens.SpacingLg).padding(bottom = AppDimens.SpacingSm),
        verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingXs),
    ) {
        IntervalStepper(interval = config.interval, onChange = onInterval)
        FlowRow(
            modifier = Modifier.fillMaxWidth().selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSm),
        ) {
            RepeatType.entries.forEach { unit ->
                val selected = config.type == unit
                Box(
                    modifier = Modifier
                        .testTag("reminder_sheet_unit_${unit.name.lowercase()}")
                        .heightIn(min = AppDimens.MinTouchTarget)
                        .clip(AppShapeTokens.Pill)
                        .selectable(selected = selected, role = Role.RadioButton) {
                            if (!selected) onUnit(unit)
                        }
                        .padding(vertical = AppDimens.SpacingXs),
                    contentAlignment = Alignment.Center,
                ) {
                    Pill(
                        text = pluralStringResource(
                            when (unit) {
                                RepeatType.DAILY -> Res.plurals.reminder_repeat_days
                                RepeatType.WEEKLY -> Res.plurals.reminder_repeat_weeks
                                RepeatType.MONTHLY -> Res.plurals.reminder_repeat_months
                                RepeatType.YEARLY -> Res.plurals.reminder_repeat_years
                            },
                            config.interval,
                        ),
                        highlighted = selected,
                    )
                }
            }
        }
        if (config.type == RepeatType.WEEKLY) WeekDays(config.weekDays, onDay)
    }
}

@Composable
private fun Pill(text: String, highlighted: Boolean = false) = Box(
    modifier = Modifier
        .heightIn(min = ChipHeight)
        .clip(AppShapeTokens.Pill)
        .background(if (highlighted) MaterialTheme.colorScheme.primaryContainer else AppSurface.recessed())
        .padding(horizontal = AppDimens.SpacingMd, vertical = AppDimens.SpacingSm),
    contentAlignment = Alignment.Center,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = if (highlighted) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        softWrap = false,
    )
}

/** Every − 2 +. The number takes the keyboard as well. */
@Composable
private fun IntervalStepper(interval: Int, onChange: (Int) -> Unit) {
    var text by rememberSaveable(interval) { mutableStateOf(interval.toString()) }
    val focus = LocalFocusManager.current
    val line = MaterialTheme.colorScheme.outline
    val every = stringResource(Res.string.reminder_repeat_every)
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = every,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        StepButton(Icons.Outlined.Remove, stringResource(Res.string.reminder_every_less), "less", interval > 1) {
            onChange(interval - 1)
        }
        BasicTextField(
            value = text,
            onValueChange = { typed ->
                text = typed.filter(Char::isDigit).take(2)
                text.toIntOrNull()?.takeIf { it >= 1 }?.let(onChange)
            },
            singleLine = true,
            textStyle = MaterialTheme.typography.titleMedium.copy(
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            ),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
            modifier = Modifier
                .testTag("reminder_sheet_interval")
                .semantics { contentDescription = every }
                .width(48.dp)
                // An emptied field goes back to the number that is in force.
                .onFocusChanged { if (!it.isFocused) text = interval.toString() },
            decorationBox = { field ->
                Box(
                    modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget).drawBehind {
                        val y = size.height - 8.dp.toPx()
                        drawLine(line, Offset(4.dp.toPx(), y), Offset(size.width - 4.dp.toPx(), y), 1.dp.toPx())
                    },
                    contentAlignment = Alignment.Center,
                ) { field() }
            },
        )
        StepButton(Icons.Outlined.Add, stringResource(Res.string.reminder_every_more), "more", interval < MAX_REPEAT_INTERVAL) {
            onChange(interval + 1)
        }
    }
}

@Composable
private fun StepButton(icon: ImageVector, label: String, tag: String, enabled: Boolean, onClick: () -> Unit) =
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.testTag("reminder_sheet_interval_$tag")) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.38f),
        )
    }

/** Seven circles in one row, or 4 + 3 where a finger would not tell them apart. */
@Composable
private fun WeekDays(chosen: Set<Int>, onToggle: (Int) -> Unit) {
    val days = listOf(
        Res.string.reminder_weekday_mon to Res.string.reminder_weekday_abbr_mon,
        Res.string.reminder_weekday_tue to Res.string.reminder_weekday_abbr_tue,
        Res.string.reminder_weekday_wed to Res.string.reminder_weekday_abbr_wed,
        Res.string.reminder_weekday_thu to Res.string.reminder_weekday_abbr_thu,
        Res.string.reminder_weekday_fri to Res.string.reminder_weekday_abbr_fri,
        Res.string.reminder_weekday_sat to Res.string.reminder_weekday_abbr_sat,
        Res.string.reminder_weekday_sun to Res.string.reminder_weekday_abbr_sun,
    )
    Text(
        text = stringResource(Res.string.reminder_repeat_on),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = AppDimens.SpacingXs),
    )
    Layout(
        modifier = Modifier.fillMaxWidth(),
        content = {
            days.forEachIndexed { index, (letter, name) ->
                val day = index + 1
                val on = day in chosen
                // Two days share a letter in every language here, so a screen reader gets the name.
                val spoken = stringResource(name)
                Box(
                    modifier = Modifier
                        .testTag("reminder_sheet_day_$day")
                        .heightIn(min = AppDimens.MinTouchTarget)
                        .toggleable(value = on, role = Role.Checkbox) { onToggle(day) }
                        .semantics { contentDescription = spoken },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(ChipHeight)
                            .clip(CircleShape)
                            .background(if (on) MaterialTheme.colorScheme.primary else AppSurface.recessed()),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(letter),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        },
    ) { measurables, constraints ->
        val perRow = if (constraints.maxWidth / measurables.size >= DayMinWidth.roundToPx()) measurables.size else 4
        val cell = constraints.maxWidth / perRow
        val placeables = measurables.map { it.measure(Constraints(minWidth = cell, maxWidth = cell)) }
        val rowHeight = placeables.maxOf { it.height }
        layout(constraints.maxWidth, rowHeight * ((placeables.size + perRow - 1) / perRow)) {
            placeables.forEachIndexed { i, day -> day.placeRelative(cell * (i % perRow), rowHeight * (i / perRow)) }
        }
    }
}

// ─── Time of day ──────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeOfDayRow(hour: Int, minute: Int, onTimeChanged: (Int, Int) -> Unit) {
    var picking by rememberSaveable { mutableStateOf(false) }
    ReminderRow(
        title = stringResource(Res.string.reminder_repeat_time_label),
        icon = Icons.Outlined.Schedule,
        modifier = Modifier.testTag("reminder_sheet_time").clickable(role = Role.Button) { picking = true },
        // The chip is taller than the line it stands on; it takes the height from the row's own air.
        trailing = { TallOnFirstLine { Pill(clockTime(hour, minute)) } },
    )
    if (!picking) return
    val time = rememberTimePickerState(initialHour = hour, initialMinute = minute)
    AlertDialog(
        onDismissRequest = { picking = false },
        title = { Text(stringResource(Res.string.reminder_select_time)) },
        text = { TimePicker(state = time) },
        confirmButton = {
            AppButtonText(
                text = stringResource(Res.string.ok),
                onClick = {
                    onTimeChanged(time.hour, time.minute)
                    picking = false
                },
            )
        },
        dismissButton = { AppButtonText(text = stringResource(Res.string.cancel), onClick = { picking = false }) },
        containerColor = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.large,
    )
}

/** Centres something taller than the title's line on it without making the row taller. */
@Composable
private fun TallOnFirstLine(content: @Composable () -> Unit) = FirstLine {
    Layout(content = content) { measurables, constraints ->
        val placeable = measurables.single().measure(constraints.copy(minHeight = 0))
        layout(placeable.width, 0) { placeable.place(0, -placeable.height / 2) }
    }
}

// ─── "More" ───────────────────────────────────────────────────────

/** Second page of Repeat: when it ends, what happens to the ticks, how it rings. Everything applies on Save. */
@Composable
internal fun RepeatMorePage(
    config: PendingRepeatConfig,
    showCountDialog: Boolean,
    callbacks: ReminderSheetCallbacks,
    nowMillis: Long,
    timeZone: TimeZone,
    extras: ReminderExtras,
    onBack: () -> Unit,
) {
    var pickingDate by rememberSaveable { mutableStateOf(false) }
    val end = config.endCondition
    SheetPage {
        SubPageTitle(title = stringResource(Res.string.reminder_more), onBack = onBack)
        AppSectionHeader(
            label = stringResource(Res.string.reminder_ends),
            topPadding = AppDimens.SpacingSm,
            // The header brings 16dp of its own.
            modifier = Modifier.padding(horizontal = AppDimens.SpacingXs),
        )
        ReminderGroup(modifier = Modifier.selectableGroup()) {
            ReminderChoiceRow(
                title = stringResource(Res.string.reminder_ends_never),
                selected = end is RepeatEndCondition.Never,
                onClick = { callbacks.onEndConditionSelected(RepeatEndCondition.Never) },
                tag = "reminder_sheet_ends_never",
            )
            EndRow(
                title = stringResource(Res.string.reminder_ends_on_date),
                value = (end as? RepeatEndCondition.UntilDate)?.let { endText(it, nowMillis, timeZone) },
                onClick = { pickingDate = true },
                tag = "reminder_sheet_ends_date",
            )
            EndRow(
                title = stringResource(Res.string.reminder_ends_after_times),
                value = (end as? RepeatEndCondition.AfterCount)?.let { endText(it, nowMillis, timeZone) },
                onClick = callbacks.onEndConditionClick,
                tag = "reminder_sheet_ends_count",
            )
        }
        PlainRows {
            SwitchRow(
                title = stringResource(Res.string.reminder_reset_checks),
                checked = config.resetChecks,
                onToggle = callbacks.onResetChecksToggled,
                tag = "reminder_sheet_reset",
                glyph = Icons.Outlined.RestartAlt,
            )
            ExtraRows(extras)
        }
    }
    if (pickingDate) {
        EndDateDialog(
            current = (end as? RepeatEndCondition.UntilDate)?.dateMillis,
            earliest = config.firstTriggerAt(nowMillis, timeZone),
            timeZone = timeZone,
            onPicked = {
                callbacks.onEndConditionSelected(RepeatEndCondition.UntilDate(it))
                pickingDate = false
            },
            onDismiss = { pickingDate = false },
        )
    }
    if (showCountDialog) {
        EndCountDialog(
            current = (end as? RepeatEndCondition.AfterCount)?.maxCount,
            onPicked = { callbacks.onEndConditionSelected(RepeatEndCondition.AfterCount(it)) },
            onDismiss = callbacks.onDismissEndCondition,
        )
    }
}

/** An end that needs a value: [value] null = not chosen, and the row leads to a dialog. */
@Composable
private fun EndRow(title: String, value: String?, onClick: () -> Unit, tag: String) = ReminderChoiceRow(
    title = title,
    supporting = value,
    selected = value != null,
    onClick = onClick,
    tag = tag,
    trailing = { if (value != null) AppRoundCheckbox(checked = true) else RowChevron() },
)

/** The chosen day still rings. Days before the first ring cannot be chosen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EndDateDialog(current: Long?, earliest: Long, timeZone: TimeZone, onPicked: (Long) -> Unit, onDismiss: () -> Unit) {
    val firstDay = remember(earliest) { pickerDay(earliest, timeZone) }
    val firstYear = remember(earliest) { localDate(earliest, timeZone).year }
    val state = rememberDatePickerState(
        initialSelectedDateMillis = current?.let { pickerDay(it, timeZone) }?.coerceAtLeast(firstDay) ?: firstDay,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis >= firstDay
            override fun isSelectableYear(year: Int): Boolean = year >= firstYear
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            AppButtonText(
                text = stringResource(Res.string.reminder_ends_done),
                onClick = { state.selectedDateMillis?.let { onPicked(endOfPickedDay(it, timeZone)) } },
                enabled = state.selectedDateMillis != null,
            )
        },
        dismissButton = { AppButtonText(text = stringResource(Res.string.cancel), onClick = onDismiss) },
    ) {
        DatePicker(state = state)
    }
}

@Composable
private fun EndCountDialog(current: Int?, onPicked: (Int) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf((current ?: DEFAULT_END_COUNT).toString()) }
    val count = text.toIntOrNull()?.takeIf { it in 1..MAX_END_COUNT }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.reminder_ends_after_times)) },
        text = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMd),
            ) {
                AppTextField(
                    value = text,
                    onValueChange = { typed -> text = typed.filter(Char::isDigit).take(3) },
                    modifier = Modifier.widthIn(max = 96.dp).weight(1f, fill = false).testTag("reminder_sheet_ends_count_field"),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { count?.let(onPicked) }),
                )
                Text(text = stringResource(Res.string.reminder_ends_occurrences), style = MaterialTheme.typography.bodyLarge)
            }
        },
        confirmButton = {
            AppButtonText(
                text = stringResource(Res.string.reminder_ends_done),
                onClick = { count?.let(onPicked) },
                enabled = count != null,
                modifier = Modifier.testTag("reminder_sheet_ends_count_done"),
            )
        },
        dismissButton = { AppButtonText(text = stringResource(Res.string.cancel), onClick = onDismiss) },
    )
}
