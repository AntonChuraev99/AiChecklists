package com.antonchuraev.homesearchchecklist.telegram

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.cancel
import aichecklists.core.designsystem.generated.resources.due_date
import aichecklists.core.designsystem.generated.resources.month_april
import aichecklists.core.designsystem.generated.resources.month_august
import aichecklists.core.designsystem.generated.resources.month_december
import aichecklists.core.designsystem.generated.resources.month_february
import aichecklists.core.designsystem.generated.resources.month_january
import aichecklists.core.designsystem.generated.resources.month_july
import aichecklists.core.designsystem.generated.resources.month_june
import aichecklists.core.designsystem.generated.resources.month_march
import aichecklists.core.designsystem.generated.resources.month_may
import aichecklists.core.designsystem.generated.resources.month_november
import aichecklists.core.designsystem.generated.resources.month_october
import aichecklists.core.designsystem.generated.resources.month_september
import aichecklists.core.designsystem.generated.resources.reminder_channel_title
import aichecklists.core.designsystem.generated.resources.telegram_benefit_lists
import aichecklists.core.designsystem.generated.resources.telegram_benefit_reminders
import aichecklists.core.designsystem.generated.resources.telegram_connect_cta
import aichecklists.core.designsystem.generated.resources.telegram_connect_hint
import aichecklists.core.designsystem.generated.resources.telegram_disconnect_confirm
import aichecklists.core.designsystem.generated.resources.telegram_disconnect_cta
import aichecklists.core.designsystem.generated.resources.telegram_disconnect_dialog_body
import aichecklists.core.designsystem.generated.resources.telegram_disconnect_dialog_title
import aichecklists.core.designsystem.generated.resources.telegram_disconnecting
import aichecklists.core.designsystem.generated.resources.telegram_hero_body
import aichecklists.core.designsystem.generated.resources.telegram_hero_title
import aichecklists.core.designsystem.generated.resources.telegram_linked_date
import aichecklists.core.designsystem.generated.resources.telegram_linked_no_username
import aichecklists.core.designsystem.generated.resources.telegram_linked_since
import aichecklists.core.designsystem.generated.resources.telegram_open_bot_cta
import aichecklists.core.designsystem.generated.resources.telegram_pending_body
import aichecklists.core.designsystem.generated.resources.telegram_pending_check_cta
import aichecklists.core.designsystem.generated.resources.telegram_pending_not_yet
import aichecklists.core.designsystem.generated.resources.telegram_pending_open_cta
import aichecklists.core.designsystem.generated.resources.telegram_pending_step_open
import aichecklists.core.designsystem.generated.resources.telegram_pending_step_start
import aichecklists.core.designsystem.generated.resources.telegram_pending_title
import aichecklists.core.designsystem.generated.resources.telegram_reminders_disconnect_note
import aichecklists.core.designsystem.generated.resources.telegram_reminders_option_both
import aichecklists.core.designsystem.generated.resources.telegram_reminders_option_push
import aichecklists.core.designsystem.generated.resources.telegram_reminders_option_telegram
import aichecklists.core.designsystem.generated.resources.telegram_reminders_option_telegram_body
import aichecklists.core.designsystem.generated.resources.telegram_reminders_saving_cd
import aichecklists.core.designsystem.generated.resources.telegram_retry
import aichecklists.core.designsystem.generated.resources.telegram_signin_body
import aichecklists.core.designsystem.generated.resources.telegram_signin_cta
import aichecklists.core.designsystem.generated.resources.telegram_signin_title
import aichecklists.core.designsystem.generated.resources.telegram_status_cd
import aichecklists.core.designsystem.generated.resources.telegram_title
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.core.datastore.api.ReminderChannel
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButton
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButtonDestructive
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButtonText
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppRoundCheckbox
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppSectionHeader
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppSkeletonLine
import com.antonchuraev.homesearchchecklist.desingsystem.components.GroupPosition
import com.antonchuraev.homesearchchecklist.desingsystem.components.TelegramLogo
import com.antonchuraev.homesearchchecklist.desingsystem.components.groupEdgePadding
import com.antonchuraev.homesearchchecklist.desingsystem.components.groupPositionOf
import com.antonchuraev.homesearchchecklist.desingsystem.components.groupSegment
import com.antonchuraev.homesearchchecklist.desingsystem.containers.AppScaffold
import com.antonchuraev.homesearchchecklist.desingsystem.containers.plateContentWidth
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDensity
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppMotion
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.antonchuraev.homesearchchecklist.integrations.NumberedStep
import com.antonchuraev.homesearchchecklist.integrations.firstLineCentring
import com.antonchuraev.homesearchchecklist.integrations.lineHeightDp
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private val LogoSize = 56.dp
private val AccountLogoSize = 40.dp
private val IconSize = 24.dp
private val SpinnerSize = 20.dp
private val SpinnerStroke = 2.dp

