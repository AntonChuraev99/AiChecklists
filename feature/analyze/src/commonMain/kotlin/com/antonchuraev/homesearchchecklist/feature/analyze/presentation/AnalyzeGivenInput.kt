package com.antonchuraev.homesearchchecklist.feature.analyze.presentation

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.analyze_review_photo_description
import aichecklists.core.designsystem.generated.resources.analyze_source_photo
import aichecklists.core.designsystem.generated.resources.analyze_source_pdf
import aichecklists.core.designsystem.generated.resources.analyze_source_text_short
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.antonchuraev.homesearchchecklist.desingsystem.components.GroupPosition
import com.antonchuraev.homesearchchecklist.desingsystem.components.groupSegment
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDensity
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapeTokens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.model.InputDataType
import org.jetbrains.compose.resources.stringResource

/**
 * The chosen photo on a warm ground; the ground alone while the picture loads. A photo of nearly the
 * card's shape fills it; any other lies on the ground whole, so what was photographed stays readable.
 */
@Composable
internal fun GivenPhoto(photo: ImageBitmap?, height: Dp, modifier: Modifier = Modifier) {
    BoxWithConstraints(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(AppShapeTokens.Group)
            .background(AppSurface.recessed()),
    ) {
        if (photo != null) {
            val shapes = (maxWidth / maxHeight) / (photo.width.toFloat() / photo.height)
            val fills = shapes in 1f / MaxPhotoCrop..MaxPhotoCrop
            Image(
                bitmap = photo,
                contentDescription = stringResource(Res.string.analyze_review_photo_description),
                contentScale = if (fills) ContentScale.Crop else ContentScale.Fit,
                modifier = if (fills) {
                    Modifier.fillMaxSize()
                } else {
                    Modifier
                        .padding(AppDimens.SpacingSm)
                        .aspectRatio(photo.width.toFloat() / photo.height)
                        .clip(MaterialTheme.shapes.small)
                },
            )
        }
    }
}

/** How much longer one side may be than the card shows before the photo is shown whole instead. */
private const val MaxPhotoCrop = 1.25f

/** A chosen file, or a photo that cannot be drawn: its name and what it is. */
@Composable
internal fun GivenFile(type: InputDataType, fileName: String, modifier: Modifier = Modifier) {
    val kind = when (type) {
        InputDataType.PHOTO -> Res.string.analyze_source_photo
        InputDataType.PDF -> Res.string.analyze_source_pdf
        else -> Res.string.analyze_source_text_short
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppDensity.GroupRowGap),
        modifier = modifier
            .fillMaxWidth()
            .groupSegment(GroupPosition.Single)
            .heightIn(min = AppDensity.GroupRowMinHeight)
            .padding(horizontal = AppDensity.GroupRowPaddingHorizontal, vertical = AppDensity.GroupRowPaddingVertical)
            .semantics(mergeDescendants = true) {},
    ) {
        Icon(
            imageVector = if (type == InputDataType.PHOTO) Icons.Outlined.PhotoCamera else Icons.Outlined.Description,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(AppDimens.IconSizeMd),
        )
        Column(Modifier.weight(1f)) {
            Text(
                text = fileName,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(kind),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
