package com.antonchuraev.homesearchchecklist.widget.desk

import android.app.Activity
import android.app.Application
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.glance.appwidget.GlanceAppWidgetManager
import com.antonchuraev.aichecklists.R
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskExportOutcome
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskExportSpec
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskWidgetPinner
import com.antonchuraev.homesearchchecklist.widget.data.WidgetStateManager
import com.antonchuraev.homesearchchecklist.widget.postWidgetToast
import com.antonchuraev.homesearchchecklist.widget.runWidgetUpdateGuarded
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.core.context.GlobalContext
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Android [DeskWidgetPinner]: `requestPinGlanceAppWidget` (= `AppWidgetManager.requestPinAppWidget`
 * with `EXTRA_APPWIDGET_PREVIEW` rendered from [DeskGlancePreviewWidget]) on the kind's receiver.
 *
 * Outcomes:
 * - the launcher's success callback ([DeskPinCallbackReceiver]) → [DeskExportOutcome.Pinned];
 * - the system dialog closed without it → [DeskExportOutcome.Cancelled]. The platform sends nothing on
 *   a refusal, so "closed" is read as: one of our activities paused for the dialog and resumed, and no
 *   callback arrived within [CALLBACK_GRACE_MILLIS] (some launchers deliver it just after the resume);
 *   [MAX_WAIT_MILLIS] bounds a dialog left open forever;
 * - pinning not supported / the request refused by the system → [DeskExportOutcome.Unsupported];
 * - anything thrown → `AppLogger.error` + [DeskExportOutcome.Failed].
 *
 * The recipe is parked in [WidgetStateManager.setPendingPin] for the duration of the request only, so a
 * widget that renders (or a configure activity that runs) before the callback lands can adopt it.
 * Adoption requires the slot's request to be IN FLIGHT ([isInFlight]) and of the same kind, and the slot
 * is cleared whenever the request ends without a pin (Cancelled / Unsupported / Failed / coroutine
 * cancelled) — so a later add from the launcher picker can never inherit an export's list. A late
 * success callback after Cancelled does not need the slot: it carries its own recipe in its intent.
 */
class AndroidDeskWidgetPinner(
    private val context: Context,
    private val stateManager: WidgetStateManager,
    private val logger: AppLogger,
    private val clock: () -> Long = System::currentTimeMillis,
) : DeskWidgetPinner {

    override fun isPinSupported(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        return runCatching { AppWidgetManager.getInstance(context).isRequestPinAppWidgetSupported }
            .onFailure { logger.error(TAG, "isRequestPinAppWidgetSupported failed: ${it.message}", it) }
            .getOrDefault(false)
    }

    override suspend fun hasPlacedWidget(): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val manager = AppWidgetManager.getInstance(context)
            manager.installedProviders.any { info ->
                info.provider.packageName == context.packageName && manager.getAppWidgetIds(info.provider).isNotEmpty()
            }
        }
            .onFailure { logger.error(TAG, "placed widgets not read, assuming there is one: ${it.message}", it) }
            .getOrDefault(true)
    }

    override suspend fun requestPin(spec: DeskExportSpec): DeskExportOutcome {
        if (!isPinSupported()) return DeskExportOutcome.Unsupported
        if (!DeskWidgetKinds.hasReceiver(spec.kind)) {
            logger.warning(TAG, "no launcher provider for ${spec.kind} — not pinned")
            return DeskExportOutcome.Unsupported
        }
        val token = UUID.randomUUID().toString()
        val callback = CompletableDeferred<DeskExportOutcome>()
        pending[token] = callback
        val dialogClosed = CompletableDeferred<Unit>()
        val app = context.applicationContext as? Application
        val watcher = DialogWatcher(dialogClosed)
        app?.registerActivityLifecycleCallbacks(watcher)
        var outcome: DeskExportOutcome? = null
        try {
            outcome = runCatching {
                val encoded = DeskWidgetSpecCodec.encode(spec)
                stateManager.setPendingPin(token, encoded, clock())
                if (!sendRequest(spec, encoded, token)) return@runCatching DeskExportOutcome.Unsupported
                withTimeoutOrNull(MAX_WAIT_MILLIS) {
                    select {
                        callback.onAwait { it }
                        dialogClosed.onAwait {
                            withTimeoutOrNull(CALLBACK_GRACE_MILLIS) { callback.await() } ?: DeskExportOutcome.Cancelled
                        }
                    }
                } ?: DeskExportOutcome.Cancelled
            }.getOrElse { e ->
                if (e is CancellationException) throw e
                logger.error(TAG, "pin request failed for ${spec.kind}/${spec.size}: ${e.message}", e)
                DeskExportOutcome.Failed
            }
            return outcome
        } finally {
            pending.remove(token)
            app?.unregisterActivityLifecycleCallbacks(watcher)
            if (outcome != DeskExportOutcome.Pinned) {
                // No widget will appear for this request: never leave its recipe for someone else.
                withContext(NonCancellable) {
                    runCatching { stateManager.clearPendingPin(token) }
                        .onFailure { logger.error(TAG, "pending pin clear failed: ${it.message}", it) }
                }
            }
        }
    }

    /**
     * Sends the request with a launcher-scale preview; a preview that fails to compose must not cost
     * the user the widget, so the request is retried without one.
     */
    private suspend fun sendRequest(spec: DeskExportSpec, encoded: String, token: String): Boolean {
        val manager = GlanceAppWidgetManager(context)
        val receiver = DeskWidgetKinds.receiverFor(spec.kind)
        val successCallback = callbackIntent(encoded, token)
        val withPreview = runCatching {
            manager.requestPinGlanceAppWidget(
                receiver = receiver,
                preview = DeskGlancePreviewWidget(spec, clock),
                // Left out, Glance takes the provider's minimum: one line of words for a 110×40 widget.
                previewSize = deskPinPreviewSize(spec.kind),
                previewState = null,
                successCallback = successCallback,
            )
        }
        withPreview.getOrNull()?.let { return it }
        val failure = withPreview.exceptionOrNull()
        if (failure is CancellationException) throw failure
        logger.error(TAG, "pin preview failed, retrying without it: ${failure?.message}", failure)
        return manager.requestPinGlanceAppWidget(receiver = receiver, successCallback = successCallback)
    }

    private fun callbackIntent(encoded: String, token: String): PendingIntent {
        val intent = Intent(context, DeskPinCallbackReceiver::class.java).apply {
            putExtra(EXTRA_TOKEN, token)
            putExtra(EXTRA_SPEC, encoded)
        }
        // MUTABLE: the launcher adds EXTRA_APPWIDGET_ID to this intent. The intent is explicit, so a
        // mutable PendingIntent cannot be redirected to another component.
        val mutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        return PendingIntent.getBroadcast(
            context,
            token.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or mutable,
        )
    }

    /** Completes [closed] when any of our activities resumes after having paused (the dialog went away). */
    private class DialogWatcher(private val closed: CompletableDeferred<Unit>) : Application.ActivityLifecycleCallbacks {
        @Volatile private var paused = false
        override fun onActivityPaused(activity: Activity) { paused = true }
        override fun onActivityResumed(activity: Activity) { if (paused) closed.complete(Unit) }
        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
        override fun onActivityStarted(activity: Activity) = Unit
        override fun onActivityStopped(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
    }

    companion object {
        private const val TAG = "DeskWidget"
        internal const val EXTRA_TOKEN = "desk_pin_token"
        internal const val EXTRA_SPEC = "desk_pin_spec"

        const val CALLBACK_GRACE_MILLIS = 2_000L
        const val MAX_WAIT_MILLIS = 3 * 60 * 1000L

        /** Requests waiting for their callback, by token. Process-wide: the receiver is a separate object. */
        private val pending = ConcurrentHashMap<String, CompletableDeferred<DeskExportOutcome>>()

        internal fun complete(token: String?, outcome: DeskExportOutcome) {
            token?.let { pending[it]?.complete(outcome) }
        }

        /** Whether the pin request [token] is still waiting for the launcher in this process. */
        fun isInFlight(token: String): Boolean = pending.containsKey(token)
    }
}

