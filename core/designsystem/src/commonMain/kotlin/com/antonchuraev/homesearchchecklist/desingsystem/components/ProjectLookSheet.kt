package com.antonchuraev.homesearchchecklist.desingsystem.components

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.project_colour_0
import aichecklists.core.designsystem.generated.resources.project_colour_1
import aichecklists.core.designsystem.generated.resources.project_colour_2
import aichecklists.core.designsystem.generated.resources.project_colour_3
import aichecklists.core.designsystem.generated.resources.project_colour_4
import aichecklists.core.designsystem.generated.resources.project_colour_5
import aichecklists.core.designsystem.generated.resources.project_colour_6
import aichecklists.core.designsystem.generated.resources.project_colour_7
import aichecklists.core.designsystem.generated.resources.project_look_colour
import aichecklists.core.designsystem.generated.resources.project_look_emoji
import aichecklists.core.designsystem.generated.resources.project_look_emoji_only
import aichecklists.core.designsystem.generated.resources.project_look_hint
import aichecklists.core.designsystem.generated.resources.project_look_own
import aichecklists.core.designsystem.generated.resources.project_look_remove
import aichecklists.core.designsystem.generated.resources.project_look_title
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiIcons
import com.antonchuraev.homesearchchecklist.desingsystem.containers.AdaptiveSheetOrDialog
import com.antonchuraev.homesearchchecklist.desingsystem.emoji.lastEmoji
import com.antonchuraev.homesearchchecklist.desingsystem.emoji.rememberEmojiAwareText
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import com.antonchuraev.homesearchchecklist.desingsystem.theme.GistiColors
import org.jetbrains.compose.resources.stringResource

/**
 * The "Colour and emoji" sheet of a project (a dialog on wide screens). Stateless about the choice: a
 * tap reports the new value at once, there is no Save; a tap on the chosen cell, like "Remove",
 * reports null. The host stores it and shows `project_look_failed` if the write fails.
 *
 * @param autoKey the project's id, for the colour the preview shows while none is chosen.
 */
@Composable
fun ProjectLookSheet(
    name: String,
    autoKey: Long,
    colorIndex: Int?,
    emoji: String?,
    onColorChange: (Int?) -> Unit,
    onEmojiChange: (String?) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AdaptiveSheetOrDialog(
        onDismiss = onDismiss,
        modifier = modifier,
        title = { Text(stringResource(Res.string.project_look_title)) },
    ) {
        val window = LocalWindowInfo.current.containerSize.height
        val maxHeight = with(LocalDensity.current) { window.toDp() * SheetHeightFraction }
        ProjectLookContent(name, autoKey, colorIndex, emoji, onColorChange, onEmojiChange, Modifier.heightIn(max = maxHeight))
    }
}

/** Body of [ProjectLookSheet]. */
@Composable
fun ProjectLookContent(
    name: String,
    autoKey: Long,
    colorIndex: Int?,
    emoji: String?,
    onColorChange: (Int?) -> Unit,
    onEmojiChange: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Preview(name, autoKey, colorIndex, emoji)
        SectionTitle(
            title = stringResource(Res.string.project_look_colour),
            onRemove = colorIndex?.let { { onColorChange(null) } },
            removeTag = "project_look_remove_colour",
        )
        ColourGrid(colorIndex?.mod(GistiColors.ProjectColorCount), onColorChange)
        SectionTitle(
            title = stringResource(Res.string.project_look_emoji),
            onRemove = emoji?.let { { onEmojiChange(null) } },
            removeTag = "project_look_remove_emoji",
        )
        OwnEmojiField(emoji.takeIf { it !in ProjectLookEmoji }, onEmojiChange)
        EmojiGrid(emoji, onEmojiChange)
    }
}

@Composable
private fun Preview(name: String, autoKey: Long, colorIndex: Int?, emoji: String?) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Crossfade(targetState = colorIndex to emoji, label = "projectLookPreview") { (colour, glyph) ->
            ProjectMark(colorIndex = colour, emoji = glyph, autoKey = autoKey, size = 64.dp)
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = name,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(Res.string.project_look_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SectionTitle(title: String, onRemove: (() -> Unit)?, removeTag: String) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        if (onRemove != null) {
            TextButton(onClick = onRemove, modifier = Modifier.testTag(removeTag)) {
                Text(stringResource(Res.string.project_look_remove))
            }
        }
    }
}

