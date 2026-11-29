package com.antonchuraev.homesearchchecklist.widget.desk

import android.appwidget.AppWidgetManager
import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.widget.data.WidgetStateManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.koin.core.context.GlobalContext

/**
 * One receiver per desk kind = one entry in the launcher's widget picker (DESIGN_SPEC §3, §5.4). They
 * all run the SAME [DeskGlanceWidget]; the kind of a placed widget is read back from its provider
 * ([DeskWidgetKinds.kindOf]), so `DeskGlanceWidget().updateAll(context)` refreshes every desk widget.
 *
 * Glance deletes a widget's own state file when it is removed; [onDeleted] only clears the
 * analytics adoption marker, like the classic receiver.
 */
abstract class DeskWidgetReceiver : GlanceAppWidgetReceiver() {

    override val glanceAppWidget: GlanceAppWidget = DeskGlanceWidget()

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        val koin = GlobalContext.getOrNull() ?: return
        val stateManager = koin.getOrNull<WidgetStateManager>() ?: return
        val logger = koin.getOrNull<AppLogger>()
        cleanupScope.launch {
            appWidgetIds.forEach { id ->
                runCatching { stateManager.clearWidget(id) }
                    .logDeskFailure(logger, "adoption marker cleanup failed for $id", asError = false)
            }
        }
    }

    private companion object {
        val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}

class DeskTodayWidgetReceiver : DeskWidgetReceiver()
class DeskNextReminderWidgetReceiver : DeskWidgetReceiver()
class DeskChecklistWidgetReceiver : DeskWidgetReceiver()
class DeskProgressWidgetReceiver : DeskWidgetReceiver()
class DeskWeekAheadWidgetReceiver : DeskWidgetReceiver()
class DeskQuickCaptureWidgetReceiver : DeskWidgetReceiver()
class DeskProjectsWidgetReceiver : DeskWidgetReceiver()

/** Desk kind ⇄ launcher provider. The only place the mapping lives. */
object DeskWidgetKinds {

    private val receivers: Map<DeskTileKind, Class<out DeskWidgetReceiver>> = mapOf(
        DeskTileKind.Today to DeskTodayWidgetReceiver::class.java,
        DeskTileKind.NextReminder to DeskNextReminderWidgetReceiver::class.java,
        DeskTileKind.Checklist to DeskChecklistWidgetReceiver::class.java,
        DeskTileKind.Progress to DeskProgressWidgetReceiver::class.java,
        DeskTileKind.WeekAhead to DeskWeekAheadWidgetReceiver::class.java,
        DeskTileKind.QuickCapture to DeskQuickCaptureWidgetReceiver::class.java,
        DeskTileKind.Projects to DeskProjectsWidgetReceiver::class.java,
    )

    fun receiverFor(kind: DeskTileKind): Class<out DeskWidgetReceiver> = receivers.getValue(kind)

    fun kindForReceiverClassName(className: String?): DeskTileKind? =
        receivers.entries.firstOrNull { it.value.name == className }?.key

    /** The desk kind of a placed widget, or null when [appWidgetId] is not a desk widget. */
    fun kindOf(context: Context, appWidgetId: Int): DeskTileKind? {
        val info = runCatching { AppWidgetManager.getInstance(context).getAppWidgetInfo(appWidgetId) }
            .logDeskFailure(GlobalContext.getOrNull()?.getOrNull<AppLogger>(), "getAppWidgetInfo($appWidgetId) failed")
            .getOrNull()
        return kindForReceiverClassName(info?.provider?.className)
    }
}
