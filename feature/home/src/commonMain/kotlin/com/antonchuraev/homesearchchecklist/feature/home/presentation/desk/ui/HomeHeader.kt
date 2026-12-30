package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import aichecklists.core.designsystem.generated.resources.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapeTokens
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.antonchuraev.homesearchchecklist.core.common.api.currentTimeMillis
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomeDeskHeader
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomeListHeader
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomeView
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxIntent
import com.antonchuraev.homesearchchecklist.feature.paywall.presentation.components.CreditsToolbarAction
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/** One row. What each page leaves free at its top, and how far the header scrolls away. */
internal val HomeHeaderHeight: Dp = 64.dp

/**
 * The Home tab's header (SPEC lighter-screens-2026-12-25): one row of the date and [HomeViewSwitch]. The
 * page's line stands right under it: the list's tabs, or the desk's [DeskListLine].
 *
 * Fixed height at every font scale: the date and the words cap their growth, and the date picks a shorter
 * form. The switch has the same width and place in both views, so it does not depend on what is beside it.
 *
 * Both views' dates are drawn by [motion]; a screen reader gets the [selected] one only.
 *
 * @param desk null while the desk is not composed; its title is only a date, so it does not wait for it.
 * @param onSelect null draws no switch, and the date takes its width.
 */
@Composable
internal fun HomeHeader(
    selected: HomeView,
    list: HomeListHeader?,
    desk: HomeDeskHeader?,
    motion: HomeViewMotion,
    onSelect: ((HomeView) -> Unit)?,
    modifier: Modifier = Modifier,
    timeZone: TimeZone = TimeZone.currentSystemDefault(),
) = CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
    CappedFontScale(DATE_FONT_SCALE_CAP) {
        val openedAt = remember { currentTimeMillis() }
        val listDay = localDate(epochDayOfMillis(list?.nowMillis?.takeIf { it > 0L } ?: openedAt, timeZone))
        val deskDay = desk?.content?.todayEpochDay?.let(::localDate) ?: listDay
        val deskSelected = selected == HomeView.Desk
        val listDates = headerDates(listDay)
        val deskDates = headerDates(deskDay)
        val spokenDesk = deskDates.spoken.let { date -> desk?.content?.headline?.let { "$date. ${it.text()}" } ?: date }
        val color = MaterialTheme.colorScheme.onSurface

        Layout(
            contents = listOf(
                {
                    Spacer(
                        Modifier
                            .fillMaxSize()
                            .clearAndSetSemantics {
                                if (deskSelected) contentDescription = spokenDesk else text = AnnotatedString(listDates.spoken)
                                heading()
                            }
                            .drawBehind {
                                val listLine = listDates.fit(size.width.toInt())
                                val deskLine = deskDates.fit(size.width.toInt())
                                val p = motion.clampedProgress
                                fun draw(line: TextLayoutResult, alpha: Float, shift: Float) {
                                    if (alpha <= 0f) return
                                    val x = if (layoutDirection == LayoutDirection.Rtl) size.width - line.size.width else 0f
                                    drawText(line, color, Offset(x, (size.height - line.size.height) / 2f + shift), alpha)
                                }
                                if (listLine.layoutInput.text == deskLine.layoutInput.text && listLine.size == deskLine.size) {
                                    // The same words in both views: nothing to change.
                                    draw(listLine, 1f, 0f)
                                } else {
                                    val rise = DateRise.toPx()
                                    draw(listLine, outgoingAlpha(p), -rise * p)
                                    draw(deskLine, incomingAlpha(p), rise * (1f - p))
                                }
                            },
                    )
                },
                { onSelect?.let { HomeViewSwitch(selected, motion, it) } },
            ),
            modifier = modifier
                .fillMaxWidth()
                .height(HomeHeaderHeight)
                .padding(start = StartPadding, end = AppDimens.ScreenPaddingHorizontal),
        ) { (dates, switches), constraints ->
            val width = constraints.maxWidth
            val height = constraints.maxHeight
            val loose = constraints.copy(minWidth = 0, minHeight = 0)
            // What the date keeps at the least, in either view: the switch is offered the rest, so it never
            // changes its width from one view to the other.
            val room = maxOf(listDates.narrowest, deskDates.narrowest) + DateGap.roundToPx()
            val toggle = switches.firstOrNull()?.measure(loose.copy(maxWidth = (width - room).coerceAtLeast(0)))
            val left = (width - (toggle?.width ?: 0)).coerceAtLeast(0)
            val dateWidth = if (toggle == null) left else (left - DateGap.roundToPx()).coerceAtLeast(0)
            val date = dates.first().measure(Constraints.fixed(dateWidth, height))
            layout(width, height) {
                date.placeRelative(0, 0)
                toggle?.placeRelative(left, (height - toggle.height) / 2)
            }
        }
    }
}

