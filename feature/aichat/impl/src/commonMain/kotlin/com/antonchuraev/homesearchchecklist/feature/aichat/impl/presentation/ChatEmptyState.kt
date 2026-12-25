package com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.chat_features_case_ask
import aichecklists.core.designsystem.generated.resources.chat_features_case_create
import aichecklists.core.designsystem.generated.resources.chat_features_case_from_attachment
import aichecklists.core.designsystem.generated.resources.chat_features_case_reminder
import aichecklists.core.designsystem.generated.resources.chat_features_example_ask
import aichecklists.core.designsystem.generated.resources.chat_features_example_create
import aichecklists.core.designsystem.generated.resources.chat_features_example_from_attachment
import aichecklists.core.designsystem.generated.resources.chat_features_example_reminder
import aichecklists.core.designsystem.generated.resources.chat_panel_greeting
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiPromptChip
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiPromptChips
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.AttachmentSource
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
 * @property onVoice starts dictation, as the composer's mic does.
 */
@Immutable
data class ChatStartActions(
    val onPhoto: (() -> Unit)? = null,
    val onLink: (() -> Unit)? = null,
    val onRemind: (() -> Unit)? = null,
    val onNewList: (() -> Unit)? = null,
    val onTriageInbox: (() -> Unit)? = null,
    val onFile: (() -> Unit)? = null,
    val onVoice: (() -> Unit)? = null,
)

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
