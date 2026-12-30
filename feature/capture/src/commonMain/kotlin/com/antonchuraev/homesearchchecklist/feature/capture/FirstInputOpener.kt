package com.antonchuraev.homesearchchecklist.feature.capture

import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.FirstInputStartup
import com.antonchuraev.homesearchchecklist.core.datastore.api.CaptureHandoffRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.FirstInputPrompt
import com.antonchuraev.homesearchchecklist.core.navigation.api.ShellLaunch
import com.antonchuraev.homesearchchecklist.core.navigation.api.ShellLaunchRequests
import kotlin.coroutines.cancellation.CancellationException

/**
 * What the task field does by itself on a launch: takes back the text left on the first screen, or opens
 * once over an Inbox that is still empty.
 */
class FirstInputOpener(
    private val handoff: CaptureHandoffRepository,
    private val launches: ShellLaunchRequests,
    private val isInboxEmpty: suspend () -> Boolean,
    private val logger: AppLogger,
) : FirstInputStartup {

    override suspend fun beforeHome(onboardingOff: Boolean) {
        try {
            val kept = handoff.kept()
            when {
                kept != null -> launches.request(ShellLaunch.OpenCapture(kept.text, kept.due))
                onboardingOff -> openOnce(overDesk = false)
                handoff.inputPrompt() == FirstInputPrompt.Armed ->
                    if (isInboxEmpty()) openOnce(overDesk = true) else handoff.setInputPrompt(FirstInputPrompt.Done)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.error(TAG, "the task field did not open by itself: ${e.message}", e)
        }
    }

    /** Written down first: a field that fails to open is better than one that opens on every launch. */
    private suspend fun openOnce(overDesk: Boolean) {
        handoff.setInputPrompt(FirstInputPrompt.Done)
        launches.request(ShellLaunch.OpenCapture(overDesk = overDesk))
    }

    private companion object {
        const val TAG = "FirstInput"
    }
}
