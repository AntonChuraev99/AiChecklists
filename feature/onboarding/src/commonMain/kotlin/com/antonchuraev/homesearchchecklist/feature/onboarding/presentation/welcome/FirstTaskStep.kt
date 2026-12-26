package com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.empty_first_row
import aichecklists.core.designsystem.generated.resources.empty_start_body
import aichecklists.core.designsystem.generated.resources.onboarding_example_a11y
import aichecklists.core.designsystem.generated.resources.onboarding_example_plants_time
import aichecklists.core.designsystem.generated.resources.onboarding_examples_title
import aichecklists.core.designsystem.generated.resources.onboarding_first_task_placeholder
import aichecklists.core.designsystem.generated.resources.onboarding_start_goal
import aichecklists.core.designsystem.generated.resources.onboarding_start_goal_caption
import aichecklists.core.designsystem.generated.resources.onboarding_start_link
import aichecklists.core.designsystem.generated.resources.onboarding_start_sample
import aichecklists.core.designsystem.generated.resources.onboarding_start_sample_caption
import aichecklists.core.designsystem.generated.resources.onboarding_start_source
import aichecklists.core.designsystem.generated.resources.onboarding_start_source_caption
import aichecklists.core.designsystem.generated.resources.onboarding_start_talk
import aichecklists.core.designsystem.generated.resources.onboarding_start_talk_caption
import aichecklists.core.designsystem.generated.resources.onboarding_start_title
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.core.common.api.currentTimeMillis
import com.antonchuraev.homesearchchecklist.desingsystem.components.CaptureDockOverlay
import com.antonchuraev.homesearchchecklist.desingsystem.components.CaptureVoice
import com.antonchuraev.homesearchchecklist.desingsystem.components.QuickCaptureDock
import com.antonchuraev.homesearchchecklist.desingsystem.components.StartActionRow
import com.antonchuraev.homesearchchecklist.desingsystem.components.aboveCaptureDock
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiCloud
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiCloudMood
import com.antonchuraev.homesearchchecklist.desingsystem.components.groupEdgePadding
import com.antonchuraev.homesearchchecklist.desingsystem.components.groupPositionOf
import com.antonchuraev.homesearchchecklist.desingsystem.components.groupSegment
import com.antonchuraev.homesearchchecklist.desingsystem.components.GroupPosition
import com.antonchuraev.homesearchchecklist.desingsystem.components.isScreenReaderOn
import com.antonchuraev.homesearchchecklist.desingsystem.containers.AdaptiveSheetOrDialog
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDensity
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapeTokens
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.CaptureChips
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.DraftDueSheetHost
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.dueLeadLabel
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.smartAddHighlightRange
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.components.FirstTaskTopBar
import kotlin.time.Instant
import kotlinx.coroutines.delay
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The first screen: "What do you want to remember?", three examples, and the app's own task field
 * (SPEC first-minutes-2026-12-25 §3, §14).
 *
 * The field is the shared [QuickCaptureDock] in its [CaptureDockOverlay], which owns the keyboard and
 * navigation-bar insets: nothing here may add `imePadding` of its own.
 *
 * @param nowMillis fixed by the screenshot tests; null = the clock, read again every minute.
 */
