package com.antonchuraev.homesearchchecklist.feature.home.presentation.hints

import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeHintGroup
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeHintRecord
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeOffer
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeOfferDay
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskLayout
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskListData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPlacement
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileBinding
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileSize
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomeView
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** When a hint may show, which one, and when it is over (DESIGN_SPEC home-hints-2026-12-23 §3–5). */
class HomeHintRulesTest {

    private val today = 20_000L

    /** Everything passes: a long-time user on the list, nothing shown yet. */
    private fun base() = HomeHintInput(
        record = HomeHintRecord(group = HomeHintGroup.LongTime, groupDay = today - 10),
        offers = HomeOfferDay(),
        today = today,
        view = HomeView.Inbox,
        openedByUser = true,
        touched = false,
        spent = false,
        homeReady = true,
        screenFree = true,
        roomForRow = true,
        nothingUrgent = true,
        freeList = true,
        canPinToday = true,
        widgetOfferTaken = false,
    )

    private fun newUser() = base().copy(
        record = HomeHintRecord(group = HomeHintGroup.New, groupDay = today - 1),
        view = HomeView.Desk,
    )

    private fun HomeHintInput.finished(vararg ids: HomeHintId) = copy(record = ids.fold(record) { r, id -> r.afterDone(id.key) })

    // §3

    @Test fun baseline_shows() = assertEquals(HomeHintId.Cloud, decideHomeHint(base()))
    @Test fun openedFromOutside_nothing() = assertNull(decideHomeHint(base().copy(openedByUser = false)))
    @Test fun touchedBefore_nothing() = assertNull(decideHomeHint(base().copy(touched = true)))
    @Test fun oneHintPerOpening() = assertNull(decideHomeHint(base().copy(spent = true)))
    @Test fun homeNotReady_nothing() = assertNull(decideHomeHint(base().copy(homeReady = false)))
    @Test fun screenBusy_nothing() = assertNull(decideHomeHint(base().copy(screenFree = false)))
    @Test fun lowWindow_nothing() = assertNull(decideHomeHint(base().copy(roomForRow = false)))
    @Test fun somethingUrgent_nothing() = assertNull(decideHomeHint(base().copy(nothingUrgent = false)))

    @Test
    fun anyOfferToday_nothing_yesterdaysDoesNotCount() {
        HomeOffer.entries.forEach { offer ->
            assertNull(decideHomeHint(base().copy(offers = HomeOfferDay(today, setOf(offer)))), offer.key)
        }
        assertEquals(HomeHintId.Cloud, decideHomeHint(base().copy(offers = HomeOfferDay(today - 1, setOf(HomeOffer.Telegram)))))
    }

    // §4

    @Test
    fun newUser_order() {
        assertEquals(HomeHintId.Add, decideHomeHint(newUser()))
        assertEquals(HomeHintId.Phone, decideHomeHint(newUser().finished(HomeHintId.Add)))
        // The desk's "All tasks as a list" line says the rest: a new user has no hint about the views.
        assertNull(decideHomeHint(newUser().finished(HomeHintId.Add, HomeHintId.Phone)))
        assertFalse(HomeHintId.Switch in homeHintOrder(newUser().record, today))
    }

    @Test
    fun longTimeUser_order() {
        assertEquals(HomeHintId.Cloud, decideHomeHint(base()))
        assertEquals(HomeHintId.Switch, decideHomeHint(base().finished(HomeHintId.Cloud)))
        val onDesk = base().finished(HomeHintId.Cloud, HomeHintId.Switch).copy(view = HomeView.Desk)
        assertEquals(HomeHintId.Phone, decideHomeHint(onDesk))
        assertEquals(HomeHintId.Add, decideHomeHint(onDesk.finished(HomeHintId.Phone)))
    }

    @Test
    fun newUser_firstDay_nothing() {
        val firstDay = HomeHintRecord(group = HomeHintGroup.New, groupDay = today)
        assertNull(decideHomeHint(newUser().copy(record = firstDay)))
    }

    @Test fun groupUnknown_nothing() = assertNull(decideHomeHint(base().copy(record = HomeHintRecord())))

    @Test
    fun switch_onlyWhereItLeadsAway() {
        assertEquals(HomeHintId.Phone, decideHomeHint(base().finished(HomeHintId.Cloud).copy(view = HomeView.Desk)), "a long-time user already on the desk")
        assertEquals(HomeHintId.Phone, decideHomeHint(base().finished(HomeHintId.Cloud, HomeHintId.Add).copy(view = HomeView.Desk)))
        assertNull(decideHomeHint(newUser().finished(HomeHintId.Add, HomeHintId.Phone).copy(view = HomeView.Inbox)))
    }

    /** News of one update: said on one day only, on whichever view is open, and never to a new user. */
    @Test
    fun cloud_once_onEitherView_onlyForLongTimeUsers() {
        assertEquals(HomeHintId.Cloud, decideHomeHint(base().copy(view = HomeView.Desk)))
        val seen = base().run { copy(record = record.afterShown(HomeHintId.Cloud.key, today - 1)) }
        assertEquals(HomeHintId.Switch, decideHomeHint(seen))
        assertFalse(HomeHintId.Cloud in homeHintOrder(newUser().record, today))
    }

