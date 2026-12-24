package com.antonchuraev.homesearchchecklist.widget.desk

import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import kotlinx.coroutines.CancellationException

/**
 * The one way a desk-widget `runCatching` ends: coroutine teardown is rethrown (never swallowed), any
 * other failure is logged — `error` with the throwable when it hides a real failure (Crashlytics
 * non-fatal), `warning` when the fallback that follows is expected and harmless.
 */
internal fun <T> Result<T>.logDeskFailure(
    logger: AppLogger?,
    what: String,
    asError: Boolean = true,
    tag: String = DeskGlanceWidget.TAG,
): Result<T> = onFailure { e ->
    if (e is CancellationException) throw e
    if (asError) logger?.error(tag, "$what: ${e.message}", e) else logger?.warning(tag, "$what: ${e.message}")
}
