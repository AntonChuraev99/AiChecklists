package com.antonchuraev.homesearchchecklist.feature.analyze.presentation

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.analyze_error_analysis_failed
import aichecklists.core.designsystem.generated.resources.analyze_error_checklist_gone
import aichecklists.core.designsystem.generated.resources.analyze_error_fill_failed
import aichecklists.core.designsystem.generated.resources.analyze_error_invalid_input
import aichecklists.core.designsystem.generated.resources.analyze_error_input_too_large
import aichecklists.core.designsystem.generated.resources.analyze_error_input_unreadable
import aichecklists.core.designsystem.generated.resources.analyze_error_interrupted
import aichecklists.core.designsystem.generated.resources.analyze_error_network
import aichecklists.core.designsystem.generated.resources.analyze_error_nothing_found
import aichecklists.core.designsystem.generated.resources.analyze_error_nothing_to_fill
import aichecklists.core.designsystem.generated.resources.analyze_error_server
import aichecklists.core.designsystem.generated.resources.analyze_error_user_not_ready
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.job.AnalysisJobFailure
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.model.AiFailureReason
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString

/**
 * The ONE mapping of an analysis failure to the text the user reads (DESIGN_SPEC G3) — used by the
 * Analyze screen's Failed phase and by the Android "couldn't create a checklist" notification, so the
 * two never say different things. Transport markers (`http_*`, `network`) are never shown raw;
 * the credit gate keeps the server's own actionable message.
 *
 * [resolve] defaults to Compose Resources' `getString`; tests pass a resolver because resources do not
 * load on a plain JVM host.
 *
 * @param isFillMode the job was filling a list that already exists, not making a new one.
 */
suspend fun AnalysisJobFailure.userFacingMessage(
    resolve: suspend (StringResource) -> String = { getString(it) },
    isFillMode: Boolean = false,
): String = when (reason) {
    AiFailureReason.NOTHING_FOUND ->
        resolve(if (isFillMode) Res.string.analyze_error_nothing_to_fill else Res.string.analyze_error_nothing_found)
    AiFailureReason.INPUT_TOO_LARGE -> resolve(Res.string.analyze_error_input_too_large)
    AiFailureReason.INPUT_UNREADABLE -> resolve(Res.string.analyze_error_input_unreadable)
    AiFailureReason.INTERRUPTED -> resolve(Res.string.analyze_error_interrupted)
    AiFailureReason.NETWORK, AiFailureReason.TIMEOUT -> resolve(Res.string.analyze_error_network)
    AiFailureReason.SERVER_5XX, AiFailureReason.AUTH_403 -> resolve(Res.string.analyze_error_server)
    AiFailureReason.USER_NOT_READY -> resolve(Res.string.analyze_error_user_not_ready)
    AiFailureReason.TARGET_MISSING -> resolve(Res.string.analyze_error_checklist_gone)
    AiFailureReason.INVALID_INPUT -> resolve(Res.string.analyze_error_invalid_input)
    AiFailureReason.CREDIT_GATE,
    AiFailureReason.INPUT_TOO_LONG,
    AiFailureReason.CANCELLED,
    AiFailureReason.UNKNOWN,
    -> serverMessage?.takeIf { it.isNotBlank() && !it.startsWith("http_") }
        ?: resolve(analysisFailedText(isFillMode))
}

/** "It did not work out" in the words of what was asked for. */
internal fun analysisFailedText(isFillMode: Boolean): StringResource =
    if (isFillMode) Res.string.analyze_error_fill_failed else Res.string.analyze_error_analysis_failed

/**
 * Buttons of the Failed phase for this failure (DESIGN_SPEC G1).
 *
 * @param isPremium `revenueCat || firestore`. A refused run (402) offers Free users the paywall
 *   ([FailedCta.Upgrade]); a Premium user has nothing to buy — today's credits refill on schedule —
 *   so they only get [FailedCta.Dismiss].
 */
fun AnalysisJobFailure.failedCta(isPremium: Boolean): FailedCta =
    when (reason) {
        AiFailureReason.CREDIT_GATE -> if (isPremium) FailedCta.Dismiss else FailedCta.Upgrade
        AiFailureReason.CANCELLED,
        AiFailureReason.TARGET_MISSING,
        -> FailedCta.Dismiss
        AiFailureReason.INVALID_INPUT,
        AiFailureReason.NOTHING_FOUND,
        AiFailureReason.INPUT_TOO_LARGE,
        AiFailureReason.INPUT_UNREADABLE,
        AiFailureReason.INTERRUPTED,
        AiFailureReason.INPUT_TOO_LONG,
        -> FailedCta.ChangeInput
        AiFailureReason.NETWORK,
        AiFailureReason.TIMEOUT,
        AiFailureReason.SERVER_5XX,
        AiFailureReason.AUTH_403,
        AiFailureReason.USER_NOT_READY,
        AiFailureReason.UNKNOWN,
        -> FailedCta.Retry
    }
