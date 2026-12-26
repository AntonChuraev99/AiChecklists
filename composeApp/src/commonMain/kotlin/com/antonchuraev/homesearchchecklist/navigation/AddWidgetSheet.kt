package com.antonchuraev.homesearchchecklist.navigation

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.add_widget_button
import aichecklists.core.designsystem.generated.resources.add_widget_preview
import aichecklists.core.designsystem.generated.resources.add_widget_title
import aichecklists.core.designsystem.generated.resources.desk_export_manual_body
import aichecklists.core.designsystem.generated.resources.desk_export_manual_ok
import aichecklists.core.designsystem.generated.resources.desk_export_manual_step1
import aichecklists.core.designsystem.generated.resources.desk_export_manual_step2
import aichecklists.core.designsystem.generated.resources.desk_export_manual_step3
import aichecklists.core.designsystem.generated.resources.voice_call_speed_normal
import aichecklists.core.designsystem.generated.resources.voice_call_speed_slower
import aichecklists.core.designsystem.generated.resources.voice_call_speed_title
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButton
import com.antonchuraev.homesearchchecklist.desingsystem.containers.AdaptiveSheetOrDialog
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapeTokens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskExportOutcome
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskExportSpec
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileBinding
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskWidgetPinner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * The Today launcher widget itself, drawn from the user's own tasks: the same composition the phone
 * screen gets. Decorative, takes no touches. Draws nothing where there are no launcher widgets.
 */
@Composable
internal expect fun TodayWidgetPreview(modifier: Modifier = Modifier)

internal val TodayWidget = DeskExportSpec(DeskTileKind.Today, DeskTileKind.Today.defaultSize, DeskTileBinding.None, sourceTileId = null)

/**
 * "Today, without opening the app": the widget and the button that puts it on the phone screen. A
 * launcher that cannot take it from an app gets the steps by hand instead of the button.
 *
 * @param scope the screen's: the launcher may answer after the sheet is gone.
 */
@Composable
internal fun AddWidgetSheet(
    pinner: DeskWidgetPinner,
    analytics: AnalyticsTracker,
    scope: CoroutineScope,
    onPinned: () -> Unit,
    onDismiss: () -> Unit,
) {
    var byHand by rememberSaveable { mutableStateOf(!pinner.isPinSupported()) }
    var asking by remember { mutableStateOf(false) }

    AdaptiveSheetOrDialog(onDismiss = onDismiss, scrollable = false) {
        AddWidgetContent(
            byHand = byHand,
            asking = asking,
            onAdd = {
                asking = true
                scope.launch {
                    analytics.event(AnalyticsEvents.Desk.EXPORT_REQUESTED, widgetEvent())
                    val outcome = try {
                        pinner.requestPin(TodayWidget)
                    } finally {
                        asking = false
                    }
                    analytics.event(AnalyticsEvents.Desk.EXPORT_RESULT, widgetEvent() + (AnalyticsEvents.Desk.PARAM_OUTCOME to outcome.name.lowercase()))
                    when (outcome) {
                        DeskExportOutcome.Pinned -> onPinned()
                        DeskExportOutcome.Cancelled -> Unit // the user closed the launcher's dialog
                        DeskExportOutcome.Unsupported, DeskExportOutcome.Failed -> byHand = true
                    }
                }
            },
            onDone = onDismiss,
        )
    }
}

private fun widgetEvent(): Map<String, Any> = mapOf(
    AnalyticsEvents.Desk.PARAM_SOURCE to "overview",
    AnalyticsEvents.Desk.PARAM_KIND to TodayWidget.kind.name,
    AnalyticsEvents.Desk.PARAM_SIZE to TodayWidget.size.name,
)

@Composable
internal fun AddWidgetContent(
    byHand: Boolean,
    asking: Boolean,
    onAdd: () -> Unit,
    onDone: () -> Unit,
    preview: @Composable (Modifier) -> Unit = { TodayWidgetPreview(it) },
) {
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(start = 12.dp, end = 12.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(Res.string.add_widget_title),
            style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 8.dp).semantics { heading() },
        )
        val spoken = stringResource(Res.string.add_widget_preview)
        Surface(shape = AppShapeTokens.HeaderCard, color = AppSurface.recessed(), modifier = Modifier.fillMaxWidth()) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.heightIn(min = 220.dp).padding(20.dp).clearAndSetSemantics { contentDescription = spoken },
            ) { preview(Modifier.fillMaxWidth()) }
        }
        if (byHand) {
            Column(Modifier.padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(Res.string.desk_export_manual_body), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                listOf(Res.string.desk_export_manual_step1, Res.string.desk_export_manual_step2, Res.string.desk_export_manual_step3).forEachIndexed { index, step ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.semantics(mergeDescendants = true) {}) {
                        Text("${index + 1}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        Text(stringResource(step), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }
        AppButton(
            text = stringResource(if (byHand) Res.string.desk_export_manual_ok else Res.string.add_widget_button),
            onClick = if (byHand) onDone else onAdd,
            loading = asking,
            shape = AppShapeTokens.Pill,
            modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp),
        )
    }
}

/** The call's own choice of speech speed, outside a call. */
@Composable
internal fun VoiceSpeedSheet(slower: Boolean, onSelect: (slower: Boolean) -> Unit, onDismiss: () -> Unit) {
    AdaptiveSheetOrDialog(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
            Text(
                text = stringResource(Res.string.voice_call_speed_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp).semantics { heading() },
            )
            Column(Modifier.selectableGroup()) {
                listOf(false to Res.string.voice_call_speed_normal, true to Res.string.voice_call_speed_slower).forEach { (value, label) ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(selected = value == slower, role = Role.RadioButton, onClick = { onSelect(value) })
                            .heightIn(min = 56.dp)
                            .padding(horizontal = 20.dp),
                    ) {
                        RadioButton(selected = value == slower, onClick = null)
                        Text(stringResource(label), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }
    }
}
