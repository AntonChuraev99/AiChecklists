package com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.deskseed

import aichecklists.core.designsystem.generated.resources.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButton
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppRoundCheckbox
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppTextField
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.desk.DeskStarterCategory
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.components.OnboardingTopBar
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * The six Q1 cards (DESIGN_SPEC §5.7, A1 vector illustrations) — exactly the seed's
 * [DeskStarterCategory] entries, in its order; this enum only adds the label, the mini-tile name and
 * the art. [key] is the persisted hand-off value (`desk_onboarding_picks`, FEATURE_SPEC §9).
 */
enum class OnboardingCategory(
    val starter: DeskStarterCategory,
    val labelRes: StringResource,
    val starterRes: StringResource,
    val art: DrawableResource,
) {
    Study(DeskStarterCategory.StudyExams, Res.string.onb_cat_study, Res.string.onb_starter_study, Res.drawable.onb_cat_study),
    Work(DeskStarterCategory.WorkProjects, Res.string.onb_cat_work, Res.string.onb_starter_work, Res.drawable.onb_cat_work),
    Home(DeskStarterCategory.HomeGroceries, Res.string.onb_cat_home, Res.string.onb_starter_home, Res.drawable.onb_cat_home),
    Fitness(DeskStarterCategory.Fitness, Res.string.onb_cat_fitness, Res.string.onb_starter_fitness, Res.drawable.onb_cat_fitness),
    Travel(DeskStarterCategory.TravelPacking, Res.string.onb_cat_travel, Res.string.onb_starter_travel, Res.drawable.onb_cat_travel),
    Routines(DeskStarterCategory.DailyRoutines, Res.string.onb_cat_routines, Res.string.onb_starter_routines, Res.drawable.onb_cat_routines),
    ;

    val key: String get() = starter.key

    companion object {
        fun of(starter: DeskStarterCategory): OnboardingCategory = entries.first { it.starter == starter }
    }
}

/** Q2 "Remind me" day chips. */
enum class OnboardingRemindDay { Today, Tomorrow, None }

/** Q2 verb chips; the ViewModel inserts the verb and keeps the cursor. */
enum class OnboardingVerb(val labelRes: StringResource) {
    Call(Res.string.onb_q2_verb_call),
    Buy(Res.string.onb_q2_verb_buy),
    Pay(Res.string.onb_q2_verb_pay),
    Book(Res.string.onb_q2_verb_book),
}

/** Most categories Q1 accepts (DESIGN_SPEC §5.7 "Pick up to three"). */
const val ONBOARDING_MAX_PICKS: Int = 3

// ─── Q1 ─────────────────────────────────────────────────────────────────────

/**
 * Q1 "What do you want to keep on top of?" — 2×3 category cards, the live mini Home, a sticky
 * "Continue" (the screen's one filled button). Stateless: selection and the limit helper come in.
 *
 * @param picks in pick order (the mini Home lists them in that order).
 * @param limitReached a fourth tap was refused — shows the polite helper line.
 */
