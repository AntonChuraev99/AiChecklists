package com.antonchuraev.homesearchchecklist.feature.paywall.domain.gate

import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.RemoteConfigProvider
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Attachment
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.TodayReminderInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.LoginResult
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.PaywallOffering
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.PurchaseResult
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.RestoreResult
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.SubscriptionStatus
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.repository.PaywallRepository
import com.antonchuraev.homesearchchecklist.feature.user.domain.model.RegistrationData
import com.antonchuraev.homesearchchecklist.feature.user.domain.model.UserData
import com.antonchuraev.homesearchchecklist.feature.user.domain.repository.UserDataRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Remote Config that serves exactly the values given and nothing else.
 *
 * Unlike a "return the caller's default" fake, a key missing from [values] makes the test fail: a
 * limit test that passes on the caller's own default passes just as happily against a number
 * compiled into the client, which is the defect these tests exist for.
 */
internal class ServedRemoteConfig(private val values: Map<String, Long>) : RemoteConfigProvider {
    val reads = mutableListOf<String>()
    override suspend fun fetchAndActivate(): Boolean = true
    override fun getBoolean(key: String, defaultValue: Boolean): Boolean = defaultValue
    override fun getString(key: String, defaultValue: String): String = defaultValue
    override fun getLong(key: String, defaultValue: Long): Long {
        reads += key
        return values[key] ?: error("RC key '$key' is not served by this test")
    }
}

/**
 * [ChecklistRepository] exposing only the counts the limit gates read. Everything else throws, so a
 * gate that starts depending on another call fails loudly instead of reading a fake default.
 */
internal class CountingChecklistRepository(
    checklists: List<Checklist> = emptyList(),
    weeklyCount: Int = 0,
    var activeReminders: Int = 0,
    var activeRepeatSchedules: Int = 0,
) : ChecklistRepository {
    var activeReminderReads: Int = 0
        private set

    override val checklists: Flow<List<Checklist>> = MutableStateFlow(checklists)
    override val weeklyChecklistCount: Flow<Int> = MutableStateFlow(weeklyCount)

    override suspend fun countActiveReminders(): Int {
        activeReminderReads++
        return activeReminders
    }

    override suspend fun updateFill(fill: ChecklistFill) = unsupported("updateFill")
    override suspend fun updateChecklistTemplate(checklist: Checklist) = unsupported("updateChecklistTemplate")
    override suspend fun deleteCompletedItems(checklistId: Long): Int = unsupported("deleteCompletedItems")
    override suspend fun addChecklist(checklist: Checklist): Long = unsupported("addChecklist")
    override suspend fun getDefaultFillOneShot(checklistId: Long): ChecklistFill? = unsupported("getDefaultFillOneShot")
    override suspend fun getChecklistById(id: Long): Checklist? = unsupported("getChecklistById")
    override fun observeChecklistById(id: Long): Flow<Checklist?> = unsupported("observeChecklistById")
    override suspend fun getFillById(id: Long): ChecklistFill? = unsupported("getFillById")
    override fun getFillsByChecklistId(checklistId: Long): Flow<List<ChecklistFill>> = unsupported("getFillsByChecklistId")
    override fun getDefaultFillByChecklistId(checklistId: Long): Flow<ChecklistFill?> = unsupported("getDefaultFillByChecklistId")
    override fun getAdditionalFillsByChecklistId(checklistId: Long): Flow<List<ChecklistFill>> =
        unsupported("getAdditionalFillsByChecklistId")
    override suspend fun getRemindersInRange(fromMs: Long, toMs: Long): List<TodayReminderInfo> =
        unsupported("getRemindersInRange")
    override fun observeRemindersInRange(fromMs: Long, toMs: Long): Flow<List<TodayReminderInfo>> =
        unsupported("observeRemindersInRange")
    override suspend fun updateChecklist(checklist: Checklist) = unsupported("updateChecklist")
    override suspend fun deleteChecklist(checklist: Checklist) = unsupported("deleteChecklist")
    override suspend fun reorderChecklists(orderedIds: List<Long>) = unsupported("reorderChecklists")
    override suspend fun setSeparateCompleted(checklistId: Long, value: Boolean) = unsupported("setSeparateCompleted")
    override suspend fun setAutoDeleteCompleted(checklistId: Long, value: Boolean) = unsupported("setAutoDeleteCompleted")
    override suspend fun setFoldersEnabled(checklistId: Long, value: Boolean) = unsupported("setFoldersEnabled")
    override suspend fun setReminder(checklistId: Long, reminderAt: Long?) = unsupported("setReminder")
    override suspend fun getActiveReminders() = unsupported("getActiveReminders")
    override suspend fun getAllItemRemindersForRescheduling() = unsupported("getAllItemRemindersForRescheduling")
    override suspend fun setRepeatSchedule(
        checklistId: Long,
        rule: ReminderRepeatRule,
        timeOfDayMinutes: Int,
        firstTriggerAt: Long,
    ) = unsupported("setRepeatSchedule")
    override suspend fun advanceRepeatSchedule(checklistId: Long, nextAt: Long?, newCount: Int) =
        unsupported("advanceRepeatSchedule")
    override suspend fun clearRepeatSchedule(checklistId: Long) = unsupported("clearRepeatSchedule")
    override suspend fun resetDefaultFillChecks(checklistId: Long) = unsupported("resetDefaultFillChecks")
    // Repeats of whole lists share the reminder limit (countRemindersUnderFreeLimit).
    override suspend fun countActiveRepeatSchedules(): Int = activeRepeatSchedules
    override suspend fun getActiveRepeatSchedules() = unsupported("getActiveRepeatSchedules")
    override suspend fun getPastDueRepeatSchedules(nowMillis: Long) = unsupported("getPastDueRepeatSchedules")
    override suspend fun getTotalAdditionalFillCount(): Int = unsupported("getTotalAdditionalFillCount")
    override suspend fun getWeeklyChecklistCount(): Int = unsupported("getWeeklyChecklistCount")
    override suspend fun togglePriority(fillId: Long, itemId: String): Result<Unit> = unsupported("togglePriority")
    override suspend fun addAttachment(fillId: Long, itemId: String, attachment: Attachment) = unsupported("addAttachment")
    override suspend fun removeAttachment(fillId: Long, itemId: String, attachmentId: String) =
        unsupported("removeAttachment")
    override suspend fun getFillCountByChecklistId(checklistId: Long): Int = unsupported("getFillCountByChecklistId")
    override suspend fun addFill(fill: ChecklistFill): Long = unsupported("addFill")
    override suspend fun deleteFill(fill: ChecklistFill) = unsupported("deleteFill")
    override suspend fun reorderItems(fill: ChecklistFill, checklist: Checklist) = unsupported("reorderItems")

    private fun unsupported(name: String): Nothing =
        throw UnsupportedOperationException("CountingChecklistRepository.$name is not read by the limit gates")
}

