package com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.due_preset_tomorrow
import aichecklists.core.designsystem.generated.resources.smart_add_chip_today
import aichecklists.core.designsystem.generated.resources.task_sheet_other_date
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antonchuraev.homesearchchecklist.core.common.api.currentTimeMillis
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.dateForm
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.label
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.TodayViewModel
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Instant

/** The due tiles in one row; with large text the last one goes under the others. */
@Composable
internal fun DueTileRow(tiles: List<DueTile>, onTileClick: (DueTile) -> Unit, modifier: Modifier = Modifier) {
    val perRow = if (LocalDensity.current.fontScale >= LargeFontScale) 2 else 3
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingSm)) {
        tiles.chunked(perRow).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSm),
            ) {
                row.forEach { tile -> Tile(tile, { onTileClick(tile) }, Modifier.weight(1f).fillMaxHeight()) }
            }
        }
    }
}

@Composable
private fun Tile(tile: DueTile, onClick: () -> Unit, modifier: Modifier) {
    val (title, detail) = tile.texts()
    val content = if (tile.selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    Column(
        modifier = modifier
            .heightIn(min = 60.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(if (tile.selected) MaterialTheme.colorScheme.primary else AppSurface.recessed())
            .selectable(selected = tile.selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = AppDimens.SpacingXs, vertical = AppDimens.SpacingSm)
            .testTag("task_sheet_due_${tile.id.name.lowercase()}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp,
            ),
            color = content,
            textAlign = TextAlign.Center,
            maxLines = if (detail == null) 2 else 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (detail != null) Text(
            text = detail,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.sp),
            color = content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun localDate(atMillis: Long) =
    Instant.fromEpochMilliseconds(atMillis).toLocalDateTime(TimeZone.currentSystemDefault()).date

@Composable
private fun DueTile.texts(): Pair<String, String?> {
    val time = atMillis?.let(TodayViewModel::formatTime).orEmpty()
    return when (id) {
        DueTileId.TODAY -> stringResource(Res.string.smart_add_chip_today) to time
        DueTileId.TOMORROW -> stringResource(Res.string.due_preset_tomorrow) to time
        DueTileId.PICK -> if (atMillis == null) {
            stringResource(Res.string.task_sheet_other_date) to null
        } else {
            dateForm(localDate(atMillis), today = localDate(currentTimeMillis())).label() to time
        }
    }
}