/** M3 disabled content alpha of the reminder rows and "Disconnect" while disconnecting (no DS alpha token). */
private const val DisabledContentAlpha = 0.38f

/** From this font scale only the main button stays pinned: the rest scrolls with the page. */
private const val LargeTextScale = 1.5f

/**
 * Stateless Telegram account-link screen (`docs/designs/weak-screens-2026-12-26/SPEC.md` §7).
 *
 * Three different pages: why to connect, what to do while Gisti waits, the settings of a connected
 * account. The one main button of each stands pinned at the bottom.
 *
 * UI-local state: the Disconnect dialog visibility (`rememberSaveable`) — a background refresh of
 * [state] must not close it.
 *
 * @param notYet the last "Check again" found no connection: said under the steps.
 */
@Composable
fun TelegramScreen(
    state: TelegramScreenState,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onAction: (TelegramAction) -> Unit,
    notYet: Boolean = false,
) {
    var showDisconnectDialog by rememberSaveable { mutableStateOf(false) }
    TelegramScreenLayout(
        state = state,
        snackbarHostState = snackbarHostState,
        onBack = onBack,
        onAction = onAction,
        showDisconnectDialog = showDisconnectDialog,
        onDisconnectDialogChange = { showDisconnectDialog = it },
        notYet = notYet,
    )
}

