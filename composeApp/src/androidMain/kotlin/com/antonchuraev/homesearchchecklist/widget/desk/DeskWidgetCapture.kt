package com.antonchuraev.homesearchchecklist.widget.desk

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import com.antonchuraev.aichecklists.R
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTilePalette
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.drawDeskSheet
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.drawDeskSnapshot

/** One way into a new checklist: its name, its icon where the thing itself is too small, and its own screen. */
private class CaptureThing(val name: String, val icon: Int, val color: Color, val text: Color, val open: Action)

/** A snapshot, a sheet and a link: three ways into a new checklist, each opens its own. */
@Composable
internal fun QuickCaptureTile() {
    val context = LocalContext.current
    val frame = rememberFrame()
    val colors = AppTilePalette.Graphite
    val title = context.getString(R.string.desk_widget_new_checklist_from)
    val photo = CaptureThing(
        context.getString(R.string.desk_widget_photo), R.drawable.ic_desk_camera, AppTilePalette.Paper, colors.onPaper,
        openDestination(context, DeskWidgetIntents.Destination.CapturePhoto),
    )
    val pdf = CaptureThing(
        context.getString(R.string.desk_widget_pdf), R.drawable.ic_desk_sheet, AppTilePalette.Pink.mark, AppTilePalette.Pink.onPaper,
        openDestination(context, DeskWidgetIntents.Destination.CapturePdf),
    )
    val link = CaptureThing(
        context.getString(R.string.desk_widget_link), R.drawable.ic_desk_link, AppTilePalette.Green.mark, AppTilePalette.Green.onPaper,
        openDestination(context, DeskWidgetIntents.Destination.CaptureLink),
    )
    val narrow = frame.width == DeskWidgetWidth.Narrow
    val low = frame.height == DeskWidgetHeight.Low
    // Side by side the things would be slivers here; only four columns by two rows are wide enough for three.
    val stacked = frame.height >= DeskWidgetHeight.Tall && (frame.width != DeskWidgetWidth.Wide || frame.height >= DeskWidgetHeight.Taller)
    val things = listOf(photo, pdf, link)
    // "New checklist from", or "New list" where that is too long for one line.
    fun oneLine(widthDp: Float) = if (frame.fitSp(title, widthDp, 12.5f) != null) title else context.getString(R.string.desk_widget_new_list)
    // Squeezed under two columns by two lines the names do not fit on the things.
    val squeezed = narrow && !stacked && things.any { !frame.fits(it.name, MIN_READABLE_SP, (frame.widthDp - 16f) * 0.48f - 13f) }

    val print = if (stacked && frame.height == DeskWidgetHeight.Tall) frame.capturePrint(title, link) else null

    when {
        // Too low for the things themselves: three round buttons with their icons.
        frame.height == DeskWidgetHeight.Line || (narrow && low) || squeezed ->
            Field(colors, openApp(), horizontal = if (narrow) 8.dp else 12.dp, top = 2.dp, centered = true) {
                if (narrow && frame.height != DeskWidgetHeight.Line) {
                    val said = oneLine(frame.widthDp - 26f)
                    frame.fitSp(said, frame.widthDp - 26f, 12.5f)?.let { Label(said, it, colors.soft, GlanceModifier.padding(start = 5.dp, bottom = 3.dp)) }
                }
                Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (!narrow) {
                        val said = oneLine(frame.widthDp - 150f)
                        Label(said, frame.phraseSp(said, frame.widthDp - 150f, 14f), AppTilePalette.Ink, GlanceModifier.defaultWeight(), FontWeight.Bold)
                    }
                    things.forEachIndexed { i, thing ->
                        if (i > 0) Spacer(GlanceModifier.width(4.dp))
                        Box(
                            modifier = (if (narrow) GlanceModifier.defaultWeight() else GlanceModifier.width(if (low) 44.dp else 38.dp))
                                .height(if (low) 36.dp else 34.dp)
                                .shape(R.drawable.desk_round_shape, thing.color)
                                .clickable(thing.open),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(ImageProvider(thing.icon), thing.name, GlanceModifier.size(20.dp), colorFilter = ColorFilter.tint(thing.text.glance()))
                        }
                    }
                }
            }

        // Two rows, and wide enough for a snapshot beside the other two: the app's own square tile.
        print != null -> Field(colors, openApp(), horizontal = 8.dp, top = 8.dp, centered = true) {
            val w = frame.widthDp - 16f
            Label(title, print.titleSp, colors.soft, GlanceModifier.fillMaxWidth().padding(start = 5.dp, bottom = 5.dp), maxLines = print.titleLines)
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Snapshot(photo, frame, print.width, print.height)
                Spacer(GlanceModifier.defaultWeight())
                Column {
                    val side = w - 6f - print.width
                    val each = (maxOf(print.height, minOf(print.room, LINK_MIN_DP * 2 + 6f)) - 6f) / 2
                    Sheet(pdf, frame, side, each)
                    Spacer(GlanceModifier.height(6.dp))
                    ChainLink(link, frame, each, side)
                }
            }
        }

        narrow || stacked -> Field(colors, openApp(), horizontal = 8.dp, top = 8.dp, centered = true) {
            // By two rows a second line of the title would leave the snapshot a strip.
            val said = if (stacked && frame.height == DeskWidgetHeight.Tall) oneLine(frame.widthDp - 26f) else title
            val oneLineSp = frame.fitSp(said, frame.widthDp - 26f, if (narrow) 12.5f else 14f)
            val titleSp = oneLineSp ?: MIN_READABLE_SP
            val titleLines = if (oneLineSp == null) 2 else 1
            Label(said, titleSp, colors.soft, GlanceModifier.fillMaxWidth().padding(start = 5.dp, bottom = 5.dp), maxLines = titleLines)
            val h = frame.heightDp - 21f - frame.line(titleSp) * titleLines
            val w = frame.widthDp - 16f
            val side = w * 0.48f - 3f
            if (stacked) {
                // The snapshot across, the sheet and the link under it.
                val even = (h - 6f) * 0.5f
                // Two rows are too low for even halves: the snapshot gets what the two under it can spare.
                val top = if (frame.height == DeskWidgetHeight.Tall) maxOf(even, minOf(h - 6f - LINK_MIN_DP, (w - PRINT_SIDES_DP) / PRINT_WIDE + PRINT_EDGE_DP + frame.stripDp())) else even
                val foot = h - 6f - top
                // They share the width evenly, unless the link's name needs more; the link is round while its half is nearly a square.
                val half = (w - 6f) / 2
                val linkHeight = minOf(foot, half)
                // The name may take from its own margins, not from the sheet's last bit of width.
                val linkWidth = if (half < linkHeight * 1.25f) maxOf(linkHeight, minOf(frame.linkDp(link), w - 6f - SHEET_MIN_DP)) else half
                val sheet = minOf(half, w - 6f - linkWidth)
                // Of their own width, not the cell's: a cell wider than what this is composed for would stretch the pictures.
                Column(modifier = GlanceModifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Snapshot(photo, frame, w, top)
                    Spacer(GlanceModifier.height(6.dp))
                    Row(modifier = GlanceModifier.width(w.dp), verticalAlignment = Alignment.CenterVertically) {
                        Sheet(pdf, frame, sheet, minOf(foot, sheet * THING_MAX_RATIO))
                        Box(modifier = GlanceModifier.defaultWeight(), contentAlignment = Alignment.CenterEnd) { ChainLink(link, frame, linkHeight, linkWidth) }
                    }
                }
            } else Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Snapshot(photo, frame, w * 0.52f - 3f, h)
                Spacer(GlanceModifier.defaultWeight())
                Column {
                        // Two things in 70dp: a pill each, drawn they would be stamps.
                        listOf(pdf, link).forEachIndexed { i, thing ->
                            if (i > 0) Spacer(GlanceModifier.height(5.dp))
                            Box(
                                modifier = GlanceModifier.width(side.dp).height(((h - 5f) / 2).dp).shape(R.drawable.desk_round_shape, thing.color).clickable(thing.open),
                                contentAlignment = Alignment.Center,
                            ) { ThingLabel(frame, thing, side - 10f) }
                        }
                }
            }
        }

        low -> Field(colors, openApp(), horizontal = 9.dp, top = 8.dp, centered = true) {
            // The things keep their size and stand 8dp apart; what a wider cell adds goes to the title, or,
            // where there is none, evenly between them and to both ends.
            val titled = frame.width == DeskWidgetWidth.Wide
            // The title keeps to its longest word when the things need the width for their names.
            val titleDp = if (frame.fontScale <= 1.05f) CAPTURE_TITLE_DP else title.split(' ').maxOf { boldTextWidth(it, MIN_READABLE_SP) }.times(frame.fontScale).plus(6f).coerceIn(56f, maxOf(CAPTURE_TITLE_DP, frame.widthDp * 0.26f))
            val room = frame.widthDp - 34f - if (titled) titleDp + 8f else 0f
            val high = frame.heightDp - 16f
            val round = minOf(high, maxOf(room * 0.29f, LINK_MIN_DP, frame.linkDp(link)))
            val pill = maxOf(round, frame.linkDp(link))
            // The sheet has the shortest name; it leaves the snapshot what that one's needs.
            val photoDp = boldTextWidth(photo.name, MIN_READABLE_SP) * frame.fontScale + THING_SIDES_DP
            val sheet = minOf((room - pill) * 0.46f, maxOf(room - pill - photoDp, 0f))
            val h = minOf(high, sheet * THING_MAX_RATIO)
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (titled) {
                    Label(title, frame.wrapSp(title, titleDp - 5f, 12.5f, lines = 3), AppTilePalette.Ink, GlanceModifier.defaultWeight().padding(start = 5.dp), FontWeight.Bold, maxLines = 3)
                    Spacer(GlanceModifier.width(8.dp))
                } else {
                    Spacer(GlanceModifier.defaultWeight())
                }
                Snapshot(photo, frame, room - pill - sheet, h)
                if (!titled) Spacer(GlanceModifier.defaultWeight())
                Spacer(GlanceModifier.width(8.dp))
                Sheet(pdf, frame, sheet, h)
                if (!titled) Spacer(GlanceModifier.defaultWeight())
                Spacer(GlanceModifier.width(8.dp))
                ChainLink(link, frame, round, pill)
                if (!titled) Spacer(GlanceModifier.defaultWeight())
            }
        }

        else -> Field(colors, openApp(), horizontal = 9.dp, top = 8.dp, centered = true) {
            Label(title, 14f, colors.soft, GlanceModifier.fillMaxWidth().padding(start = 6.dp, bottom = 6.dp))
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val room = frame.widthDp - 30f
                val high = frame.heightDp - 24f - frame.line(14f)
                val round = minOf(high, maxOf(room * 0.29f, LINK_MIN_DP))
                val sheet = (room - round) * 0.46f
                val h = minOf(high, sheet * THING_MAX_RATIO)
                Snapshot(photo, frame, room - round - sheet, h)
                Spacer(GlanceModifier.defaultWeight())
                Sheet(pdf, frame, sheet, h)
                Spacer(GlanceModifier.defaultWeight())
                ChainLink(link, frame, round)
            }
        }
    }
}

