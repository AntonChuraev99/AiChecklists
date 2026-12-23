package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppMotion
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomePane
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * The one motion of the Home tab: header switch, titles and both pages are all computed from it
 * (DESIGN_SPEC home-header-2026-12-23 § Motion). Lives ABOVE the pages, so an interrupted switch only
 * changes the target — value and velocity carry on.
 *
 * Five springs, each 0 (list) … 1 (widgets). ⚠️ Read every value here in the layout, layer or draw
 * phase only: a read in composition recomposes both pages on every frame.
 */
@Stable
internal class HomeViewMotion(initial: HomePane) {
    private val left = Animatable(initial.springTarget())
    private val right = Animatable(initial.springTarget())
    private val pieces = List(PIECES) { Animatable(initial.springTarget()) }

    /** How much the desk's borrowed transient list covers the widgets, 0..1: a plain crossfade. */
    private val borrow = Animatable(if (initial.borrowed) 1f else 0f)

    /** Reduced motion only: the short fade of what has just snapped in. 1 at any other time. */
    private val reveal = Animatable(1f)

    private var target = initial
    private var generation = 0
    private var springs: List<Job> = emptyList()
    private var borrowJob: Job? = null

    /**
     * Which page is alone on screen: true = widgets, false = list, null = moving. The other page is hidden
     * only when this names one.
     */
    var restingDesk: Boolean? by mutableStateOf(initial.desk)
        private set

    // What the switch is drawn from: the springs plus the nod.
    val leftEdge: Float get() = left.value + nodShift
    val rightEdge: Float get() = right.value + nodShift
    fun piece(index: Int): Float = pieces[index].value + nodShift
    val switchProgress: Float get() = ((leftEdge + rightEdge) / 2f).coerceIn(0f, 1f)

    /** Mean of the two edges, without the nod: the pages and the titles do not take part in it. Overshoots a little, see [clampedProgress]. */
    val progress: Float get() = (left.value + right.value) / 2f
    val clampedProgress: Float get() = progress.coerceIn(0f, 1f)
    val revealAlpha: Float get() = reveal.value
    val borrowed: Float get() = borrow.value.coerceIn(0f, 1f)

    fun listAlpha(): Float {
        val own = (1f - clampedProgress * 1.9f).coerceIn(0f, 1f) * (if (target.desk) 1f else reveal.value)
        return maxOf(own, borrowed)
    }

    fun deskAlpha(): Float =
        (clampedProgress * 1.9f - 0.5f).coerceIn(0f, 1f) * (1f - borrowed) * (if (target.desk) reveal.value else 1f)

    /**
     * 1 = the widgets sit at the end side, where the switch puts them; -1 = they leave towards the start
     * side, following a finger that moves there. Flips only while the widgets are unshifted.
     */
    private var side by mutableFloatStateOf(1f)

    /** Horizontal shift of a page in units of [PageShift], before RTL mirroring. */
    fun listShift(): Float = if (borrow.value > 0f) 0f else -progress * side
    fun deskShift(): Float = (1f - progress) * side

    /**
     * Heads for [to]. Never suspends: every animation runs in [scope], which outlives the change, so a
     * later call replaces a running spring while it still moves and takes over its velocity.
     */
    fun go(to: HomePane, reduced: Boolean, scope: CoroutineScope) {
        val from = target
        if (from == to) return
        dropNod(scope)
        target = to
        val current = ++generation
        val goal = to.springTarget()
        when {
            // The stored view became known, or the borrowed list became the real one: no user switch.
            !from.resolved || (!from.desk && !to.desk) -> {
                springs = listOf(scope.launch { snapSprings(goal) })
                borrowJob = scope.launch { borrow.snapTo(if (to.borrowed) 1f else 0f) }
            }
            from.borrowed || to.borrowed -> borrowJob = scope.launch {
                borrow.animateTo(
                    if (to.borrowed) 1f else 0f,
                    if (reduced) tween(AppMotion.ReducedMotionMillis) else AppMotion.effectsDefault,
                )
            }
            reduced -> springs = listOf(
                scope.launch {
                    snapSprings(goal)
                    reveal.snapTo(0f)
                    reveal.animateTo(1f, tween(AppMotion.ReducedMotionMillis))
                },
            )
            else -> springs = launchSprings(goal, scope)
        }
        restingDesk = null
        scope.launch {
            joinAll(*(springs + listOfNotNull(borrowJob)).toTypedArray())
            if (current == generation) rest(to.desk)
        }
    }

    private fun rest(desk: Boolean) {
        side = 1f
        restingDesk = desk
    }

    // ── The nod ───────────────────────────────────────────────────────────────

    private var nodShift by mutableFloatStateOf(0f)
    private var nodJob: Job? = null
    private var nodRun = 0
    private var nodding = false

