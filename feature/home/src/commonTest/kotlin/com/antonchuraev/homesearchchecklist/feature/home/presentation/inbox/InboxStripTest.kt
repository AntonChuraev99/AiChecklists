package com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox

import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.NotificationsBannerUi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Which one strip stands above the list when several have something to say. */
class InboxStripTest {

    private val off = NotificationsBannerUi(reminderVariant = false, settingsRequired = false)
    private val denied = NotificationsBannerUi(reminderVariant = true, settingsRequired = true)

    /** Everything wants the place, unless switched off. */
    private fun strip(
        question: Boolean = false,
        inboxPage: Boolean = true,
        banner: NotificationsBannerUi? = off,
        remindAt: Long? = 5L,
        carried: Int = 3,
        telegram: Boolean = true,
    ) = inboxStrip(question, inboxPage, banner, remindAt, carried, telegram)

    @Test
    fun order() {
        assertEquals(InboxStrip.NotificationsOff(denied), strip(banner = denied))
        assertEquals(InboxStrip.OfferToRemind(5L), strip())
        assertEquals(InboxStrip.NotificationsOff(off), strip(remindAt = null))
        assertEquals(InboxStrip.LeftFromYesterday(3), strip(remindAt = null, banner = null))
        assertEquals(InboxStrip.Telegram, strip(remindAt = null, banner = null, carried = 0))
        assertNull(strip(remindAt = null, banner = null, carried = 0, telegram = false))
    }

    @Test
    fun questionAboveThePlate_silencesEveryStrip() {
        assertNull(strip(question = true))
        assertNull(strip(question = true, banner = denied))
        assertNull(strip(question = true, banner = null, remindAt = null))
    }

    @Test
    fun projectPage_hasNeitherYesterdayNorTelegram() {
        assertNull(strip(inboxPage = false, banner = null, remindAt = null))
        assertEquals(InboxStrip.NotificationsOff(off), strip(inboxPage = false, remindAt = null))
        assertEquals(InboxStrip.OfferToRemind(5L), strip(inboxPage = false, banner = null))
    }
}
