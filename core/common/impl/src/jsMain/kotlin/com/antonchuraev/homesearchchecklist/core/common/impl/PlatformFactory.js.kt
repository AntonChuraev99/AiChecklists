package com.antonchuraev.homesearchchecklist.core.common.impl

import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger

/**
 * Kotlin/JS (React web app) logger: the browser console, same format as the former Compose/wasm web app. The
 * error path prints type + stack + causal chain ([describeForLog]) and also hands the raw
 * throwable to `console.error`, so DevTools shows a clickable stack.
 */
private class ConsoleAppLogger : AppLogger {
    override fun debug(tag: String, message: String) = console.log("[D] $tag: $message")
    override fun info(tag: String, message: String) = console.info("[I] $tag: $message")
    override fun warning(tag: String, message: String) = console.warn("[W] $tag: $message")
    override fun error(tag: String, message: String, throwable: Throwable?) {
        if (throwable == null) {
            console.error("[E] $tag: $message")
        } else {
            console.error("[E] $tag: $message\n${throwable.describeForLog()}", throwable)
        }
    }
}

actual fun createLogger(): AppLogger = ConsoleAppLogger()
