package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import aichecklists.core.designsystem.generated.resources.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTilePalette
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskIntent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskProjectSummary
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileSize
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.ceil

private val Colors = AppTilePalette.Amber

/** Projects as folders, the done share of each a darker part of its front. A folder opens its project. */
@Composable
internal fun DeskProjectsTile(data: DeskTileData.Projects, size: DeskTileSize, env: DeskTileEnv, modifier: Modifier) {
    val none = data.projectCount == 0
    val allDone = !none && data.openTotal == 0 && data.completedCount >= data.projectCount
    val phrase = when {
        none -> stringResource(Res.string.desk_projects_first)
        allDone -> stringResource(Res.string.desk_projects_all_done)
        else -> stringResource(Res.string.desk_projects_open, data.openTotal)
    }
    val note = when {
        none -> null
        allDone -> pluralStringResource(Res.plurals.desk_projects_finished, data.completedCount, data.completedCount)
        else -> pluralStringResource(Res.plurals.desk_projects_count, data.projectCount, data.projectCount)
    }
    val editing = LocalDeskTileEditing.current
    val onNew = { env.onIntent(DeskIntent.NewProject) }
    val openAll = Modifier.clickable(enabled = !editing, role = Role.Button) { if (none) onNew() else env.onIntent(DeskIntent.OpenProject(null)) }
    DeskTileField(Colors, modifier) {
        CappedFontScale(if (size.rows == 1) DeskLowScale else DeskTallScale) {
            when {
                size.rows == 1 && none -> Row(Modifier.fillMaxSize().then(openAll).padding(start = 15.dp, end = if (editing) 44.dp else 13.dp)) {
                    Column(Modifier.weight(1f).align(Alignment.CenterVertically).padding(end = 2.dp)) {
                        DeskCaption(stringResource(Res.string.desk_tile_projects), Colors, size = ProjectsCaption)
                        DeskWordPhrase(phrase, 22f, maxLines = 2)
                    }
                    if (!editing) {
                        Spacer(Modifier.width(8.dp))
                        DeskRoundButton(DeskTileIcons.Plus, stringResource(Res.string.desk_projects_new), Colors, onNew, Modifier.align(Alignment.CenterVertically).testTag("desk_projects_new"))
                    }
                }
                size.rows == 1 -> ProjectsLow(data, phrase, note.orEmpty(), wide = size.cols == 4, Modifier.fillMaxSize().then(openAll))
                size.cols == 4 -> ProjectsLarge(data, phrase, note, env, openAll, onNew, none)
                else -> Column(Modifier.fillMaxSize()) {
                    Column(Modifier.fillMaxWidth().then(openAll).padding(start = 16.dp, end = 16.dp, top = 14.dp)) {
                        DeskQuietHeader(DeskTileIcons.Folder, stringResource(Res.string.desk_tile_projects), colors = Colors)
                        DeskPhrase(phrase, 28f, Modifier.padding(top = 1.dp), min = SquarePhraseMin, maxLines = 2)
                        if (allDone && note != null) DeskShrinkText(note, 13.5.sp, Colors.soft, Modifier.padding(top = 2.dp))
                    }
                    if (none) {
                        GhostFolder(stringResource(Res.string.desk_projects_ghost), null, Modifier.weight(1f).padding(start = 11.dp, end = 11.dp, top = 10.dp, bottom = 4.dp))
                        NewPill(onNew, Modifier.padding(start = 11.dp, end = 11.dp, bottom = 8.dp))
                    } else {
                        Folders(data, 42.dp, detailed = false, env, onNew, Modifier.weight(1f).padding(horizontal = 10.dp))
                    }
                }
            }
        }
    }
}

/**
 * One row: the phrase beside the folders. The phrase is served first: past a comfortable size it takes
 * width from the folders, which get narrower, then run off the tile's end, then leave.
 */