/**
 * [TelegramScreen] with the dialog visibility hoisted — lets screenshot tests pin the dialog open.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TelegramScreenLayout(
    state: TelegramScreenState,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onAction: (TelegramAction) -> Unit,
    showDisconnectDialog: Boolean,
    onDisconnectDialogChange: (Boolean) -> Unit,
    notYet: Boolean = false,
) {
    AppScaffold(
        title = stringResource(Res.string.telegram_title),
        startAlignedTitle = true,
        titleOnPlate = true,
        onBackButtonClick = onBack,
        bottomBar = { PinnedActions(state, onAction) },
        snackbarHost = {
            // Action on its own line: the "Try again" snackbars carry 2-line texts, and side by side
            // with the action they wrapped mid-word at 320dp × fontScale 2.0 (RU / HI).
            SnackbarHost(snackbarHostState) { data ->
                Snackbar(data, actionOnNewLine = data.visuals.actionLabel != null)
            }
        },
    ) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            StatePage(
                state = state,
                notYet = notYet,
                onAction = onAction,
                onDisconnectClick = { onDisconnectDialogChange(true) },
                modifier = Modifier
                    .plateContentWidth()
                    .padding(horizontal = AppDimens.ScreenPaddingHorizontal, vertical = AppDimens.SpacingSm),
            )
        }
    }

    // The dialog survives Loading (a refresh may pass through it) but is reset once the account is
    // definitely no longer Linked (e.g. unlinked from the bot), so it cannot pop up again later.
    if (showDisconnectDialog) {
        when (state) {
            is TelegramScreenState.Linked -> DisconnectDialog(
                note = if (state.showsDisconnectReminderNote) {
                    stringResource(Res.string.telegram_reminders_disconnect_note)
                } else {
                    null
                },
                onConfirm = {
                    onDisconnectDialogChange(false)
                    onAction(TelegramAction.DisconnectConfirm)
                },
                onDismiss = { onDisconnectDialogChange(false) },
            )
            TelegramScreenState.Loading -> Unit
            else -> LaunchedEffect(Unit) { onDisconnectDialogChange(false) }
        }
    }
}

@Composable
private fun StatePage(
    state: TelegramScreenState,
    notYet: Boolean,
    onAction: (TelegramAction) -> Unit,
    onDisconnectClick: () -> Unit,
    modifier: Modifier,
) {
    val reduced = LocalReducedMotion.current
    val enterMillis = if (reduced) AppMotion.ReducedMotionMillis else AppMotion.EffectsDefaultMillis
    val exitMillis = if (reduced) AppMotion.ReducedMotionMillis else AppMotion.EffectsFastMillis
    AnimatedContent(
        targetState = state,
        // Fade only between state kinds; a flag flip inside one kind updates the same content.
        contentKey = { it::class },
        transitionSpec = {
            fadeIn(tween(enterMillis)) togetherWith fadeOut(tween(exitMillis)) using
                SizeTransform(clip = false)
        },
        contentAlignment = Alignment.TopCenter,
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite },
        label = "TelegramStatePage",
    ) { target ->
        Column(Modifier.fillMaxWidth()) {
            when (target) {
                TelegramScreenState.Loading -> LoadingPage()
                is TelegramScreenState.SignedOut -> Pitch(Res.string.telegram_signin_title, Res.string.telegram_signin_body)
                is TelegramScreenState.NotLinked -> {
                    Pitch(Res.string.telegram_hero_title, Res.string.telegram_hero_body)
                    PageText(stringResource(Res.string.telegram_connect_hint), Modifier.padding(top = AppDimens.SpacingLg))
                }
                is TelegramScreenState.Pending -> PendingPage(target, notYet, onAction)
                is TelegramScreenState.Linked -> LinkedPage(target, onAction, onDisconnectClick)
                is TelegramScreenState.Error -> {
                    Pitch(Res.string.telegram_hero_title, Res.string.telegram_hero_body)
                    ErrorNote(target.reason)
                }
            }
        }
    }
}

/** The main button of the state; "Check again" stands with it while the letters are not large. */
@Composable
private fun PinnedActions(state: TelegramScreenState, onAction: (TelegramAction) -> Unit) {
    if (state == TelegramScreenState.Loading) return
    val wide = Modifier.fillMaxWidth()
    Column(
        Modifier
            .plateContentWidth()
            .padding(horizontal = AppDimens.ScreenPaddingHorizontal)
            .padding(top = AppDimens.SpacingSm, bottom = AppDimens.SpacingLg),
        verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingXs),
    ) {
        when (state) {
            TelegramScreenState.Loading -> Unit
            is TelegramScreenState.SignedOut -> AppButton(
                text = stringResource(Res.string.telegram_signin_cta),
                onClick = { onAction(TelegramAction.SignInClick) },
                loading = state.isSigningIn,
                modifier = wide.testTag("telegram_signin"),
            )
            is TelegramScreenState.NotLinked -> AppButton(
                text = stringResource(Res.string.telegram_connect_cta),
                onClick = { onAction(TelegramAction.ConnectClick) },
                loading = state.isConnecting,
                modifier = wide.testTag("telegram_connect"),
            )
            is TelegramScreenState.Pending -> {
                AppButton(
                    text = stringResource(Res.string.telegram_pending_open_cta),
                    onClick = { onAction(TelegramAction.OpenTelegramClick) },
                    loading = state.isOpening,
                    modifier = wide.testTag("telegram_open_telegram"),
                )
                if (!isLargeText()) CheckAgain(state, onAction)
            }
            is TelegramScreenState.Linked -> AppButton(
                text = stringResource(Res.string.telegram_open_bot_cta),
                onClick = { onAction(TelegramAction.OpenBotClick) },
                enabled = !state.isDisconnecting,
                modifier = wide.testTag("telegram_open_bot"),
            )
            is TelegramScreenState.Error -> AppButton(
                text = stringResource(Res.string.telegram_retry),
                onClick = { onAction(TelegramAction.RetryClick) },
                modifier = wide.testTag("telegram_retry"),
            )
        }
    }
}

@Composable
private fun isLargeText(): Boolean = LocalDensity.current.fontScale >= LargeTextScale

// ── Not connected ───────────────────────────────────────────────────────────────────────────────

@Composable
private fun LoadingPage() {
    // Decorative placeholder: nothing for a screen reader to read.
    Column(
        Modifier
            .fillMaxWidth()
            .groupSegment(GroupPosition.Single)
            .padding(AppDimens.SpacingLg)
            .clearAndSetSemantics { },
        verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingMd),
    ) {
        AppSkeletonLine(0.72f)
        AppSkeletonLine(0.55f)
        AppSkeletonLine(0.84f)
    }
}