/** A snapshot of a photo's proportions beside the sheet and the link, under the title; [room] is the height they have. */
private class CapturePrint(val titleSp: Float, val titleLines: Int, val room: Float, val width: Float, val height: Float)

/** `null` where that snapshot would be a stamp, or would leave much of the height empty: it lies across there. */
private fun DeskWidgetFrame.capturePrint(title: String, link: CaptureThing): CapturePrint? {
    val w = widthDp - 16f
    val width = minOf((w - 6f) * 0.545f, w - 6f - linkDp(link))
    if (width < PRINT_MIN_DP) return null
    val oneLineSp = fitSp(title, w - 10f, 14f)
    val titleSp = oneLineSp ?: MIN_READABLE_SP
    val titleLines = if (oneLineSp == null) 2 else 1
    val room = heightDp - 21f - line(titleSp) * titleLines
    val height = minOf(room, (width - PRINT_SIDES_DP) * PRINT_MAX_RATIO + PRINT_EDGE_DP + stripDp())
    return CapturePrint(titleSp, titleLines, room, width, height).takeIf { room - height <= PRINT_SPARE_DP }
}

/** The narrowest snapshot that is still a picture. */
private const val PRINT_MIN_DP = 60f

/** The paper beside the picture, both sides, and over it. */
private const val PRINT_SIDES_DP = 12f
private const val PRINT_EDGE_DP = 6f

