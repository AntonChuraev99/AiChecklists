package com.antonchuraev.homesearchchecklist.shared.web

import com.antonchuraev.homesearchchecklist.core.auth.api.GoogleAuthState
import com.antonchuraev.homesearchchecklist.core.auth.api.SignInError
import com.antonchuraev.homesearchchecklist.core.auth.api.SignInException
import com.antonchuraev.homesearchchecklist.core.common.api.WebStagedBytes
import com.antonchuraev.homesearchchecklist.core.datastore.api.createDataStore
import com.antonchuraev.homesearchchecklist.feature.checklist.data.sync.ChecklistSyncData
import com.antonchuraev.homesearchchecklist.feature.checklist.data.sync.FillSyncData
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.shared.FakeAuthPort
import com.antonchuraev.homesearchchecklist.shared.FakeRemoteConfigPort
import com.antonchuraev.homesearchchecklist.shared.RecordingLogger
import com.antonchuraev.homesearchchecklist.shared.ports.WebAuthUser
import com.antonchuraev.homesearchchecklist.shared.ports.WebSignInResult
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.browser.window
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class WebPortAdaptersTest {

    // ── Google auth ─────────────────────────────────────────────────────────────────────────

    @Test
    fun popupClosedMapsToCancelledWithTheTokenTheSessionLayerMatches() {
        val failure = webSignInFailure("auth/popup-closed-by-user", "closed")

        assertEquals(SignInError.Cancelled, failure.error)
        assertTrue(failure.message!!.contains("TYPE_USER_CANCELED"))
    }

    @Test
    fun networkAndBlockedCodesMapToTheirTypedErrors() {
        val network = webSignInFailure("auth/network-request-failed", null)
        val blocked = webSignInFailure("auth/popup-blocked", null)
        val unknown = webSignInFailure(null, null)

        assertEquals(SignInError.NetworkOrTimeout, network.error)
        assertTrue(network.message!!.contains("network"))
        assertEquals(SignInError.Generic, blocked.error)
        assertTrue(blocked.message!!.contains("blocked"))
        assertEquals(SignInError.Generic, unknown.error)
    }

    @Test
    fun signInSuccessAuthenticates() = runTest {
        val port = FakeAuthPort(WebSignInResult(WebAuthUser("uid-1", "a@b.c", "Ann", null), null, null, false))
        val repo = PortGoogleAuthRepository(port, RecordingLogger())

        val user = repo.signInWithGoogle().getOrThrow()

        assertEquals("uid-1", user.firebaseUid)
        assertEquals("a@b.c", user.email)
        assertIs<GoogleAuthState.Authenticated>(repo.authState.value)
    }

    @Test
    fun cancelledSignInReturnsToNotAuthenticated() = runTest {
        val port = FakeAuthPort(WebSignInResult(null, "auth/popup-closed-by-user", null, false))
        val repo = PortGoogleAuthRepository(port, RecordingLogger())

        val failure = repo.signInWithGoogle().exceptionOrNull()

        assertIs<SignInException>(failure)
        assertEquals(SignInError.Cancelled, failure.error)
        assertEquals(GoogleAuthState.NotAuthenticated, repo.authState.value)
    }

    @Test
    fun mobileRedirectKeepsLoadingAndFails() = runTest {
        val repo = PortGoogleAuthRepository(FakeAuthPort(WebSignInResult(null, null, null, true)), RecordingLogger())

        val result = repo.signInWithGoogle()

        assertTrue(result.isFailure)
        assertEquals(GoogleAuthState.Loading, repo.authState.value)
    }

    // ── Remote Config ───────────────────────────────────────────────────────────────────────

    @Test
    fun remoteConfigFallsBackToDefaultsForAbsentOrUnparsableValues() {
        val port = FakeRemoteConfigPort(mutableMapOf("n" to "42", "d" to "7.0", "bad" to "x", "flag" to "on", "s" to ""))
        val rc = PortRemoteConfigProvider(port, RecordingLogger())

        assertEquals(42L, rc.getLong("n", 1L))
        assertEquals(7L, rc.getLong("d", 1L))
        assertEquals(1L, rc.getLong("bad", 1L))
        assertEquals(5L, rc.getLong("missing", 5L))
        assertTrue(rc.getBoolean("flag", false))
        assertTrue(rc.getBoolean("missing", true))
        assertEquals("def", rc.getString("s", "def"))
    }

    @Test
    fun parseRemoteBooleanFollowsFirebaseTruthyStrings() {
        assertEquals(true, parseRemoteBoolean("TRUE"))
        assertEquals(true, parseRemoteBoolean("1"))
        assertEquals(false, parseRemoteBoolean("false"))
        assertEquals(false, parseRemoteBoolean("nope"))
        assertNull(parseRemoteBoolean(""))
        assertNull(parseRemoteBoolean(null))
    }

    @Test
    fun failedFetchIsReportedNotSwallowed() = runTest {
        val logger = RecordingLogger()
        val rc = PortRemoteConfigProvider(FakeRemoteConfigPort(fetchFails = true), logger)

        assertFalse(rc.fetchAndActivate())
        assertNotNull(rc.lastFetchError())
        assertEquals(1, logger.errors.size)
    }

    // ── Firestore JSON ──────────────────────────────────────────────────────────────────────

    @Test
    fun cloudIdsAreReadFromTheCollectionJson() {
        assertEquals(listOf("a", "b"), decodeCloudIds("""[{"cloudId":"a","name":"x"},{"cloudId":"b"}]"""))
    }

    @Test
    fun batchCarriesPathDocIdAndDataObject() {
        val checklist = ChecklistSyncData(cloudId = "c1", name = "Trip", itemsJson = "[]")

        val ops = Json.parseToJsonElement(encodeBatch("users/u/checklists", listOf(checklist))).jsonArray

        val op = ops.single().jsonObject
        assertEquals("users/u/checklists", op["collectionPath"]!!.jsonPrimitive.content)
        assertEquals("c1", op["docId"]!!.jsonPrimitive.content)
        assertEquals("Trip", op["data"]!!.jsonObject["name"]!!.jsonPrimitive.content)
    }

    /** The completion time lives inside the fill's `itemsJson`; both directions must keep it as written. */
    @Test
    fun completedAtSurvivesTheUploadAndTheDownload() {
        val item = ChecklistFillItem(text = "Pack", checked = false).withChecked(true, atMillis = 1_766_000_000_000L)
        val fill = FillSyncData(cloudId = "f1", name = "", itemsJson = Json.encodeToString(listOf(item)), isDefault = true)
        val checklist = ChecklistSyncData(cloudId = "c1", name = "Trip", itemsJson = "[]", fills = listOf(fill))

        val uploaded = Json.parseToJsonElement(encodeBatch("users/u/checklists", listOf(checklist)))
            .jsonArray.single().jsonObject["data"]!!.toString()
        val downloaded = Json.decodeFromString<ChecklistSyncData>(uploaded)

        val restored = Json.decodeFromString<List<ChecklistFillItem>>(downloaded.fills.single().itemsJson).single()
        assertTrue(restored.checked)
        assertEquals(1_766_000_000_000L, restored.completedAt)
    }

    /** The web has no UI for a project's look, and its full-document write must still carry it, "taken off" included. */
    @Test
    fun theProjectsLookSurvivesTheUploadAndTheDownload() {
        for ((colorIndex, emoji) in listOf(4 to "\uD83C\uDFE0", -1 to "", null to null)) {
            val checklist = ChecklistSyncData(cloudId = "c1", name = "Trip", itemsJson = "[]", colorIndex = colorIndex, emoji = emoji)

            val uploaded = Json.parseToJsonElement(encodeBatch("users/u/checklists", listOf(checklist)))
                .jsonArray.single().jsonObject["data"]!!.jsonObject

            assertEquals(colorIndex != null, "colorIndex" in uploaded)
            assertEquals(emoji != null, "emoji" in uploaded)
            assertEquals(checklist, Json.decodeFromString<ChecklistSyncData>(uploaded.toString()))
        }
    }

    // ── Analytics ───────────────────────────────────────────────────────────────────────────

    @Test
    fun analyticsParamsKeepTypes() {
        val json = Json.parseToJsonElement(analyticsJson(mapOf("b" to true, "n" to 3, "s" to "x"))).jsonObject

        assertEquals("true", json["b"].toString())
        assertEquals("3", json["n"].toString())
        assertEquals("\"x\"", json["s"].toString())
    }

    // ── localStorage DataStore: same keys as the former Compose/wasm web app ───────────────────────────────────

    @Test
    fun datastoreWritesTheWasmCompatibleLocalStorageEntry() = runTest {
        window.localStorage.removeItem("gisti_test_store")
        val store = createDataStore("test/store")

        store.edit {
            it[stringPreferencesKey("device_id")] = "abc"
            it[longPreferencesKey("ts")] = 5L
        }

        val raw = Json.parseToJsonElement(window.localStorage.getItem("gisti_test_store")!!).jsonObject
        assertEquals("S", raw["device_id"]!!.jsonObject["t"]!!.jsonPrimitive.content)
        assertEquals("abc", raw["device_id"]!!.jsonObject["v"]!!.jsonPrimitive.content)
        assertEquals("L", raw["ts"]!!.jsonObject["t"]!!.jsonPrimitive.content)

        // A second instance (next page load) reads the same values back.
        val reloaded = createDataStore("test/store").data.first()
        assertEquals("abc", reloaded[stringPreferencesKey("device_id")])
        assertEquals(5L, reloaded[longPreferencesKey("ts")])
        window.localStorage.removeItem("gisti_test_store")
    }

    // ── Staged bytes ────────────────────────────────────────────────────────────────────────

    @Test
    fun stagedBytesAreReadableUntilRemoved() {
        val path = WebStagedBytes.stage(byteArrayOf(1, 2), WebStagedBytes.AUDIO_SCHEME)

        assertTrue(path.startsWith(WebStagedBytes.AUDIO_SCHEME))
        assertTrue(WebStagedBytes.isStagedPath(path))
        assertEquals(listOf<Byte>(1, 2), WebStagedBytes.read(path)!!.toList())
        assertTrue(WebStagedBytes.remove(path))
        assertNull(WebStagedBytes.read(path))
    }
}
