package com.antonchuraev.homesearchchecklist.feature.paywall.presentation

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.antonchuraev.homesearchchecklist.core.common.api.AiModelArm
import com.antonchuraev.homesearchchecklist.core.common.api.AiModelExperimentTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsParams
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.AppViewModel
import com.antonchuraev.homesearchchecklist.core.navigation.api.AppNavRoute
import com.antonchuraev.homesearchchecklist.core.navigation.api.AppNavigator
import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.RemoteConfigDefaults
import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.RemoteConfigKeys
import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.RemoteConfigProvider
import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.freeChecklistLimit
import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.freeFillLimit
import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.freeReminderLimit
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.ConversionEventHelper
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.getDeviceCountry
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.PlayStoreVersionProvider
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.PaywallErrorCode
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.PaywallException
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.isRetryableCatalogError
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.PaywallRemoteConfig
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.PurchaseAnalyticsContext
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.PurchaseResult
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.RestoreResult
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.usecase.GetOfferingsUseCase
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.usecase.GetPaywallConfigUseCase
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.usecase.GetSubscriptionStatusUseCase
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.usecase.PurchaseProductUseCase
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.usecase.RestorePurchasesUseCase
import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.concurrent.Volatile

private const val TAG = "PaywallViewModel"

// How long the post-cancel reason picker lingers on the "Thanks" stage before auto-dismissing.
private const val THANKS_DISMISS_DELAY_MS = 800L

// `error_code` of a tap-triggered reload that succeeded as a request but carried no products.
// Not a PaywallErrorCode: nothing failed, the offering is simply empty.
private const val RELOAD_ERROR_EMPTY_CATALOG = "EMPTY_CATALOG"

