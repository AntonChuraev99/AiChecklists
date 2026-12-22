package com.antonchuraev.homesearchchecklist.widget.desk

import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.appwidget.updateAll
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.koin.core.context.GlobalContext

/**
 * The moment the desk widgets are drawn for. An update must [renew] it, or it draws nothing new: while a widget's
 * Glance session lives, `GlanceAppWidget.update` only reads the widget's stored state again, finds the same recipe
 * and composes nothing, so what the content took from the clock on its first composition stayed (yesterday's "2 left"
 * the next morning). The content reads [current] and so follows every update, whatever caused it.
 */
internal object DeskWidgetMoment {

    /** Not a data class: two updates in one millisecond are two moments. */
    class Moment(val millis: Long)

    /** Replaced in tests only. */
    @Volatile
    var clock: () -> Long = System::currentTimeMillis

    private val moments = MutableStateFlow(Moment(clock()))
    val current: StateFlow<Moment> = moments.asStateFlow()

    fun renew() {
        moments.value = Moment(clock())
    }
}

/** Draws the placed desk widgets [ids] anew, for the present moment and their present sizes. */
suspend fun updateDeskWidgets(context: Context, vararg ids: GlanceId) {
    DeskWidgetMoment.renew()
    ids.forEach { DeskGlanceWidget().update(context, it) }
}

/** [updateDeskWidgets] for every placed desk widget. */
suspend fun updateAllDeskWidgets(context: Context) {
    DeskWidgetMoment.renew()
    DeskGlanceWidget().updateAll(context)
}

/**
 * The sizes the launcher shows the widget at, one for each way the phone can be held; empty before Android 12, whose
 * launchers tell only a range.
 */
internal fun deskWidgetCells(context: Context, appWidgetId: Int): List<DpSize> =
    runCatching { deskWidgetCells(AppWidgetManager.getInstance(context).getAppWidgetOptions(appWidgetId)) }
        .logDeskFailure(GlobalContext.getOrNull()?.getOrNull<AppLogger>(), "getAppWidgetOptions($appWidgetId) failed")
        .getOrDefault(emptyList())

internal fun deskWidgetCells(options: Bundle?): List<DpSize> {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return emptyList()
    @Suppress("DEPRECATION")
    val sizes = options?.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)
    return sizes.orEmpty().map { DpSize(it.width.dp, it.height.dp) }
}