/** Logo, what it is, what it gives: only while there is no connection. */
@Composable
private fun Pitch(title: StringResource, body: StringResource) {
    // The brand logo is its own disc: no tile behind it and no theme tint.
    TelegramLogo(size = LogoSize, modifier = Modifier.padding(start = AppDimens.SpacingXs, top = AppDimens.SpacingSm))
    PageTitle(stringResource(title), Modifier.padding(top = AppDimens.SpacingLg))
    Text(
        text = stringResource(body),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = AppDimens.SpacingXs, end = AppDimens.SpacingXs, top = AppDimens.SpacingXs, bottom = AppDimens.SpacingMd),
    )
    BenefitRow(Icons.Outlined.TaskAlt, stringResource(Res.string.telegram_benefit_lists))
    BenefitRow(Icons.Outlined.Notifications, stringResource(Res.string.telegram_benefit_reminders))
}

@Composable
private fun PageTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.headlineMedium,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = modifier.padding(horizontal = AppDimens.SpacingXs).semantics { heading() },
    )
}

@Composable
private fun PageText(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(horizontal = AppDimens.SpacingXs),
    )
}

@Composable
private fun BenefitRow(icon: ImageVector, text: String) {
    val style = MaterialTheme.typography.bodyLarge
    val (iconPad, textPad) = firstLineCentring(IconSize, lineHeightDp(style))
    Row(
        Modifier.fillMaxWidth().padding(horizontal = AppDimens.SpacingXs, vertical = AppDensity.GroupRowPaddingVertical),
        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMd),
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = iconPad).size(IconSize),
        )
        Text(text, style = style, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f).padding(top = textPad))
    }
}

@Composable
private fun ErrorNote(reason: TelegramErrorReason) {
    val style = MaterialTheme.typography.bodyMedium
    val (iconPad, textPad) = firstLineCentring(IconSize, lineHeightDp(style))
    Row(
        Modifier.fillMaxWidth().padding(horizontal = AppDimens.SpacingXs).padding(top = AppDimens.SpacingLg),
        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMd),
    ) {
        Icon(
            Icons.Outlined.ErrorOutline,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(top = iconPad).size(IconSize),
        )
        Text(
            text = stringResource(reason.messageRes()),
            style = style,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.weight(1f).padding(top = textPad),
        )
    }
}

// ── Waiting ─────────────────────────────────────────────────────────────────────────────────────

@Composable
private fun PendingPage(state: TelegramScreenState.Pending, notYet: Boolean, onAction: (TelegramAction) -> Unit) {
    PageTitle(stringResource(Res.string.telegram_pending_title), Modifier.padding(top = AppDimens.SpacingSm))
    PageText(stringResource(Res.string.telegram_pending_body), Modifier.padding(top = AppDimens.SpacingXs, bottom = AppDimens.SpacingLg))
    Column(Modifier.fillMaxWidth().groupSegment(GroupPosition.Single).groupEdgePadding(GroupPosition.Single)) {
        NumberedStep(1, stringResource(Res.string.telegram_pending_step_open), Modifier.semantics(mergeDescendants = true) { })
        NumberedStep(2, stringResource(Res.string.telegram_pending_step_start), Modifier.semantics(mergeDescendants = true) { })
    }
    // Always here: a live region announces a text that appears inside it, not one that comes with it.
    Box(Modifier.fillMaxWidth().padding(top = AppDimens.SpacingMd).semantics { liveRegion = LiveRegionMode.Polite }) {
        if (notYet) PageText(stringResource(Res.string.telegram_pending_not_yet))
    }
    if (isLargeText()) CheckAgain(state, onAction)
}

@Composable
private fun CheckAgain(state: TelegramScreenState.Pending, onAction: (TelegramAction) -> Unit) {
    AppButtonText(
        text = stringResource(Res.string.telegram_pending_check_cta),
        onClick = { onAction(TelegramAction.CheckAgainClick) },
        enabled = !state.isChecking,
        modifier = Modifier.fillMaxWidth().heightIn(min = AppDimens.ButtonHeight).testTag("telegram_check_again"),
    )
}

