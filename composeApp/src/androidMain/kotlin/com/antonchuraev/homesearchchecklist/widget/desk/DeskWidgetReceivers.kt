package com.antonchuraev.homesearchchecklist.widget.desk

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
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
 * ([DeskWidgetKinds.kindOf]), so [updateAllDeskWidgets] refreshes every desk widget.
 *
 * Glance deletes a widget's own state file when it is removed; [onDeleted] only clears the
 * analytics adoption marker, like the classic receiver.
 */
abstract class DeskWidgetReceiver : GlanceAppWidgetReceiver() {

    override val glanceAppWidget: GlanceAppWidget = DeskGlanceWidget()

    /** Whatever the system sends (an update, a new size), the widget is drawn for now. */
    override fun onReceive(context: Context, intent: Intent) {
        DeskWidgetMoment.renew()
        super.onReceive(context, intent)
    }

    /**
     * A resize to another step the launcher does alone, and from Android 13 Glance leaves it at that. But a widget is
     * composed for its own size ([deskDrawnSize]), so it is drawn anew.
     */
    override fun onAppWidgetOptionsChanged(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle) {
        if (Build.VERSION.SDK_INT > Build.VERSION_CODES.S) {
            onUpdate(context, appWidgetManager, intArrayOf(appWidgetId))
        } else {
            super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        }
    }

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

/** A kind that shows the time of day or a date: it has the [DeskWidgetAlarm]s while it is placed. */
abstract class DeskTimedWidgetReceiver : DeskWidgetReceiver() {

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        DeskWidgetAlarm.sync(context)
    }

    /** Also after a reboot, which drops the alarms. */
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        DeskWidgetAlarm.sync(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        DeskWidgetAlarm.sync(context)
    }
}

class DeskTodayWidgetReceiver : DeskTimedWidgetReceiver()
class DeskNextReminderWidgetReceiver : DeskTimedWidgetReceiver()
class DeskChecklistWidgetReceiver : DeskTimedWidgetReceiver()
class DeskProgressWidgetReceiver : DeskWidgetReceiver()
class DeskWeekAheadWidgetReceiver : DeskTimedWidgetReceiver()
class DeskQuickCaptureWidgetReceiver : DeskWidgetReceiver()
class DeskProjectsWidgetReceiver : DeskWidgetReceiver()
class DeskAiWidgetReceiver : DeskTimedWidgetReceiver()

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
        DeskTileKind.AiWidget to DeskAiWidgetReceiver::class.java,
    )

    /** False for a kind the desk has and the launcher does not: such a tile cannot be pinned. */
    fun hasReceiver(kind: DeskTileKind): Boolean = kind in receivers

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
