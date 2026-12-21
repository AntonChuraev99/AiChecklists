package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import aichecklists.core.designsystem.generated.resources.*
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddToHomeScreen
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButton
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButtonSecondary
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButtonText
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButtonTonal
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppCreditsChipDefaults
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppMotion
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapeTokens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskHeadline
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskSnackbar
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileSize
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomeView
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

// ─── Header ─────────────────────────────────────────────────────────────────

/**
 * The date as the page's title · view toggle · overflow ⋮. How many things are left is on the Today tile;
 * a screen reader still hears it with the title.
 */
@Composable
internal fun DeskHeader(
    dateText: String,
    headline: DeskHeadline?,
    onShowList: () -> Unit,
    onEditHome: (() -> Unit)?,
    onAddWidget: () -> Unit,
    onHomeSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spoken = headline?.let { "$dateText. ${it.text()}" } ?: dateText
    Row(
        modifier.fillMaxWidth().padding(start = 20.dp, end = 4.dp, top = 4.dp, bottom = 8.dp).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // One line beside the controls: a long date or a large font shrinks it before it is cut.
        CappedFontScale(1.3f) {
            val style = MaterialTheme.typography.headlineMedium
            BasicText(
                dateText,
                style = style.copy(fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                autoSize = TextAutoSize.StepBased(minFontSize = style.fontSize * 0.6f, maxFontSize = style.fontSize, stepSize = 0.5.sp),
                modifier = Modifier.weight(1f).clearAndSetSemantics {
                    contentDescription = spoken
                    heading()
                },
            )
        }
        DeskViewToggle(onShowList = onShowList)
        DeskOverflowMenu(onEditHome, onAddWidget, onHomeSettings)
    }
}

/** list ⇄ Home tonal segment, a "View" radio group; Home is the selected one here. */
@Composable
private fun DeskViewToggle(onShowList: () -> Unit) {
    HomeViewToggle(selected = HomeView.Desk, onSelect = { if (it == HomeView.Inbox) onShowList() })
}

/**
 * The view the list ⇄ Home segment should slide its thumb FROM when it first composes: the Home tab
 * provides it while a mode switch animates (HomeTabRoute), so the incoming header's thumb travels
 * from the old segment instead of appearing on the new one. null = no switch, the thumb starts in
 * place (cold start, rotation, returning from another tab).
 */
internal val LocalHomeViewToggleEnteringFrom = compositionLocalOf<HomeView?> { null }

/**
 * The list ⇄ Home segment, shared by the desk header and the Inbox header (FEATURE_SPEC §6) so the
 * two surfaces show one control. Tapping the selected segment does nothing.
 *
 * Its track is exactly as tall as the credits chip beside it on the Inbox header
 * ([AppCreditsChipDefaults.visualHeight], 28dp at 1.0×, growing with the font) — owner 2026-12-10:
 * one height, one centre line. The layout box stays 48dp tall and each segment 48dp wide, so the
 * touch targets keep their size; only the drawing is smaller. The selected thumb is drawn, not
 * laid out, so it slides between the segments ([LocalHomeViewToggleEnteringFrom]).
 */
@Composable
internal fun HomeViewToggle(selected: HomeView, onSelect: (HomeView) -> Unit, modifier: Modifier = Modifier) {
    val groupLabel = stringResource(Res.string.desk_view_toggle_a11y)
    val listLabel = stringResource(Res.string.desk_view_list)
    val homeLabel = stringResource(Res.string.desk_view_home)
    val reducedMotion = LocalReducedMotion.current
    val enteringFrom = LocalHomeViewToggleEnteringFrom.current
    // 0 = List, 1 = Home. Seeded once: from the view being left when a switch brought this header in.
    val thumb = remember { Animatable((enteringFrom ?: selected).segmentIndex()) }
    LaunchedEffect(selected, reducedMotion) {
        val target = selected.segmentIndex()
        if (reducedMotion) thumb.snapTo(target) else thumb.animateTo(target, AppMotion.spatialDefault)
    }
    val trackHeight = AppCreditsChipDefaults.visualHeight()
    val thumbHeight = trackHeight - ToggleTrackInset * 2
    val trackColor = AppSurface.recessed()
    val thumbColor = AppSurface.card()
    Row(
        modifier
            .height(maxOf(ToggleTouchHeight, trackHeight))
            .drawBehind {
                val trackPx = trackHeight.toPx()
                val top = (size.height - trackPx) / 2f
                drawRoundRect(trackColor, Offset(0f, top), Size(size.width, trackPx), CornerRadius(trackPx / 2f))
                val inset = ToggleTrackInset.toPx()
                val segment = ToggleSegmentWidth.toPx()
                val thumbPx = thumbHeight.toPx()
                // Mirrored in RTL: the Row places List on the right there.
                val slot = if (layoutDirection == LayoutDirection.Rtl) 1f - thumb.value else thumb.value
                drawRoundRect(
                    thumbColor,
                    Offset(inset + slot * segment, top + inset),
                    Size(segment, thumbPx),
                    CornerRadius(thumbPx / 2f),
                )
            }
            .padding(horizontal = ToggleTrackInset)
            .semantics { contentDescription = groupLabel }
            .selectableGroup(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Segment(
            Icons.AutoMirrored.Outlined.List,
            listLabel,
            selected = selected == HomeView.Inbox,
            ink = 1f - thumb.value,
            pillHeight = thumbHeight,
            tag = "desk_view_toggle_list",
        ) {
            if (selected != HomeView.Inbox) onSelect(HomeView.Inbox)
        }
        Segment(
            Icons.Outlined.GridView,
            homeLabel,
            selected = selected == HomeView.Desk,
            ink = thumb.value,
            pillHeight = thumbHeight,
            tag = "desk_view_toggle_home",
        ) {
            if (selected != HomeView.Desk) onSelect(HomeView.Desk)
        }
    }
}

/**
 * One 48dp-wide, full-height (48dp) touch target. The press ripple is clipped to the thumb-sized
 * pill in its middle, so it never paints outside the track.
 *
 * @param ink how much the thumb covers this segment (0..1) — the glyph darkens as the thumb arrives.
 */
@Composable
private fun Segment(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    ink: Float,
    pillHeight: Dp,
    tag: String,
    onClick: () -> Unit,
) {
    val tint = lerp(
        MaterialTheme.colorScheme.onSurfaceVariant,
        MaterialTheme.colorScheme.onSurface,
        ink.coerceIn(0f, 1f),
    )
    Box(
        Modifier
            .testTag(tag)
            .width(ToggleSegmentWidth)
            .fillMaxHeight()
            .clip(CenteredPillShape(pillHeight))
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(ToggleIconSize))
    }
}

/** A full pill [height] tall, centred vertically in whatever box it clips. */
private class CenteredPillShape(private val height: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val h = with(density) { height.toPx() }.coerceAtMost(size.height)
        val top = (size.height - h) / 2f
        return Outline.Rounded(RoundRect(0f, top, size.width, top + h, CornerRadius(h / 2f)))
    }
}