// ── Connected ───────────────────────────────────────────────────────────────────────────────────

@Composable
private fun LinkedPage(
    state: TelegramScreenState.Linked,
    onAction: (TelegramAction) -> Unit,
    onDisconnectClick: () -> Unit,
) {
    AccountRow(state)
    if (state.showsReminderSection) ReminderChannelSection(state, onAction)
    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = AppDimens.SpacingMd)
            .groupSegment(GroupPosition.Single, Color.Transparent)
            .clickable(enabled = !state.isDisconnecting, role = Role.Button, onClick = onDisconnectClick)
            .heightIn(min = AppDensity.GroupRowMinHeight)
            .padding(horizontal = AppDensity.GroupRowPaddingHorizontal, vertical = AppDensity.GroupRowPaddingVertical)
            .testTag("telegram_disconnect"),
    ) {
        Text(
            text = stringResource(Res.string.telegram_disconnect_cta),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.error.copy(alpha = if (state.isDisconnecting) DisabledContentAlpha else 1f),
        )
    }
}

/**
 * Not clickable. The visible name is single-line with ellipsis (a 32-char username would otherwise
 * break into many lines at 320dp × 1.5); the full name reaches screen readers via the merged
 * `contentDescription`.
 */
@Composable
private fun AccountRow(state: TelegramScreenState.Linked) {
    val label = state.username?.let { "@$it" }
        ?: state.firstName
        ?: stringResource(Res.string.telegram_linked_no_username)
    val date = state.linkedAtMs?.let { formatLinkedDate(it) }
    val cd = if (date != null) stringResource(Res.string.telegram_status_cd, label, date) else label
    val subtitle = when {
        state.isDisconnecting -> stringResource(Res.string.telegram_disconnecting)
        date != null -> stringResource(Res.string.telegram_linked_since, date)
        else -> null
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppDensity.GroupRowPaddingHorizontal, vertical = AppDensity.GroupRowPaddingVertical)
            .semantics(mergeDescendants = true) { contentDescription = cd },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppDensity.GroupRowGap),
    ) {
        TelegramLogo(size = AccountLogoSize)
        Column(Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/**
 * Where every reminder goes: one choice of three, saved at a tap.
 *
 * While [TelegramScreenState.Linked.channelSaving] is set, the target row shows the spinner in its
 * control slot and no row is selected. The whole group is disabled while disconnecting.
 */
@Composable
private fun ReminderChannelSection(
    state: TelegramScreenState.Linked,
    onAction: (TelegramAction) -> Unit,
) {
    val confirmed = state.reminderChannel ?: return
    val saving = state.channelSaving
    AppSectionHeader(label = stringResource(Res.string.reminder_channel_title))
    Column(Modifier.fillMaxWidth().selectableGroup()) {
        ReminderChannelOptions.forEachIndexed { index, option ->
            ChannelRow(
                title = stringResource(option.titleRes()),
                supporting = option.supportingRes()?.let { stringResource(it) },
                selected = saving == null && confirmed == option,
                saving = saving == option,
                enabled = !state.isDisconnecting,
                position = groupPositionOf(index, ReminderChannelOptions.size),
                onClick = { onAction(TelegramAction.ReminderChannelClick(option)) },
                modifier = Modifier.testTag("telegram_reminders_${option.name.lowercase()}"),
            )
        }
    }
}

/** Row order, as the owner gave it. */
private val ReminderChannelOptions = listOf(ReminderChannel.Push, ReminderChannel.Telegram, ReminderChannel.Both)

private fun ReminderChannel.titleRes(): StringResource = when (this) {
    ReminderChannel.Push -> Res.string.telegram_reminders_option_push
    ReminderChannel.Telegram -> Res.string.telegram_reminders_option_telegram
    ReminderChannel.Both -> Res.string.telegram_reminders_option_both
}

/** Only the row whose consequence is not obvious from its title gets a supporting line. */
private fun ReminderChannel.supportingRes(): StringResource? = when (this) {
    ReminderChannel.Telegram -> Res.string.telegram_reminders_option_telegram_body
    else -> null
}

/**
 * The whole row is the click target and the radio; the circle at its end only draws the choice, on
 * the first line of a wrapped title. [saving] swaps the circle for a spinner in the same box (no
 * reflow) and announces "Saving" as the row state.
 */
@Composable
private fun ChannelRow(
    title: String,
    supporting: String?,
    selected: Boolean,
    saving: Boolean,
    enabled: Boolean,
    position: GroupPosition,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val titleStyle = MaterialTheme.typography.bodyLarge
    val (controlPad, textPad) = firstLineCentring(AppDensity.RoundCheckboxBox, lineHeightDp(titleStyle))
    val savingCd = stringResource(Res.string.telegram_reminders_saving_cd)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .groupSegment(position)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .then(if (saving) Modifier.semantics { stateDescription = savingCd } else Modifier)
            .groupEdgePadding(position)
            .heightIn(min = AppDensity.GroupRowMinHeight)
            .padding(horizontal = AppDensity.GroupRowPaddingHorizontal, vertical = AppDensity.GroupRowPaddingVertical)
            .alpha(if (enabled) 1f else DisabledContentAlpha),
        horizontalArrangement = Arrangement.spacedBy(AppDensity.GroupRowGap),
    ) {
        Column(Modifier.weight(1f).padding(top = textPad)) {
            Text(title, style = titleStyle, color = MaterialTheme.colorScheme.onSurface)
            if (supporting != null) {
                Text(supporting, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Box(
            modifier = Modifier.padding(top = controlPad).size(AppDensity.RoundCheckboxBox),
            contentAlignment = Alignment.Center,
        ) {
            if (saving) {
                CircularProgressIndicator(
                    modifier = Modifier.size(SpinnerSize).clearAndSetSemantics { },
                    strokeWidth = SpinnerStroke,
                    color = MaterialTheme.colorScheme.primary,
                )
            } else {
                AppRoundCheckbox(checked = selected)
            }
        }
    }
}

/** [note] — the reminder consequence paragraph (addendum §4.1), null when the channel is `push`. */
@Composable
private fun DisconnectDialog(note: String?, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.telegram_disconnect_dialog_title)) },
        text = {
            if (note == null) {
                Text(stringResource(Res.string.telegram_disconnect_dialog_body))
            } else {
                Column {
                    Text(stringResource(Res.string.telegram_disconnect_dialog_body))
                    Spacer(Modifier.height(AppDimens.SpacingSm))
                    Text(note)
                }
            }
        },
        confirmButton = {
            AppButtonDestructive(
                text = stringResource(Res.string.telegram_disconnect_confirm),
                onClick = onConfirm,
                modifier = Modifier.testTag("telegram_disconnect_confirm"),
            )
        },
        dismissButton = {
            AppButtonText(
                text = stringResource(Res.string.cancel),
                onClick = onDismiss,
                modifier = Modifier.testTag("telegram_disconnect_cancel"),
            )
        },
        containerColor = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.large,
    )
}