/** A print is at most 2:3 upright, and about 5:3 across. */
private const val PRINT_MAX_RATIO = 1.5f
private const val PRINT_WIDE = 1.7f
private const val PRINT_SPARE_DP = 32f

/** A sheet or a snapshot is never a sliver: at most this much taller than wide. */
private const val THING_MAX_RATIO = 1.3f

/** "New checklist from" beside the things, on four columns. */
private const val CAPTURE_TITLE_DP = 72f

/** The smallest thing to tap. */
private const val LINK_MIN_DP = 48f

/** The narrowest sheet that is still easy to tap. */
private const val SHEET_MIN_DP = 40f

@Composable
private fun ThingLabel(frame: DeskWidgetFrame, thing: CaptureThing, widthDp: Float) =
    Label(thing.name, frame.phraseSp(thing.name, widthDp, 13.5f), thing.text, weight = FontWeight.Bold)

/** What a thing's name leaves blank beside it. */
private const val THING_SIDES_DP = 4f

/** The link is round until its name needs a pill. */
private fun DeskWidgetFrame.linkDp(link: CaptureThing): Float = boldTextWidth(link.name, MIN_READABLE_SP) * fontScale + 10f

/** What a thing leaves at its foot for its name. */
private fun DeskWidgetFrame.stripDp(): Float = line(13.5f) + 2f

