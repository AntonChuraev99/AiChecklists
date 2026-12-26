package com.antonchuraev.homesearchchecklist.feature.home.presentation.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppSkeletonLine
import com.antonchuraev.homesearchchecklist.desingsystem.components.groupEdgePadding
import com.antonchuraev.homesearchchecklist.desingsystem.components.groupPositionOf
import com.antonchuraev.homesearchchecklist.desingsystem.components.groupSegment
import com.antonchuraev.homesearchchecklist.desingsystem.containers.adaptiveContentWidth
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDensity
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens

/**
 * The loading state of a tab's list: the SHAPE of the card that is arriving, so the layout does not jump
 * when the real rows land. The widths are uneven by design: five identical bars read as a graphic, five
 * ragged ones as text.
 *
 * @param rowMinHeight the height of the rows it stands for.
 */
@Composable
internal fun ListSkeleton(modifier: Modifier = Modifier, rowMinHeight: Dp = AppDensity.GroupRowMinHeight) {
    Column(
        modifier = modifier
            .fillMaxSize()
            // The width treatment of the real lists, so a wide window does not show a full-bleed skeleton
            // that snaps to a narrower column.
            .wrapContentWidth(Alignment.CenterHorizontally)
            .adaptiveContentWidth()
            .padding(horizontal = AppDimens.ScreenPaddingHorizontal)
            .padding(top = AppDimens.SpacingSm)
            .testTag("list_skeleton"),
    ) {
        SkeletonWidthFractions.forEachIndexed { index, fraction ->
            val position = groupPositionOf(index, SkeletonWidthFractions.size)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .groupSegment(position)
                    .groupEdgePadding(position)
                    .heightIn(min = rowMinHeight)
                    .padding(
                        horizontal = AppDensity.GroupRowPaddingHorizontal,
                        vertical = AppDensity.GroupRowPaddingVertical,
                    ),
                contentAlignment = Alignment.CenterStart,
            ) {
                AppSkeletonLine(widthFraction = fraction)
            }
        }
    }
}

private val SkeletonWidthFractions = listOf(0.72f, 0.55f, 0.84f, 0.44f, 0.66f)
