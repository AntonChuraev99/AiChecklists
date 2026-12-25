package com.antonchuraev.homesearchchecklist.feature.checklist.data.db

/*
 * The project's colour and emoji have THREE stored states, in Room and in the cloud document alike:
 *
 * - a value: the user chose it;
 * - `null` / no key: nothing is known. Never chosen here, or the document was written by a client that
 *   does not have the fields (the former Compose/wasm web app replaced the whole document). The merge keeps the
 *   local value then;
 * - "taken off" ([CLEARED_COLOR_INDEX] / [CLEARED_EMOJI]): the user removed the choice. A real value on
 *   the wire, so it reaches the other devices instead of looking like an absent field.
 *
 * The domain knows two: a value or null. So a domain `Checklist` cannot tell the last two apart, and
 * the columns are written ONLY by `ChecklistDao.updateAppearance`, the merge and the first insert.
 */

internal const val CLEARED_COLOR_INDEX: Int = -1
internal const val CLEARED_EMOJI: String = ""

/** Stored colour → what the user chose, or null. Any negative index reads as "taken off". */
internal fun colorIndexOrNull(stored: Int?): Int? = stored?.takeIf { it >= 0 }

/** Stored emoji → what the user chose, or null. */
internal fun emojiOrNull(stored: String?): String? = stored?.takeIf { it.isNotBlank() }
