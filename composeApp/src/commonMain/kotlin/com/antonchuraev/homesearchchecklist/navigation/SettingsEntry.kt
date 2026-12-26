package com.antonchuraev.homesearchchecklist.navigation

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.error_save_failed
import androidx.compose.material3.DrawerState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.settings.presentation.SettingsScreen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.koin.compose.currentKoinScope

private const val TAG = "Settings"

/** [SettingsScreen] with the call's speech speed, which belongs to the app module and not to settings. */
@Composable
internal fun SettingsEntry(onBackClick: () -> Unit, onNavigationVariantChanged: () -> Unit, drawerState: DrawerState?) {
    val koin = currentKoinScope().getKoin()
    val logger = remember(koin) { koin.get<AppLogger>() }
    // Null hides the row: a setting that nothing obeys is a lie.
    val setting = remember(koin) { koin.getOrNull<VoiceSpeedSetting>() }
    val slower by remember(setting) {
        (setting?.slower ?: emptyFlow()).catch { e -> logger.error(TAG, "reading the voice speed failed: ${e.message}", e) }
    }.collectAsStateWithLifecycle(initialValue = null)
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var choosing by rememberSaveable { mutableStateOf(false) }

    SettingsScreen(
        onBackClick = onBackClick,
        onNavigationVariantChanged = onNavigationVariantChanged,
        drawerState = drawerState,
        voiceSlower = slower,
        onVoiceSpeedClick = { choosing = true },
        snackbarHostState = snackbar,
    )

    val current = slower
    if (choosing && current != null) {
        VoiceSpeedSheet(
            slower = current,
            onSelect = { value ->
                choosing = false
                scope.launch {
                    try {
                        setting?.setSlower(value)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        logger.error(TAG, "saving the voice speed failed: ${e.message}", e)
                        snackbar.showSnackbar(getString(Res.string.error_save_failed))
                    }
                }
            },
            onDismiss = { choosing = false },
        )
    }
}
