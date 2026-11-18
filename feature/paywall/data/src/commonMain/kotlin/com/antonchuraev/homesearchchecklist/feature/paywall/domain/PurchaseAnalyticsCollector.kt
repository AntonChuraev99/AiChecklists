package com.antonchuraev.homesearchchecklist.feature.paywall.domain

/**
 * Platform-specific helpers for purchase analytics context.
 *
 * getDeviceCountry(): ISO 3166-1 alpha-2 from device locale (e.g. "US", "ET", "KZ").
 *   Null on platforms where locale is unavailable.
 */
expect fun getDeviceCountry(): String?

/**
 * Google Play Store app versionName — Android only; null on iOS and web (no Play Store).
 * Bound per platform in `paywallDataModule`, so the Android implementation gets its
 * Application from Koin instead of reading the global Koin context.
 */
fun interface PlayStoreVersionProvider {
    fun playStoreVersion(): String?
}
