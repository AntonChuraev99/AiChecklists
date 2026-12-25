package com.antonchuraev.homesearchchecklist.shared.facade

import com.antonchuraev.homesearchchecklist.feature.user.data.remote.TelegramLinkToken
import kotlin.test.Test
import kotlin.test.assertEquals

class TelegramDeepLinkTest {

    private val token = "Ab3_-".repeat(8) + "xYz"
    private val link = TelegramLinkToken(token, "https://t.me/gisti_app_bot?start=$token", 600)

    @Test
    fun premiumOpensTheSubscriptionAfterLinking() {
        assertEquals("https://t.me/gisti_app_bot?start=premium_$token", telegramDeepLink(link, "premium"))
    }

    @Test
    fun linkKeepsTheServerLink() {
        assertEquals(link.deepLink, telegramDeepLink(link, "link"))
    }
}
