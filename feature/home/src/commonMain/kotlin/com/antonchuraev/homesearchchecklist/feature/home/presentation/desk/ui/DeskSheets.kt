package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import aichecklists.core.designsystem.generated.resources.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AddToHomeScreen
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButton
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButtonText
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskCellRect
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskDensity
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPackedTile
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPlacement
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.deskPreviewRenderSize
import androidx.compose.ui.platform.LocalDensity
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileSize
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * One preset card of the gallery (§3.9). The catalog itself is not in the contract yet — the host
 * passes it (CONTRACT_GAPS: preset catalog for `AddPreset`).
 */
@Immutable
data class DeskPresetUi(val id: String, val title: String, val kinds: List<DeskTileKind>)

/**
 * Gallery body — "Add a widget" (§5.3). Widgets first; the chosen one expands to its description, a
 * live preview at the selected size, the size silhouettes and the screen's one filled "Add". Presets
 * follow: two full cards and "See all". The AI row of the design is v1b and is not drawn.
 */
@Composable
internal fun DeskGalleryContent(
    kinds: List<DeskTileKind>,
    selectedKind: DeskTileKind,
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
) {
    val density = DeskDensity.of(LocalDensity.current.fontScale)
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Text(
            stringResource(Res.string.desk_gallery_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(bottom = 12.dp).semantics { heading() },
        )
        val shape = MaterialTheme.shapes.medium
        Column(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(AppSurface.card())
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
        ) {
            kinds.forEachIndexed { i, kind ->
                if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                if (kind == selectedKind) {
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        Text(kind.label(), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(kind.galleryDescriptionRes()), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(12.dp))
                        // The size chip stays what the user picked; the preview is what the desk will
                        // draw — a Small reminder at 1.3× lands full-width (QA 2026-12-10, frames 15/16).
                        val renderSize = deskPreviewRenderSize(visible, kind, selectedSize, density)
                        DeskTilePreviewWell(kind, selectedSize, previewContent(kind), env, renderSize = renderSize)
                        Spacer(Modifier.height(12.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            kind.sizes.forEach { size ->
                                DeskSizeSilhouette(size, selected = size == selectedSize, onClick = { onSelectSize(size) })
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        AppButton(text = stringResource(Res.string.desk_gallery_add), onClick = onAdd, modifier = Modifier.fillMaxWidth())
                    }
                } else {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button) { onSelectKind(kind) }
                            .heightIn(min = 56.dp)
                            .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(kind.label(), style = MaterialTheme.typography.titleMedium)
                            val sizes = kind.sizes.map { it.label() }.joinToString(" · ")
                            Text(sizes, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        if (presets.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(Res.string.desk_gallery_presets), style = MaterialTheme.typography.titleMedium)
                Text(
                    " · " + stringResource(Res.string.desk_gallery_presets_free),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                AppButtonText(stringResource(Res.string.desk_gallery_presets_all), onSeeAllPresets)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                presets.take(2).forEach { preset ->
                    val kindsText = preset.kinds.map { it.label() }.joinToString(" · ")
                    Column(
                        Modifier
                            .weight(1f)
                            .clip(shape)
                            .background(AppSurface.card())
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                            .clickable(role = Role.Button) { onPreset(preset) }
                            .heightIn(min = 72.dp)
                            .padding(14.dp),
                    ) {
                        Text(preset.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(kindsText, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (presets.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

/**
 * The real tile, drawn at its true 360dp-grid size and scaled down into a recessed well — the gallery
 * and export previews show the actual component, not a picture of it.
 */
@Composable
internal fun DeskTilePreviewWell(
    kind: DeskTileKind,
    size: DeskTileSize,
    content: DeskTileContent?,
    env: DeskTileEnv,
    modifier: Modifier = Modifier,
    wellColor: androidx.compose.ui.graphics.Color = AppSurface.recessed(),
    /** The size the packer will draw [size] at (density promotion); the box and the tile follow it. */
    renderSize: DeskTileSize = size,
) {
    val colW: Dp = 76.dp
    val unit = deskRowUnit(DeskDensity.Regular)
    val tileW = colW * renderSize.cols + DeskGutter * (renderSize.cols - 1)
    val tileH = unit * renderSize.rows + DeskGutter * (renderSize.rows - 1)
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(wellColor),
        contentAlignment = Alignment.Center,
    ) {
        val room = maxWidth - 24.dp
        val scale = (room / tileW).coerceAtMost(1f).coerceAtLeast(0.4f)
        Box(Modifier.width(maxWidth).height(tileH * scale + 24.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .requiredSize(tileW, tileH)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    },
            ) {
                // Drawn at the Regular-density box, so its text is held to the Regular range (≤ 1.15×);
                // a larger scale would drop rows out of a box sized for 88dp rows.
                CappedFontScale(1.15f) {
                DeskTile(
                    packed = DeskPackedTile(
                        placement = DeskPlacement(id = PREVIEW_TILE_ID, kind = kind, size = size, order = 0),
                        renderSize = renderSize,
                        cells = DeskCellRect(0, 0, renderSize.cols, renderSize.rows),
                    ),
                    content = content,
                    env = env,
                    modifier = Modifier.requiredSize(tileW, tileH),
                )
                }
                // A picture of the tile, not a second live tile: every touch stops here.
                Box(
                    Modifier
                        .matchParentSize()
                        .clearAndSetSemantics {}
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                                }
                            }
                        },
                )
            }
        }
    }
}

private const val PREVIEW_TILE_ID = -1L

/** "Add to home screen" sheet (§5.4): preview on a wallpaper well, size silhouettes, one filled CTA. */
@Composable
internal fun DeskExportContent(
    tileTitle: String,
    kind: DeskTileKind,
    selectedSize: DeskTileSize,
    content: DeskTileContent?,
    env: DeskTileEnv,
    onSelectSize: (DeskTileSize) -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Text(stringResource(Res.string.desk_export_title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Text(
            stringResource(Res.string.desk_export_sub, tileTitle),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        DeskTilePreviewWell(kind, selectedSize, content, env, wellColor = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.72f))
        Spacer(Modifier.height(8.dp))
        Text(stringResource(Res.string.desk_export_colours), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(16.dp))
        Text(stringResource(Res.string.desk_export_size), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            kind.sizes.forEach { size -> DeskSizeSilhouette(size, selected = size == selectedSize, onClick = { onSelectSize(size) }) }
        }
        Spacer(Modifier.height(16.dp))
        AppButton(
            text = stringResource(Res.string.desk_export_add),
            onClick = onAdd,
            icon = Icons.Outlined.AddToHomeScreen,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            stringResource(Res.string.desk_export_free),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 24.dp),
        )
    }
}

/** Unsupported launcher → "Add it from your home screen" with three steps and one "Got it" (§5.4). */
@Composable
internal fun DeskExportManualContent(onOk: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Image(painterResource(Res.drawable.desk_export_manual), contentDescription = null, modifier = Modifier.size(width = 160.dp, height = 96.dp))
        Spacer(Modifier.height(16.dp))
        Text(
            stringResource(Res.string.desk_export_manual_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
        Text(
            stringResource(Res.string.desk_export_manual_body),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
        listOf(Res.string.desk_export_manual_step1, Res.string.desk_export_manual_step2, Res.string.desk_export_manual_step3)
            .forEachIndexed { i, step ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
                    Box(
                        Modifier.size(24.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text((i + 1).toString(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(stringResource(step), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                }
            }
        Spacer(Modifier.height(16.dp))
        AppButton(text = stringResource(Res.string.desk_export_manual_ok), onClick = onOk, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(24.dp))
    }
}
