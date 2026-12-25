package com.antonchuraev.homesearchchecklist.shared

import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.shared.ports.AnalyticsPort
import com.antonchuraev.homesearchchecklist.shared.ports.AuthPort
import com.antonchuraev.homesearchchecklist.shared.ports.FirestorePort
import com.antonchuraev.homesearchchecklist.shared.ports.RemoteConfigPort
import com.antonchuraev.homesearchchecklist.shared.ports.StringsPort
import com.antonchuraev.homesearchchecklist.shared.ports.TemplatesPort
import com.antonchuraev.homesearchchecklist.shared.ports.WebAuthUser
import com.antonchuraev.homesearchchecklist.shared.ports.WebPorts
import com.antonchuraev.homesearchchecklist.shared.ports.WebSignInResult
import kotlin.js.Promise
import org.w3c.dom.Worker
import org.w3c.dom.url.URL
import org.w3c.files.Blob
import org.w3c.files.BlobPropertyBag

/** Ports with inert answers: enough to build the Koin graph without Firebase or a browser sign-in. */
internal class FakeAuthPort(var signInResult: WebSignInResult = WebSignInResult(null, null, null, false)) : AuthPort {
    override fun restoreSession(): Promise<WebAuthUser?> = Promise.resolve(null as WebAuthUser?)
    override fun signInWithGoogle(): Promise<WebSignInResult> = Promise.resolve(signInResult)
    override fun getIdToken(): Promise<String?> = Promise.resolve(null as String?)
    override fun signOut(): Promise<Unit> = Promise.resolve(Unit)
}

internal class FakeFirestorePort : FirestorePort {
    override fun setDoc(collectionPath: String, docId: String, dataJson: String) = Promise.resolve(Unit)
    override fun mergeDoc(collectionPath: String, docId: String, dataJson: String) = Promise.resolve(Unit)
    override fun getDoc(collectionPath: String, docId: String): Promise<String?> = Promise.resolve(null as String?)
    override fun getDocs(collectionPath: String): Promise<String> = Promise.resolve("[]")
    override fun findDocIdByField(collectionPath: String, field: String, value: String): Promise<String?> =
        Promise.resolve(null as String?)
    override fun deleteDoc(collectionPath: String, docId: String) = Promise.resolve(Unit)
    override fun batchSet(operationsJson: String) = Promise.resolve(Unit)
    override fun onCollectionSnapshot(
        collectionPath: String,
        onNext: (collectionJson: String) -> Unit,
        onError: (message: String) -> Unit,
    ): () -> Unit = {}
    override fun onDocSnapshot(
        collectionPath: String,
        docId: String,
        onNext: (docJson: String?) -> Unit,
        onError: (message: String) -> Unit,
    ): () -> Unit = {}
}

internal class FakeRemoteConfigPort(
    val values: MutableMap<String, String> = mutableMapOf(),
    var fetchFails: Boolean = false,
) : RemoteConfigPort {
    override fun fetchAndActivate(): Promise<Boolean> =
        if (fetchFails) Promise.reject(Throwable("rc fetch failed")) else Promise.resolve(true)
    override fun getValue(key: String): String? = values[key]
}

internal class FakeAnalyticsPort : AnalyticsPort {
    val events = mutableListOf<Pair<String, String>>()
    override fun logEvent(name: String, paramsJson: String) { events += name to paramsJson }
    override fun screenView(name: String) = Unit
    override fun setUserId(userId: String) = Unit
    override fun setUserProperties(propertiesJson: String) = Unit
}

internal class FakeStringsPort : StringsPort {
    override fun text(resName: String, args: Array<String>): String =
        if (args.isEmpty()) resName else "$resName(${args.joinToString(",")})"
    override fun plural(resName: String, count: Int): String = "$resName#$count"
    override fun formatDateTime(epochMs: Double): String = "dt:${epochMs.toLong()}"
    override fun formatDay(epochMs: Double): String = "day:${epochMs.toLong()}"
}

internal class FakeTemplatesPort : TemplatesPort {
    override fun readTemplatesJson(): Promise<String> = Promise.resolve("[]")
}

internal class RecordingLogger : AppLogger {
    val errors = mutableListOf<String>()
    override fun debug(tag: String, message: String) = Unit
    override fun info(tag: String, message: String) = Unit
    override fun warning(tag: String, message: String) = Unit
    override fun error(tag: String, message: String, throwable: Throwable?) { errors += "$tag: $message" }
}

/** A real (empty) dedicated Worker: the SQLite driver is only constructed, never opened, here. */
internal fun emptyWorker(): Worker =
    Worker(URL.createObjectURL(Blob(arrayOf(""), BlobPropertyBag(type = "application/javascript"))))

internal fun fakeWebPorts(
    auth: AuthPort = FakeAuthPort(),
    remoteConfig: RemoteConfigPort = FakeRemoteConfigPort(),
) = WebPorts(
    worker = emptyWorker(),
    auth = auth,
    firestore = FakeFirestorePort(),
    remoteConfig = remoteConfig,
    analytics = FakeAnalyticsPort(),
    strings = FakeStringsPort(),
    templates = FakeTemplatesPort(),
)
