@file:OptIn(ExperimentalJsExport::class)

package com.antonchuraev.homesearchchecklist.shared.ports

import kotlin.js.Promise
import org.w3c.dom.Worker

// ─────────────────────────────────────────────────────────────────────────────────────────────────
// TypeScript ports of the React web app (ADR 2026-11-18 §4, step 3.3a).
//
// The web app owns the npm `firebase` package and the browser APIs; it implements these interfaces
// in TypeScript and hands the instances to Kotlin once at startup. Kotlin implements the existing
// data-layer interfaces on top of them (`shared.web.*`), so Ktor, Room, preferences, sync and every
// business rule stay in Kotlin.
//
// Mechanism: `@JsExport` interfaces + the `-Xenable-implementing-interfaces-from-typescript` flag
// (Kotlin 2.3.20+, see :shared build file). The generated `gisti-shared.d.mts` types every port, so
// a TypeScript implementation that drifts from this file fails `tsc`. A TypeScript class implements
// a port with `readonly [AuthPort.Symbol] = true` next to its methods.
//
// Port rules — every member uses only types that cross the boundary unchanged:
// - String, Boolean, Int, Double, arrays, function types, `Promise`; no `Long` (epoch ms are
//   `Double` = TS `number`), no Kotlin collections;
// - async work returns a `Promise` (never a `suspend` export, ADR §5); a rejected Promise is a
//   failure and Kotlin logs it with its message;
// - documents travel as JSON strings: the former Compose/wasm web app's `init.js` bridges already produce exactly these
//   strings (`_firestoreDocToJson`), so the TypeScript side lifts that code unchanged.
// ─────────────────────────────────────────────────────────────────────────────────────────────────

/**
 * Firebase Auth with Google (web: `signInWithPopup` on desktop, `signInWithRedirect` on mobile —
 * same split as the former Compose/wasm web app's `__googleSignIn`).
 */
@JsExport
interface AuthPort {
    /**
     * Resolves once Firebase has restored the persisted session — the first `onAuthStateChanged`
     * after `getRedirectResult` has run (the former Compose/wasm web app's `__authReadyPromise`): the signed-in user, or
     * null when nobody is signed in. Must resolve, not reject, on "no user".
     */
    fun restoreSession(): Promise<WebAuthUser?>

    /**
     * Starts a Google sign-in. Never rejects: every failure comes back in [WebSignInResult].
     * On mobile web the page navigates to Google — resolve at once with `redirecting = true`; the
     * result arrives after the reload through [restoreSession].
     */
    fun signInWithGoogle(): Promise<WebSignInResult>

    /** The current user's Firebase ID token (`getIdToken()`), or null when signed out. */
    fun getIdToken(): Promise<String?>

    /** `signOut(auth)`. */
    fun signOut(): Promise<Unit>
}

/** A Firebase Auth user. Construct it in TypeScript with `new WebAuthUser(...)`. */
@JsExport
class WebAuthUser(
    val uid: String,
    val email: String?,
    val displayName: String?,
    val photoUrl: String?,
)

/**
 * Outcome of [AuthPort.signInWithGoogle]: exactly one of [user] (success), [errorCode] (failure)
 * or [redirecting] (mobile web — the page is leaving for Google).
 *
 * [errorCode] is the Firebase `AuthError.code` verbatim (`auth/popup-closed-by-user`,
 * `auth/network-request-failed`, `auth/popup-blocked`, …): Kotlin maps it to the typed
 * `SignInError` the session layer reports, so do not translate it in TypeScript.
 */
@JsExport
class WebSignInResult(
    val user: WebAuthUser?,
    val errorCode: String?,
    val errorMessage: String?,
    val redirecting: Boolean,
)

/**
 * Cloud Firestore (`firebase/firestore`), path-addressed like the former Compose/wasm web app's `__firestore*` bridges.
 *
 * Document JSON: the document's fields as a JSON object, Firestore Timestamps converted to epoch ms
 * (the former Compose/wasm web app's `_firestoreDocToJson`). Collection JSON: a JSON array of those objects, each with
 * one extra field `cloudId` = the document id.
 */
@JsExport
interface FirestorePort {
    /** Full `setDoc` (create or overwrite). [dataJson] is a JSON object of top-level fields. */
    fun setDoc(collectionPath: String, docId: String, dataJson: String): Promise<Unit>

    /** `setDoc(ref, data, { merge: true })` — never replaces the document. */
    fun mergeDoc(collectionPath: String, docId: String, dataJson: String): Promise<Unit>

