package com.antonchuraev.homesearchchecklist.feature.home.presentation.projects

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.project_look_failed
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.antonchuraev.homesearchchecklist.feature.paywall.presentation.components.CreditsChipSource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/**
 * Route composable for the v2 Projects tab.
 *
 * Public because App.kt (module `composeApp`) mounts it from `entry<AppNavRoute.Projects>`;
 * [ProjectsScreen] stays a pure state-in / intents-out composable so it can be previewed and
 * screenshot-tested without Koin. Mirrors `InboxRoute` / `TodayRoute`.
 *
 * A failed read is a persistent, retryable [ProjectsScreenState.Error]; the one snackbar is a look
 * (colour or emoji) that could not be saved.
 */
@Composable
fun ProjectsRoute(
    contentBottomPadding: Dp = 0.dp,
    /**
     * Analytics `source` for the top bar's AI-credits chip — see [ProjectsScreen]. Defaulted to
     * [CreditsChipSource.V2_PROJECTS] rather than to null: this route exists only in the v2 arm, so
     * a host that omitted it would silently drop the tab's only paywall entry point, which is the
     * exact defect this chip was added to fix.
     */
    creditsSource: String? = CreditsChipSource.V2_PROJECTS,
    viewModel: ProjectsViewModel = koinViewModel(),
) {
    val state by viewModel.screenState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val lookFailed = rememberUpdatedState(stringResource(Res.string.project_look_failed))
    LaunchedEffect(viewModel) {
        viewModel.sideEffect.collect { effect ->
            when (effect) {
                ProjectsSideEffect.LookNotSaved -> snackbarHostState.showSnackbar(lookFailed.value)
            }
        }
    }

    ProjectsScreen(
        state = state,
        onIntent = viewModel::sendIntent,
        contentBottomPadding = contentBottomPadding,
        creditsSource = creditsSource,
        snackbarHostState = snackbarHostState,
    )
}
