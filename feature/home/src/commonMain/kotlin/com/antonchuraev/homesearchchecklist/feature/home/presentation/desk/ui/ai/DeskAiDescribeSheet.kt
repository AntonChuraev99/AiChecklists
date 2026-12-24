package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai

import aichecklists.core.designsystem.generated.resources.*
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButton
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButtonText
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppTextField
import com.antonchuraev.homesearchchecklist.desingsystem.components.credits.OutOfCreditsBanner
import com.antonchuraev.homesearchchecklist.desingsystem.components.credits.OutOfCreditsBannerState
import com.antonchuraev.homesearchchecklist.desingsystem.components.credits.OutOfCreditsBannerStyle
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskListChoice
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DESK_AI_PROMPT_MAX
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiAction
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiExample
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiInputProblem
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiPhase
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiStudioUi
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.takeCodePoints
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskTileEnv
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The describe sheet is up: the words are being typed, or they were refused for the lack of credits. */
internal val DeskAiStudioUi.describing: Boolean
    get() = open && (phase is DeskAiPhase.Input || phase is DeskAiPhase.NoCredits)

/**
 * "Your own widget": the words, five examples, the price and one button (DESIGN_SPEC ai-widget-2026-12-23 §3, §10).
 * With the keyboard up the examples leave; what is still too tall scrolls, and the button stays at the foot.
 *
 * @param onReadyMade the free way out of an empty wallet: the widget gallery.
 */
@Composable
internal fun DeskAiDescribeContent(
    studio: DeskAiStudioUi,
    env: DeskTileEnv,
    onAction: (DeskAiAction) -> Unit,
    onReadyMade: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val input = studio.phase as? DeskAiPhase.Input
    val noCredits = studio.phase is DeskAiPhase.NoCredits
    val stored = input?.text ?: (studio.phase as? DeskAiPhase.NoCredits)?.text ?: return
    val field = rememberDeskAiField(stored) { onAction(DeskAiAction.PromptChanged(it)) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(input?.problem) {
        if (input?.problem == DeskAiInputProblem.Empty) focus.requestFocus()
    }
    val keyboard = rememberKeyboardUp()

    Column(modifier.fillMaxWidth().padding(horizontal = AppDimens.SpacingLg)) {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            Text(
                stringResource(Res.string.desk_ai_place_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                stringResource(Res.string.desk_ai_sheet_line),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = AppDimens.SpacingXs, bottom = AppDimens.SpacingMd),
            )
            AppTextField(
                value = field.text,
                onValueChange = field::type,
                placeholder = stringResource(Res.string.desk_ai_placeholder),
                singleLine = false,
                maxLines = 4,
                isError = input?.problem != null,
                errorMessage = input?.problem?.let {
                    stringResource(
                        when (it) {
                            DeskAiInputProblem.Empty -> Res.string.desk_ai_empty
                            DeskAiInputProblem.TooLong -> Res.string.desk_ai_too_long
                            DeskAiInputProblem.Offline -> Res.string.desk_ai_offline_input
                        },
                    )
                },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.heightIn(min = 88.dp).focusRequester(focus).testTag("desk_ai_field"),
            )
            // Its line is always there and stands for the gap below the field, so nothing moves when it appears.
            DeskAiCounter(field.text, Modifier.align(Alignment.End))
            if (!keyboard) {
                Examples(input?.examples ?: DeskAiExample.entries, field.text, env, Modifier) { example, wish ->
                    field.adopt(wish)
                    onAction(DeskAiAction.PickExample(example, wish))
                }
            }
        }
        if (noCredits) {
            OutOfCreditsBanner(
                state = OutOfCreditsBannerState.Free(premiumDailyCredits = null, lowBalance = (studio.balance ?: 0) > 0),
                nudgeKey = 0,
                onCtaClick = { onAction(DeskAiAction.Upgrade) },
                modifier = Modifier.padding(top = AppDimens.SpacingMd).testTag("desk_ai_no_credits"),
                style = OutOfCreditsBannerStyle.Inline(stringResource(Res.string.desk_ai_place_title), studio.buildCost, studio.balance),
            )
        } else {
            DeskAiPrice(studio.buildCost, studio.balance, Modifier.padding(top = AppDimens.SpacingMd))
        }
        // It still tries without credits: the number on the device may be old, the server decides.
        AppButton(
            text = stringResource(if (input?.problem == DeskAiInputProblem.Offline) Res.string.desk_tile_retry else Res.string.desk_ai_build),
            onClick = { onAction(DeskAiAction.Create) },
            modifier = Modifier.fillMaxWidth().padding(top = AppDimens.SpacingSm).testTag("desk_ai_build"),
        )
        if (noCredits) {
            AppButtonText(stringResource(Res.string.desk_ai_ready_made), onReadyMade, Modifier.align(Alignment.CenterHorizontally).testTag("desk_ai_ready_made"))
        }
        Box(Modifier.padding(bottom = AppDimens.SpacingLg))
    }
}

/** "20 credits, 60 left after". Both numbers are served; without them there is no line. */
@Composable
internal fun DeskAiPrice(cost: Int?, balance: Int?, modifier: Modifier = Modifier) {
    if (cost == null) return
    val text = when {
        balance == null -> pluralStringResource(Res.plurals.desk_ai_price_only, cost, cost)
        balance < cost -> pluralStringResource(Res.plurals.desk_ai_price_short, cost, cost, balance)
        else -> pluralStringResource(Res.plurals.desk_ai_price, cost, cost, balance - cost)
    }
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier)
}

