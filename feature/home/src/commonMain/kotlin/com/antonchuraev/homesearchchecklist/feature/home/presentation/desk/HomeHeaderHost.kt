package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk

import androidx.compose.foundation.ScrollState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskLocalUi
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai.onStage
import com.antonchuraev.homesearchchecklist.feature.home.presentation.hints.HomeHintEvent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.hints.HomeHintUi
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxIntent

/**
 * Meeting point of the Home tab's ONE header and the two pages under it. The header is drawn once,
 * above both pages, so the switch never moves; each page hands over what the header says about it.
 *
 * A page that gets no host (web, iOS, the desk's transient list, previews) draws the same header
 * itself, without the switch.
 */
@Stable
class HomeHeaderHost internal constructor() {
    /** What the list says; kept after the list leaves, so its title can fade out and back in. */
    internal var list: HomeListHeader? by mutableStateOf(null)

    /** The desk, null until it is composed for the first time; it stays while the list shows. */
    internal var desk: HomeDeskHeader? by mutableStateOf(null)

    /** The desk's "All tasks as a list" line; null = no list to go to, the line draws its ⋮ alone. */
    internal var openList: (() -> Unit)? by mutableStateOf(null)

    /** The user switched to the desk: it opens at the top. Consumed by [DeskRoute]. */
    internal var deskToTop: Boolean by mutableStateOf(false)

    /** The hint to draw above the bottom plate of the page it names, null = none. See HomeHintContract.kt. */
    internal var hint: HomeHintUi? by mutableStateOf(null)
    internal var onHint: (HomeHintEvent) -> Unit by mutableStateOf<(HomeHintEvent) -> Unit>({})

    /** The snackbars that belong to neither page: the tab's and the app's. */
    internal var snackbars: List<SnackbarHostState> by mutableStateOf(emptyList())

    /** Some snackbar is up: it takes the hint's place for as long as it stays. */
    internal val messageShown: Boolean
        get() = desk?.content?.snackbar != null ||
            (snackbars + listOfNotNull(list?.snackbar, desk?.snackbar)).any { it.currentSnackbarData != null }
}

/**
 * @property projectPage a user's project rather than the system Inbox: ⋮ opens its settings sheet, not the small menu.
 * @property ready the list has data; before that ⋮ has nothing to act on.
 * @property nowMillis the list's own clock, null before the data arrives.
 * @property busy something is open over the list, being typed, or a banner stands in it: no place for a hint.
 */
@Immutable
internal data class HomeListHeader(
    val title: String,
    val projectPage: Boolean,
    val ready: Boolean,
    val menuOpen: Boolean,
    val nowMillis: Long?,
    val onIntent: (InboxIntent) -> Unit,
    val busy: Boolean = false,
    val snackbar: SnackbarHostState? = null,
)

/**
 * Live handles of the composed desk. State objects rather than values: the header follows Edit Home and
 * the open tile menu in the same frame as the desk itself.
 */
@Stable
internal class HomeDeskHeader(
    state: State<DeskScreenState>,
    local: MutableState<DeskLocalUi>,
    val scroll: ScrollState,
    val onIntent: (DeskIntent) -> Unit,
) {
    val state: DeskScreenState by state
    var local: DeskLocalUi by local

    val content: DeskScreenState.Content? get() = state as? DeskScreenState.Content
    val editing: Boolean get() = content?.editMode != null

    /** Something is open or moving over the tiles: a swipe there is not a way back to the list. */
    val busy: Boolean
        get() = editing || content?.itemSheet != null || content?.listPicker != null ||
            local.menuTileId != null || local.draggingTileId != null || local.galleryOpen || local.exportTileId != null

    /** The sheets [DeskRoute] keeps to itself: Home settings and the manual export. */
    var ownSheetOpen: Boolean by mutableStateOf(false)
    var snackbar: SnackbarHostState? by mutableStateOf(null)
    var questionShown: Boolean by mutableStateOf(false)

    /** No place for a hint: [busy], another sheet, a question, an offer, or a widget being built. */
    val engaged: Boolean get() = busy || ownSheetOpen || questionShown || content?.pinOffer == true ||
            content?.aiStudio?.let { it.open || it.onStage || it.notice != null } == true
}