    @Test fun addAndPhone_onlyOnTheDesk() = assertNull(decideHomeHint(newUser().copy(view = HomeView.Inbox)))
    @Test fun add_skippedWithoutAFreeList() = assertEquals(HomeHintId.Phone, decideHomeHint(newUser().copy(freeList = false)))

    @Test
    fun phone_skippedWhenItCannotBePinned() {
        assertNull(decideHomeHint(newUser().finished(HomeHintId.Add).copy(canPinToday = false)))
        // With something after it in the order, that one takes its place.
        val longTime = base().finished(HomeHintId.Cloud, HomeHintId.Switch).copy(view = HomeView.Desk, canPinToday = false)
        assertEquals(HomeHintId.Add, decideHomeHint(longTime))
    }

    @Test
    fun phone_skippedWhenTheWidgetOfferWentToAnother_butNotWhenItsOwn() {
        val phoneNext = newUser().finished(HomeHintId.Add).copy(widgetOfferTaken = true)
        assertNull(decideHomeHint(phoneNext))
        val second = phoneNext.copy(record = phoneNext.record.afterShown(HomeHintId.Phone.key, today - 1))
        assertEquals(HomeHintId.Phone, decideHomeHint(second))
    }

    // §5

    @Test
    fun closed_isGone_theNextOneTakesItsPlace() {
        val closed = newUser().run { copy(record = record.afterClosed(HomeHintId.Add.key)) }
        assertEquals(HomeHintId.Phone, decideHomeHint(closed))
    }

    @Test
    fun twoClosedInARow_allGone_aTapInBetweenKeepsThem() {
        val once = newUser().record.afterClosed(HomeHintId.Add.key)
        assertNull(decideHomeHint(newUser().copy(record = once.afterClosed(HomeHintId.Phone.key))))
        val tapped = once.afterTapped().afterClosed(HomeHintId.Phone.key)
        // A new user's order ends at Phone, so what the tap keeps is shown on the long-time order.
        assertNull(decideHomeHint(newUser().copy(record = tapped)))
        val longTime = base().record.afterClosed(HomeHintId.Cloud.key).afterTapped().afterClosed(HomeHintId.Switch.key)
        assertEquals(HomeHintId.Phone, decideHomeHint(base().copy(record = longTime, view = HomeView.Desk)))
    }

    @Test
    fun shownOnTwoDays_isGone_twiceOnOneDayIsNot() {
        val key = HomeHintId.Add.key
        val oneDay = newUser().record.afterShown(key, today - 1).afterShown(key, today - 1)
        assertEquals(HomeHintId.Add, decideHomeHint(newUser().copy(record = oneDay)))
        assertEquals(HomeHintId.Phone, decideHomeHint(newUser().copy(record = oneDay.afterShown(key, today - 3))))
    }

    @Test
    fun group_isFixedOnce() {
        val record = HomeHintRecord().withGroup(HomeHintGroup.New, today)
        assertEquals(record, record.withGroup(HomeHintGroup.LongTime, today + 5))
    }

    // What the inputs are read from

    private val now = 1_800_000_000_000L
    private val minute = 60_000L

    private fun lists(vararg items: ChecklistFillItem, reminderAt: Long? = null) = listOf(
        DeskListData(
            Checklist(id = 1, name = "Trip", items = emptyList(), reminderAt = reminderAt),
            ChecklistFill(id = 10, checklistId = 1, name = "default", isDefault = true, items = items.toList()),
        ),
    )

    private fun item(due: Long?, checked: Boolean = false) = ChecklistFillItem(text = "Pack", checked = checked).withReminderAt(due)

    @Test
    fun urgent_overdueOrWithinTheHour() {
        assertFalse(nothingUrgent(lists(item(now - minute)), now))
        assertFalse(nothingUrgent(lists(item(now + 59 * minute)), now))
        assertTrue(nothingUrgent(lists(item(now + 61 * minute)), now))
        assertTrue(nothingUrgent(lists(item(now - minute, checked = true), item(null)), now))
    }

    @Test
    fun urgent_aListsOwnReminder_onlyWhileItIsAhead() {
        assertFalse(nothingUrgent(lists(reminderAt = now + minute), now))
        assertTrue(nothingUrgent(lists(reminderAt = now - minute), now))
    }

    @Test
    fun freeList_isAProjectOnNoTile() {
        val project = Checklist(id = 1, name = "Trip", items = emptyList())
        val inbox = Checklist(id = 2, name = "Inbox", items = emptyList(), isInbox = true)
        val tile = DeskPlacement(id = 5, kind = DeskTileKind.Checklist, size = DeskTileSize.Square, order = 0, binding = DeskTileBinding.Checklist(1))
        val empty = DeskLayout(placements = emptyList(), briefEnabled = true, seeded = true, pullSettled = true)
        assertTrue(hasFreeList(listOf(project, inbox), empty))
        assertFalse(hasFreeList(listOf(inbox), empty))
        assertFalse(hasFreeList(listOf(project, inbox), empty.copy(placements = listOf(tile))))
    }
}
