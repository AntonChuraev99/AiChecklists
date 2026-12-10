package com.antonchuraev.homesearchchecklist.widget.desk

import android.content.Context
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceTheme
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.appwidget.updateAll
import androidx.glance.currentState
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.datastore.api.DeskPrefsRepository
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskExportSpec
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.widget.data.WidgetRepository
import com.antonchuraev.homesearchchecklist.widget.data.WidgetStateManager
import com.antonchuraev.homesearchchecklist.widget.ui.GistiGlanceColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import org.koin.core.context.GlobalContext

/**
 * The ONE Glance widget behind every desk launcher widget (FEATURE_SPEC §10, DESIGN_SPEC §5.4). Each
 * kind has its own receiver (picker entry), all running this class; the kind comes from the widget's
 * provider and its recipe ([DeskExportSpec]) from its own Glance state under [SPEC_KEY] — a copy of
 * the desk tile, not a link to it, so removing the tile never breaks a placed widget.
 *
 * Colour: "Match wallpaper" on and API 31+ → dynamic palette, else the warm [GistiGlanceColors]; every
 * bar's track goes through [GistiGlanceColors.trackRole]. A change of the setting reaches widgets
 * through [refreshAllDeskWidgets] (called by [DeskWidgetSync]) and, while a session is live, through
 * the flow collected below.
 */
class DeskGlanceWidget : GlanceAppWidget() {

    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override val sizeMode: SizeMode = SizeMode.Responsive(RESPONSIVE_SIZES)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val koin = GlobalContext.getOrNull()
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        val providerKind = DeskWidgetKinds.kindOf(context, appWidgetId)
        if (koin == null) {
            provideContent { GlanceTheme(colors = GistiGlanceColors.warm) { DeskMessageContent(DeskMessage.Loading) } }
            return
        }
        val repository: WidgetRepository = koin.get()
        val stateManager: WidgetStateManager = koin.get()
        val prefs: DeskPrefsRepository = koin.get()
        val logger: AppLogger? = koin.getOrNull()

        val storedRaw = getAppWidgetState<Preferences>(context, id)[SPEC_KEY]
        if (storedRaw != null && DeskWidgetSpecCodec.decode(storedRaw) == null) {
            logger?.warning(TAG, "unreadable desk widget spec for $appWidgetId: $storedRaw")
        }
        // What this session starts from when its own state is still empty. Kept in memory too: a state
        // write made here is not guaranteed to be visible to this session's currentState().
        var initialSpec: DeskExportSpec? = null
        if (storedRaw == null && providerKind != null) {
            val analytics: AnalyticsTracker? = koin.getOrNull()
            initialSpec = adoptPendingPin(context, id, appWidgetId, providerKind, stateManager, analytics, logger)
            // A global kind dropped from the launcher picker has no configure step: its recipe is the
            // provider's kind at its default size, stored now so it is a real copy like any other.
            if (initialSpec == null && !providerKind.isPerList) {
                initialSpec = effectiveDeskSpec(null, providerKind)?.also { spec ->
                    runCatching { writeDeskSpec(context, id, spec) }.logDeskFailure(logger, "default desk spec write failed")
                    reportWidgetAdded(stateManager, analytics, appWidgetId, spec, DeskWidgetSource.LauncherPicker, logger)
                }
            }
        }
        val fallbackSpec = initialSpec

        provideContent {
            val stored = DeskWidgetSpecCodec.decode(currentState(SPEC_KEY)) ?: fallbackSpec
            val spec = effectiveDeskSpec(stored, providerKind)
            val kind = spec?.kind ?: providerKind ?: DeskTileKind.Checklist
            val matchWallpaper by remember { prefs.glanceMatchWallpaper }.collectAsState(initial = true)
            val target by remember(spec) {
                flow { emit(resolveDeskWidgetTarget(spec, repository)) }
            }.collectAsState(initial = null)
            val data by remember(kind, target) { repository.observeDeskWidgetData(kind, target) }
                .collectAsState(initial = null)

            val removedReason = (target as? DeskWidgetTarget.Removed)?.reason
                ?: ((data as? DeskWidgetData.OneList)?.list?.takeIf { it.notFound }?.let { "checklist ${it.checklistId} deleted" })
            LaunchedEffect(removedReason) {
                if (removedReason != null) logger?.warning(TAG, "desk widget $appWidgetId shows Removed: $removedReason")
            }

            GlanceTheme(colors = GistiGlanceColors.select(matchWallpaper)) {
                DeskWidgetContent(
                    kind = kind,
                    target = target,
                    data = data,
                    trackColor = GistiGlanceColors.trackColor(GistiGlanceColors.trackRole(matchWallpaper)),
                )
            }
        }
    }

    /**
     * A widget pinned from the desk may render before the launcher's success callback lands (or the
     * launcher never sends one). Adopt the parked recipe here when it is fresh and of this kind.
     */
    private suspend fun adoptPendingPin(
        context: Context,
        id: GlanceId,
        appWidgetId: Int,
        kind: DeskTileKind,
        stateManager: WidgetStateManager,
        analytics: AnalyticsTracker?,
        logger: AppLogger?,
    ): DeskExportSpec? {
        val raw = takeInFlightPendingPin(stateManager, kind, logger) ?: return null
        val spec = DeskWidgetSpecCodec.decode(raw) ?: return null
        runCatching { writeDeskSpec(context, id, spec) }.logDeskFailure(logger, "pending pin adopt failed")
        reportWidgetAdded(stateManager, analytics, appWidgetId, spec, DeskWidgetSource.DeskExport, logger)
        return spec
    }

    companion object {
        internal const val TAG = "DeskWidget"

        /** The widget's own copy of its recipe ([DeskWidgetSpecCodec] string). */
        val SPEC_KEY = stringPreferencesKey("desk_export_spec")

        /**
         * A parked pin older than this cannot belong to a live request (the pinner gives up after
         * [AndroidDeskWidgetPinner.MAX_WAIT_MILLIS]); it is dropped, never adopted.
         */
        const val PENDING_PIN_MAX_AGE_MILLIS: Long = AndroidDeskWidgetPinner.MAX_WAIT_MILLIS + 60_000L

        /**
         * DESIGN_SPEC §5.4 breakpoints — Small ≥ 110×40 · Square ≥ 110×110 · Wide ≥ 250×40 ·
         * Large ≥ 250×110 — plus two taller Large buckets so list widgets get more rows when the
         * user stretches them.
         */
        val RESPONSIVE_SIZES: Set<DpSize> = setOf(
            DpSize(110.dp, 40.dp),
            DpSize(110.dp, 110.dp),
            DpSize(250.dp, 40.dp),
            DpSize(250.dp, 110.dp),
            DpSize(250.dp, 180.dp),
            DpSize(250.dp, 250.dp),
        )
    }
}

