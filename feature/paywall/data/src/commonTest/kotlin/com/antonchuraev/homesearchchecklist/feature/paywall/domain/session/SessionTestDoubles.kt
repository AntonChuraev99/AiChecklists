package com.antonchuraev.homesearchchecklist.feature.paywall.domain.session

import com.antonchuraev.homesearchchecklist.core.auth.api.GoogleAuthRepository
import com.antonchuraev.homesearchchecklist.core.auth.api.GoogleAuthState
import com.antonchuraev.homesearchchecklist.core.auth.api.GoogleUser
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.AppResult
import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.RemoteConfigProvider
import com.antonchuraev.homesearchchecklist.feature.checklist.data.sync.ChecklistSyncData
import com.antonchuraev.homesearchchecklist.feature.checklist.data.sync.FirestoreSyncDataSource
import com.antonchuraev.homesearchchecklist.feature.checklist.data.sync.GalleryTemplateSyncData
import com.antonchuraev.homesearchchecklist.feature.checklist.data.sync.UserDocSyncData
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.SyncRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.SyncState
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.gate.CountingChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.LoginResult
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.PaywallOffering
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.PurchaseResult
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.RestoreResult
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.SubscriptionStatus
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.repository.PaywallRepository
import com.antonchuraev.homesearchchecklist.feature.user.domain.model.RegistrationData
import com.antonchuraev.homesearchchecklist.feature.user.domain.model.UserData
import com.antonchuraev.homesearchchecklist.feature.user.domain.repository.LinkGoogleAccountResult
import com.antonchuraev.homesearchchecklist.feature.user.domain.repository.UserDataRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onStart

/** One ordered journal shared by every double of a test, so step ORDER is assertable across them. */
internal class CallJournal {
    val calls = mutableListOf<String>()
    fun record(call: String) {
        calls += call
    }
}

internal class SessionUserDataRepository(
    private val journal: CallJournal,
    initial: UserData = UserData(),
) : UserDataRepository {
    val flow = MutableStateFlow(initial)

    /** Next ensureUserRegistered() answer; null → a network failure. */
    var registration: RegistrationData? = null
    var syncFailure: Throwable? = null
    var syncThrows: Throwable? = null
    var linkResult: Result<LinkGoogleAccountResult> = Result.success(linkSuccess())
    var linkThrows: Throwable? = null
    var paywallLinked = false
    val linkCalls = mutableListOf<Pair<String, String>>()
    val creditUpdates = mutableListOf<Pair<Int, Boolean>>()
    /** When set, a successful link writes the Google fields the way the real repository does. */
    var linkPersists = false

    override fun getUserDataFlow(): StateFlow<UserData> = flow
    override suspend fun getUserData(): UserData {
        journal.record("getUserData")
        return flow.value
    }
    override suspend fun update(userData: UserData) {
        flow.value = userData
    }

    override suspend fun ensureUserRegistered(): Result<RegistrationData> {
        journal.record("ensureUserRegistered")
        val data = registration ?: return Result.failure(IllegalStateException("network down"))
        flow.value = data.userData
        // A second call finds the user registered — exactly what the real repository answers.
        registration = RegistrationData(data.userData, isNewUser = false)
        return Result.success(data)
    }

    override suspend fun syncWithServer(): Result<RegistrationData> {
        journal.record("syncWithServer")
        syncThrows?.let { throw it }
        syncFailure?.let { return Result.failure(it) }
        return Result.success(RegistrationData(flow.value, isNewUser = false))
    }

    override suspend fun isPaywallLinked(): Boolean = paywallLinked
    override suspend fun setPaywallLinked(linked: Boolean) {
        paywallLinked = linked
    }
    override suspend fun restoreCreditsAfterPurchase(): Result<Int> = Result.success(0)
    override suspend fun getFirstLaunchAtMillis(): Long = 0L

    override suspend fun linkGoogleAccount(idToken: String, platform: String): Result<LinkGoogleAccountResult> {
        journal.record("linkGoogleAccount")
        linkCalls += idToken to platform
        linkThrows?.let { throw it }
        if (linkPersists) {
            linkResult.onSuccess { flow.value = flow.value.copy(isGoogleLinked = true, googleEmail = it.googleEmail) }
        }
        return linkResult
    }

    override suspend fun clearGoogleAccountData() {
        journal.record("clearGoogleAccountData")
        flow.value = flow.value.copy(isGoogleLinked = false, googleEmail = null, googleDisplayName = null)
    }

    override suspend fun updateCachedCredits(aiCredits: Int, isPremium: Boolean) {
        creditUpdates += aiCredits to isPremium
        flow.value = flow.value.copy(aiCredits = aiCredits, isPremium = isPremium)
    }

    override suspend fun convergeUserIdToCanonical(canonicalUserId: String) {
        journal.record("converge:$canonicalUserId")
        flow.value = flow.value.copy(userId = canonicalUserId)
    }
}

