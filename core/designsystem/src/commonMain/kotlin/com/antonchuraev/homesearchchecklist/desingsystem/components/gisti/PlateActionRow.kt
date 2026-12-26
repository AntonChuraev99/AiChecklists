package com.antonchuraev.homesearchchecklist.desingsystem.components.gisti

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.inbox_add_task_row
import aichecklists.core.designsystem.generated.resources.nav_ask_pill_call_description
import aichecklists.core.designsystem.generated.resources.plate_add_short
import aichecklists.core.designsystem.generated.resources.plate_chat
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.containers.PlateContentMaxWidth
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapeTokens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import org.jetbrains.compose.resources.stringResource

/**
 * The one row of actions every bottom plate has: a wide "Add task" and, apart from it, Gisti's cloud (the
 * chat) with the voice call. The v2 shell draws it over the tabs, a project's screen draws it alone.
 *
 * It fills the plate's width up to [PlateRowDefaults.MaxWidth] and brings no padding of its own. The plus
 * is the plate's only solid blue.
 *
 * The label shortens to "Add" on a 320dp window, from font scale 1.5, and wherever the full one does not
 * fit its line; the accessible name stays "Add task".
 *
 * @param onAdd null draws no add button (a host that cannot add); the pill stays at the end.
 * @param onChat null draws no cloud.
 * @param chatDescription what the cloud opens, in full; under the cloud stands the one word "Chat", which
 *   steps aside at large fonts.
 * @param onChatLongClick a long press on the cloud: the chat, already listening. Named by [chatLongClickLabel].
 * @param onCall null draws no call button.
 */
