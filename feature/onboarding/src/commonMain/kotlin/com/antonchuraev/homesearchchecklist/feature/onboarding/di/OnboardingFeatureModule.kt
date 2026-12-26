package com.antonchuraev.homesearchchecklist.feature.onboarding.di

import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.OnboardingAccount
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.SessionOnboardingAccount
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.WelcomeOnboardingViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.core.qualifier.named
import org.koin.dsl.module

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
            isCallAvailable = params.getOrNull<Boolean>() ?: false,
            isDebugBuild = get(named("isDebugBuild")),
        )
    }
}
