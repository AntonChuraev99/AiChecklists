package com.antonchuraev.homesearchchecklist.desingsystem.containers

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens

/** The default cap of [adaptiveContentWidth], for a layout that has to compute with it. */
val AdaptiveContentMaxWidth: Dp = 720.dp

/**
 * The widest a card of a tab or of a project gets, and the row of the bottom plate under it: one edge for both.
 * Read by [plateContentWidth] and `PlateRowDefaults`; a screen brings no number of its own.
 */
val PlateContentMaxWidth: Dp = 640.dp

/**
 * The column of a page that stands over the bottom plate: centred, its cards end where the plate's row ends.
 * The page still pads itself by [AppDimens.ScreenPaddingHorizontal], so that padding is outside the cap.
 *
 * Unlike [adaptiveContentWidth] it binds by itself, also after a `fillMaxWidth` / `fillMaxSize`.
 */
fun Modifier.plateContentWidth(): Modifier = this
    .fillMaxWidth()
    .wrapContentWidth(Alignment.CenterHorizontally)
    .widthIn(max = PlateContentMaxWidth + AppDimens.ScreenPaddingHorizontal * 2)

/**
 * Constrains content to a max width and centers it inside parent. Use on
 * scrolling content of screens shown on desktop / tablet landscape — without
 * this, text columns stretch across 1920px viewport and become unreadable.
 *
 * Defaults: 720dp suits single-pane (one main column of body text + cards).
 * Pass 1200dp for list-detail content where two stacked panes share viewport.
 *
 * Use `.adaptiveContentWidth()` on the outermost Column/LazyColumn modifier.
 * Internally implemented as `widthIn(max = X)` — Compose will center this on
 * single-pane layouts because parent (NavDisplay or PermanentDrawer-wrapped Box)
 * doesn't apply additional alignment.
 */
fun Modifier.adaptiveContentWidth(maxWidthDp: Int = 720) =
    this.widthIn(max = maxWidthDp.dp)
