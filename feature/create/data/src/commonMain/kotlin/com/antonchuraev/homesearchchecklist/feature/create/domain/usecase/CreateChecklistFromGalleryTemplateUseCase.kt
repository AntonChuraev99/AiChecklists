package com.antonchuraev.homesearchchecklist.feature.create.domain.usecase

import com.antonchuraev.homesearchchecklist.core.common.api.ActivationCoordinator
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.AppResult
import com.antonchuraev.homesearchchecklist.feature.checklist.data.sync.FirestoreSyncDataSource
import com.antonchuraev.homesearchchecklist.feature.checklist.data.sync.GalleryTemplateSyncData
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.NEW_CHECKLIST_SEPARATE_COMPLETED
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Creates a checklist from a public gallery template (`gallery_templates/{slug}`) AS-IS —
 * deterministic, no AI credit. Backs the SEO-gallery deep-link
 * `https://app.gisti-ai.com/?g=create&template={slug}`.
 *
 * Fetches the template via [FirestoreSyncDataSource.fetchGalleryTemplate], builds a [Checklist]
 * with the items in list order, persists it, then preserves each item's note into the
 * auto-created default fill.
 */
class CreateChecklistFromGalleryTemplateUseCase(
    private val firestoreSyncDataSource: FirestoreSyncDataSource,
    private val checklistRepository: ChecklistRepository,
    private val logger: AppLogger,
    // Defaulted for hand-built instances in tests; Koin's factoryOf passes the app singleton.
    private val activationCoordinator: ActivationCoordinator = ActivationCoordinator.NoOp,
) {
    sealed interface Result {
        data class Created(val checklistId: Long) : Result
        data object NotFound : Result
        data class Error(val cause: Throwable) : Result
    }

    /**
     * @param slug the Firestore doc id / gallery URL slug carried on the deep-link.
     *
     * - unknown slug (fetch → Success(null)) → [Result.NotFound]
     * - fetch failure (AppResult.Error) → [Result.Error]
     * - otherwise → [Result.Created] with the new checklist id
     *
     * @param onPersisted called with the id as soon as the list is saved, even when the caller is cancelled
     *   meanwhile: without it a retry would save a second copy.
     *
     * Items keep the template's list order. The template `ordered` flag documents intent only
     * (an ordered how-to vs an unordered set) and carries no extra behaviour here.
     *
     * NB [ChecklistRepository.addChecklist] already creates the default fill (note=null per item,
     * each linked back via `templateItemId`) — we then load it and back-fill the notes. We do NOT
     * call addFill (that would create a SECOND fill).
     */
    suspend operator fun invoke(slug: String, onPersisted: suspend (checklistId: Long) -> Unit = {}): Result {
        val template: GalleryTemplateSyncData =
            when (val res = firestoreSyncDataSource.fetchGalleryTemplate(slug)) {
                is AppResult.Success -> res.data ?: return Result.NotFound
                is AppResult.Error -> {
                    // A source may wrap our own cancellation in an Error: that is not a failed fetch.
                    currentCoroutineContext().ensureActive()
                    logger.error(TAG, "fetchGalleryTemplate('$slug') failed: ${res.exception.message}", res.exception)
                    return Result.Error(res.exception)
                }
                // NOT NotFound: mapping Loading to NotFound made the funnel lie. `not_found` is the
                // signal that the live gallery page and Firestore have drifted apart (a content bug
                // worth chasing); a terminal Loading is an unfinished fetch and must not be counted
                // as a stale slug, or every such case pollutes the drift signal.
                AppResult.Loading -> {
                    val e = IllegalStateException("fetchGalleryTemplate('$slug') returned Loading as a terminal value")
                    logger.error(TAG, "unexpected terminal Loading for slug '$slug'", e)
                    return Result.Error(e)
                }
            }

        return runCatching {
            val templateItems = template.items.map { item ->
                ChecklistItem(text = item.text, checked = false)
            }
            val checklist = Checklist(
                name = template.title,
                items = templateItems,
                separateCompleted = NEW_CHECKLIST_SEPARATE_COMPLETED,
            )
            // Map templateItemId → note, written only when there is at least one (skip the fill write
            // otherwise, to avoid needless sync churn for note-less templates).
            val noteByTemplateId: Map<String, String> = templateItems
                .zip(template.items)
                .mapNotNull { (created, source) ->
                    source.note?.takeIf { it.isNotBlank() }?.let { created.id to it }
                }
                .toMap()

            // The list and its notes are one write to the person: nobody comes back for the notes of a
            // list that is saved, so a caller cancelled right after the save does not stop them.
            val (checklistId, notesSaved) = withContext(NonCancellable) {
                val id = checklistRepository.addChecklist(checklist)
                onPersisted(id)
                id to (noteByTemplateId.isEmpty() || saveNotes(id, noteByTemplateId))
            }
            // NonCancellable returns normally into a cancelled caller.
            currentCoroutineContext().ensureActive()
            if (!notesSaved) {
                logger.error(
                    TAG,
                    "default fill for checklist $checklistId (slug '$slug') did not appear " +
                        "within ${DEFAULT_FILL_TIMEOUT_MS}ms — checklist created WITHOUT notes",
                    IllegalStateException("default fill timeout"),
                )
            }

            // The user's own checklist (they followed the gallery link) — feeds the one-time
            // reminder opt-in sheet. Never throws: the coordinator logs and swallows its own errors.
            activationCoordinator.onUserChecklistCreated(checklistId)
            Result.Created(checklistId)
        }.getOrElse { e ->
            // runCatching catches Throwable, which includes CancellationException — swallowing it
            // breaks structured concurrency and reports a cancelled coroutine as a genuine failure.
            if (e is CancellationException) throw e
            logger.error(TAG, "create from gallery template '$slug' failed: ${e.message}", e)
            Result.Error(e)
        }
    }

    /**
     * addChecklist auto-created the default fill with note=null, each fill item linked to its template item via
     * templateItemId. False = that fill did not appear.
     *
     * BOUNDED wait. `first()` on a filterNotNull()'d flow suspends FOREVER when the default fill never
     * materialises — and because the checklist is already persisted at this point, the caller then emits neither
     * `checklist_created` nor `gallery_deeplink_failed`, shows no snackbar, and never consumes the pending link.
     * That is exactly the prod symptom: 7 `gallery_deeplink_opened` against 1 created and 0 failed. Notes are a
     * nice-to-have; the checklist is the deliverable, so a timeout degrades to "created without notes" instead of
     * hanging the whole flow.
     */
    private suspend fun saveNotes(checklistId: Long, noteByTemplateId: Map<String, String>): Boolean {
        val fill = withTimeoutOrNull(DEFAULT_FILL_TIMEOUT_MS) {
            checklistRepository.getDefaultFillByChecklistId(checklistId).filterNotNull().first()
        } ?: return false
        val items = fill.items.map { item ->
            item.templateItemId?.let { noteByTemplateId[it] }?.let { item.withNote(it) } ?: item
        }
        checklistRepository.updateFill(fill.copy(items = items))
        return true
    }

    private companion object {
        const val TAG = "GalleryDeepLink"

        /**
         * Upper bound on waiting for the auto-created default fill. Generous on purpose — the fill
         * is written by [ChecklistRepository.addChecklist] in the same transaction, so in practice
         * it is already there; this only guards the pathological case that used to hang forever.
         */
        const val DEFAULT_FILL_TIMEOUT_MS = 5_000L
    }
}
