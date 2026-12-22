package com.antonchuraev.homesearchchecklist.widget.desk

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.updateAll
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppLanguage
import com.antonchuraev.homesearchchecklist.widget.ChecklistWidget
import com.antonchuraev.homesearchchecklist.widget.data.WidgetRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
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
 * when your lists change" (DESIGN_SPEC §5.4). Their colours are constant (R6), so no setting re-colours them;
 * a change of the app's language redraws them and the classic widget.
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

    /** No replay on purpose: a reminder that rang before [start] must not refresh anything. */
    private val firedReminders = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /**
     * An item's one-shot reminder rang. That writes nothing (the task keeps its date), so the task flow
     * stays silent, while "Next reminder" has to say that it was missed. Does nothing unless [start] ran in this process:
     * an alarm never starts the sync.
     */
    fun reminderFired() {
        firedReminders.tryEmit(Unit)
    }

    @OptIn(FlowPreview::class)
    fun start(context: Context, repository: WidgetRepository, languages: Flow<AppLanguage>, logger: AppLogger?) {
        if (!started.compareAndSet(false, true)) return
        val appContext = context.applicationContext

        val language = languages.distinctUntilChanged().drop(1).onEach {
            runCatching { ChecklistWidget().updateAll(appContext) }.logDeskFailure(logger, "classic widget language refresh failed")
        }
        merge(
            language.map { it.hashCode() },
            repository.observeDeskTasks().map { it.hashCode() }.distinctUntilChanged().drop(1),
            repository.observeProjectSummaries().map { it.hashCode() }.distinctUntilChanged().drop(1),
            firedReminders,
        )
            .debounce(SETTLE_MILLIS)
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
