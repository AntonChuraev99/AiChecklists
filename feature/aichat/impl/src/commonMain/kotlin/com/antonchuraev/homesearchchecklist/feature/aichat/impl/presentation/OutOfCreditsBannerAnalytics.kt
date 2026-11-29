package com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation

import com.antonchuraev.homesearchchecklist.desingsystem.components.credits.OutOfCreditsBannerState

/** Analytics `variant` of the banner (`ai_chat_out_of_credits_banner_shown` / `_cta_tapped`). */
val OutOfCreditsBannerState.analyticsVariant: String
    get() = when (this) {
        is OutOfCreditsBannerState.Free -> "free"
        is OutOfCreditsBannerState.Premium -> "premium"
        OutOfCreditsBannerState.Guest -> "guest"
    }
