package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskDensity
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileSize
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiCannotReason
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiDraftUi
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiExample
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiFailure
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiPhase
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiStudioUi
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskGutter
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskItemActions
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskTileEnv
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.deskRowUnit
import kotlinx.datetime.TimeZone

private const val TODAY = 20_810L

@PreviewLightDark
@Composable
private fun DeskAiTilesPreview() = Page { env ->
    DeskAiExample.entries.forEach { example ->
        val tile = example.sample(TODAY)
        val tall = deskRowUnit(env.density) * 2 + DeskGutter
        DeskAiTile(tile, DeskTileSize.Square, env, Modifier.width(186.dp).height(tall))
        DeskAiTile(tile, DeskTileSize.Large, env, Modifier.fillMaxWidth().height(tall))
    }
}

@PreviewLightDark
@Preview(name = "ru, 360dp, font 2.0", locale = "ru", widthDp = 360, fontScale = 2f)
@Composable
private fun DeskAiStatusPreview() = Page { env ->
    val phases = listOf(
        DeskAiPhase.Building(isSlow = true),
        DeskAiPhase.NeedsDate("Trip", "Trip"),
        DeskAiPhase.Failed(DeskAiFailure.Offline, null),
        DeskAiPhase.Failed(DeskAiFailure.Server, 20),
        DeskAiPhase.Failed(DeskAiFailure.Disabled, null),
    ) + DeskAiCannotReason.entries.map { DeskAiPhase.Cannot(it, 20) }
    phases.forEach { DeskAiStatusTile(it, deskRowUnit(env.density) * 2 + DeskGutter, remember { mutableFloatStateOf(0f) }, {}, {}) }
}

@PreviewLightDark
@Preview(name = "ru, 360dp, font 2.0", locale = "ru", widthDp = 360, fontScale = 2f)
@Composable
private fun DeskAiBarPreview() = Page {
    val draft = draft(DeskAiExample.Books.sample(TODAY))
    val studio = DeskAiStudioUi(DeskAiPhase.Draft(draft), open = true, buildCost = 20, editCost = 5, balance = 80)
    DeskAiBar(studio, changing = false, {}, {}, {})
    DeskAiBar(studio, changing = true, {}, {}, {})
    DeskAiBar(studio.copy(phase = DeskAiPhase.Editing(draft)), changing = false, {}, {}, {})
}

@PreviewLightDark
@Preview(name = "ru, 360dp, font 2.0", locale = "ru", widthDp = 360, fontScale = 2f)
@Composable
private fun DeskAiDescribePreview() = Page { env ->
    val input = DeskAiStudioUi(DeskAiPhase.Input(), open = true, buildCost = 20, editCost = 5, balance = 80)
    Box { DeskAiDescribeContent(input, env, {}, {}) }
    Box { DeskAiDescribeContent(input.copy(phase = DeskAiPhase.NoCredits("Books"), balance = 7), env, {}, {}) }
    DeskAiGalleryCard(finishing = false, env, {})
}

private fun draft(tile: DeskTileData.Ai) = DeskAiDraftUi(tile, DeskTileSize.Square, listTitle = "Books", newListName = null)

@Composable
private fun Page(content: @Composable (DeskTileEnv) -> Unit) = AppTheme(darkTheme = isSystemInDarkTheme()) {
    val density = DeskDensity.of(LocalDensity.current.fontScale)
    val env = remember(density) { DeskTileEnv(TODAY * 86_400_000L, TimeZone.UTC, density, {}, DeskItemActions.Preview, skeletonDelayMillis = 0L) }
    Column(Modifier.background(AppSurface.ground()).padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(DeskGutter)) { content(env) }
}
