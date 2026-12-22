package com.antonchuraev.homesearchchecklist.widget

import android.app.Activity
import android.os.Bundle
import androidx.glance.appwidget.updateAll
import com.antonchuraev.aichecklists.R
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.widget.data.WidgetRepository
import com.antonchuraev.homesearchchecklist.widget.data.WidgetStateManager
import com.antonchuraev.homesearchchecklist.widget.desk.updateAllDeskWidgets
import com.antonchuraev.homesearchchecklist.widget.desk.PendingWidgetTick
import com.antonchuraev.homesearchchecklist.widget.desk.PendingWidgetTickCodec
import com.antonchuraev.homesearchchecklist.widget.desk.SURFACE_KIND_CHECKLIST_WIDGET
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.koin.core.context.GlobalContext

/**
 * Invisible trampoline-free activity that toggles a checklist item from the widget.
 *
 * Why an Activity instead of [androidx.glance.appwidget.action.actionRunCallback]:
 * inside a Glance `LazyColumn`, both `actionRunCallback` and `actionSendBroadcast` are
 * dispatched through `InvisibleActionTrampolineActivity` + a RemoteViews collection
 * fill-in-intent. When the OS fails to merge that fill-in-intent (killed process /
 * stale RemoteViews cache, seen on Android 11 OEMs) the trampoline crashes with
 * "List adapter activity trampoline invoked without specifying target intent"
 * (FATAL — Crashlytics babbf348). Per the Glance 1.1.1 sources (`ApplyAction.kt`),
 * `StartActivityAction` is the ONLY action whose fill-in-intent is the target intent
 * itself (no trampoline), so [actionStartActivity][androidx.glance.appwidget.action.actionStartActivity]
 * keeps LazyColumn's scroll AND avoids the crash. A lost fill-in-intent degrades to a
 * harmless no-op here, never a FATAL.
 *
 * The activity is fully transparent (Theme.Translucent), suppresses transition
 * animations, and finishes immediately — the user only ever sees the widget update.
 * The actual toggle runs on a process-level [scope] so it survives [finish].
 */
class ToggleItemActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val checklistId = intent.getLongExtra(EXTRA_CHECKLIST_ID, INVALID).takeIf { it != INVALID }
        val fillId = intent.getLongExtra(EXTRA_FILL_ID, INVALID).takeIf { it != INVALID }
        val itemIndex = intent.getIntExtra(EXTRA_ITEM_INDEX, -1)
        // Desk widgets address the item by id (Today mixes lists); the classic widget by index only.
        val itemId = intent.getStringExtra(EXTRA_ITEM_ID)?.takeIf { it.isNotEmpty() }
        val surfaceKind = intent.getStringExtra(EXTRA_SURFACE_KIND) ?: SURFACE_KIND_CHECKLIST_WIDGET

        if (checklistId != null && (itemIndex >= 0 || itemId != null)) {
            val koin = GlobalContext.getOrNull()
            val repository = koin?.getOrNull<WidgetRepository>()
            val analyticsTracker = koin?.getOrNull<AnalyticsTracker>()
            val tickQueue = koin?.getOrNull<WidgetStateManager>()
            if (repository != null) {
                val appContext = applicationContext
                val logger = koin?.getOrNull<AppLogger>()

                // [scope] is process-level and has no CoroutineExceptionHandler, so anything that
                // escapes the block below reaches Thread.uncaughtExceptionHandler and kills the
                // process — with this activity already finished, there is not even a screen to
                // blame. This is the last-resort net for the toggle itself (a failing DB write);
                // the widget refresh has its own guard inside.
                val failureHandler = CoroutineExceptionHandler { _, throwable ->
                    logger?.error(TAG, "toggle failed: ${throwable.message}", throwable)
                    postWidgetToast(appContext, R.string.widget_toggle_failed)
                }

                scope.launch(failureHandler) {
                    toggleMutex.withLock {
                        val result = repository.toggleItem(checklistId, fillId, itemIndex, itemId)
                        if (result == null) {
                            // The row was drawn from data that is gone (item deleted / list emptied on
                            // another device). Say so instead of a tap that does nothing, and redraw.
                            logger?.warning(
                                TAG,
                                "toggle skipped: item not found (list $checklistId, itemId $itemId, index $itemIndex)",
                            )
                            postWidgetToast(appContext, R.string.widget_toggle_failed)
                        } else {
                            analyticsTracker?.event(
                                AnalyticsEvents.Item.WIDGET_TOGGLED,
                                mapOf("checklist_id" to checklistId.toString())
                            )
                            queuePendingTick(tickQueue, logger, result.checked, surfaceKind, checklistId)
                        }
                        // The toggle is already persisted at this point: a failed refresh leaves a
                        // stale checkbox on the home screen, so staying silent would invite the
                        // user to tap again and toggle the item straight back. Both widget families
                        // are refreshed: a tick on either can change what the other shows.
                        runWidgetUpdateGuarded(
                            tag = TAG,
                            logger = logger,
                            onDegraded = {
                                postWidgetToast(appContext, R.string.widget_toggle_saved_refresh_failed)
                            },
                        ) {
                            ChecklistWidget().updateAll(appContext)
                            updateAllDeskWidgets(appContext)
                        }
                    }
                }
            }
        }

        finish()
    }

    companion object {
        private const val TAG = "Widget"

        const val EXTRA_CHECKLIST_ID = "checklist_id"
        const val EXTRA_FILL_ID = "fill_id"
        const val EXTRA_ITEM_INDEX = "item_index"

        /** Optional: the fill item's stable id; wins over [EXTRA_ITEM_INDEX] when it resolves. */
        const val EXTRA_ITEM_ID = "item_id"

        /** Optional: which launcher widget ticked (a desk kind name) — analytics dimension. */
        const val EXTRA_SURFACE_KIND = "surface_kind"

        private const val INVALID = -1L

        // Serialize toggles across rapid taps; process-level so it outlives the activity.
        internal val toggleMutex = Mutex()
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        /**
         * Parks the tick for `item_checked` / `item_unchecked` (surface = widget) — reported from the next
         * foreground, see [com.antonchuraev.homesearchchecklist.widget.desk.PendingWidgetTick] for why not now.
         */
        internal suspend fun queuePendingTick(
            queue: WidgetStateManager?,
            logger: AppLogger?,
            checked: Boolean,
            surfaceKind: String,
            checklistId: Long,
        ) {
            if (queue == null) {
                logger?.warning(TAG, "tick analytics skipped: WidgetStateManager not bound")
                return
            }
            runCatching {
                queue.append(
                    PendingWidgetTickCodec.encode(
                        PendingWidgetTick(checked, surfaceKind, checklistId, System.currentTimeMillis()),
                    ),
                )
            }.onFailure {
                if (it is CancellationException) throw it
                logger?.error(TAG, "tick analytics queue failed: ${it.message}", it)
            }
        }
    }
}
