package com.antonchuraev.homesearchchecklist.navigation

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.desk_msg_pinned
import aichecklists.core.designsystem.generated.resources.error_save_failed
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.Dp
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsScreens
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.desingsystem.containers.AppScaffold
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.feature.paywall.data.PaywallConfig
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.premium.PremiumEntryPoint
import com.antonchuraev.homesearchchecklist.feature.paywall.presentation.components.CreditsChipSource
import com.antonchuraev.homesearchchecklist.feature.paywall.presentation.components.CreditsToolbarAction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.koin.compose.koinInject

/** Paywall `source` of the plan card. A wire value: the chip above it reports its own. */
internal const val OVERVIEW_PLAN_CARD_SOURCE = "v2_overview_plan_card"

private const val TAG = "Overview"

// The drawer's promo badge keeps the same two links as private constants.
private const val WEB_APP_URL = "https://app.gisti-ai.com/"
private const val GOOGLE_PLAY_URL = "https://play.google.com/store/apps/details?id=com.antonchuraev.aichecklists"

private enum class OverviewSheet { MorningSummary, Widgets, Voice }

/**
 * The "Overview" tab of the v2 navigation: the plan, the account, the settings people look for and every
 * door the drawer holds in the classic layout.
 *
 * ⚠️ The classic layout still draws [AppNavigationDrawerContent]. v2 has no drawer, so an item added there
 * must be added to `overviewGroups` too, or it is lost in v2. Projects and Calendar are left out on
 * purpose: both are tabs of the bottom bar.
 *
 * @param contentBottomPadding room under the last row for the bottom bar and the chat pill.
 * @param onNavigate receives a [DrawerDestination]; App.kt sends it to the router the drawer uses.
 */
// AppScaffold's scrollBehavior type is experimental, which forces the opt-in onto every call site.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OverviewScreen(
    contentBottomPadding: Dp,
    onNavigate: (destination: String) -> Unit,
    onRateApp: () -> Unit,
    onLeaveFeedback: () -> Unit,
    versionName: String,
    isGoogleLinked: Boolean,
    googleEmail: String?,
    googleDisplayName: String?,
    onSignInClick: () -> Unit,
    onSignOutClick: () -> Unit,
    /** Analytics `source` of the credits chip, [CreditsChipSource.V2_OVERVIEW]; **null draws no chip**. */
    creditsSource: String? = null,
) {
    val analytics: AnalyticsTracker = koinInject()
    val logger: AppLogger = koinInject()
    val premium: PremiumEntryPoint = koinInject()
    val sources = rememberOverviewSources()
    val state = rememberOverviewState(sources, isGoogleLinked, googleEmail, googleDisplayName, versionName)
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var sheet by rememberSaveable { mutableStateOf<OverviewSheet?>(null) }

    LaunchedEffect(Unit) { analytics.screenView(AnalyticsScreens.OVERVIEW) }

    fun onAction(action: OverviewAction) {
        when (action) {
            OverviewAction.Plan -> premium.open(isPremium = state.plan is OverviewPlan.Premium, source = OVERVIEW_PLAN_CARD_SOURCE)
            // "Account" opens the same Google flow, as the drawer's row does.
            OverviewAction.SignIn, OverviewAction.Account -> onSignInClick()
            OverviewAction.SignOut -> onSignOutClick()
            OverviewAction.MorningSummary -> sheet = OverviewSheet.MorningSummary
            OverviewAction.Widgets -> {
                analytics.event(
                    AnalyticsEvents.Desk.EXPORT_OPENED,
                    mapOf(AnalyticsEvents.Desk.PARAM_SOURCE to "overview", AnalyticsEvents.Desk.PARAM_KIND to DeskTileKind.Today.name),
                )
                sheet = OverviewSheet.Widgets
            }
            OverviewAction.Voice -> sheet = OverviewSheet.Voice
            OverviewAction.Language, OverviewAction.Theme, OverviewAction.Settings -> onNavigate(DrawerDestination.Settings)
            OverviewAction.AiChat -> onNavigate(DrawerDestination.AiChat)
            OverviewAction.Telegram -> onNavigate(DrawerDestination.Telegram)
            OverviewAction.Mcp -> onNavigate(DrawerDestination.Mcp)
            OverviewAction.Updates -> onNavigate(DrawerDestination.UpdateFeed)
            OverviewAction.Rate -> onRateApp()
            OverviewAction.Feedback -> onLeaveFeedback()
            OverviewAction.Support -> safeOpenUri(uriHandler, logger, "mailto:${PaywallConfig.SUPPORT_EMAIL}")
            OverviewAction.OtherPlatform -> safeOpenUri(uriHandler, logger, if (state.isWeb) GOOGLE_PLAY_URL else WEB_APP_URL)
            OverviewAction.Privacy -> safeOpenUri(uriHandler, logger, PaywallConfig.PRIVACY_POLICY_URL)
            OverviewAction.Terms -> safeOpenUri(uriHandler, logger, PaywallConfig.TERMS_OF_USE_URL)
        }
    }

    AppScaffold(
        snackbarHost = { SnackbarHost(snackbar, Modifier.padding(bottom = contentBottomPadding)) },
    ) {
        OverviewContent(
            state = state,
            bottomPadding = contentBottomPadding,
            onAction = ::onAction,
            headerActions = { if (creditsSource != null) CreditsToolbarAction(source = creditsSource) },
        )
    }

    when (sheet) {
        OverviewSheet.MorningSummary -> {
            val repository = sources.morning
            val morning = state.morning
            if (repository != null && morning != null) {
                MorningSummarySheet(morning, repository, analytics, logger, scope, onDismiss = { sheet = null })
            }
        }
        OverviewSheet.Widgets -> sources.pinner?.let { pinner ->
            AddWidgetSheet(
                pinner = pinner,
                analytics = analytics,
                scope = scope,
                onPinned = {
                    sheet = null
                    scope.launch { snackbar.showSnackbar(getString(Res.string.desk_msg_pinned)) }
                },
                onDismiss = { sheet = null },
            )
        }
        OverviewSheet.Voice -> state.voiceSlower?.let { slower ->
            VoiceSpeedSheet(
                slower = slower,
                onSelect = { value ->
                    sheet = null
                    scope.launch {
                        try {
                            sources.voiceSpeed?.setSlower(value)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            logger.error(TAG, "saving the voice speed failed: ${e.message}", e)
                            snackbar.showSnackbar(getString(Res.string.error_save_failed))
                        }
                    }
                },
                onDismiss = { sheet = null },
            )
        }
        null -> Unit
    }
}
