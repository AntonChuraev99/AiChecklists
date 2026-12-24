package com.antonchuraev.homesearchchecklist.widget.desk

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Build
import android.os.SystemClock
import android.util.TypedValue
import android.widget.RemoteViews
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.updateAll
import com.antonchuraev.aichecklists.R
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTask
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.widget.ChecklistWidget
import com.antonchuraev.homesearchchecklist.widget.ToggleItemActivity
import com.antonchuraev.homesearchchecklist.widget.data.WidgetRepository
import com.antonchuraev.homesearchchecklist.widget.data.WidgetStateManager
import com.antonchuraev.homesearchchecklist.widget.postWidgetToast
import com.antonchuraev.homesearchchecklist.widget.runWidgetUpdateGuarded
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import org.koin.core.Koin
import org.koin.core.context.GlobalContext

// The tick lands under the finger (R6-live-details, detail 2): in the open rows of Today and Checklist, from Android 12.
// The launcher fills the ring by itself, the app saves at once and redraws a moment later.

/** What the launcher sends when the checkbox of an item is tapped; `null` = the row keeps its usual ring. */
internal fun liveTick(context: Context, task: DeskTask, surface: DeskTileKind, fillId: Long?): PendingIntent? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
    val intent = Intent(context, DeskWidgetTickReceiver::class.java)
        // Extras do not tell one PendingIntent from another, the identifier does.
        .setIdentifier("${task.checklistId}/$fillId/${task.item.id}/${surface.name}")
        .addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
        .putExtra(ToggleItemActivity.EXTRA_CHECKLIST_ID, task.checklistId)
        .putExtra(ToggleItemActivity.EXTRA_FILL_ID, fillId ?: NONE)
        .putExtra(ToggleItemActivity.EXTRA_ITEM_ID, task.item.id)
        .putExtra(ToggleItemActivity.EXTRA_SURFACE_KIND, surface.name)
    // Mutable, or the launcher cannot add EXTRA_CHECKED.
    return PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
}

/**
 * The checkbox: a [ring] when empty, a [disc] with a [mark] on it when ticked. TalkBack says [title] and the role.
 *
 * @param startDp what stands before the ring, at most [CHECK_LEAD_DP].
 */
@RequiresApi(Build.VERSION_CODES.S)
@Composable
internal fun LiveCheck(title: String, ring: Color, disc: Color, mark: Color, startDp: Float, tick: PendingIntent, modifier: GlanceModifier) {
    val context = LocalContext.current
    val views = remember(context, title, ring, disc, mark, startDp, tick) {
        val id = R.id.desk_widget_check
        RemoteViews(context.packageName, R.layout.desk_widget_check).apply {
            setCompoundButtonChecked(id, false)
            setColorStateList(
                id,
                "setBackgroundTintList",
                ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(disc.toArgb(), ring.toArgb())),
            )
            setColorStateList(id, "setButtonTintList", ColorStateList.valueOf(mark.toArgb()))
            // A checkbox ignores its padding when it draws its button, so the whole box moves.
            setViewLayoutMargin(id, RemoteViews.MARGIN_LEFT, startDp - CHECK_LEAD_DP, TypedValue.COMPLEX_UNIT_DIP)
            setContentDescription(id, title)
            setOnCheckedChangeResponse(id, RemoteViews.RemoteResponse.fromPendingIntent(tick))
        }
    }
    AndroidRemoteViews(views, modifier)
}

/** The drawables of the checkbox have this much before the ring. */
private const val CHECK_LEAD_DP = 12f

/**
 * How long the widgets stand still after a tick, so that the next row does not move from under the finger:
 * [AFTER_LAST_MILLIS] after the last tap, but no longer than [AFTER_FIRST_MILLIS] after the first.
 */
internal class DeskTickHold(private val clock: () -> Long = SystemClock::elapsedRealtime) {
    private var first = 0L
    private var until = 0L
    private var taps = 0
    private var settled = 0
    private var redrawn = 0

    /** A tap: starts the hold or prolongs it. [settle] must follow. */
    @Synchronized
    fun tapped() {
        val now = clock()
        if (now >= until) first = now
        until = minOf(now + AFTER_LAST_MILLIS, first + AFTER_FIRST_MILLIS)
        taps++
    }

