package com.antonchuraev.homesearchchecklist.core.filepicker.api.picker

/**
 * Result of file picking operation.
 */
data class FilePickerResult(
    val filePath: String,
    val fileName: String,
    val mimeType: String?
)

/**
 * Types of files that can be picked.
 */
enum class FilePickerType {
    IMAGE,
    PDF,
    TEXT,
    AUDIO,

    /** A PDF or a plain text file in one dialog; which one it is, the caller reads from the result. */
    DOCUMENT,

    /** Any file (no MIME restriction) — the document picker accepts every type, images included. */
    ANY,
}
