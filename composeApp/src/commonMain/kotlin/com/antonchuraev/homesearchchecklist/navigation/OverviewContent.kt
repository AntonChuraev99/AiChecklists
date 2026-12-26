package com.antonchuraev.homesearchchecklist.navigation

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButtonText
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppTitleHeader
import com.antonchuraev.homesearchchecklist.desingsystem.components.GroupPosition
import com.antonchuraev.homesearchchecklist.desingsystem.components.TelegramLogo
import com.antonchuraev.homesearchchecklist.desingsystem.components.groupEdgePadding
import com.antonchuraev.homesearchchecklist.desingsystem.components.groupPositionOf
import com.antonchuraev.homesearchchecklist.desingsystem.components.groupSegment
import com.antonchuraev.homesearchchecklist.desingsystem.containers.plateContentWidth
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDensity
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapeTokens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import com.antonchuraev.homesearchchecklist.desingsystem.theme.GistiColors
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** What a tap on the Overview tab or in one of its sheets asks for. */
internal enum class OverviewAction {
    Plan, SignIn, RetrySync,
    /** Opens the account sheet: [SwitchAccount], [SignOut]. */
    Account, SwitchAccount, SignOut,
    MorningSummary, Widgets, Telegram,
    Settings, Updates,
    /** Opens the sheet of [OtherPlatform] and [Mcp]. */
    Apps, OtherPlatform, Mcp,
    /** Opens the sheet of [Rate], [Feedback], [Support], [Privacy], [Terms]. */
    Help, Rate, Feedback, Support, Privacy, Terms;

    /** `testTag` of the control. */
    val tag: String get() = "overview_${name.lowercase()}"
}

/**
 * The Overview tab without its data: the plan in one strip and seven rows. What is needed once a month
 * stands behind the rows that open a sheet.
 *
 * @param retryingSync the person asked to sync again: the row stays until there is an answer.
 */
@Composable
internal fun OverviewContent(
    state: OverviewState,
    bottomPadding: Dp,
    onAction: (OverviewAction) -> Unit,
    retryingSync: Boolean = false,
    headerActions: @Composable RowScope.() -> Unit = {},
) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        AppTitleHeader(stringResource(Res.string.overview_title), Modifier.plateContentWidth()) {
            // On a line of their own (large letters) the actions keep the page inset.
            Spacer(Modifier.width(AppDimens.SpacingMd))
            headerActions()
            if (state.account == null) {
                AppButtonText(
                    text = stringResource(Res.string.drawer_sign_in),
                    onClick = { onAction(OverviewAction.SignIn) },
                    modifier = Modifier.testTag(OverviewAction.SignIn.tag),
                )
            } else {
                AccountButton(state.account, onClick = { onAction(OverviewAction.Account) })
            }
        }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
            Column(
                verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingMd),
                modifier = Modifier
                    .plateContentWidth()
                    .padding(horizontal = AppDimens.ScreenPaddingHorizontal)
                    .padding(top = AppDimens.SpacingSm),
            ) {
                if (state.sync == OverviewSync.Failed || retryingSync) SyncFailedRow(retryingSync, onAction)
                PlanStrip(state.plan, onClick = { onAction(OverviewAction.Plan) })
                if (state.account == null) GuestCard(onSignIn = { onAction(OverviewAction.SignIn) })
                OverviewRows(dailyRows(state), AppSurface.card(), onAction)
                OverviewRows(otherRows(), AppSurface.card(), onAction)
            }
            Spacer(Modifier.height(bottomPadding + AppDimens.SpacingLg))
        }
    }
}

@Composable
private fun dailyRows(state: OverviewState): List<OverviewRow> = buildList {
    state.morning?.let { morning ->
        add(
            OverviewRow(
                OverviewAction.MorningSummary,
                OverviewIcons.Bell,
                stringResource(Res.string.morning_summary),
                value = morning.onMinutes?.let(::morningClock) ?: stringResource(Res.string.morning_summary_off),
            ),
        )
    }
    if (state.widgets) add(OverviewRow(OverviewAction.Widgets, OverviewIcons.Widgets, stringResource(Res.string.overview_row_widgets)))
    add(
        OverviewRow(
            OverviewAction.Telegram,
            icon = null,
            stringResource(Res.string.drawer_item_telegram),
            value = if (state.telegramConnected) stringResource(Res.string.overview_telegram_connected) else null,
        ),
    )
}

