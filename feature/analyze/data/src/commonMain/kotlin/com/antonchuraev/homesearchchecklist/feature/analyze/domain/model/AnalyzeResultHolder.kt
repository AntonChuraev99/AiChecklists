package com.antonchuraev.homesearchchecklist.feature.analyze.domain.model

import com.antonchuraev.homesearchchecklist.feature.analyze.domain.job.AnalysisJob
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.job.AnalysisJobInput
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.job.AnalysisJobOutcome
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.job.StoredFileKind
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistItem

/**
 * Temporary holder for passing analyze result data to preview screen.
 * This avoids complex serialization through navigation arguments.
 */
object AnalyzeResultHolder {
    private var data: AnalyzeResultData? = null

    fun set(
        items: List<ChecklistItem>,
        suggestedName: String,
        summary: String?,
        isFillMode: Boolean = false,
        fillDefault: Boolean = false,
        targetChecklistId: Long? = null,
        targetChecklistName: String? = null,
        fillDefaultItems: List<ChecklistFillItem>? = null,
        hasFolders: Boolean = false,
        fromActivation: Boolean = false
    ) {
        data = AnalyzeResultData(
            items = items.toMutableList(),
            suggestedName = suggestedName,
            summary = summary,
            isFillMode = isFillMode,
            fillDefault = fillDefault,
            targetChecklistId = targetChecklistId,
            targetChecklistName = targetChecklistName,
            fillDefaultItems = fillDefaultItems,
            hasFolders = hasFolders,
            fromActivation = fromActivation
        )
    }

    /** A new list waiting for review, with the job it belongs to and what it was read from. */
    fun setReview(job: AnalysisJob, outcome: AnalysisJobOutcome.ListReady) {
        data = AnalyzeResultData(
            items = outcome.suggestedItems.toMutableList(),
            suggestedName = outcome.suggestedName,
            summary = outcome.summary,
            isFillMode = false,
            targetChecklistId = null,
            targetChecklistName = null,
            hasFolders = outcome.hasFolders,
            reviewSource = ReviewSource(job.id, job.input.reviewKind(), job.input.reviewLabel(), outcome.isNameFromAi),
        )
    }

    fun get(): AnalyzeResultData? = data

    fun clear() {
        data = null
    }
}

data class AnalyzeResultData(
    val items: MutableList<ChecklistItem>,
    val suggestedName: String,
    val summary: String?,
    val isFillMode: Boolean,
    val fillDefault: Boolean = false,
    val targetChecklistId: Long?,
    val targetChecklistName: String?,
    val fillDefaultItems: List<ChecklistFillItem>? = null,
    /**
     * True when [items] carry an AI-detected folder structure (parentId/type). The preview
     * shows the tree read-only and creates the checklist with foldersEnabled = true. Always
     * false in fill mode and for flat responses.
     */
    val hasFolders: Boolean = false,
    /**
     * True when this analysis was kicked off by the new-user activation hero (chip / typed
     * topic with autoAnalyze). The preview VM fires the activation funnel
     * (FIRST_AI_CHECKLIST_CREATED + reminder opt-in) on confirm, so the activation analytics
     * keep flowing even though creation now goes through the Analyze path (not the chat
     * dispatcher). Always false for the normal Analyze / ACTION_PROCESS_TEXT flows.
     */
    val fromActivation: Boolean = false,
    /** Set when [items] are a new list the user has not saved yet; null = a fill result. */
    val reviewSource: ReviewSource? = null,
)

/** What a reviewed list was read from. */
enum class ReviewSourceKind { Photo, Pdf, Link, Voice, Text }

/** [label] is the user's own file name or the site host; null when there is nothing worth showing. */
data class ReviewSource(
    val jobId: String,
    val kind: ReviewSourceKind,
    val label: String?,
    /** The list name came from the source, so a project with the same name is a fair suggestion. */
    val isNameFromAi: Boolean = true,
)

private fun AnalysisJobInput.reviewKind(): ReviewSourceKind = when (this) {
    is AnalysisJobInput.Text -> ReviewSourceKind.Text
    is AnalysisJobInput.Url -> ReviewSourceKind.Link
    is AnalysisJobInput.StoredFile -> when (kind) {
        StoredFileKind.PHOTO -> ReviewSourceKind.Photo
        StoredFileKind.PDF -> ReviewSourceKind.Pdf
        StoredFileKind.AUDIO -> ReviewSourceKind.Voice
    }
}

private fun AnalysisJobInput.reviewLabel(): String? = when (this) {
    is AnalysisJobInput.Url -> url.substringAfter("://").substringBefore('/').substringBefore('?').removePrefix("www.")
    is AnalysisJobInput.StoredFile -> fileName.takeIf { kind == StoredFileKind.PDF }
    is AnalysisJobInput.Text -> null
}?.takeIf { it.isNotBlank() }
