package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import aichecklists.core.designsystem.generated.resources.*
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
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
import com.antonchuraev.homesearchchecklist.feature.paywall.presentation.components.CreditsToolbarAction
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/** Two 48dp rows. What each page leaves free at its top, and how far the header scrolls away. */
internal val HomeHeaderHeight: Dp = 96.dp

/**
 * The Home tab's header (DESIGN_SPEC home-header-2026-12-23, variant A).
 *
 * Row 1: date · credits · ⋮. Row 2: title · [HomeViewSwitch]. Fixed height at every font scale — the
 * title and the words cap their growth, the date picks a shorter form — so the switch keeps its place in
 * both views. Row 1 yields by the date alone; the chip and ⋮ are never squeezed.
 *
 * Both views' titles and dates are composed and crossfade by [motion] in the layer and draw phases;
 * a screen reader gets the [selected] one only.
 *
 * @param desk null while the desk is not composed; its title is only a date, so it does not wait for it.
 * @param creditsSource which surface the credits chip reports; null draws no chip (Koin-free callers).
 * @param onSelect null draws no switch, and the title takes its width.
 * @param onListDateFits whether the list's date has a form that fits row 1; false = the list's count
 *   line has to carry it. Called from the measure pass.
 */
@Composable
internal fun HomeHeader(
    selected: HomeView,
    list: HomeListHeader?,
    desk: HomeDeskHeader?,
    motion: HomeViewMotion,
    creditsSource: String?,
    onSelect: ((HomeView) -> Unit)?,
    onListDateFits: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    timeZone: TimeZone = TimeZone.currentSystemDefault(),
) = CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
    val openedAt = remember { currentTimeMillis() }
    val listDay = localDate(epochDayOfMillis(list?.nowMillis?.takeIf { it > 0L } ?: openedAt, timeZone))
    val deskDay = desk?.content?.todayEpochDay?.let(::localDate) ?: listDay
    val deskSelected = selected == HomeView.Desk

    val listDates = homeDateForms(listDay)
    val deskDates = listOf(stringResource(weekdayRes(deskDay.dayOfWeek)), stringResource(weekdayAbbrRes(deskDay.dayOfWeek.ordinal + 1)))
    val spokenDesk = homeDateForms(deskDay).first().let { date -> desk?.content?.headline?.let { "$date. ${it.text()}" } ?: date }

    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().height(RowHeight).padding(start = StartPadding, end = AppDimens.SpacingXs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HeaderDate(
                listForms = listDates,
                deskForms = deskDates,
                // On the desk the title is the date: it speaks for both rows.
                spoken = if (deskSelected) null else listDates.first(),
                motion = motion,
                onListDateFits = onListDateFits,
                modifier = Modifier.weight(1f).fillMaxHeight().padding(end = AppDimens.SpacingSm),
            )
            if (creditsSource != null) {
                // Past this scale "Get More Credits" alone is wider than a 320dp row and would push ⋮ out.
                CappedFontScale(CHIP_FONT_SCALE_CAP) { CreditsToolbarAction(source = creditsSource) }
            }
            if (deskSelected) DeskMenu(desk) else ListMenu(list)
        }
        TitleRow(
            title = {
                Box(contentAlignment = Alignment.CenterStart) {
                    val listTitle = list?.title ?: stringResource(Res.string.inbox_title)
                    HeaderTitle(
                        listTitle,
                        if (deskSelected) Modifier.clearAndSetSemantics {} else Modifier.semantics { heading() },
                        Modifier.graphicsLayer {
                            alpha = outgoingAlpha(motion.clampedProgress)
                            translationY = -TitleRise.toPx() * motion.clampedProgress
                        },
                    )
                    if (onSelect != null || desk != null) {
                        HeaderTitle(
                            deskShortDate(deskDay),
                            Modifier.clearAndSetSemantics {
                                if (deskSelected) {
                                    contentDescription = spokenDesk
                                    heading()
                                }
                            },
                            Modifier.graphicsLayer {
                                alpha = incomingAlpha(motion.clampedProgress)
                                translationY = TitleRise.toPx() * (1f - motion.clampedProgress)
                            },
                        )
                    }
                }
            },
            switch = onSelect?.let { { HomeViewSwitch(selected, motion, it) } },
        )
    }
}

/**
 * Row 2. The switch is offered what is left past the title's least width; it drops its words when that is
 * short. The least width keeps the Inbox's own name whole, and does not depend on the page or the view:
 * the switch must not change its width while the user swipes through projects.
 */
@Composable
private fun TitleRow(title: @Composable () -> Unit, switch: (@Composable () -> Unit)?) {
    val measurer = rememberTextMeasurer()
    val inboxTitle = stringResource(Res.string.inbox_title)
    val style = MaterialTheme.typography.headlineLarge
    Layout(
        contents = listOf(title, switch ?: {}),
        modifier = Modifier.fillMaxWidth().height(RowHeight).padding(start = StartPadding, end = AppDimens.ScreenPaddingHorizontal),
    ) { (titles, switches), constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val gap = TitleGap.roundToPx()
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val smallest = measurer.measure(
            inboxTitle,
            style.copy(fontSize = style.fontSize * TITLE_MIN_SCALE),
            softWrap = false,
            maxLines = 1,
            density = Density(density, minOf(fontScale, TITLE_FONT_SCALE_CAP)),
        )
        val titleRoom = maxOf(TitleMinWidth.roundToPx(), smallest.size.width)
        val toggle = switches.firstOrNull()?.measure(loose.copy(maxWidth = (width - gap - titleRoom).coerceAtLeast(0)))
        val room = if (toggle == null) width else (width - gap - toggle.width).coerceAtLeast(0)
        val text = titles.first().measure(loose.copy(maxWidth = room))
        layout(width, height) {
            text.placeRelative(0, (height - text.height) / 2)
            toggle?.placeRelative(width - toggle.width, (height - toggle.height) / 2)
        }
    }
}