/** One day's date, from its longest form to its shortest, each measured once. */
private class HeaderDates(val spoken: String, private val lines: List<TextLayoutResult>) {
    private val widths = lines.map { it.size.width }
    val narrowest: Int = widths.min()

    /** The best form no wider than [width]; the narrowest one when none is. */
    fun fit(width: Int): TextLayoutResult = lines[fitDateForm(widths, width).takeIf { it >= 0 } ?: widths.indexOf(narrowest)]
}

@Composable
private fun headerDates(day: LocalDate): HeaderDates {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp)
    val (full, weekday, short) = homeDateForms(day)
    return remember(measurer, style, full, weekday, short) {
        // A slightly smaller weekday tells more than a bare date in full size.
        val forms = listOf(full to 1f, weekday to 1f, weekday to 0.9f, short to 1f, short to 0.9f, short to DATE_MIN_SCALE)
        HeaderDates(
            spoken = full,
            lines = forms.map { (text, scale) ->
                measurer.measure(text, style.copy(fontSize = style.fontSize * scale), softWrap = false, maxLines = 1)
            },
        )
    }
}

/** Index of the first (longest) form no wider than [available]; -1 = none. */
internal fun fitDateForm(widths: List<Int>, available: Int): Int = widths.indexOfFirst { it <= available }

/** "Wednesday, Dec 23" → "Wed, Dec 23" → "Dec 23". */
@Composable
private fun homeDateForms(day: LocalDate): List<String> {
    // The header names the day it is shown on, so none of its forms carries a year.
    val today = day.toEpochDays().toLong()
    val short = deskShortDate(day, today)
    return listOf(
        homeFullDate(day, today = day),
        deskHeaderDate(today, today),
        short,
    )
}

/** "Wednesday, Dec 23" / "Среда, 23 дек."; with the year when [day] is not in the one of [today]. */
@Composable
internal fun homeFullDate(day: LocalDate, today: LocalDate): String = stringResource(
    Res.string.desk_header_date,
    stringResource(weekdayRes(day.dayOfWeek)),
    deskShortDate(day, today.toEpochDays().toLong()),
)

/**
 * The line under the desk's header, where the list has its tabs: the way to the whole list, and the
 * desk's ⋮.
 *
 * @param onOpenList null = there is no list to go to; the ⋮ stands alone.
 * @param creditsSource see [HomeCreditsChip]; null draws no chip.
 */
