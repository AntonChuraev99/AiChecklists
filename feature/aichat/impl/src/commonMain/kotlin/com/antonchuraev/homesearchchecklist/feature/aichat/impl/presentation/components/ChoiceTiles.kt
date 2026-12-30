package com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.components

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.items_count
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import com.antonchuraev.homesearchchecklist.desingsystem.components.ProjectMark
import com.antonchuraev.homesearchchecklist.desingsystem.components.ProjectMarkDefaults
import com.antonchuraev.homesearchchecklist.desingsystem.components.ProjectMarkInline
import com.antonchuraev.homesearchchecklist.desingsystem.components.groupPositionOf
import com.antonchuraev.homesearchchecklist.desingsystem.components.groupSegment
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppChatColors
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChatChoice
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChoiceAction
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChoiceOption
import org.jetbrains.compose.resources.pluralStringResource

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

/**
 * The lists to choose from, one white group: the mark, the name, how many items. Two lists of the same name
 * are told apart by the date under it. Tap = the answer runs at once: that row shows progress, the others
 * fade and stop taking taps.
 */
@Composable
internal fun ListOptionGroup(
    options: List<ChoiceOption>,
    executingId: String?,
    executingLabel: String,
    onSelect: (String) -> Unit,
) {
    // Large text: beside the count a name would break inside its words.
    val countBelow = LocalDensity.current.fontScale >= 1.5f
    Column {
        options.forEachIndexed { index, option ->
            val isRunning = executingId == option.id
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMd),
                modifier = Modifier
                    .fillMaxWidth()
                    .groupSegment(groupPositionOf(index, options.size), AppChatColors.raised())
                    .clickable(enabled = executingId == null, role = Role.Button) { onSelect(option.id) }
                    .testTag("chat_choice_tile_${option.id}")
                    .heightIn(min = 56.dp)
                    .padding(horizontal = AppDimens.SpacingLg, vertical = AppDimens.SpacingSm)
                    .alpha(if (executingId == null || isRunning) 1f else 0.38f),
            ) {
                Box(modifier = Modifier.size(ProjectMarkDefaults.TabSize), contentAlignment = Alignment.Center) {
                    if (isRunning) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    } else {
                        ProjectMark(
                            colorIndex = option.colorIndex,
                            emoji = option.emoji,
                            autoKey = option.seedId ?: index.toLong(),
                            size = ProjectMarkDefaults.TabSize,
                            plainWhenUnset = true,
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isRunning) executingLabel else option.label,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    option.detail?.takeIf { !isRunning }?.let { OptionCaption(it) }
                    if (countBelow && !isRunning) option.countText()?.let { OptionCaption(it) }
                }
                if (!countBelow && !isRunning) option.countText()?.let { OptionCaption(it) }
            }
        }
    }
}

@Composable
private fun ChoiceOption.countText(): String? =
    itemCount?.let { pluralStringResource(Res.plurals.items_count, it, it) } ?: meta

@Composable
private fun OptionCaption(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
    )
}

private val TileGap = 8.dp
private val TilePadding = 12.dp

/** The widest [ProjectMarkInline] (24dp) and the gap after it. */
private val MarkRoom = 32.dp

/** A 320dp phone minus the page's side padding. */
private val NarrowWidth = 280.dp
