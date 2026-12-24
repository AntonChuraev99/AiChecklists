package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.rememberLifecycleOwner
import com.antonchuraev.homesearchchecklist.desingsystem.components.PlatformBackHandler

/**
 * Whether the user is on the Home-tab page this is read from. [HomePaneSwitcher] keeps both pages composed,
 * so leaving the composition no longer means leaving the screen. True everywhere else.
 *
 * Read it in a small composable ([WhilePageShown], [PageBackHandler]): it flips on every switch, and the
 * scope that reads it recomposes in the frame of the tap.
 */
internal val LocalHomePageShown = compositionLocalOf { true }

/** The Home tab's own lifecycle, see [homePageStateOwner]. Null outside [HomePaneSwitcher]. */
private val LocalHomeTabLifecycleOwner = staticCompositionLocalOf<LifecycleOwner?> { null }

/**
 * What a page collects its screen state with. The page's own lifecycle stops while it is hidden; its state
 * must not, or everything that changed meanwhile would be composed in the frame of the tap.
 */
@Composable
internal fun homePageStateOwner(): LifecycleOwner = LocalHomeTabLifecycleOwner.current ?: LocalLifecycleOwner.current

/** Effects, sheets and messages that belong to a page on screen: gone while the other page shows. */
@Composable
internal fun WhilePageShown(content: @Composable () -> Unit) {
    if (LocalHomePageShown.current) content()
}

/** [PlatformBackHandler] that never answers for a hidden page. */
@Composable
internal fun PageBackHandler(enabled: Boolean, onBack: () -> Unit) =
    PlatformBackHandler(enabled = enabled && LocalHomePageShown.current, onBack = onBack)

/**
 * One kept page of the Home tab.
 *
 * @param visible it is placed and drawn. A hidden page is measured only: no drawing, touches, focus or
 *   semantics.
 * @param shown the user is on it. Its lifecycle stops with this, so ON_START / ON_STOP observers, per-second
 *   clocks and "seen" signals treat a hidden page as one that left the screen. Narrower than [visible]: a
 *   page peeking out under an unfinished swipe has not been shown.
 */
@Composable
internal fun HomePageHost(visible: Boolean, shown: Boolean, modifier: Modifier, content: @Composable () -> Unit) {
    val tab = LocalLifecycleOwner.current
    val own = rememberLifecycleOwner(maxLifecycle = if (shown) Lifecycle.State.RESUMED else Lifecycle.State.CREATED, parent = tab)
    val focusManager = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    // The keyboard goes with the page that raised it.
    if (focused && !visible) LaunchedEffect(Unit) { focusManager.clearFocus(force = true) }
    Layout(
        content = {
            Box(Modifier.onFocusChanged { focused = it.hasFocus }) {
                CompositionLocalProvider(
                    LocalHomePageShown provides shown,
                    LocalHomeTabLifecycleOwner provides tab,
                    LocalLifecycleOwner provides own,
                    content = content,
                )
            }
        },
        modifier = if (visible) modifier else modifier.clearAndSetSemantics {},
    ) { measurables, constraints ->
        val page = measurables.single().measure(constraints)
        layout(page.width, page.height) { if (visible) page.place(0, 0) }
    }
}