class PaywallViewModel(
    savedStateHandle: SavedStateHandle,
    private val navigator: AppNavigator,
    private val getOfferingsUseCase: GetOfferingsUseCase,
    // Same resolver [GetOfferingsUseCase] uses to pick WHICH offering to request. Injected here so
    // the impression event can report the configured offer (the CurrentOfferTrialVSNoTrial arm)
    // without waiting for — or depending on — the RevenueCat catalog load. Pure + synchronous:
    // it only parses the already-activated `paywall_config` RC string.
    private val getPaywallConfigUseCase: GetPaywallConfigUseCase,
    private val purchaseProductUseCase: PurchaseProductUseCase,
    private val restorePurchasesUseCase: RestorePurchasesUseCase,
    private val analyticsTracker: AnalyticsTracker,
    private val remoteConfigProvider: RemoteConfigProvider,
    private val logger: AppLogger? = null,
    sourceOverride: String? = null,
    forceVariantOverride: String? = null,
    // AI-model A/B attribution: read the persisted arm so the purchase events carry which model the
    // user was on. Best-effort + nullable so pure-VM tests can omit it; the purchase never depends
    // on it. See [AiModelExperimentTracker].
    private val aiModelExperimentTracker: AiModelExperimentTracker? = null,
    // Once-per-app-session cap for the post-cancel reason sheet. Koin `single` (shared across VM
    // instances); default instance lets pure-VM tests omit it (fresh gate → shouldShow()=true).
    private val cancelReasonGate: CancelReasonSessionGate = CancelReasonSessionGate(),
    // Reads the real RevenueCat entitlement to guard the post-cancel sheet against the iOS 18.3–18.5
    // StoreKit "userCancelled=true on a successful purchase" bug. Nullable default so pure-VM tests
    // (which never exercise the iOS path) can omit it.
    private val getSubscriptionStatusUseCase: GetSubscriptionStatusUseCase? = null,
    // Resolves a localized string. A seam, not a second source of copy: production always goes
    // through Compose Resources; a plain JVM host test cannot (`Resources.getSystem not mocked`),
    // which used to make every path that ends in a user-visible message untestable.
    private val resolveString: suspend (StringResource) -> String = { getString(it) },
    // Play Store versionName for the purchase events (Android only). Bound per platform in
    // paywallDataModule; the default (no Play Store) is what pure-VM tests have always observed.
    private val playStoreVersionProvider: PlayStoreVersionProvider = PlayStoreVersionProvider { null },
) : AppViewModel<PaywallState, PaywallIntent, Nothing>() {

    private val source: String = sourceOverride
        ?: savedStateHandle[AppNavRoute.Paywall::source.name]
        ?: "unknown"

    /**
     * WHICH paywall UI this instance drives, derived from [source]. Both onboarding hosts pass
     * [AnalyticsEvents.Paywall.SOURCE_ONBOARDING_TRIAL]; everything else reaches the paywall via
     * `navigateToPaywall`, i.e. the standalone screen. Attached to every funnel event so an
     * onboarding impression is never pooled with a limit-gate impression.
     */
    private val surface: String =
        if (source == AnalyticsEvents.Paywall.SOURCE_ONBOARDING_TRIAL) {
            AnalyticsEvents.Paywall.SURFACE_ONBOARDING
        } else {
            AnalyticsEvents.Paywall.SURFACE_PAYWALL_SCREEN
        }

    /**
     * A purchase started by an earlier tap is still running. Analytics-only — deliberately NOT
     * [PaywallState.isPurchasing]: that one is set inside the purchase coroutine (one dispatch
     * later) and drives the UI, so it cannot see a second tap that lands in the same frame, which
     * is exactly the tap we want to mark. Never gates the purchase itself.
     */
    private var purchaseInFlight: Boolean = false

    /** The running catalog load, if any — makes [loadProducts] single-flight. */
    private var catalogLoadJob: Job? = null

    /**
     * A tap on the subscribe CTA found the catalog empty and is waiting for the load to finish.
     * Consumed by [loadProducts] when the request returns: it decides whether the outcome is
     * announced to the user as the answer to their tap. Main-thread only, like the rest of the VM.
     */
    private var tapAwaitsCatalog: Boolean = false

    private val _screenState = MutableStateFlow(PaywallState(source = source))
    override val screenState: StateFlow<PaywallState> = _screenState.asStateFlow()

    // Lazily populated after getOfferings() completes.
    // Attached to all purchase-related events for diagnostics.
    // Updated and read on the same viewModelScope coroutine — single-threaded access.
    private var analyticsContext: PurchaseAnalyticsContext? = null

    // Persisted AI-model A/B arm, read once at init (deterministic per user + persisted, so a single
    // read is enough). Attached to the purchase funnel events. Null until loaded / when unknown —
    // best-effort, so if the read hasn't finished by tap time the params are simply omitted.
    @Volatile
    private var experimentArm: AiModelArm? = null

    // Captured at PurchaseResult.Cancelled time so the later CANCEL_REASON / CANCEL_REASON_DISMISSED
    // events carry the SAME source/product_id/sku_id/plan_type params as PURCHASE_CANCELLED (they
    // join in analytics). Set on the viewModelScope coroutine, read on the same scope — single-thread.
    private var cancelReasonBaseParams: Map<String, Any> = emptyMap()

    // Maps raw string to PaywallVariant enum; forceVariant (from debug/nav arg) overrides RC.
    private fun parseVariant(raw: String?): PaywallVariant = when (raw) {
        "timeline", "timeline_v1" -> PaywallVariant.Timeline
        "features", "features_v1" -> PaywallVariant.Features
        "compare", "compare_v1"   -> PaywallVariant.Compare
        else -> PaywallVariant.Features  // safe default
    }

    // Match yearly/monthly by id substring + period fallback. Hardcoded full ids
    // ("premium_yearly:main-20") are brittle — RC SDK strips basePlan suffix on
    // Google Play and storeProduct.period was observed null for yearly on KZ.
    // ID substring is the most reliable primary signal.
    private fun selectProductForPlan(
        plan: PaywallPlan,
        products: List<com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.PaywallProduct>,
    ) = when (plan) {
        PaywallPlan.Yearly  -> products.find {
            it.id.contains("year", ignoreCase = true) ||
                it.id.contains("annual", ignoreCase = true) ||
                it.periodString?.contains("year") == true
        }
        PaywallPlan.Monthly -> products.find {
            it.id.contains("month", ignoreCase = true) ||
                it.periodString?.contains("month") == true
        }
    }

    init {
        // Resolve variant: forceVariant nav-arg takes priority over Remote Config.
        // It MUST arrive via the constructor (Koin parametersOf) — reading it from
        // savedStateHandle is unreliable in Navigation 3 alpha (returns null ~58% of
        // opens), which silently dropped the debug variant override so every debug
        // variant button fell back to the Remote Config variant. savedStateHandle stays
        // as a last-resort fallback only.
        val forceVariant = forceVariantOverride
            ?: savedStateHandle[AppNavRoute.Paywall::forceVariant.name] as? String
        val rcVariant = remoteConfigProvider.getString(
            key = RemoteConfigKeys.PAYWALL_VARIANT,
            defaultValue = RemoteConfigDefaults.PAYWALL_VARIANT,
        )
        val resolvedVariant = parseVariant(forceVariant ?: rcVariant)

        // Resolve default plan from Remote Config.
        // "monthly" is the safe default — lower price shown first increases conversion
        // in price-sensitive markets (Ethiopia, LATAM, SEA). Can be remotely switched
        // to "yearly" for markets where annual converts better.
        val rcDefaultPlan = remoteConfigProvider.getString(
            key = RemoteConfigKeys.PAYWALL_DEFAULT_PLAN,
            defaultValue = RemoteConfigDefaults.PAYWALL_DEFAULT_PLAN,
        )
        val resolvedPlan = when (rcDefaultPlan.lowercase()) {
            "yearly" -> PaywallPlan.Yearly
            else -> PaywallPlan.Monthly // safe default for all other values
        }

        _screenState.update {
            it.copy(
                variant = resolvedVariant,
                selectedPlan = resolvedPlan,
                freeChecklistLimit = remoteConfigProvider.freeChecklistLimit(),
                freeFillLimit = remoteConfigProvider.freeFillLimit(),
                freeReminderLimit = remoteConfigProvider.freeReminderLimit(),
            )
        }

        analyticsTracker.setUserProperties(
            mapOf(
                "paywall_variant" to resolvedVariant.name,
                "paywall_default_plan" to resolvedPlan.name.lowercase(),
            ),
        )
        // WHICH offer this impression was configured to show — the CurrentOfferTrialVSNoTrial arm.
        // Resolved here, in init, from the already-activated `paywall_config` RC value, i.e. BEFORE
        // RevenueCat is contacted: an unconditional dimension on an unconditional event.
        //
        // It replaces nothing. The `current_offer` USER-property below (set in
        // loadProducts().onSuccess) reports the offering RevenueCat actually DELIVERED and stays
        // exactly where it is — with the catalog failing most of the time in prod it was written
        // for a minority of impressions, which is precisely why the arm could not be read off it.
        // Keeping both makes the configured-vs-delivered gap visible instead of invisible.
        val configuredOffer =
            getPaywallConfigUseCase().currentOffer ?: PaywallRemoteConfig.DEFAULT_OFFER

        // ONE map, TWO wire names. `paywall_opened` is the historical name the PaywallsV1 A/B
        // experiment and the existing dashboards read; `paywall_shown` is the funnel-entry name.
        // They used to be emitted from different layers with different coverage — `paywall_shown`
        // only from PaywallRoute, so neither onboarding paywall produced an impression while both
        // produced purchase taps, which is what inflated "paywall → tap" to ~71%. Emitting both
        // from the same map at the same point makes that drift structurally impossible. Neither
        // name may be renamed or dropped: historical series hang off both.
        val impressionParams = buildMap {
            put(AnalyticsParams.SOURCE, source)
            put(AnalyticsParams.SURFACE, surface)
            put(AnalyticsParams.VARIANT, resolvedVariant.name)
            put(AnalyticsParams.CONFIGURED_OFFER, configuredOffer)
            put("default_plan", resolvedPlan.name.lowercase())
            getDeviceCountry()?.let { put("country", it) }
            playStoreVersionProvider.playStoreVersion()?.let { put("play_store_version", it) }
        }
        analyticsTracker.event("paywall_opened", impressionParams)
        analyticsTracker.event(AnalyticsEvents.Paywall.SHOWN, impressionParams)

        // Read the persisted A/B arm off the main path — best-effort attribution for the purchase
        // funnel. Never blocks product load or the purchase itself.
        aiModelExperimentTracker?.let { tracker ->
            viewModelScope.launch {
                experimentArm = runCatching { tracker.current() }.getOrNull()
            }
        }

        loadProducts()
    }

    /**
     * AI-model A/B dimensions for the purchase funnel, or empty when the arm is unknown. Added to
     * both [AnalyticsEvents.Paywall.PURCHASE_BUTTON_CLICKED] and
     * [AnalyticsEvents.Paywall.PURCHASE_COMPLETED] so revenue can be split by which model the user
     * was on — the north-star of the model experiment.
     */
    private fun modelArmParams(): Map<String, Any> = buildMap {
        experimentArm?.let { arm ->
            put(AnalyticsParams.AI_MODEL_VARIANT, arm.variant)
            arm.modelId?.let { put(AnalyticsParams.AI_MODEL_ID, it) }
        }
    }

    override fun onIntent(intent: PaywallIntent) {
        when (intent) {
            PaywallIntent.LoadProducts -> loadProducts()
            is PaywallIntent.SelectProduct -> selectProduct(intent.productId)
            PaywallIntent.Purchase -> purchase()
            PaywallIntent.RestorePurchases -> restorePurchases()
            PaywallIntent.DismissError -> dismissError()
            PaywallIntent.Close -> {
                analyticsTracker.event(
                    AnalyticsEvents.Paywall.CLOSED,
                    mapOf(AnalyticsParams.SOURCE to source),
                )
                navigator.onBack()
            }
            is PaywallIntent.SelectPlan -> {
                _screenState.update { it.copy(selectedPlan = intent.plan) }
                analyticsTracker.event(
                    "plan_selected",
                    mapOf(
                        "variant" to _screenState.value.variant.name,
                        "plan"    to intent.plan.name,
                    ),
                )
            }
            is PaywallIntent.SelectCancelReason -> selectCancelReason(intent.reason)
            PaywallIntent.DismissCancelReason -> dismissCancelReason()
            PaywallIntent.ConsumeSupportRequest ->
                _screenState.update { it.copy(openSupportRequested = false) }
        }
    }

    private fun selectCancelReason(reason: CancelReason) {
        // Debounce: once a reason is picked we leave the Asking stage. Ignore repeat/late taps so a
        // fast double-tap cannot emit CANCEL_REASON twice or launch a second auto-dismiss coroutine.
        if (_screenState.value.cancelReasonStage != CancelReasonStage.Asking) return

        analyticsTracker.event(
            AnalyticsEvents.Paywall.CANCEL_REASON,
            cancelReasonBaseParams + (AnalyticsParams.REASON to reason.key),
        )

        // A payment issue is actionable — route the user to Support instead of a dead-end thank-you.
        // PaywallRoute owns the mailto (VM stays UriHandler-free); we just flag + close the sheet.
        if (reason == CancelReason.PAYMENT_ISSUE) {
            _screenState.update {
                it.copy(showCancelReasonSheet = false, openSupportRequested = true)
            }
            return
        }

        // Show a brief thank-you, then auto-dismiss — feedback on every action.
        _screenState.update { it.copy(cancelReasonStage = CancelReasonStage.Thanks) }
        viewModelScope.launch {
            delay(THANKS_DISMISS_DELAY_MS)
            _screenState.update { it.copy(showCancelReasonSheet = false) }
        }
    }

    private fun dismissCancelReason() {
        // A swipe/scrim-dismiss during the Thanks stage is NOT a separate "dismissed" outcome — the
        // reason was already recorded. Close silently so one cancellation never counts as both a
        // reason AND a dismissal (which would inflate the dismissed rate).
        if (_screenState.value.cancelReasonStage == CancelReasonStage.Thanks) {
            _screenState.update { it.copy(showCancelReasonSheet = false) }
            return
        }
        // "Not now" / swipe-dismiss from the Asking stage is still a measurable outcome — never a
        // silent exit.
        analyticsTracker.event(
            AnalyticsEvents.Paywall.CANCEL_REASON_DISMISSED,
            cancelReasonBaseParams,
        )
        _screenState.update { it.copy(showCancelReasonSheet = false) }
    }

    /**
     * Loads the catalog. Single-flight: while one load runs, another is never started — impatient
     * taps on a dead catalog must not fan out into parallel store requests.
     *
     * @param startedByTap the load was started by a tap on the subscribe CTA over an empty catalog
     *   (see [purchase]). Such a reload reports itself as ONE
     *   [AnalyticsEvents.Paywall.PRODUCTS_RELOAD_ON_TAP] and stays out of the `products_load_*`
     *   series, which counts one load per paywall open.
     */
    private fun loadProducts(startedByTap: Boolean = false) {
        if (catalogLoadJob?.isActive == true) {
            logger?.info(TAG, "[PAYWALL] loadProducts() skipped — a catalog load is already running")
            return
        }
        catalogLoadJob = viewModelScope.launch {
            _screenState.update {
                it.copy(
                    isLoading = true,
                    isReloadingCatalog = startedByTap,
                    error = null,
                    notice = null,
                )
            }
            logger?.info(TAG, "[PAYWALL] loadProducts() start — source=$source, startedByTap=$startedByTap")

            val result = getOfferingsUseCase()

            // Read AFTER the request: a tap that landed while it was in flight is owed the same
            // feedback as the tap that started it.
            val tapWaiting = tapAwaitsCatalog
            tapAwaitsCatalog = false

            result
                .onSuccess { offering ->
                    val products = offering?.products ?: emptyList()

                    // Capture analytics context from successful offering load.
                    analyticsContext = PurchaseAnalyticsContext(
                        country = getDeviceCountry(),
                        appVersion = "",  // Amplitude SDK auto-attaches app_version from manifest
                        playStoreVersion = playStoreVersionProvider.playStoreVersion(),
                        billingClientReady = true,
                        offeringId = offering?.id,
                        packageCount = products.size,
                        availableSkuIds = products.map { it.id },
                    )

                    // Report the active offer (RevenueCat offering id from paywall_config) as a
                    // user property so analytics / A/B segments can split metrics by which offer
                    // the user was actually shown.
                    offering?.id?.let { activeOffer ->
                        analyticsTracker.setUserProperties(mapOf("current_offer" to activeOffer))
                    }

                    if (products.isEmpty()) {
                        val emptyReason = if (offering == null) "no_current_offering" else "empty_packages"
                        logger?.warning(TAG, "[PAYWALL] loadProducts() returned no products — $emptyReason")
                        if (startedByTap) {
                            trackReloadOnTap(
                                outcome = AnalyticsEvents.Paywall.RELOAD_OUTCOME_FAILED,
                                errorCode = RELOAD_ERROR_EMPTY_CATALOG,
                            )
                        } else {
                            analyticsTracker.event(AnalyticsEvents.Paywall.PRODUCTS_LOAD_EMPTY, buildMap {
                                put(AnalyticsParams.SOURCE, source)
                                put("reason", emptyReason)
                                analyticsContext?.toEventParams()?.let { putAll(it) }
                            })
                        }
                        // An offering with nothing in it is a catalog configuration state, not a
                        // connection problem — a tap is told so instead of "check your connection".
                        handleEmptyProducts(
                            if (tapWaiting) Res.string.paywall_billing_unavailable else Res.string.paywall_load_error,
                        )
                        return@launch
                    }

                    // Trust RevenueCat's trial data — do NOT fabricate a trial. Trial state is
                    // resolved per platform in the repository (Android: subscriptionOptions.freeTrial;
                    // iOS: introductoryDiscount) and carried on PaywallProduct.hasFreeTrial /
                    // freeTrialDays. A product with no trial (the *NoTrial offering, or a
                    // trial-ineligible user) genuinely has none; showing trial copy for it would be
                    // deceptive (Google Play policy). The UI selects trial vs no-trial copy via
                    // PaywallUiState.hasFreeTrial, derived from real freeTrialDays in PaywallRoute.
                    val defaultSelected = products.find { it.isPopular }?.id
                        ?: products.firstOrNull()?.id

                    logger?.info(TAG, "[PAYWALL] loadProducts() success — ${products.size} products loaded: ${products.joinToString { it.id }}")

                    if (startedByTap) {
                        trackReloadOnTap(outcome = AnalyticsEvents.Paywall.RELOAD_OUTCOME_SUCCESS)
                    } else {
                        // Fire products_load_success for conversion funnel tracking.
                        analyticsTracker.event(AnalyticsEvents.Paywall.PRODUCTS_LOAD_SUCCESS, buildMap {
                            put(AnalyticsParams.SOURCE, source)
                            analyticsContext?.toEventParams()?.let { putAll(it) }
                        })
                    }

                    // The tap that got us here bought nothing, and must not: the billing sheet may
                    // only open for a price the paywall has already shown. Say that the prices are
                    // here now and that the next tap continues — never a silent no-op.
                    val notice = if (tapWaiting) resolveString(Res.string.paywall_prices_loaded) else null

                    _screenState.update {
                        it.copy(
                            isLoading = false,
                            isReloadingCatalog = false,
                            products = products,
                            selectedProductId = defaultSelected,
                            notice = notice,
                        )
                    }
                }
                .onFailure { error ->
                    logger?.warning(TAG, "[PAYWALL] loadProducts() failed — ${error.message}")

                    // Capture context even on failure — critical for BILLING_UNAVAILABLE diagnosis.
                    // billingWasReady from PaywallException tells us whether Play Billing was
                    // connected before the call (false = race condition, true = network/backend error).
                    val billingWasReady = (error as? PaywallException)?.billingWasReady ?: false
                    analyticsContext = PurchaseAnalyticsContext(
                        country = getDeviceCountry(),
                        appVersion = "",
                        playStoreVersion = playStoreVersionProvider.playStoreVersion(),
                        billingClientReady = billingWasReady,
                        offeringId = null,
                        packageCount = 0,
                        availableSkuIds = emptyList(),
                    )
                    val params = buildMap<String, Any> {
                        put(AnalyticsParams.SOURCE, source)
                        put(AnalyticsParams.ERROR, (error.message ?: "unknown").take(100))
                        if (error is PaywallException) {
                            put("error_code", error.errorCode.name)
                            put("underlying_error", (error.underlyingError ?: "none").take(100))
                        }
                        analyticsContext?.toEventParams()?.let { putAll(it) }
                    }
                    val errorCode = (error as? PaywallException)?.errorCode
                    if (startedByTap) {
                        trackReloadOnTap(
                            outcome = AnalyticsEvents.Paywall.RELOAD_OUTCOME_FAILED,
                            errorCode = errorCode?.name ?: PaywallErrorCode.UNKNOWN.name,
                            extra = params,
                        )
                    } else {
                        analyticsTracker.event(AnalyticsEvents.Paywall.PRODUCTS_LOAD_FAILED, params)
                    }

                    // A tap gets the reason, not the generic text: retrying helps with a network or
                    // store hiccup and is pointless on a device that cannot sell at all. An error
                    // without a code is treated as transient — the button stays usable either way.
                    val message = when {
                        !tapWaiting -> Res.string.paywall_load_error
                        errorCode?.isRetryableCatalogError() ?: true -> Res.string.paywall_reload_failed_retry
                        else -> Res.string.paywall_billing_unavailable
                    }
                    handleEmptyProducts(message)
                }
        }
    }

    private fun trackReloadOnTap(
        outcome: String,
        errorCode: String? = null,
        extra: Map<String, Any> = emptyMap(),
    ) {
        analyticsTracker.event(
            AnalyticsEvents.Paywall.PRODUCTS_RELOAD_ON_TAP,
            buildMap {
                // Diagnostics first, so the fixed keys below always win.
                putAll(extra)
                analyticsContext?.toEventParams()?.let { putAll(it) }
                put(AnalyticsParams.SOURCE, source)
                put(AnalyticsParams.SURFACE, surface)
                put(AnalyticsParams.OUTCOME, outcome)
                errorCode?.let { put(AnalyticsParams.ERROR_CODE, it) }
            },
        )
    }

    private suspend fun handleEmptyProducts(message: StringResource) {
        val errorMessage = resolveString(message)
        _screenState.update {
            it.copy(
                isLoading = false,
                isReloadingCatalog = false,
                products = emptyList(),
                error = errorMessage
            )
        }
    }

    private fun selectProduct(productId: String) {
        _screenState.update { it.copy(selectedProductId = productId) }
    }

    private fun purchase() {
        val currentState = _screenState.value
        val selectedProduct = selectProductForPlan(currentState.selectedPlan, currentState.products)

        // Read-then-set, synchronously, so a second tap landing in the SAME frame as the first is
        // reported as the duplicate it is instead of as a second user intent. Marked, never
        // dropped — the duplicate rate measures how long the billing sheet keeps users waiting.
        //
        // Only the READ happens here. The flag is set further down, on the one path that also
        // creates the job whose invokeOnCompletion clears it: the "no product" branch below returns
        // without a job, so setting it here would leak `true` forever and misreport EVERY later tap
        // as a repeat — the same funnel numerator this fix is restoring, zeroed again but silently.
        val isRepeatTap = purchaseInFlight

        // Emitted BEFORE the product lookup is judged: this event counts user INTENT, and the user
        // tapped Subscribe whether or not the catalog can serve it. It used to sit below the early
        // return, so with ~68% of catalog loads failing in prod it hid 283 of 454 real taps (62%) —
        // the funnel read 171 taps and looked healthy while most users tapped into an error.
        // Product-scoped params are attached only when a product actually resolved.
        analyticsTracker.event(
            AnalyticsEvents.Paywall.PURCHASE_BUTTON_CLICKED,
            buildMap {
                put(AnalyticsParams.SOURCE, source)
                put(AnalyticsParams.SURFACE, surface)
                put(AnalyticsParams.IS_REPEAT_TAP, isRepeatTap)
                put("variant", currentState.variant.name)
                put("selected_plan", currentState.selectedPlan.name)
                put("plan_type", currentState.selectedPlan.name.lowercase())
                selectedProduct?.let { product ->
                    put(AnalyticsParams.PRODUCT_ID, product.id)
                    put(AnalyticsParams.HAS_FREE_TRIAL, product.hasFreeTrial)
                    put("sku_id", product.id)
                }
                analyticsContext?.toEventParams()?.let { putAll(it) }
                putAll(modelArmParams())
            },
        )

        if (selectedProduct == null) {
            // Expected product missing from offering — show error instead of silently
            // buying a different product (compliance: user paid based on shown price).
            // ADDITIONAL diagnostics next to the tap above, never a substitute for it.
            analyticsTracker.event(
                "purchase_product_not_found",
                buildMap {
                    put("source", source)
                    put("selected_plan", currentState.selectedPlan.name)
                    put("available_product_ids", currentState.products.joinToString(",") { it.id }.take(100))
                    put("available_periods", currentState.products.joinToString(",") { it.periodString.orEmpty() }.take(100))
                    analyticsContext?.toEventParams()?.let { putAll(it) }
                },
            )
            if (currentState.products.isEmpty()) {
                // The catalog never arrived (or arrived empty). Repeating the same error on every
                // tap left the paywall dead until it was reopened. Ask for the catalog again instead; the load
                // reports back to this tap (prices are here / why not), and a load already running
                // is joined rather than duplicated.
                logger?.warning(TAG, "[PAYWALL] purchase() tapped on an empty catalog — reloading it")
                tapAwaitsCatalog = true
                loadProducts(startedByTap = true)
                return
            }
            // Catalog loaded, but nothing in it serves the selected plan.
            logger?.warning(
                TAG,
                "[PAYWALL] purchase() — no product for plan=${currentState.selectedPlan.name} " +
                    "among ${currentState.products.joinToString { it.id }}",
            )
            viewModelScope.launch {
                val errorMessage = resolveString(Res.string.paywall_load_error)
                _screenState.update {
                    it.copy(isPurchasing = false, error = errorMessage)
                }
            }
            return
        }

        logger?.info(TAG, "[PAYWALL] purchase() initiated: plan=${currentState.selectedPlan.name}, sku=${selectedProduct.id}, pkg=${selectedProduct.packageId}")

        // Set only now: from here on a purchaseJob is guaranteed, and so is the clearing below.
        purchaseInFlight = true

        val purchaseJob = viewModelScope.launch {
            _screenState.update { it.copy(isPurchasing = true, error = null, notice = null) }

            when (val result = purchaseProductUseCase(selectedProduct.packageId)) {
                is PurchaseResult.Success -> {
                    analyticsTracker.event(AnalyticsEvents.Paywall.PURCHASE_COMPLETED, buildMap {
                        put(AnalyticsParams.SOURCE, source)
                        put(AnalyticsParams.SURFACE, surface)
                        put(AnalyticsParams.PRODUCT_ID, selectedProduct.id)
                        put("sku_id", selectedProduct.id)
                        put("plan_type", currentState.selectedPlan.name.lowercase())
                        put(AnalyticsParams.HAS_FREE_TRIAL, selectedProduct.hasFreeTrial)
                        put("price_str", selectedProduct.priceString.take(100))
                        analyticsContext?.toEventParams()?.let { putAll(it) }
                        putAll(modelArmParams())
                    })
                    conversionEventHelper.logConversionEvent(result, selectedProduct)
                    _screenState.update {
                        it.copy(isPurchasing = false, purchaseSuccess = true)
                    }
                    // Navigate to subscription status after successful purchase
                    navigator.navigateToSubscriptionStatus(showSuccessMessage = true)
                }
                is PurchaseResult.Cancelled -> {
                    val cancelParams = buildMap<String, Any> {
                        put(AnalyticsParams.SOURCE, source)
                        put(AnalyticsParams.SURFACE, surface)
                        put(AnalyticsParams.PRODUCT_ID, selectedProduct.id)
                        put("sku_id", selectedProduct.id)
                        put("plan_type", currentState.selectedPlan.name.lowercase())
                        analyticsContext?.toEventParams()?.let { putAll(it) }
                    }
                    analyticsTracker.event(AnalyticsEvents.Paywall.PURCHASE_CANCELLED, cancelParams)
                    // Reuse the exact same param set for the reason-picker events so they join.
                    cancelReasonBaseParams = cancelParams

                    // iOS 18.4 guard: StoreKit is known to report userCancelled=true on a
                    // SUCCESSFUL purchase (observed 18.3–18.5). Guard on the REAL RevenueCat
                    // entitlement — not a local flag the Cancelled branch never sets — so a spurious
                    // "cancel" on a just-bought-premium user does not trigger the survey. Android's
                    // live path is never premium-active here, so it is unaffected.
                    val premiumActive = getSubscriptionStatusUseCase?.invoke()?.first()?.isActive == true
                    if (!premiumActive && cancelReasonGate.shouldShow()) {
                        cancelReasonGate.markShown()
                        _screenState.update {
                            it.copy(
                                isPurchasing = false,
                                showCancelReasonSheet = true,
                                cancelReasonStage = CancelReasonStage.Asking,
                            )
                        }
                    } else {
                        _screenState.update { it.copy(isPurchasing = false) }
                    }
                }
                is PurchaseResult.Error -> {
                    analyticsTracker.event(AnalyticsEvents.Paywall.PURCHASE_FAILED, buildMap {
                        put(AnalyticsParams.SOURCE, source)
                        put(AnalyticsParams.SURFACE, surface)
                        put(AnalyticsParams.PRODUCT_ID, selectedProduct.id)
                        put("sku_id", selectedProduct.id)
                        put("plan_type", currentState.selectedPlan.name.lowercase())
                        put(AnalyticsParams.HAS_FREE_TRIAL, selectedProduct.hasFreeTrial)
                        put(AnalyticsParams.ERROR, result.message.take(100))
                        put("error_code", result.errorCode ?: "unknown")
                        put("underlying_error", (result.underlyingError ?: "none").take(100))
                        analyticsContext?.toEventParams()?.let { putAll(it) }
                    })
                    // Friendly localized message instead of the raw RevenueCat error
                    // (raw text preserved in the analytics event above).
                    _screenState.update {
                        it.copy(isPurchasing = false, error = resolveString(Res.string.paywall_purchase_failed))
                    }
                }
            }
        }
        // Clears on EVERY exit — normal completion, a throw from a result branch, or cancellation
        // when the VM dies mid-purchase. A leaked `true` would misreport every later tap as a
        // repeat and quietly zero the funnel numerator.
        purchaseJob.invokeOnCompletion { purchaseInFlight = false }
    }

    private fun restorePurchases() {
        analyticsTracker.event(
            AnalyticsEvents.Paywall.RESTORE_BUTTON_CLICKED,
            mapOf(AnalyticsParams.SOURCE to source),
        )

        viewModelScope.launch {
            _screenState.update { it.copy(isRestoring = true, error = null) }

            when (val result = restorePurchasesUseCase()) {
                is RestoreResult.Success -> {
                    analyticsTracker.event(
                        AnalyticsEvents.Paywall.RESTORE_COMPLETED,
                        mapOf(AnalyticsParams.SOURCE to source),
                    )
                    _screenState.update {
                        it.copy(isRestoring = false, purchaseSuccess = true)
                    }
                    // Navigate to subscription status after successful restore.
                    // showSuccessMessage=true surfaces the "🎉 Welcome to Premium" toast on
                    // the destination — same success feedback as a fresh purchase.
                    navigator.navigateToSubscriptionStatus(showSuccessMessage = true)
                }
                is RestoreResult.NoActiveSubscription -> {
                    analyticsTracker.event(
                        AnalyticsEvents.Paywall.RESTORE_NO_SUBSCRIPTION,
                        mapOf(AnalyticsParams.SOURCE to source),
                    )
                    _screenState.update {
                        it.copy(isRestoring = false, error = resolveString(Res.string.paywall_no_subscription_found))
                    }
                }
                is RestoreResult.Error -> {
                    analyticsTracker.event(AnalyticsEvents.Paywall.RESTORE_FAILED, mapOf(
                        AnalyticsParams.SOURCE to source,
                        AnalyticsParams.ERROR to (result.message).take(100),
                        "error_code" to (result.errorCode ?: "unknown"),
                        "underlying_error" to (result.underlyingError ?: "none").take(100)
                    ))
                    // Show a friendly localized message — NOT the raw RevenueCat error
                    // (English-only, sometimes a dev string). Raw text stays in analytics above.
                    _screenState.update {
                        it.copy(isRestoring = false, error = resolveString(Res.string.paywall_restore_failed))
                    }
                }
            }
        }
    }

    private val conversionEventHelper = ConversionEventHelper(analyticsTracker, logger)

    private fun dismissError() {
        // One snackbar slot on screen, two sources — dismissing it clears both.
        _screenState.update { it.copy(error = null, notice = null) }
    }
}
