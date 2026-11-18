package com.antonchuraev.homesearchchecklist.core.common.api

actual object PlatformCapabilities {
    // Kotlin/JS target (React web app): attachment storage is not wired yet.
    actual val attachmentsSupported: Boolean = false
}
