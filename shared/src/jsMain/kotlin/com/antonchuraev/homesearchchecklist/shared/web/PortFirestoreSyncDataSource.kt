package com.antonchuraev.homesearchchecklist.shared.web

import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.AppResult
import com.antonchuraev.homesearchchecklist.feature.checklist.data.sync.ChecklistSyncData
import com.antonchuraev.homesearchchecklist.feature.checklist.data.sync.FirestoreSyncDataSource
import com.antonchuraev.homesearchchecklist.feature.checklist.data.sync.GalleryTemplateSyncData
import com.antonchuraev.homesearchchecklist.feature.checklist.data.sync.UserDocSyncData
import com.antonchuraev.homesearchchecklist.shared.ports.FirestorePort
import kotlinx.coroutines.await
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * [FirestoreSyncDataSource] of the React web app on the TypeScript [FirestorePort] (Firebase JS
 * Firestore). Same paths, same JSON mapping and same error semantics as the former Compose/wasm web app's
 * `WasmFirestoreSyncDataSource`; the listeners are real callbacks instead of the former Compose/wasm web app's 150 ms
 * polling of a global payload queue.
 */
internal class PortFirestoreSyncDataSource(
    private val port: FirestorePort,
    private val logger: AppLogger,
) : FirestoreSyncDataSource {

    override fun observeChecklistIds(userId: String): Flow<AppResult<List<String>>> = callbackFlow {
        val unsubscribe = listen("observeChecklistIds") {
            port.onCollectionSnapshot(
                collectionPath = checklistsPath(userId),
                onNext = { json -> trySend(decode("observeChecklistIds") { decodeCloudIds(json) }) },
                onError = { message -> trySend(listenerError("observeChecklistIds", message)) },
            )
        }
        awaitClose { unsubscribe() }
    }

    override fun observeChecklist(userId: String, cloudId: String): Flow<AppResult<ChecklistSyncData>> = callbackFlow {
        val unsubscribe = listen("observeChecklist") {
            port.onDocSnapshot(
                collectionPath = checklistsPath(userId),
                docId = cloudId,
                onNext = { json ->
                    trySend(
                        if (json == null) {
                            // Same as the former Compose/wasm web app and Android: a vanished document is an error here.
                            AppResult.Error(Exception("Document not found: $cloudId"))
                        } else {
                            decode("observeChecklist") { json.decodeTo(ChecklistSyncData.serializer()) }
                        },
                    )
                },
                onError = { message -> trySend(listenerError("observeChecklist", message)) },
            )
        }
        awaitClose { unsubscribe() }
    }

    override fun observeUserDoc(userId: String): Flow<AppResult<UserDocSyncData?>> = callbackFlow {
        val unsubscribe = listen("observeUserDoc") {
            port.onDocSnapshot(
                collectionPath = USERS,
                docId = userId,
                onNext = { json ->
                    trySend(decode("observeUserDoc") { json?.decodeTo(UserDocSyncData.serializer()) })
                },
                onError = { message -> trySend(listenerError("observeUserDoc", message)) },
            )
        }
        awaitClose { unsubscribe() }
    }

    override suspend fun uploadChecklist(userId: String, data: ChecklistSyncData): AppResult<Unit> =
        call("uploadChecklist") {
            port.setDoc(checklistsPath(userId), data.cloudId, json.encodeToString(ChecklistSyncData.serializer(), data))
                .await()
        }

    override suspend fun deleteChecklist(userId: String, cloudId: String): AppResult<Unit> =
        call("deleteChecklist") { port.deleteDoc(checklistsPath(userId), cloudId).await() }

    override suspend fun uploadBatch(userId: String, checklists: List<ChecklistSyncData>): AppResult<Unit> =
        call("uploadBatch") {
            port.batchSet(encodeBatch(checklistsPath(userId), checklists)).await()
        }

    override suspend fun fetchAllChecklists(userId: String): AppResult<List<ChecklistSyncData>> =
        call("fetchAllChecklists") {
            port.getDocs(checklistsPath(userId)).await().decodeTo(ListSerializer(ChecklistSyncData.serializer()))
        }

    override suspend fun findUserIdByGoogleUid(googleUid: String): AppResult<String?> =
        call("findUserIdByGoogleUid") { port.findDocIdByField(USERS, "google_uid", googleUid).await() }

    /**
     * MERGE write — never a full set: `users/{uid}` carries server-owned fields (credits, premium,
     * `reminder_channel`) that a full set would wipe.
     */
    override suspend fun mergeUserDocFields(userId: String, fields: Map<String, String>): AppResult<Unit> {
        if (userId.isBlank()) {
            logger.error(TAG, "mergeUserDocFields: blank userId — nothing written")
            return AppResult.Error(IllegalArgumentException("mergeUserDocFields: blank userId"))
        }
        return call("mergeUserDocFields") {
            port.mergeDoc(USERS, userId, json.encodeToString(MapSerializer(String.serializer(), String.serializer()), fields))
                .await()
        }
    }

    /** Success(null) for an unknown slug — the caller shows "template not found", not an error. */
    override suspend fun fetchGalleryTemplate(slug: String): AppResult<GalleryTemplateSyncData?> =
        call("fetchGalleryTemplate") {
            port.getDoc(GALLERY_TEMPLATES, slug).await()?.decodeTo(GalleryTemplateSyncData.serializer())
        }

    // ── helpers ──────────────────────────────────────────────────────────────────────────────

    /** One-shot port call → [AppResult]; cancellation passes through, every failure is logged. */
    private suspend fun <T> call(op: String, block: suspend () -> T): AppResult<T> =
        runCatchingCancellable { block() }.fold(
            onSuccess = { AppResult.Success(it) },
            onFailure = { e ->
                logger.error(TAG, "$op failed: ${e.message}", e)
                AppResult.Error(e.asException(op))
            },
        )

    /**
     * Opens a listener. A port that throws on setup emits one logged [AppResult.Error] and ends the
     * flow normally (no exception into the collector), with a no-op unsubscribe.
     */
    private fun <T> ProducerScope<AppResult<T>>.listen(op: String, open: () -> () -> Unit): () -> Unit =
        runCatching(open).getOrElse { e ->
            logger.error(TAG, "$op: listener setup failed: ${e.message}", e)
            trySend(AppResult.Error(e.asException(op)))
            close()
            NO_OP
        }

    private fun <T> decode(op: String, block: () -> T): AppResult<T> =
        runCatching(block).fold(
            onSuccess = { AppResult.Success(it) },
            onFailure = { e ->
                logger.error(TAG, "$op: undecodable snapshot: ${e.message}", e)
                AppResult.Error(e.asException(op))
            },
        )

    private fun listenerError(op: String, message: String): AppResult.Error {
        logger.error(TAG, "$op: listener error: $message")
        return AppResult.Error(Exception(message))
    }

    private fun <T> String.decodeTo(serializer: kotlinx.serialization.KSerializer<T>): T =
        json.decodeFromString(serializer, this)

    private fun Throwable.asException(op: String): Exception =
        this as? Exception ?: Exception("$op failed: $message", this)

    private companion object {
        const val TAG = "WebFirestore"
        const val USERS = "users"
        const val GALLERY_TEMPLATES = "gallery_templates"
        val NO_OP: () -> Unit = {}
    }
}

/** Same lenient parser as the former Compose/wasm web app: unknown Firestore fields are ignored. */
private val json = Json { ignoreUnknownKeys = true }

private fun checklistsPath(userId: String) = "users/$userId/checklists"

@Serializable
private data class CloudIdEntry(val cloudId: String = "")

/** Collection JSON → the document ids (`cloudId`), in snapshot order. */
internal fun decodeCloudIds(collectionJson: String): List<String> =
    json.decodeFromString(ListSerializer(CloudIdEntry.serializer()), collectionJson).map { it.cloudId }

/** [FirestorePort.batchSet] payload: `[{collectionPath, docId, data: {…}}]`, data as a JSON object. */
internal fun encodeBatch(collectionPath: String, checklists: List<ChecklistSyncData>): String {
    val ops = checklists.map { checklist ->
        JsonObject(
            mapOf(
                "collectionPath" to JsonPrimitive(collectionPath),
                "docId" to JsonPrimitive(checklist.cloudId),
                "data" to json.encodeToJsonElement(ChecklistSyncData.serializer(), checklist),
            ),
        )
    }
    return json.encodeToString(ListSerializer(JsonElement.serializer()), ops)
}
