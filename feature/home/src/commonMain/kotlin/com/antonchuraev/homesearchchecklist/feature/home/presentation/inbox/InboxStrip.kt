package com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.carry_over_choose
import aichecklists.core.designsystem.generated.resources.carry_over_hide
import aichecklists.core.designsystem.generated.resources.carry_over_strip
import aichecklists.core.designsystem.generated.resources.carry_over_strip_action
import aichecklists.core.designsystem.generated.resources.notif_banner_body
import aichecklists.core.designsystem.generated.resources.notif_banner_body_reminder
import aichecklists.core.designsystem.generated.resources.notif_banner_cta
import aichecklists.core.designsystem.generated.resources.notif_banner_dismiss
import aichecklists.core.designsystem.generated.resources.notif_banner_title
import aichecklists.core.designsystem.generated.resources.notif_banner_title_reminder
import aichecklists.core.designsystem.generated.resources.notif_cta_settings
import aichecklists.core.designsystem.generated.resources.notif_strip_cannot_remind
import aichecklists.core.designsystem.generated.resources.remind_ask_body
import aichecklists.core.designsystem.generated.resources.remind_ask_date
import aichecklists.core.designsystem.generated.resources.remind_ask_not_now
import aichecklists.core.designsystem.generated.resources.remind_ask_strip_action
import aichecklists.core.designsystem.generated.resources.remind_ask_today
import aichecklists.core.designsystem.generated.resources.remind_ask_tomorrow
import aichecklists.core.designsystem.generated.resources.remind_ask_yes
import aichecklists.core.designsystem.generated.resources.remind_denied_add_widget
import aichecklists.core.designsystem.generated.resources.remind_denied_body
import aichecklists.core.designsystem.generated.resources.remind_strip_date
import aichecklists.core.designsystem.generated.resources.remind_strip_tomorrow
import aichecklists.core.designsystem.generated.resources.settings_title
import aichecklists.core.designsystem.generated.resources.strip_details
import aichecklists.core.designsystem.generated.resources.telegram_connect_cta
import aichecklists.core.designsystem.generated.resources.telegram_promo_body
import aichecklists.core.designsystem.generated.resources.telegram_promo_cta_short
import aichecklists.core.designsystem.generated.resources.telegram_promo_dismiss_cd
import aichecklists.core.designsystem.generated.resources.telegram_promo_title
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButton
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButtonText
import com.antonchuraev.homesearchchecklist.desingsystem.components.TelegramLogo
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiCloud
import com.antonchuraev.homesearchchecklist.desingsystem.containers.AdaptiveSheetOrDialog
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppMotion
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.antonchuraev.homesearchchecklist.feature.home.presentation.components.HintStrip
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.deskShortDate
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.NotificationsBannerUi
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.TodayViewModel
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** What the one strip above a page's list says. */
internal sealed interface InboxStrip {
    /** Something is broken: a reminder will not ring. */
    data class NotificationsOff(val banner: NotificationsBannerUi) : InboxStrip

    data class LeftFromYesterday(val count: Int) : InboxStrip

    /** "Buy a gift, 20:00 [Remind me]", about the task that has just got its time. */
    data class OfferToRemind(val ask: ReminderAsk) : InboxStrip

    data object Telegram : InboxStrip
}

/**
 * The strip of one page: the first of notifications off, left from yesterday, offer to remind, Telegram;
 * null = none (SPEC lighter-screens-2026-12-25, "Morning").
 *
 * [reminderAsk] exists only while notifications are off and can still be allowed in place, so it is the
 * notifications strip in better words, about a real task: it takes that strip's turn, not a later one.
 *
 * @param questionOnScreen the capture's own question ("When should I remind you?") stands above the plate:
 *   the screen asks one thing at a time, so no strip.
 * @param timedTask an open task has a time. Until one does there is nothing to remind about, so notifications
 *   that are off are no news: an empty list or a list without dates stays quiet.
 * @param inboxPage yesterday's tasks and Telegram are the Inbox's business; a project page has neither.
 */
internal fun inboxStrip(
    questionOnScreen: Boolean,
    inboxPage: Boolean,
    banner: NotificationsBannerUi?,
    timedTask: Boolean,
    reminderAsk: ReminderAsk?,
    carryOverCount: Int,
    telegram: Boolean,
): InboxStrip? = when {
    questionOnScreen -> null
    timedTask && banner?.settingsRequired == true -> InboxStrip.NotificationsOff(banner)
    reminderAsk != null -> InboxStrip.OfferToRemind(reminderAsk)
    timedTask && banner != null -> InboxStrip.NotificationsOff(banner)
    inboxPage && carryOverCount > 0 -> InboxStrip.LeftFromYesterday(carryOverCount)
    inboxPage && telegram -> InboxStrip.Telegram
    else -> null
}

