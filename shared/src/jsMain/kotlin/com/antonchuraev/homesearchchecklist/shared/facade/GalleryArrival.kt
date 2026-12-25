package com.antonchuraev.homesearchchecklist.shared.facade

import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsUtm
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.deeplink.GalleryDeepLink
import com.antonchuraev.homesearchchecklist.deeplink.PendingGalleryDeepLink
import com.antonchuraev.homesearchchecklist.deeplink.handleGalleryDeepLink
import com.antonchuraev.homesearchchecklist.feature.create.domain.usecase.CreateChecklistFromGalleryTemplateUseCase.Result
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

private const val TAG = "GalleryDeepLink"
private const val LIMIT_REASON = "free_checklist_limit"

/**
 * One arrival from the SEO gallery link (`?g=create&template=<slug>&utm_*`) on the web: the shared
 * [handleGalleryDeepLink] owns the funnel and the create; this only turns its outcome into the
 * contract's `Result` JSON.
 *
 * The Free ceiling is checked in front of [create]: a refusal is a `gallery_deeplink_failed`
 * (`reason=error`, `error_message=free_checklist_limit`), so `opened = created + failed` holds, and
 * the UI gets the typed limit instead of a generic error.
 */
internal suspend fun openGalleryArrival(
    slug: String,
    utmJson: String,
    pending: PendingGalleryDeepLink,
    analytics: AnalyticsTracker,
    logger: AppLogger,
    isCeilingReached: suspend () -> Boolean,
    freeLimit: () -> Int,
    create: suspend (slug: String) -> Result,
): JsonObject {
    val link = GalleryDeepLink(slug = slug.trim(), utm = galleryUtm(utmJson, logger))
    if (link.slug.isEmpty()) {
        logger.warning(TAG, "gallery link with a blank slug")
        return failJson("template_not_found")
    }

    var outcome: JsonObject? = null
    var refusedAt: Int? = null
    var cause: Throwable? = null
    pending.submit(link)
    handleGalleryDeepLink(
        link = link,
        pending = pending,
        analyticsTracker = analytics,
        createFromGallery = { requested ->
            val result = try {
                if (isCeilingReached()) {
                    refusedAt = freeLimit()
                    logger.warning(TAG, "gallery template '$requested' refused: $LIMIT_REASON")
                    Result.Error(IllegalStateException(LIMIT_REASON))
                } else {
                    create(requested)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                logger.error(TAG, "gallery template '$requested' failed: ${e.message}", e)
                Result.Error(e)
            }
            if (result is Result.Error) cause = result.cause
            result
        },
        onCreated = { checklistId -> outcome = okJson(JsonPrimitive(checklistId)) },
        showNotFoundMessage = {
            logger.warning(TAG, "gallery template '${link.slug}' not found")
            outcome = failJson("template_not_found")
        },
        showErrorMessage = {
            outcome = refusedAt?.let { limitJson(LIMIT_REASON, it) }
                ?: errorResultJson(cause ?: IllegalStateException("gallery create failed"))
        },
    )
    // Every branch of the handler reports through one of the three callbacks above.
    return checkNotNull(outcome) { "gallery arrival '${link.slug}' ended without an outcome" }
}

/** The `utm_*` of the link, cleaned by the same [AnalyticsUtm] rules as the app's entry points. */
private fun galleryUtm(utmJson: String, logger: AppLogger): Map<String, String> =
    try {
        val values = Json.parseToJsonElement(utmJson).jsonObject
        AnalyticsUtm.from { key -> (values[key] as? JsonPrimitive)?.contentOrNull }
    } catch (e: Exception) {
        // A broken campaign payload must not cost the user the checklist.
        logger.error(TAG, "unreadable utm payload: ${e.message}", e)
        emptyMap()
    }
