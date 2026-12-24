package com.antonchuraev.homesearchchecklist.widget.config

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.lifecycle.lifecycleScope
import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.*
import org.jetbrains.compose.resources.stringResource
import com.antonchuraev.aichecklists.R
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsParams
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.widget.ChecklistWidget
import com.antonchuraev.homesearchchecklist.widget.data.WidgetRepository
import com.antonchuraev.homesearchchecklist.widget.data.WidgetStateManager
import com.antonchuraev.homesearchchecklist.widget.data.pickerItemCount
import com.antonchuraev.homesearchchecklist.widget.postWidgetToast
import com.antonchuraev.homesearchchecklist.widget.runWidgetUpdateGuarded
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskExportSpec
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPlacement
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskRepository
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileBinding
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiSource
import com.antonchuraev.homesearchchecklist.widget.desk.DeskGlanceWidget
import com.antonchuraev.homesearchchecklist.widget.desk.updateDeskWidgets
import com.antonchuraev.homesearchchecklist.widget.desk.DeskWidgetKinds
import com.antonchuraev.homesearchchecklist.widget.desk.DeskWidgetSource
import com.antonchuraev.homesearchchecklist.widget.desk.DeskWidgetSpecCodec
import com.antonchuraev.homesearchchecklist.widget.desk.isPerList
import com.antonchuraev.homesearchchecklist.widget.desk.reportWidgetAdded
import com.antonchuraev.homesearchchecklist.widget.desk.takeInFlightPendingPin
import com.antonchuraev.homesearchchecklist.widget.desk.writeDeskSpec
import androidx.datastore.preferences.core.Preferences
import androidx.glance.appwidget.state.getAppWidgetState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.koin.core.context.GlobalContext

/**
 * Configuration Activity for the checklist widget.
 * Allows user to select which checklist to display in the widget.
 */
class WidgetConfigActivity : ComponentActivity() {

    private var appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    /** Non-null when [appWidgetId] is a desk launcher widget rather than the classic checklist widget. */
    private var deskKind: DeskTileKind? = null

    private val repository: WidgetRepository by lazy {
        GlobalContext.get().get()
    }

    private val stateManager: WidgetStateManager by lazy {
        GlobalContext.get().get()
    }

    private val logger: AppLogger? by lazy {
        GlobalContext.getOrNull()?.getOrNull()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Set result to CANCELED by default (in case user backs out)
        setResult(Activity.RESULT_CANCELED)

        // Get widget ID from intent
        appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        // Desk launcher widgets reach their recipe through this same door (FEATURE_SPEC §10): a pin
        // from the desk adopts the parked recipe, a global kind needs no choice, and a per-list kind
        // picks its list on the screen below.
        deskKind = DeskWidgetKinds.kindOf(this, appWidgetId)
        deskKind?.let { kind ->
            if (kind == DeskTileKind.AiWidget) {
                lifecycleScope.launch { configureAiWidget(adopt = savedInstanceState == null) }
                return
            }
            if (!kind.isPerList) {
                lifecycleScope.launch { completeDeskWidget(kind, binding = null, source = DeskWidgetSource.LauncherPicker) }
                return
            }
            if (savedInstanceState == null) {
                lifecycleScope.launch { adoptPendingDeskPinOrShowPicker(kind) }
                return
            }
        }

        showConfigScreen()
    }