/** What the strips can do. The two permission requests are launched by the screen, on the tap itself. */
@Immutable
internal data class InboxStripActions(
    val onAllowNotifications: () -> Unit,
    val onHideNotifications: () -> Unit,
    val onRemind: () -> Unit,
    val onDoNotRemind: () -> Unit,
    val onMoveToToday: () -> Unit,
    val onChooseCarried: () -> Unit,
    val onHideCarried: () -> Unit,
    val onConnectTelegram: () -> Unit,
    val onHideTelegram: () -> Unit,
    /** The rest of the strip on screen; the carried tasks have a chooser of their own instead. */
    val onDetails: () -> Unit,
    /** Null = no launcher widgets here. */
    val onAddWidget: (() -> Unit)? = null,
)

/**
 * [strip] with its way in and out. Visible on the first frame = already there, no pop-in; the last strip
 * keeps its words while it leaves.
 */
@Composable
internal fun AnimatedInboxStrip(strip: InboxStrip?, nowMillis: Long, actions: InboxStripActions, modifier: Modifier = Modifier) {
    val visibleState = remember { MutableTransitionState(initialState = strip != null) }
    visibleState.targetState = strip != null
    var last by remember { mutableStateOf(strip) }
    if (strip != null) last = strip

    val reduced = LocalReducedMotion.current
    AnimatedVisibility(
        visibleState = visibleState,
        modifier = modifier,
        enter = if (reduced) {
            EnterTransition.None
        } else {
            fadeIn(AppMotion.effectsDefaultTween()) + expandVertically(AppMotion.spatialFastTween())
        },
        exit = if (reduced) {
            ExitTransition.None
        } else {
            fadeOut(AppMotion.effectsDefaultTween()) + shrinkVertically(AppMotion.spatialDefaultTween())
        },
    ) {
        last?.let { InboxStripView(it, nowMillis, actions) }
    }
}

@Composable
internal fun InboxStripView(strip: InboxStrip, nowMillis: Long, actions: InboxStripActions, modifier: Modifier = Modifier) {
    when (strip) {
        is InboxStrip.NotificationsOff -> HintStrip(
            // One line; the reason has its room in the sheet.
            text = stringResource(Res.string.notif_strip_cannot_remind),
            // One word beside the sentence; the sheet has room for "Open settings".
            action = stringResource(if (strip.banner.settingsRequired) Res.string.settings_title else strip.banner.cta()),
            onAction = actions.onAllowNotifications,
            onDetails = actions.onDetails,
            detailsLabel = stringResource(Res.string.strip_details),
            onHide = actions.onHideNotifications,
            hideLabel = stringResource(Res.string.notif_banner_dismiss),
            modifier = modifier,
        )
        is InboxStrip.LeftFromYesterday -> HintStrip(
            text = pluralStringResource(Res.plurals.carry_over_strip, strip.count, strip.count),
            action = stringResource(Res.string.carry_over_strip_action),
            onAction = actions.onMoveToToday,
            onDetails = actions.onChooseCarried,
            detailsLabel = stringResource(Res.string.carry_over_choose),
            onHide = actions.onHideCarried,
            hideLabel = stringResource(Res.string.carry_over_hide),
            modifier = modifier,
        )
        is InboxStrip.OfferToRemind -> HintStrip(
            text = strip.ask.title,
            tail = ", " + remindWhen(strip.ask.dueAt, nowMillis),
            action = stringResource(Res.string.remind_ask_strip_action),
            onAction = actions.onRemind,
            onDetails = actions.onDetails,
            detailsLabel = stringResource(Res.string.strip_details),
            onHide = actions.onDoNotRemind,
            hideLabel = stringResource(Res.string.remind_ask_not_now),
            modifier = modifier,
        )
        InboxStrip.Telegram -> HintStrip(
            text = stringResource(Res.string.telegram_promo_title),
            action = stringResource(Res.string.telegram_promo_cta_short),
            onAction = actions.onConnectTelegram,
            onDetails = actions.onDetails,
            detailsLabel = stringResource(Res.string.strip_details),
            onHide = actions.onHideTelegram,
            hideLabel = stringResource(Res.string.telegram_promo_dismiss_cd),
            modifier = modifier.testTag("inbox_telegram_promo"),
            // The bot is someone else's app: its own mark says so faster than the sentence.
            art = { Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) { TelegramLogo(size = 32.dp) } },
        )
    }
}

/** The rest of a strip: why it matters, the same button, the other answers. */
@Composable
internal fun InboxStripSheet(strip: InboxStrip, nowMillis: Long, actions: InboxStripActions, onDismiss: () -> Unit) {
    AdaptiveSheetOrDialog(onDismiss = onDismiss) { InboxStripSheetContent(strip, nowMillis, actions, onDismiss) }
}

