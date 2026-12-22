package com.antonchuraev.homesearchchecklist.widget.desk

import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.layout.size
import com.antonchuraev.aichecklists.R
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTileColors
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTilePalette
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskDial
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.drawDeskDial
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

// The clock of the "Next reminder" launcher widget. Its hands show the present and move without the app: they are
// the system's AnalogClock, in the launcher's own process. The face under it is a picture, and on its rim stands
// the reminder: the hour hand comes to the mark when the time does.
//
// AnalogClock takes its drawables from the layout on every Android; the methods that change or tint them over
// RemoteViews are there from Android 12 only, so the hands have their colour in the drawables themselves.

/** Where the reminder stands on the rim. */
internal data class DeskClockMark(val hour: Int, val minute: Int, val missed: Boolean) {

    /** Degrees from twelve, as the hour hand stands at that time: 18:30 is six and a half hours of twelve. */
    val degrees: Float get() = (hour % 12 + minute / 60f) * 30f
}

/** Under this many dp the hands are thicker and only four hours are marked. */
private const val SMALL_CLOCK_DP = 40f

/** The clock [sizeDp] across, at most 72; without a [mark] a dashed face with no hands: nothing is coming. */
@Composable
internal fun ReminderClock(colors: AppTileColors, mark: DeskClockMark?, sizeDp: Float) {
    val modifier = GlanceModifier.size(sizeDp.dp)
    if (mark == null) {
        Drawn(sizeDp, sizeDp, null, modifier) { drawDeskDial(colors, DeskDial.Empty, nowMillis = 0L) }
        return
    }
    val context = LocalContext.current
    val small = sizeDp < SMALL_CLOCK_DP
    val views = remember(context, mark, sizeDp) {
        RemoteViews(context.packageName, if (small) R.layout.desk_widget_clock_small else R.layout.desk_widget_clock).apply {
            setImageViewBitmap(R.id.desk_widget_clock_face, deskBitmap(context, sizeDp, sizeDp) { drawClockFace(colors, mark, small) })
        }
    }
    AndroidRemoteViews(views, modifier)
}

/** The face as large as the scope's smaller side. In hundredths of it, as the hands (`desk_clock_*.xml`) are drawn. */
internal fun DrawScope.drawClockFace(colors: AppTileColors, mark: DeskClockMark, small: Boolean) {
    val u = size.minDimension / 100f
    fun point(degrees: Float, reach: Float): Offset {
        val a = degrees * PI.toFloat() / 180f
        return Offset(center.x + reach * u * sin(a), center.y - reach * u * cos(a))
    }
    drawCircle(colors.box, FACE * u, center)
    val dot = if (small) 8f else 6.5f
    for (hour in 0 until 12 step if (small) 3 else 1) {
        val degrees = hour * 30f
        // An hour the mark stands on gives way to it.
        if (abs((degrees - mark.degrees + 540f) % 360f - 180f) < if (small) 20f else 16f) continue
        val main = hour % 3 == 0
        val from = FACE - 4f
        drawLine(
            colors.soft,
            point(degrees, from),
            point(degrees, from - if (small) 7f else if (main) 6f else 4f),
            (if (small) 4.5f else if (main) 3.5f else 2.5f) * u,
            StrokeCap.Round,
        )
    }
    val at = point(mark.degrees, FACE - 2f - dot)
    if (mark.missed) {
        // The alarm red is dark; its pale ground parts it from the face.
        drawCircle(AppTilePalette.AlertGround, (dot + 1f) * u, at)
        drawCircle(AppTilePalette.Alert, (dot - if (small) 1.5f else 1f) * u, at)
    } else {
        drawCircle(AppTilePalette.Sun, dot * u, at)
    }
}

/** The face's radius. */
private const val FACE = 48f