@Composable
internal fun FirstTaskStep(
    state: OnboardingUiState,
    onIntent: (OnboardingIntent) -> Unit,
    window: OnboardingWindow,
    snackbarHostState: SnackbarHostState,
    voice: CaptureVoice,
    nowMillis: Long? = null,
) {
    val now = nowMillis ?: rememberMinute()
    val autofocus = !window.heightCompact && !isScreenReaderOn()
    val withKeyboard = rememberKeyboardLayout(expected = autofocus)
    val reservePx = remember { mutableIntStateOf(0) }
    val bodyReservePx = remember { mutableIntStateOf(0) }
    // Closing the start sheet brings the keyboard back only to a person who had it.
    var sheetTookKeyboard by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
        CaptureDockOverlay(reservePx = reservePx, pageReservePx = bodyReservePx) {
            QuickCaptureDock(
                text = state.inputText,
                onTextChange = { onIntent(OnboardingIntent.OnInputChanged(it)) },
                onAdd = { onIntent(OnboardingIntent.OnFirstTaskSend) },
                placeholder = stringResource(Res.string.onboarding_first_task_placeholder),
                highlightRange = state.draft.smartAddHighlightRange(),
                inputSuspended = state.due.plannerExpanded || (state.isStartSheetOpen && sheetTookKeyboard),
                voice = voice,
                autofocus = autofocus,
                autofocusDelayMillis = SETTLE_MS,
                seam = false,
                chips = {
                    if (state.inputText.isNotBlank()) {
                        CaptureChips(
                            draft = state.draft,
                            due = state.due,
                            onDue = { onIntent(OnboardingIntent.OnDue(it)) },
                            onImportant = { onIntent(OnboardingIntent.OnImportantToggle) },
                            // There is one list so far, and the chat is a row of the start sheet.
                            target = null,
                            onTarget = {},
                            onAskGisti = null,
                            onSource = {},
                            nowMillis = now,
                        )
                    }
                },
            )
        }
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal)),
        ) {
            FirstTaskTopBar(
                canSignIn = !state.isSignedIn,
                isSigningIn = state.isSigningIn,
                isSkipPending = state.isSkipPending,
                enabled = !state.isBusy,
                skipEnabled = !state.isBusy || state.isTranscribing,
                onSignIn = { onIntent(OnboardingIntent.OnSignInClick) },
                onSkip = { onIntent(OnboardingIntent.OnSkip) },
            )
            BoxWithConstraints(Modifier.weight(1f)) {
                val viewportPx = constraints.maxHeight
                FirstTaskContent(
                    state = state,
                    onIntent = onIntent,
                    onOpenStartSheet = {
                        sheetTookKeyboard = withKeyboard
                        onIntent(OnboardingIntent.OnStartSheetOpen)
                    },
                    window = window,
                    withKeyboard = withKeyboard,
                    nowMillis = now,
                    // Read in the measure pass: the keyboard moves the dock on every frame.
                    freePx = { (viewportPx - reservePx.intValue).coerceAtLeast(0) },
                    reservePx = { reservePx.intValue },
                )
            }
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).aboveCaptureDock { reservePx.intValue },
        )
    }

    DraftDueSheetHost(draft = state.draft, due = state.due, onIntent = { onIntent(OnboardingIntent.OnDue(it)) })
    if (state.isStartSheetOpen) {
        AdaptiveSheetOrDialog(onDismiss = { onIntent(OnboardingIntent.OnStartSheetDismiss) }) {
            StartSheetContent(onIntent)
        }
    }
}

@Composable
private fun FirstTaskContent(
    state: OnboardingUiState,
    onIntent: (OnboardingIntent) -> Unit,
    onOpenStartSheet: () -> Unit,
    window: OnboardingWindow,
    withKeyboard: Boolean,
    nowMillis: Long,
    freePx: () -> Int,
    reservePx: () -> Int,
) {
    val fontScale = LocalDensity.current.fontScale
    val twoColumns = window.medium && window.heightCompact
    val head: @Composable () -> Unit = {
        FirstTaskHead(
            beside = withKeyboard,
            cloud = when {
                window.heightCompact -> null
                !withKeyboard -> CloudLarge
                window.tall && fontScale < LARGE_FONT -> CloudSmall
                else -> null
            },
            promise = !(withKeyboard && fontScale >= HUGE_FONT),
        )
    }
    val examples: @Composable () -> Unit = {
        OnboardingExample.entries.forEachIndexed { index, example ->
            ExampleRow(
                example = example,
                nowMillis = nowMillis,
                stacked = fontScale >= LARGE_FONT,
                enabled = !state.isBusy && state.canTakeExample,
                position = groupPositionOf(index, OnboardingExample.entries.size),
                onClick = { onIntent(OnboardingIntent.OnExampleClick(example)) },
            )
        }
    }
    val header: @Composable () -> Unit = {
        Text(
            text = stringResource(Res.string.onboarding_examples_title),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(horizontal = AppDensity.GroupRowPaddingHorizontal)
                .padding(bottom = AppDimens.SpacingSm)
                .semantics { heading() },
        )
    }
    val link: @Composable () -> Unit = {
        StartLink(
            enabled = !state.isBusy,
            airAbove = fontScale >= HUGE_LINK_FONT,
            onClick = onOpenStartSheet,
        )
    }
    val most = if (withKeyboard && fontScale >= HUGE_FONT) 1 else OnboardingExample.entries.size

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .aboveReserve(reservePx),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (twoColumns) {
            Row(
                modifier = Modifier
                    .widthIn(max = window.contentMaxWidth.coerceAtLeast(TwoColumnsWidth))
                    .padding(horizontal = AppDimens.ScreenPaddingHorizontal),
                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingXl),
            ) {
                Column(Modifier.weight(1f).padding(top = AppDimens.SpacingLg)) {
                    head()
                    link()
                }
                ExamplesColumn(Modifier.weight(1f), head = {}, header, examples, link = {}, most, centred = false) { Int.MAX_VALUE }
            }
        } else {
            ExamplesColumn(
                modifier = Modifier
                    .widthIn(max = ContentWidth)
                    .padding(horizontal = AppDimens.ScreenPaddingHorizontal),
                head = head,
                header = header,
                examples = examples,
                link = link,
                most = most,
                linkGivesWay = state.inputText.isNotBlank(),
                centred = !withKeyboard,
                freePx = freePx,
            )
        }
    }
}

