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
import aichecklists.core.designsystem.generated.resources.onboarding_start_sample
import aichecklists.core.designsystem.generated.resources.onboarding_start_sample_caption
import aichecklists.core.designsystem.generated.resources.onboarding_start_source
import aichecklists.core.designsystem.generated.resources.onboarding_start_source_caption
import aichecklists.core.designsystem.generated.resources.onboarding_start_talk
import aichecklists.core.designsystem.generated.resources.onboarding_start_talk_caption
import aichecklists.core.designsystem.generated.resources.onboarding_start_title
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.core.common.api.currentTimeMillis
import com.antonchuraev.homesearchchecklist.desingsystem.components.CaptureChip
import com.antonchuraev.homesearchchecklist.desingsystem.components.CaptureChipStrip
import com.antonchuraev.homesearchchecklist.desingsystem.components.CaptureDockOverlay
import com.antonchuraev.homesearchchecklist.desingsystem.components.CaptureVoice
import com.antonchuraev.homesearchchecklist.desingsystem.components.QuickCaptureDock
import com.antonchuraev.homesearchchecklist.desingsystem.components.StartActionRow
import com.antonchuraev.homesearchchecklist.desingsystem.components.aboveCaptureDock
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiCloud
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiCloudMood
import com.antonchuraev.homesearchchecklist.desingsystem.components.groupPositionOf
import com.antonchuraev.homesearchchecklist.desingsystem.components.isScreenReaderOn
import com.antonchuraev.homesearchchecklist.desingsystem.containers.AdaptiveSheetOrDialog
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDensity
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppMotion
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.CaptureChips
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.DraftDueSheetHost
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.DueLabelForm
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.resolveDueLabel
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.dueLeadLabel
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.smartAddHighlightRange
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.components.FirstTaskTopBar
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.components.SplitBand
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.components.TermsLine
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.components.WayTiles
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.components.WaysRow
import kotlin.time.Instant
import kotlinx.coroutines.delay
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The first screen: "What do you want to remember?", the app's own task field with examples under it, and
 * three tiles for what Gisti can take apart itself (SPEC onboarding-best-2026-12-26 §3, screen 1).
 *
 * The field is the shared [QuickCaptureDock] in its [CaptureDockOverlay], which owns the keyboard and
 * navigation-bar insets: nothing here may add `imePadding` of its own.
 *
 * @param onOpenLink a link of the terms line.
 * @param nowMillis fixed by the screenshot tests; null = the clock, read again every minute.
 */