/**
 * Takes the parked pin for a widget of [kind] — only while its request is still in flight in this
 * process and only for the same kind, so a widget added from the launcher picker later can never
 * inherit an export's recipe (the pinner also clears the slot when its request ends without a pin).
 */
suspend fun takeInFlightPendingPin(stateManager: WidgetStateManager, kind: DeskTileKind, logger: AppLogger?): String? =
    runCatching {
        stateManager.takePendingPin(System.currentTimeMillis(), DeskGlanceWidget.PENDING_PIN_MAX_AGE_MILLIS) { token, spec ->
            AndroidDeskWidgetPinner.isInFlight(token) && DeskWidgetSpecCodec.decode(spec)?.kind == kind
        }
    }.logDeskFailure(logger, "pending pin read failed").getOrNull()

/** Where a placed desk widget came from — `widget_added.source` (FEATURE_SPEC §12). */
enum class DeskWidgetSource(val value: String) {
    DeskExport(com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents.Widget.SOURCE_DESK_EXPORT),
    LauncherPicker(com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents.Widget.SOURCE_LAUNCHER_PICKER),
}

/** Writes [spec] into the widget's own Glance state. The caller refreshes the widget. */
suspend fun writeDeskSpec(context: Context, id: GlanceId, spec: DeskExportSpec) {
    updateAppWidgetState(context, id) { prefs -> prefs[DeskGlanceWidget.SPEC_KEY] = DeskWidgetSpecCodec.encode(spec) }
}

/** `widget_added` once per appWidgetId, with the desk dimensions (FEATURE_SPEC §12). */
suspend fun reportWidgetAdded(
    stateManager: WidgetStateManager,
    analytics: AnalyticsTracker?,
    appWidgetId: Int,
    spec: DeskExportSpec,
    source: DeskWidgetSource,
    logger: AppLogger?,
) {
    runCatching {
        if (stateManager.markAdoptedIfNew(appWidgetId)) {
            analytics?.event(
                AnalyticsEvents.Widget.ADDED,
                mapOf(
                    AnalyticsEvents.Desk.PARAM_SOURCE to source.value,
                    AnalyticsEvents.Desk.PARAM_KIND to spec.kind.name,
                    AnalyticsEvents.Desk.PARAM_SIZE to spec.size.name,
                ),
            )
        }
    }.logDeskFailure(logger, "widget_added report failed")
}

/** Refreshes every placed desk widget. Glance-update failures are logged, never thrown. */
suspend fun refreshAllDeskWidgets(context: Context, logger: AppLogger?): Boolean {
    val failure = runCatching { DeskGlanceWidget().updateAll(context) }.exceptionOrNull() ?: return true
    if (failure is CancellationException) throw failure
    logger?.error(DeskGlanceWidget.TAG, "desk widgets refresh failed: ${failure.message}", failure)
    return false
}

/**
 * The preview the system pin dialog shows (`EXTRA_APPWIDGET_PREVIEW`, built by
 * `requestPinGlanceAppWidget`): the same content as the placed widget, from data read once.
 */
class DeskGlancePreviewWidget(private val spec: DeskExportSpec) : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Single

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val koin = GlobalContext.getOrNull()
        val repository: WidgetRepository? = koin?.getOrNull()
        val prefs: DeskPrefsRepository? = koin?.getOrNull()
        val logger: AppLogger? = koin?.getOrNull()
        val matchWallpaper = runCatching { prefs?.glanceMatchWallpaper?.first() }
            .logDeskFailure(logger, "pin preview: Match wallpaper read failed, using dynamic", asError = false)
            .getOrNull() ?: true
        val target = repository?.let { resolveDeskWidgetTarget(spec, it) }
        val data = repository?.let { repo ->
            runCatching { repo.observeDeskWidgetData(spec.kind, target).first() }
                .logDeskFailure(logger, "pin preview: data load failed")
                .getOrNull()
        }
        provideContent {
            GlanceTheme(colors = GistiGlanceColors.select(matchWallpaper)) {
                DeskWidgetContent(
                    kind = spec.kind,
                    target = target,
                    data = data,
                    trackColor = GistiGlanceColors.trackColor(GistiGlanceColors.trackRole(matchWallpaper)),
                )
            }
        }
    }
}