/**
 * The question, the examples and the link, one under another. As many examples as fit into [freePx], at
 * least one and at most [most]: the link has to stay in sight. When even one example leaves no room for it, the
 * [header] goes: an example reads as one without the word. What does not fit even then scrolls.
 *
 * @param linkGivesWay with a text in the field the chips take height, and it is the link that goes, not the
 *   example just tapped: the text would not go with the person through that link anyway.
 * @param centred without a keyboard the block stands in the middle of the free height, otherwise at the
 *   top, so that nothing moves when the chips appear.
 */
@Composable
private fun ExamplesColumn(
    modifier: Modifier,
    head: @Composable () -> Unit,
    header: @Composable () -> Unit,
    examples: @Composable () -> Unit,
    link: @Composable () -> Unit,
    most: Int,
    linkGivesWay: Boolean = false,
    centred: Boolean,
    freePx: () -> Int,
) {
    Layout(
        contents = listOf(
            { Box { head() } },
            { Box { header() } },
            examples,
            { Box(Modifier.fillMaxSize().groupSegment(GroupPosition.Single)) },
            { Box { link() } },
        ),
        modifier = modifier.fillMaxWidth(),
    ) { (heads, headers, rows, cards, links), constraints ->
        val loose = constraints.copy(minHeight = 0)
        val top = heads.first().measure(loose)
        val title = headers.first().measure(loose)
        val lines = rows.map { it.measure(loose) }
        val way = links.first().measure(loose)
        val gap = if (top.height > 0) HeadGap.roundToPx() else 0
        val cardEnd = AppDensity.GroupEdgePadding.roundToPx()
        val free = freePx()
        // The link counts even when it gives way: the word must not come back with the first letter typed.
        val showTitle = top.height + gap + title.height + lines.first().height + cardEnd + way.height <= free
        val above = top.height + gap + if (showTitle) title.height else 0
        val forRows = free - above - if (linkGivesWay) 0 else way.height
        var shown = 1
        while (shown < most && lines.take(shown + 1).sumOf { it.height } <= forRows) shown++
        // The last row brings the air under itself; without it the card adds the same.
        val card = lines.take(shown).sumOf { it.height } +
            if (shown < lines.size) cardEnd else 0
        val showWay = !linkGivesWay || above + card + way.height <= free
        val used = above + card + if (showWay) way.height else 0
        val back = cards.first().measure(Constraints.fixed(constraints.maxWidth, card))
        val height = if (centred && free != Int.MAX_VALUE) maxOf(used, free) else used
        layout(constraints.maxWidth, height) {
            var y = (height - used) / 2
            top.placeRelative(0, y)
            y += top.height + gap
            if (showTitle) {
                title.placeRelative(0, y)
                y += title.height
            }
            back.placeRelative(0, y)
            var line = y
            lines.take(shown).forEach {
                it.placeRelative(0, line)
                line += it.height
            }
            if (showWay) way.placeRelative(0, y + card)
        }
    }
}

