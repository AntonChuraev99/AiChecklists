package com.antonchuraev.homesearchchecklist.navigation

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.desk_msg_pinned
import aichecklists.core.designsystem.generated.resources.open_link_failed
import aichecklists.core.designsystem.generated.resources.overview_sync_error
import aichecklists.core.designsystem.generated.resources.overview_sync_ok
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.minimumInteractiveComponentSize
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
import com.antonchuraev.homesearchchecklist.core.common.api.AppResult
import com.antonchuraev.homesearchchecklist.desingsystem.containers.AdaptiveSheetOrDialog
import com.antonchuraev.homesearchchecklist.desingsystem.containers.AppScaffold
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.feature.paywall.data.PaywallConfig
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.premium.PremiumEntryPoint
import com.antonchuraev.homesearchchecklist.feature.paywall.presentation.components.CreditsChipSource
import com.antonchuraev.homesearchchecklist.feature.paywall.presentation.components.CreditsToolbarAction
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.getString
import org.koin.compose.koinInject

/** Paywall `source` of the plan card. A wire value: the chip above it reports its own. */
internal const val OVERVIEW_PLAN_CARD_SOURCE = "v2_overview_plan_card"

private const val TAG = "Overview"

// The drawer's promo badge keeps the same two links as private constants.
private const val WEB_APP_URL = "https://app.gisti-ai.com/"

private enum class OverviewSheet { MorningSummary, Widgets, Account, Apps, Help }

/**
 * The "Overview" tab of the v2 navigation: the plan, the account and every door the drawer holds in the
 * classic layout, some of them one tap deeper, in a sheet.
 *
 * ⚠️ The classic layout still draws [AppNavigationDrawerContent]. v2 has no drawer, so an item added there
 * must be added to [OverviewContent] or to one of its sheets too, or it is lost in v2. Projects, Calendar
 * and the AI chat are left out on purpose: they are in the bottom bar.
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
    var retryingSync by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { analytics.screenView(AnalyticsScreens.OVERVIEW) }

    fun open(url: String) {
        if (!safeOpenUriResult(uriHandler, logger, url, TAG)) scope.launch { snackbar.showSnackbar(getString(Res.string.open_link_failed)) }
    }

    fun retrySync() {
        val sync = sources.syncRepository ?: return
        if (retryingSync) return
        retryingSync = true
        scope.launch {
            try {
                // The same order as after signing in: ours first, so that the cloud is complete when it is read.
                // Leaving the tab must not cut an upload in half.
                val failed = withContext(NonCancellable) {
                    listOf(sync.pushPendingChanges(), sync.pullAndMerge()).any { it is AppResult.Error }
                }
                // The reason is logged by the repository.
                snackbar.currentSnackbarData?.dismiss()
                retryingSync = false
                snackbar.showSnackbar(getString(if (failed) Res.string.overview_sync_error else Res.string.overview_sync_ok))
            } finally {
                retryingSync = false
            }
        }
    }

    fun onAction(action: OverviewAction) {
        // Every action of a sheet closes it; those that open one set it below.
        sheet = null
        when (action) {
            OverviewAction.Plan -> premium.open(isPremium = state.plan is OverviewPlan.Premium, source = OVERVIEW_PLAN_CARD_SOURCE)
            // "Switch account" opens the same Google flow, as the drawer's account row does.
            OverviewAction.SignIn, OverviewAction.SwitchAccount -> onSignInClick()
            OverviewAction.SignOut -> onSignOutClick()
            OverviewAction.RetrySync -> retrySync()
            OverviewAction.Account -> sheet = OverviewSheet.Account
            OverviewAction.Apps -> sheet = OverviewSheet.Apps
            OverviewAction.Help -> sheet = OverviewSheet.Help
            OverviewAction.MorningSummary -> sheet = OverviewSheet.MorningSummary
            OverviewAction.Widgets -> {
                analytics.event(
                    AnalyticsEvents.Desk.EXPORT_OPENED,
                    mapOf(AnalyticsEvents.Desk.PARAM_SOURCE to "overview", AnalyticsEvents.Desk.PARAM_KIND to DeskTileKind.Today.name),
                )
                sheet = OverviewSheet.Widgets
            }
            OverviewAction.Settings -> onNavigate(DrawerDestination.Settings)
            OverviewAction.Telegram -> onNavigate(DrawerDestination.Telegram)
            OverviewAction.Mcp -> onNavigate(DrawerDestination.Mcp)
            OverviewAction.Updates -> onNavigate(DrawerDestination.UpdateFeed)
            OverviewAction.Rate -> onRateApp()
            OverviewAction.Feedback -> onLeaveFeedback()
            OverviewAction.Support -> open("mailto:${PaywallConfig.SUPPORT_EMAIL}")
            OverviewAction.OtherPlatform -> open(WEB_APP_URL)
            OverviewAction.Privacy -> open(PaywallConfig.PRIVACY_POLICY_URL)
            OverviewAction.Terms -> open(PaywallConfig.TERMS_OF_USE_URL)
        }
    }

    AppScaffold(
        snackbarHost = { SnackbarHost(snackbar, Modifier.padding(bottom = contentBottomPadding)) },
    ) {
        OverviewContent(
            state = state,
            bottomPadding = contentBottomPadding,
            onAction = ::onAction,
            retryingSync = retryingSync,
            headerActions = {
                if (creditsSource != null) {
                    CreditsToolbarAction(source = creditsSource, modifier = Modifier.minimumInteractiveComponentSize(), quiet = true)
                }
            },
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
        OverviewSheet.Account -> state.account?.let { account ->
            AdaptiveSheetOrDialog(onDismiss = { sheet = null }) { AccountSheetContent(account, state.sync, ::onAction) }
        }
        OverviewSheet.Apps -> AdaptiveSheetOrDialog(onDismiss = { sheet = null }) { AppsSheetContent(::onAction) }
        OverviewSheet.Help -> AdaptiveSheetOrDialog(onDismiss = { sheet = null }) { HelpSheetContent(versionName, ::onAction) }
        null -> Unit
    }
}
