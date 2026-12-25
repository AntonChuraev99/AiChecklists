package com.antonchuraev.homesearchchecklist.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.TelegramLinkKnowledge
import com.antonchuraev.homesearchchecklist.core.common.api.TelegramReminderLink
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppDatastore
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppLanguage
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppThemeMode
import com.antonchuraev.homesearchchecklist.core.datastore.api.LanguageRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.MorningSummaryRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.ThemeRepository
import com.antonchuraev.homesearchchecklist.desingsystem.theme.supportsDynamicColor
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.countRemindersUnderFreeLimit
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.SyncRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.SyncState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskWidgetPinner
import com.antonchuraev.homesearchchecklist.feature.onboarding.isWidgetSupported
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.UserLimits
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.premium.CreditsBadgeProvider
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.usecase.GetUserLimitsUseCase
import com.antonchuraev.homesearchchecklist.feature.user.data.device.getPlatformName
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import org.koin.compose.currentKoinScope
import org.koin.core.Koin

private const val TAG = "Overview"

/**
 * The call's speech speed kept between calls. Bound only together with the call that reads it: the
 * Overview row is hidden without a binding, because a setting that nothing obeys is a lie.
 */
class VoiceSpeedSetting(private val store: AppDatastore) {
    val slower: Flow<Boolean> = store.observeBoolean(KEY, defaultValue = false)
    suspend fun setSlower(value: Boolean) = store.saveBoolean(KEY, value)

    private companion object {
        const val KEY = "voice_call_slower_speech"
    }
}

/**
 * What the Overview tab reads. Everything but the credits is optional: a missing binding hides a row or
 * leaves a number blank, the tab itself always opens.
 */
internal class OverviewSources(koin: Koin) {
    private val logger: AppLogger = koin.get()
    private val badges: CreditsBadgeProvider = koin.get()
    private val lists: ChecklistRepository? = koin.getOrNull()

    val morning: MorningSummaryRepository? = koin.getOrNull<MorningSummaryRepository>()?.takeIf { it.isSupported }
    val pinner: DeskWidgetPinner? = koin.getOrNull<DeskWidgetPinner>()?.takeIf { isWidgetSupported() }
    val voiceSpeed: VoiceSpeedSetting? = koin.getOrNull()

    val firstBadge = badges.currentBadge()
    val badge = badges.badge().logged("credits")
    val limits: Flow<UserLimits> = koin.getOrNull<GetUserLimitsUseCase>()?.invoke().logged("limits")

    /** The number the reminder limit is checked against. Any change of a task touches its list, so it is read again. */
    val activeReminders: Flow<Int> = lists?.checklists?.map { lists.countRemindersUnderFreeLimit() }.logged("reminders")
    val sync: Flow<SyncState> = koin.getOrNull<SyncRepository>()?.syncState.logged("sync state")
    val telegram: Flow<TelegramLinkKnowledge> = koin.getOrNull<TelegramReminderLink>()?.telegramLink.logged("telegram link")
    val language: Flow<AppLanguage> = koin.getOrNull<LanguageRepository>()?.language.logged("language")

    private val themes: ThemeRepository? = koin.getOrNull()
    val theme: Flow<AppThemeMode> = themes?.themeMode.logged("theme")
    val dynamicColor: Flow<Boolean> = themes?.dynamicColor.logged("dynamic colour")

    val morningState: Flow<OverviewMorning> = morning
        ?.let { combine(it.timeMinutes, it.chosenTimeMinutes, ::OverviewMorning) }
        .logged("morning summary")
    val voiceSlower: Flow<Boolean> = voiceSpeed?.slower.logged("voice speed")

    private fun <T> Flow<T>?.logged(what: String): Flow<T> =
        (this ?: emptyFlow()).catch { e -> logger.error(TAG, "reading $what failed: ${e.message}", e) }
}

@Composable
internal fun rememberOverviewSources(): OverviewSources {
    val koin = currentKoinScope().getKoin()
    return remember(koin) { OverviewSources(koin) }
}

@Composable
internal fun rememberOverviewState(
    sources: OverviewSources,
    isGoogleLinked: Boolean,
    googleEmail: String?,
    googleDisplayName: String?,
    versionName: String,
): OverviewState {
    val badge by sources.badge.collectAsStateWithLifecycle(sources.firstBadge)
    val limits by sources.limits.latest()
    val reminders by sources.activeReminders.latest()
    val sync by sources.sync.latest()
    val telegram by sources.telegram.latest()
    val language by sources.language.latest()
    val theme by sources.theme.latest()
    val dynamicColor by sources.dynamicColor.latest()
    val morning by sources.morningState.latest()
    val voiceSlower by sources.voiceSlower.latest()

    return OverviewState(
        sync = overviewSync(isGoogleLinked, sync),
        account = if (isGoogleLinked) OverviewAccount(googleEmail.orEmpty(), googleDisplayName) else null,
        plan = overviewPlan(badge.isPremium, limits, reminders, badge.credits),
        morning = morning,
        widgets = sources.pinner != null,
        voiceSlower = voiceSlower,
        language = language,
        theme = theme,
        dynamicColor = dynamicColor == true && supportsDynamicColor(),
        telegramConnected = telegram.isConnected(),
        isWeb = remember { getPlatformName() } == "web",
        versionName = versionName,
    )
}

@Composable
private fun <T> Flow<T>.latest(): State<T?> = collectAsStateWithLifecycle(initialValue = null)
