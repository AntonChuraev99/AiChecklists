package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskLocalUi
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

    /** Row 1 has no room for any form of the date: the list's count line carries it. */
    internal var listDateMoved: Boolean by mutableStateOf(false)

    /** The user switched to the desk: it opens at the top. Consumed by [DeskRoute]. */
    internal var deskToTop: Boolean by mutableStateOf(false)
}

/**
 * @property projectPage a user's project rather than the system Inbox: ⋮ adds Open / Rename / Delete.
 * @property ready the list has data; before that ⋮ has nothing to act on.
 * @property nowMillis the list's own clock, null before the data arrives.
 */
@Immutable
internal data class HomeListHeader(
    val title: String,
    val projectPage: Boolean,
    val ready: Boolean,
    val menuOpen: Boolean,
    val nowMillis: Long?,
    val onIntent: (InboxIntent) -> Unit,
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
}
