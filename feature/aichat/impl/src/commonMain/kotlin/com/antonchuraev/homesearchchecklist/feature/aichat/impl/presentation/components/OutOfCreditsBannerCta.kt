package com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.components

import com.antonchuraev.homesearchchecklist.desingsystem.components.credits.OutOfCreditsBannerState
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.ChatScreenIntent

/**
 * What the banner's button sends: Free → paywall, Guest → the host's Google sign-in, Premium has no
 * button. One mapping for every surface that hosts the banner (ChatScreen, the v2 dock, the overlay).
 * The banner itself lives in `core/designsystem` (`components.credits.OutOfCreditsBanner`).
 */
fun OutOfCreditsBannerState.ctaIntent(): ChatScreenIntent? = when (this) {
    is OutOfCreditsBannerState.Free -> ChatScreenIntent.OnPaywallCtaClick
    OutOfCreditsBannerState.Guest -> ChatScreenIntent.OnOutOfCreditsSignInClick
    is OutOfCreditsBannerState.Premium -> null
}
