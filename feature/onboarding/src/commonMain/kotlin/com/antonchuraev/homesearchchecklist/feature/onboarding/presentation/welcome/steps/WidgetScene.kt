package com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.steps

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.add_widget_preview
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapeTokens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import org.jetbrains.compose.resources.stringResource

/** A piece of the phone's screen with the widget on it, their task inside (screen 5). A picture. */
@Composable
internal fun WidgetScene(widget: @Composable (Modifier) -> Unit) {
    val spoken = stringResource(Res.string.add_widget_preview)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.secondaryContainer, AppShapeTokens.HeaderCard)
            .padding(start = 20.dp, end = 20.dp, top = 26.dp, bottom = 24.dp)
            .clearAndSetSemantics { contentDescription = spoken },
    ) {
        widget(Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
            repeat(4) { Box(Modifier.size(46.dp).background(AppSurface.card().copy(alpha = 0.7f), CircleShape)) }
        }
    }
}
