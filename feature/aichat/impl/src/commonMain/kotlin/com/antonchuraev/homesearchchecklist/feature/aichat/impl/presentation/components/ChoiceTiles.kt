package com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.components.ProjectMarkInline
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppChatColors
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChatChoice
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChoiceAction
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChoiceOption

/**
 * A choice that asks the user something ("Which list?", the assistant's own answer options), as
 * opposed to a card that confirms an action. On the page it is plain text with [ChoiceTiles].
 */
internal fun isQuestion(choice: ChatChoice): Boolean =
    usesOptionRows(choice.kind, choice.options) ||
        (choice.options.isNotEmpty() && choice.options.all { it.action is ChoiceAction.SendMessage })

/** Two answers share a row only when both fit on one line; large text on a narrow page never does. */
internal fun tilesShareRow(count: Int, bothFit: Boolean, fontScale: Float, width: Dp): Boolean =
    count == 2 && bothFit && !(fontScale >= 1.3f && width <= NarrowWidth)

/**
 * Answers as large white tiles on the page (design refresh 2026-12-24, board ChatAsk). Tap = the answer
 * runs at once. The running tile shows a spinner and its label, the others fade and stop taking taps.
 */
@Composable
internal fun ChoiceTiles(
    options: List<ChoiceOption>,
    executingId: String?,
    executingLabel: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.titleMedium
    val density = LocalDensity.current
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val room = (maxWidth - TileGap) / 2 - TilePadding * 2
        val bothFit = options.size == 2 && options.all { option ->
            val mark = if (option.emoji != null || option.colorIndex != null) MarkRoom else 0.dp
            with(density) { measurer.measure(option.label, style, maxLines = 1).size.width.toDp() } + mark <= room
        }
        val tile: @Composable (ChoiceOption, Modifier) -> Unit = { option, tileModifier ->
            ChoiceTile(option, executingId, executingLabel, onSelect, tileModifier)
        }
        if (tilesShareRow(options.size, bothFit, density.fontScale, maxWidth)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(TileGap),
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
            ) {
                options.forEach { tile(it, Modifier.weight(1f).fillMaxHeight()) }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(TileGap)) {
                options.forEach { tile(it, Modifier.fillMaxWidth()) }
            }
        }
    }
}

@Composable
private fun ChoiceTile(
    option: ChoiceOption,
    executingId: String?,
    executingLabel: String,
    onSelect: (String) -> Unit,
    modifier: Modifier,
) {
    val isRunning = executingId == option.id
    Surface(
        onClick = { onSelect(option.id) },
        enabled = executingId == null,
        shape = RoundedCornerShape(20.dp),
        color = AppChatColors.raised(),
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier
            .alpha(if (executingId == null || isRunning) 1f else 0.38f)
            .testTag("chat_choice_tile_${option.id}")
            .semantics { role = Role.Button },
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.heightIn(min = 60.dp).padding(horizontal = TilePadding, vertical = AppDimens.SpacingSm),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isRunning) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                } else {
                    ProjectMarkInline(option.colorIndex, option.emoji)
                }
                Text(
                    text = if (isRunning) executingLabel else option.label,
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
            // Never dropped: it tells two lists of the same name apart.
            option.meta?.takeIf { !isRunning }?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

private val TileGap = 8.dp
private val TilePadding = 12.dp

/** The widest [ProjectMarkInline] (24dp) and the gap after it. */
private val MarkRoom = 32.dp

/** A 320dp phone minus the page's side padding. */
private val NarrowWidth = 280.dp
