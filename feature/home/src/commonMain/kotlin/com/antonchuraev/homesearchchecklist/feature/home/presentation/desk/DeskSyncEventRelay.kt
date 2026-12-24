package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk

import com.antonchuraev.homesearchchecklist.feature.checklist.data.sync.DeskLayoutSnapshot
import com.antonchuraev.homesearchchecklist.feature.checklist.data.sync.DeskSyncEvent
import com.antonchuraev.homesearchchecklist.feature.checklist.data.sync.DeskSyncRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Starts desk layout sync with the APP, not with the desk screen, and keeps the one sync event the
 * desk must not miss (FEATURE_SPEC §5.4, step-4 carry list).
 *
 * [DeskSyncRepository.events] has no replay: a `RestoredFromAccount` emitted during sign-in while the
 * desk is not composed (the user signs in from Settings) would be lost, and with it the only Undo of
 * a hand-edited layout the account just replaced. The relay holds it in [pending] until the desk
 * consumes it. `RemoteApplied` is held too, but the desk only shows it while visible (§5.4: "a replace
 * that lands while the desk is visible") — a desk opened later simply reads Room.
 */
class DeskSyncEventRelay(
    private val sync: DeskSyncRepository,
    private val scope: CoroutineScope,
) {
    private val _pending = MutableStateFlow<DeskSyncEvent?>(null)
    val pending: StateFlow<DeskSyncEvent?> = _pending.asStateFlow()
    private var started = false

    /** Idempotent. Resolving the relay already resolved [DeskSyncRepository], whose init starts sync. */
    fun start() {
        if (started) return
        started = true
        scope.launch {
            sync.events.collect { event ->
                // A RestoredFromAccount is never overwritten by a later RemoteApplied: losing its Undo
                // would drop the user's hand-edited layout for good.
                _pending.update { current -> if (current is DeskSyncEvent.RestoredFromAccount) current else event }
            }
        }
    }

    /** The desk handled [event]; a newer one that arrived meanwhile stays pending. */
    fun consume(event: DeskSyncEvent) {
        _pending.update { if (it === event) null else it }
    }

    /** Undo of `RestoredFromAccount`: the pre-reconcile layout back as a new, winning edit. */
    suspend fun restore(snapshot: DeskLayoutSnapshot) = sync.restoreSnapshot(snapshot)

    /** "A replace never lands under a finger": hold remote documents while a tile is dragged. */
    fun setRemoteHeld(held: Boolean) = sync.setRemoteHeld(held)
}

/**
 * [DeskSyncEventRelay.pending] for a desk that may exist unseen: `RestoredFromAccount` carries the only
 * Undo of a hand-edited layout, so it waits for [visible]. `RemoteApplied` passes at once: it has to
 * retire the Undo even on a hidden desk.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun Flow<DeskSyncEvent?>.heldUntilSeen(visible: Flow<Boolean>): Flow<DeskSyncEvent> = transformLatest { event ->
    if (event is DeskSyncEvent.RestoredFromAccount) visible.first { it }
    if (event != null) emit(event)
}