private fun HomeView.segmentIndex(): Float = if (this == HomeView.Desk) 1f else 0f

private val ToggleTouchHeight = 48.dp
private val ToggleSegmentWidth = 48.dp
private val ToggleTrackInset = 3.dp
private val ToggleIconSize = 18.dp

@Composable
private fun DeskOverflowMenu(onEditHome: (() -> Unit)?, onAddWidget: () -> Unit, onHomeSettings: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.testTag("desk_more_options")) {
            Icon(Icons.Outlined.MoreVert, stringResource(Res.string.desk_overflow_a11y), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (onEditHome != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(Res.string.desk_overflow_edit)) },
                    leadingIcon = { Icon(Icons.Outlined.GridView, null) },
                    onClick = { open = false; onEditHome() },
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.desk_overflow_add)) },
                leadingIcon = { Icon(Icons.Outlined.Add, null) },
                onClick = { open = false; onAddWidget() },
            )
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.desk_overflow_settings)) },
                leadingIcon = { Icon(Icons.Outlined.Settings, null) },
                onClick = { open = false; onHomeSettings() },
            )
        }
    }
}

// ─── Edit Home ──────────────────────────────────────────────────────────────

/** "Edit Home" / "Drag to move · drag the corner to resize" · filled Done — the screen's one primary. */
@Composable
internal fun DeskEditTopBar(onDone: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(Res.string.desk_edit_title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, maxLines = 2)
                Text(stringResource(Res.string.desk_edit_sub), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(12.dp))
            AppButton(text = stringResource(Res.string.desk_edit_done), onClick = onDone, modifier = Modifier.testTag("desk_edit_done"))
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
internal fun DeskEditSectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
    )
}

