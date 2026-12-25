package com.antonchuraev.homesearchchecklist.feature.aichat.impl.data

import com.antonchuraev.homesearchchecklist.core.common.api.WebStagedBytes

/**
 * Kotlin/JS (React web app): the recorded (or picked) audio the web facade staged in
 * [WebStagedBytes] — `web-audio://<n>` for the microphone, `web-blob://<n>` for a picked file — the
 * `js` twin of the former Compose/wasm web app's `wasm-audio://` / `wasm-blob://` staging map.
 *
 * A miss returns null: `AiChatRepositoryImpl.transcribeAudio` logs it and reports
 * `TranscriptionOutcome.FileMissing`, so nothing is charged and the user is told.
 */
internal actual object AudioFileBytes {

    actual fun read(path: String): ByteArray? =
        if (WebStagedBytes.isStagedPath(path)) WebStagedBytes.read(path) else null

    /** Frees the staged bytes once they were base64-encoded for the request. */
    actual fun delete(path: String): Boolean = WebStagedBytes.remove(path)
}