internal fun linkSuccess(email: String = "u@gmail.com") = LinkGoogleAccountResult(
    googleEmail = email,
    aiCredits = 100,
    isPremium = false,
    bonusCreditsGranted = 100,
    isExistingAccount = false,
)

internal class SessionPaywallRepository(
    private val journal: CallJournal,
    status: SubscriptionStatus = SubscriptionStatus.FREE,
) : PaywallRepository {
    val status = MutableStateFlow(status)
    var configured = true
    var loginResult: Result<LoginResult> = Result.success(LoginResult(SubscriptionStatus.FREE, isNewCustomer = false))
    var loginThrows: Throwable? = null
    val logInIds = mutableListOf<String>()

    override val subscriptionStatus: Flow<SubscriptionStatus> = this.status
    override suspend fun getOfferings(offeringId: String): Result<PaywallOffering?> = Result.success(null)
    override suspend fun purchase(packageId: String): PurchaseResult = PurchaseResult.Cancelled
    override suspend fun restorePurchases(): RestoreResult = RestoreResult.NoActiveSubscription
    override suspend fun refreshSubscriptionStatus() {}
    override fun isConfigured(): Boolean = configured
    override suspend fun logIn(appUserId: String): Result<LoginResult> {
        journal.record("logIn:$appUserId")
        logInIds += appUserId
        loginThrows?.let { throw it }
        return loginResult
    }
    override suspend fun logOut(): Result<SubscriptionStatus> = Result.success(SubscriptionStatus.FREE)
}

/** Remote Config whose fetch outcome is scripted per attempt. */
internal class ScriptedRemoteConfig(
    private val journal: CallJournal,
    private val outcomes: List<Boolean> = listOf(true),
    private val error: Throwable? = null,
) : RemoteConfigProvider {
    var attempts = 0
    override suspend fun fetchAndActivate(): Boolean {
        journal.record("fetchAndActivate")
        val ok = outcomes.getOrElse(attempts) { outcomes.last() }
        attempts++
        return ok
    }
    override fun lastFetchError(): Throwable? = error
    override fun getBoolean(key: String, defaultValue: Boolean): Boolean = defaultValue
    override fun getString(key: String, defaultValue: String): String = defaultValue
    override fun getLong(key: String, defaultValue: Long): Long = defaultValue
}

internal class SessionAuthRepository(private val journal: CallJournal) : GoogleAuthRepository {
    val state = MutableStateFlow<GoogleAuthState>(GoogleAuthState.NotAuthenticated)
    var signInResult: Result<GoogleUser> = Result.success(GoogleUser("uid-1", "u@gmail.com", "U"))
    var idToken: String? = "id-token"
    var signOutThrows: Throwable? = null
    /** When set, signInWithGoogle() suspends on this until completed. */
    var signInGate: kotlinx.coroutines.CompletableDeferred<Unit>? = null

    override val authState: StateFlow<GoogleAuthState> = state
    override suspend fun signInWithGoogle(): Result<GoogleUser> {
        journal.record("signInWithGoogle")
        signInGate?.await()
        return signInResult
    }
    override suspend fun signOut() {
        journal.record("signOut")
        signOutThrows?.let { throw it }
        state.value = GoogleAuthState.NotAuthenticated
    }
    override suspend fun getIdToken(): String? {
        journal.record("getIdToken")
        return idToken
    }
    override suspend fun restoreSession() {
        journal.record("restoreSession")
    }
}

