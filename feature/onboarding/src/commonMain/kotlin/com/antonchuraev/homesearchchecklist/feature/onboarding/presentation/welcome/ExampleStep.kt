package com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.onboarding_note_own
import aichecklists.core.designsystem.generated.resources.onboarding_note_result
import aichecklists.core.designsystem.generated.resources.onboarding_note_write
import aichecklists.core.designsystem.generated.resources.onboarding_sample_reading
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.core.common.api.currentTimeMillis
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButton
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButtonText
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppRoundCheckbox
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiCloud
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiCloudMood
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppMotion
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapeTokens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTilePalette
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.dayPart
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.label
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.resolveDueLabel
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.components.SampleCrop
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.components.SamplePhoto
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.components.awaitFrameMillis
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.components.sampleNoteDescription
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.stringResource

/**
 * The example (SPEC onboarding-best-2026-12-26 §3, screen 1a): a note is read line by line into tasks, then
 * two ways on. A picture only: nothing is saved, no AI is called.
 *
 * A tap anywhere asks for the result at once; reduced motion starts with it. The result survives rotation in
 * [OnboardingUiState.isExampleRead].
 */
@Composable
internal fun ExampleStep(
    state: OnboardingUiState,
    onIntent: (OnboardingIntent) -> Unit,
    window: OnboardingWindow,
    nowMillis: Long? = null,
) {
    val now = nowMillis ?: remember { currentTimeMillis() }
    val language = Locale.current.language
    val rows = remember(now, language) { exampleRows(Instant.fromEpochMilliseconds(now), TimeZone.currentSystemDefault(), language) }
    val reduced = LocalReducedMotion.current
    AnimatedContent(
        targetState = state.isExampleRead,
        transitionSpec = {
            val spec = if (reduced) tween<Float>(AppMotion.ReducedMotionMillis) else AppMotion.effectsDefaultTween()
            fadeIn(spec) togetherWith fadeOut(spec)
        },
        contentAlignment = Alignment.TopCenter,
        modifier = Modifier.fillMaxSize(),
        label = "example",
    ) { read ->
        if (read) {
            ExampleResult(rows, now, window) { onIntent(OnboardingIntent.OnExampleNext(it)) }
        } else {
            ExampleReading(rows, now) { onIntent(OnboardingIntent.OnExampleRead) }
        }
    }
}

/** Where the reading stands: the [line] under the marker, and how many rows are out. */
@Immutable
internal data class ExampleMoment(val line: Int = 0, val shown: Int = 0)

/** Previews and screenshot tests only: the reading stands still at this moment. */
internal val LocalExampleMoment = staticCompositionLocalOf<ExampleMoment?> { null }

@Composable
private fun ExampleReading(rows: List<ExampleRow>, nowMillis: Long, onRead: () -> Unit) {
    val pinned = LocalExampleMoment.current
    val reduced = LocalReducedMotion.current
    val done by rememberUpdatedState(onRead)
    var moment by remember { mutableStateOf(pinned ?: ExampleMoment()) }
    LaunchedEffect(Unit) {
        if (pinned != null) return@LaunchedEffect
        if (!reduced) {
            awaitFrameMillis(START_MS)
            // The struck-out word is passed over: marked like the rest, and nothing comes of it.
            ReadingOrder.forEach { line ->
                moment = moment.copy(line = line)
                awaitFrameMillis(LINE_MS)
                if (line == STRUCK_LINE) return@forEach
                rows.filter { it.line == line }.forEach { _ ->
                    moment = moment.copy(shown = moment.shown + 1)
                    awaitFrameMillis(ROW_MS)
                }
            }
            awaitFrameMillis(LINE_MS)
        }
        done()
    }
    // On a short window the newest row stays in sight.
    val scroll = rememberScrollState()
    LaunchedEffect(moment.shown, scroll.maxValue) {
        if (scroll.maxValue > 0) scroll.animateScrollTo(scroll.maxValue, AppMotion.spatialDefault)
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxSize()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onRead)
            .testTag("onboarding_example_reading")
            .verticalScroll(scroll)
            .padding(horizontal = AppDimens.ScreenPaddingHorizontal)
            .padding(top = AppDimens.SpacingMd, bottom = AppDimens.SpacingLg),
    ) {
        Column(Modifier.widthIn(max = ContentWidth)) {
            ReadNote(moment.line)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMd),
                modifier = Modifier.padding(top = 14.dp, bottom = AppDimens.SpacingMd).heightIn(min = 56.dp),
            ) {
                GistiCloud(width = 60.dp, mood = GistiCloudMood.Think, animated = pinned == null)
                Text(
                    text = stringResource(Res.string.onboarding_sample_reading),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            // Only the result is read out.
            if (moment.shown > 0) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(AppSurface.card(), AppShapeTokens.Group)
                        .padding(vertical = 6.dp)
                        .clearAndSetSemantics {},
                ) {
                    rows.take(moment.shown).forEachIndexed { i, row -> TaskLine(row, nowMillis, newest = i == moment.shown - 1) }
                }
            }
        }
    }
}