/** One line: a long name first shrinks a little, then ends in an ellipsis; semantics keep it whole. */
@Composable
private fun HeaderTitle(text: String, semantics: Modifier, layer: Modifier) = CappedFontScale(TITLE_FONT_SCALE_CAP) {
    val style = MaterialTheme.typography.headlineLarge
    BasicText(
        text,
        style = style.copy(color = MaterialTheme.colorScheme.onSurface),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        autoSize = TextAutoSize.StepBased(minFontSize = style.fontSize * TITLE_MIN_SCALE, maxFontSize = style.fontSize, stepSize = 0.5.sp),
        modifier = layer.then(semantics),
    )
}

/**
 * The date of row 1: the longest of its forms that fits the width really left, never an ellipsis. Both
 * views' dates are measured once and drawn by [motion]; nothing here recomposes while it moves.
 */
@Composable
private fun HeaderDate(
    listForms: List<String>,
    deskForms: List<String>,
    spoken: String?,
    motion: HomeViewMotion,
    onListDateFits: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer(cacheSize = listForms.size + deskForms.size)
    val style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    fun lay(forms: List<String>) = forms.map { measurer.measure(it, style, softWrap = false, maxLines = 1) }
    val list = lay(listForms)
    val desk = lay(deskForms)
    fun fit(forms: List<TextLayoutResult>, width: Int) = forms.getOrNull(fitDateForm(forms.map { it.size.width }, width))
    Spacer(
        modifier
            .clearAndSetSemantics { if (spoken != null) text = AnnotatedString(spoken) }
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                onListDateFits(fit(list, placeable.width) != null)
                layout(placeable.width, placeable.height) { placeable.place(0, 0) }
            }
            .drawBehind {
                fun draw(line: TextLayoutResult?, alpha: Float, shift: Float) {
                    if (line == null || alpha <= 0f) return
                    val x = if (layoutDirection == LayoutDirection.Rtl) size.width - line.size.width else 0f
                    drawText(line, color, Offset(x, (size.height - line.size.height) / 2f + shift), alpha)
                }
                val p = motion.clampedProgress
                val rise = TitleRise.toPx()
                draw(fit(list, size.width.toInt()), outgoingAlpha(p), -rise * p)
                draw(fit(desk, size.width.toInt()), incomingAlpha(p), rise * (1f - p))
            },
    )
}

/** Index of the first (longest) form no wider than [available]; -1 = none, the date goes elsewhere. */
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

/** The list's line under the header: "6 tasks", led by the date when row 1 had no room for it. */
@Composable
internal fun HomeListCountLine(count: String?, dateMoved: Boolean, nowMillis: Long?, modifier: Modifier = Modifier) {
    val openedAt = remember { currentTimeMillis() }
    val date = if (dateMoved) {
        deskHeaderDate(epochDayOfMillis(nowMillis?.takeIf { it > 0L } ?: openedAt, TimeZone.currentSystemDefault()))
    } else {
        null
    }
    Text(
        // Empty while loading: the line keeps its height, so the list does not jump when the count lands.
        text = if (date != null && count != null) stringResource(Res.string.desk_row_meta, date, count) else date ?: count.orEmpty(),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.padding(start = StartPadding, end = AppDimens.ScreenPaddingHorizontal),
    )
}

@Composable
private fun DeskMenu(desk: HomeDeskHeader?) = DeskOverflowMenu(
    onEditHome = if (desk?.content != null) ({ desk.onIntent(DeskIntent.EnterEdit(DeskEditEntry.Overflow)) }) else null,
    onAddWidget = { desk?.run { local = local.copy(galleryOpen = true, galleryKind = null, menuTileId = null) } },
    onHomeSettings = { desk?.onIntent(DeskIntent.OpenHomeSettings) },
)

/** The list's ⋮: display options always, the project's own actions on a project page. */
@Composable
private fun ListMenu(list: HomeListHeader?) {
    Box {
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
            if (list.projectPage) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                // The page is resolved by the ViewModel, so a swipe cannot make these act on another list.
                DropdownMenuItem(
                    text = { Text(stringResource(Res.string.inbox_open_project_action)) },
                    leadingIcon = { Icon(Icons.AutoMirrored.Outlined.OpenInNew, null) },
                    onClick = { list.onIntent(InboxIntent.OnOpenCurrentChecklist) },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(Res.string.checklist_rename)) },
                    leadingIcon = { Icon(Icons.Outlined.Edit, null) },
                    onClick = { list.onIntent(InboxIntent.OnRenameChecklistClick) },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(Res.string.project_look_title)) },
                    leadingIcon = { Icon(Icons.Outlined.Palette, null) },
                    onClick = { list.onIntent(InboxIntent.OnProjectLookClick()) },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(Res.string.inbox_project_delete), color = MaterialTheme.colorScheme.error) },
                    leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = MaterialTheme.colorScheme.error) },
                    onClick = { list.onIntent(InboxIntent.OnDeleteChecklistClick) },
                )
            }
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

private val RowHeight = 48.dp
private val StartPadding = 20.dp
private val TitleGap = 10.dp
private val TitleMinWidth = 116.dp
private val TitleRise = 10.dp
private const val TITLE_FONT_SCALE_CAP = 1.3f
private const val TITLE_MIN_SCALE = 0.75f
private const val CHIP_FONT_SCALE_CAP = 1.5f
