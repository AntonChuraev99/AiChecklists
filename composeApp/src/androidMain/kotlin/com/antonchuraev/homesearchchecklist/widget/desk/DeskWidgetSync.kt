package com.antonchuraev.homesearchchecklist.widget.desk

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidgetManager
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.datastore.api.DeskPrefsRepository
import com.antonchuraev.homesearchchecklist.widget.data.WidgetRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onEach
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Pushes changes made INSIDE the app to the placed desk widgets — the export sheet promises "updates
 * when your lists change" (DESIGN_SPEC §5.4) — and re-colours them when "Match wallpaper" flips
 * (FEATURE_SPEC §10: a change of the setting triggers `updateAll`).
 *
 * Started once per process from the first foreground (`MainActivity`), never from a background wake:
 * a widget refresh builds WorkManager (see `GistiAndroidApplication.workManagerConfiguration`), which
 * a process woken for an alarm must not do for nothing. Ticks made ON the launcher refresh widgets
 * themselves (`ToggleItemActivity`).
 */
object DeskWidgetSync {

    private val started = AtomicBoolean(false)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** How long a burst of writes (a sync pull, a multi-item edit) is let settle before one refresh. */
    private const val SETTLE_MILLIS = 1_500L

    @OptIn(FlowPreview::class)
    fun start(context: Context, repository: WidgetRepository, prefs: DeskPrefsRepository, logger: AppLogger?) {
        if (!started.compareAndSet(false, true)) return
        val appContext = context.applicationContext

        val dataChanges = merge(
            repository.observeDeskTasks().map { it.hashCode() }.distinctUntilChanged().drop(1),
            repository.observeProjectSummaries().map { it.hashCode() }.distinctUntilChanged().drop(1),
        ).debounce(SETTLE_MILLIS)
        val colourChanges = prefs.glanceMatchWallpaper.distinctUntilChanged().drop(1).map { it.hashCode() }

        merge(dataChanges, colourChanges)
            .onEach {
                val placed = runCatching {
                    GlanceAppWidgetManager(appContext).getGlanceIds(DeskGlanceWidget::class.java)
                }.getOrElse { e ->
                    logger?.error(DeskGlanceWidget.TAG, "desk widget lookup failed: ${e.message}", e)
                    emptyList()
                }
                if (placed.isNotEmpty()) refreshAllDeskWidgets(appContext, logger)
            }
            .catch { e -> logger?.error(DeskGlanceWidget.TAG, "desk widget sync stopped: ${e.message}", e) }
            .launchIn(scope)
    }
}
