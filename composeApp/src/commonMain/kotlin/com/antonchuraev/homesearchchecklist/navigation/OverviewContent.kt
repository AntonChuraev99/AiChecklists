package com.antonchuraev.homesearchchecklist.navigation

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppLanguage
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppThemeMode
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppLargeHeader
import com.antonchuraev.homesearchchecklist.desingsystem.components.TelegramLogo
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiIcons
import com.antonchuraev.homesearchchecklist.desingsystem.components.groupPositionOf
import com.antonchuraev.homesearchchecklist.desingsystem.components.groupSegment
import com.antonchuraev.homesearchchecklist.desingsystem.containers.adaptiveContentWidth
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapeTokens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import com.antonchuraev.homesearchchecklist.desingsystem.theme.GistiColors
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** What a tap on the Overview tab asks for. */
internal enum class OverviewAction {
    Plan, SignIn, SignOut, Account,
    MorningSummary, Widgets, Voice, Language, Theme,
    AiChat, Telegram, Mcp,
    Updates, Rate, Feedback, Support,
    Settings, OtherPlatform, Privacy, Terms,
}

/** The Overview tab without its data: header, sign-in card for a guest, plan card, groups of rows. */
@Composable
internal fun OverviewContent(
    state: OverviewState,
    bottomPadding: Dp,
    onAction: (OverviewAction) -> Unit,
    headerActions: @Composable RowScope.() -> Unit = {},
) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        AppLargeHeader(
            overline = state.sync?.let { stringResource(it.label()) },
            title = stringResource(Res.string.overview_title),
            modifier = Modifier.adaptiveContentWidth(),
            actions = headerActions,
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(CardGap),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val card = Modifier.adaptiveContentWidth().fillMaxWidth().padding(horizontal = PageInset)
            if (state.account == null) GuestCard(card, onSignIn = { onAction(OverviewAction.SignIn) })
            PlanCard(state.plan, card, onClick = { onAction(OverviewAction.Plan) })
            overviewGroups(state).forEach { rows ->
                Column(card) {
                    rows.forEachIndexed { index, row -> OverviewRowView(row, index, rows.size, onAction) }
                }
            }
            state.account?.let { AccountGroup(it, card, onAction) }
            if (state.versionName.isNotBlank()) {
                Text(
                    text = stringResource(Res.string.drawer_version_label, state.versionName),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            }
            Spacer(Modifier.height(bottomPadding))
        }
    }
}

private fun OverviewSync.label(): StringResource = when (this) {
    OverviewSync.SignedOut -> Res.string.overview_sync_guest
    OverviewSync.Synced -> Res.string.overview_sync_ok
    OverviewSync.Syncing -> Res.string.overview_sync_busy
    OverviewSync.Failed -> Res.string.overview_sync_error
}

// ── Cards ────────────────────────────────────────────────────────────────────