/** The Morning brief collapsed to one locked row (§5.2). Tap → Home settings. */
@Composable
internal fun DeskBriefLockedRow(names: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(AppShapeTokens.Group)
            .background(AppSurface.card())
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, AppShapeTokens.Group)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(names, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(stringResource(Res.string.desk_edit_brief_sub), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        Row(
            Modifier.clip(AppShapeTokens.Pill).background(AppSurface.recessed()).padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.Lock, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(Res.string.desk_edit_fixed), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * The edit bar. Tile selected → "Remove" (+ tonal "Change by voice" ONLY when [voiceEditAvailable]);
 * nothing selected → tonal "Add widget". Hosted by the shell on Compact (`BottomChromeOverrideEffect`)
 * and pinned to the bottom of the 560dp column on Medium/Expanded (owner decision 4).
 */
@Composable
internal fun DeskEditBar(
    tileSelected: Boolean,
    removeLabel: String,
    voiceEditAvailable: Boolean,
    onRemove: () -> Unit,
    onVoice: () -> Unit,
    onAddWidget: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(AppShapeTokens.SheetTop)
            .background(AppSurface.bottomChrome())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (tileSelected) {
            AppButtonSecondary(
                text = removeLabel,
                onClick = onRemove,
                icon = Icons.Outlined.Delete,
                accentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            if (voiceEditAvailable) {
                AppButtonTonal(
                    text = stringResource(Res.string.desk_edit_voice),
                    onClick = onVoice,
                    icon = Icons.Outlined.Mic,
                    modifier = Modifier.weight(1.4f),
                )
            }
        } else {
            AppButtonTonal(
                text = stringResource(Res.string.desk_edit_add),
                onClick = onAddWidget,
                icon = Icons.Outlined.Add,
                modifier = Modifier.fillMaxWidth().testTag("desk_add_widget"),
            )
        }
    }
}

// ─── Snackbar + pin offer (reserved bottom space) ───────────────────────────

/**
 * The state-driven snackbar (FEATURE_SPEC §7). The data overload of M3 `Snackbar` — the slot overload
 * draws the action over the message on CMP. The timer is the platform's long default; a timeout
 * tells the ViewModel through `SnackbarDismissed`.
 */
@Composable
internal fun DeskSnackbarHost(
    snackbar: DeskSnackbar,
    onUndo: (Long) -> Unit,
    onDismissed: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val message = snackbar.message()
    val undo = stringResource(Res.string.undo)
    val dismissed by rememberUpdatedState(onDismissed)
    LaunchedEffect(snackbar.opId) {
        delay(SNACKBAR_TIMEOUT_MS)
        dismissed(snackbar.opId)
    }
    // Drawn by hand: both M3 Snackbar overloads laid "Undo" over the message start on the CMP canvas
    // (seen on the desk-new frame), so the row owns its own measure — message weighted, action trailing.
    Row(
        modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.extraSmall)
            .background(MaterialTheme.colorScheme.inverseSurface)
            .heightIn(min = 48.dp)
            .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.inverseOnSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(vertical = 8.dp),
        )
        if (snackbar.undoable) {
            androidx.compose.material3.TextButton(onClick = { onUndo(snackbar.opId) }) {
                Text(undo, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.inversePrimary)
            }
        }
    }
}

/** "Put Today on your home screen?" + Add — once per install (§5.1). */
@Composable
internal fun DeskPinOffer(onAccept: () -> Unit, onDismiss: () -> Unit, onShown: () -> Unit, modifier: Modifier = Modifier) {
    val shown by rememberUpdatedState(onShown)
    LaunchedEffect(Unit) { shown() }
    Row(
        modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(AppSurface.card())
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
            .padding(start = 16.dp, end = 4.dp)
            .heightIn(min = 56.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.AddToHomeScreen, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(stringResource(Res.string.desk_pin_offer), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        AppButtonText(stringResource(Res.string.desk_pin_add), onAccept)
        IconButton(onClick = onDismiss) {
            Icon(Icons.Outlined.Close, stringResource(Res.string.desk_pin_dismiss_a11y), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private const val SNACKBAR_TIMEOUT_MS = 10_000L

// ─── Tile menu ──────────────────────────────────────────────────────────────

/** What the anchored tile menu offers for one tile. Gated items are simply absent. */
internal class DeskTileMenuModel(
    val sizes: List<DeskTileSize>,
    val currentSize: DeskTileSize,
    val isBrief: Boolean,
    val showExport: Boolean,
    val showVoice: Boolean,
    val showEditHome: Boolean,
)

/**
 * The in-window tile menu (not a `Popup` — §13 trap 2): card, 1dp `outline`, 12dp corners, 48dp items,
 * anchored to the tile's top-end corner. It sits ABOVE the corner and flips below when there is no
 * room. A tap outside dismisses it.
 *
 * @param anchor the tile's bounds in this overlay's coordinates.
 */
@Composable
internal fun DeskTileMenuOverlay(
    anchor: Rect,
    model: DeskTileMenuModel,
    onDismiss: () -> Unit,
    onExport: () -> Unit,
    onResize: (DeskTileSize) -> Unit,
    onVoice: () -> Unit,
    onEditHome: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var resizeOpen by rememberSaveable { mutableStateOf(false) }
    Box(modifier) {
        Box(
            Modifier
                .matchParentSize()
                .clickable(interactionSource = null, indication = null, onClick = onDismiss),
        )
        Layout(
            content = {
                Column(
                    Modifier
                        .widthIn(min = 220.dp, max = 300.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(AppSurface.card())
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                        .padding(vertical = 4.dp),
                ) {
                    if (model.showExport) MenuItem(Icons.Outlined.AddToHomeScreen, stringResource(Res.string.desk_menu_export), onClick = onExport)
                    if (model.sizes.size > 1) {
                        MenuItem(
                            Icons.Outlined.OpenInFull,
                            stringResource(Res.string.desk_menu_resize),
                            trailing = model.currentSize.label(),
                            onClick = { resizeOpen = !resizeOpen },
                        )
                        if (resizeOpen) {
                            Row(
                                Modifier.fillMaxWidth().padding(start = 52.dp, end = 12.dp, bottom = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                model.sizes.forEach { size ->
                                    DeskSizeSilhouette(size = size, selected = size == model.currentSize, onClick = { onResize(size) }, compact = true)
                                }
                            }
                        }
                    }
                    if (model.showVoice) MenuItem(Icons.Outlined.Mic, stringResource(Res.string.desk_menu_voice), onClick = onVoice)
                    if (model.showEditHome) MenuItem(Icons.Outlined.GridView, stringResource(Res.string.desk_menu_edit), onClick = onEditHome)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(vertical = 4.dp))
                    MenuItem(
                        Icons.Outlined.Delete,
                        stringResource(if (model.isBrief) Res.string.desk_menu_brief_off else Res.string.desk_menu_remove),
                        onClick = onRemove,
                    )
                }
            },
        ) { measurables, constraints ->
            val pad = 8.dp.roundToPx()
            val p = measurables.first().measure(Constraints(maxWidth = (constraints.maxWidth - 2 * pad).coerceAtLeast(0)))
            val x = (anchor.right.toInt() - p.width).coerceIn(pad, (constraints.maxWidth - p.width - pad).coerceAtLeast(pad))
            val above = anchor.top.toInt() - p.height + pad
            val y = if (above >= pad) above else (anchor.top.toInt() + pad).coerceAtMost((constraints.maxHeight - p.height - pad).coerceAtLeast(pad))
            layout(constraints.maxWidth, constraints.maxHeight) { p.placeRelative(x, y) }
        }
    }
}

@Composable
private fun MenuItem(icon: ImageVector, label: String, onClick: () -> Unit, trailing: String? = null) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(16.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            Text(trailing, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

// ─── Size silhouette (gallery, export, resize) ──────────────────────────────

/**
 * One size, drawn as its footprint plus its name — the single size vocabulary shared by the gallery,
 * export and the resize menu (§5.3 R3 #9). Selected = blue (2dp `primary` border, `primary` fill).
 */
@Composable
internal fun DeskSizeSilhouette(size: DeskTileSize, selected: Boolean, onClick: () -> Unit, compact: Boolean = false) {
    val shape = RoundedCornerShape(if (compact) 10.dp else 16.dp)
    val ink = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    val track = AppSurface.recessed()
    Column(
        Modifier
            .widthIn(min = if (compact) 48.dp else 72.dp)
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(AppSurface.card())
            .border(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = if (compact) 8.dp else 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val w = if (compact) 28.dp else 44.dp
        val h = if (compact) 14.dp else 20.dp
        Row(Modifier.width(w).height(h), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            val blockW = if (size.cols == 4) w else (w - 2.dp) / 2
            Column(Modifier.width(blockW).height(h), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (size.rows == 2) {
                    Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(3.dp)).background(ink))
                } else {
                    Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(3.dp)).background(ink))
                    Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(3.dp)).background(track))
                }
            }
            if (size.cols == 2) {
                Box(Modifier.width(blockW).height(h).clip(RoundedCornerShape(3.dp)).background(track))
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            size.label(),
            style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelLarge,
            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}