// ── Date ────────────────────────────────────────────────────────────────────────────────────────

/**
 * Date-only, locale-ordered: "November 19, 2026" / "19 ноября 2026 г." / "19 नवंबर 2026".
 * Day/month order comes from `due_date` (reversed for RU and HI), the year slot from
 * `telegram_linked_date`; Kotlin only supplies the parts. RU month names are genitive.
 */
@Composable
private fun formatLinkedDate(epochMs: Long): String {
    val date = remember(epochMs) {
        Instant.fromEpochMilliseconds(epochMs).toLocalDateTime(TimeZone.currentSystemDefault()).date
    }
    val dayMonth = stringResource(
        Res.string.due_date,
        stringResource(monthRes(date.month.number)),
        date.dayOfMonth.toString(),
    )
    return stringResource(Res.string.telegram_linked_date, dayMonth, date.year.toString())
}

private fun monthRes(month: Int): StringResource = when (month) {
    1 -> Res.string.month_january
    2 -> Res.string.month_february
    3 -> Res.string.month_march
    4 -> Res.string.month_april
    5 -> Res.string.month_may
    6 -> Res.string.month_june
    7 -> Res.string.month_july
    8 -> Res.string.month_august
    9 -> Res.string.month_september
    10 -> Res.string.month_october
    11 -> Res.string.month_november
    else -> Res.string.month_december
}
