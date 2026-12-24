package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskCellRect
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskDensity
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPackedTile
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPlacement
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileSize
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.deskPreviewRenderSize
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Widget audit (owner's Pixel 9: 375×843dp at 460dpi, fontScale 1.3): every kind × every size the
 * gallery offers, drawn twice in one frame — the gallery's scaled preview well (the real tile at the
 * Regular box, as `DeskGalleryContent` draws it) and the tile at its true desk geometry, with the
 * gallery's data and, where the owner's desk has the kind, with the owner's data.
 *
 * Plus the Week ahead Large agenda at 0 / 2 / 8 tasks at the owner config and at 360×800 / 1.0.
 *
 * Not a golden test: forced [RoborazziTaskType.Record] into `build/ux-report/desk-audit/`.
 *
 *   ./gradlew :feature:home:testAndroidHostTest --tests "*DeskTileAuditShotsTest*"
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DeskTileAuditShotsTest(private val frame: Frame) {

    data class Frame(
        val no: Int,
        val kind: DeskTileKind,
        val size: DeskTileSize,
        val w: Int = 375,
        val h: Int = 843,
        val fontScale: Float = 1.3f,
        val dpi: String = "460dpi",
        /** Week ahead only: the agenda's task count (0 / 2 / 8); `null` = the gallery's data. */
        val weekTasks: Int? = null,
    ) {
        val fileName: String
            get() = "audit_%02d_%s_%s%s_%dx%d_fs%d".format(
                no, kind.name, size.name, weekTasks?.let { "_tasks$it" } ?: "", w, h, (fontScale * 10).toInt(),
            )

        override fun toString(): String = fileName
    }

    @get:Rule
    val composeRule = createEmptyComposeRule()

    @Test
    fun capture() {
        RuntimeEnvironment.setQualifiers("w${frame.w}dp-h${frame.h}dp-port-${frame.dpi}")
        RuntimeEnvironment.setFontScale(frame.fontScale)
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    AppTheme(darkTheme = false) {
                        CompositionLocalProvider(LocalReducedMotion provides true) { Audit(frame) }
                    }
                }
            }
            composeRule.waitForIdle()
            composeRule.waitForIdle()
            composeRule.onRoot().captureRoboImage(
                filePath = "$REPORT_DIR/${frame.fileName}.png",
                roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
            )
        }
    }

    @Composable
    private fun Audit(frame: Frame) {
        val f = DeskFixtures
        val density = DeskDensity.of(frame.fontScale)
        val env = DeskTileEnv(
            nowMillis = f.NowMorning,
            timeZone = f.Tz,
            density = density,
            onIntent = {},
            actions = DeskItemActions.Preview,
            skeletonDelayMillis = 0L,
        )
        val device = f.device(density, added = true)
        val visible = f.device(density).pack.tiles.map { it.placement }
        val gallery: DeskTileContent? = frame.weekTasks?.let { DeskTileContent.Ready(f.weekAheadOf(it)) }
            ?: f.activePlacements.firstOrNull { it.kind == frame.kind }?.let { f.activeTiles()[it.id] }
            ?: device.tiles[f.DeviceChecklistId].takeIf { frame.kind == DeskTileKind.Checklist }
        val owner: DeskTileContent? = if (frame.weekTasks != null) {
            null
        } else {
            device.pack.tiles.firstOrNull { it.placement.kind == frame.kind }?.let { device.tiles[it.placement.id] }
                ?.takeIf { it != gallery }
        }
        val renderSize = deskPreviewRenderSize(visible, frame.kind, frame.size, density)
        val unit = deskRowUnit(density)
        val col = (frame.w.dp - DeskPagePadding * 2 - DeskGutter * 3) / 4
        val tileW = col * renderSize.cols + DeskGutter * (renderSize.cols - 1)
        val tileH = unit * renderSize.rows + DeskGutter * (renderSize.rows - 1)
        Column(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(horizontal = DeskPagePadding, vertical = 8.dp),
        ) {
            Text("${frame.kind} ${frame.size} → renders ${renderSize}", style = MaterialTheme.typography.labelMedium)
            if (frame.weekTasks == null) {
                // The gallery sheet's own insets: 16dp page + 16dp inside the expanded kind card.
                Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    DeskTilePreviewWell(frame.kind, frame.size, gallery, env, renderSize = renderSize)
                }
            }
            listOfNotNull(gallery, owner).forEachIndexed { i, content ->
                Spacer(Modifier.height(8.dp))
                DeskTile(
                    packed = DeskPackedTile(
                        placement = DeskPlacement(id = 900L + i, kind = frame.kind, size = frame.size, order = 0),
                        renderSize = renderSize,
                        cells = DeskCellRect(0, 0, renderSize.cols, renderSize.rows),
                    ),
                    content = content,
                    env = env,
                    modifier = Modifier.requiredSize(tileW, tileH),
                )
            }
        }
    }

    companion object {
        private const val REPORT_DIR = "build/ux-report/desk-audit"

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun frames(): List<Frame> {
            var n = 0
            val catalog = DeskTileKind.catalog.flatMap { kind -> kind.sizes.map { size -> Frame(++n, kind, size) } }
            val week = listOf(0, 2, 8).flatMap { tasks ->
                listOf(
                    Frame(++n, DeskTileKind.WeekAhead, DeskTileSize.Large, weekTasks = tasks),
                    Frame(++n, DeskTileKind.WeekAhead, DeskTileSize.Large, w = 360, h = 800, fontScale = 1.0f, dpi = "xhdpi", weekTasks = tasks),
                )
            }
            return catalog + week
        }
    }
}
