package com.antonchuraev.homesearchchecklist.feature.home.presentation.hints

import com.antonchuraev.homesearchchecklist.core.datastore.api.WidgetOfferGate
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DESK_MAX_TILES
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskLayout
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskListData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPlacement
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskRepository
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileBinding
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskWidgetPinner
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.pendingTasks
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.dueAtMillis
import kotlinx.coroutines.flow.first

/** The user's data behind the hint rule; the fields are [HomeHintInput]'s. */
data class HomeHintFacts(
    val nothingUrgent: Boolean,
    val freeList: Boolean,
    val canPinToday: Boolean,
    val widgetOfferTaken: Boolean,
)

/** Read once, when a hint is about to appear: nothing here is watched. */
fun interface HomeHintFactsSource {
    suspend fun read(nowMillis: Long): HomeHintFacts
}

class StoredHomeHintFacts(
    private val lists: ChecklistRepository,
    private val desk: DeskRepository,
    private val pinner: DeskWidgetPinner,
    private val offer: WidgetOfferGate,
) : HomeHintFactsSource {

    override suspend fun read(nowMillis: Long): HomeHintFacts {
        val checklists = lists.checklists.first()
        val withFills = checklists.map { DeskListData(it, lists.getDefaultFillByChecklistId(it.id).first()) }
        val layout = desk.observeLayout().first()
        return HomeHintFacts(
            nothingUrgent = nothingUrgent(withFills, nowMillis),
            freeList = hasFreeList(checklists, layout),
            canPinToday = layout.visiblePlacements().any { it.kind == DeskTileKind.Today } &&
                pinner.isPinSupported() && !pinner.hasPlacedWidget(),
            widgetOfferTaken = offer.isShown(),
        )
    }
}

/**
 * No open item is overdue or due soon. A reminder of a whole list counts only while it is still ahead: once it
 * has rung there is nothing to tick off, and it would hold the hints back for ever.
 */
internal fun nothingUrgent(lists: List<DeskListData>, nowMillis: Long): Boolean {
    val soon = nowMillis + HOME_HINT_DUE_SOON_MILLIS
    val item = pendingTasks(lists, inboxTitle = "").any { task -> task.item.dueAtMillis().let { it != null && it <= soon } }
    val list = lists.any { (checklist, _) ->
        val at = if (checklist.repeatRule != null) checklist.repeatNextAt else checklist.reminderAt
        at != null && at in nowMillis..soon
    }
    return !item && !list
}

/** A project that is on no tile yet, and room for one more tile. */
internal fun hasFreeList(checklists: List<Checklist>, layout: DeskLayout): Boolean {
    val visible = layout.visiblePlacements()
    val onDesk = visible.mapNotNullTo(HashSet()) { (it.binding as? DeskTileBinding.Checklist)?.checklistId }
    return visible.size < DESK_MAX_TILES && checklists.any { !it.isInbox && it.id !in onDesk }
}

private fun DeskLayout.visiblePlacements(): List<DeskPlacement> = placements.filter { briefEnabled || it.briefSlot == null }
