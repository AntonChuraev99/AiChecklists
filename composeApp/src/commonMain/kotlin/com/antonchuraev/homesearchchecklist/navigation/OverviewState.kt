package com.antonchuraev.homesearchchecklist.navigation

import com.antonchuraev.homesearchchecklist.activation.formatReminderClock
import com.antonchuraev.homesearchchecklist.core.common.api.TelegramLinkKnowledge
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppLanguage
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppThemeMode
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.SyncState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.NotificationPermissionAction
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.UserLimits

/** Everything the Overview tab draws. A null row value means the platform or the build has no such row. */
internal data class OverviewState(
    val sync: OverviewSync?,
    /** Null for a guest. */
    val account: OverviewAccount?,
    val plan: OverviewPlan,
    val morning: OverviewMorning?,
    val widgets: Boolean,
    /** Null while nothing keeps the call's speech speed, see [VoiceSpeedSetting]. */
    val voiceSlower: Boolean?,
    val language: AppLanguage?,
    val theme: AppThemeMode?,
    val dynamicColor: Boolean,
    val telegramConnected: Boolean,
    val isWeb: Boolean,
    val versionName: String,
)

internal data class OverviewAccount(val email: String, val displayName: String?)

internal data class OverviewMorning(val onMinutes: Int?, val chosenMinutes: Int)

/** The line over the title. */
internal enum class OverviewSync { SignedOut, Synced, Syncing, Failed }

/** Null = signed in, but sync has not started: nothing true can be said yet. */
internal fun overviewSync(signedIn: Boolean, sync: SyncState?): OverviewSync? = when {
    !signedIn -> OverviewSync.SignedOut
    sync == SyncState.Idle -> OverviewSync.Synced
    sync == SyncState.Syncing -> OverviewSync.Syncing
    sync is SyncState.Error -> OverviewSync.Failed
    else -> null
}

internal sealed interface OverviewPlan {
    data object Premium : OverviewPlan

    /** [projects] and [reminders] are null while they are being read. */
    data class Free(val projects: PlanUsage?, val reminders: PlanUsage?, val credits: Int) : OverviewPlan
}

internal data class PlanUsage(val used: Int, val limit: Int) {
    override fun toString(): String = "$used/$limit"
}

internal fun overviewPlan(isPremium: Boolean, limits: UserLimits?, activeReminders: Int?, credits: Int): OverviewPlan =
    if (isPremium || limits?.isPremium == true) {
        OverviewPlan.Premium
    } else {
        OverviewPlan.Free(
            projects = limits?.let { PlanUsage(it.currentChecklistCount, it.maxChecklists) },
            reminders = if (limits != null && activeReminders != null) PlanUsage(activeReminders, limits.maxRecurringReminders) else null,
            credits = credits,
        )
    }

internal fun TelegramLinkKnowledge?.isConnected(): Boolean = this is TelegramLinkKnowledge.Linked

// ── Morning summary ──────────────────────────────────────────────────────────

/** The three ready times of the morning summary sheet; the fourth tile holds any other. */
internal val MorningPresets: List<Int> = listOf(7 * 60, 8 * 60, 9 * 60)

/** Index of the tile that stands for [minutes]: a preset, or the last one, "Other". */
internal fun morningTileOf(minutes: Int): Int = MorningPresets.indexOf(minutes).takeIf { it >= 0 } ?: MorningPresets.size

/** `480` as `08:00`, like every other time in the app. */
internal fun morningClock(minutes: Int): String = formatReminderClock(minutes / 60, minutes % 60)

/** What turning the summary on at a time takes right now. */
internal enum class MorningTurnOn { Save, AskPermission, OpenSettings }

internal fun morningTurnOn(permission: NotificationPermissionAction): MorningTurnOn = when (permission) {
    NotificationPermissionAction.AlreadyEnabled -> MorningTurnOn.Save
    NotificationPermissionAction.SystemDialog -> MorningTurnOn.AskPermission
    NotificationPermissionAction.Settings -> MorningTurnOn.OpenSettings
}

/** Why the sheet shows a line under the tiles. */
internal enum class MorningProblem { NotificationsOff, SaveFailed }

/** A summary that is on but cannot be shown says so, even when this visit asked for nothing. */
internal fun morningProblem(raised: MorningProblem?, isOn: Boolean, notificationsOn: Boolean): MorningProblem? =
    raised ?: MorningProblem.NotificationsOff.takeIf { isOn && !notificationsOn }
