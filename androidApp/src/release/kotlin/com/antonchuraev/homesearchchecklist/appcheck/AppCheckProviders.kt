package com.antonchuraev.homesearchchecklist.appcheck

import com.google.firebase.appcheck.AppCheckProviderFactory
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory

/**
 * Release-like builds (release, and via sourceSets in androidApp/build.gradle.kts nonMinifiedRelease and
 * benchmarkRelease): Play Integrity. Tokens are valid only for an app signed with a key whose SHA-256 is registered
 * on the Firebase Android app and with Play Integrity linked to the Cloud project — so the debug-signed
 * nonMinifiedRelease/benchmarkRelease builds get refused tokens (harmless while nothing enforces App Check).
 */
internal fun appCheckProviderFactory(): AppCheckProviderFactory = PlayIntegrityAppCheckProviderFactory.getInstance()