@Composable
internal fun DeskListLine(
    onOpenList: (() -> Unit)?,
    onEditHome: (() -> Unit)?,
    onAddWidget: () -> Unit,
    onHomeSettings: () -> Unit,
    creditsSource: String? = null,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = DeskListLineHeight).padding(horizontal = AppDimens.SpacingSm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (onOpenList != null) {
                Row(
                    Modifier
                        .clip(AppShapeTokens.Group)
                        .clickable(role = Role.Button, onClick = onOpenList)
                        .testTag(DESK_OPEN_LIST_TAG)
                        .heightIn(min = DeskListLineHeight)
                        .padding(horizontal = AppDimens.SpacingMd),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingXs),
                ) {
                    // Capped so that the line stays one line on a narrow phone, as the header's date is.
                    CappedFontScale(DeskTallScale) {
                        Text(
                            stringResource(Res.string.desk_all_tasks_as_list),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            // Wraps beside the chip on a narrow phone; the arrow keeps its place.
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
        creditsSource?.let { HomeCreditsChip(it) }
        DeskOverflowMenu(onEditHome = onEditHome, onAddWidget = onAddWidget, onHomeSettings = onHomeSettings)
    }
}

internal const val DESK_OPEN_LIST_TAG = "desk_open_list"
private val DeskListLineHeight = 48.dp

/**
 * The credit balance on the line under the header, before the ⋮: the Home tab's door to the paywall. Quiet
 * and capped in size like the header's date, so it takes little from the tabs; 48dp to the finger.
 */
@Composable
internal fun HomeCreditsChip(source: String) {
    CappedFontScale(DATE_FONT_SCALE_CAP) {
        CreditsToolbarAction(
            source = source,
            modifier = Modifier.testTag(HOME_CREDITS_CHIP_TAG).minimumInteractiveComponentSize(),
            quiet = true,
        )
    }
}

/** The end of the list's tab row: the credits chip and the ⋮. */
@Composable
internal fun ListTabTrailing(list: HomeListHeader?, creditsSource: String?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        creditsSource?.let { HomeCreditsChip(it) }
        ListMenu(list, Modifier.padding(end = AppDimens.SpacingXs))
    }
}

internal const val HOME_CREDITS_CHIP_TAG = "home_credits_chip"

/**
 * The list's ⋮, at the end of its tab row: display options on the Inbox; on a project page the screen
 * opens the project's settings sheet.
 */
@Composable
internal fun ListMenu(list: HomeListHeader?, modifier: Modifier = Modifier) {
    Box(modifier) {
        IconButton(onClick = { list?.onIntent(InboxIntent.OnListMenuOpen) }, enabled = list?.ready == true) {
            Icon(
                Icons.Outlined.MoreVert,
                stringResource(if (list?.projectPage == true) Res.string.inbox_list_actions else Res.string.desk_overflow_a11y),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (list == null) return@Box
        DropdownMenu(expanded = list.menuOpen, onDismissRequest = { list.onIntent(InboxIntent.OnListMenuDismiss) }) {
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.inbox_display_options)) },
                leadingIcon = { Icon(Icons.Outlined.Tune, null) },
                onClick = {
                    list.onIntent(InboxIntent.OnListMenuDismiss)
                    list.onIntent(InboxIntent.OnDisplayOptionsClick)
                },
            )
        }
    }
}

/** Caps and centres the header like the page under it: the list at [list], the desk at [desk]. */
internal fun Modifier.homeHeaderWidth(motion: HomeViewMotion, list: Dp, desk: Dp): Modifier = layout { measurable, constraints ->
    val full = constraints.maxWidth
    val listWidth = minOf(full, list.roundToPx())
    val deskWidth = minOf(full, desk.roundToPx())
    // The progress is read only when the two really differ: on a phone the switch never re-measures this.
    val width = if (listWidth == deskWidth) listWidth else lerp(listWidth.toFloat(), deskWidth.toFloat(), motion.clampedProgress).roundToInt()
    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    layout(full, placeable.height) { placeable.place((full - width) / 2, 0) }
}

private fun outgoingAlpha(p: Float) = (1f - 2.4f * p).coerceIn(0f, 1f)
private fun incomingAlpha(p: Float) = (1.9f * p - 0.75f).coerceIn(0f, 1f)

private fun localDate(epochDay: Long): LocalDate = LocalDate.fromEpochDays(epochDay.toInt())

private fun weekdayRes(day: DayOfWeek) = when (day) {
    DayOfWeek.MONDAY -> Res.string.weekday_monday
    DayOfWeek.TUESDAY -> Res.string.weekday_tuesday
    DayOfWeek.WEDNESDAY -> Res.string.weekday_wednesday
    DayOfWeek.THURSDAY -> Res.string.weekday_thursday
    DayOfWeek.FRIDAY -> Res.string.weekday_friday
    DayOfWeek.SATURDAY -> Res.string.weekday_saturday
    DayOfWeek.SUNDAY -> Res.string.weekday_sunday
}

private val StartPadding = 20.dp

private val DateGap = 12.dp
private val DateRise = 10.dp
private const val DATE_FONT_SCALE_CAP = 1.3f
private const val DATE_MIN_SCALE = 0.8f
