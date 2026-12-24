package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai

import aichecklists.core.designsystem.generated.resources.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButton
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButtonText
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButtonTonal
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppTextField
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapeTokens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTileColors
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileSize
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DESK_AI_PROMPT_MAX
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiAccent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiAction
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiDraftUi
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiDrawing
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiMeasure
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiObject
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiPhase
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiSource
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiStudioUi
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.takeCodePoints
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.label
import org.jetbrains.compose.resources.stringResource

internal const val DESK_AI_BAR_TAG = "desk_ai_bar"

/** A draft is in front of the user: its bar takes the place of the bottom plate and the desk steps back. */
internal val DeskAiStudioUi.showsBar: Boolean
    get() = open && (phase is DeskAiPhase.Draft || phase is DeskAiPhase.Editing)

/**
 * The bar of a draft, in the slot of the edit bar: the question, the Change panel, or "Changing the widget". There is
 * no scrim, so the tile above changes live. The host paints the system-navigation strip below it.
 *
 * @param changing the Change panel is open (UI-local).
 * @param words the words of that panel. A host that can move the bar (the shell's slot or the page) holds them itself.
 */
@Composable
internal fun DeskAiBar(
    studio: DeskAiStudioUi,
    changing: Boolean,
    onChanging: (Boolean) -> Unit,
    onAction: (DeskAiAction) -> Unit,
    onPickDate: () -> Unit,
    modifier: Modifier = Modifier,
    words: DeskAiWords = rememberDeskAiWords(),
) {
    val phase = studio.phase
    LaunchedEffect(phase) { words.follow(phase) }
    Column(
        modifier
            .fillMaxWidth()
            .testTag(DESK_AI_BAR_TAG)
            .clip(AppShapeTokens.SheetTop)
            .background(AppSurface.bottomChrome())
            // The slot does not know the keyboard; the strip under the bar already covers the navigation bar.
            .windowInsetsPadding(WindowInsets.ime.exclude(WindowInsets.navigationBars))
            .padding(horizontal = AppDimens.SpacingLg, vertical = AppDimens.SpacingMd),
        verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingMd),
    ) {
        when (phase) {
            is DeskAiPhase.Editing -> Busy(onCancel = { onAction(DeskAiAction.Discard) })
            is DeskAiPhase.Draft ->
                if (changing) {
                    ChangePanel(studio, phase.draft, words, { onChanging(false) }, onAction, onPickDate)
                } else {
                    Question(phase.draft, { onChanging(true) }, onAction)
                }
            else -> Unit
        }
    }
}

/**
 * The words of the Change panel. Nobody else has them, so they are saved here: they outlive the panel, the way the bar
 * is shown and the Activity. A change that did not happen gives them back, one that did takes them.
 */
@Stable
internal class DeskAiWords private constructor(text: String, private var asked: String?) {
    constructor() : this("", null)

    var text: String by mutableStateOf(text)
        private set

    fun type(value: String) {
        text = value.takeCodePoints(DESK_AI_PROMPT_MAX)
    }

    fun clear() {
        text = ""
        asked = null
    }

    /** [asked] is the recipe the words were sent for: the answer may come while there is no screen to see it. */
    fun follow(phase: DeskAiPhase) {
        when (phase) {
            is DeskAiPhase.Editing -> asked = phase.previous.tile.recipe.toString()
            is DeskAiPhase.Draft -> {
                val before = asked ?: return
                if (phase.draft.tile.recipe.toString() != before) text = ""
                asked = null
            }
            else -> Unit
        }
    }

    companion object {
        val Saver = listSaver<DeskAiWords, String?>(save = { listOf(it.text, it.asked) }, restore = { DeskAiWords(it[0].orEmpty(), it[1]) })
    }
}

@Composable
internal fun rememberDeskAiWords(): DeskAiWords = rememberSaveable(saver = DeskAiWords.Saver) { DeskAiWords() }

@Composable
private fun Busy(onCancel: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
            BarTitle(stringResource(Res.string.desk_ai_changing))
            BarLine(stringResource(Res.string.desk_ai_changing_line))
        }
        AppButtonText(stringResource(Res.string.cancel), onCancel, Modifier.testTag("desk_ai_cancel"))
    }
}