    /** Document JSON, or null when the document does not exist. */
    fun getDoc(collectionPath: String, docId: String): Promise<String?>

    /** Collection JSON of every document in [collectionPath]. */
    fun getDocs(collectionPath: String): Promise<String>

    /** Id of the first document whose [field] equals [value] (`where(field, '==', value)`), or null. */
    fun findDocIdByField(collectionPath: String, field: String, value: String): Promise<String?>

    fun deleteDoc(collectionPath: String, docId: String): Promise<Unit>

    /**
     * One atomic `writeBatch` of full sets. [operationsJson] is a JSON array of
     * `{ "collectionPath": string, "docId": string, "data": object }`.
     */
    fun batchSet(operationsJson: String): Promise<Unit>

    /**
     * `onSnapshot` on a collection: [onNext] gets the collection JSON on every change, [onError] the
     * listener error's message. Returns the unsubscribe function.
     */
    fun onCollectionSnapshot(
        collectionPath: String,
        onNext: (collectionJson: String) -> Unit,
        onError: (message: String) -> Unit,
    ): () -> Unit

    /**
     * `onSnapshot` on one document: [onNext] gets the document JSON, or null while the document does
     * not exist. Returns the unsubscribe function.
     */
    fun onDocSnapshot(
        collectionPath: String,
        docId: String,
        onNext: (docJson: String?) -> Unit,
        onError: (message: String) -> Unit,
    ): () -> Unit
}

/** Firebase Remote Config (`firebase/remote-config`), the client template. */
@JsExport
interface RemoteConfigPort {
    /** `fetchAndActivate(rc)`. Resolves when values are usable (fresh or cached); rejects on a failed fetch. */
    fun fetchAndActivate(): Promise<Boolean>

    /**
     * `getValue(rc, key).asString()`, or null when Remote Config has no value for [key] (its source
     * is `static`) — Kotlin then applies the caller's default.
     */
    fun getValue(key: String): String?
}

/**
 * Firebase Analytics (GA4) — `logEvent`, `setUserId`, `setUserProperties`. Fire-and-forget: the
 * implementation must not throw (the former Compose/wasm web app's `__analytics*` bridges guard every call).
 */
@JsExport
interface AnalyticsPort {
    /** [paramsJson]: a JSON object of string / number / boolean values. */
    fun logEvent(name: String, paramsJson: String)

    /** `logEvent('screen_view', { firebase_screen: name })`. */
    fun screenView(name: String)

    fun setUserId(userId: String)

    /** [propertiesJson]: a JSON object of string / number / boolean values. */
    fun setUserProperties(propertiesJson: String)
}

/**
 * Localized text the shared chat logic asks for, served from the web i18n bundle (generated from
 * the same `strings.xml`, ADR §8) in the UI language. Synchronous: the bundle is in memory.
 */
@JsExport
interface StringsPort {
    /**
     * The `strings.xml` entry [resName] with positional [args] substituted (`%1$s`, `%2$d`, …).
     * A missing key returns the key itself and logs — Kotlin never shows a blank.
     */
    fun text(resName: String, args: Array<String>): String

    /** The `plurals` entry [resName] for [count], `%d` replaced by [count]. */
    fun plural(resName: String, count: Int): String

    /** A full moment in the UI language, e.g. "Monday, July 20 at 09:00". [epochMs]: epoch ms. */
    fun formatDateTime(epochMs: Double): String

    /** A calendar day in the UI language, e.g. "Monday, July 20". [epochMs]: epoch ms. */
    fun formatDay(epochMs: Double): String
}

/** The bundled template catalog (`files/templates.json` of `:feature:create`), served as a static asset. */
@JsExport
interface TemplatesPort {
    /** The catalog's JSON text; rejects when it cannot be loaded. */
    fun readTemplatesJson(): Promise<String>
}

/**
 * Everything the TypeScript side passes in at startup. Not exported: the 3.3b facade's constructor
 * takes the ports and builds this.
 *
 * [worker] is the sqlite-wasm Worker created in TypeScript (`new Worker(new URL(...))`, so Vite
 * bundles it) — the same worker file, OPFS SAH-pool VFS and database file as the former Compose/wasm web app.
 */
class WebPorts(
    val worker: Worker,
    val auth: AuthPort,
    val firestore: FirestorePort,
    val remoteConfig: RemoteConfigPort,
    val analytics: AnalyticsPort,
    val strings: StringsPort,
    val templates: TemplatesPort,
)