@Composable
private fun ColourGrid(chosen: Int?, onColorChange: (Int?) -> Unit) {
    val names = listOf(
        Res.string.project_colour_0,
        Res.string.project_colour_1,
        Res.string.project_colour_2,
        Res.string.project_colour_3,
        Res.string.project_colour_4,
        Res.string.project_colour_5,
        Res.string.project_colour_6,
        Res.string.project_colour_7,
    )
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        (0 until GistiColors.ProjectColorCount).chunked(ColourColumns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { index ->
                    val selected = index == chosen
                    val label = stringResource(names[index])
                    val ring = MaterialTheme.colorScheme.onSurface
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("project_look_colour_$index")
                            .clip(CircleShape)
                            .selectable(selected = selected, role = Role.RadioButton) {
                                onColorChange(if (selected) null else index)
                            }
                            .semantics { contentDescription = label }
                            // 2dp ring, 2dp gap, then the fill.
                            .then(if (selected) Modifier.border(2.dp, ring, CircleShape).padding(4.dp) else Modifier)
                            .background(GistiColors.projectSolid(0L, index), CircleShape),
                    ) {
                        if (selected) {
                            Icon(
                                imageVector = GistiIcons.Check,
                                contentDescription = null,
                                tint = GistiColors.onSolid,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * A field that takes one emoji from the keyboard: the LAST emoji grapheme typed, then the keyboard
 * closes. Text without an emoji stays in the field with an explanation under it.
 *
 * @param current the chosen emoji when the grid does not hold it; shown at the start of the field.
 */
@Composable
private fun OwnEmojiField(current: String?, onEmojiChange: (String?) -> Unit) {
    var draft by remember { mutableStateOf("") }
    val rejected = draft.isNotBlank()
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val hint = stringResource(Res.string.project_look_own)
    val textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface)
    Column {
        BasicTextField(
            value = draft,
            onValueChange = { typed ->
                val picked = lastEmoji(typed)
                if (picked != null) {
                    draft = ""
                    onEmojiChange(picked)
                    keyboard?.hide()
                    focus.clearFocus()
                } else {
                    draft = typed
                }
            },
            singleLine = true,
            textStyle = textStyle,
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("project_look_emoji_field")
                .semantics { contentDescription = hint },
            decorationBox = { field ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .heightIn(min = 52.dp)
                        .background(AppSurface.recessed(), CircleShape)
                        .padding(horizontal = 16.dp),
                ) {
                    if (current != null) {
                        val aware = rememberEmojiAwareText(current)
                        Text(aware.text, fontFamily = aware.fontFamily, style = MaterialTheme.typography.titleLarge)
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.Keyboard,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Box(Modifier.weight(1f)) {
                        if (draft.isEmpty()) {
                            Text(
                                text = hint,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        field()
                    }
                }
            },
        )
        if (rejected) {
            Text(
                text = stringResource(Res.string.project_look_emoji_only),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier
                    .padding(start = 16.dp, top = 4.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}

@Composable
private fun EmojiGrid(chosen: String?, onEmojiChange: (String?) -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(Modifier.selectableGroup()) {
        ProjectLookEmoji.chunked(EmojiColumns).forEachIndexed { rowIndex, row ->
            Row {
                row.forEachIndexed { column, glyph ->
                    val selected = glyph == chosen
                    val aware = rememberEmojiAwareText(glyph)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("project_look_emoji_${rowIndex * EmojiColumns + column}")
                            .clip(shape)
                            .selectable(selected = selected, role = Role.RadioButton) {
                                onEmojiChange(if (selected) null else glyph)
                            }
                            .then(
                                if (selected) {
                                    Modifier
                                        .background(MaterialTheme.colorScheme.primaryContainer)
                                        .border(2.dp, MaterialTheme.colorScheme.primary, shape)
                                } else {
                                    Modifier
                                },
                            ),
                    ) {
                        // 28dp glyph whatever the font scale: the cell is fixed.
                        val size = with(LocalDensity.current) { 28.dp.toSp() }
                        Text(aware.text, fontFamily = aware.fontFamily, fontSize = size, lineHeight = size * 1.2f, maxLines = 1)
                    }
                }
                repeat(EmojiColumns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

private const val SheetHeightFraction = 0.88f
private const val ColourColumns = 4
private const val EmojiColumns = 6

/** The grid of [ProjectLookSheet], in order. All exist since Android 7. */
val ProjectLookEmoji: List<String> = (
    "🛒 🥕 🍳 ☕ 🎂 🎁 🏠 🛋️ 🔧 🌱 🐶 🐱 👶 💼 💻 📚 🎓 ✏️ 💊 🏃 💪 ⚽ 🎮 🎬 " +
        "🎵 ✈️ 🎒 🚗 🏖️ ⛺ 📷 💰 🛠️ ❤️ ⭐ 🔥"
    ).split(" ")