@Composable
private fun GuestCard(modifier: Modifier, onSignIn: () -> Unit) {
    Surface(
        modifier = modifier,
        shape = CardShape,
        color = AppSurface.card(),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(start = 20.dp, top = 20.dp, end = 16.dp, bottom = 16.dp)) {
            Text(
                text = stringResource(Res.string.overview_guest_title),
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = stringResource(Res.string.overview_guest_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            Surface(
                onClick = onSignIn,
                shape = AppShapeTokens.Pill,
                color = AppSurface.card(),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.padding(top = 14.dp).semantics { role = Role.Button },
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 8.dp),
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
}

@Composable
private fun PlanCard(plan: OverviewPlan, modifier: Modifier, onClick: () -> Unit) {
    val premium = plan is OverviewPlan.Premium
    Surface(modifier = modifier, shape = CardShape, color = GistiColors.inboxSolid, contentColor = GistiColors.onSolid) {
        Column(Modifier.padding(start = 20.dp, top = 20.dp, end = 16.dp, bottom = 16.dp)) {
            Text(
                text = stringResource(if (premium) Res.string.overview_plan_premium else Res.string.overview_plan_free),
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Medium),
                modifier = Modifier.semantics { heading() },
            )
            if (plan is OverviewPlan.Free) {
                PlanNumbers(
                    listOf(
                        plan.projects?.toString() to stringResource(Res.string.overview_plan_projects),
                        plan.reminders?.toString() to stringResource(Res.string.overview_plan_reminders),
                        plan.credits.toString() to stringResource(Res.string.overview_plan_credits),
                    ),
                    Modifier.padding(top = 14.dp),
                )
            }
            Surface(
                onClick = onClick,
                shape = AppShapeTokens.Pill,
                color = GistiColors.onSolid,
                contentColor = GistiColors.inboxSolid,
                modifier = Modifier.padding(top = 16.dp).semantics { role = Role.Button },
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.heightIn(min = 48.dp).padding(horizontal = 22.dp, vertical = 8.dp)) {
                    Text(
                        text = stringResource(if (premium) Res.string.overview_plan_manage else Res.string.overview_plan_see),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                    )
                }
            }
        }
    }
}

/** Three columns; on a narrow screen or with large letters a line each, so that no label breaks inside a word. */
@Composable
private fun PlanNumbers(numbers: List<Pair<String?, String>>, modifier: Modifier) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum")
        val stacked = isTight(maxWidth + CardAround)
        if (stacked) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                numbers.forEach { (number, label) ->
                    Row(Modifier.semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(number ?: Unknown, style = style, modifier = Modifier.alignByBaseline())
                        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.alignByBaseline())
                    }
                }
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                numbers.forEach { (number, label) ->
                    Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                        Text(number ?: Unknown, style = style, maxLines = 1)
                        Text(label, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

/** Under 340dp, or with letters from 1.3 up, things that stood side by side go under each other. */
@Composable
internal fun isTight(width: Dp): Boolean = width < 340.dp || LocalDensity.current.fontScale >= 1.3f

// ── Rows ─────────────────────────────────────────────────────────────────────

/** One row: [icon] null = the Telegram logo, which keeps its own colours. */
private data class OverviewRow(
    val action: OverviewAction,
    val icon: ImageVector?,
    val title: String,
    val value: String? = null,
    val supporting: String? = null,
    val spoken: String? = null,
)

@Composable
private fun overviewGroups(state: OverviewState): List<List<OverviewRow>> = listOf(
    buildList {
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
        state.voiceSlower?.let { slower ->
            add(
                OverviewRow(
                    OverviewAction.Voice,
                    GistiIcons.Call,
                    stringResource(Res.string.overview_row_voice),
                    value = stringResource(if (slower) Res.string.voice_call_speed_slower else Res.string.voice_call_speed_normal),
                ),
            )
        }
        add(OverviewRow(OverviewAction.Language, OverviewIcons.Globe, stringResource(Res.string.settings_language), value = state.language?.let { stringResource(it.label()) }))
        add(
            OverviewRow(
                OverviewAction.Theme,
                OverviewIcons.Theme,
                stringResource(Res.string.settings_theme),
                value = state.theme?.let { stringResource(it.label()) },
                supporting = if (state.dynamicColor) stringResource(Res.string.settings_dynamic_color) else null,
            ),
        )
        add(OverviewRow(OverviewAction.Settings, OverviewIcons.Settings, stringResource(Res.string.settings_title)))
    },
    listOf(
        OverviewRow(OverviewAction.AiChat, OverviewIcons.Chat, stringResource(Res.string.nav_ai_chat)),
        OverviewRow(
            OverviewAction.Telegram,
            icon = null,
            stringResource(Res.string.drawer_item_telegram),
            value = if (state.telegramConnected) stringResource(Res.string.overview_telegram_connected) else null,
        ),
        OverviewRow(OverviewAction.Mcp, OverviewIcons.Plug, stringResource(Res.string.overview_row_mcp)),
        OverviewRow(
            OverviewAction.OtherPlatform,
            OverviewIcons.Globe,
            stringResource(if (state.isWeb) Res.string.drawer_promo_android_bottom else Res.string.drawer_promo_web_bottom),
            spoken = stringResource(if (state.isWeb) Res.string.drawer_promo_android_cd else Res.string.drawer_promo_web_cd),
        ),
    ),
    listOf(
        OverviewRow(OverviewAction.Updates, OverviewIcons.News, stringResource(Res.string.update_feed_menu_item)),
        OverviewRow(OverviewAction.Rate, OverviewIcons.Star, stringResource(Res.string.main_menu_rate_app)),
        OverviewRow(OverviewAction.Feedback, OverviewIcons.Message, stringResource(Res.string.main_menu_leave_feedback)),
        OverviewRow(OverviewAction.Support, OverviewIcons.Mail, stringResource(Res.string.main_menu_support)),
        OverviewRow(OverviewAction.Privacy, OverviewIcons.Lock, stringResource(Res.string.paywall_privacy)),
        OverviewRow(OverviewAction.Terms, OverviewIcons.Document, stringResource(Res.string.paywall_terms)),
    ),
)

@Composable
private fun OverviewRowView(row: OverviewRow, index: Int, size: Int, onAction: (OverviewAction) -> Unit) {
    RowFrame(index, size, onClick = { onAction(row.action) }, spoken = row.spoken) {
        Box(Modifier.size(IconSize), contentAlignment = Alignment.Center) {
            if (row.icon == null) {
                TelegramLogo(size = IconSize)
            } else {
                Icon(row.icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(IconSize))
            }
        }
        RowTexts(row.title, row.supporting, Modifier.weight(1f))
        if (row.value != null) {
            Text(
                text = row.value,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp, fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 128.dp),
            )
        }
        Chevron()
    }
}

/** Who is signed in, with the way to change it and the way out: the two rows the drawer had. */
@Composable
private fun AccountGroup(account: OverviewAccount, modifier: Modifier, onAction: (OverviewAction) -> Unit) {
    Column(modifier) {
        RowFrame(index = 0, size = 2, onClick = { onAction(OverviewAction.Account) }) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(IconSize).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
            ) {
                Text(
                    text = (account.displayName?.firstOrNull() ?: account.email.firstOrNull())?.uppercaseChar()?.toString() ?: "?",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            RowTexts(stringResource(Res.string.drawer_account), account.email.ifBlank { null }, Modifier.weight(1f))
            Chevron()
        }
        RowFrame(index = 1, size = 2, onClick = { onAction(OverviewAction.SignOut) }) {
            Icon(OverviewIcons.SignOut, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(IconSize))
            RowTexts(stringResource(Res.string.drawer_sign_out), supporting = null, Modifier.weight(1f))
        }
    }
}

@Composable
private fun RowFrame(index: Int, size: Int, onClick: () -> Unit, spoken: String? = null, content: @Composable RowScope.() -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(IconGap),
        modifier = Modifier
            .fillMaxWidth()
            .groupSegment(groupPositionOf(index, size), dividerInsetStart = RowInset + IconSize + IconGap)
            .clickable(role = Role.Button, onClick = onClick)
            .then(if (spoken != null) Modifier.semantics { contentDescription = spoken } else Modifier)
            .heightIn(min = 58.dp)
            .padding(start = RowInset, end = 12.dp),
        content = content,
    )
}

