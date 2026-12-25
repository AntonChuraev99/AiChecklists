package com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens

/** One place the user's content can come from: photo, file, link, voice. */
internal class SourceTile(
    val icon: ImageVector,
    val label: String,
    val testTag: String,
    val onClick: () -> Unit,
)

/** Equal tiles in one row, or two by two when large text would break a label mid-word. */
@Composable
internal fun SourceTileGrid(tiles: List<SourceTile>, modifier: Modifier = Modifier, fill: Color = Color.Transparent) {
    val perRow = if (LocalDensity.current.fontScale >= 1.3f) 2 else tiles.size
    Column(verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingSm), modifier = modifier) {
        tiles.chunked(perRow).forEach { SourceTileRow(it, fill = fill) }
    }
}

/** Equal tiles in one row; a label that wraps makes the whole row taller. */
@Composable
internal fun SourceTileRow(tiles: List<SourceTile>, modifier: Modifier = Modifier, fill: Color = Color.Transparent) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSm),
        modifier = modifier.fillMaxWidth().height(IntrinsicSize.Max),
    ) {
        tiles.forEach { tile ->
            Surface(
                onClick = tile.onClick,
                shape = RoundedCornerShape(20.dp),
                color = fill,
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .heightIn(min = 72.dp)
                    .testTag(tile.testTag)
                    .semantics { role = Role.Button },
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp),
                ) {
                    Icon(tile.icon, contentDescription = null, modifier = Modifier.size(24.dp))
                    Text(
                        text = tile.label,
                        style = MaterialTheme.typography.labelMedium,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        }
    }
}
