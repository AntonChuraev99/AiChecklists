package com.antonchuraev.homesearchchecklist.feature.analyze.presentation

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.analyze_button
import aichecklists.core.designsystem.generated.resources.analyze_cost_and_balance
import aichecklists.core.designsystem.generated.resources.analyze_cost_info
import aichecklists.core.designsystem.generated.resources.analyze_cost_too_high
import aichecklists.core.designsystem.generated.resources.chat_out_of_credits_premium_title
import aichecklists.core.designsystem.generated.resources.credits_display
import aichecklists.core.designsystem.generated.resources.credits_get_more
import aichecklists.core.designsystem.generated.resources.credits_refill_info
import aichecklists.core.designsystem.generated.resources.drawer_sign_in
import aichecklists.core.designsystem.generated.resources.fill_via_ai_title
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButton
import com.antonchuraev.homesearchchecklist.desingsystem.containers.PlateContentMaxWidth
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * What the form says about credits. [important] is the sentence that changes what the user can do and
 * is not grey; [quiet] is the ordinary price.
 */
internal class CreditsLines(val important: String?, val quiet: String?) {
    val all: List<String> get() = listOfNotNull(important, quiet)
}

/** The price and the balance in one sentence, from the served config and the wallet, never from a literal. */
@Composable
internal fun creditsLines(state: AnalyzeScreenState): CreditsLines {
    val cost = state.aiActionCost
    val balance = state.spendableCredits
    return when (state.creditsWayOut) {
        CreditsWayOut.DailyRefill -> CreditsLines(
            important = stringResource(Res.string.chat_out_of_credits_premium_title),
            quiet = stringResource(Res.string.credits_refill_info),
        )
        CreditsWayOut.GetMore, CreditsWayOut.SignIn -> CreditsLines(
            important = cost?.let {
                // "Fill via AI" fills a list that is already there.
                val sentence = if (state.isFillMode) Res.plurals.analyze_cost_and_balance else Res.plurals.analyze_cost_too_high
                pluralStringResource(sentence, it, it, balance)
            },
            quiet = null,
        )
        null -> CreditsLines(
            important = null,
            quiet = when {
                cost != null && state.isBalanceKnown ->
                    pluralStringResource(Res.plurals.analyze_cost_and_balance, cost, cost, balance)
                // One half is not known yet: say the other, never a made-up number.
                cost != null -> stringResource(Res.string.analyze_cost_info, cost)
                state.isBalanceKnown -> stringResource(Res.string.credits_display, balance)
                else -> null
            },
        )
    }
}

@Composable
internal fun CreditsText(lines: CreditsLines, modifier: Modifier = Modifier, textAlign: TextAlign = TextAlign.Center) {
    lines.important?.let {
        Text(
            text = it,
            style = MaterialTheme.typography.bodyMedium.copy(lineBreak = LineBreak.Heading),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = textAlign,
            modifier = modifier.fillMaxWidth(),
        )
    }
    lines.quiet?.let {
        Text(
            text = it,
            style = MaterialTheme.typography.bodyMedium.copy(lineBreak = LineBreak.Heading),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = textAlign,
            modifier = modifier.fillMaxWidth(),
        )
    }
}

/** The form's one solid button: "Make a list", or the way to the credits it needs. */
@Composable
internal fun EditingButton(
    state: AnalyzeScreenState,
    onIntent: (AnalyzeScreenIntent) -> Unit,
    onRequestSignIn: () -> Unit,
) {
    val fill = Modifier.fillMaxWidth()
    when (state.creditsWayOut) {
        null -> AppButton(
            text = stringResource(if (state.isFillMode) Res.string.fill_via_ai_title else Res.string.analyze_button),
            onClick = { onIntent(AnalyzeScreenIntent.OnAnalyzeClick) },
            modifier = fill.testTag("analyze_analyze_button"),
        )
        CreditsWayOut.GetMore -> AppButton(
            text = stringResource(Res.string.credits_get_more),
            onClick = { onIntent(AnalyzeJobIntent.OnUpgradeClick) },
            modifier = fill.testTag("analyze_get_credits"),
        )
        CreditsWayOut.SignIn -> AppButton(
            text = stringResource(Res.string.drawer_sign_in),
            onClick = onRequestSignIn,
            modifier = fill.testTag("analyze_sign_in"),
        )
        CreditsWayOut.DailyRefill -> Unit
    }
}

/** From this font scale on only the main button stays pinned. */
internal const val ONLY_BUTTON_PINNED_FONT_SCALE = 2f

/** Most lines one pinned sentence may take before it moves onto the page. */
private const val MAX_PINNED_LINES = 2

/** Whether [texts] may stand over the pinned button; otherwise the caller puts them on the page. */
@Composable
internal fun staysPinned(texts: List<String>): Boolean {
    val density = LocalDensity.current
    if (density.fontScale >= ONLY_BUTTON_PINNED_FONT_SCALE) return false
    val style = MaterialTheme.typography.bodyMedium
    val measurer = rememberTextMeasurer()
    val width = with(density) {
        minOf(
            LocalWindowInfo.current.containerSize.width - (AppDimens.ScreenPaddingHorizontal * 2).roundToPx(),
            PlateContentMaxWidth.roundToPx(),
        ).coerceAtLeast(0)
    }
    return remember(texts, style, density, width) {
        texts.all { measurer.measure(it, style, constraints = Constraints(maxWidth = width)).lineCount <= MAX_PINNED_LINES }
    }
}