    /**
     * The switch leans towards the other view and comes back, once (DESIGN_SPEC home-hints-2026-12-23 §12). Only
     * the switch: neither page is moved, faded, shown or recomposed. Does nothing while the views are moving.
     */
    fun nod(scope: CoroutineScope) {
        if (restingDesk == null) return
        val reach = if (target.desk) -NOD_REACH else NOD_REACH
        nodding = true
        runNod(scope) {
            animate(0f, 1f, animationSpec = tween(NOD_MILLIS, easing = LinearEasing)) { t, _ ->
                nodShift = reach * sin(PI.toFloat() * t)
            }
        }
    }

    /** A finger on the switch: the nod is over, the thumb waits where it is for what the finger wants. */
    fun holdNod() {
        if (!nodding) return
        nodRun++
        nodJob?.cancel()
    }

    /** What is left of the nod melts away, under the springs if they go now: the thumb never jumps back. */
    fun dropNod(scope: CoroutineScope) {
        if (!nodding) return
        nodding = false
        runNod(scope) { animate(nodShift, 0f, animationSpec = AppMotion.effectsSlow) { shift, _ -> nodShift = shift } }
    }

    private fun runNod(scope: CoroutineScope, block: suspend () -> Unit) {
        val own = ++nodRun
        nodJob?.cancel()
        nodJob = scope.launch { block() }.also { job ->
            // Also when the scope is dead or dies half way: the thumb must not stay aside.
            job.invokeOnCompletion {
                if (own == nodRun) {
                    nodding = false
                    nodShift = 0f
                }
            }
        }
    }

    // ── The finger ────────────────────────────────────────────────────────────

    /**
     * How far the finger has already pulled the widgets away, signed: ±1 = all the way, + = to the end side.
     * Not 0 when it catches a switch still moving.
     */
    val pulled: Float get() = (1f - clampedProgress) * side

    /** The widgets follow the finger to [pull], see [pulled]. */
    fun dragTo(pull: Float, scope: CoroutineScope) {
        dropNod(scope)
        generation++
        restingDesk = null
        scope.launch {
            if (pull != 0f) side = if (pull > 0f) 1f else -1f
            snapSprings((1f - abs(pull)).coerceIn(0f, 1f))
            reveal.snapTo(1f)
        }
    }

    /**
     * The finger let go. The springs take its speed over at once.
     *
     * @param toList on to the list: the caller changes the pane, and [go] finishes this motion. If the pane
     *   did not change by the time the springs are there (the choice was not saved), they come back.
     *   Otherwise back to where the pane is, the widgets.
     * @param velocity of [pulled], per second.
     */
    fun release(toList: Boolean, velocity: Float, scope: CoroutineScope) {
        val current = ++generation
        val speed = (-velocity * side).coerceIn(-MAX_RELEASE_SPEED, MAX_RELEASE_SPEED)
        springs = launchSprings(if (toList) 0f else target.springTarget(), scope, speed)
        val own = springs
        scope.launch {
            own.joinAll()
            if (current != generation) return@launch
            if (toList) release(toList = false, velocity = 0f, scope) else rest(target.desk)
        }
    }

    /** @param velocity null = each spring keeps its own. */
    private fun launchSprings(goal: Float, scope: CoroutineScope, velocity: Float? = null): List<Job> {
        val toDesk = goal == 1f
        val leading = AppMotion.viewSwitchLeadingEdge
        val trailing = AppMotion.viewSwitchTrailingEdge
        return buildList {
            add(scope.launch { left.animateTo(goal, if (toDesk) trailing else leading, velocity ?: left.velocity) })
            add(scope.launch { right.animateTo(goal, if (toDesk) leading else trailing, velocity ?: right.velocity) })
            pieces.forEachIndexed { i, piece ->
                val order = if (toDesk) i else PIECES - 1 - i
                add(scope.launch { piece.animateTo(goal, AppMotion.viewSwitchPieces[order], velocity ?: piece.velocity) })
            }
            // A reduced-motion fade cut short by a normal switch must not leave the page half faded.
            add(scope.launch { reveal.snapTo(1f) })
        }
    }

    private suspend fun snapSprings(goal: Float) {
        left.snapTo(goal)
        right.snapTo(goal)
        pieces.forEach { it.snapTo(goal) }
    }

    /** Still frames for previews and screenshots: everything at [progress], both pages composed. */
    suspend fun holdAt(progress: Float) {
        generation++
        restingDesk = null
        snapSprings(progress)
    }

    companion object {
        const val PIECES = 3

        /** A hard fling must not throw the switch thumb out of its track. */
        private const val MAX_RELEASE_SPEED = 8f

        /** Further than this the word on the switch disappears and the control reads as broken. */
        const val NOD_REACH = 0.24f
        const val NOD_MILLIS = 900
    }
}

/** The widgets view stays the user's view while its transient list is up, so the springs stay at 1. */
private fun HomePane.springTarget(): Float = if (desk || transient) 1f else 0f

private val HomePane.borrowed: Boolean get() = transient && !desk
