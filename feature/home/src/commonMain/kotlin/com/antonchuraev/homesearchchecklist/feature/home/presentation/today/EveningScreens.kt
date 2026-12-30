package com.antonchuraev.homesearchchecklist.feature.home.presentation.today

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.carry_over_failed
import aichecklists.core.designsystem.generated.resources.carry_over_tomorrow
import aichecklists.core.designsystem.generated.resources.evening_close
import aichecklists.core.designsystem.generated.resources.evening_done
import aichecklists.core.designsystem.generated.resources.evening_drop
import aichecklists.core.designsystem.generated.resources.evening_left
import aichecklists.core.designsystem.generated.resources.evening_someday
import aichecklists.core.designsystem.generated.resources.evening_title
import aichecklists.core.designsystem.generated.resources.evening_wrap_hint
import aichecklists.core.designsystem.generated.resources.evening_wrap_title
import aichecklists.core.designsystem.generated.resources.inbox_reminder_permission_denied
import aichecklists.core.designsystem.generated.resources.night_done_today
import aichecklists.core.designsystem.generated.resources.night_dropped
import aichecklists.core.designsystem.generated.resources.night_moved
import aichecklists.core.designsystem.generated.resources.night_summary_failed
import aichecklists.core.designsystem.generated.resources.night_summary_hint
import aichecklists.core.designsystem.generated.resources.night_summary_title
import aichecklists.core.designsystem.generated.resources.night_title
import aichecklists.core.designsystem.generated.resources.night_tomorrow
import aichecklists.core.designsystem.generated.resources.night_tomorrow_empty
import aichecklists.core.designsystem.generated.resources.night_undo_failed
import aichecklists.core.designsystem.generated.resources.night_undone
import aichecklists.core.designsystem.generated.resources.plan_question_line
import aichecklists.core.designsystem.generated.resources.plan_question_on
import aichecklists.core.designsystem.generated.resources.undo
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppSwitch
import com.antonchuraev.homesearchchecklist.desingsystem.components.GroupPosition
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiCloud
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiCloudMood
import com.antonchuraev.homesearchchecklist.desingsystem.components.groupEdgePadding
import com.antonchuraev.homesearchchecklist.desingsystem.components.groupPositionOf
import com.antonchuraev.homesearchchecklist.desingsystem.components.groupSegment
import com.antonchuraev.homesearchchecklist.desingsystem.containers.adaptiveContentWidth
import com.antonchuraev.homesearchchecklist.desingsystem.containers.plateContentWidth
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDensity
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapeTokens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.GistiColors
import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.clockOf
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** "Move what's left · 3 still open": the door to the end of the day, on "My day" after 18:00. */
@Composable
internal fun EveningCard(left: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        shape = AppShapeTokens.Group,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = modifier.fillMaxWidth().testTag(EveningCardTag),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.heightIn(min = 72.dp).padding(horizontal = AppDimens.SpacingLg, vertical = AppDimens.SpacingMd),
        ) {
            GistiCloud(width = 44.dp, mood = GistiCloudMood.Sleep)
            Column(Modifier.weight(1f)) {
                Text(stringResource(Res.string.evening_title), style = MaterialTheme.typography.titleMedium)
                Text(pluralStringResource(Res.plurals.evening_left, left, left), style = MaterialTheme.typography.bodyMedium)
            }
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null)
        }
    }
}

/** The two full-window screens of the evening, over the shell's own bottom bar. */
@Composable
internal fun EveningHost(
    state: EveningState,
    onIntent: (EveningIntent) -> Unit,
    onSummaryToggle: (Boolean) -> Unit,
) {
    val night = state.night
    val wrapUp = state.wrapUp
    if (night != null) {
        FullWindow(GistiColors.inboxSolid, GistiColors.onSolid, onDismiss = { onIntent(EveningIntent.CloseNight) }) {
            NightContent(night, onIntent, onSummaryToggle)
        }
    } else if (wrapUp != null) {
        FullWindow(
            MaterialTheme.colorScheme.background,
            MaterialTheme.colorScheme.onBackground,
            onDismiss = { onIntent(EveningIntent.CloseWrapUp) },
        ) { WrapUpContent(wrapUp, onIntent) }
    }
}

