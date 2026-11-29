package com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.deskseed

import aichecklists.core.designsystem.generated.resources.*
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppMotion
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import org.jetbrains.compose.resources.stringResource

/**
 * One named tile of the onboarding mini Home (DESIGN_SPEC §5.7). [wide] spans the row; two non-wide
 * tiles share one. [rows] is 1 or 2 mini row units (28dp each, 4dp gap).
 */
@Immutable
data class MiniHomeTile(val title: String, val line: String? = null, val wide: Boolean, val rows: Int)

/**
 * The mini Home preview shared by Q1 ("Your Home will start with") and Q2 ("On Home"): named mini
 * tiles that update per tap, in the same order the seed packs them (FEATURE_SPEC §9).
 */
@Composable
fun MiniHome(tiles: List<MiniHomeTile>, modifier: Modifier = Modifier, description: String? = null) {
    val shape = RoundedCornerShape(20.dp)
    val reduced = LocalReducedMotion.current
    Column(
        modifier
            .fillMaxWidth()
            .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier)
            .background(AppSurface.recessed(), shape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .then(if (reduced) Modifier else Modifier.animateContentSize(AppMotion.spatialDefaultAs()))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(MiniGap),
    ) {
        var i = 0
        while (i < tiles.size) {
            val tile = tiles[i]
            if (tile.wide) {
                MiniTile(tile, Modifier.fillMaxWidth())
                i++
            } else {
                val next = tiles.getOrNull(i + 1)?.takeIf { !it.wide }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(MiniGap)) {
                    MiniTile(tile, Modifier.weight(1f))
                    if (next != null) MiniTile(next, Modifier.weight(1f)) else Spacer(Modifier.weight(1f))
                }
                i += if (next != null) 2 else 1
            }
        }
    }
}

@Composable
private fun MiniTile(tile: MiniHomeTile, modifier: Modifier) {
    val shape = RoundedCornerShape(10.dp)
    val h = MiniRow * tile.rows + MiniGap * (tile.rows - 1)
    Box(
        modifier
            .heightIn(min = h)
            .background(AppSurface.card(), shape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Column {
            Text(tile.title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (tile.line != null) {
                Text(tile.line, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

private val MiniRow = 28.dp
private val MiniGap = 4.dp

/**
 * The mini tiles the seed will place (FEATURE_SPEC §9): the hero, one Example per pick, Quick capture.
 * No picks → the default layout (hero, Quick capture, Projects, Week ahead).
 *
 * @param heroTitle "Today" or "Tomorrow" (Q2 follows the chosen day).
 * @param heroLine the own item, "Return library books · 09:00" (Q2 only).
 */
@Composable
fun miniHomeTiles(
    picks: List<OnboardingCategory>,
    heroTitle: String = stringResource(Res.string.desk_tile_today),
    heroLine: String? = null,
): List<MiniHomeTile> {
    val hero = MiniHomeTile(heroTitle, heroLine, wide = true, rows = 2)
    val capture = MiniHomeTile(stringResource(Res.string.desk_capture_title), wide = true, rows = 1)
    if (picks.isEmpty()) {
        return listOf(
            hero,
            capture,
            MiniHomeTile(stringResource(Res.string.desk_tile_projects), wide = false, rows = 1),
            MiniHomeTile(stringResource(Res.string.desk_tile_week), wide = true, rows = 1),
        )
    }
    return listOf(hero) + picks.map { MiniHomeTile(stringResource(it.starterRes), wide = false, rows = 2) } + capture
}
