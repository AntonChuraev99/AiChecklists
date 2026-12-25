package com.antonchuraev.homesearchchecklist.shared

import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger

/** Browser-console [AppLogger] for the spike; the React app injects a real sink in a later step. */
internal object ConsoleAppLogger : AppLogger {
    override fun debug(tag: String, message: String) = console.log("[$tag] $message")
    override fun info(tag: String, message: String) = console.info("[$tag] $message")
    override fun warning(tag: String, message: String) = console.warn("[$tag] $message")
    override fun error(tag: String, message: String, throwable: Throwable?) {
        if (throwable != null) console.error("[$tag] $message", throwable) else console.error("[$tag] $message")
    }
}
