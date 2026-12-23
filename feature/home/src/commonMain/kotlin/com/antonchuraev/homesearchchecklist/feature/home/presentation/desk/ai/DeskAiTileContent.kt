package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai

import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPlacement
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileData

/**
 * What the desk shows for an AI widget. Until the [DeskAiEvaluator] exists every recipe is
 * [DeskAiContent.Unsupported]: this build cannot create one, so the only way here is a tile synced from a newer
 * build. The feature zone replaces the body and adds the data it needs.
 */
internal fun aiTileContent(placement: DeskPlacement): DeskTileContent =
    DeskTileContent.Ready(DeskTileData.Ai(placement.recipe, DeskAiContent.Unsupported))
