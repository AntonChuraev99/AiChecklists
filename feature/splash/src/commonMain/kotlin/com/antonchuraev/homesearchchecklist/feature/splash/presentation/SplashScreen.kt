package com.antonchuraev.homesearchchecklist.feature.splash.presentation

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.splash_loading
import aichecklists.core.designsystem.generated.resources.splash_title
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiCloud
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiCloudMood
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun SplashScreen(
    // Creating it is what starts the way into the app.
    @Suppress("UNUSED_PARAMETER") viewModel: SplashViewModel = koinViewModel(),
) {
    var slow by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(SLOW_AFTER_MS)
        slow = true
    }
    SplashContent(slow)
}

/** The cloud and the name. Only a [slow] start says that something is going on. */
@Composable
internal fun SplashContent(slow: Boolean) {
    // Android 12+ draws the same cloud on the system splash screen, in the exact middle of the
    // window (gisti_splash_icon.xml, same width). It is measured from the window, not from the
    // parent: the shell's bottom bar can appear while this screen is still leaving, and the cloud
    // must not jump then.
    val windowHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
    ) {
        Spacer(Modifier.height(((windowHeight - CloudWidth * CLOUD_HEIGHT_RATIO) / 2).coerceAtLeast(0.dp)))
        GistiCloud(width = CloudWidth, mood = if (slow) GistiCloudMood.Think else GistiCloudMood.Idle)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = AppDimens.ScreenPaddingHorizontal),
        ) {
            Text(
                text = stringResource(Res.string.splash_title),
                style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = AppDimens.SpacingXl),
            )
            // The line keeps its height from the start, so that nothing moves when the words come.
            Text(
                text = if (slow) stringResource(Res.string.splash_loading) else "",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = AppDimens.SpacingSm),
            )
        }
    }
}

private const val SLOW_AFTER_MS = 1_500L
private val CloudWidth = 168.dp

/** GistiCloud lays itself out this much lower than it is wide. */
private const val CLOUD_HEIGHT_RATIO = 0.75f
