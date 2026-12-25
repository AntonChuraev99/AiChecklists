package com.antonchuraev.homesearchchecklist.core.common.api

// Kotlin/JS target: attachments are not wired for the React web app yet
// (PlatformCapabilities.attachmentsSupported = false). Ops return AppResult.Error rather than
// succeeding silently, so an accidental call is visible instead of masquerading as a success.
actual class AttachmentCloudStorage : AttachmentCloudStoragePort {

    actual override suspend fun upload(localPath: String, storagePath: String): AppResult<Unit> =
        AppResult.Error(UnsupportedOperationException("AttachmentCloudStorage.upload — js target not implemented"))

    actual override suspend fun download(storagePath: String, localPath: String): AppResult<Unit> =
        AppResult.Error(UnsupportedOperationException("AttachmentCloudStorage.download — js target not implemented"))

    actual override suspend fun delete(storagePath: String): AppResult<Unit> =
        AppResult.Error(UnsupportedOperationException("AttachmentCloudStorage.delete — js target not implemented"))
}
