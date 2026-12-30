package com.antonchuraev.homesearchchecklist.feature.home.presentation.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.rememberLifecycleOwner
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.abs
import kotlin.math.sign

/**
 * Keeps the pages beside the open one built, so a tap on a tab only moves what is there.
 *
 * Give the pager `beyondViewportPageCount = 1` and [watchTouches], wrap every page in [Page] and mount [BuildAhead].
 * The pager then holds a slot for each neighbour, and the slot stays an empty box until its turn: one page
 * at a time, when nothing moves and nobody touches the pages. The first frame therefore builds the open
 * page alone, and at most three pages are alive.
 *
 * The pager's own prefetch does not do this: it starts with a scroll, that is, with the tap.
 */
@Stable
internal class PagesAhead(private val pager: PagerState) {

    /** Keys of the pages that stay built while their slot is alive. */
    private val built = mutableStateSetOf<Any>()
    private var jump by mutableStateOf<Jump?>(null)

    /** Not a state: it is only compared, and it changes on every pixel of a scroll. */
    private var touches = 0

    /** The page the user is on or, during a jump, the one it leads to. */
    val current: Int get() = jump?.target ?: pager.currentPage

    /** [page] is the open one and nothing moves the pages. */
    fun isResting(page: Int): Boolean = pager.currentPage == page && !pager.isScrollInProgress

    /**
     * Slides to [page]. A far one comes from the next slot: the pages between would be built only to fly
     * past. A slot that is not built stays empty for the length of the slide.
     */
    suspend fun open(page: Int) {
        val distance = page - pager.currentPage
        if (abs(distance) <= 1) {
            pager.animateScrollToPage(page)
            return
        }
        val mine = Jump(from = page - distance.sign, target = page)
        jump = mine
        try {
            pager.scrollToPage(mine.from)
            pager.animateScrollToPage(page)
        } finally {
            // The next jump may have replaced this one already.
            if (jump === mine) jump = null
        }
    }

    /** Any part of the page can be seen. */
    private fun isOnScreen(page: Int): Boolean {
        val offset = pager.currentPageOffsetFraction
        return when (page - pager.currentPage) {
            0 -> true
            1 -> offset > 0f
            -1 -> offset < 0f
            else -> false
        }
    }

    private fun isNeeded(page: Int, key: Any): Boolean {
        val jump = jump
        return key in built || page == jump?.target || (page != jump?.from && isOnScreen(page))
    }

    /**
     * The slot of one page. Out of sight the page is out of the semantics too, and its lifecycle stops at
     * CREATED: "seen" signals treat it as one that left the screen.
     */
    @Composable
    fun Page(page: Int, key: Any, content: @Composable () -> Unit) {
        val needed by remember(this, page, key) { derivedStateOf { isNeeded(page, key) } }
        if (!needed) {
            Box(Modifier.fillMaxSize())
            return
        }
        // Built once, it stays: a page that only peeked out is not thrown away and built again.
        SideEffect { built += key }
        val onScreen by remember(this, page) { derivedStateOf { isOnScreen(page) } }
        val owner = rememberLifecycleOwner(maxLifecycle = if (onScreen) Lifecycle.State.RESUMED else Lifecycle.State.CREATED)
        Box(if (onScreen) Modifier else Modifier.clearAndSetSemantics {}) {
            CompositionLocalProvider(LocalLifecycleOwner provides owner, content = content)
        }
    }

    /** Builds the neighbours of the open page. Not mounted = nothing is built ahead. @param key of a page, as in [Page]. */
    @Composable
    fun BuildAhead(pageCount: Int, key: (Int) -> Any) {
        val count by rememberUpdatedState(pageCount)
        val keyOf by rememberUpdatedState(key)
        LaunchedEffect(this) {
            var quiet = FIRST_QUIET_MILLIS
            snapshotFlow {
                if (pager.isScrollInProgress) null else neighbours(pager.currentPage, count).map(keyOf) to keyOf(pager.currentPage)
            }.collectLatest { rest ->
                val (neighbours, open) = rest ?: return@collectLatest
                // Before anything moves again: a page further away must not be built inside the next slide.
                built.retainAll((neighbours + open).toSet())
                neighbours.filterNot { it in built }.forEach { neighbour ->
                    do {
                        val seen = touches
                        delay(quiet)
                    } while (seen != touches)
                    quiet = QUIET_MILLIS
                    built += neighbour
                    // The frame that builds it, before the quiet of the next one.
                    repeat(2) { withFrameNanos { } }
                }
            }
        }
    }

    /** For the pager: a finger on the pages or a list still flying puts the building off. Consumes nothing. */
    val watchTouches: Modifier = Modifier
        .pointerInput(this) {
            awaitPointerEventScope { while (true) { awaitPointerEvent(PointerEventPass.Initial); touches++ } }
        }
        .nestedScroll(
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    touches++
                    return Offset.Zero
                }
            },
        )

    /** @property from the slot next to [target] the slide starts at. */
    private class Jump(val from: Int, val target: Int)
}

/** The next page first: that is where people go. */
private fun neighbours(page: Int, count: Int): List<Int> = listOf(page + 1, page - 1).filter { it in 0 until count }

@Composable
internal fun rememberPagesAhead(pager: PagerState): PagesAhead = remember(pager) { PagesAhead(pager) }

/** The screen has only been opened: its own way in and its first frames go first. */
private const val FIRST_QUIET_MILLIS = 700L

/** After a change of the page: short, the next tap may follow soon. */
private const val QUIET_MILLIS = 250L