@Composable
internal fun FirstTaskStep(
    state: OnboardingUiState,
    onIntent: (OnboardingIntent) -> Unit,
    window: OnboardingWindow,
    snackbarHostState: SnackbarHostState,
    voice: CaptureVoice,
    onOpenLink: (url: String) -> Unit,
    nowMillis: Long? = null,
) {
    val now = nowMillis ?: rememberMinute()
    val autofocus = !window.heightCompact && !isScreenReaderOn()
    val withKeyboard = rememberKeyboardLayout(expected = autofocus)
    val reservePx = remember { mutableIntStateOf(0) }
    val bodyReservePx = remember { mutableIntStateOf(0) }
    // Closing the start sheet brings the keyboard back only to a person who had it.
    var sheetTookKeyboard by remember { mutableStateOf(false) }
    val highlight = state.draft.smartAddHighlightRange()
    val mood = rememberMood(typing = state.inputText.isNotBlank(), timeRead = highlight != null)

    Box(Modifier.fillMaxSize()) {
        CaptureDockOverlay(reservePx = reservePx, pageReservePx = bodyReservePx) {
            QuickCaptureDock(
                text = state.inputText,
                onTextChange = { onIntent(OnboardingIntent.OnInputChanged(it)) },
                onAdd = { onIntent(OnboardingIntent.OnFirstTaskSend) },
                placeholder = stringResource(Res.string.onboarding_first_task_placeholder),
                highlightRange = highlight,
                inputSuspended = state.due.plannerExpanded || (state.isStartSheetOpen && sheetTookKeyboard),
                voice = voice,
                autofocus = autofocus,
                autofocusDelayMillis = SETTLE_MS,
                seam = false,
                aboveInput = {
                    AnimatedVisibility(
                        visible = state.offersSplit,
                        enter = fadeIn(AppMotion.effectsFast) + expandVertically(AppMotion.spatialFastTween()),
                        exit = fadeOut(AppMotion.effectsFast) + shrinkVertically(AppMotion.spatialFastTween()),
                    ) {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                            SplitBand(state.aiBreakdowns, enabled = !state.isBusy) { onIntent(OnboardingIntent.OnSplitClick) }
                        }
                    }
                },
                chips = {
                    if (state.inputText.isBlank()) {
                        ExampleRail(now, enabled = !state.isBusy) { onIntent(OnboardingIntent.OnExampleClick(it)) }
                    } else {
                        CaptureChips(
                            draft = state.draft,
                            due = state.due,
                            onDue = { onIntent(OnboardingIntent.OnDue(it)) },
                            onImportant = { onIntent(OnboardingIntent.OnImportantToggle) },
                            // The chat and the sources are tiles above; there is one list so far, so the
                            // field does not say where the task goes either.
                            onGistiSheet = null,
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
                    onOpenLink = onOpenLink,
                    window = window,
                    withKeyboard = withKeyboard,
                    mood = mood,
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

/** How much of itself the page shows. */
private data class FirstTaskLook(val cloud: Dp?, val promise: Boolean, val ways: WaysLook)

private enum class WaysLook { Captions, Tiles, Row, None }

@Composable
private fun FirstTaskContent(
    state: OnboardingUiState,
    onIntent: (OnboardingIntent) -> Unit,
    onOpenStartSheet: () -> Unit,
    onOpenLink: (url: String) -> Unit,
    window: OnboardingWindow,
    withKeyboard: Boolean,
    mood: GistiCloudMood,
    freePx: () -> Int,
    reservePx: () -> Int,
) {
    val head: @Composable (FirstTaskLook) -> Unit = {
        FirstTaskHead(beside = withKeyboard, cloud = it.cloud, promise = it.promise, mood = mood)
    }
    val ways: @Composable (WaysLook) -> Unit = { look ->
        when (look) {
            WaysLook.None -> Unit
            WaysLook.Row -> WaysRow(enabled = !state.isBusy, onClick = onOpenStartSheet)
            WaysLook.Captions, WaysLook.Tiles -> WayTiles(
                captions = look == WaysLook.Captions,
                enabled = !state.isBusy,
                onWay = { onIntent(OnboardingIntent.OnModeClick(it, OnboardingModeSource.Tile)) },
                onExample = { onIntent(OnboardingIntent.OnSampleClick(SampleOrigin.FirstScreen)) },
            )
        }
    }
    val terms: @Composable () -> Unit = {
        TermsLine(onOpenLink, Modifier.padding(horizontal = AppDimens.SpacingXs))
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .aboveReserve(reservePx),
        contentAlignment = Alignment.TopCenter,
    ) {
        val fontScale = LocalDensity.current.fontScale
        // A word of a tile's name has to fit on its line.
        val tiles = minOf(maxWidth, window.contentMaxWidth) / fontScale >= TilesMinWidth
        if (window.medium && window.heightCompact) {
            Row(
                modifier = Modifier
                    .widthIn(max = window.contentMaxWidth.coerceAtLeast(TwoColumnsWidth))
                    .padding(horizontal = AppDimens.ScreenPaddingHorizontal),
                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingXl),
            ) {
                Column(
                    modifier = Modifier.weight(1f).padding(top = AppDimens.SpacingSm),
                    verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingMd),
                ) {
                    head(FirstTaskLook(cloud = null, promise = true, ways = WaysLook.None))
                    if (!state.offersSplit) terms()
                }
                Column(Modifier.weight(1f)) {
                    if (state.offersSplit) {
                        // The band has made the dock higher: under the promise it would cut the line in half.
                        Box(Modifier.padding(top = AppDimens.SpacingLg)) { terms() }
                    } else {
                        ways(if (tiles) WaysLook.Tiles else WaysLook.Row)
                    }
                }
            }
        } else {
            FittingContent(
                looks = looksOf(window, withKeyboard, tiles, fontScale),
                typing = state.inputText.isNotBlank(),
                splitting = state.offersSplit,
                centred = !withKeyboard,
                freePx = freePx,
                modifier = Modifier
                    .widthIn(max = ContentWidth)
                    .padding(horizontal = AppDimens.ScreenPaddingHorizontal),
            ) { look ->
                // Over the keyboard every dp counts: with 8dp here the promise was a hair too tall for a 360x808 phone.
                Column(Modifier.padding(vertical = if (withKeyboard) AppDimens.SpacingXs else AppDimens.SpacingSm)) {
                    head(look)
                    AnimatedVisibility(
                        visible = !state.offersSplit,
                        enter = fadeIn(AppMotion.effectsFast) + expandVertically(AppMotion.spatialFastTween()),
                        exit = fadeOut(AppMotion.effectsFast) + shrinkVertically(AppMotion.spatialFastTween()),
                    ) {
                        Box(Modifier.padding(top = if (withKeyboard) AppDimens.SpacingLg else AppDimens.SpacingXl)) { ways(look.ways) }
                    }
                    Box(Modifier.padding(top = AppDimens.SpacingMd)) { terms() }
                }
            }
        }
    }
}

/** From the fullest look to the barest: the captions leave first, then the cloud, the promise and the tiles. */
private fun looksOf(window: OnboardingWindow, withKeyboard: Boolean, tiles: Boolean, fontScale: Float): List<FirstTaskLook> {
    val cloud = when {
        window.heightCompact -> null
        !withKeyboard -> CloudLarge
        window.tall && fontScale < LARGE_FONT -> CloudSmall
        else -> null
    }
    val bare = if (tiles) WaysLook.Tiles else WaysLook.Row
    return buildList {
        if (!withKeyboard && tiles) add(FirstTaskLook(cloud, promise = true, WaysLook.Captions))
        add(FirstTaskLook(cloud, promise = true, bare))
        add(FirstTaskLook(cloud = null, promise = true, bare))
        add(FirstTaskLook(cloud = null, promise = false, bare))
        add(FirstTaskLook(cloud = null, promise = false, WaysLook.Row))
    }.distinct()
}

/** The look on screen, read and written in the measure pass only. */
private class ShownLook(var look: FirstTaskLook? = null)

/**
 * Lays out the first of [looks] that fits into [freePx]; the last one scrolls when nothing does.
 *
 * With a text in the field the look stays as it was: the dock grows with every line, and the page must not
 * change its face under the typing. When it no longer fits, it is the ways that go: the text would not go with
 * the person through them anyway.
 *
 * @param centred without a keyboard the page stands in the middle of the free height, otherwise at the top.
 */
@Composable
private fun FittingContent(
    looks: List<FirstTaskLook>,
    typing: Boolean,
    splitting: Boolean,
    centred: Boolean,
    freePx: () -> Int,
    modifier: Modifier = Modifier,
    content: @Composable (FirstTaskLook) -> Unit,
) {
    val shown = remember(looks) { ShownLook() }
    SubcomposeLayout(modifier) { constraints ->
        val loose = constraints.copy(minHeight = 0)
        val free = freePx()
        val kept = shown.look?.takeIf { typing }
        val candidates = when {
            kept == null -> looks
            splitting -> listOf(kept, kept.copy(cloud = null), kept.copy(cloud = null, promise = false)).distinct()
            else -> listOf(kept, kept.copy(ways = WaysLook.None))
        }
        var page: Placeable? = null
        for (look in candidates) {
            page = subcompose(look) { content(look) }.first().measure(loose)
            if (kept == null) shown.look = look
            if (page.height <= free) break
        }
        val placed = checkNotNull(page)
        val height = if (centred) maxOf(placed.height, free) else placed.height
        layout(placed.width, height) { placed.placeRelative(0, (height - placed.height) / 2) }
    }
}

/** Listens while there is a text, and nods once when a time is read in it. */
@Composable
private fun rememberMood(typing: Boolean, timeRead: Boolean): GistiCloudMood {
    var nods by remember { mutableStateOf(false) }
    var known by remember { mutableStateOf(timeRead) }
    LaunchedEffect(timeRead) {
        val news = timeRead && !known
        known = timeRead
        nods = news
        if (news) {
            delay(NOD_MS)
            nods = false
        }
    }
    return when {
        nods -> GistiCloudMood.Happy
        typing -> GistiCloudMood.Listen
        else -> GistiCloudMood.Idle
    }
}

/** @param beside the cloud stands left of the question, as the keyboard leaves no height for it above. */
@Composable
private fun FirstTaskHead(beside: Boolean, cloud: Dp?, promise: Boolean, mood: GistiCloudMood) {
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
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSm),
        ) {
            // The tick reaches above the picture's own box, where the scroll would cut it.
            GistiCloud(width = cloud, mood = mood, modifier = Modifier.padding(top = TickAir))
            words(Modifier.weight(1f))
        }
        else -> Column {
            // The picture reaches a little past its own box, above and below.
            GistiCloud(
                width = cloud,
                mood = mood,
                modifier = Modifier.padding(top = CloudAir, bottom = CloudAir + AppDimens.SpacingSm),
            )
            words(Modifier)
        }
    }
}

/** What stands under an empty field: the examples, one line that scrolls. The first letter brings the chips. */
@Composable
private fun ExampleRail(nowMillis: Long, enabled: Boolean, onExample: (OnboardingExample) -> Unit) {
    CaptureChipStrip {
        Text(
            text = stringResource(Res.string.onboarding_examples_title),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 6.dp, end = AppDimens.SpacingXs),
        )
        OnboardingExample.entries.forEach { example ->
            val text = stringResource(example.textRes)
            val time = example.timeLabel(nowMillis)
            CaptureChip(
                label = text,
                note = time,
                description = stringResource(Res.string.onboarding_example_a11y, text, time),
                onClick = { onExample(example) }.takeIf { enabled },
                tag = "onboarding_${example.key}",
            )
        }
    }
}

