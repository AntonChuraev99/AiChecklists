package com.antonchuraev.homesearchchecklist.desingsystem.containers

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp

/**
 * Material's [ModalBottomSheet] with two things every sheet of the app needs: the content scrolls when
 * the window is too short for it, and a fling that runs out at an edge of the content does not throw the
 * sheet off its place. Use it, or [AdaptiveSheetOrDialog], instead of the raw one.
 *
 * @param scrollable false when the content decides itself what scrolls: a lazy list, or buttons pinned
 *   under a scrolling part. With true such content still works, but it scrolls as a whole and a lazy list
 *   composes every row.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppModalBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    shape: Shape = BottomSheetDefaults.ExpandedShape,
    containerColor: Color = BottomSheetDefaults.ContainerColor,
    tonalElevation: Dp = 0.dp,
    scrollable: Boolean = true,
    content: @Composable () -> Unit,
) {
    val fling = remember(sheetState) { SheetFlingGuard(sheetState) }
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier.layout { measurable, constraints ->
            val sheet = measurable.measure(constraints)
            // The same expression as the sheet's own Expanded anchor, which it does not expose.
            fling.restOffset = (constraints.maxHeight - sheet.height).coerceAtLeast(0)
            layout(sheet.width, sheet.height) { sheet.place(0, 0) }
        },
        sheetState = sheetState,
        shape = shape,
        containerColor = containerColor,
        tonalElevation = tonalElevation,
    ) {
        SheetBody(scrollable, Modifier.nestedScroll(fling), content)
    }
}

/** The content of a sheet or of the dialog that replaces it on a wide window. */
@Composable
internal fun SheetBody(scrollable: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(if (scrollable) modifier.verticalScroll(rememberScrollState()).tallButFinite() else modifier) { content() }
}

/**
 * A scroll container measures its child with an infinite height, and content that brings a scroll of its
 * own crashes on that. A height no sheet reaches keeps such content working: its own scroll has nothing
 * left to do and this one moves it.
 */
private fun Modifier.tallButFinite(): Modifier = layout { measurable, constraints ->
    val content = measurable.measure(constraints.copy(maxHeight = maxOf(TALLEST_CONTENT_PX, constraints.minHeight)))
    layout(content.width, content.height) { content.place(0, 0) }
}

/**
 * Takes the velocity a finished fling has left while the sheet rests at its place.
 *
 * Material3 1.4.0 passes that velocity to the sheet's settle spring without a look at where the sheet is
 * (`ConsumeSwipeWithinBottomSheetBoundsNestedScrollConnection.onPostFling` -> `SheetState.settle`), and the
 * spring, started at its own target, swings the whole sheet by tens of dp and back. A sheet the finger has
 * really pulled down is off [restOffset], so closing it by a swipe stays Material's.
 */
@OptIn(ExperimentalMaterial3Api::class)
private class SheetFlingGuard(private val state: SheetState) : NestedScrollConnection {
    var restOffset = 0

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity =
        if (state.requireOffset() <= restOffset + 0.5f) Velocity(0f, available.y) else Velocity.Zero
}

/** Fits [androidx.compose.ui.unit.Constraints] next to any window width. */
private const val TALLEST_CONTENT_PX = 60_000