@Composable
private fun Question(draft: DeskAiDraftUi, onChange: () -> Unit, onAction: (DeskAiAction) -> Unit) {
    val focus = remember { FocusRequester() }
    // A screen reader goes on from the question, not from the place that has just disappeared.
    LaunchedEffect(Unit) { focus.requestFocus() }
    val canPickList = draft.tile.recipe?.source == DeskAiSource.List
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(
            Modifier
                .weight(1f)
                .clip(MaterialTheme.shapes.small)
                .focusRequester(focus)
                .then(
                    if (canPickList) {
                        Modifier.clickable(onClickLabel = stringResource(Res.string.desk_tile_choose_list), role = Role.Button) { onAction(DeskAiAction.OpenLists) }
                    } else {
                        Modifier.focusable()
                    },
                )
                .testTag("desk_ai_source")
                .heightIn(min = 48.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            BarTitle(stringResource(Res.string.desk_ai_keep_question))
            BarLine(draft.sourceLine(), if (canPickList) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
        }
        AppButtonText(stringResource(Res.string.desk_ai_discard), { onAction(DeskAiAction.Discard) }, Modifier.testTag("desk_ai_discard"))
    }
    SizeTrack(draft.size) { onAction(DeskAiAction.Restyle(size = it)) }
    val change = @Composable { width: Modifier -> AppButtonTonal(stringResource(Res.string.desk_ai_change), onChange, width.testTag("desk_ai_change")) }
    val keep = @Composable { width: Modifier ->
        AppButton(stringResource(Res.string.desk_ai_keep), { onAction(DeskAiAction.Keep) }, width.testTag("desk_ai_keep"), enabled = draft.canKeep)
    }
    if (largeFont()) {
        Column(verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingSm)) {
            keep(Modifier.fillMaxWidth())
            change(Modifier.fillMaxWidth())
        }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMd), verticalAlignment = Alignment.CenterVertically) {
            change(Modifier.weight(1f))
            keep(Modifier.weight(1.3f))
        }
    }
}

/** Two buttons side by side would break their words. */
@Composable
private fun largeFont(): Boolean = LocalDensity.current.fontScale > 1.2f

@Composable
private fun BarTitle(text: String) = Text(
    text,
    style = MaterialTheme.typography.titleMedium,
    fontWeight = FontWeight.Bold,
    color = MaterialTheme.colorScheme.onSurface,
    modifier = Modifier.semantics { heading() },
)

@Composable
private fun BarLine(text: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) =
    Text(text, style = MaterialTheme.typography.bodyMedium, color = color, maxLines = 2)

/** Square or Large in one recessed track, each with its footprint. */
@Composable
private fun SizeTrack(size: DeskTileSize, onPick: (DeskTileSize) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clip(AppShapeTokens.Button).background(AppSurface.recessed()).selectableGroup(),
    ) {
        DeskTileKind.AiWidget.sizes.forEach { option ->
            val selected = option == size
            Row(
                Modifier
                    .weight(1f)
                    .clip(AppShapeTokens.Button)
                    .then(if (selected) Modifier.background(AppSurface.card()).border(2.dp, scheme.onSurface, AppShapeTokens.Button) else Modifier)
                    .selectable(selected = selected, role = Role.RadioButton) { onPick(option) }
                    .testTag("desk_ai_size_${option.name.lowercase()}")
                    .heightIn(min = 48.dp)
                    .padding(horizontal = AppDimens.SpacingSm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSm, Alignment.CenterHorizontally),
            ) {
                val ink = if (selected) scheme.onSurface else scheme.onSurfaceVariant
                if (!largeFont()) Canvas(Modifier.size(width = if (option.cols == 4) 28.dp else 14.dp, height = 14.dp)) { drawRoundRect(ink, cornerRadius = CornerRadius(3.dp.toPx())) }
                Text(option.label(), style = MaterialTheme.typography.labelLarge, color = ink, modifier = Modifier.weight(1f, fill = false))
            }
        }
    }
}

// ─── What to change ─────────────────────────────────────────────────────────