internal class StaticPaywallRepository(status: SubscriptionStatus) : PaywallRepository {
    override val subscriptionStatus: Flow<SubscriptionStatus> = MutableStateFlow(status)
    override suspend fun getOfferings(offeringId: String): Result<PaywallOffering?> = Result.success(null)
    override suspend fun purchase(packageId: String): PurchaseResult = PurchaseResult.Cancelled
    override suspend fun restorePurchases(): RestoreResult = RestoreResult.NoActiveSubscription
    override suspend fun refreshSubscriptionStatus() {}
    override fun isConfigured(): Boolean = true
    override suspend fun logIn(appUserId: String): Result<LoginResult> = Result.failure(UnsupportedOperationException())
    override suspend fun logOut(): Result<SubscriptionStatus> = Result.success(SubscriptionStatus.FREE)
}

internal class StaticUserDataRepository(firestorePremium: Boolean) : UserDataRepository {
    private val flow = MutableStateFlow(UserData(aiCredits = 0, isPremium = firestorePremium))
    override fun getUserDataFlow(): StateFlow<UserData> = flow
    override suspend fun getUserData(): UserData = flow.value
    override suspend fun update(userData: UserData) { flow.value = userData }
    override suspend fun ensureUserRegistered(): Result<RegistrationData> = Result.failure(UnsupportedOperationException())
    override suspend fun syncWithServer(): Result<RegistrationData> = Result.failure(UnsupportedOperationException())
    override suspend fun isPaywallLinked(): Boolean = false
    override suspend fun setPaywallLinked(linked: Boolean) {}
    override suspend fun restoreCreditsAfterPurchase(): Result<Int> = Result.success(0)
    override suspend fun getFirstLaunchAtMillis(): Long = 0
}

/** `n` plain checklists plus, optionally, the v2 system Inbox (which no free-tier count may include). */
internal fun checklists(n: Int, withInbox: Boolean = false): List<Checklist> =
    (1..n).map { Checklist(id = it.toLong(), name = "List $it", items = emptyList()) } +
        if (withInbox) listOf(Checklist(id = 999L, name = "Inbox", items = emptyList(), isInbox = true)) else emptyList()
