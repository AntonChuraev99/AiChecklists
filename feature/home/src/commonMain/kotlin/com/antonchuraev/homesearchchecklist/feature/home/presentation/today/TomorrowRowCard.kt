package com.antonchuraev.homesearchchecklist.feature.home.presentation.today

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.desk_tomorrow_add
import aichecklists.core.designsystem.generated.resources.tomorrow_add_more
import aichecklists.core.designsystem.generated.resources.tomorrow_count
import aichecklists.core.designsystem.generated.resources.tomorrow_question
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.questionMotion
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * [TomorrowRow] at the foot of the "everything is done" card, with its coming and going.
 *
 * @param onShown "What about tomorrow?" has been seen.
 * @param onAdd null while the capture dock is open: the row is what the dock was opened from.
 */
@Composable
internal fun TomorrowRowPlace(row: TomorrowRow?, onShown: () -> Unit, onAdd: (() -> Unit)?) {
    // The one that is leaving still has to be drawn.
    var last by remember { mutableStateOf(row) }
    SideEffect { if (row != null) last = row }
    LaunchedEffect(row == TomorrowRow.Ask) {
        if (row != TomorrowRow.Ask) return@LaunchedEffect
        delay(SEEN_MILLIS)
        onShown()
    }
    val (enter, exit) = questionMotion()
    AnimatedVisibility(visible = row != null, enter = enter, exit = exit) {
        (row ?: last)?.let { TomorrowRowCard(it, onAdd) }
    }
}

@Composable
private fun TomorrowRowCard(row: TomorrowRow, onAdd: (() -> Unit)?) {
    val scheme = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.large
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMd),
        modifier = Modifier
            .padding(start = AppDimens.SpacingMd, end = AppDimens.SpacingMd, bottom = AppDimens.SpacingMd)
            .fillMaxWidth()
            .clip(shape)
            .background(scheme.primaryContainer)
            .then(if (onAdd != null) Modifier.clickable(role = Role.Button, onClick = onAdd) else Modifier)
            .testTag(TomorrowRowTag)
            .heightIn(min = 60.dp)
            .padding(start = AppDimens.SpacingLg, end = 10.dp, top = AppDimens.SpacingSm, bottom = AppDimens.SpacingSm),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = when (row) {
                    TomorrowRow.Ask -> stringResource(Res.string.tomorrow_question)
                    is TomorrowRow.Added -> pluralStringResource(Res.plurals.tomorrow_count, row.count, row.count)
                },
                style = MaterialTheme.typography.titleMedium,
                color = scheme.onPrimaryContainer,
            )
            Text(
                text = stringResource(if (row == TomorrowRow.Ask) Res.string.desk_tomorrow_add else Res.string.tomorrow_add_more),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
        }
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(40.dp).background(scheme.primary, CircleShape)) {
            Icon(Icons.Filled.Add, contentDescription = null, tint = scheme.onPrimary)
        }
    }
}

internal const val TomorrowRowTag = "my_day_tomorrow_row"
private const val SEEN_MILLIS = 600L