@Composable
private fun otherRows(): List<OverviewRow> = listOf(
    OverviewRow(OverviewAction.Settings, OverviewIcons.Settings, stringResource(Res.string.settings_title)),
    OverviewRow(OverviewAction.Apps, OverviewIcons.Plug, stringResource(Res.string.overview_row_apps)),
    OverviewRow(OverviewAction.Updates, OverviewIcons.News, stringResource(Res.string.overview_row_whats_new)),
    OverviewRow(OverviewAction.Help, OverviewIcons.Message, stringResource(Res.string.drawer_section_help)),
)

// ── Header, sync, plan, guest ────────────────────────────────────────────────

@Composable
private fun AccountButton(account: OverviewAccount, onClick: () -> Unit) {
    val spoken = stringResource(Res.string.drawer_account)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .padding(horizontal = AppDimens.SpacingXs)
            .size(AppDimens.MinTouchTarget)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = spoken }
            .testTag(OverviewAction.Account.tag),
    ) {
        Avatar(account)
    }
}

/** The first letter of the name. The circle keeps its size, so the letter does too. */
@Composable
private fun Avatar(account: OverviewAccount) {
    val letter = (account.displayName?.firstOrNull() ?: account.email.firstOrNull())?.uppercaseChar()?.toString() ?: "?"
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(AvatarSize).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer).clearAndSetSemantics {},
    ) {
        Text(letter, style = MaterialTheme.typography.titleMedium.capped(), color = MaterialTheme.colorScheme.onPrimaryContainer, maxLines = 1)
    }
}

/** Letters inside a shape of a fixed size stop growing at 1.3. */
@Composable
private fun TextStyle.capped(): TextStyle {
    val shrink = minOf(1f, 1.3f / LocalDensity.current.fontScale)
    return copy(fontSize = fontSize * shrink, lineHeight = lineHeight * shrink)
}

