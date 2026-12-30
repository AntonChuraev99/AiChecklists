package com.antonchuraev.homesearchchecklist.feature.home.presentation.components

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.my_day_finished
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiCloud
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiCloudMood
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapeTokens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import org.jetbrains.compose.resources.stringResource

/**
 * The app's one "everything is done": the happy cloud and "You finished everything". My day and a finished
 * project draw it; the Calendar, whose neighbour tab already has the cloud, says the same words in a line.
 *
 * @param caption what exactly was done: "3 tasks done today", "Done: 2".
 * @param footer what comes next, at the foot of the card; it brings its own margins.
 */
@Composable
internal fun AllDoneCard(caption: String, modifier: Modifier = Modifier, footer: (@Composable () -> Unit)? = null) {
    Surface(shape = AppShapeTokens.Group, color = AppSurface.card(), modifier = modifier.fillMaxWidth()) {
        Column {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingXs),
                modifier = Modifier.fillMaxWidth().padding(AppDimens.SpacingXl),
            ) {
                GistiCloud(width = 104.dp, mood = GistiCloudMood.Happy, animated = true)
                Text(
                    text = stringResource(Res.string.my_day_finished),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = AppDimens.SpacingSm),
                )
                Text(
                    text = caption,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            footer?.invoke()
        }
    }
}
