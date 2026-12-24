package com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.chat_empty_title
import aichecklists.core.designsystem.generated.resources.chat_features_case_ask
import aichecklists.core.designsystem.generated.resources.chat_features_case_create
import aichecklists.core.designsystem.generated.resources.chat_features_case_from_attachment
import aichecklists.core.designsystem.generated.resources.chat_features_case_reminder
import aichecklists.core.designsystem.generated.resources.chat_features_example_ask
import aichecklists.core.designsystem.generated.resources.chat_features_example_create
import aichecklists.core.designsystem.generated.resources.chat_features_example_from_attachment
import aichecklists.core.designsystem.generated.resources.chat_features_example_reminder
import aichecklists.core.designsystem.generated.resources.chat_panel_greeting
import aichecklists.core.designsystem.generated.resources.chat_prompt_triage_inbox
import aichecklists.core.designsystem.generated.resources.chat_start_clear
import aichecklists.core.designsystem.generated.resources.chat_start_left
import aichecklists.core.designsystem.generated.resources.chat_start_list
import aichecklists.core.designsystem.generated.resources.chat_start_list_reason
import aichecklists.core.designsystem.generated.resources.chat_start_plan
import aichecklists.core.designsystem.generated.resources.chat_start_wait
import aichecklists.core.designsystem.generated.resources.chat_start_wait_reason
import aichecklists.core.designsystem.generated.resources.empty_have_link
import aichecklists.core.designsystem.generated.resources.empty_have_photo
import aichecklists.core.designsystem.generated.resources.empty_have_title
import aichecklists.core.designsystem.generated.resources.main_create_with_ai_prefill
import aichecklists.core.designsystem.generated.resources.main_prompt_link_prefill
import aichecklists.core.designsystem.generated.resources.main_prompt_new_list
import aichecklists.core.designsystem.generated.resources.main_prompt_remind
import aichecklists.core.designsystem.generated.resources.main_prompt_remind_prefill
import com.antonchuraev.homesearchchecklist.desingsystem.components.StartActionRow
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiCloud
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiPromptChip
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiPromptChips
import com.antonchuraev.homesearchchecklist.desingsystem.components.groupPositionOf
import com.antonchuraev.homesearchchecklist.desingsystem.containers.adaptiveContentWidth
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTextStyles
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.AttachmentSource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

// ---------------------------------------------------------------------------
// ChatBody — switches the empty-state greeting/suggestions against the message list.
// Hosted by BOTH the full-screen ChatScreen (ChatContent) and the App-level FULL chat overlay so
// the two surfaces stay identical. The visibility key is messages.isEmpty() (NOT inputText): a
// suggestion tap only PREFILLS the composer, so the empty state must stay put until the first send.
// ---------------------------------------------------------------------------

/**
 * Chat body: [ChatStart] while the conversation is empty, [ChatMessageList] once it has
 * content. Cross-faded so the first send transitions smoothly instead of hard-cutting.
 *
 * "Empty" = no messages AND no pending choice AND not processing — the same predicate the dock uses
 * for its own empty/answer switch. A prefilled composer does NOT count as content, so tapping a
 * suggestion keeps the empty state visible (no flicker) until an actual message is sent.
 *
 * @param startActions What the start rows of the second group do; null → the chat's own defaults.
 */
