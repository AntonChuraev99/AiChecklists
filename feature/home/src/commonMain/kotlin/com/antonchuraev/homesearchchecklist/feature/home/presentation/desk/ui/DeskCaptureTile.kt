package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import aichecklists.core.designsystem.generated.resources.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTilePalette
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskCaptureKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskIntent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileSize
import org.jetbrains.compose.resources.stringResource

private val Colors = AppTilePalette.Graphite

/** Three objects to start a checklist from. The tile itself is not a target, only they are. */
@Composable
internal fun DeskCaptureTile(size: DeskTileSize, env: DeskTileEnv, modifier: Modifier) {
    val enabled = !LocalDeskTileEditing.current
    val capture = { kind: DeskCaptureKind -> { env.onIntent(DeskIntent.Capture(kind)) } }
    DeskTileField(Colors, modifier) {
        CappedFontScale(DeskLowScale) {
            if (size.rows == 1) {
                Row(
                    Modifier.fillMaxSize().padding(start = 16.dp, end = if (enabled) 10.dp else 44.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DeskWordPhrase(
                        stringResource(Res.string.desk_capture_title),
                        16f,
                        maxLines = 3,
                        lineHeight = 1.25f,
                        modifier = Modifier.weight(0.84f).testTag("desk_capture_title"),
                    )
                    DeskCaptureObject(DeskCaptureKind.Photo, enabled, capture(DeskCaptureKind.Photo), Modifier.weight(1f).fillMaxHeight())
                    DeskCaptureObject(DeskCaptureKind.Pdf, enabled, capture(DeskCaptureKind.Pdf), Modifier.weight(0.72f).fillMaxHeight())
                    DeskCaptureObject(DeskCaptureKind.Link, enabled, capture(DeskCaptureKind.Link), Modifier.weight(0.76f).fillMaxHeight())
                }
                return@CappedFontScale
            }
            Column(Modifier.fillMaxSize().padding(start = 12.dp, end = 12.dp, top = 13.dp, bottom = 12.dp)) {
                DeskShrinkText(stringResource(Res.string.desk_capture_title), 14.sp, Colors.soft, Modifier.padding(start = 3.dp).testTag("desk_capture_title"))
                Spacer(Modifier.height(10.dp))
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    val thing = @Composable { kind: DeskCaptureKind, place: Modifier -> DeskCaptureObject(kind, enabled, capture(kind), place) }
                    val beside = snapshotHeight(maxWidth)
                    val across = maxHeight - AcrossFoot - CaptureGap
                    if (maxHeight - beside > SpareMax && (maxWidth - PrintSides) / (across - PrintEnds) <= PrintWide) {
                        // Much height to spare: the snapshot lies across, the other two under it.
                        Column(verticalArrangement = Arrangement.spacedBy(CaptureGap)) {
                            thing(DeskCaptureKind.Photo, Modifier.weight(1f).fillMaxWidth())
                            Row(Modifier.height(AcrossFoot), horizontalArrangement = Arrangement.spacedBy(CaptureGap)) {
                                thing(DeskCaptureKind.Pdf, Modifier.weight(1f).fillMaxHeight())
                                thing(DeskCaptureKind.Link, Modifier.weight(1f).fillMaxHeight())
                            }
                        }
                    } else {
                        Row(Modifier.height(minOf(beside, maxHeight)), horizontalArrangement = Arrangement.spacedBy(CaptureGap)) {
                            thing(DeskCaptureKind.Photo, Modifier.weight(PhotoShare).fillMaxHeight())
                            Column(Modifier.weight(1f - PhotoShare).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(CaptureGap)) {
                                thing(DeskCaptureKind.Pdf, Modifier.weight(1f).fillMaxWidth())
                                thing(DeskCaptureKind.Link, Modifier.weight(1f).fillMaxWidth())
                            }
                        }
                    }
                }
            }
        }
    }
}

private val CaptureGap = 8.dp

/** The snapshot's part of the width it shares with the sheet and the link. */
private const val PhotoShare = 0.545f

/** The paper beside the picture, both sides, and over and under it, with the name. */
private val PrintSides = 12.dp
private val PrintEnds = 40.dp

/** A picture is at most 2:3 upright, or it is a post, and 9:5 across, or it is a strip. */
private const val PrintTall = 1.5f
private const val PrintWide = 1.8f

/** The sheet and the link under a snapshot that lies across. */
private val AcrossFoot = 56.dp

/** More blank than this over and under an upright snapshot, and it lies across. */
private val SpareMax = 26.dp

/** How tall an upright snapshot may be beside the other two in [width]. */
private fun snapshotHeight(width: Dp): Dp = ((width - CaptureGap) * PhotoShare - PrintSides) * PrintTall + PrintEnds
