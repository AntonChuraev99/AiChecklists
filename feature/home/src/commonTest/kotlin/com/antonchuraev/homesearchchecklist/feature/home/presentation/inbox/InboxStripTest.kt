package com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox

import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.NotificationsBannerUi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Which one strip stands above the list when several have something to say. */
class InboxStripTest {

    private val off = NotificationsBannerUi(reminderVariant = false, settingsRequired = false)
    private val denied = NotificationsBannerUi(reminderVariant = true, settingsRequired = true)

    private val gift = ReminderAsk(5L, "Buy a gift")

    /** Everything wants the place, unless switched off. */
    private fun strip(
        question: Boolean = false,
        inboxPage: Boolean = true,
        banner: NotificationsBannerUi? = off,
        timed: Boolean = true,
        ask: ReminderAsk? = gift,
        carried: Int = 3,
        telegram: Boolean = true,
    ) = inboxStrip(question, inboxPage, banner, timed, ask, carried, telegram)

    @Test
    fun order() {
        assertEquals(InboxStrip.NotificationsOff(denied), strip(banner = denied))
        assertEquals(InboxStrip.OfferToRemind(gift), strip())
        assertEquals(InboxStrip.NotificationsOff(off), strip(ask = null))
        assertEquals(InboxStrip.LeftFromYesterday(3), strip(ask = null, banner = null))
        assertEquals(InboxStrip.Telegram, strip(ask = null, banner = null, carried = 0))
        assertNull(strip(ask = null, banner = null, carried = 0, telegram = false))
    }

    @Test
    fun questionAboveThePlate_silencesEveryStrip() {
        assertNull(strip(question = true))
        assertNull(strip(question = true, banner = denied))
        assertNull(strip(question = true, banner = null, ask = null))
    }

    @Test
    fun projectPage_hasNeitherYesterdayNorTelegram() {
        assertNull(strip(inboxPage = false, banner = null, ask = null))
        assertEquals(InboxStrip.NotificationsOff(off), strip(inboxPage = false, ask = null))
        assertEquals(InboxStrip.OfferToRemind(gift), strip(inboxPage = false, banner = null))
    }

    @Test
    fun notificationsOff_areNoNewsUntilATaskHasATime() {
        assertNull(strip(banner = off, timed = false, ask = null, carried = 0, telegram = false))
        assertNull(strip(banner = denied, timed = false, ask = null, carried = 0, telegram = false))
        assertNull(strip(inboxPage = false, banner = denied, timed = false, ask = null))
        // The place goes to the next one, it is not left empty.
        assertEquals(InboxStrip.LeftFromYesterday(3), strip(banner = denied, timed = false, ask = null))
    }

    @Test
    fun timedTask_isAnOpenOneOnAnyPage() {
        fun page(id: Long, vararg items: ChecklistFillItem) = InboxPage(id, "$id", id == 1L, items.map { InboxTask(item = it) })
        fun timed(vararg pages: InboxPage) = InboxScreenState.Content(pages = pages.toList()).hasTimedTask()
        val plain = ChecklistFillItem(text = "Buy bread", checked = false)
        val dated = plain.withReminderAt(5L)

        assertFalse(timed(page(1L)))
        assertFalse(timed(page(1L, plain), page(2L, plain)))
        assertFalse(timed(page(1L, ChecklistFillItem(text = "Buy bread", checked = true).withReminderAt(5L))))
        assertTrue(timed(page(1L, plain, dated)))
        assertTrue(timed(page(1L), page(2L, dated)))
        assertTrue(timed(page(1L, plain.withRepeatRule(ReminderRepeatRule(RepeatType.DAILY), 540, 5L))))
    }

    @Test
    fun notificationsOff_blockAHintOnlyWhenTheyShow() {
        val item = ChecklistFillItem(text = "Buy bread", checked = false)
        fun content(task: ChecklistFillItem) = InboxScreenState.Content(
            pages = listOf(InboxPage(1L, "Inbox", true, listOf(InboxTask(item = task)))),
            notificationsBanner = off,
        )
        assertFalse(content(item).leavesNoRoomForHint())
        assertTrue(content(item.withReminderAt(5L)).leavesNoRoomForHint())
    }
}