/** The photo cut to its handwriting, with the marker over the line being read. */
@Composable
private fun ReadNote(line: Int) {
    val description = sampleNoteDescription()
    val spot = noteLines(Locale.current.language)[line]
    val left by animateFloatAsState(spot.left, AppMotion.spatialDefault)
    val right by animateFloatAsState(spot.right, AppMotion.spatialDefault)
    val centre by animateFloatAsState(spot.centre, AppMotion.spatialDefault)
    SamplePhoto(
        crop = SampleCrop.Note,
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(SampleCrop.Note.aspect)
            .clip(AppShapeTokens.Group)
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Image
            }
            .drawWithContent {
                drawContent()
                fun x(share: Float) = (share - SampleCrop.Note.left) / (SampleCrop.Note.right - SampleCrop.Note.left) * size.width
                fun y(share: Float) = (share - SampleCrop.Note.top) / (SampleCrop.Note.bottom - SampleCrop.Note.top) * size.height
                val top = y(centre - MARKER_HEIGHT / 2)
                rotate(MARKER_TILT) {
                    drawRoundRect(
                        color = AppTilePalette.Sun.copy(alpha = MARKER_ALPHA),
                        topLeft = Offset(x(left), top),
                        size = Size(x(right) - x(left), y(centre + MARKER_HEIGHT / 2) - top),
                        cornerRadius = CornerRadius(8.dp.toPx()),
                    )
                }
            },
    )
}

@Composable
private fun ExampleResult(
    rows: List<ExampleRow>,
    nowMillis: Long,
    window: OnboardingWindow,
    onNext: (OnboardingExampleNext) -> Unit,
) {
    val buttons: @Composable () -> Unit = {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingXs),
            modifier = Modifier.widthIn(max = ContentWidth).fillMaxWidth().padding(vertical = AppDimens.SpacingSm),
        ) {
            AppButton(
                text = stringResource(Res.string.onboarding_note_own),
                onClick = { onNext(OnboardingExampleNext.OwnPhoto) },
                modifier = Modifier.fillMaxWidth().testTag("onboarding_note_own"),
            )
            AppButtonText(
                text = stringResource(Res.string.onboarding_note_write),
                onClick = { onNext(OnboardingExampleNext.Write) },
                modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget).testTag("onboarding_note_write"),
            )
        }
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxSize().padding(horizontal = AppDimens.ScreenPaddingHorizontal),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMd),
                modifier = Modifier.widthIn(max = ContentWidth).fillMaxWidth().padding(top = AppDimens.SpacingSm, bottom = AppDimens.SpacingLg),
            ) {
                // The tick reaches above the picture's own box, where the scroll would cut it.
                GistiCloud(width = 84.dp, mood = GistiCloudMood.Happy, modifier = Modifier.padding(top = AppDimens.SpacingSm))
                Text(
                    text = stringResource(Res.string.onboarding_note_result),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, lineBreak = LineBreak.Heading),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f).semantics {
                        heading()
                        liveRegion = LiveRegionMode.Polite
                    },
                )
                SamplePhoto(
                    crop = SampleCrop.Thumb,
                    modifier = Modifier.padding(end = AppDimens.SpacingXs).rotate(4f).size(58.dp, 70.dp).clip(RoundedCornerShape(6.dp)),
                )
            }
            Column(
                Modifier
                    .widthIn(max = ContentWidth)
                    .fillMaxWidth()
                    .background(AppSurface.card(), AppShapeTokens.Group)
                    .padding(vertical = AppDimens.SpacingSm),
            ) { rows.forEach { TaskLine(it, nowMillis, tall = true) } }
            if (window.heightCompact) buttons()
        }
        if (!window.heightCompact) buttons()
    }
}

