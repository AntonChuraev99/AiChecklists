package com.antonchuraev.homesearchchecklist.feature.onboarding.di

import com.antonchuraev.homesearchchecklist.feature.analyze.domain.repository.AiActionCostProvider
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.AiBreakdowns
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.OnboardingAccount
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.OnboardingPathPorts
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.SessionOnboardingAccount
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.WelcomeOnboardingViewModel
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.aiBreakdownsOf
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.premium.CreditsBadgeProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.core.module.dsl.viewModel
import org.koin.core.qualifier.named
import org.koin.dsl.module

/** The wallet of the credits badge at the server's price, which is asked for once there is a wallet to divide. */
private fun aiBreakdowns(badges: CreditsBadgeProvider, costs: AiActionCostProvider): Flow<AiBreakdowns> = channelFlow {
    val badge = badges.badge()
    launch {
        badge.first { it.isBalanceKnown }
        // Logs its own failure; the band then names no number.
        costs.refresh()
    }
    combine(badge, costs.actionCost, ::aiBreakdownsOf).distinctUntilChanged().collect(::send)
}

val onboardingFeatureModule = module {
    factory<OnboardingAccount> {
        SessionOnboardingAccount(session = get(), sync = get(), checklists = get(), logger = get())
    }
    // params: isCallAvailable (Boolean) from the Route — App.kt computes it with the Ask-pill
    // call button's expression (FEATURE_SPEC §5.4). Absent → no Call entry.
    viewModel { params ->
        WelcomeOnboardingViewModel(
            savedStateHandle = get(),
            navigator = get(),
            completeOnboardingUseCase = get(),
            checklistRepository = get(),
            analyzeRepository = get(),
            activationCoordinator = get(),
            analyticsTracker = get(),
            logger = get(),
            navExperimentResolver = get(),
            ensureInbox = get(),
            shellLaunchRequests = get(),
            // Every task field's transcription: one pipeline, one credit price.
            voiceTranscriber = get(),
            captureHandoff = get(),
            reminderCoordinator = get(),
            dateParser = get(),
            account = get(),
            reminderQuestion = getOrNull(),
            itemDates = get(),
            pathPorts = get<ChecklistReminderScheduler>().let { scheduler ->
                if (!scheduler.supportsSystemNotifications) return@let null
                OnboardingPathPorts(
                    summary = get(),
                    sample = getOrNull(),
                    widget = get(),
                    widgetGate = get(),
                    areNotificationsEnabled = scheduler::areNotificationsEnabled,
                )
            },
            aiBreakdowns = aiBreakdowns(badges = get(), costs = get()),
            isCallAvailable = params.getOrNull<Boolean>() ?: false,
            isDebugBuild = get(named("isDebugBuild")),
        )
    }
}
