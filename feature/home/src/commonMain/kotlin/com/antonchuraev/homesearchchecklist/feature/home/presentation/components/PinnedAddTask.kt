package com.antonchuraev.homesearchchecklist.feature.home.presentation.components

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.inbox_add_task_row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.chrome.BottomChrome
import com.antonchuraev.homesearchchecklist.desingsystem.chrome.BottomChromeOverrideEffect
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiIcons
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapeTokens
import org.jetbrains.compose.resources.stringResource

internal const val PinnedAddTaskTag = "plate_add_task"

/**
 * Puts "+ Add task" into the v2 shell's bottom plate, above the Ask pill, while [visible].
 *
 * The pill is the chat on every tab, so this is the plate's own door into the quick capture. The screen
 * decides [visible]: only it knows whether the page already offers adding. A no-op outside the v2 shell.
 */
@Composable
internal fun PinnedAddTaskChrome(visible: Boolean, onClick: () -> Unit) {
    val latestOnClick by rememberUpdatedState(onClick)
    // Remembered: the shell compares the row by identity, a new lambda would recompose it every frame.
    val row: @Composable () -> Unit = remember { { PinnedAddTaskButton(onClick = { latestOnClick() }) } }
    BottomChromeOverrideEffect(BottomChrome.Extend(row, gapBelow = AppDimens.SpacingSm).takeIf { visible })
}

/** A tonal pill as wide as the Ask pill under it. Blue fill is taken: the call button and the active tab. */
@Composable
private fun PinnedAddTaskButton(onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(start = AppDimens.SpacingMd, end = AppDimens.SpacingMd, top = AppDimens.SpacingMd),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            onClick = onClick,
            shape = AppShapeTokens.Pill,
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier
                .widthIn(max = PlateContentMaxWidth)
                .fillMaxWidth()
                .testTag(PinnedAddTaskTag)
                .semantics { role = Role.Button },
        ) {
            Row(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .padding(horizontal = AppDimens.SpacingLg, vertical = AppDimens.SpacingSm),
                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSm, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(GistiIcons.Plus, contentDescription = null, modifier = Modifier.size(20.dp))
                Text(
                    text = stringResource(Res.string.inbox_add_task_row),
                    style = MaterialTheme.typography.titleSmall,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** The shell's cap on the Ask pill (`AskPillMaxWidth`). */
private val PlateContentMaxWidth = 640.dp