/** @param beside the cloud stands left of the question, as the keyboard leaves no height for it above. */
@Composable
private fun FirstTaskHead(beside: Boolean, cloud: Dp?, promise: Boolean) {
    val words: @Composable (Modifier) -> Unit = { modifier ->
        Column(modifier) {
            Text(
                text = stringResource(Res.string.empty_first_row),
                style = (if (beside) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium)
                    .copy(fontWeight = FontWeight.Bold, lineBreak = LineBreak.Heading),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )
            if (promise) {
                Text(
                    text = stringResource(Res.string.empty_start_body),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = if (beside) 2.dp else 6.dp),
                )
            }
        }
    }
    when {
        cloud == null -> words(Modifier.padding(horizontal = AppDimens.SpacingXs))
        beside -> Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMd),
        ) {
            // The tick reaches above the picture's own box, where the scroll would cut it.
            GistiCloud(width = cloud, mood = GistiCloudMood.Idle, modifier = Modifier.padding(top = TickAir))
            words(Modifier.weight(1f))
        }
        else -> Column {
            // The picture reaches a little past its own box, above and below.
            GistiCloud(
                width = cloud,
                mood = GistiCloudMood.Idle,
                modifier = Modifier.padding(top = CloudAir, bottom = CloudAir + AppDimens.SpacingSm),
            )
            words(Modifier)
        }
    }
}

@Composable
private fun ExampleRow(
    example: OnboardingExample,
    nowMillis: Long,
    stacked: Boolean,
    enabled: Boolean,
    position: GroupPosition,
    onClick: () -> Unit,
) {
    val text = stringResource(example.textRes)
    val time = example.timeLabel(nowMillis)
    val description = stringResource(Res.string.onboarding_example_a11y, text, time)
    val timeText: @Composable (Modifier) -> Unit = { modifier ->
        Text(
            text = time,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier,
        )
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMd),
        modifier = Modifier
            .fillMaxWidth()
            .groupSegment(position, Color.Transparent)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description }
            .testTag("onboarding_${example.key}")
            .alpha(if (enabled) 1f else DISABLED_ALPHA)
            .groupEdgePadding(position)
            .heightIn(min = AppDimens.MinTouchTarget)
            .padding(horizontal = AppDensity.GroupRowPaddingHorizontal, vertical = AppDimens.SpacingXs),
    ) {
        Column(Modifier.weight(1f)) {
            Text(text = text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            if (stacked) timeText(Modifier)
        }
        if (!stacked) timeText(Modifier)
    }
}

/** The very words the chip will say after the tap; the plants name the habit instead of the rule. */
@Composable
private fun OnboardingExample.timeLabel(nowMillis: Long): String {
    if (this == OnboardingExample.WaterPlants) return stringResource(Res.string.onboarding_example_plants_time)
    val zone = TimeZone.currentSystemDefault()
    val draft = toDraft(text = "", now = Instant.fromEpochMilliseconds(nowMillis), timeZone = zone)
    return dueLeadLabel(draft, draft.reminderAt, nowMillis, zone).orEmpty()
}

