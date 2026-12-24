package com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiCloud

/**
 * A small read-only mark shown below a user message bubble, indicating how many
 * AI credits were charged to classify the intent.
 *
 * Only rendered when [cost] > 0 (guard lives in [ChatMessageBubble]).
 * Has no onClick — it is purely informational.
 *
 * The cloud is the credits' mark, the same one as in the header's credits button. No fill: the line
 * sits on the page under the bubble.
 *
 * @param cost Credits consumed by the routing layer. Must be > 0 when this composable is called.
 */
@Composable
fun InlineCostBadge(
    cost: Int,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .padding(horizontal = 6.dp, vertical = 2.dp)
            .semantics { /* decorative / informational — no action */ },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        GistiCloud(width = 18.dp)
        Text(
            text = cost.toString(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
