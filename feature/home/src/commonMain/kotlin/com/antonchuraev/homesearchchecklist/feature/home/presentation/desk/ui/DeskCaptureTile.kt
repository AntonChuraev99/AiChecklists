package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import aichecklists.core.designsystem.generated.resources.*
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DeskCaptureObject(DeskCaptureKind.Photo, enabled, capture(DeskCaptureKind.Photo), Modifier.weight(84f).fillMaxHeight())
                    Column(Modifier.weight(70f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        DeskCaptureObject(DeskCaptureKind.Pdf, enabled, capture(DeskCaptureKind.Pdf), Modifier.weight(1f).fillMaxWidth())
                        DeskCaptureObject(DeskCaptureKind.Link, enabled, capture(DeskCaptureKind.Link), Modifier.weight(1f).fillMaxWidth())
                    }
                }
            }
        }
    }
}