@Composable
private fun StartLink(enabled: Boolean, airAbove: Boolean, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = Modifier
            .padding(top = if (airAbove) AppDimens.SpacingMd else 0.dp)
            .clip(AppShapeTokens.Group)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .testTag("onboarding_start_link")
            .heightIn(min = AppDimens.MinTouchTarget)
            .padding(horizontal = AppDimens.SpacingXs),
    ) {
        Text(
            text = stringResource(Res.string.onboarding_start_link),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary.copy(alpha = if (enabled) 1f else DISABLED_ALPHA),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** "How do you want to start?": every other way in, each one a tap from its own screen. */
@Composable
internal fun StartSheetContent(onIntent: (OnboardingIntent) -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = AppDimens.SpacingSm)
            .padding(bottom = AppDimens.SpacingLg),
    ) {
        Text(
            text = stringResource(Res.string.onboarding_start_title),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .padding(horizontal = AppDensity.GroupRowPaddingHorizontal)
                .padding(bottom = AppDimens.SpacingSm)
                .semantics { heading() },
        )
        StartWays.forEachIndexed { index, way ->
            StartActionRow(
                leading = {
                    Icon(imageVector = way.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                },
                text = stringResource(way.title),
                supporting = stringResource(way.caption),
                onClick = { onIntent(way.intent) },
                position = groupPositionOf(index, StartWays.size),
                color = Color.Transparent,
                chevron = LocalDensity.current.fontScale < LARGE_FONT,
                modifier = Modifier.testTag("onboarding_start_${way.tag}"),
            )
        }
    }
}

private class StartWay(
    val tag: String,
    val icon: ImageVector,
    val title: StringResource,
    val caption: StringResource,
    val intent: OnboardingIntent,
)

private val StartWays = listOf(
    StartWay(
        tag = "attach",
        icon = Icons.Outlined.Image,
        title = Res.string.onboarding_start_source,
        caption = Res.string.onboarding_start_source_caption,
        intent = OnboardingIntent.OnModeClick(OnboardingMode.Attach),
    ),
    StartWay(
        tag = "write",
        icon = Icons.Outlined.Checklist,
        title = Res.string.onboarding_start_goal,
        caption = Res.string.onboarding_start_goal_caption,
        intent = OnboardingIntent.OnModeClick(OnboardingMode.Write),
    ),
    StartWay(
        tag = "talk",
        icon = Icons.AutoMirrored.Outlined.Chat,
        title = Res.string.onboarding_start_talk,
        caption = Res.string.onboarding_start_talk_caption,
        intent = OnboardingIntent.OnModeClick(OnboardingMode.Talk),
    ),
    StartWay(
        tag = "sample",
        icon = Icons.Outlined.PlayArrow,
        title = Res.string.onboarding_start_sample,
        caption = Res.string.onboarding_start_sample_caption,
        intent = OnboardingIntent.OnSampleClick(SampleOrigin.StartSheet),
    ),
)

/**
 * Whether the content is laid out for a keyboard. While one is [expected] to come up by itself it already
 * is, so the screen does not jump under the person's eyes; if none comes (a hardware one), the calm layout.
 */
@Composable
private fun rememberKeyboardLayout(expected: Boolean): Boolean {
    val ime = WindowInsets.ime
    val density = LocalDensity.current
    val open by remember(ime, density) { derivedStateOf { ime.getBottom(density) > 0 } }
    var waiting by remember { mutableStateOf(expected) }
    LaunchedEffect(open) {
        if (open) {
            waiting = false
        } else if (waiting) {
            delay(SETTLE_MS + KEYBOARD_WAIT_MS)
            waiting = false
        }
    }
    return open || waiting
}

@Composable
private fun rememberMinute(): Long {
    var now by remember { mutableStateOf(currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(MINUTE_MS - now % MINUTE_MS)
            now = currentTimeMillis()
        }
    }
    return now
}

/** Room for the dock under the scrolled content, read in the measure pass. */
private fun Modifier.aboveReserve(reservePx: () -> Int): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    layout(placeable.width, placeable.height + reservePx()) { placeable.placeRelative(0, 0) }
}

private const val SETTLE_MS = 300L
private const val KEYBOARD_WAIT_MS = 900L
private const val MINUTE_MS = 60_000L

/** From here the time goes under the example's text, and the keyboard leaves no room for the cloud. */
private const val LARGE_FONT = 1.3f
private const val HUGE_LINK_FONT = 1.5f
private const val HUGE_FONT = 1.9f
private const val DISABLED_ALPHA = 0.5f

private val CloudLarge = 136.dp
private val CloudSmall = 72.dp
private val CloudAir = 20.dp
private val TickAir = 10.dp
private val HeadGap = 20.dp
private val ContentWidth = 560.dp
private val TwoColumnsWidth = 840.dp