@Composable
fun PlateActionRow(
    onAdd: (() -> Unit)?,
    onChat: (() -> Unit)?,
    chatDescription: String,
    modifier: Modifier = Modifier,
    onChatLongClick: (() -> Unit)? = null,
    chatLongClickLabel: String? = null,
    onCall: (() -> Unit)? = null,
) {
    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val rowWidth = minOf(maxWidth, PlateRowDefaults.MaxWidth)
        val pillActions = listOfNotNull(onChat, onCall).size
        val pillWidth = if (pillActions == 0) 0.dp else AskPillDefaults.TouchTarget * pillActions + PillInset * 2 + AppDimens.SpacingSm
        val shortByRule = maxWidth <= PlateRowDefaults.ShortLabelRowWidth ||
            LocalDensity.current.fontScale >= PlateRowDefaults.ShortLabelFontScale
        Row(
            modifier = Modifier.widthIn(max = PlateRowDefaults.MaxWidth).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onAdd != null) {
                AddTaskButton(
                    onClick = onAdd,
                    shortByRule = shortByRule,
                    labelWidth = rowWidth - pillWidth - AddLabelChrome,
                    modifier = Modifier.weight(1f),
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
            if (pillActions > 0) Surface(shape = AppShapeTokens.Pill, color = AppSurface.bottomChromeRaised()) {
                Row(
                    modifier = Modifier.heightIn(min = PlateRowDefaults.Height).padding(horizontal = PillInset),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (onChat != null) {
                        PillAction(
                            onClick = onChat,
                            description = chatDescription,
                            onLongClick = onChatLongClick,
                            longClickLabel = chatLongClickLabel,
                            modifier = Modifier.testTag("ask_pill_cloud"),
                        ) {
                            CloudOverWord(stringResource(Res.string.plate_chat))
                        }
                    }
                    if (onCall != null) {
                        PillAction(
                            onClick = onCall,
                            description = stringResource(Res.string.nav_ask_pill_call_description),
                            modifier = Modifier.testTag("ask_pill_call"),
                        ) {
                            Icon(
                                imageVector = GistiIcons.Call,
                                contentDescription = null, // carried by the button node
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(AskPillDefaults.CallGlyphSize),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddTaskButton(onClick: () -> Unit, shortByRule: Boolean, labelWidth: Dp, modifier: Modifier) {
    val full = stringResource(Res.string.inbox_add_task_row)
    val style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold)
    val measurer = rememberTextMeasurer()
    val fits = with(LocalDensity.current) {
        measurer.measure(full, style, softWrap = false, maxLines = 1).size.width <= labelWidth.toPx()
    }
    val short = shortByRule || !fits
    Surface(
        onClick = onClick,
        shape = AppShapeTokens.Pill,
        color = AppSurface.bottomChromeRaised(),
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier
            .testTag("plate_add_task")
            .semantics {
                role = Role.Button
                if (short) contentDescription = full
            },
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = PlateRowDefaults.Height)
                .padding(start = AddPaddingStart, end = AddPaddingEnd),
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMd),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(AskPillDefaults.DiscSize).background(MaterialTheme.colorScheme.primary, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = GistiIcons.Plus,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(22.dp),
                )
            }
            Text(
                text = if (short) stringResource(Res.string.plate_add_short) else full,
                style = style,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                // The short word at font scale 2.0 on a 320dp window: smaller, never cut.
                autoSize = TextAutoSize.StepBased(
                    minFontSize = MaterialTheme.typography.labelMedium.fontSize,
                    maxFontSize = style.fontSize,
                ),
            )
        }
    }
}

/** The cloud and what it opens in one target. The word goes when it no longer fits: never cut or shrunk. */
@Composable
private fun CloudOverWord(word: String) {
    val style = MaterialTheme.typography.labelSmall
    val measurer = rememberTextMeasurer()
    val fits = with(LocalDensity.current) {
        val size = measurer.measure(word, style, softWrap = false, maxLines = 1).size
        size.width.toDp() <= AskPillDefaults.TouchTarget - WordSideRoom * 2 && size.height.toDp() <= PlateRowDefaults.Height - CloudOverWordRoom
    }
    if (!fits) {
        GistiCloud(width = PlateRowDefaults.CloudWidth)
        return
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        GistiCloud(width = CloudOverWordWidth)
        Text(text = word, style = style, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, softWrap = false)
    }
}

/** A target of the pill, 48dp wide and as tall as the row, announced as its own button. */
@Composable
private fun PillAction(
    onClick: () -> Unit,
    description: String,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    longClickLabel: String? = null,
    content: @Composable () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(AskPillDefaults.TouchTarget, PlateRowDefaults.Height)
            .clip(CircleShape)
            .combinedClickable(
                role = Role.Button,
                onLongClickLabel = longClickLabel,
                onLongClick = onLongClick,
                onClick = onClick,
            )
            .semantics { contentDescription = description },
    ) { content() }
}

/** Sizes of [PlateActionRow], shared with the plates that host it. */
object PlateRowDefaults {
    /** Height floor of both controls. */
    val Height: Dp = 52.dp

    /** Plate edge to row, above it. */
    val PaddingTop: Dp = 10.dp

    /** Plate edge to row, at the sides. */
    val PaddingHorizontal: Dp = 12.dp

    /** Below the row where nothing follows it. */
    val PaddingBottom: Dp = 12.dp

    /** The row never spans a tablet: a label with its controls a screen away from it is hard to aim at. */
    val MaxWidth: Dp = PlateContentMaxWidth

    val CloudWidth: Dp = 40.dp

    /** Font scale from which the add button says just "Add". */
    const val ShortLabelFontScale: Float = 1.5f

    /** The row on a 320dp window. */
    val ShortLabelRowWidth: Dp = 320.dp - PaddingHorizontal * 2
}

private val CloudOverWordWidth: Dp = 30.dp

/** The cloud with its tick, which rises above the cloud's own box, and as much air below the word. */
private val CloudOverWordRoom: Dp = 30.dp

/** The target is round: a word at its bottom has less room than its width. */
private val WordSideRoom: Dp = 6.dp
private val PillInset: Dp = 4.dp
private val AddPaddingStart: Dp = 8.dp
private val AddPaddingEnd: Dp = 14.dp

/** The add button's width without its label. */
private val AddLabelChrome: Dp = AddPaddingStart + AskPillDefaults.DiscSize + 12.dp + AddPaddingEnd
