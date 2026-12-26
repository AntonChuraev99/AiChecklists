package com.antonchuraev.homesearchchecklist.feature.analyze.data.job

import androidx.compose.ui.graphics.ImageBitmap
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsParams
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.ChecklistSource
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.job.AnalysisJobOutcome
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.job.AnalysisPayloadStore
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.job.AnalyzeImageLimits
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.job.ImageDownscaler
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.NEW_CHECKLIST_SEPARATE_COMPLETED
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.decodeToImageBitmap

private const val TAG = "Analyze"

/** Long side of the picture on the review screen; the original may be 12 MP. */
private const val REVIEW_PHOTO_LONG_SIDE_PX = 1280

/**
 * Saves a list whose review the user waved away, whole and with its folders, the way a job without a
 * review writes it. Dates stay in the texts: nobody has seen this list. Returns false when it could not be written.
 */
internal suspend fun saveListAsIs(
    list: AnalysisJobOutcome.ListReady,
    checklistRepository: ChecklistRepository,
    analyticsTracker: AnalyticsTracker,
    logger: AppLogger,
): Boolean = try {
    checklistRepository.addChecklist(
        Checklist(
            name = list.suggestedName,
            items = list.suggestedItems,
            foldersEnabled = list.hasFolders,
            separateCompleted = NEW_CHECKLIST_SEPARATE_COMPLETED,
        ),
    )
    analyticsTracker.event(
        AnalyticsEvents.Checklist.CREATED,
        mapOf(
            AnalyticsParams.SOURCE to ChecklistSource.AI.wire,
            AnalyticsParams.ITEM_COUNT to list.suggestedItems.size,
            "has_folders" to list.hasFolders,
        ),
    )
    true
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    logger.error(TAG, "saving an unreviewed list failed: ${e.message}", e)
    false
}

/** The photo just picked, upright and at screen size; null when it cannot be read or drawn. */
internal suspend fun loadPickedPhoto(
    filePath: String,
    readBytes: (String) -> ByteArray?,
    downscaler: ImageDownscaler,
    logger: AppLogger,
): ImageBitmap? = try {
    val photo = withContext(Dispatchers.Default) {
        readBytes(filePath)
            ?.let { downscaler.downscaleToJpeg(it, REVIEW_PHOTO_LONG_SIDE_PX, AnalyzeImageLimits.JPEG_QUALITY) }
            ?.decodeToImageBitmap()
    }
    if (photo == null) logger.warning(TAG, "the picked photo cannot be shown, its name stands in for it")
    photo
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    logger.error(TAG, "the picked photo cannot be shown: ${e.message}", e)
    null
}

/** The analysed photo, upright and at screen size; null when its bytes are gone or unreadable. */
internal suspend fun loadReviewPhoto(
    jobId: String,
    payloadStore: AnalysisPayloadStore,
    downscaler: ImageDownscaler,
    logger: AppLogger,
): ImageBitmap? = try {
    withContext(Dispatchers.Default) {
        payloadStore.read(jobId)?.let { bytes ->
            // Null = the platform cannot decode it; the original would not decode here either.
            downscaler.downscaleToJpeg(bytes, REVIEW_PHOTO_LONG_SIDE_PX, AnalyzeImageLimits.JPEG_QUALITY)
                ?.decodeToImageBitmap()
        }
    }
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    logger.warning(TAG, "review photo of $jobId is not shown: ${e.message}")
    null
}
