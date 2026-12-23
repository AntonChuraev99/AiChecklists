package com.antonchuraev.homesearchchecklist.widget.desk

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.appwidget.updateAll
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppLanguage
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPlacement
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.widget.ChecklistWidget
import com.antonchuraev.homesearchchecklist.widget.data.WidgetRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onEach
import kotlinx.datetime.TimeZone
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Pushes changes made INSIDE the app to the placed desk widgets — the export sheet promises "updates
 * when your lists change" (DESIGN_SPEC §5.4). Their colours are constant (R6), so no setting re-colours them;
 * a change of the app's language redraws them and the classic widget.
 *
 * Started once per process from the first foreground (`MainActivity`), never from a background wake:
 * a widget refresh builds WorkManager (see `GistiAndroidApplication.workManagerConfiguration`), which
 * a process woken for an alarm must not do for nothing. Ticks made ON the launcher refresh widgets
 * themselves (`ToggleItemActivity`), and so does a reminder that rings ([DeskWidgetAlarm.reminderFired]).
 */
object DeskWidgetSync {

    private val started = AtomicBoolean(false)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** How long a burst of writes (a sync pull, a multi-item edit) is let settle before one refresh. */
    private const val SETTLE_MILLIS = 1_500L

    /** @param tiles the desk's own tiles: a placed AI widget follows the one it was made from. */
    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    fun start(context: Context, repository: WidgetRepository, languages: Flow<AppLanguage>, logger: AppLogger?, tiles: Flow<List<DeskPlacement>> = emptyFlow()) {
        if (!started.compareAndSet(false, true)) return
        val appContext = context.applicationContext

        val aiTiles = tiles.map { all -> all.filter { it.kind == DeskTileKind.AiWidget } }.distinctUntilChanged()
        aiTiles
            .onEach { followTiles(appContext, it, logger) }
            .catch { e -> logger?.error(DeskGlanceWidget.TAG, "own widgets no longer follow their tiles: ${e.message}", e) }
            .launchIn(scope)
        // The lists below hold default fills only, and an AI widget counts the ticks of every fill.
        val ticks = aiTiles
            .map { kept ->
                kept.isNotEmpty() || runCatching { DeskWidgetAlarm.placed(appContext, listOf(DeskTileKind.AiWidget)).isNotEmpty() }
                    .logDeskFailure(logger, "placed own widgets not read").getOrDefault(false)
            }
            .distinctUntilChanged()
            .flatMapLatest { counted ->
                if (counted) repository.observeCompletedSince(dayStartMillis(System.currentTimeMillis(), TimeZone.currentSystemDefault())) else emptyFlow()
            }

        val language = languages.distinctUntilChanged().drop(1).onEach {
            runCatching { ChecklistWidget().updateAll(appContext) }.logDeskFailure(logger, "classic widget language refresh failed")
        }
        merge(
            language.map { it.hashCode() },
            repository.observeDeskTasks().map { it.hashCode() }.distinctUntilChanged().drop(1),
            repository.observeProjectSummaries().map { it.hashCode() }.distinctUntilChanged().drop(1),
            ticks.map { it.hashCode() }.distinctUntilChanged().drop(1),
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

    /** Gives every placed AI widget the recipe and the list its tile has now ([followTile]) and draws the changed ones. */
    private suspend fun followTiles(context: Context, tiles: List<DeskPlacement>, logger: AppLogger?) {
        runCatching {
            val manager = GlanceAppWidgetManager(context)
            val changed = DeskWidgetAlarm.placed(context, listOf(DeskTileKind.AiWidget)).map { manager.getGlanceIdBy(it) }.filter { followTile(context, it, tiles) }
            if (changed.isNotEmpty()) updateDeskWidgets(context, *changed.toTypedArray())
        }.logDeskFailure(logger, "own widgets did not follow their tiles")
    }
}

/**
 * Stores what the AI widget [id] takes from its tile; true = it must be redrawn. A widget placed before the tile's list
 * was remembered keeps the list it has, and follows the tile from its next change on.
 */
internal suspend fun followTile(context: Context, id: GlanceId, tiles: List<DeskPlacement>): Boolean {
    val state = DeskGlanceWidget().getAppWidgetState<Preferences>(context, id)
    val spec = DeskWidgetSpecCodec.decode(state[DeskGlanceWidget.SPEC_KEY]) ?: return false
    val taken = DeskWidgetSpecCodec.decode(state[DeskGlanceWidget.TILE_BINDING_KEY])?.binding
    val next = updatedDeskSpec(spec, tiles, taken)
    if (next != null) {
        writeDeskSpec(context, id, next, fromTile = true)
        return true
    }
    val tile = followedDeskTile(spec, tiles)
    if (taken == null && tile != null && tile.binding.isSettled) {
        val seen = spec.copy(binding = tile.binding, recipe = null)
        updateAppWidgetState(context, id) { prefs -> prefs[DeskGlanceWidget.TILE_BINDING_KEY] = DeskWidgetSpecCodec.encode(seen) }
    }
    return false
}