@Composable
fun OnboardingDeskQ1Content(
    picks: List<OnboardingCategory>,
    limitReached: Boolean,
    onToggle: (OnboardingCategory) -> Unit,
    onContinue: () -> Unit,
    onBack: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
    stepIndex: Int = 1,
    stepCount: Int = 2,
) {
    OnboardingSeedScaffold(
        stepIndex = stepIndex,
        stepCount = stepCount,
        onBack = onBack,
        onSkip = onSkip,
        cta = stringResource(Res.string.onb_q1_continue),
        onCta = onContinue,
        modifier = modifier,
    ) {
        SeedTitle(stringResource(Res.string.onb_q1_title), stringResource(Res.string.onb_q1_body))
        Spacer(Modifier.height(16.dp))
        // Two abreast leaves ~68dp for "groceries" at 360dp; past 1.3× a card gets the full row so no
        // label breaks inside a word.
        val perRow = if (LocalDensity.current.fontScale > 1.3f) 1 else 2
        OnboardingCategory.entries.chunked(perRow).forEach { pair ->
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { cat ->
                    CategoryCard(cat, selected = cat in picks, onClick = { onToggle(cat) }, modifier = Modifier.weight(1f))
                }
            }
        }
        if (limitReached) {
            Text(
                stringResource(Res.string.onb_q1_limit),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            stringResource(Res.string.onb_q1_preview),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        MiniHome(miniHomeTiles(picks))
    }
}

@Composable
private fun CategoryCard(cat: OnboardingCategory, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier
            .heightIn(min = 72.dp)
            .background(AppSurface.card(), shape)
            .border(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, shape)
            .toggleable(value = selected, role = Role.Checkbox, onValueChange = { onClick() })
            .padding(start = 10.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(painterResource(cat.art), contentDescription = null, modifier = Modifier.size(36.dp).alpha(0.85f))
        Spacer(Modifier.width(8.dp))
        Text(
            stringResource(cat.labelRes),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Medium,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(6.dp))
        AppRoundCheckbox(checked = selected)
    }
}

// ─── Q2 ─────────────────────────────────────────────────────────────────────

/**
 * Q2 "One thing to do" — the task field with verb chips, Today / Tomorrow / No reminder, the time chip
 * (only with a day), the notification explainer (only with a time), the mini Home with the item in
 * the hero, and "Add and remind me" ("Add" with No reminder).
 *
 * @param timeText the chosen time, already formatted ("09:00").
 * @param showEmptyError the user pressed Add with an empty field.
 */
@Composable
fun OnboardingDeskQ2Content(
    task: String,
    onTaskChange: (String) -> Unit,
    day: OnboardingRemindDay,
    timeText: String,
    showEmptyError: Boolean,
    picks: List<OnboardingCategory>,
    onVerb: (OnboardingVerb) -> Unit,
    onDay: (OnboardingRemindDay) -> Unit,
    onTimeClick: () -> Unit,
    onAdd: () -> Unit,
    onBack: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
    stepIndex: Int = 2,
    stepCount: Int = 2,
) {
    val noReminder = day == OnboardingRemindDay.None
    OnboardingSeedScaffold(
        stepIndex = stepIndex,
        stepCount = stepCount,
        onBack = onBack,
        onSkip = onSkip,
        cta = stringResource(if (noReminder) Res.string.onb_q2_cta_no_reminder else Res.string.onb_q2_cta),
        onCta = onAdd,
        modifier = modifier,
    ) {
        SeedTitle(stringResource(Res.string.onb_q2_title), stringResource(Res.string.onb_q2_body))
        Spacer(Modifier.height(16.dp))
        AppTextField(
            value = task,
            onValueChange = onTaskChange,
            label = stringResource(Res.string.onb_q2_field),
            isError = showEmptyError,
            errorMessage = if (showEmptyError) stringResource(Res.string.onb_q2_empty_error) else null,
            modifier = Modifier.fillMaxWidth(),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OnboardingVerb.entries.forEach { verb ->
                AssistChip(onClick = { onVerb(verb) }, label = { Text(stringResource(verb.labelRes)) })
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(stringResource(Res.string.onb_q2_remind), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                OnboardingRemindDay.Today to Res.string.onb_q2_today,
                OnboardingRemindDay.Tomorrow to Res.string.onb_q2_tomorrow,
                OnboardingRemindDay.None to Res.string.onb_q2_none,
            ).forEach { (value, label) ->
                val selected = day == value
                FilterChip(
                    selected = selected,
                    onClick = { onDay(value) },
                    label = { Text(stringResource(label)) },
                    leadingIcon = if (selected) {
                        { Icon(Icons.Filled.Check, null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
                    } else {
                        null
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                )
            }
        }
        if (!noReminder) {
            val a11y = stringResource(Res.string.onb_q2_time_a11y, timeText)
            AssistChip(
                onClick = onTimeClick,
                label = { Text(timeText) },
                trailingIcon = { Icon(Icons.Filled.ArrowDropDown, null) },
                modifier = Modifier.semantics { contentDescription = a11y },
            )
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(AppSurface.recessed(), RoundedCornerShape(16.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.NotificationsNone, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(12.dp))
                Text(stringResource(Res.string.onb_q2_notify_explainer), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(stringResource(Res.string.onb_q2_preview), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        val heroTitle = stringResource(if (day == OnboardingRemindDay.Tomorrow) Res.string.desk_tile_tomorrow else Res.string.desk_tile_today)
        val heroLine = task.trim().takeIf { it.isNotEmpty() }?.let { text ->
            if (noReminder) text else stringResource(Res.string.desk_row_meta, text, timeText)
        }
        MiniHome(miniHomeTiles(picks, heroTitle = heroTitle, heroLine = heroLine))
    }
}

// ─── Shared chrome ──────────────────────────────────────────────────────────

/** Top bar · scrolling body · sticky CTA, edge-to-edge (rule `designsystem`: no AppScaffold here). */
@Composable
private fun OnboardingSeedScaffold(
    stepIndex: Int,
    stepCount: Int,
    onBack: () -> Unit,
    onSkip: () -> Unit,
    cta: String,
    onCta: () -> Unit,
    modifier: Modifier,
    body: @Composable ColumnScope.() -> Unit,
) {
    Box(
        modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.material3.LocalContentColor provides MaterialTheme.colorScheme.onSurface,
        ) {
        Column(Modifier.widthIn(max = 600.dp).fillMaxSize()) {
            OnboardingTopBar(
                stepIndex = stepIndex,
                stepCount = stepCount,
                showBack = true,
                enabled = true,
                onBack = onBack,
                onSkip = onSkip,
            )
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = AppDimens.ScreenPaddingHorizontal),
                content = body,
            )
            AppButton(
                text = cta,
                onClick = onCta,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppDimens.ScreenPaddingHorizontal, vertical = 12.dp),
            )
        }
        }
    }
}

@Composable
private fun SeedTitle(title: String, body: String) {
    Text(
        title,
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 8.dp).semantics { heading() },
    )
    Spacer(Modifier.height(6.dp))
    Text(body, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