@Composable
private fun RowTexts(title: String, supporting: String?, modifier: Modifier) {
    Column(modifier.padding(vertical = 8.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp), color = MaterialTheme.colorScheme.onSurface)
        if (supporting != null) {
            Text(supporting, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Decoration: large letters take its room, or a long word breaks in the middle. */
@Composable
private fun Chevron() {
    if (LocalDensity.current.fontScale >= 1.3f) return
    Icon(
        Icons.AutoMirrored.Outlined.KeyboardArrowRight,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(20.dp),
    )
}

private fun AppLanguage.label(): StringResource = when (this) {
    AppLanguage.System -> Res.string.settings_language_system
    AppLanguage.English -> Res.string.settings_language_english
    AppLanguage.Russian -> Res.string.settings_language_russian
    AppLanguage.Hindi -> Res.string.settings_language_hindi
}

private fun AppThemeMode.label(): StringResource = when (this) {
    AppThemeMode.Light -> Res.string.settings_theme_light
    AppThemeMode.Dark -> Res.string.settings_theme_dark
    AppThemeMode.System -> Res.string.settings_theme_system
}

private val CardShape get() = AppShapeTokens.HeaderCard
private val PageInset = 12.dp
private val CardGap = 8.dp
private val RowInset = 20.dp
private val IconSize = 22.dp
private val IconGap = 14.dp

/** The page's and the card's own insets around the numbers. */
private val CardAround = 60.dp
private const val Unknown = "–"