/**
 * The launcher's pin success callback: stores the recipe in the new widget's own Glance state, reports
 * `widget_added` (source = desk_export), refreshes the widget and resolves the waiting request.
 */
class DeskPinCallbackReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val appWidgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val token = intent.getStringExtra(AndroidDeskWidgetPinner.EXTRA_TOKEN)
        val encoded = intent.getStringExtra(AndroidDeskWidgetPinner.EXTRA_SPEC)
        val spec = DeskWidgetSpecCodec.decode(encoded)
        val appContext = context.applicationContext
        val koin = GlobalContext.getOrNull()
        val logger: AppLogger? = koin?.getOrNull()
        val stateManager: WidgetStateManager? = koin?.getOrNull()
        val analytics: AnalyticsTracker? = koin?.getOrNull()
        val async = goAsync()
        scope.launch {
            runCatching {
                if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID || spec == null) {
                    logger?.warning(TAG, "pin callback without widget id or spec (id=$appWidgetId, spec=$encoded)")
                    return@runCatching
                }
                val glanceId = GlanceAppWidgetManager(appContext).getGlanceIdBy(appWidgetId)
                writeDeskSpec(appContext, glanceId, spec, fromTile = true)
                // The recipe now lives in the widget; drop the parked copy so no other widget adopts it.
                token?.let { stateManager?.clearPendingPin(it) }
                stateManager?.let { reportWidgetAdded(it, analytics, appWidgetId, spec, DeskWidgetSource.DeskExport, logger) }
                runWidgetUpdateGuarded(
                    tag = TAG,
                    logger = logger,
                    onDegraded = { postWidgetToast(appContext, R.string.widget_config_saved_refresh_failed) },
                ) {
                    updateDeskWidgets(appContext, glanceId)
                }
            }.onFailure { e ->
                if (e !is CancellationException) logger?.error(TAG, "pin callback failed: ${e.message}", e)
            }
            // The launcher confirmed the pin whatever happened above: the widget exists.
            AndroidDeskWidgetPinner.complete(token, DeskExportOutcome.Pinned)
            async.finish()
        }
    }

    private companion object {
        const val TAG = "DeskWidget"
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