/** A sheet of the full height rather than a Dialog: it is the one that draws under the system bars. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FullWindow(container: Color, content: Color, onDismiss: () -> Unit, body: @Composable () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        sheetMaxWidth = Dp.Unspecified,
        sheetGesturesEnabled = false,
        shape = RectangleShape,
        containerColor = container,
        contentColor = content,
        scrimColor = BottomSheetDefaults.ScrimColor,
        dragHandle = null,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
    ) { body() }
}

/** The `WrapUp` board: everything goes to tomorrow with one button, an exception is chosen on its own row. */
@Composable
internal fun WrapUpContent(state: WrapUpState, onIntent: (EveningIntent) -> Unit) {
    Column(Modifier.fillMaxSize().systemBarsPadding().plateContentWidth()) {
        IconButton(
            onClick = { onIntent(EveningIntent.CloseWrapUp) },
            enabled = !state.saving,
            modifier = Modifier.padding(start = AppDimens.SpacingSm, top = AppDimens.SpacingSm).testTag(WrapUpCloseTag),
        ) {
            Icon(Icons.Outlined.Close, contentDescription = stringResource(Res.string.evening_close))
        }
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = AppDimens.ScreenPaddingHorizontal)
                .testTag(WrapUpListTag),
        ) {
            item(key = "title") { WrapUpTitle() }
            itemsIndexed(state.tasks, key = { _, task -> task.id }) { index, task ->
                ChoiceRow(task, groupPositionOf(index, state.tasks.size), enabled = !state.saving) {
                    onIntent(EveningIntent.Choose(task.id, it))
                }
            }
        }
        Column(Modifier.padding(horizontal = AppDimens.ScreenPaddingHorizontal)) {
            if (state.failed) {
                Text(
                    text = stringResource(Res.string.carry_over_failed),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(start = AppDimens.SpacingXs, top = AppDimens.SpacingSm).semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            PillButton(
                text = stringResource(Res.string.evening_done),
                container = MaterialTheme.colorScheme.primary,
                content = MaterialTheme.colorScheme.onPrimary,
                busy = state.saving,
                onClick = { onIntent(EveningIntent.Finish) },
                modifier = Modifier.padding(top = AppDimens.SpacingSm, bottom = AppDimens.SpacingLg).testTag(WrapUpDoneTag),
            )
        }
    }
}

@Composable
private fun WrapUpTitle() {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Decoration: it leaves before a word of the title has to break.
        val cloudFits = (maxWidth - WrapUpCloudWidth) / LocalDensity.current.fontScale >= WrapUpTitleMinWidth
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMd),
            modifier = Modifier.padding(horizontal = AppDimens.SpacingXs).padding(top = AppDimens.SpacingMd, bottom = AppDimens.SpacingXl),
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(Res.string.evening_wrap_title),
                    style = MaterialTheme.typography.headlineLarge,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    text = stringResource(Res.string.evening_wrap_hint),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = AppDimens.SpacingXs),
                )
            }
            if (cloudFits) GistiCloud(width = WrapUpCloudWidth, mood = GistiCloudMood.Sleep)
        }
    }
}

/** A task and where it goes; a tap on the row opens the three choices. */
@Composable
private fun ChoiceRow(task: EveningTask, position: GroupPosition, enabled: Boolean, onChoose: (EveningChoice) -> Unit) {
    var open by remember { mutableStateOf(false) }
    // Beside large letters the value leaves no room for the name: it goes under it.
    val stacked = LocalDensity.current.fontScale >= 1.5f
    val title = @Composable { modifier: Modifier ->
        Text(
            text = task.info.itemText,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = modifier,
        )
    }
    val value = @Composable {
        Box {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingXs)) {
                Text(stringResource(task.choice.label()), style = MaterialTheme.typography.labelLarge, color = task.choice.color())
                Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = null, tint = task.choice.color(), modifier = Modifier.size(20.dp))
            }
            ChoiceMenu(open, task.choice, onDismiss = { open = false }) { choice ->
                open = false
                onChoose(choice)
            }
        }
    }
    val row = Modifier
        .fillMaxWidth()
        .groupSegment(position)
        .clickable(enabled = enabled, role = Role.DropdownList) { open = true }
        .groupEdgePadding(position)
        .heightIn(min = AppDensity.GroupRowMinHeight)
        .padding(horizontal = AppDensity.GroupRowPaddingHorizontal, vertical = AppDensity.GroupRowPaddingVertical)
    if (stacked) {
        Column(row, verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingXs)) {
            title(Modifier)
            value()
        }
    } else {
        Row(row, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppDensity.GroupRowGap)) {
            title(Modifier.weight(1f))
            value()
        }
    }
}