@Composable
private fun Snapshot(
    thing: CaptureThing,
    frame: DeskWidgetFrame,
    widthDp: Float,
    heightDp: Float,
) {
    val strip = frame.stripDp()
    Thing(thing, frame, widthDp, heightDp, strip) { drawDeskSnapshot(labelHeight = strip.dp) }
}

@Composable
private fun Sheet(thing: CaptureThing, frame: DeskWidgetFrame, widthDp: Float, heightDp: Float) =
    Thing(thing, frame, widthDp, heightDp, frame.stripDp() + 2f) { drawDeskSheet() }

@Composable
private fun Thing(
    thing: CaptureThing,
    frame: DeskWidgetFrame,
    widthDp: Float,
    heightDp: Float,
    stripDp: Float,
    draw: DrawScope.() -> Unit,
) {
    Box(modifier = GlanceModifier.width(widthDp.dp).height(heightDp.dp).clickable(thing.open), contentAlignment = Alignment.BottomCenter) {
        Drawn(widthDp, heightDp, stripDp, GlanceModifier.fillMaxSize(), ContentScale.FillBounds, block = draw)
        Box(modifier = GlanceModifier.fillMaxWidth().height(stripDp.dp), contentAlignment = Alignment.Center) {
            ThingLabel(frame, thing, widthDp - THING_SIDES_DP)
        }
    }
}

@Composable
private fun ChainLink(thing: CaptureThing, frame: DeskWidgetFrame, sizeDp: Float, widthDp: Float = sizeDp) {
    Column(
        modifier = GlanceModifier.width(widthDp.dp).height(sizeDp.dp).shape(R.drawable.desk_round_shape, thing.color).clickable(thing.open),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            provider = ImageProvider(thing.icon),
            contentDescription = null,
            modifier = GlanceModifier.size(if (sizeDp >= 50f) 20.dp else 15.dp),
            colorFilter = ColorFilter.tint(thing.text.glance()),
        )
        ThingLabel(frame, thing, widthDp - 10f)
    }
}
