package com.antonchuraev.homesearchchecklist.desingsystem.chrome

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * What a hosted screen asks the v2 shell to do with its bottom plate (action row + tabs).
 *
 * REPLACE the plate with the screen's own chrome (the desk's edit-mode bar), HIDE it (the anchored
 * voice sheet owns the bottom), or EXTEND it with a row above the action row (the desk's "Create your own
 * widget"). "No request" is the absence of an override, not one more value — so the default path cannot
 * be spelled two ways.
 */
sealed interface BottomChrome {

    /** No plate at all. The screen runs to the window's bottom edge and insets itself. */
    data object Hidden : BottomChrome

    /**
     * The screen's [content] takes the plate's place.
     *
     * A data class on purpose: equality is the lambda's identity, so a recomposition that hands the
     * shell the same memoised lambda writes nothing and does not recompose the shell. Pass a lambda
     * literal (memoised by the compiler while its captures are unchanged) or a remembered one — not a
     * fresh function reference per frame.
     *
     * The shell paints the system-navigation strip below [content] in the chrome tone and measures
     * both together, so [content] must NOT add `navigationBarsPadding()` itself.
     */
    data class Replace(val content: @Composable () -> Unit) : BottomChrome

    /**
     * The plate stays and grows upwards: the screen's [content] sits inside it, above "Add task".
     *
     * Equality is the lambda's identity, as in [Replace]. The shell paints the chrome under [content] and
     * measures it with the plate. The space under [content] is the action row's own top padding: [content]
     * adds none.
     */
    data class Extend(val content: @Composable () -> Unit) : BottomChrome
}

/**
 * The shell side of the bottom-chrome contract: the stack of overrides hosted screens registered,
 * and the measured height of whatever currently occupies the bottom slot.
 *
 * Created and provided by the v2 shell ([LocalBottomChromeOverride]); a screen never builds one — it
 * calls [BottomChromeOverrideEffect]. The class is public only because the shell lives in another
 * module (`composeApp`).
 *
 * ## Last registered wins, and `null` is transparent
 * Registrations are kept in registration order. [active] is the newest registration whose request is
 * non-null, so a screen can flip between "no request", [BottomChrome.Hidden] and
 * [BottomChrome.Replace] by UPDATING its registration without losing its place in the order, and a
 * screen that currently requests nothing never masks an older one that does.
 *
 * Plain snapshot state: reads in the shell's composition subscribe to it, and the logic is testable
 * without a composition.
 */
@Stable
class BottomChromeOverrideState {

    private val registrations = mutableStateListOf<Registration>()

    /** The request the shell must honour now, or `null` for the default plate. */
    val active: BottomChrome?
        get() = registrations.lastOrNull { it.chrome != null }?.chrome

    /**
     * Height of what the shell currently draws in the bottom slot, outside the content area: the
     * plate, [BottomChrome.Extend]'s row included, or the [BottomChrome.Replace] content plus its
     * navigation-bar strip. `0.dp` while the
     * plate is hidden and on a pushed route.
     *
     * The shell's content slot already ENDS at the top of that slot (the shell consumes this height
     * as a window inset), so a hosted screen does not need to reserve it again for scroll padding;
     * the value is exposed for overlays that must line up with the plate's top edge.
     */
    var plateHeight: Dp by mutableStateOf(0.dp)
        private set

    /** Called by the shell after each measure. Not for screens. */
    fun reportPlateHeight(height: Dp) {
        if (plateHeight != height) plateHeight = height
    }

    private val addActions = mutableStateListOf<AddAction>()

    /** What the plate's "Add task" does on the screen now shown; null = the screen registered nothing. */
    val addAction: (() -> Unit)?
        get() = addActions.lastOrNull()?.onClick

    /** The newest registration wins. Prefer [PlateAddActionEffect]. */
    fun registerAddAction(onClick: () -> Unit): AddAction = AddAction(this, onClick).also { addActions.add(it) }

    /** One screen's "Add task"; [remove] is idempotent. */
    class AddAction internal constructor(private val owner: BottomChromeOverrideState, internal val onClick: () -> Unit) {
        fun remove() {
            owner.addActions.remove(this)
        }
    }

    /** Adds a registration at the top of the stack. Prefer [BottomChromeOverrideEffect]. */
    fun register(chrome: BottomChrome?): Registration =
        Registration(this, chrome).also { registrations.add(it) }

    /**
     * One screen's slot in the stack. [update] changes its request in place; [remove] drops it and
     * is idempotent, so a double dispose cannot remove someone else's registration.
     */
    @Stable
    class Registration internal constructor(
        private val owner: BottomChromeOverrideState,
        initial: BottomChrome?,
    ) {
        var chrome: BottomChrome? by mutableStateOf(initial)
            private set

        fun update(chrome: BottomChrome?) {
            if (this.chrome != chrome) this.chrome = chrome
        }

        fun remove() {
            owner.registrations.remove(this)
        }
    }
}

/**
 * Provided by the v2 navigation shell. `null` outside it (the v1 arm, previews, screenshot tests of a
 * bare screen), where [BottomChromeOverrideEffect] is a no-op — there is no plate to override.
 */
val LocalBottomChromeOverride = staticCompositionLocalOf<BottomChromeOverrideState?> { null }

/**
 * Asks the enclosing shell to hide or replace its bottom plate while the caller is composed.
 *
 * Registered on enter, kept up to date on every recomposition, removed when the caller leaves the
 * composition — a screen that is popped can never leave the plate hidden behind it. Passing `null`
 * keeps the registration but requests nothing (the default plate shows).
 */
@Composable
fun BottomChromeOverrideEffect(chrome: BottomChrome?) {
    val state = LocalBottomChromeOverride.current ?: return
    // Holder for the registration made in the effect below; read by SideEffect on later frames.
    val slot = remember(state) { arrayOfNulls<BottomChromeOverrideState.Registration>(1) }
    DisposableEffect(state) {
        val registration = state.register(chrome)
        slot[0] = registration
        onDispose {
            registration.remove()
            slot[0] = null
        }
    }
    SideEffect { slot[0]?.update(chrome) }
}

/**
 * While the caller is composed, the plate's "Add task" runs [onClick] instead of the host's default (a new
 * task in the Inbox). The button itself is always the shell's. A no-op outside the v2 shell.
 */
@Composable
fun PlateAddActionEffect(onClick: () -> Unit) {
    val state = LocalBottomChromeOverride.current ?: return
    val latestOnClick by rememberUpdatedState(onClick)
    DisposableEffect(state) {
        val action = state.registerAddAction { latestOnClick() }
        onDispose { action.remove() }
    }
}