@Composable
private fun SyncFailedRow(retrying: Boolean, onAction: (OverviewAction) -> Unit) {
    val text = @Composable { modifier: Modifier ->
        Text(
            text = stringResource(if (retrying) Res.string.overview_sync_busy else Res.string.overview_sync_error),
            style = MaterialTheme.typography.bodyMedium,
            color = if (retrying) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
            modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().heightIn(min = AppDimens.MinTouchTarget).padding(start = AppDensity.GroupRowPaddingHorizontal),
    ) {
        text(Modifier.weight(1f))
        if (!retrying) {
            AppButtonText(
                text = stringResource(Res.string.main_error_retry),
                onClick = { onAction(OverviewAction.RetrySync) },
                modifier = Modifier.testTag(OverviewAction.RetrySync.tag),
            )
        }
    }
}

/** The plan in one strip: its name, what of it is used, the way to the paywall or to the subscription. */
@Composable
private fun PlanStrip(plan: OverviewPlan, onClick: () -> Unit) {
    val premium = plan is OverviewPlan.Premium
    val texts = @Composable { modifier: Modifier ->
        Column(modifier) {
            Text(
                text = stringResource(if (premium) Res.string.overview_plan_premium else Res.string.overview_plan_free),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            if (plan is OverviewPlan.Free) {
                Text(
                    text = stringResource(
                        Res.string.overview_plan_usage,
                        plan.projects?.toString() ?: Unknown,
                        plan.reminders?.toString() ?: Unknown,
                    ),
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                )
            }
        }
    }
    val button = @Composable {
        Surface(
            onClick = onClick,
            shape = AppShapeTokens.Pill,
            color = GistiColors.onSolid,
            contentColor = GistiColors.inboxSolid,
            modifier = Modifier.semantics { role = Role.Button }.testTag(OverviewAction.Plan.tag),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget).padding(horizontal = AppDimens.SpacingLg, vertical = AppDimens.SpacingSm),
            ) {
                Text(
                    text = stringResource(if (premium) Res.string.overview_plan_manage else Res.string.overview_plan_premium),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
    Surface(shape = AppShapeTokens.Group, color = GistiColors.inboxSolid, contentColor = GistiColors.onSolid, modifier = Modifier.fillMaxWidth()) {
        if (stacks()) {
            Column(
                verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingMd),
                modifier = Modifier.padding(horizontal = AppDimens.SpacingLg, vertical = AppDimens.SpacingMd),
            ) {
                texts(Modifier)
                button()
            }
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMd),
                modifier = Modifier.padding(start = AppDimens.SpacingLg, end = AppDimens.SpacingMd, top = AppDimens.SpacingMd, bottom = AppDimens.SpacingMd),
            ) {
                texts(Modifier.weight(1f))
                button()
            }
        }
    }
}

@Composable
private fun GuestCard(onSignIn: () -> Unit) {
    Column(Modifier.fillMaxWidth().groupSegment(GroupPosition.Single).padding(AppDimens.SpacingLg)) {
        Text(
            text = stringResource(Res.string.overview_guest_title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = stringResource(Res.string.overview_guest_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = AppDimens.SpacingXs),
        )
        Surface(
            onClick = onSignIn,
            shape = AppShapeTokens.Pill,
            color = AppSurface.card(),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.padding(top = AppDimens.SpacingMd).semantics { role = Role.Button }.testTag("overview_guest_signin"),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMd),
                modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget).padding(horizontal = AppDimens.SpacingLg, vertical = AppDimens.SpacingSm),
            ) {
                Image(GoogleLogo, contentDescription = null, modifier = Modifier.size(20.dp))
                Text(
                    text = stringResource(Res.string.overview_guest_sign_in),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

/** Under 340dp, or with letters from 1.3 up, things that stood side by side go under each other. */
@Composable
internal fun isTight(width: Dp): Boolean = width < 340.dp || LocalDensity.current.fontScale >= 1.3f

/** Large letters: what stood at the end of a line goes under its beginning. */
@Composable
private fun stacks(): Boolean = LocalDensity.current.fontScale >= 1.3f

// ── Sheets ───────────────────────────────────────────────────────────────────

/** Who is signed in, whether the lists are safe, the way to change the account and the way out. */
@Composable
internal fun AccountSheetContent(account: OverviewAccount, sync: OverviewSync?, onAction: (OverviewAction) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = AppDimens.SpacingLg)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppDensity.GroupRowGap),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SheetInset)
                .padding(bottom = AppDimens.SpacingSm)
                .semantics(mergeDescendants = true) {},
        ) {
            Avatar(account)
            Column(Modifier.weight(1f)) {
                val name = account.displayName?.ifBlank { null }
                Text(
                    text = name ?: account.email.ifBlank { stringResource(Res.string.drawer_account) },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() },
                )
                if (name != null && account.email.isNotBlank()) Muted(account.email)
                sync?.label()?.let {
                    Text(
                        text = stringResource(it),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (sync == OverviewSync.Failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        SheetRows(
            listOf(
                OverviewRow(OverviewAction.SwitchAccount, GoogleLogo, stringResource(Res.string.overview_account_switch)),
                OverviewRow(OverviewAction.SignOut, OverviewIcons.SignOut, stringResource(Res.string.drawer_sign_out)),
            ),
            onAction,
        )
    }
}

/** A guest reads it on the card, not here. */
private fun OverviewSync.label(): StringResource? = when (this) {
    OverviewSync.SignedOut -> null
    OverviewSync.Synced -> Res.string.overview_sync_ok
    OverviewSync.Syncing -> Res.string.overview_sync_busy
    OverviewSync.Failed -> Res.string.overview_sync_error
}

@Composable
internal fun AppsSheetContent(onAction: (OverviewAction) -> Unit) = Column(Modifier.fillMaxWidth().padding(bottom = AppDimens.SpacingLg)) {
    SheetTitle(Res.string.overview_row_apps)
    SheetRows(
        listOf(
            OverviewRow(
                OverviewAction.OtherPlatform,
                OverviewIcons.Globe,
                stringResource(Res.string.drawer_promo_web_bottom),
                spoken = stringResource(Res.string.drawer_promo_web_cd),
            ),
            OverviewRow(OverviewAction.Mcp, OverviewIcons.Plug, stringResource(Res.string.mcp_title)),
        ),
        onAction,
    )
}

@Composable
internal fun HelpSheetContent(versionName: String, onAction: (OverviewAction) -> Unit) = Column(Modifier.fillMaxWidth().padding(bottom = AppDimens.SpacingLg)) {
    SheetTitle(Res.string.drawer_section_help)
    SheetRows(
        listOf(
            OverviewRow(OverviewAction.Feedback, OverviewIcons.Message, stringResource(Res.string.main_menu_leave_feedback)),
            OverviewRow(OverviewAction.Support, OverviewIcons.Mail, stringResource(Res.string.main_menu_support)),
            OverviewRow(OverviewAction.Rate, OverviewIcons.Star, stringResource(Res.string.main_menu_rate_app)),
            OverviewRow(OverviewAction.Privacy, OverviewIcons.Lock, stringResource(Res.string.paywall_privacy)),
            OverviewRow(OverviewAction.Terms, OverviewIcons.Document, stringResource(Res.string.paywall_terms)),
        ),
        onAction,
    )
    if (versionName.isNotBlank()) {
        Box(Modifier.padding(horizontal = SheetInset).padding(top = AppDimens.SpacingSm)) {
            Muted(stringResource(Res.string.drawer_version_label, versionName))
        }
    }
}

@Composable
private fun SheetTitle(title: StringResource) {
    Text(
        text = stringResource(title),
        style = MaterialTheme.typography.headlineSmall,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(horizontal = SheetInset).padding(bottom = AppDimens.SpacingSm).semantics { heading() },
    )
}

@Composable
private fun SheetRows(rows: List<OverviewRow>, onAction: (OverviewAction) -> Unit) {
    Column(Modifier.padding(horizontal = SheetInset - AppDensity.GroupRowPaddingHorizontal)) { OverviewRows(rows, Color.Transparent, onAction) }
}

@Composable
private fun Muted(text: String) = Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

// ── Rows ─────────────────────────────────────────────────────────────────────

/** One row: [icon] null = the Telegram logo, which keeps its own colours. */
private data class OverviewRow(
    val action: OverviewAction,
    val icon: ImageVector?,
    val title: String,
    val value: String? = null,
    val spoken: String? = null,
)

@Composable
private fun OverviewRows(rows: List<OverviewRow>, color: Color, onAction: (OverviewAction) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        rows.forEachIndexed { index, row ->
            val position = groupPositionOf(index, rows.size)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppDensity.GroupRowGap),
                modifier = Modifier
                    .fillMaxWidth()
                    .groupSegment(position, color)
                    .clickable(role = Role.Button, onClick = { onAction(row.action) })
                    .then(if (row.spoken != null) Modifier.semantics { contentDescription = row.spoken } else Modifier)
                    .testTag(row.action.tag)
                    .groupEdgePadding(position)
                    .heightIn(min = AppDensity.GroupRowMinHeight)
                    .padding(horizontal = AppDensity.GroupRowPaddingHorizontal, vertical = AppDensity.GroupRowPaddingVertical),
            ) {
                RowIcon(row.icon)
                if (row.value != null && stacks()) {
                    Column(Modifier.weight(1f)) {
                        RowTitle(row.title)
                        RowValue(row.value, TextAlign.Start)
                    }
                } else {
                    RowTitle(row.title, Modifier.weight(1f))
                    if (row.value != null) RowValue(row.value, TextAlign.End)
                }
            }
        }
    }
}

@Composable
private fun RowIcon(icon: ImageVector?) {
    when {
        icon == null -> TelegramLogo(size = IconSize)
        icon === GoogleLogo -> Image(icon, contentDescription = null, modifier = Modifier.size(IconSize).padding(1.dp))
        else -> Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(IconSize))
    }
}

@Composable
private fun RowTitle(text: String, modifier: Modifier = Modifier) =
    Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, modifier = modifier)

@Composable
private fun RowValue(text: String, align: TextAlign) = Text(
    text = text,
    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    textAlign = align,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
)

private val AvatarSize = 40.dp
private val IconSize = 22.dp
private val SheetInset = 20.dp
private const val Unknown = "–"
