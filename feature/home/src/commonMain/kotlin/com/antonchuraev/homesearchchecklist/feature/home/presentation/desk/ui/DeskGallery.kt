package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import aichecklists.core.designsystem.generated.resources.*
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButton
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButtonText
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButtonTonal
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDeskShapes
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskCellRect
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskDensity
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPackedTile
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPlacement
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileSize
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.deskPreviewRenderSize
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs

/**
 * One preset card of the gallery (§3.9). The catalog itself is not in the contract yet — the host
 * passes it (CONTRACT_GAPS: preset catalog for `AddPreset`).
 *
 * @property samples what its tiles show on the card, in the preset's own words (an exam's topics, not
 *   groceries); a kind without one shows the gallery's common sample.
 */
@Immutable
data class DeskPresetUi(
    val id: String,
    val title: String,
    val kinds: List<DeskTileKind>,
    val samples: Map<DeskTileKind, DeskTileData> = emptyMap(),
)

/**
 * Gallery body — "Add a widget": every widget as the live tile itself, two abreast. A tap opens one under
 * its row: what it does, how it looks at each size, and the screen's one filled "Add". Presets follow.
 *
 * What opened scrolls itself into view, so [modifier] must bring the vertical scroll.
 *
 * @param selectedKind the opened widget; null = just the grid.
 * @param previewContent the desk's own tile of a kind; without a ready one the sample is shown.
 */
@Composable
internal fun DeskGalleryContent(
    kinds: List<DeskTileKind>,
    selectedKind: DeskTileKind?,
    selectedSize: DeskTileSize,
    presets: List<DeskPresetUi>,
    previewContent: (DeskTileKind) -> DeskTileContent?,
    env: DeskTileEnv,
    onSelectKind: (DeskTileKind) -> Unit,
    onSelectSize: (DeskTileSize) -> Unit,
    onAdd: () -> Unit,
    onPreset: (DeskPresetUi) -> Unit,
    onSeeAllPresets: () -> Unit,
    modifier: Modifier = Modifier,
    /** The desk's packed placements: the preview shows the size the new tile will RENDER at there. */
    visible: List<DeskPlacement> = emptyList(),
    /** The way in to an own widget, above the ready-made ones; null = not available. */
    ownWidget: (@Composable () -> Unit)? = null,
) {
    val samples = rememberDeskSamples(env.timeZone, env.rememberToday())
    // Around the Column: the scroll that reads the spec is in its modifier.
    RevealSpec {
        Column(modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Text(
                stringResource(Res.string.desk_gallery_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() },
            )
            Text(
                stringResource(Res.string.desk_gallery_sub),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 16.dp),
            )
            if (ownWidget != null) {
                ownWidget()
                Spacer(Modifier.height(20.dp))
            }
            val sampleOf = { kind: DeskTileKind ->
                val own = previewContent(kind) as? DeskTileContent.Ready
                if (own != null) own to env else samples.content(kind) to samples.env
            }
            galleryRows(kinds).forEach { row ->
                Row(Modifier.padding(bottom = 20.dp), horizontalArrangement = Arrangement.spacedBy(DeskGutter)) {
                    row.forEach { kind ->
                        val (content, tileEnv) = sampleOf(kind)
                        GallerySample(kind, content, tileEnv, selected = kind == selectedKind, { onSelectKind(kind) }, Modifier.weight(1f))
                    }
                    if (row.size == 1 && gallerySize(row.first()).cols == 2) Spacer(Modifier.weight(1f))
                }
                if (selectedKind != null && selectedKind in row) {
                    val (content, tileEnv) = sampleOf(selectedKind)
                    GalleryDetails(selectedKind, selectedSize, content, tileEnv, visible, onSelectSize, onAdd)
                }
            }
            if (presets.isNotEmpty()) GalleryPresets(presets, samples, onPreset, onSeeAllPresets)
            Spacer(Modifier.height(24.dp))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RevealSpec(content: @Composable () -> Unit) {
    val reduced = LocalReducedMotion.current
    CompositionLocalProvider(LocalBringIntoViewSpec provides remember(reduced) { GalleryRevealSpec(reduced) }, content = content)
}

/**
 * How far the sheet scrolls for the widget that opened: not at all when it is whole on the screen, else to its nearer
 * edge. One taller than the screen shows its foot, where "Add" is, and as much above it as there is room for.
 */
@OptIn(ExperimentalFoundationApi::class)
private class GalleryRevealSpec(reducedMotion: Boolean) : BringIntoViewSpec {
    // Deprecated, but still what the scroll runs on, and the only way to have it without motion.
    @Suppress("OVERRIDE_DEPRECATION")
    override val scrollAnimationSpec: AnimationSpec<Float> = if (reducedMotion) snap() else spring(stiffness = Spring.StiffnessMediumLow)

    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float = galleryReveal(offset, size, containerSize)
}

/** See [GalleryRevealSpec]; [offset] is the top of a block of [size] in a viewport of [container]. */
internal fun galleryReveal(offset: Float, size: Float, container: Float): Float {
    val below = offset + size - container
    return when {
        size > container -> below
        offset >= 0f && below <= 0f -> 0f
        abs(offset) < abs(below) -> offset
        else -> below
    }
}

/** The size a kind is shown at in the grid. */
private fun gallerySize(kind: DeskTileKind): DeskTileSize = if (DeskTileSize.Square in kind.sizes) DeskTileSize.Square else DeskTileSize.Wide

/** Two square samples a row; a kind with no square size takes the full width. */
private fun galleryRows(kinds: List<DeskTileKind>): List<List<DeskTileKind>> {
    val (square, wide) = kinds.partition { gallerySize(it) == DeskTileSize.Square }
    val rows = square.chunked(2).toMutableList()
    // The wide one goes above the last pair, as on the desk; it never splits a pair.
    wide.forEach { rows.add((rows.size - 1).coerceAtLeast(0), listOf(it)) }
    // Projects and Quick capture trade places: the plain tile closes the grid.
    return rows.map { row -> row.sortedBy { if (it == DeskTileKind.QuickCapture) 1 else 0 } }
}

@Composable
private fun GallerySample(kind: DeskTileKind, content: DeskTileContent, env: DeskTileEnv, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val name = kind.label()
    val sizes = pluralStringResource(Res.plurals.desk_gallery_sizes, kind.sizes.size, kind.sizes.size)
    val size = gallerySize(kind)
    Column(
        modifier
            .testTag("desk_gallery_${kind.tagName()}")
            .clip(AppDeskShapes.Tile)
            .clickable(role = Role.Button, onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = "$name, $sizes"
                role = Role.Button
                this.selected = selected
                onClick {
                    onClick()
                    true
                }
            },
    ) {
        StillTile(
            kind,
            size,
            content,
            env,
            Modifier
                .fillMaxWidth()
                .height(sampleHeight(size))
                .then(if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, AppDeskShapes.Tile) else Modifier),
        )
        Text(name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp))
        Text(sizes, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 4.dp))
    }
}

