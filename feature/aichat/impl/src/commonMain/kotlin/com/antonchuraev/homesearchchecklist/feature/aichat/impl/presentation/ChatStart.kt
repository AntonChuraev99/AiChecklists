package com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.chat_empty_title
import aichecklists.core.designsystem.generated.resources.chat_prompt_triage_inbox
import aichecklists.core.designsystem.generated.resources.chat_start_clear
import aichecklists.core.designsystem.generated.resources.chat_start_left
import aichecklists.core.designsystem.generated.resources.chat_start_list
import aichecklists.core.designsystem.generated.resources.chat_start_plan
import aichecklists.core.designsystem.generated.resources.chat_start_remind
import aichecklists.core.designsystem.generated.resources.chat_start_wait
import aichecklists.core.designsystem.generated.resources.main_create_with_ai_prefill
import aichecklists.core.designsystem.generated.resources.main_prompt_new_list
import aichecklists.core.designsystem.generated.resources.main_prompt_remind_prefill
import com.antonchuraev.homesearchchecklist.desingsystem.components.GroupPosition
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiCloud
import com.antonchuraev.homesearchchecklist.desingsystem.components.groupEdgePadding
import com.antonchuraev.homesearchchecklist.desingsystem.components.groupPositionOf
import com.antonchuraev.homesearchchecklist.desingsystem.components.groupSegment
import com.antonchuraev.homesearchchecklist.desingsystem.containers.adaptiveContentWidth
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The things the start offers to ask. All are rows of one card; one leads it. */
internal enum class ChatStartAsk { Plan, Triage, Wait, List, Remind }

/**
 * The one that leads the card: a day with tasks → plan it; none today but undated ones → sort them (over the
 * Inbox that is the triage turn); nothing known or nothing there → write a list.
 */
internal fun chatStartMainAsk(summary: ChatStartSummary?, canTriage: Boolean): ChatStartAsk = when {
    summary == null -> ChatStartAsk.List
    summary.leftToday > 0 -> ChatStartAsk.Plan
    summary.undated > 0 -> if (canTriage) ChatStartAsk.Triage else ChatStartAsk.Wait
    else -> ChatStartAsk.List
}

/**
 * Start of the full-height chat: the mascot, one line about the user's real day and one card of next
 * steps, the best one first and in the primary colour. A photo, a file or a link is
 * added with the composer's plus, a dictation with its microphone.
 *
 * The rows prefill the composer and never send; triage is the host's one-tap turn.
 * The mascot steps aside only on a short page (keyboard up), at any font scale.
 *
 * @param summary Null → the neutral line, no count is ever made up.
 * @param onPrefill Text for the composer and whether, sent as is, it must go to the agent.
 * @param canAskAi False with an empty wallet: everything that starts a paid turn goes, "New list" stays.
 */
@Composable
internal fun ChatStart(
    summary: ChatStartSummary?,
    onPrefill: (text: String, forceAgent: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    actions: ChatStartActions = ChatStartActions(),
    canAskAi: Boolean = true,
) {
    val reducedMotion = LocalReducedMotion.current
    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.TopCenter) {
        val showMascot = maxHeight >= MascotMinHeight
        Column(
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .adaptiveContentWidth()
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight),
        ) {
            // The counts arrive a moment later: the neutral start gives way to the real one, once.
            Crossfade(
                targetState = summary == null,
                animationSpec = if (reducedMotion) snap() else tween(200),
                label = "chat_start_summary",
            ) { neutral ->
                StartTop(summary.takeIf { !neutral }, onPrefill, actions, canAskAi, showMascot)
            }
        }
    }
}

@Composable
private fun StartTop(
    summary: ChatStartSummary?,
    onPrefill: (text: String, forceAgent: Boolean) -> Unit,
    actions: ChatStartActions,
    canAskAi: Boolean,
    showMascot: Boolean,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = AppDimens.SpacingLg)) {
        // Unclipped on purpose: the character overhangs its 88x66 place into the paddings around it.
        if (showMascot) GistiCloud(width = 88.dp, animated = true, modifier = Modifier.padding(start = 20.dp))
        Text(
            text = when {
                summary == null -> stringResource(Res.string.chat_empty_title)
                summary.leftToday > 0 ->
                    pluralStringResource(Res.plurals.chat_start_left, summary.leftToday, summary.leftToday)
                else -> stringResource(Res.string.chat_start_clear)
            },
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .padding(start = 20.dp, end = 20.dp, top = AppDimens.SpacingMd, bottom = 20.dp)
                .semantics { heading() },
        )
        if (!canAskAi) {
            actions.onNewList?.let { onNewList ->
                AskRow(
                    label = stringResource(Res.string.main_prompt_new_list),
                    onClick = onNewList,
                    position = GroupPosition.Single,
                    isMain = true,
                    modifier = Modifier.testTag("chat_start_new_list"),
                )
            }
            return@Column
        }
        val main = chatStartMainAsk(summary, canTriage = actions.onTriageInbox != null)
        val asks = askActions(onPrefill, actions)
        val ordered = listOf(main) + (asks - main).keys
        ordered.forEachIndexed { index, ask ->
            val action = asks.getValue(ask)
            AskRow(
                label = action.label,
                onClick = action.onClick,
                position = groupPositionOf(index, ordered.size),
                isMain = ask == main,
                modifier = Modifier.testTag(ask.testTag),
            )
        }
    }
}

private class AskAction(val label: String, val onClick: () -> Unit)

private val ChatStartAsk.testTag: String get() = "chat_start_${name.lowercase()}"

/** Every action the start can offer here, in the order of the rows. */
@Composable
private fun askActions(
    onPrefill: (text: String, forceAgent: Boolean) -> Unit,
    actions: ChatStartActions,
): Map<ChatStartAsk, AskAction> {
    val plan = stringResource(Res.string.chat_start_plan)
    val wait = stringResource(Res.string.chat_start_wait)
    val triage = stringResource(Res.string.chat_prompt_triage_inbox)
    val list = stringResource(Res.string.chat_start_list)
    val listPrefill = stringResource(Res.string.main_create_with_ai_prefill)
    val remind = stringResource(Res.string.chat_start_remind)
    val remindPrefill = stringResource(Res.string.main_prompt_remind_prefill)
    return buildMap {
        put(ChatStartAsk.Plan, AskAction(plan) { onPrefill(plan, true) })
        put(ChatStartAsk.Wait, AskAction(wait) { onPrefill(wait, true) })
        actions.onTriageInbox?.let { put(ChatStartAsk.Triage, AskAction(triage, it)) }
        put(ChatStartAsk.List, AskAction(list) { onPrefill(listPrefill, false) })
        put(ChatStartAsk.Remind, AskAction(remind, actions.onRemind ?: { onPrefill(remindPrefill, false) }))
    }
}

/** One segment of the card of asks; the whole segment, its outer air included, is the target. */
@Composable
private fun AskRow(
    label: String,
    onClick: () -> Unit,
    position: GroupPosition,
    isMain: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = AppDimens.ScreenPaddingHorizontal)
            .groupSegment(position)
            .clickable(role = Role.Button, onClick = onClick)
            .groupEdgePadding(position)
            .heightIn(min = 56.dp)
            .padding(horizontal = 20.dp, vertical = AppDimens.SpacingSm),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (isMain) FontWeight.SemiBold else null,
            color = if (isMain) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
    }
}

private val MascotMinHeight = 440.dp
