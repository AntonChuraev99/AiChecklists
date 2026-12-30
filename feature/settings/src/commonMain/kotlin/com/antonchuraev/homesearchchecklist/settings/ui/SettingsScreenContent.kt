package com.antonchuraev.homesearchchecklist.settings.ui

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.back
import aichecklists.core.designsystem.generated.resources.main_menu
import aichecklists.core.designsystem.generated.resources.overview_row_voice
import aichecklists.core.designsystem.generated.resources.settings_classic_navigation
import aichecklists.core.designsystem.generated.resources.settings_classic_navigation_description
import aichecklists.core.designsystem.generated.resources.settings_dynamic_color
import aichecklists.core.designsystem.generated.resources.settings_dynamic_color_description
import aichecklists.core.designsystem.generated.resources.settings_language
import aichecklists.core.designsystem.generated.resources.settings_language_english
import aichecklists.core.designsystem.generated.resources.settings_language_hindi
import aichecklists.core.designsystem.generated.resources.settings_language_russian
import aichecklists.core.designsystem.generated.resources.settings_language_system
import aichecklists.core.designsystem.generated.resources.settings_theme
import aichecklists.core.designsystem.generated.resources.settings_theme_dark
import aichecklists.core.designsystem.generated.resources.settings_theme_light
import aichecklists.core.designsystem.generated.resources.settings_theme_system
import aichecklists.core.designsystem.generated.resources.settings_title
import aichecklists.core.designsystem.generated.resources.voice_call_speed_normal
import aichecklists.core.designsystem.generated.resources.voice_call_speed_slower
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBackIos
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.DrawerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppSectionHeader
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppSwitch
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppTitleHeader
import com.antonchuraev.homesearchchecklist.desingsystem.components.GroupPosition
import com.antonchuraev.homesearchchecklist.desingsystem.components.groupPositionOf
import com.antonchuraev.homesearchchecklist.desingsystem.components.groupSegment
import com.antonchuraev.homesearchchecklist.desingsystem.containers.AppScaffold
import com.antonchuraev.homesearchchecklist.desingsystem.containers.plateContentWidth
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.settings.domain.AppLanguage
import com.antonchuraev.homesearchchecklist.settings.domain.AppThemeMode
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * Pure UI layer for the Settings screen.
 *
 * Responsibilities:
 *   - Display current theme selection (Light / Dark / System default)
 *   - Display the "Dynamic color" (Material You) opt-in toggle when the
 *     platform supports it — hidden entirely otherwise, so the user never
 *     sees a disabled control they cannot act on.
 *   - Delegate all state changes to [onThemeChange] / [onDynamicColorChange]
 *   - Delegate back navigation to [onBackClick]
 *
 * This composable has NO ViewModel / DI dependencies — android-expert wires
 * those separately.
 *
 * Accessibility:
 *   - Each theme row uses [Modifier.selectable] with [Role.RadioButton] →
 *     TalkBack announces "Light, radio button, 1 of 3" etc.
 *   - RadioButton has `onCheckedChange = null` so the parent Row absorbs
 *     the click and avoids double-toggle.
 *   - Dynamic color row uses [Modifier.toggleable] with [Role.Switch] →
 *     TalkBack announces "Dynamic color, switch, on/off".
 *   - Touch targets are ≥ 48dp via a 56dp minimum row height.
 *   - The page scrolls: with large letters the groups are taller than the screen.
 *
 * @param selectedTheme The currently active [AppThemeMode].
 * @param onThemeChange Called when the user selects a different theme option.
 * @param dynamicColorEnabled Whether Material You is currently opted in.
 * @param dynamicColorSupported Whether the current platform can honor the flag.
 *   When `false` the entire Dynamic Color section is hidden.
 * @param onDynamicColorChange Called when the user toggles Material You.
 * @param selectedLanguage The currently active [AppLanguage].
 * @param onLanguageChange Called when the user selects a different language option.
 * @param onBackClick Called when the user taps the back navigation icon.
 * @param modifier Optional modifier applied to the root scaffold.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreenContent(
    selectedTheme: AppThemeMode,
    onThemeChange: (AppThemeMode) -> Unit,
    dynamicColorEnabled: Boolean,
    dynamicColorSupported: Boolean,
    onDynamicColorChange: (Boolean) -> Unit,
    selectedLanguage: AppLanguage,
    onLanguageChange: (AppLanguage) -> Unit,
    onBackClick: () -> Unit,
    /**
     * True while the app renders the previous (v1) shell. Defaulted so the Android preview file and
     * any other caller that predates this switch keeps compiling and renders the new navigation.
     */
    classicNavigationEnabled: Boolean = false,
    onClassicNavigationChange: (Boolean) -> Unit = {},
    /** The speech speed of a voice call; null draws no row. */
    voiceSlower: Boolean? = null,
    onVoiceSpeedClick: () -> Unit = {},
    /**
     * Host for the "couldn't save" message the classic-layout switch shows when its write fails.
     * Nullable so previews and screenshot tests, which have no route above them, render without one.
     */
    snackbarHostState: SnackbarHostState? = null,
    drawerState: DrawerState? = null,
    modifier: Modifier = Modifier,
) {
    AppScaffold(
        snackbarHost = {
            if (snackbarHostState != null) SnackbarHost(hostState = snackbarHostState)
        },
    ) {
        Column(modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            AppTitleHeader(
                title = stringResource(Res.string.settings_title),
                modifier = Modifier.plateContentWidth(),
                navigationIcon = { NavigationButton(drawerState, onBackClick) },
            )
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            ) {
                Column(Modifier.plateContentWidth().padding(horizontal = AppDimens.ScreenPaddingHorizontal)) {
                    // First: a user on a foreign-locale device needs it to read the rest.
                    AppSectionHeader(stringResource(Res.string.settings_language))
                    RadioGroup(
                        options = listOf(
                            AppLanguage.System to stringResource(Res.string.settings_language_system),
                            AppLanguage.English to stringResource(Res.string.settings_language_english),
                            AppLanguage.Russian to stringResource(Res.string.settings_language_russian),
                            AppLanguage.Hindi to stringResource(Res.string.settings_language_hindi),
                        ),
                        selected = selectedLanguage,
                        onSelect = onLanguageChange,
                    )

                    AppSectionHeader(stringResource(Res.string.settings_theme))
                    RadioGroup(
                        options = listOf(
                            AppThemeMode.Light to stringResource(Res.string.settings_theme_light),
                            AppThemeMode.Dark to stringResource(Res.string.settings_theme_dark),
                            AppThemeMode.System to stringResource(Res.string.settings_theme_system),
                        ),
                        selected = selectedTheme,
                        onSelect = onThemeChange,
                    )
                    if (dynamicColorSupported) {
                        Spacer(Modifier.height(AppDimens.SpacingSm))
                        SwitchCard(
                            title = stringResource(Res.string.settings_dynamic_color),
                            description = stringResource(Res.string.settings_dynamic_color_description),
                            checked = dynamicColorEnabled,
                            onToggle = onDynamicColorChange,
                        )
                    }

                    if (voiceSlower != null) {
                        Spacer(Modifier.height(AppDimens.SpacingXl))
                        ValueCard(
                            title = stringResource(Res.string.overview_row_voice),
                            value = stringResource(if (voiceSlower) Res.string.voice_call_speed_slower else Res.string.voice_call_speed_normal),
                            onClick = onVoiceSpeedClick,
                            modifier = Modifier.testTag("settings_voice"),
                        )
                    }

                    // Last and apart: it restructures the whole app, so it must not invite an idle tap.
                    Spacer(Modifier.height(AppDimens.SpacingXl))
                    SwitchCard(
                        title = stringResource(Res.string.settings_classic_navigation),
                        // Names what the user gets back; a switch that only repeats its title says nothing.
                        description = stringResource(Res.string.settings_classic_navigation_description),
                        checked = classicNavigationEnabled,
                        onToggle = onClassicNavigationChange,
                    )
                    Spacer(Modifier.height(AppDimens.SpacingXl))
                }
            }
        }
    }
}

