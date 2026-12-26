package com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.steps

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.onboarding_sample_notification_a11y
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiCloud
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppMotion
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapeTokens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTileColors
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTilePalette
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.OnboardingPath
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.clockOf
import org.jetbrains.compose.resources.stringResource

/** A morning with the notification as it would come: the same words as the real one, about their own task (screen 3). */
@Composable
internal fun MorningObject(path: OnboardingPath, hasSky: Boolean) {
    val colors = AppTilePalette.Blue
    val clock = clockOf(path.minutes)
    val reduced = LocalReducedMotion.current
    // Once: coming back to the screen finds the notification where it is.
    var dropped by rememberSaveable { mutableStateOf(false) }
    val drop = remember { Animatable(if (dropped || reduced) 1f else 0f) }
    LaunchedEffect(Unit) {
        dropped = true
        drop.animateTo(1f, AppMotion.spatialDefault)
    }
    Column(Modifier.fillMaxWidth().clip(AppShapeTokens.HeaderCard).background(if (hasSky) colors.box else colors.ground)) {
        if (hasSky) {
            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(96.dp)
                    .background(colors.ground)
                    .drawBehind { drawSunrise(colors) }
                    .clearAndSetSemantics {},
            ) {
                Text(
                    text = clock,
                    style = MaterialTheme.typography.displayMedium,
                    color = AppTilePalette.Ink,
                    modifier = Modifier.padding(start = 20.dp, top = AppDimens.SpacingLg),
                )
            }
        }
        val title = path.sample?.title ?: path.task.text
        val body = path.sample?.body.orEmpty()
        val spoken = stringResource(Res.string.onboarding_sample_notification_a11y, title, body)
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier
                .padding(12.dp, if (hasSky) 24.dp else 12.dp, 12.dp, if (hasSky) 20.dp else 12.dp)
                .graphicsLayer {
                    translationY = (drop.value - 1f) * 24.dp.toPx()
                    alpha = drop.value.coerceIn(0f, 1f)
                }
                .fillMaxWidth()
                .background(AppSurface.card(), AppShapeTokens.Group)
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .clearAndSetSemantics { contentDescription = spoken },
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(bottom = 6.dp),
            ) {
                Box(Modifier.size(22.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape), contentAlignment = Alignment.Center) {
                    GistiCloud(width = 18.dp)
                }
                Text("Gisti · $clock", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            // Holds its line until the words are there.
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, minLines = 1)
        }
    }
}

/** The sun half over the horizon, in two rings of its own light. */
private fun DrawScope.drawSunrise(colors: AppTileColors) {
    val centre = Offset(size.width - 66.dp.toPx(), size.height)
    clipRect {
        drawCircle(colors.dim, 60.dp.toPx(), centre, alpha = 0.18f)
        drawCircle(colors.dim, 42.dp.toPx(), centre, alpha = 0.35f)
        drawCircle(AppTilePalette.Sun, 25.dp.toPx(), centre)
    }
    drawLine(colors.soft, Offset(0f, size.height - 1.dp.toPx()), Offset(size.width, size.height - 1.dp.toPx()), 2.dp.toPx())
}