@Composable
private fun ProjectsLow(data: DeskTileData.Projects, phrase: String, note: String, wide: Boolean, modifier: Modifier) {
    val editing = LocalDeskTileEditing.current
    Layout(
        content = {
            DeskCaption(stringResource(Res.string.desk_tile_projects), Colors, size = ProjectsCaption)
            DeskPhrase(phrase, 25f, min = ProjectsCaption)
            DeskShrinkText(note, 13.5.sp, Colors.soft)
            DeskFolderStack(Colors, data.top.map { it.share() }, Modifier.padding(top = 19.dp))
        },
        modifier = modifier,
    ) { (captionM, phraseM, noteM, stackM), constraints ->
        val start = 15.dp.roundToPx()
        val end = (if (editing) 44.dp else 13.dp).roundToPx()
        val gap = 6.dp.roundToPx()
        val inner = (constraints.maxWidth - start - end).coerceAtLeast(0)
        val narrowest = StackNarrowest.roundToPx()
        val sliver = StackSliver.roundToPx()

        val whole = phraseM.maxIntrinsicWidth(constraints.maxHeight)
        val comfortable = ceil(whole * PhraseComfort).toInt()
        val share = ((inner - gap) * if (wide) 0.286f else 0.367f).toInt()
        val roomy = minOf(share, (if (wide) 96.dp else 58.dp).roundToPx())
        // What the phrase leaves up to the tile's very edge: the folders may run into the end padding.
        val left = (constraints.maxWidth - start - gap - comfortable).coerceAtLeast(sliver)
        val stackW = minOf(roomy, left - end).coerceAtLeast(narrowest)
        val beside = minOf(constraints.maxWidth - start - gap - left, inner)
        val least = ceil(whole * (ProjectsCaption / 25f) * PhraseMargin).toInt()
        val showStack = !editing && beside >= least
        val textW = when {
            !showStack -> inner
            stackW + end <= left -> inner - gap - stackW
            else -> beside
        }

        val loose = Constraints(maxWidth = textW, maxHeight = constraints.maxHeight)
        val texts = listOf(captionM, phraseM, noteM).map { it.measure(loose) }
        // Measured on every pass, shown or not: under a lookahead an unmeasured child is asked for again and again.
        val stackP = stackM.measure(Constraints.fixed(stackW, constraints.maxHeight))
        layout(constraints.maxWidth, constraints.maxHeight) {
            var y = (constraints.maxHeight - texts.sumOf { it.height }) / 2
            texts.forEach {
                it.placeRelative(start, y)
                y += it.height
            }
            if (showStack) stackP.placeRelative(start + textW + gap, 0)
        }
    }
}

private const val ProjectsCaption = 14f

/** The share of the phrase's full size it keeps before the folders have to give way. */
private const val PhraseComfort = 0.76f

/** Autosize steps by 0.5sp and rounds up: a little over the exact width at the smallest size. */
private const val PhraseMargin = 1.06f

/** The narrowest folder that still reads as one, and the least of it worth showing at the tile's edge. */
private val StackNarrowest = 44.dp
private val StackSliver = 20.dp

private fun DeskProjectSummary.share(): Float = if (total > 0) done.toFloat() / total else 0f

@Composable
private fun NewPill(onNew: () -> Unit, modifier: Modifier) = DeskPill(
    stringResource(Res.string.desk_action_new),
    DeskTileIcons.Plus,
    Colors,
    onNew,
    modifier.testTag("desk_projects_new"),
    description = stringResource(Res.string.desk_projects_new),
)

@Composable
private fun ProjectsLarge(data: DeskTileData.Projects, phrase: String, note: String?, env: DeskTileEnv, openAll: Modifier, onNew: () -> Unit, none: Boolean) {
    val editing = LocalDeskTileEditing.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val side = (maxWidth * 0.34f).coerceAtMost(120.dp)
        Row(Modifier.fillMaxSize().padding(end = 12.dp)) {
            Box(Modifier.width(side + 22.dp).fillMaxHeight()) {
                Column(Modifier.fillMaxSize().then(openAll).padding(start = 16.dp, end = 4.dp, top = 14.dp)) {
                    DeskQuietHeader(DeskTileIcons.Folder, stringResource(Res.string.desk_tile_projects), colors = Colors)
                    if (none) DeskWordPhrase(phrase, 28f, maxLines = 2, Modifier.padding(top = 2.dp)) else DeskPhrase(phrase, 30f, Modifier.padding(top = 2.dp))
                    if (note != null) DeskCaption(note, Colors, maxLines = 2)
                }
                if (!editing) {
                    DeskRoundButton(
                        DeskTileIcons.Plus,
                        stringResource(Res.string.desk_projects_new),
                        Colors,
                        onNew,
                        Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 14.dp).testTag("desk_projects_new"),
                    )
                }
            }
            Spacer(Modifier.width(6.dp))
            if (none) {
                GhostFolder(stringResource(Res.string.desk_projects_ghost), null, Modifier.weight(1f).align(Alignment.Bottom).padding(bottom = 14.dp).height(84.dp))
            } else {
                Folders(data, 62.dp, detailed = true, env, null, Modifier.weight(1f).fillMaxHeight().padding(top = 9.dp))
            }
        }
    }
}

