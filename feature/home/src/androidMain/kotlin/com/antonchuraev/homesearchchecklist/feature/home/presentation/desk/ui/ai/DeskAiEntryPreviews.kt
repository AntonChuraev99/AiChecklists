package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapeTokens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskDensity
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.deskRowUnit

/** The two ways in to an own widget: the place on the desk and the row in the bottom plate. */
@PreviewLightDark
@Composable
private fun DeskAiEntryPreview() = Entries(DeskDensity.Regular)

@Preview(name = "ru, 360dp, font 2.0", locale = "ru", widthDp = 360, fontScale = 2f)
@Composable
private fun DeskAiEntryLargestFontPreview() = Entries(DeskDensity.Huge)

@Composable
private fun Entries(density: DeskDensity) = AppTheme(darkTheme = isSystemInDarkTheme()) {
    Column(Modifier.background(AppSurface.ground())) {
        DeskAiPlace(deskRowUnit(density), onClick = {}, modifier = Modifier.padding(AppDimens.SpacingLg))
        DeskAiRow(onClick = {}, modifier = Modifier.background(AppSurface.bottomChrome(), AppShapeTokens.SheetTop))
    }
}
