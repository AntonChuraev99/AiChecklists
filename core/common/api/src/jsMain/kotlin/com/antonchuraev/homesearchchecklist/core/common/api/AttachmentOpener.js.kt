package com.antonchuraev.homesearchchecklist.core.common.api

// Kotlin/JS target: not implemented yet — PlatformCapabilities.attachmentsSupported = false on js.
actual class AttachmentOpener {
    actual suspend fun openExternally(path: String, mimeType: String?): Boolean = false
}
