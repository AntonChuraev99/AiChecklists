package com.antonchuraev.homesearchchecklist.feature.paywall.presentation

import com.antonchuraev.homesearchchecklist.core.common.api.Intent
import com.antonchuraev.homesearchchecklist.core.common.api.State
import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.RemoteConfigDefaults
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.PaywallProduct

// ─── A/B Variant ──────────────────────────────────────────────────────────────

/**
 * Which paywall layout to show. Assigned via Remote Config in Phase 2.
 * Defaults to Timeline (current proven layout).
 */
enum class PaywallVariant { Timeline, Features, Compare }

// ─── Plan selection ───────────────────────────────────────────────────────────

/**
 * Which billing period the user has selected in the plan picker.
 * Phase 2 will map these to RevenueCat product IDs.
 */
enum class PaywallPlan { Yearly, Monthly }

// ─── UI State ─────────────────────────────────────────────────────────────────

/**
 * Display-only pricing strings — filled from RevenueCat offerings in Phase 2.
 * Safe defaults shown until real prices load.
 *
 * Defaults match production prices: $20/yr, $1.99/mo.
 * yearlySavings = 1 - (20 / (1.99 * 12)) = 1 - 0.838 ≈ 16%
 */
data class PaywallUiState(
    val yearlyPrice: String        = "$20",
    /** Monthly equivalent of yearly price (formatted, no period suffix). Combined
     *  with localized "/mo · billed annually" string in the UI layer. */
    val yearlyMonthly: String      = "$1.67",
    /** Nullable — null means savings badge is hidden (e.g. yearly is not actually cheaper). */
    val yearlySavings: String?     = "Save 16%",
    val monthlyPrice: String       = "$1.99",
    val trialDays: Int             = 3,
    /** Whether the selected offering actually grants a free trial. Drives trial vs
     *  no-trial copy (CTA, headlines, timeline). Computed from RevenueCat product data. */
    val hasFreeTrial: Boolean      = true,
    val ctaSubtext: String         = "Then $20/year. Cancel anytime.",
    val selectedPlan: PaywallPlan  = PaywallPlan.Monthly,
    val variant: PaywallVariant    = PaywallVariant.Timeline,
    /** Free limits named in the compare table; the checklist one also in the feature list. */
    val freeChecklistLimit: Int    = RemoteConfigDefaults.MAX_CHECKLISTS_FREE.toInt(),
    val freeFillLimit: Int         = RemoteConfigDefaults.MAX_FILLS_FREE.toInt(),
    val freeReminderLimit: Int     = RemoteConfigDefaults.MAX_RECURRING_REMINDERS_FREE.toInt(),
)

// ─── Post-cancel reason picker ────────────────────────────────────────────────

/** Stage of the post-cancel reason picker: pick a reason, then a brief thank-you. */
enum class CancelReasonStage { Asking, Thanks }

// ─── MVI State (ViewModel ↔ RevenueCat) ───────────────────────────────────────

data class PaywallState(
    val isLoading: Boolean = true,
    // The catalog is being asked for AGAIN because the subscribe CTA was tapped over an empty one.
    // Set together with [isLoading], and it changes what loading means: on first load nothing is
    // known yet, so the optimistic default offer stands in; on a reload the catalog is known to be
    // empty, so no price and no trial may be shown until real ones arrive. Drives the CTA spinner.
    val isReloadingCatalog: Boolean = false,
    val isPurchasing: Boolean = false,
    val isRestoring: Boolean = false,
    val products: List<PaywallProduct> = emptyList(),
    val selectedProductId: String? = null,
    val error: String? = null,
    // Non-error feedback (already localized), e.g. "prices loaded, tap again" after a tap-triggered
    // catalog reload. Separate from [error] so a success is never reported through the error
    // channel; the Route shows it in the same snackbar and DismissError clears both.
    val notice: String? = null,
    val purchaseSuccess: Boolean = false,
    val source: String = "unknown",
    // A/B test fields — populated from Remote Config
    val selectedPlan: PaywallPlan = PaywallPlan.Monthly,
    val variant: PaywallVariant   = PaywallVariant.Timeline,
    val freeChecklistLimit: Int   = RemoteConfigDefaults.MAX_CHECKLISTS_FREE.toInt(),
    val freeFillLimit: Int        = RemoteConfigDefaults.MAX_FILLS_FREE.toInt(),
    val freeReminderLimit: Int    = RemoteConfigDefaults.MAX_RECURRING_REMINDERS_FREE.toInt(),
    // Post-cancel reason picker — shown once per app session after PurchaseResult.Cancelled.
    val showCancelReasonSheet: Boolean = false,
    val cancelReasonStage: CancelReasonStage = CancelReasonStage.Asking,
    // One-shot request to open Support (mailto), consumed by PaywallRoute. Kept as a state flag
    // instead of a SideEffect because PaywallViewModel's SideEffect type is Nothing, and it keeps
    // the UriHandler out of the ViewModel (decoupled). Reset via ConsumeSupportRequest.
    val openSupportRequested: Boolean = false,
) : State

// ─── MVI Intent ───────────────────────────────────────────────────────────────

sealed interface PaywallIntent : Intent {
    data object LoadProducts : PaywallIntent
    data class SelectProduct(val productId: String) : PaywallIntent
    data object Purchase : PaywallIntent
    data object RestorePurchases : PaywallIntent
    data object DismissError : PaywallIntent
    data object Close : PaywallIntent
    // Phase 2: handled by ViewModel after RemoteConfig integration
    data class SelectPlan(val plan: PaywallPlan) : PaywallIntent

    // Post-cancel reason picker
    data class SelectCancelReason(val reason: CancelReason) : PaywallIntent
    data object DismissCancelReason : PaywallIntent
    /** PaywallRoute calls this after it has opened Support (mailto), to clear openSupportRequested. */
    data object ConsumeSupportRequest : PaywallIntent
}
