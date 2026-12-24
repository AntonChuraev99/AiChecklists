package com.antonchuraev.homesearchchecklist.widget.desk

import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.layout.size
import com.antonchuraev.aichecklists.R
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTileColors
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.drawClockFace
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.drawEmptyClock

// The clock of the "Next reminder" launcher widget. Its hands show the present and move without the app: they are
// the system's AnalogClock, in the launcher's own process. The face under it is a picture, and on its rim stands
// the reminder: the hour hand comes to the mark when the time does.
//
// AnalogClock takes its drawables from the layout on every Android; the methods that change or tint them over
// RemoteViews are there from Android 12 only, so the hands have their colour in the drawables themselves.

/** The mark and the face are drawn by the app's own tile code. */
internal typealias DeskClockMark = com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskClockMark

/** Under this many dp the hands are thicker and only four hours are marked. */
private const val SMALL_CLOCK_DP = 40f

/** The clock [sizeDp] across, at most 72; without a [mark] a dashed face with no hands: nothing is coming. */
@Composable
internal fun ReminderClock(colors: AppTileColors, mark: DeskClockMark?, sizeDp: Float) {
    val modifier = GlanceModifier.size(sizeDp.dp)
    if (mark == null) {
        Drawn(sizeDp, sizeDp, null, modifier) { drawEmptyClock(colors) }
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
