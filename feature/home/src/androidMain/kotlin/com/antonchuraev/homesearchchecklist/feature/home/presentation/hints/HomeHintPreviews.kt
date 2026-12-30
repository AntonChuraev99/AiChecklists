package com.antonchuraev.homesearchchecklist.feature.home.presentation.hints

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomeHeaderHost
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomeView

/** All the hints of both views, one under the other; on screen there is only ever one. */
@PreviewLightDark
@Composable
private fun HomeHintPreview() = Hints()

@Preview(name = "ru, 360dp, font 1.5", locale = "ru", widthDp = 360, fontScale = 1.5f)
@Composable
private fun HomeHintLargeFontPreview() = Hints()

@Preview(name = "ru, 360dp, font 2.0", locale = "ru", widthDp = 360, fontScale = 2f)
@Composable
private fun HomeHintLargestFontPreview() = Hints()

@Composable
private fun Hints() = AppTheme(darkTheme = isSystemInDarkTheme()) {
    Column(
        Modifier.background(AppSurface.ground()).padding(AppDimens.SpacingLg),
        verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingMd),
    ) {
        Hint(HomeHintId.Switch, HomeView.Inbox)
        Hint(HomeHintId.Switch, HomeView.Desk)
        Hint(HomeHintId.Add, HomeView.Desk)
        Hint(HomeHintId.Phone, HomeView.Desk)
        Hint(HomeHintId.Cloud, HomeView.Inbox)
    }
}

@Composable
private fun Hint(id: HomeHintId, view: HomeView) {
    val header = remember { HomeHeaderHost().apply { hint = HomeHintUi(id, view, showId = 1L) } }
    HomeHintSlot(header, view, remember { mutableIntStateOf(0) })
}
