package com.antonchuraev.homesearchchecklist.core.common.api

// Kotlin/JS (`js` IR) target — consumed by the React web app through the `:shared` library
// (ADR 2026-11-18). The OPFS implementation of the former Compose/wasm web app talked to `globalThis.__opfs*` bridges that
// only that app's init.js defined, so it cannot be reused here. Attachments on the React app
// are a later phase: PlatformCapabilities.attachmentsSupported = false on js — call sites gate on it.
actual class AttachmentStorage : AttachmentStoragePort {

    actual override suspend fun storeAttachment(
        sourcePath: String,
        fillId: Long,
        itemId: String,
        attachmentId: String,
        originalFileName: String,
    ): String? = throw NotImplementedError("AttachmentStorage.storeAttachment — js target not implemented")

    actual override suspend fun deleteAttachment(path: String): Unit =
        throw NotImplementedError("AttachmentStorage.deleteAttachment — js target not implemented")

    actual override suspend fun deleteAttachmentsFor(fillId: Long, itemId: String): Unit =
        throw NotImplementedError("AttachmentStorage.deleteAttachmentsFor — js target not implemented")

    actual override suspend fun deleteAttachmentsForFill(fillId: Long): Unit =
        throw NotImplementedError("AttachmentStorage.deleteAttachmentsForFill — js target not implemented")

    actual override suspend fun probeImage(path: String, mimeType: String?): Pair<Int?, Int?> = null to null

    actual override suspend fun sizeOf(path: String): Long = 0L
}
