package com.antonchuraev.homesearchchecklist.core.common.api

/**
 * `flow_version` of every `onboarding_*` event: 2 = the first screen takes the person's own task,
 * 3 = the other ways to start are tiles beside it, and the example saves nothing.
 */
const val ONBOARDING_FLOW_VERSION: Int = 3

/**
 * What the splash asks for right before it opens the app past onboarding: the text the person left on
 * the first screen, or the one time the task field opens by itself over an empty Inbox.
 *
 * An interface because `feature/splash` cannot see the capture dock's module. Never throws.
 */
fun interface FirstInputStartup {
    /** @param onboardingOff the first run without onboarding (Remote Config `onboarding = none`). */
    suspend fun beforeHome(onboardingOff: Boolean)
}
