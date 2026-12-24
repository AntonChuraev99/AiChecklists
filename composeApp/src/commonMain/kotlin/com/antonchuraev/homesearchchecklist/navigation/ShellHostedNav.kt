package com.antonchuraev.homesearchchecklist.navigation

import androidx.compose.material3.DrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState

/**
 * [content] (the NavDisplay) as ONE movable node for every place a navigation shell may host it.
 *
 * Each shell calls its content from a different branch per window size class, and both `remember` and
 * `rememberSaveable` are keyed by position in the composition. A phone rotated to landscape goes
 * Compact → Expanded, so without this NavDisplay's saved state was looked up under another key and
 * every screen came back blank: scroll, drafts, and Analyze's "picker already opened" latch, which
 * opened the system file picker a second time.
 *
 * Movable content is keyed by itself, not by its call site. That covers both cases: an Activity
 * recreated at another size restores the saved state, and a window resized in place (web, foldable,
 * split screen) moves the mounted screens instead of rebuilding them.
 *
 * The result must be called from at most one place at a time.
 */
@Composable
internal fun rememberShellHostedNav(
    content: @Composable (DrawerState?) -> Unit,
): @Composable (DrawerState?) -> Unit {
    // The movable node is created once, so it reads the newest lambda instead of capturing the first.
    val currentContent by rememberUpdatedState(content)
    return remember { movableContentOf<DrawerState?> { drawerState -> currentContent(drawerState) } }
}
