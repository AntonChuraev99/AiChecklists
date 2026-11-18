package com.antonchuraev.homesearchchecklist.feature.paywall.domain

import android.app.Application

actual fun getDeviceCountry(): String? = runCatching {
    java.util.Locale.getDefault().country.takeIf { it.isNotBlank() }
}.getOrNull()

/** Play Store versionName from the injected [application]; null when it is absent or unreadable. */
class AndroidPlayStoreVersionProvider(
    private val application: Application?,
) : PlayStoreVersionProvider {
    override fun playStoreVersion(): String? = runCatching {
        @Suppress("DEPRECATION")
        application?.packageManager
            ?.getPackageInfo("com.android.vending", 0)
            ?.versionName
    }.getOrNull()
}
