package com.antonchuraev.homesearchchecklist.core.common.api

import kotlin.js.Date

private val MONTH_NAMES = arrayOf(
    "Jan", "Feb", "Mar", "Apr", "May", "Jun",
    "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
)

actual fun currentTimeMillis(): Long = Date.now().toLong()

actual fun formatExpirationDate(timestamp: Long): String = formatDate(timestamp.toDouble())

actual fun getTrialEndDateFormatted(daysFromNow: Int): String =
    formatDate(Date.now() + daysFromNow.toDouble() * 86_400_000.0)

// Same "MMM d, yyyy" (local time) output as the former Compose/wasm web app.
private fun formatDate(ms: Double): String {
    val date = Date(ms)
    return "${MONTH_NAMES.getOrElse(date.getMonth()) { "?" }} ${date.getDate()}, ${date.getFullYear()}"
}