private fun sampleHeight(size: DeskTileSize): Dp = deskRowUnit(DeskDensity.Regular) * size.rows + DeskGutter * (size.rows - 1)

/** A picture of a tile, not a second live one: the real component at the Regular scale, deaf to touches. */
@Composable
private fun StillTile(kind: DeskTileKind, size: DeskTileSize, content: DeskTileContent, env: DeskTileEnv, modifier: Modifier) {
    Box(modifier) {
        CappedFontScale(1.15f) {
            DeskTile(
                packed = DeskPackedTile(DeskPlacement(id = SAMPLE_TILE_ID, kind = kind, size = size, order = 0), size, DeskCellRect(0, 0, size.cols, size.rows)),
                content = content,
                env = env,
                modifier = Modifier.matchParentSize().clearAndSetSemantics {},
            )
        }
        InertCover()
    }
}

/**
 * Takes no press for itself (the sample's own tap is its parent's), so nothing under it gets one. It consumes
 * nothing: a drag that starts on it still scrolls the sheet.
 */
@Composable
internal fun BoxScope.InertCover() = Box(Modifier.matchParentSize().pointerInput(Unit) {})

@Composable
private fun GalleryDetails(
    kind: DeskTileKind,
    size: DeskTileSize,
    content: DeskTileContent,
    env: DeskTileEnv,
    visible: List<DeskPlacement>,
    onSelectSize: (DeskTileSize) -> Unit,
    onAdd: () -> Unit,
) {
    val density = DeskDensity.of(LocalDensity.current.fontScale)
    val shape = AppDeskShapes.Tile
    val reveal = remember { BringIntoViewRequester() }
    LaunchedEffect(kind, size) {
        // By the next frame this block and the one that closed above it are laid out.
        withFrameNanos {}
        reveal.bringIntoView()
    }
    Column(
        Modifier
            .bringIntoViewRequester(reveal)
            .padding(bottom = 20.dp)
            .testTag("desk_gallery_details")
            .fillMaxWidth()
            .clip(shape)
            .background(AppSurface.card())
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .padding(16.dp),
    ) {
        Text(
            kind.label(),
            style = MaterialTheme.typography.titleMedium,
            // The tap that opened this was on the sample: a screen reader hears what appeared.
            modifier = Modifier.semantics {
                heading()
                liveRegion = LiveRegionMode.Polite
            },
        )
        Text(stringResource(kind.galleryDescriptionRes()), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))
        // The size chip stays what the user picked; the preview is what the desk will draw — a Small
        // reminder at 1.3× lands full-width (QA 2026-12-10, frames 15/16).
        DeskTilePreviewWell(kind, size, content, env, renderSize = deskPreviewRenderSize(visible, kind, size, density))
        Spacer(Modifier.height(12.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            kind.sizes.forEach { s -> DeskSizeSilhouette(s, selected = s == size, onClick = { onSelectSize(s) }) }
        }
        Spacer(Modifier.height(16.dp))
        AppButton(text = stringResource(Res.string.desk_gallery_add), onClick = onAdd, modifier = Modifier.fillMaxWidth().testTag("desk_gallery_add"))
    }
}