@Composable
fun ChatBody(
    state: ChatScreenState,
    onIntent: (ChatScreenIntent) -> Unit,
    listState: LazyListState,
    showTodayDivider: Boolean,
    totalItemCount: Int,
    modifier: Modifier = Modifier,
    startActions: ChatStartActions? = null,
) {
    val showEmpty = state.messages.isEmpty() && state.pendingChoice == null && !state.isProcessing
    Crossfade(
        targetState = showEmpty,
        animationSpec = tween(durationMillis = 300),
        modifier = modifier,
        label = "chat_body_empty_crossfade",
    ) { empty ->
        if (empty) {
            ChatStart(
                summary = state.start,
                onPrefill = { text, forceAgent -> onIntent(ChatScreenIntent.OnPrefillInput(text, forceAgent)) },
                actions = startActions ?: ChatStartActions(
                    onPhoto = { onIntent(ChatScreenIntent.OnPickAttachment(AttachmentSource.Image)) },
                ),
                canAskAi = state.outOfCredits == null,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            ChatMessageList(
                state = state,
                onIntent = onIntent,
                listState = listState,
                showTodayDivider = showTodayDivider,
                totalItemCount = totalItemCount,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * What the host does for the start rows that need it. A null action has no row, never a dead one;
 * a null [onLink] / [onRemind] prefills the composer instead.
 *
 * @property onNewList opens the manual "new list" screen — the one row that costs no credits.
 * @property onTriageInbox set only while the chat stands over the Inbox.
 */
@Immutable
data class ChatStartActions(
    val onPhoto: (() -> Unit)? = null,
    val onLink: (() -> Unit)? = null,
    val onRemind: (() -> Unit)? = null,
    val onNewList: (() -> Unit)? = null,
    val onTriageInbox: (() -> Unit)? = null,
)

/**
 * Start of the full-height chat (design refresh 2026-12-24 §3): the large cloud, one line about the
 * user's real day, things to ask, and things the user may already have.
 *
 * The keyboard takes most of the page (the pill opens the chat with it up): the cloud steps aside, the
 * line and the first group are what is left on screen, the second group is a scroll away. At fontScale
 * ≥ [CLOUD_HIDE_FONT_SCALE] the cloud always steps aside.
 *
 * @param summary Null → the neutral line, no count is ever made up.
 * @param onPrefill Text for the composer and whether, sent as is, it must go to the agent.
 * @param canAskAi False with an empty wallet: every row that would start a paid turn goes, "New list" stays.
 */
@Composable
internal fun ChatStart(
    summary: ChatStartSummary?,
    onPrefill: (text: String, forceAgent: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    actions: ChatStartActions = ChatStartActions(),
    canAskAi: Boolean = true,
) {
    val largeFont = LocalDensity.current.fontScale >= CLOUD_HIDE_FONT_SCALE
    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.TopCenter) {
        val showCloud = !largeFont && maxHeight >= CloudMinHeight
        Column(
            modifier = Modifier
                .adaptiveContentWidth()
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(top = AppDimens.SpacingSm, bottom = AppDimens.SpacingLg),
        ) {
            if (showCloud) {
                GistiCloud(width = 84.dp, animated = true, modifier = Modifier.padding(start = StartInset, bottom = AppDimens.SpacingLg))
            }
            Text(
                text = when {
                    summary == null -> stringResource(Res.string.chat_empty_title)
                    summary.leftToday > 0 ->
                        pluralStringResource(Res.plurals.chat_start_left, summary.leftToday, summary.leftToday)
                    else -> stringResource(Res.string.chat_start_clear)
                },
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = StartInset).semantics { heading() },
            )
            if (canAskAi) {
                StartGroup(
                    rows = askRows(summary?.undated ?: 0, onPrefill, actions),
                    modifier = Modifier.padding(top = AppDimens.SpacingXl),
                )
                Text(
                    text = stringResource(Res.string.empty_have_title),
                    style = AppTextStyles.sectionHeader,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .padding(start = StartInset, end = StartInset, top = AppDimens.SpacingXl, bottom = AppDimens.SpacingSm)
                        .semantics { heading() },
                )
                StartGroup(rows = haveRows(onPrefill, actions) + newListRow(actions))
            } else {
                StartGroup(rows = newListRow(actions), modifier = Modifier.padding(top = AppDimens.SpacingXl))
            }
        }
    }
}

private class StartRow(
    val icon: ImageVector,
    val text: String,
    val testTag: String,
    val supporting: String? = null,
    val onClick: () -> Unit,
)

@Composable
private fun StartGroup(rows: List<StartRow>, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth().padding(horizontal = AppDimens.SpacingMd)) {
        rows.forEachIndexed { index, row ->
            StartActionRow(
                icon = row.icon,
                text = row.text,
                supporting = row.supporting,
                onClick = row.onClick,
                position = groupPositionOf(index, rows.size),
                modifier = Modifier.testTag(row.testTag),
            )
        }
    }
}

/** Things to ask. Each prefills the composer; triage, when offered, is the host's one-tap turn. */
@Composable
private fun askRows(
    undated: Int,
    onPrefill: (text: String, forceAgent: Boolean) -> Unit,
    actions: ChatStartActions,
): List<StartRow> {
    val plan = stringResource(Res.string.chat_start_plan)
    val wait = stringResource(Res.string.chat_start_wait)
    val listPrefill = stringResource(Res.string.main_create_with_ai_prefill)
    return listOfNotNull(
        actions.onTriageInbox?.let {
            StartRow(Icons.Outlined.Inbox, stringResource(Res.string.chat_prompt_triage_inbox), "chat_start_triage", onClick = it)
        },
        StartRow(Icons.Outlined.Today, plan, "chat_start_plan") { onPrefill(plan, true) },
        StartRow(
            icon = Icons.Outlined.Schedule,
            text = wait,
            testTag = "chat_start_wait",
            supporting = if (undated > 0) pluralStringResource(Res.plurals.chat_start_wait_reason, undated, undated) else null,
        ) { onPrefill(wait, true) },
        StartRow(
            icon = Icons.Outlined.Checklist,
            text = stringResource(Res.string.chat_start_list),
            testTag = "chat_start_list",
            supporting = stringResource(Res.string.chat_start_list_reason),
        ) { onPrefill(listPrefill, false) },
    )
}

@Composable
private fun haveRows(
    onPrefill: (text: String, forceAgent: Boolean) -> Unit,
    actions: ChatStartActions,
): List<StartRow> {
    val linkPrefill = stringResource(Res.string.main_prompt_link_prefill)
    val remindPrefill = stringResource(Res.string.main_prompt_remind_prefill)
    return listOfNotNull(
        actions.onPhoto?.let {
            StartRow(Icons.Outlined.PhotoCamera, stringResource(Res.string.empty_have_photo), "chat_start_photo", onClick = it)
        },
        StartRow(
            icon = Icons.Outlined.Link,
            text = stringResource(Res.string.empty_have_link),
            testTag = "chat_start_link",
            onClick = actions.onLink ?: { onPrefill(linkPrefill, false) },
        ),
        StartRow(
            icon = Icons.Outlined.NotificationsNone,
            text = stringResource(Res.string.main_prompt_remind),
            testTag = "chat_start_remind",
            onClick = actions.onRemind ?: { onPrefill(remindPrefill, false) },
        ),
    )
}

@Composable
private fun newListRow(actions: ChatStartActions): List<StartRow> = listOfNotNull(
    actions.onNewList?.let {
        StartRow(Icons.Outlined.Add, stringResource(Res.string.main_prompt_new_list), "chat_start_new_list", onClick = it)
    },
)

/** Left edge of the cloud and the line — the text edge of the conversation. */
private val StartInset = 20.dp

/** Below this the cloud steps aside (keyboard up). */
private val CloudMinHeight = 440.dp

private const val CLOUD_HIDE_FONT_SCALE = 1.3f

/**
 * The dock's empty state: a one-line greeting over a scrollable row of suggestion chips. Every chip
 * PREFILLS the composer ([onPrefill]) — it never sends. The full-height chat starts with [ChatStart].
 *
 * @param compact Kept for the docks' call sites; the full-height layout has moved to [ChatStart], so
 *                false renders that screen without counts.
 */
@Composable
fun ChatEmptyState(
    compact: Boolean,
    onPrefill: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (compact) {
        ChatEmptyStateCompact(onPrefill = onPrefill, modifier = modifier)
    } else {
        ChatStart(summary = null, onPrefill = { text, _ -> onPrefill(text) }, modifier = modifier)
    }
}

@Composable
private fun ChatEmptyStateCompact(
    onPrefill: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingSm),
    ) {
        Text(
            text = stringResource(Res.string.chat_panel_greeting),
            style = MaterialTheme.typography.bodyMedium,
            // Primary text role, not the muted `onSurfaceVariant`: on the warm chat sheet the muted
            // greeting dissolved into the sheet (owner, layout-debug 2026-11-16: "сделаем чёрным").
            // `onSurface` is near-black in light and near-white in dark, so dark stays readable.
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppDimens.ScreenPaddingHorizontal),
        )
        SuggestionChips(onPrefill = onPrefill)
    }
}

