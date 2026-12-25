package com.antonchuraev.homesearchchecklist.core.common.api

/**
 * Kotlin/JS (React web app): in-memory staging of picked files and recorded audio, the `js` twin of
 * the former Compose/wasm web app's `globalThis.__filePickerStaging` map.
 *
 * The data layer reads files by PATH and synchronously (`FileReader.readBytes(path)` in
 * `:feature:analyze:data`, `AudioFileBytes.read(path)` in `:feature:aichat:data`). A browser `File`
 * only gives its bytes asynchronously, so the web facade reads the bytes first, stages them here and
 * passes the returned path down — the same hand-off the former Compose/wasm web app did through its JS staging map.
 *
 * Paths are process-local keys, never persisted: `web-blob://<n>` for picked files,
 * `web-audio://<n>` for a voice recording. Readers that consume a file must [remove] it.
 */
object WebStagedBytes {
    const val FILE_SCHEME: String = "web-blob://"
    const val AUDIO_SCHEME: String = "web-audio://"

    private val staged = HashMap<String, ByteArray>()
    private var nextId = 0

    /** Stages [bytes] and returns its path under [scheme] ([FILE_SCHEME] or [AUDIO_SCHEME]). */
    fun stage(bytes: ByteArray, scheme: String = FILE_SCHEME): String {
        require(scheme == FILE_SCHEME || scheme == AUDIO_SCHEME) { "Unknown staging scheme: $scheme" }
        nextId += 1
        val path = "$scheme$nextId"
        staged[path] = bytes
        return path
    }

    /** The staged bytes, or null when [path] was never staged or already removed. */
    fun read(path: String): ByteArray? = staged[path]

    /** Frees [path]; true when something was staged under it. */
    fun remove(path: String): Boolean = staged.remove(path) != null

    fun isStagedPath(path: String): Boolean =
        path.startsWith(FILE_SCHEME) || path.startsWith(AUDIO_SCHEME)
}
