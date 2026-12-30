package com.antonchuraev.homesearchchecklist.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.antonchuraev.homesearchchecklist.desingsystem.containers.AdaptiveSheetOrDialog
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskExportOutcome
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskWidgetPinner
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.NotificationPermissionAction
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.rememberNotificationPermissionController
import com.antonchuraev.homesearchchecklist.feature.onboarding.isWidgetSupported
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.OnboardingNotifications
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.OnboardingPathSlots
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.OnboardingWidget
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.PathPermission

/** What the questions of the onboarding take from the home module and the launcher: neither is known to it. */
@Composable
internal fun onboardingPathSlots(): OnboardingPathSlots = remember {
    OnboardingPathSlots(
        notifications = { onResult -> onboardingNotifications(onResult) },
        widget = { TodayWidgetPreview(it) },
        widgetByHand = { onDismiss ->
            AdaptiveSheetOrDialog(onDismiss = onDismiss, scrollable = false) {
                AddWidgetContent(byHand = true, asking = false, onAdd = {}, onDone = onDismiss)
            }
        },
    )
}

@Composable
private fun onboardingNotifications(onResult: (granted: Boolean, permanentlyDenied: Boolean) -> Unit): OnboardingNotifications {
    val permission = rememberNotificationPermissionController(openSettingsWhenBlocked = false) {
        onResult(it.granted, it.permanentlyDenied)
    }
    return OnboardingNotifications(
        state = {
            when (permission.nextAction()) {
                NotificationPermissionAction.AlreadyEnabled -> PathPermission.Granted
                NotificationPermissionAction.SystemDialog -> PathPermission.CanAsk
                NotificationPermissionAction.Settings -> PathPermission.Blocked
            }
        },
        open = { permission.request() },
    )
}

/** The Today widget of [AddWidgetSheet], offered by the onboarding. */
internal class PinnedOnboardingWidget(private val pinner: DeskWidgetPinner) : OnboardingWidget {

    override suspend fun isWanted(): Boolean = isWidgetSupported() && !pinner.hasPlacedWidget()

    override suspend fun pin(): Boolean = pinner.isPinSupported() && when (pinner.requestPin(TodayWidget)) {
        // Android does not tell a refusal from a way back: either is an answer.
        DeskExportOutcome.Pinned, DeskExportOutcome.Cancelled -> true
        DeskExportOutcome.Unsupported, DeskExportOutcome.Failed -> false
    }
}