    /**
     * What follows a tap: [save] at once, [redraw] when the hold is over. Several taps are redrawn once, by the one that
     * is saved last. A failed [save] is redrawn too: that is what empties the ring the launcher has filled.
     *
     * @param saved called right after [save], whether it worked or not.
     */
    suspend fun settle(save: suspend () -> Unit, failed: (Throwable) -> Unit, saved: () -> Unit, redraw: suspend () -> Unit) {
        try {
            runCatching { save() }.onFailure { e ->
                if (e is CancellationException) throw e
                failed(e)
            }
        } finally {
            synchronized(this) { settled++ }
            saved()
        }
        over()
        if (claimRedraw()) redraw()
    }

    /** `true` for one caller, once every tap is saved. */
    @Synchronized
    private fun claimRedraw(): Boolean = (settled == taps && redrawn != taps).also { if (it) redrawn = taps }

    @Synchronized
    fun leftMillis(): Long = until - clock()

    /** Returns when the hold is over, at once if there is none. */
    suspend fun over() {
        // `until` may have moved on while this was waiting.
        while (true) {
            val left = leftMillis()
            if (left <= 0) return
            delay(left)
        }
    }

    companion object {
        const val AFTER_LAST_MILLIS = 900L
        const val AFTER_FIRST_MILLIS = 3_000L

        /** One for all widgets: they are redrawn together. */
        val shared = DeskTickHold()
    }
}

/** This flow, standing still while a hold lasts: a live Glance session would redraw the row the moment its tick is saved. */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun <T> Flow<T>.afterHold(hold: DeskTickHold = DeskTickHold.shared): Flow<T> = transformLatest {
    hold.over()
    emit(it)
}

/**
 * A checkbox of a desk widget was tapped. Saves the state the launcher shows instead of flipping the stored one, so a
 * repeated delivery changes nothing; redraws the widgets when the hold is over.
 */
class DeskWidgetTickReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        val koin = GlobalContext.getOrNull()
        val logger = koin?.getOrNull<AppLogger>()
        val hold = DeskTickHold.shared
        // Before the save: a widget that listens to the data must already stand still when it changes.
        hold.tapped()
        val async = goAsync()
        scope.launch {
            hold.settle(
                save = {
                    if (!save(intent, koin, logger)) postWidgetToast(appContext, R.string.widget_toggle_failed)
                },
                failed = { e ->
                    logger?.error(TAG, "tick failed: ${e.message}", e)
                    postWidgetToast(appContext, R.string.widget_toggle_failed)
                },
                // Now and not after the hold: until then the system keeps the next tap's broadcast back.
                saved = async::finish,
                redraw = {
                    runWidgetUpdateGuarded(TAG, logger, onDegraded = { postWidgetToast(appContext, R.string.widget_toggle_saved_refresh_failed) }) {
                        ChecklistWidget().updateAll(appContext)
                        updateAllDeskWidgets(appContext)
                    }
                },
            )
        }
    }

    /** `false` when the item is gone: deleted on another device since the row was drawn. */
    private suspend fun save(intent: Intent, koin: Koin?, logger: AppLogger?): Boolean {
        val checklistId = intent.getLongExtra(ToggleItemActivity.EXTRA_CHECKLIST_ID, NONE)
        val itemId = intent.getStringExtra(ToggleItemActivity.EXTRA_ITEM_ID)
        check(checklistId != NONE && !itemId.isNullOrEmpty() && intent.hasExtra(RemoteViews.EXTRA_CHECKED)) { "extras ${intent.extras?.keySet()}" }
        val repository = checkNotNull(koin?.getOrNull<WidgetRepository>()) { "no WidgetRepository" }
        val checked = intent.getBooleanExtra(RemoteViews.EXTRA_CHECKED, false)
        val fillId = intent.getLongExtra(ToggleItemActivity.EXTRA_FILL_ID, NONE).takeIf { it != NONE }
        return ToggleItemActivity.toggleMutex.withLock {
            val result = repository.toggleItem(checklistId, fillId, itemIndex = -1, itemId = itemId, checked = checked)
            if (result == null) {
                logger?.warning(TAG, "tick skipped: item not found (list $checklistId, itemId $itemId)")
            } else if (result.changed) {
                koin?.getOrNull<AnalyticsTracker>()?.event(AnalyticsEvents.Item.WIDGET_TOGGLED, mapOf("checklist_id" to checklistId.toString()))
                val surface = intent.getStringExtra(ToggleItemActivity.EXTRA_SURFACE_KIND).orEmpty()
                ToggleItemActivity.queuePendingTick(koin?.getOrNull<WidgetStateManager>(), logger, checked, surface, checklistId)
            }
            result != null
        }
    }

    private companion object {
        const val TAG = "WidgetTick"

        /** One at a time, so that a tick and the tap that takes it back are saved in that order. */
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    }
}

private const val NONE = -1L
