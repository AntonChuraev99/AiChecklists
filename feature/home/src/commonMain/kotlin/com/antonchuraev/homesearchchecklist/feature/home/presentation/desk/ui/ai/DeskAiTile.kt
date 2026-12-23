package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTilePalette
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.CappedFontScale
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskQuietHeader
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskTallScale
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskTileField
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.label

/**
 * Placeholder of the AI widget: its title on a quiet field. Nothing in this build creates one; a tile synced from
 * a newer build lands here. The UI zone replaces it with the tile of DESIGN_SPEC §3, "Update Gisti" included.
 */
@Composable
internal fun DeskAiTile(data: DeskTileData.Ai, modifier: Modifier = Modifier) {
    DeskTileField(AppTilePalette.Graphite, modifier) {
        CappedFontScale(DeskTallScale) {
            Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 14.dp)) {
                DeskQuietHeader(
                    icon = null,
                    title = data.recipe?.title ?: DeskTileKind.AiWidget.label(),
                    titleMaxLines = 2,
                )
            }
        }
    }
}
