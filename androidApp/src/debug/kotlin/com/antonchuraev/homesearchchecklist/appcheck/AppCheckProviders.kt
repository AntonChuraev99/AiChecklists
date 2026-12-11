package com.antonchuraev.homesearchchecklist.appcheck

import com.google.firebase.appcheck.AppCheckProviderFactory
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory

/**
 * Debug builds: the Debug provider. On first use it logs its secret (logcat tag `DebugAppCheckProvider`); register
 * that token in Firebase Console → App Check → Apps → Manage debug tokens, or the token is refused wherever App
 * Check is enforced. The release-like counterpart is `src/release/kotlin/.../AppCheckProviders.kt` (Play Integrity).
 */
internal fun appCheckProviderFactory(): AppCheckProviderFactory = DebugAppCheckProviderFactory.getInstance()