@Composable
private fun ChoiceMenu(open: Boolean, current: EveningChoice, onDismiss: () -> Unit, onChoose: (EveningChoice) -> Unit) {
    DropdownMenu(expanded = open, onDismissRequest = onDismiss) {
        EveningChoice.entries.forEach { choice ->
            val color = if (choice == EveningChoice.Drop) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
            DropdownMenuItem(
                text = { Text(stringResource(choice.label()), style = MaterialTheme.typography.bodyLarge, color = color) },
                trailingIcon = if (choice == current) {
                    { Icon(Icons.Outlined.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                } else {
                    null
                },
                onClick = { onChoose(choice) },
                modifier = Modifier
                    .heightIn(min = AppDimens.MinTouchTarget)
                    .semantics { selected = choice == current }
                    .testTag(wrapUpChoiceTag(choice)),
            )
        }
    }
}

private fun EveningChoice.label(): StringResource = when (this) {
    EveningChoice.Tomorrow -> Res.string.carry_over_tomorrow
    EveningChoice.Someday -> Res.string.evening_someday
    EveningChoice.Drop -> Res.string.evening_drop
}

@Composable
private fun EveningChoice.color(): Color = when (this) {
    EveningChoice.Tomorrow -> MaterialTheme.colorScheme.primary
    EveningChoice.Someday -> MaterialTheme.colorScheme.onSurfaceVariant
    EveningChoice.Drop -> MaterialTheme.colorScheme.error
}

/** The `Night` board: what was done, how tomorrow starts, the way back, the morning summary. */
@Composable
internal fun NightContent(
    state: NightState,
    onIntent: (EveningIntent) -> Unit,
    onSummaryToggle: (Boolean) -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .wrapContentWidth(Alignment.CenterHorizontally)
            .adaptiveContentWidth()
            .padding(horizontal = AppDimens.SpacingXl),
    ) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.Center) {
            Spacer(Modifier.size(AppDimens.SpacingXl))
            GistiCloud(width = 148.dp, mood = GistiCloudMood.Sleep, animated = true)
            Text(
                text = stringResource(Res.string.night_title),
                style = MaterialTheme.typography.displaySmall,
                modifier = Modifier.padding(top = AppDimens.SpacingXl).semantics { heading() },
            )
            nightSummaryText(state)?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.titleMedium,
                    color = GistiColors.onSolid.copy(alpha = SOFT_ALPHA),
                    modifier = Modifier.padding(top = AppDimens.SpacingSm),
                )
            }
            AppliedRow(state) { onIntent(EveningIntent.Undo) }
            Spacer(Modifier.size(AppDimens.SpacingLg))
        }
        state.summary?.let {
            if (it.enabled) TomorrowCard(state.tomorrow, it.timeMinutes) else if (state.asksSummary) SummaryCard(it, onSummaryToggle)
        }
        PillButton(
            text = stringResource(Res.string.evening_close),
            container = GistiColors.onSolid,
            content = GistiColors.inboxSolid,
            onClick = { onIntent(EveningIntent.CloseNight) },
            modifier = Modifier.padding(top = AppDimens.SpacingMd, bottom = AppDimens.SpacingLg),
        )
    }
}

/** With the plan on, how tomorrow starts stands on its own card below. */
@Composable
private fun nightSummaryText(state: NightState): String? {
    val done = if (state.doneToday > 0) pluralStringResource(Res.plurals.night_done_today, state.doneToday, state.doneToday) else null
    val next = if (state.summary?.enabled == true) null else tomorrowText(state.tomorrow)
    return listOfNotNull(done, next).takeIf { it.isNotEmpty() }?.joinToString(" ")
}

@Composable
private fun tomorrowText(tomorrow: TomorrowStart?): String =
    tomorrow?.let { stringResource(Res.string.night_tomorrow, TodayViewModel.formatTime(it.at), it.title) }
        ?: stringResource(Res.string.night_tomorrow_empty)

/** The plan is on: how tomorrow starts and when the plan comes, instead of the switch. Nothing to answer. */
@Composable
private fun TomorrowCard(tomorrow: TomorrowStart?, planMinutes: Int) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = GistiColors.onSolid.copy(alpha = CARD_ALPHA),
        contentColor = GistiColors.onSolid,
        modifier = Modifier.fillMaxWidth().testTag(NightTomorrowTag),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingXs),
            // It takes the place of the switch the moment that is turned on: the answer has to be heard.
            modifier = Modifier
                .padding(horizontal = 20.dp, vertical = AppDimens.SpacingLg)
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        ) {
            Text(tomorrowText(tomorrow), style = MaterialTheme.typography.titleMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Text(
                // An empty morning is silent, so there is no plan to promise yet.
                text = if (tomorrow != null) {
                    stringResource(Res.string.plan_question_on, clockOf(planMinutes))
                } else {
                    stringResource(Res.string.plan_question_line)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = GistiColors.onSolid.copy(alpha = SOFT_ALPHA),
            )
        }
    }
}