/**
 * The folders, one over another from the tile's foot up: as many as fit [step] each, the rest counted on
 * the last line. Room under fewer than fit is where the next project starts.
 */
@Composable
private fun Folders(data: DeskTileData.Projects, step: Dp, detailed: Boolean, env: DeskTileEnv, onNew: (() -> Unit)?, modifier: Modifier) {
    BoxWithConstraints(modifier) {
        val scale = LocalDensity.current.fontScale
        val need = (if (detailed) 26.dp + 32.dp * scale else 16.dp + 19.dp * scale)
        // "7 open" needs a wide folder; beside a long name the number alone says it, as on Square.
        val worded = detailed && maxWidth >= 200.dp * scale
        val top = data.top
        fun fits(height: Dp) = (height / need).toInt().coerceAtLeast(1)
        val all = data.projectCount <= top.size && fits(maxHeight) >= top.size
        // "2 more projects" needs its own line.
        val moreHeight = if (all) 0.dp else 14.dp + 17.dp * scale
        val shown = if (all) top.size else minOf(top.size, fits(maxHeight - moreHeight))
        val hidden = (data.projectCount - shown).coerceAtLeast(0)
        val ghost = onNew != null && !LocalDeskTileEditing.current && hidden == 0 && maxHeight >= maxOf(step, need) * (shown + 1) + 8.dp
        val slots = shown + if (ghost) 1 else 0
        val folder = minOf((maxHeight - moreHeight) / slots.coerceAtLeast(1), maxOf(step, need))
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
            if (ghost && onNew != null) {
                GhostFolder(stringResource(Res.string.desk_action_new), onNew, Modifier.height(folder))
            }
            top.take(shown).forEachIndexed { i, project ->
                ProjectFolder(project, i, detailed, worded, env, Modifier.fillMaxWidth().height(folder))
            }
            if (hidden > 0) {
                DeskFolder(Colors, 0f, shown, Modifier.fillMaxWidth().height(moreHeight).clickable(enabled = !LocalDeskTileEditing.current, role = Role.Button) { env.onIntent(DeskIntent.OpenProject(null)) }) {
                    DeskFirstFitText(
                        listOf(pluralStringResource(Res.plurals.desk_projects_more, hidden, hidden), stringResource(Res.string.desk_checklist_more, hidden)),
                        deskText(13.sp),
                        Colors.onPaperSoft,
                        Modifier.align(Alignment.CenterStart),
                    )
                }
            }
        }
    }
}

@Composable
private fun ProjectFolder(project: DeskProjectSummary, index: Int, detailed: Boolean, worded: Boolean, env: DeskTileEnv, modifier: Modifier) {
    CompositionLocalProvider(LocalContentColor provides Colors.onPaper) {
        DeskFolder(
            Colors,
            project.share(),
            index,
            modifier.clickable(enabled = !LocalDeskTileEditing.current, role = Role.Button) { env.onIntent(DeskIntent.OpenProject(project.checklistId)) },
        ) {
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(project.name, style = deskText(14.5.sp, FontWeight.SemiBold), color = Colors.onPaper, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (detailed && project.total > 0) {
                        Text(stringResource(Res.string.desk_today_done_of, project.done, project.total), style = deskText(12.5.sp), color = Colors.onPaper, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Spacer(Modifier.width(8.dp))
                val open = if (worded) stringResource(Res.string.desk_projects_open, project.openCount) else project.openCount.toString()
                Text(open, style = deskText(14.sp, FontWeight.Bold), color = Colors.onPaper, maxLines = 1)
            }
        }
    }
}

/** A dashed outline: where a project would go. */
@Composable
private fun GhostFolder(label: String, onNew: (() -> Unit)?, modifier: Modifier) {
    DeskFolder(
        Colors,
        0f,
        0,
        modifier
            .fillMaxWidth()
            .then(if (onNew != null) Modifier.testTag("desk_projects_new").clickable(role = Role.Button, onClick = onNew) else Modifier),
        ghost = true,
    ) {
        Text(
            label,
            style = deskText(14.5.sp, FontWeight.SemiBold),
            color = Colors.soft,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.CenterStart).padding(bottom = 6.dp),
        )
    }
}