/** What the chip will say after the tap, less the word "today"; the plants name the habit instead of the rule. */
@Composable
private fun OnboardingExample.timeLabel(nowMillis: Long): String {
    if (this == OnboardingExample.WaterPlants) return stringResource(Res.string.onboarding_example_plants_time)
    val zone = TimeZone.currentSystemDefault()
    val draft = toDraft(text = "", now = Instant.fromEpochMilliseconds(nowMillis), timeZone = zone)
    val today = draft.reminderAt?.let { resolveDueLabel(it, null, nowMillis = nowMillis, timeZone = zone)?.form } as? DueLabelForm.Today
    return today?.time ?: dueLeadLabel(draft, draft.reminderAt, nowMillis, zone).orEmpty()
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
        intent = OnboardingIntent.OnModeClick(OnboardingMode.Attach, OnboardingModeSource.Sheet),
    ),
    StartWay(
        tag = "write",
        icon = Icons.Outlined.Checklist,
        title = Res.string.onboarding_start_goal,
        caption = Res.string.onboarding_start_goal_caption,
        intent = OnboardingIntent.OnModeClick(OnboardingMode.Write, OnboardingModeSource.Sheet),
    ),
    StartWay(
        tag = "talk",
        icon = Icons.AutoMirrored.Outlined.Chat,
        title = Res.string.onboarding_start_talk,
        caption = Res.string.onboarding_start_talk_caption,
        intent = OnboardingIntent.OnModeClick(OnboardingMode.Talk, OnboardingModeSource.Sheet),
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
private const val NOD_MS = 500L

/** From here the keyboard leaves no room for the cloud. */
private const val LARGE_FONT = 1.3f

private val CloudLarge = 136.dp
private val CloudSmall = 74.dp
private val CloudAir = 20.dp
private val TickAir = 10.dp
private val ContentWidth = 480.dp
private val TwoColumnsWidth = 840.dp

/** The page's width at font 100%. */
private val TilesMinWidth = 260.dp