internal class SessionSyncRepository(private val journal: CallJournal) : SyncRepository {
    var pushError: Exception? = null
    var pushCount = 0
    override val syncState: StateFlow<SyncState> = MutableStateFlow(SyncState.Disabled)
    override fun observeCloudChecklistIds(): Flow<AppResult<List<String>>> = emptyFlow()
    override fun observeCloudChecklist(cloudId: String): Flow<AppResult<Checklist>> = emptyFlow()
    override suspend fun pushPendingChanges(): AppResult<Unit> {
        pushCount++
        journal.record("push")
        return pushError?.let { AppResult.Error(it) } ?: AppResult.Success(Unit)
    }
    override suspend fun initialUpload(): AppResult<Unit> = AppResult.Success(Unit)
    override suspend fun pullAndMerge(): AppResult<Unit> = AppResult.Success(Unit)
    override suspend fun startListening() {}
    override suspend fun stopListening() {
        journal.record("stopListening")
    }
}

/** Checklist repository whose list stream is driven by the test. */
internal class StreamChecklistRepository(
    val stream: Flow<List<Checklist>>,
) : ChecklistRepository by CountingChecklistRepository() {
    override val checklists: Flow<List<Checklist>> get() = stream
}

internal class SessionFirestore(private val journal: CallJournal) : FirestoreSyncDataSource {
    val userDocs = mutableMapOf<String, MutableSharedFlow<AppResult<UserDocSyncData?>>>()
    val activeUserDocListeners = mutableListOf<String>()
    var canonicalByGoogleUid: Map<String, AppResult<String?>> = emptyMap()

    fun userDoc(userId: String): MutableSharedFlow<AppResult<UserDocSyncData?>> =
        userDocs.getOrPut(userId) { MutableSharedFlow(extraBufferCapacity = 8) }

    override fun observeUserDoc(userId: String): Flow<AppResult<UserDocSyncData?>> = userDoc(userId)
        .onStart {
            journal.record("observeUserDoc:$userId")
            activeUserDocListeners += userId
        }
        .onCompletion { activeUserDocListeners -= userId }

    override suspend fun findUserIdByGoogleUid(googleUid: String): AppResult<String?> {
        journal.record("findUserIdByGoogleUid:$googleUid")
        return canonicalByGoogleUid[googleUid] ?: AppResult.Success(null)
    }

    override fun observeChecklistIds(userId: String): Flow<AppResult<List<String>>> = emptyFlow()
    override fun observeChecklist(userId: String, cloudId: String): Flow<AppResult<ChecklistSyncData>> = emptyFlow()
    override suspend fun uploadChecklist(userId: String, data: ChecklistSyncData): AppResult<Unit> = AppResult.Success(Unit)
    override suspend fun deleteChecklist(userId: String, cloudId: String): AppResult<Unit> = AppResult.Success(Unit)
    override suspend fun uploadBatch(userId: String, checklists: List<ChecklistSyncData>): AppResult<Unit> =
        AppResult.Success(Unit)
    override suspend fun fetchAllChecklists(userId: String): AppResult<List<ChecklistSyncData>> = AppResult.Success(emptyList())
    override suspend fun fetchGalleryTemplate(slug: String): AppResult<GalleryTemplateSyncData?> = AppResult.Success(null)
}

internal class RecordingTracker : AnalyticsTracker {
    val events = mutableListOf<Pair<String, Map<String, Any>>>()
    val userIds = mutableListOf<String>()
    override fun setUserId(userId: String) {
        userIds += userId
    }
    override fun setUserProperties(properties: Map<String, Any>) {}
    override fun screenView(name: String) {}
    override fun event(name: String, params: Map<String, Any>) {
        events += name to params
    }
}

internal class RecordingLogger : AppLogger {
    val errors = mutableListOf<Pair<String, Throwable?>>()
    val warnings = mutableListOf<String>()
    override fun debug(tag: String, message: String) {}
    override fun info(tag: String, message: String) {}
    override fun warning(tag: String, message: String) {
        warnings += message
    }
    override fun error(tag: String, message: String, throwable: Throwable?) {
        errors += message to throwable
    }
}
