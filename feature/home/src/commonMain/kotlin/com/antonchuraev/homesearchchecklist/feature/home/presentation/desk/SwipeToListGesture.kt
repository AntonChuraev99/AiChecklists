package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import kotlin.math.abs

/**
 * The desk's swipe back to the list, either way.
 *
 * It starts only on a clearly horizontal move that no child took: tiles scroll, move and resize as before,
 * and a press that turned into a long press is theirs ([canSwipe] is asked again at the slop). A touch that
 * starts in the system's own gesture strip ([edge]) is left to Back.
 *
 * @param alreadyMoved where the finger's travel starts from: not 0 when it catches a motion under way.
 * @param onMove the signed horizontal travel, px.
 * @param onRelease the travel and the finger's horizontal speed, px/s.
 */
internal suspend fun PointerInputScope.detectSwipeToList(
    edge: (left: Boolean) -> Int,
    canSwipe: () -> Boolean,
    alreadyMoved: () -> Float,
    onMove: (Float) -> Unit,
    onRelease: (dx: Float, velocity: Float) -> Unit,
) = awaitEachGesture {
    val down = awaitFirstDown(requireUnconsumed = false)
    if (down.position.x < edge(true) || down.position.x > size.width - edge(false)) return@awaitEachGesture
    val slop = viewConfiguration.touchSlop
    val tracker = VelocityTracker().apply { addPointerInputChange(down) }

    var change = down
    while (true) {
        change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
        if (!change.pressed || change.isConsumed) return@awaitEachGesture
        tracker.addPointerInputChange(change)
        val moved = change.position - down.position
        if (abs(moved.y) > slop && abs(moved.y) * AXIS_RATIO > abs(moved.x)) return@awaitEachGesture
        if (abs(moved.x) > slop) {
            if (abs(moved.x) < abs(moved.y) * AXIS_RATIO || !canSwipe()) return@awaitEachGesture
            break
        }
    }

    val origin = change.position.x - alreadyMoved()
    change.consume()
    var dx = change.position.x - origin
    var finished = false
    try {
        while (true) {
            // Before the children: a drift to the side must not start the desk's own scroll half-way.
            val next = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
            // A release that arrives consumed is the system taking the touch away, not the finger leaving.
            if (!next.pressed) {
                finished = !next.isConsumed
                next.consume()
                break
            }
            tracker.addPointerInputChange(next)
            dx = next.position.x - origin
            onMove(dx)
            next.consume()
        }
    } finally {
        // Taken away = as if it had never moved.
        if (finished) onRelease(dx, tracker.calculateVelocity().x) else onRelease(0f, 0f)
    }
}

/** Sideways at least this many times more than up or down. */
private const val AXIS_RATIO = 1.5f