/** What was just moved and deleted, with "Undo" beside it: it stays until the screen is closed. */
@Composable
private fun AppliedRow(state: NightState, onUndo: () -> Unit) {
    if (state.undo == NightUndo.None) return
    val text = when (state.undo) {
        NightUndo.Undone -> stringResource(Res.string.night_undone)
        NightUndo.Failed -> stringResource(Res.string.night_undo_failed)
        else -> listOfNotNull(
            if (state.moved > 0) stringResource(Res.string.night_moved, state.moved) else null,
            if (state.dropped > 0) stringResource(Res.string.night_dropped, state.dropped) else null,
        ).joinToString(", ")
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMd),
        modifier = Modifier.padding(top = AppDimens.SpacingLg).heightIn(min = 48.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f, fill = false).semantics { liveRegion = LiveRegionMode.Polite },
        )
        if (state.undo == NightUndo.Available || state.undo == NightUndo.Running) {
            Surface(
                onClick = onUndo,
                enabled = state.undo == NightUndo.Available,
                shape = AppShapeTokens.Pill,
                color = GistiColors.onSolid.copy(alpha = CARD_ALPHA),
                contentColor = GistiColors.onSolid,
            ) {
                Box(Modifier.heightIn(min = 48.dp).padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
                    Text(stringResource(Res.string.undo), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun SummaryCard(summary: NightSummary, onToggle: (Boolean) -> Unit) {
    val time = clockOf(summary.timeMinutes)
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = GistiColors.onSolid.copy(alpha = CARD_ALPHA),
        contentColor = GistiColors.onSolid,
        modifier = Modifier.fillMaxWidth().testTag(NightSwitchTag),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMd),
            modifier = Modifier
                .toggleable(value = summary.enabled, role = Role.Switch, onValueChange = onToggle)
                .padding(horizontal = 20.dp, vertical = AppDimens.SpacingLg),
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(Res.string.night_summary_title, time), style = MaterialTheme.typography.titleMedium)
                Text(
                    text = stringResource(
                        when (summary.problem) {
                            NightSummaryProblem.PermissionDenied -> Res.string.inbox_reminder_permission_denied
                            NightSummaryProblem.SaveFailed -> Res.string.night_summary_failed
                            null -> Res.string.night_summary_hint
                        },
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = GistiColors.onSolid.copy(alpha = SOFT_ALPHA),
                )
            }
            // The brand-blue track is lost on the night blue: the switch is drawn in the card's own pair.
            MaterialTheme(
                colorScheme = MaterialTheme.colorScheme.copy(
                    primary = GistiColors.onSolid,
                    onPrimary = GistiColors.inboxSolid,
                    outline = GistiColors.onSolid,
                    outlineVariant = Color.Transparent,
                ),
            ) {
                AppSwitch(checked = summary.enabled, onCheckedChange = null)
            }
        }
    }
}

@Composable
private fun PillButton(
    text: String,
    container: Color,
    content: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    busy: Boolean = false,
) {
    Surface(
        onClick = onClick,
        enabled = !busy,
        shape = AppShapeTokens.Pill,
        color = container,
        contentColor = content,
        modifier = modifier.fillMaxWidth(),
    ) {
        Box(Modifier.heightIn(min = 60.dp).padding(horizontal = AppDimens.SpacingLg), contentAlignment = Alignment.Center) {
            if (busy) {
                CircularProgressIndicator(color = content, modifier = Modifier.size(24.dp))
            } else {
                Text(text, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

internal const val EveningCardTag = "my_day_evening_card"
internal const val NightTomorrowTag = "night_tomorrow"
internal const val NightSwitchTag = "night_switch"
internal const val WrapUpListTag = "wrap_up_list"
internal const val WrapUpCloseTag = "wrap_up_close"
internal const val WrapUpDoneTag = "wrap_up_done"
internal fun wrapUpChoiceTag(choice: EveningChoice) = "wrap_up_choice_${choice.name.lowercase()}"
private val WrapUpCloudWidth = 96.dp

/** Room for the longest word of the title at the normal letter size. */
private val WrapUpTitleMinWidth = 160.dp
private const val SOFT_ALPHA = 0.8f
private const val CARD_ALPHA = 0.14f