/** "285/300" from nine tenths of the limit on; before that an empty line of the same height. */
@Composable
internal fun DeskAiCounter(text: String, modifier: Modifier = Modifier) {
    // Counted the way the text is cut: a surrogate pair is one.
    val length = text.count { !it.isLowSurrogate() }
    val near = length >= DESK_AI_PROMPT_MAX * 9 / 10
    Text(
        if (near) "$length/$DESK_AI_PROMPT_MAX" else "",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        modifier = if (near) modifier else modifier.clearAndSetSemantics {},
    )
}

@Composable
private fun Examples(examples: List<DeskAiExample>, text: String, env: DeskTileEnv, modifier: Modifier, onPick: (DeskAiExample, String) -> Unit) {
    val today = env.rememberToday()
    Row(modifier.scrollEdgeToEdge(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingXs)) {
        examples.forEach { example ->
            val wish = stringResource(example.wishRes)
            val selected = text.trim() == wish
            val outer = RoundedCornerShape(ExampleCorner + RingRoom)
            Box(
                Modifier
                    .testTag("desk_ai_example_${example.name.lowercase()}")
                    .clip(outer)
                    .border(3.dp, if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent, outer)
                    .selectable(selected = selected, role = Role.RadioButton) { onPick(example, wish) }
                    .semantics { contentDescription = wish }
                    .padding(RingRoom),
            ) {
                DeskAiStillTile(example.sample(today), env, EXAMPLE_SCALE)
            }
        }
    }
}

/**
 * A strip of choices that runs to both edges of its sheet and starts level with the text above, inside the sheet's own
 * [AppDimens.SpacingLg]. Each choice keeps [RingRoom] around it for the ring of the chosen one.
 */
internal fun Modifier.scrollEdgeToEdge(state: ScrollState): Modifier = this
    .layout { measurable, constraints ->
        val side = AppDimens.SpacingLg.roundToPx()
        val wide = constraints.maxWidth + side * 2
        val p = measurable.measure(constraints.copy(minWidth = wide, maxWidth = wide))
        layout(constraints.maxWidth, p.height) { p.place(-side, 0) }
    }
    .horizontalScroll(state)
    .padding(horizontal = AppDimens.SpacingLg - RingRoom)

private const val EXAMPLE_SCALE = 0.6f
private val RingRoom = 6.dp

/** The tile's own corner at the scale of the picture. */
private val ExampleCorner = 16.dp

/** The list to count over: "Choose another list" of the draft bar, or a draft whose list is gone. */
@Composable
internal fun DeskAiListsContent(choices: List<DeskListChoice>, onPick: (Long) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = AppDimens.SpacingLg)) {
        Text(
            stringResource(Res.string.desk_gallery_choose_list),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = AppDimens.SpacingLg, vertical = AppDimens.SpacingSm).semantics { heading() },
        )
        if (choices.isEmpty()) {
            Text(
                stringResource(Res.string.desk_projects_empty_title),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = AppDimens.SpacingLg, vertical = AppDimens.SpacingMd),
            )
        }
        choices.forEach { choice ->
            Text(
                choice.name,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable(role = Role.Button) { onPick(choice.checklistId) }
                    .padding(horizontal = AppDimens.SpacingLg, vertical = AppDimens.SpacingMd),
            )
        }
    }
}

// ─── The words ──────────────────────────────────────────────────────────────

/**
 * The words on screen. The controller owns them, but its copy comes back later: a field drawn straight from it would
 * lose letters typed meanwhile. So the field keeps its own and takes the controller's only when that is news: a cut
 * to the limit, or words of a saved draft.
 */
internal class DeskAiField(private val state: MutableState<String>, private val onType: (String) -> Unit) {
    private val echoes = ArrayDeque<String>()
    val text: String get() = state.value

    fun type(value: String) {
        // Cut here as well: when the controller cuts twice to the same words, its state does not change and says nothing.
        adopt(value.takeCodePoints(DESK_AI_PROMPT_MAX))
        onType(value)
    }

    /** Words that go to the controller by another action. */
    fun adopt(value: String) {
        state.value = value
        echoes.addLast(value)
        if (echoes.size > ECHOES_KEPT) echoes.removeFirst()
    }

    fun onStored(value: String) {
        val echo = echoes.indexOf(value)
        if (echo >= 0) repeat(echo + 1) { echoes.removeFirst() } else if (value != state.value) state.value = value
    }

    private companion object {
        const val ECHOES_KEPT = 64
    }
}

@Composable
internal fun rememberDeskAiField(stored: String, onType: (String) -> Unit): DeskAiField {
    val text = rememberSaveable { mutableStateOf(stored) }
    val latest by rememberUpdatedState(onType)
    val field = remember { DeskAiField(text) { latest(it) } }
    LaunchedEffect(stored) { field.onStored(stored) }
    return field
}

@Composable
internal fun rememberKeyboardUp(): Boolean {
    val ime = WindowInsets.ime
    val density = LocalDensity.current
    val up by remember(ime, density) { derivedStateOf { ime.getBottom(density) > 0 } }
    return up
}