/** Not a control: a picture of the row the task would have in its list. */
@Composable
private fun TaskLine(row: ExampleRow, nowMillis: Long, tall: Boolean = false, newest: Boolean = false) {
    TaskLineLayout(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppDimens.SpacingXs)
            .then(if (newest) Modifier.background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(16.dp)) else Modifier)
            .heightIn(min = if (tall || newest) 48.dp else 44.dp)
            .padding(start = 9.dp, end = 10.dp)
            .semantics(mergeDescendants = true) {},
    ) {
        AppRoundCheckbox(checked = false, modifier = Modifier.size(20.dp))
        Text(
            text = stringResource(row.textRes),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(vertical = AppDimens.SpacingXs),
        )
        val form = resolveDueLabel(reminderAt = row.dueAt, repeatRule = null, nowMillis = nowMillis)?.form
        val time = if (row.hasTime) form?.label() else form?.dayPart()
        if (time != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(
                    Icons.Outlined.Notifications,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                )
                Text(text = time, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

/**
 * Checkbox, title and, optionally, the date. The date stands at the end of the row while the title's widest
 * word fits beside it; otherwise it goes under the title, so no word is ever broken. Measured, not decided by
 * the font scale: it depends on the window, the language and the date itself.
 */
@Composable
private fun TaskLineLayout(modifier: Modifier, content: @Composable () -> Unit) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val gap = 10.dp.roundToPx()
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val check = measurables[0].measure(loose)
        val start = check.width + gap
        val room = (constraints.maxWidth - start).coerceAtLeast(0)
        val due = measurables.getOrNull(2)?.measure(loose.copy(maxWidth = room))
        val beside = (room - (due?.let { it.width + gap } ?: 0)).coerceAtLeast(0)
        val below = due != null && measurables[1].minIntrinsicWidth(Constraints.Infinity) > beside
        val titleWidth = if (below) room else beside
        val title = measurables[1].measure(loose.copy(minWidth = titleWidth, maxWidth = titleWidth))
        val dueBelow = if (below && due != null) due.height + AppDimens.SpacingXs.roundToPx() else 0
        val block = maxOf(check.height, title.height + dueBelow, if (below) 0 else due?.height ?: 0)
        val height = block.coerceAtLeast(constraints.minHeight)
        fun centred(size: Int, space: Int) = Alignment.CenterVertically.align(size, space)
        layout(constraints.maxWidth, height) {
            val top = centred(title.height + dueBelow, height)
            title.placeRelative(start, top)
            if (below) {
                check.placeRelative(0, top + centred(check.height, title.height))
                due?.placeRelative(start, top + title.height)
            } else {
                check.placeRelative(0, centred(check.height, height))
                due?.let { it.placeRelative(constraints.maxWidth - it.width, centred(it.height, height)) }
            }
        }
    }
}

/** One line of the photographed handwriting, in shares of the whole photo. */
@Immutable
private class NoteLine(val left: Float, val right: Float, val centre: Float)

/** Lines 0..5 as [ExampleRow.line] counts them, then the struck-out word. Measured on each language's photo. */
private fun noteLines(language: String): List<NoteLine> = when (language) {
    "ru" -> RuLines
    "hi" -> HiLines
    else -> EnLines
}

private val EnLines = listOf(
    NoteLine(0.11f, 0.56f, 0.26f),
    NoteLine(0.11f, 0.48f, 0.31f),
    NoteLine(0.11f, 0.49f, 0.36f),
    NoteLine(0.11f, 0.66f, 0.41f),
    NoteLine(0.11f, 0.42f, 0.455f),
    NoteLine(0.245f, 0.46f, 0.505f),
    NoteLine(0.10f, 0.235f, 0.505f),
)
private val RuLines = listOf(
    NoteLine(0.13f, 0.63f, 0.27f),
    NoteLine(0.13f, 0.57f, 0.32f),
    NoteLine(0.13f, 0.51f, 0.373f),
    NoteLine(0.12f, 0.66f, 0.43f),
    NoteLine(0.12f, 0.59f, 0.483f),
    NoteLine(0.235f, 0.45f, 0.54f),
    NoteLine(0.11f, 0.225f, 0.54f),
)
private val HiLines = listOf(
    NoteLine(0.12f, 0.63f, 0.26f),
    NoteLine(0.12f, 0.42f, 0.32f),
    NoteLine(0.11f, 0.57f, 0.378f),
    NoteLine(0.10f, 0.63f, 0.437f),
    NoteLine(0.10f, 0.52f, 0.497f),
    NoteLine(0.215f, 0.43f, 0.555f),
    NoteLine(0.09f, 0.21f, 0.555f),
)

private const val STRUCK_LINE = 6
private val ReadingOrder = listOf(0, 1, 2, 3, 4, STRUCK_LINE, 5)

private const val START_MS = 400L
private const val LINE_MS = 360L
private const val ROW_MS = 120L
private const val MARKER_HEIGHT = 0.048f
private const val MARKER_ALPHA = 0.38f
private const val MARKER_TILT = 0.5f
private val ContentWidth = 480.dp
