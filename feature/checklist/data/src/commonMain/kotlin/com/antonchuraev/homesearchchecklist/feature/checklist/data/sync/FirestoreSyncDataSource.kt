package com.antonchuraev.homesearchchecklist.feature.checklist.data.sync

import com.antonchuraev.homesearchchecklist.core.common.api.AppResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

interface FirestoreSyncDataSource {

    fun observeChecklistIds(userId: String): Flow<AppResult<List<String>>>

    fun observeChecklist(userId: String, cloudId: String): Flow<AppResult<ChecklistSyncData>>

    suspend fun uploadChecklist(userId: String, data: ChecklistSyncData): AppResult<Unit>

    suspend fun deleteChecklist(userId: String, cloudId: String): AppResult<Unit>

    suspend fun uploadBatch(userId: String, checklists: List<ChecklistSyncData>): AppResult<Unit>

    suspend fun fetchAllChecklists(userId: String): AppResult<List<ChecklistSyncData>>

    /**
     * Real-time listener on the user's account doc `users/{userId}` (the credit doc,
     * keyed by the device-registration id — NOT the Firebase Auth uid used for
     * checklist sync). Emits the server-authoritative ai_credits / is_premium on every
     * change so the locally cached balance stays live and shared across devices.
     * Emits null when the doc doesn't exist yet.
     */
    fun observeUserDoc(userId: String): Flow<AppResult<UserDocSyncData?>>

    /**
     * One-shot lookup of the CANONICAL credit-doc id for a Google-linked user: the id of
     * the `users` doc whose `google_uid` field equals [googleUid] (the Firebase Auth uid).
     * Returns null when no such doc exists.
     *
     * Used by self-healing convergence (`SessionCoordinatorImpl.start()`) to re-point a device that linked
     * Google before the USER_ID_KEY switch shipped — it still references its own device-id
     * credit doc (no `google_uid`), so credits never became shared. Resolving the canonical
     * doc lets the device converge onto the shared balance.
     */
    suspend fun findUserIdByGoogleUid(googleUid: String): AppResult<String?>

    /**
     * One-shot read of a public gallery template doc `gallery_templates/{slug}` (top-level,
     * public read — NOT under `users/{uid}`). Backs the gallery deep-link create-as-is flow.
     *
     * Returns:
     * - [AppResult.Success] with the decoded [GalleryTemplateSyncData] when the doc exists,
     * - [AppResult.Success] with `null` when no doc matches [slug] (unknown slug — caller
     *   surfaces "template not found", NOT an error),
     * - [AppResult.Error] on a transport/decode failure.
     */
    suspend fun fetchGalleryTemplate(slug: String): AppResult<GalleryTemplateSyncData?>

    /**
     * MERGE-writes string [fields] into `users/{userId}` (create the doc if absent, never replace
     * it — that doc also carries server-owned fields: credits, premium, `reminder_channel`).
     * [userId] here is the Firebase Auth uid (= `google_uid`), which `firestore.rules` lets the
     * owner write.
     *
     * Implemented on Android (`SetOptions.merge()`) and the former Compose/wasm web app (`__firestoreMergeDoc`, `setDoc` with
     * `{merge: true}`). Default = [UserDocMergeUnsupported] (iOS today): a platform without a
     * merge-capable write must report it, never fall back to a full `set`.
     */
    suspend fun mergeUserDocFields(userId: String, fields: Map<String, String>): AppResult<Unit> =
        AppResult.Error(UserDocMergeUnsupported())

    // ─── Home desk layout: ONE document `users/{userId}/desk/main` (FEATURE_SPEC §5.4) ───
    //
    // [userId] is the Firebase Auth uid, the same parent the checklists use. Defaults report
    // [DeskSyncUnsupported] — the platform has no desk sync yet (iOS; Android and the webs until their
    // sync tracks override these). DeskSyncRepository treats it as "sync off", never as a failure to
    // retry, and never falls back to anything else.

    /**
     * Real-time listener on the desk document. Emits `Success(null)` while the document does not
     * exist, `Success(data)` on every change, `Error` on a listener failure.
     */
    fun observeDesk(userId: String): Flow<AppResult<DeskSyncData?>> =
        flowOf(AppResult.Error(DeskSyncUnsupported()))

    /** One-shot read; `Success(null)` = no document yet (a first device, or a guest account). */
    suspend fun fetchDesk(userId: String): AppResult<DeskSyncData?> =
        AppResult.Error(DeskSyncUnsupported())

    /**
     * MERGE-writes the five top-level keys of [data] (Android `SetOptions.merge()`, web `setDoc(…,
     * {merge: true})`): a top-level key a newer build added survives on the server. Never a full set.
     */
    suspend fun uploadDesk(userId: String, data: DeskSyncData): AppResult<Unit> =
        AppResult.Error(DeskSyncUnsupported())
}

/** [FirestoreSyncDataSource.mergeUserDocFields] is not available on this platform yet. */
class UserDocMergeUnsupported : Exception("users/{uid} merge write is not supported on this platform")

/** Desk layout sync ([FirestoreSyncDataSource.observeDesk] and siblings) is not available on this platform. */
class DeskSyncUnsupported : Exception("desk layout sync is not supported on this platform")

@Serializable
data class UserDocSyncData(
    @SerialName("ai_credits") val aiCredits: Int = 0,
    @SerialName("is_premium") val isPremium: Boolean = false,
)