@Composable
internal fun InboxStripSheetContent(strip: InboxStrip, nowMillis: Long, actions: InboxStripActions, onDismiss: () -> Unit) {
    // Closed first: a system dialog or another screen may come up over it.
    fun then(action: () -> Unit): () -> Unit = { onDismiss(); action() }
    when (strip) {
        is InboxStrip.NotificationsOff -> StripDetails(
            title = stringResource(strip.banner.title()),
            body = stringResource(strip.banner.body()),
            primary = stringResource(strip.banner.cta()) to then(actions.onAllowNotifications),
            other = actions.onAddWidget?.takeIf { strip.banner.settingsRequired }
                ?.let { stringResource(Res.string.remind_denied_add_widget) to then(it) },
            hide = stringResource(Res.string.notif_banner_dismiss) to then(actions.onHideNotifications),
        )
        is InboxStrip.OfferToRemind -> StripDetails(
            title = remindQuestion(strip.ask.dueAt, nowMillis),
            about = strip.ask.title,
            body = stringResource(Res.string.remind_ask_body),
            primary = stringResource(Res.string.remind_ask_yes) to then(actions.onRemind),
            hide = stringResource(Res.string.remind_ask_not_now) to then(actions.onDoNotRemind),
        )
        InboxStrip.Telegram -> StripDetails(
            title = stringResource(Res.string.telegram_promo_title),
            body = stringResource(Res.string.telegram_promo_body),
            primary = stringResource(Res.string.telegram_connect_cta) to then(actions.onConnectTelegram),
            hide = stringResource(Res.string.telegram_promo_dismiss_cd) to then(actions.onHideTelegram),
            art = { TelegramLogo(size = 48.dp) },
        )
        // Its details are the chooser, [CarryOverSheet].
        is InboxStrip.LeftFromYesterday -> Unit
    }
}

@Composable
private fun StripDetails(
    title: String,
    body: String,
    primary: Pair<String, () -> Unit>,
    hide: Pair<String, () -> Unit>,
    other: Pair<String, () -> Unit>? = null,
    about: String? = null,
    art: @Composable () -> Unit = { GistiCloud(width = 72.dp) },
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = AppDimens.SpacingXl)
            .padding(top = AppDimens.SpacingSm, bottom = AppDimens.SpacingSm),
    ) {
        art()
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(top = AppDimens.SpacingMd).semantics { heading() },
        )
        // The strip may have cut it.
        about?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = AppDimens.SpacingXs),
            )
        }
        Text(
            text = body,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = AppDimens.SpacingXs, bottom = AppDimens.SpacingLg),
        )
        AppButton(primary.first, primary.second, Modifier.fillMaxWidth().testTag("inbox_strip_sheet_action"))
        other?.let { AppButtonText(it.first, it.second, Modifier.fillMaxWidth()) }
        AppButtonText(hide.first, hide.second, Modifier.fillMaxWidth().testTag("inbox_strip_sheet_hide"))
    }
}

@Composable
private fun remindQuestion(dueAt: Long, nowMillis: Long): String {
    val time = TodayViewModel.formatTime(dueAt)
    return when (val day = reminderAskDay(dueAt, nowMillis)) {
        ReminderAskDay.Today -> stringResource(Res.string.remind_ask_today, time)
        ReminderAskDay.Tomorrow -> stringResource(Res.string.remind_ask_tomorrow, time)
        is ReminderAskDay.On -> stringResource(Res.string.remind_ask_date, deskShortDate(day.date), time)
    }
}

/** The same moment without the question: the strip's button already says "Remind me". */
@Composable
private fun remindWhen(dueAt: Long, nowMillis: Long): String {
    val time = TodayViewModel.formatTime(dueAt)
    return when (val day = reminderAskDay(dueAt, nowMillis)) {
        ReminderAskDay.Today -> time
        ReminderAskDay.Tomorrow -> stringResource(Res.string.remind_strip_tomorrow, time)
        is ReminderAskDay.On -> stringResource(Res.string.remind_strip_date, deskShortDate(day.date), time)
    }
}

private fun NotificationsBannerUi.title() = if (reminderVariant) Res.string.notif_banner_title_reminder else Res.string.notif_banner_title

private fun NotificationsBannerUi.body() = when {
    settingsRequired -> Res.string.remind_denied_body
    reminderVariant -> Res.string.notif_banner_body_reminder
    else -> Res.string.notif_banner_body
}

private fun NotificationsBannerUi.cta() = if (settingsRequired) Res.string.notif_cta_settings else Res.string.notif_banner_cta