/** Colour, object and day are free and at once; words cost credits and need the button. */
@Composable
private fun ChangePanel(studio: DeskAiStudioUi, draft: DeskAiDraftUi, words: DeskAiWords, onClose: () -> Unit, onAction: (DeskAiAction) -> Unit, onPickDate: () -> Unit) {
    val recipe = draft.tile.recipe
    val content = draft.tile.content as? DeskAiContent.Ready
    val keyboard = rememberKeyboardUp()
    Column(Modifier.heightIn(max = PanelMaxHeight).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingSm)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { BarTitle(stringResource(Res.string.desk_ai_change_title)) }
            // The row is as high as its button, so the counter adds nothing. Large type leaves no room beside the title.
            if (!largeFont()) DeskAiCounter(words.text)
            IconButton(onClick = onClose, modifier = Modifier.testTag("desk_ai_change_close")) {
                Icon(Icons.Filled.Close, stringResource(Res.string.desk_ai_change_close), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        // With the keyboard up only the words are left, so the tile above stays in sight.
        if (recipe != null && !keyboard) {
            BarLine(stringResource(Res.string.desk_ai_change_hint))
            Row(Modifier.scrollEdgeToEdge(rememberScrollState()).selectableGroup()) {
                DeskAiAccent.entries.forEach { Swatch(it, it == recipe.accent) { onAction(DeskAiAction.Restyle(accent = it)) } }
            }
            if (content != null) {
                val hasTotal = content.total != null || content.goal != null
                val objects = deskAiObjectChoices(recipe.measure, content.drawing, hasTotal, recipe.tileObject.drawnFor(recipe.measure, content.drawing, hasTotal))
                if (objects.size > 1) {
                    Row(Modifier.scrollEdgeToEdge(rememberScrollState()).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingXs)) {
                        objects.forEach { ObjectThumb(it, content.drawing, recipe.accent.colors, it == recipe.tileObject) { onAction(DeskAiAction.Restyle(tileObject = it)) } }
                    }
                }
            }
            if (recipe.measure == DeskAiMeasure.Countdown) {
                AppButtonTonal(stringResource(Res.string.desk_ai_pick_date), onPickDate, Modifier.fillMaxWidth().testTag("desk_ai_change_date"))
            }
        }
        AppTextField(
            value = words.text,
            onValueChange = words::type,
            placeholder = stringResource(Res.string.desk_ai_change_placeholder),
            singleLine = false,
            maxLines = 3,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.testTag("desk_ai_change_field"),
        )
        val rebuild = @Composable { width: Modifier ->
            AppButton(
                stringResource(Res.string.desk_ai_rebuild),
                {
                    // Empty words get their answer from the controller, over the open panel.
                    if (words.text.isNotBlank()) onClose()
                    onAction(DeskAiAction.Edit(words.text))
                },
                width.testTag("desk_ai_rebuild"),
            )
        }
        if (largeFont()) {
            DeskAiPrice(studio.editCost, studio.balance)
            rebuild(Modifier.fillMaxWidth())
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMd)) {
                Box(Modifier.weight(1f)) { DeskAiPrice(studio.editCost, studio.balance) }
                rebuild(Modifier)
            }
        }
    }
}

@Composable
private fun Swatch(accent: DeskAiAccent, selected: Boolean, onClick: () -> Unit) {
    val name = stringResource(accent.nameRes)
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .testTag("desk_ai_color_${accent.wire}")
            .semantics { contentDescription = name }
            .then(if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(accent.colors.ground))
    }
}

@Composable
private fun ObjectThumb(tileObject: DeskAiObject, drawing: DeskAiDrawing, colors: AppTileColors, selected: Boolean, onClick: () -> Unit) {
    val name = stringResource(tileObject.nameRes)
    val shape = RoundedCornerShape(15.dp)
    val outer = RoundedCornerShape(21.dp)
    Box(
        Modifier
            .clip(outer)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .testTag("desk_ai_object_${tileObject.wire}")
            .semantics { contentDescription = name }
            .border(3.dp, if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent, outer)
            .padding(6.dp),
    ) {
        Canvas(Modifier.size(84.dp, 68.dp).clip(shape).background(colors.ground).padding(horizontal = 9.dp, vertical = 9.dp)) {
            // Drawn at the size of the tile and made smaller, so it is the same picture.
            val k = size.width / (THUMB_WIDTH * density)
            scale(k, pivot = Offset.Zero) {
                deskAiShapes(tileObject, drawing, colors, THUMB_WIDTH, size.height / density / k).forEach { drawDeskAiShape(it) }
            }
        }
    }
}

private const val THUMB_WIDTH = 154f

/** Leaves the tile that is being changed in sight on a small phone; the rest scrolls. */
private val PanelMaxHeight = 400.dp