/** The drawer's hamburger when there is a drawer, the back arrow otherwise. */
@Composable
private fun NavigationButton(drawerState: DrawerState?, onBackClick: () -> Unit) {
    val scope = rememberCoroutineScope()
    if (drawerState != null) {
        IconButton(onClick = { scope.launch { drawerState.open() } }) {
            Icon(Icons.Filled.Menu, stringResource(Res.string.main_menu), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    } else {
        IconButton(onClick = onBackClick) {
            Icon(Icons.AutoMirrored.Filled.ArrowBackIos, stringResource(Res.string.back), tint = MaterialTheme.colorScheme.primary)
        }
    }
}

/** The row owns the click, [RadioButton] gets null: both would answer one tap twice. */
@Composable
private fun <T> RadioGroup(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    Column(Modifier.selectableGroup()) {
        options.forEachIndexed { index, (value, label) ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingLg),
                modifier = Modifier
                    .fillMaxWidth()
                    .groupSegment(groupPositionOf(index, options.size))
                    .selectable(selected = value == selected, onClick = { onSelect(value) }, role = Role.RadioButton)
                    .heightIn(min = 56.dp)
                    .padding(horizontal = 20.dp, vertical = AppDimens.SpacingSm),
            ) {
                RadioButton(selected = value == selected, onClick = null)
                Text(label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

/** The row owns the click, [AppSwitch] gets null: both would answer one tap twice. */
@Composable
private fun SwitchCard(title: String, description: String, checked: Boolean, onToggle: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingLg),
        modifier = Modifier
            .fillMaxWidth()
            .groupSegment(GroupPosition.Single)
            .toggleable(value = checked, onValueChange = onToggle, role = Role.Switch)
            .heightIn(min = 56.dp)
            .padding(horizontal = 20.dp, vertical = AppDimens.SpacingMd),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        AppSwitch(checked = checked, onCheckedChange = null)
    }
}

/** A setting with a few values, chosen in a sheet: its name and the current value under it. */
@Composable
private fun ValueCard(title: String, value: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .fillMaxWidth()
            .groupSegment(GroupPosition.Single)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = 20.dp, vertical = AppDimens.SpacingMd),
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