/** Create · From a file · Reminder · Ask: short verb labels, longer example sentences as the prefill. */
@Composable
private fun SuggestionChips(onPrefill: (String) -> Unit) {
    // Prefill map: chip action -> the example sentence seeded into the composer. Short verb
    // labels (case_*), longer prefills (example_*). Label != prefill is intentional.
    val prefillByAction: Map<ChatSuggestionAction, String> = mapOf(
        ChatSuggestionAction.CREATE to stringResource(Res.string.chat_features_example_create),
        ChatSuggestionAction.ATTACHMENT to stringResource(Res.string.chat_features_example_from_attachment),
        ChatSuggestionAction.REMINDER to stringResource(Res.string.chat_features_example_reminder),
        ChatSuggestionAction.ASK to stringResource(Res.string.chat_features_example_ask),
    )
    val chips = listOf(
        GistiPromptChip("✨", stringResource(Res.string.chat_features_case_create), ChatSuggestionAction.CREATE),
        GistiPromptChip("📎", stringResource(Res.string.chat_features_case_from_attachment), ChatSuggestionAction.ATTACHMENT),
        GistiPromptChip("🔔", stringResource(Res.string.chat_features_case_reminder), ChatSuggestionAction.REMINDER),
        GistiPromptChip("💬", stringResource(Res.string.chat_features_case_ask), ChatSuggestionAction.ASK),
    )
    // Edge-to-edge row: no outer horizontal padding here (GistiPromptChips owns its content
    // padding), so the first/last chip can scroll out from under the screen edge.
    GistiPromptChips(
        chips = chips,
        onChipClick = { action -> prefillByAction[action]?.let(onPrefill) },
    )
}

/** The four suggestion actions offered in the compact prompt-chip row. */
private enum class ChatSuggestionAction { CREATE, ATTACHMENT, REMINDER, ASK }
