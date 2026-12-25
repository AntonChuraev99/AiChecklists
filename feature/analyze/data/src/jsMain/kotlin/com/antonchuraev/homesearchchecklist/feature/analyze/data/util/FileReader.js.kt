package com.antonchuraev.homesearchchecklist.feature.analyze.data.util

import com.antonchuraev.homesearchchecklist.core.common.api.WebStagedBytes

/**
 * Kotlin/JS (React web app): reads a file the web facade staged in [WebStagedBytes]
 * (`web-blob://<n>`), the `js` twin of the former Compose/wasm web app's `wasm-blob://` staging map. A browser has
 * no file paths, so any other path is not a file of this app and reads as null.
 *
 * The bytes stay staged after a read: the analyze flow may read a file twice (preview, then upload);
 * the facade removes them when the run ends.
 */
actual object FileReader {

    actual fun readBytes(filePath: String): ByteArray? {
        if (!filePath.startsWith(WebStagedBytes.FILE_SCHEME)) {
            console.error("[FileReader] not a staged web file: $filePath")
            return null
        }
        return WebStagedBytes.read(filePath).also { bytes ->
            if (bytes == null) console.error("[FileReader] nothing staged under $filePath")
        }
    }

    actual fun readText(filePath: String): String? = readBytes(filePath)?.decodeToString()
}
