package com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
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
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiCloud
import com.antonchuraev.homesearchchecklist.desingsystem.containers.adaptiveContentWidth
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.GistiColors
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The things the start offers to ask. One of them is the blue card, the rest are plain rows. */
internal enum class ChatStartAsk { Plan, Triage, Wait, List, Remind }

/**
 * The one worth the card: a day with tasks → plan it; none today but undated ones → sort them (over the
 * Inbox that is the triage turn); nothing known or nothing there → write a list.
 */
internal fun chatStartMainAsk(summary: ChatStartSummary?, canTriage: Boolean): ChatStartAsk = when {
    summary == null -> ChatStartAsk.List
    summary.leftToday > 0 -> ChatStartAsk.Plan
    summary.undated > 0 -> if (canTriage) ChatStartAsk.Triage else ChatStartAsk.Wait
    else -> ChatStartAsk.List
}

/**
 * Start of the full-height chat (lighter screens, 2026-12-25): one line about the user's real day, one
 * blue card with the best next step and the other steps as plain rows. A photo, a file or a link is
 * added with the composer's plus, a dictation with its microphone.
 *
 * The card and the rows prefill the composer and never send; triage is the host's one-tap turn.
 * The mascot steps aside on a short page (keyboard up) and at large fonts.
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
    val largeFont = LocalDensity.current.fontScale >= MASCOT_HIDE_FONT_SCALE
    val reducedMotion = LocalReducedMotion.current
    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.TopCenter) {
        val showMascot = !largeFont && maxHeight >= MascotMinHeight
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
        Box(
            contentAlignment = Alignment.BottomStart,
            // Above the card: the mascot sits on its edge.
            modifier = Modifier.fillMaxWidth().zIndex(1f).heightIn(min = if (showMascot) 100.dp else 0.dp),
        ) {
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
                    .padding(start = 20.dp, end = if (showMascot) 132.dp else 20.dp, bottom = 20.dp)
                    .semantics { heading() },
            )
            if (showMascot) Mascot(Modifier.align(Alignment.BottomEnd).padding(end = 28.dp).offset(y = 14.dp))
        }
        if (!canAskAi) {
            actions.onNewList?.let { onNewList ->
                MainCard(
                    title = stringResource(Res.string.main_prompt_new_list),
                    onClick = onNewList,
                    modifier = Modifier.testTag("chat_start_new_list"),
                )
            }
            return@Column
        }
        val main = chatStartMainAsk(summary, canTriage = actions.onTriageInbox != null)
        val asks = askActions(onPrefill, actions)
        MainCard(
            title = asks.getValue(main).label,
            onClick = asks.getValue(main).onClick,
            modifier = Modifier.testTag(main.testTag),
        )
        Column(modifier = Modifier.padding(top = AppDimens.SpacingSm)) {
            (asks - main).forEach { (ask, action) ->
                AskRow(action.label, action.onClick, Modifier.testTag(ask.testTag))
            }
        }
    }
}

/** The cloud, settling 12dp onto the card once. */
@Composable
private fun Mascot(modifier: Modifier = Modifier) {
    val reducedMotion = LocalReducedMotion.current
    val drop = remember { Animatable(if (reducedMotion) 0f else -12f) }
    LaunchedEffect(Unit) { drop.animateTo(0f, tween(300)) }
    GistiCloud(
        width = 104.dp,
        animated = true,
        modifier = modifier.graphicsLayer { translationY = drop.value * density },
    )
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

@Composable
private fun MainCard(title: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = GistiColors.inboxSolid,
        contentColor = GistiColors.onSolid,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = AppDimens.SpacingLg)
            .semantics(mergeDescendants = true) { role = Role.Button },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMd),
            modifier = Modifier.heightIn(min = 88.dp).padding(horizontal = 20.dp, vertical = 20.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

/** A plain line on the page; its words stand under the card's words. */
@Composable
private fun AskRow(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMd),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = AppDimens.SpacingLg)
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = 20.dp, vertical = AppDimens.SpacingSm),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

private val MascotMinHeight = 440.dp
private const val MASCOT_HIDE_FONT_SCALE = 1.3f