// ─── Presets ────────────────────────────────────────────────────────────────

@Composable
private fun GalleryPresets(presets: List<DeskPresetUi>, samples: DeskSamples, onPreset: (DeskPresetUi) -> Unit, onSeeAll: () -> Unit) {
    var all by rememberSaveable { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(Res.string.desk_gallery_presets),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        if (!all && presets.size > 1) {
            AppButtonText(stringResource(Res.string.desk_gallery_presets_all), {
                all = true
                onSeeAll()
            })
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        (if (all) presets else presets.take(1)).forEach { PresetCard(it, samples, onPreset) }
    }
}

/** The preset's own tiles thrown on a table, its name and what is in it, and one button that adds them all. */
@Composable
private fun PresetCard(preset: DeskPresetUi, samples: DeskSamples, onPreset: (DeskPresetUi) -> Unit) {
    val shape = AppDeskShapes.Tile
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(AppSurface.card())
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
    ) {
        Box(Modifier.fillMaxWidth().height(142.dp).clip(shape).background(AppSurface.recessed()).clearAndSetSemantics {}) {
            preset.kinds.take(PresetSpots.size).forEachIndexed { i, kind ->
                val (x, y) = PresetSpots[i]
                val size = gallerySize(kind)
                val w = if (size.cols == 4) 380.dp else 186.dp
                StillTile(
                    kind,
                    size,
                    preset.samples[kind]?.let(DeskTileContent::Ready) ?: samples.content(kind),
                    samples.env,
                    Modifier
                        .wrapContentSize(Alignment.TopStart, unbounded = true)
                        .offset(x, y)
                        .graphicsLayer {
                            transformOrigin = TransformOrigin(0f, 0f)
                            scaleX = 0.62f
                            scaleY = 0.62f
                            rotationZ = -8f
                        }
                        .requiredSize(w, sampleHeight(size)),
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 10.dp)) {
                Text(preset.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    preset.kinds.map { it.label() }.joinToString(", "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            AppButtonTonal(
                text = pluralStringResource(Res.plurals.desk_gallery_preset_add, preset.kinds.size, preset.kinds.size),
                onClick = { onPreset(preset) },
                modifier = Modifier.testTag("desk_gallery_preset_${preset.id}"),
            )
        }
    }
}

/** Where a preset's tiles lie on its band. */
private val PresetSpots = listOf(14.dp to 26.dp, 137.dp to 8.dp, 262.dp to (-8).dp)

private const val SAMPLE_TILE_ID = -2L
