package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import aichecklists.core.designsystem.generated.resources.*
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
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
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskEditEntry
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskIntent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomeDeskHeader
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomeListHeader
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomeView
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxIntent
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/** One row. What each page leaves free at its top, and how far the header scrolls away. */
internal val HomeHeaderHeight: Dp = 64.dp

/**
 * The Home tab's header (SPEC lighter-screens-2026-12-25): one row of the date, the desk's own menu and
 * [HomeViewSwitch]. The page's name stands right under it, on the selected tab of the list.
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
        // The desk's menu fades with the desk. Not composed over a resting list: it would be read aloud there.
        val menuShown by remember(deskSelected, motion) { derivedStateOf { deskSelected || motion.clampedProgress > 0f } }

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
                                val deskLine = deskDates.fit(size.width.toInt() - MenuWidth.roundToPx())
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
                { if (menuShown) Box(Modifier.graphicsLayer { alpha = incomingAlpha(motion.clampedProgress) }) { DeskMenu(desk) } },
                { onSelect?.let { HomeViewSwitch(selected, motion, it) } },
            ),
            modifier = modifier
                .fillMaxWidth()
                .height(HomeHeaderHeight)
                .padding(start = StartPadding, end = AppDimens.ScreenPaddingHorizontal),
        ) { (dates, menus, switches), constraints ->
            val width = constraints.maxWidth
            val height = constraints.maxHeight
            val loose = constraints.copy(minWidth = 0, minHeight = 0)
            // What the date keeps at the least, in either view: the switch is offered the rest, so it never
            // changes its width from one view to the other.
            val room = maxOf(listDates.narrowest + DateGap.roundToPx(), deskDates.narrowest + MenuWidth.roundToPx())
            val toggle = switches.firstOrNull()?.measure(loose.copy(maxWidth = (width - room).coerceAtLeast(0)))
            val left = (width - (toggle?.width ?: 0)).coerceAtLeast(0)
            val menu = menus.firstOrNull()?.measure(loose)
            val dateWidth = if (toggle == null) left else (left - DateGap.roundToPx()).coerceAtLeast(0)
            val date = dates.first().measure(Constraints.fixed(dateWidth, height))
            layout(width, height) {
                date.placeRelative(0, 0)
                menu?.placeRelative(left - menu.width, (height - menu.height) / 2)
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
    val short = deskShortDate(day)
    return listOf(
        stringResource(Res.string.desk_header_date, stringResource(weekdayRes(day.dayOfWeek)), short),
        deskHeaderDate(day.toEpochDays().toLong()),
        short,
    )
}

@Composable
private fun DeskMenu(desk: HomeDeskHeader?) = DeskOverflowMenu(
    onEditHome = if (desk?.content != null) ({ desk.onIntent(DeskIntent.EnterEdit(DeskEditEntry.Overflow)) }) else null,
    onAddWidget = { desk?.run { local = local.copy(galleryOpen = true, galleryKind = null, menuTileId = null) } },
    onHomeSettings = { desk?.onIntent(DeskIntent.OpenHomeSettings) },
)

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

/** The desk's ⋮ stands right against the switch; its own box is the gap. */
private val MenuWidth = 48.dp
private val DateGap = 12.dp
private val DateRise = 10.dp
private const val DATE_FONT_SCALE_CAP = 1.3f
private const val DATE_MIN_SCALE = 0.8f
