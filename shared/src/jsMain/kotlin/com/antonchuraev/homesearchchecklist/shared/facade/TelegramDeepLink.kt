package com.antonchuraev.homesearchchecklist.shared.facade

import com.antonchuraev.homesearchchecklist.feature.user.data.remote.TelegramLinkToken

/**
 * The bot link for a `TelegramLinkPurpose` of the web contract. `premium` → `start=premium_<token>`:
 * the bot links the account and opens the subscription at once (`telegram-bot/src/start.ts`).
 * Anything else → the server's link as is.
 */
internal fun telegramDeepLink(link: TelegramLinkToken, purpose: String): String =
    if (purpose == "premium") {
        link.deepLink.replace("start=${link.token}", "start=premium_${link.token}")
    } else {
        link.deepLink
    }