    private fun showConfigScreen() {
        setContent {
            AppTheme {
                ConfigScreen(
                    onChecklistSelected = { checklist ->
                        onChecklistSelected(checklist)
                    },
                    onCancel = { finish() }
                )
            }
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun ConfigScreen(
        onChecklistSelected: (Checklist) -> Unit,
        onCancel: () -> Unit
    ) {
        val checklists by repository.observeAllChecklists().collectAsState(initial = emptyList())

        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(Res.string.widget_config_title)) },
                    navigationIcon = {
                        IconButton(onClick = onCancel) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(Res.string.cancel))
                        }
                    }
                )
            }
        ) { paddingValues ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
            ) {
                if (checklists.isEmpty()) {
                    EmptyChecklistsContent()
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(checklists) { checklist ->
                            ChecklistRow(
                                checklist = checklist,
                                onClick = { onChecklistSelected(checklist) }
                            )
                            HorizontalDivider()
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun ChecklistRow(
        checklist: Checklist,
        onClick: () -> Unit
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp)
            )

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = checklist.name,
                    style = MaterialTheme.typography.bodyLarge
                )
                Text(
                    text = stringResource(Res.string.widget_config_items_count, pickerItemCount(checklist, deskKind)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    @Composable
    private fun EmptyChecklistsContent() {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(48.dp))

            Text(
                text = stringResource(Res.string.widget_config_empty_title),
                style = MaterialTheme.typography.titleMedium
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = stringResource(Res.string.widget_config_empty_description),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    /**
     * An AI widget: one pinned from the desk brings its recipe; one placed over a list chooses another list and keeps
     * the recipe (its list was deleted); any other chooses among the widgets kept in the app.
     */
    private suspend fun configureAiWidget(adopt: Boolean) {
        val kind = DeskTileKind.AiWidget
        val pinned = if (adopt) DeskWidgetSpecCodec.decode(takeInFlightPendingPin(stateManager, kind, logger)) else null
        if (pinned != null) {
            finishDeskWidget(pinned, DeskWidgetSource.DeskExport, fromTile = true)
            return
        }
        val existing = storedDeskSpec(kind)
        val recipe = existing?.recipe
        when {
            existing == null -> showAiWidgets()
            // Newer than this build: it says "Update Gisti" and must come through this door untouched.
            recipe == null -> {
                setResult(Activity.RESULT_OK, Intent().apply { putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId) })
                postWidgetToast(applicationContext, R.string.desk_widget_ai_update)
                finish()
            }
            recipe.source == DeskAiSource.List -> showConfigScreen()
            else -> showAiWidgets()
        }
    }

    private fun showAiWidgets() {
        setContent { AppTheme { AiWidgetsScreen() } }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun AiWidgetsScreen() {
        val kept by remember {
            val desk: DeskRepository? = GlobalContext.getOrNull()?.getOrNull()
            (desk?.observeLayout() ?: flowOf(null))
                .map { layout -> layout?.placements.orEmpty().filter { it.kind == DeskTileKind.AiWidget && it.recipe != null } }
                .catch { e ->
                    logger?.error(TAG, "own widgets not read: ${e.message}", e)
                    emit(emptyList())
                }
        }.collectAsState(initial = null)
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(androidx.compose.ui.res.stringResource(R.string.desk_widget_ai_pick)) },
                    navigationIcon = {
                        IconButton(onClick = { finish() }) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(Res.string.cancel))
                        }
                    },
                )
            },
        ) { paddingValues ->
            LazyColumn(modifier = Modifier.fillMaxSize().padding(paddingValues)) {
                if (kept?.isEmpty() == true) {
                    item {
                        Text(
                            text = androidx.compose.ui.res.stringResource(R.string.desk_widget_ai_pick_empty),
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(32.dp),
                        )
                    }
                }
                items(kept.orEmpty()) { tile ->
                    Text(
                        text = tile.recipe?.title.orEmpty(),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.fillMaxWidth().clickable { onAiWidgetSelected(tile) }.padding(16.dp),
                    )
                    HorizontalDivider()
                }
            }
        }
    }

    private fun onAiWidgetSelected(tile: DeskPlacement) {
        lifecycleScope.launch {
            finishDeskWidget(DeskExportSpec(tile.kind, tile.size, tile.binding, sourceTileId = tile.id, recipe = tile.recipe), DeskWidgetSource.LauncherPicker, fromTile = true)
        }
    }

    /**
     * Some launchers run the configure activity for a widget pinned from the app. The desk already
     * parked its recipe; adopt it silently instead of asking the user to choose the list twice.
     */
    private suspend fun adoptPendingDeskPinOrShowPicker(kind: DeskTileKind) {
        // Only a pin still in flight in this process and of this kind — never a leftover slot, so an add
        // from the launcher picker always reaches the list picker.
        val raw = takeInFlightPendingPin(stateManager, kind, logger)
        val spec = DeskWidgetSpecCodec.decode(raw)
        if (spec != null) {
            finishDeskWidget(spec, DeskWidgetSource.DeskExport)
        } else {
            showConfigScreen()
        }
    }

    /**
     * Stores a desk recipe for [kind] — [binding] `null` for global kinds — keeping the size, the source
     * tile and the AI recipe the widget already had (re-choosing a list after "Removed from Gisti").
     */
    private suspend fun completeDeskWidget(kind: DeskTileKind, binding: DeskTileBinding?, source: DeskWidgetSource) {
        val existing = storedDeskSpec(kind)
        val spec = DeskExportSpec(
            kind = kind,
            size = existing?.size ?: kind.defaultSize,
            binding = binding ?: DeskTileBinding.None,
            sourceTileId = existing?.sourceTileId,
            recipe = existing?.recipe,
        )
        finishDeskWidget(spec, source)
    }

    /** What the widget already has, or null for a new one. */
    private suspend fun storedDeskSpec(kind: DeskTileKind): DeskExportSpec? =
        runCatching {
            val glanceId = GlanceAppWidgetManager(this).getGlanceIdBy(appWidgetId)
            DeskWidgetSpecCodec.decode(
                DeskGlanceWidget().getAppWidgetState<Preferences>(this, glanceId)[DeskGlanceWidget.SPEC_KEY],
            )
        }.onFailure {
            if (it is CancellationException) throw it
            // Fallback below (default size, no source tile) is fine; still worth knowing why.
            logger?.warning(TAG, "existing desk spec read failed for $appWidgetId: ${it.message}")
        }.getOrNull()?.takeIf { it.kind == kind }

    /** @param fromTile see [writeDeskSpec]. */
    private suspend fun finishDeskWidget(spec: DeskExportSpec, source: DeskWidgetSource, fromTile: Boolean = false) {
        val saved = runCatching {
            val glanceId = GlanceAppWidgetManager(this).getGlanceIdBy(appWidgetId)
            writeDeskSpec(this, glanceId, spec, fromTile)
            glanceId
        }.onFailure {
            if (it is CancellationException) throw it
            logger?.error(TAG, "desk widget config save failed: ${it.message}", it)
        }.getOrNull()
        if (saved == null) {
            // Nothing stored: RESULT_CANCELED lets the launcher remove the empty widget, and the user
            // hears why instead of finding a blank tile.
            postWidgetToast(applicationContext, R.string.desk_widget_config_save_failed)
            finish()
            return
        }
        reportWidgetAdded(stateManager, GlobalContext.getOrNull()?.getOrNull(), appWidgetId, spec, source, logger)
        // Same guard and same RESULT_OK-after-degrade reasoning as onChecklistSelected below.
        runWidgetUpdateGuarded(
            tag = TAG,
            logger = logger,
            onDegraded = { postWidgetToast(applicationContext, R.string.widget_config_saved_refresh_failed) },
        ) {
            updateDeskWidgets(this@WidgetConfigActivity, saved)
        }
        setResult(Activity.RESULT_OK, Intent().apply { putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId) })
        finish()
    }

    private fun onChecklistSelected(checklist: Checklist) {
        deskKind?.let { kind ->
            lifecycleScope.launch {
                completeDeskWidget(kind, DeskTileBinding.Checklist(checklist.id), DeskWidgetSource.LauncherPicker)
            }
            return
        }
        lifecycleScope.launch {
            // Save selection
            stateManager.setSelectedChecklistId(appWidgetId, checklist.id)

            // Adoption analytics: emit widget_added once per widget instance (first bind only).
            runCatching {
                if (stateManager.markAdoptedIfNew(appWidgetId)) {
                    GlobalContext.getOrNull()?.getOrNull<AnalyticsTracker>()?.event(
                        AnalyticsEvents.Widget.ADDED,
                        mapOf(AnalyticsParams.CHECKLIST_ID to checklist.id.toString()),
                    )
                }
            }

            // Update widget. Guarded because this is the first Glance update of the session, i.e.
            // the first WorkManager.getInstance() call — see runWidgetUpdateGuarded. Unguarded, a
            // NoSuchMethodError here would kill the process BEFORE setResult/finish below, leaving
            // the placement half-done with nothing logged.
            runWidgetUpdateGuarded(
                tag = TAG,
                logger = logger,
                onDegraded = {
                    postWidgetToast(applicationContext, R.string.widget_config_saved_refresh_failed)
                },
            ) {
                val glanceId = GlanceAppWidgetManager(this@WidgetConfigActivity)
                    .getGlanceIdBy(appWidgetId)
                ChecklistWidget().update(this@WidgetConfigActivity, glanceId)
            }

            // Return result. RESULT_OK even after a degraded refresh: the selection is already
            // persisted, and RESULT_CANCELED would make the host DELETE the widget the user just
            // placed — losing their choice on top of the failed render.
            val resultValue = Intent().apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            }
            setResult(Activity.RESULT_OK, resultValue)
            finish()
        }
    }

    private companion object {
        const val TAG = "Widget"
    }
}
