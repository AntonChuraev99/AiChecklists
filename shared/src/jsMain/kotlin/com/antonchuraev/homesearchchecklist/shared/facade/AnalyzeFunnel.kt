package com.antonchuraev.homesearchchecklist.shared.facade

import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.model.AiAnalyzeError
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.model.AiFailureReason
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.model.AnalyzeResult
import com.antonchuraev.homesearchchecklist.feature.analyze.presentation.AnalyzeEventParams
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject

private const val TAG = "AnalyzeFunnel"

/** The app's value for "the door is unknown": the web's `?create=` carries the material only. */
private const val SOURCE_NONE = "none"

/** What the AI call of one web analysis came back with. */
internal sealed interface AnalysisStep {
    /** Nothing to deliver; [answer] is the contract's `Result` for the UI. */
    data class Failed(val reason: AiFailureReason, val error: Throwable, val answer: JsonObject) : AnalysisStep

    /** [deliver] writes [result] and returns the `Result`; once it starts it is not cancelled. */
    class Analyzed(val result: AnalyzeResult, val deliver: suspend () -> JsonObject) : AnalysisStep
}

/**
 * The `ai_analyze_*` funnel of one web analysis, with the params of the app's job
 * (`AnalysisJobProcessorImpl`): one `started`, then exactly one `completed` or `failed`.
 *
 * A cancelled run (the dialog closed, or a second run replaced it) is `failed` with
 * `reason=cancelled`, as the app counts its cancelled jobs.
 */
internal suspend fun runTrackedAnalysis(
    inputType: String,
    analytics: AnalyticsTracker,
    logger: AppLogger,
    appState: () -> String,
    analyze: suspend () -> AnalysisStep,
): JsonObject {
    analytics.event(AnalyticsEvents.Analyze.STARTED, AnalyzeEventParams.started(inputType, SOURCE_NONE))

    fun failed(reason: AiFailureReason, error: Throwable) = analytics.event(
        AnalyticsEvents.Analyze.FAILED,
        AnalyzeEventParams.failed(inputType, SOURCE_NONE, reason, error, appState = appState()),
    )

    try {
        val step = analyze()
        // A repository may turn a cancellation into a failure value; it is still a cancellation.
        currentCoroutineContext().ensureActive()
        return when (step) {
            is AnalysisStep.Failed -> {
                failed(step.reason, step.error)
                step.answer
            }
            is AnalysisStep.Analyzed -> withContext(NonCancellable) {
                val answer = step.deliver()
                analytics.event(
                    AnalyticsEvents.Analyze.COMPLETED,
                    AnalyzeEventParams.completed(inputType, SOURCE_NONE, step.result, appState = appState()),
                )
                answer
            }
        }
    } catch (e: CancellationException) {
        failed(AiFailureReason.CANCELLED, AiAnalyzeError.Cancelled)
        throw e
    } catch (e: Throwable) {
        logger.error(TAG, "analysis of $inputType crashed: ${e.message}", e)
        failed(AiFailureReason.UNKNOWN, e)
        return errorResultJson(e)
    }
}
