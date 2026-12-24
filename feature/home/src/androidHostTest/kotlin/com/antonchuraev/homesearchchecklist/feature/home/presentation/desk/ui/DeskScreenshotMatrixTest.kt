package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ActivityScenario
import com.antonchuraev.homesearchchecklist.desingsystem.adaptive.classifyWindowWidth
import com.antonchuraev.homesearchchecklist.desingsystem.chrome.BottomChrome
import com.antonchuraev.homesearchchecklist.desingsystem.chrome.BottomChromeOverrideState
import com.antonchuraev.homesearchchecklist.desingsystem.chrome.LocalBottomChromeOverride
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapeTokens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskDensity
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskScreenState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileSize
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
import java.util.Locale

/**
 * DESIGN_SPEC §12 screenshot matrix of the Home desk (step 2): every FEATURE_SPEC §8 state the UI can
 * draw, on 360×800 / 412×915 / 600×960, fontScale 1.0 / 1.3 / 1.5 / 2.0 (incl. scrolled to the end
 * above the plate), light + one dark smoke frame, en / ru / hi.
 *
 * ## Not a golden test
 * Forced [RoborazziTaskType.Record] into `build/ux-report/desk/` — the PNGs are the agent's evidence,
 * `verifyRoborazziAndroidHostTest` does not compare them (same contract as `InboxVisualReportTest`).
 *
 *   ./gradlew :feature:home:testAndroidHostTest --tests "*DeskScreenshotMatrixTest*"
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DeskScreenshotMatrixTest(private val frame: Frame) {

    data class Frame(
        val no: Int,
        val state: String,
        val w: Int,
        val h: Int,
        val fontScale: Float,
        val lang: String = "en",
        val dark: Boolean = false,
        val plate: Boolean = false,
        val scrollEnd: Boolean = false,
        /** Robolectric density qualifier; `420dpi` = 2.625, the emulator's, where dp→px rounds. */
        val dpi: String = "xhdpi",
        /** Feed real status/navigation bar insets (Robolectric reports 0 by default). */
        val insets: Boolean = false,
        /** Also a 48dp (3-button) navigation bar — shows a bottom inset counted twice. */
        val navBar: Boolean = false,
    ) {
        val fileName: String
            get() = "desk_%02d_%s_%dx%d_fs%d_%s%s%s%s".format(
                no, state, w, h, (fontScale * 10).toInt(), lang, if (dark) "_dark" else "", if (scrollEnd) "_end" else "",
                if (dpi != "xhdpi") "_$dpi" else "",
            )

        override fun toString(): String = fileName
    }

    @get:Rule
    val composeRule = createEmptyComposeRule()

    /** "liveAdded": flipped after the first frames, so the add is a state CHANGE like on the device. */
    private val added = androidx.compose.runtime.mutableStateOf(false)

    @Test
    fun capture() {
        val land = if (frame.w > frame.h) "-land" else "-port"
        RuntimeEnvironment.setQualifiers("w${frame.w}dp-h${frame.h}dp$land-${frame.dpi}")
        RuntimeEnvironment.setFontScale(frame.fontScale)
        val previous = Locale.getDefault()
        Locale.setDefault(Locale.forLanguageTag(frame.lang))
        try {
            ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
                scenario.onActivity { activity ->
                    if (frame.insets) WindowCompat.setDecorFitsSystemWindows(activity.window, false)
                    activity.setContent {
                        AppTheme(darkTheme = frame.dark) {
                            CompositionLocalProvider(LocalReducedMotion provides true) {
                                Harness(frame)
                            }
                        }
                    }
                }
                composeRule.waitForIdle()
                if (frame.insets) {
                    // After the first composition: Compose's insets listener is attached by then.
                    scenario.onActivity { activity ->
                        val px = activity.resources.displayMetrics.density
                        ViewCompat.dispatchApplyWindowInsets(
                            activity.window.decorView,
                            WindowInsetsCompat.Builder()
                                .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, (STATUS_BAR_DP * px).toInt(), 0, 0))
                                .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, if (frame.navBar) (NAV_BAR_DP * px).toInt() else 0))
                                .build(),
                        )
                    }
                }
                // Tile bounds arrive one layout pass after the first frame (menu anchor).
                composeRule.waitForIdle()
                if (frame.state == "liveAdded" || frame.state == "liveEditAdded") {
                    // The add lands now: the new tile + its snackbar arrive in one emission.
                    added.value = true
                    composeRule.waitForIdle()
                    composeRule.waitForIdle()
                }
                if (frame.scrollEnd) {
                    repeat(SCROLL_SWIPES) {
                        composeRule.onAllNodes(hasScrollAction()).onFirst().performTouchInput { swipeUp() }
                    }
                    composeRule.waitForIdle()
                }
                composeRule.onRoot().captureRoboImage(
                    filePath = "$REPORT_DIR/${frame.fileName}.png",
                    roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
                )
            }
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Composable
    private fun Harness(frame: Frame) {
        val f = DeskFixtures
        val windowClass = classifyWindowWidth(frame.w)
        val density = DeskDensity.of(frame.fontScale)
        when (frame.state) {
            "gallery", "galleryReminder", "galleryChecklist", "galleryReminderSmall" -> SheetFrame {
                val kind = when (frame.state) {
                    "gallery" -> DeskTileKind.Today
                    "galleryChecklist" -> DeskTileKind.Checklist
                    else -> DeskTileKind.NextReminder
                }
                DeskGalleryContent(
                    kinds = DeskTileKind.catalog,
                    selectedKind = kind,
                    selectedSize = if (frame.state == "galleryReminderSmall") DeskTileSize.Small else kind.defaultSize,
                    // The owner's desk: the preview shows the size the tile lands at on it.
                    visible = f.device(density).pack.tiles.map { it.placement },
                    presets = listOf(
                        DeskPresetUi("exam", "Exam prep", listOf(DeskTileKind.Checklist, DeskTileKind.Progress, DeskTileKind.WeekAhead), f.examSamples),
                        DeskPresetUi("groceries", "Groceries board", listOf(DeskTileKind.Checklist, DeskTileKind.Progress)),
                    ),
                    previewContent = { k ->
                        f.activePlacements.firstOrNull { it.kind == k }?.let { f.activeTiles()[it.id] }
                            ?: f.device(density, added = true).tiles[f.DeviceChecklistId].takeIf { k == DeskTileKind.Checklist }
                    },
                    // The sheet draws its previews with the screen's env, density included.
                    env = env(density),
                    onSelectKind = {},
                    onSelectSize = {},
                    onAdd = {},
                    onPreset = {},
                    onSeeAllPresets = {},
                )
            }
            "export" -> SheetFrame {
                DeskExportContent(
                    tileTitle = "Week ahead",
                    kind = DeskTileKind.WeekAhead,
                    content = f.activeTiles()[f.WeekId],
                    env = env(),
                    onAdd = {},
                )
            }
            "exportProjects", "exportToday" -> SheetFrame {
                val kind = if (frame.state == "exportToday") DeskTileKind.Today else DeskTileKind.Projects
                DeskExportContent(
                    tileTitle = kind.label(),
                    kind = kind,
                    content = f.activeTiles()[if (kind == DeskTileKind.Today) f.TodayId else f.ProjectsId],
                    env = env(density),
                    onAdd = {},
                )
            }
            "exportManual" -> SheetFrame { DeskExportManualContent(onOk = {}) }
            else -> {
                val (state, local, highlight) = deskState(frame.state, density)
                val chrome = remember { BottomChromeOverrideState() }
                CompositionLocalProvider(LocalBottomChromeOverride provides if (windowClass == com.antonchuraev.homesearchchecklist.desingsystem.adaptive.AppWindowSizeClass.Compact) chrome else null) {
                    Column(Modifier.fillMaxSize()) {
                        Box(Modifier.weight(1f)) {
                            DeskContent(
                                state = state,
                                onIntent = {},
                                actions = DeskItemActions.Preview,
                                nowMillis = if (frame.state.startsWith("new") || frame.state == "evening") f.NowEvening else f.NowMorning,
                                local = local,
                                onLocalChange = {},
                                windowSizeClass = windowClass,
                                timeZone = f.Tz,
                                skeletonDelayMillis = 0L,
                                highlightItemId = highlight,
                            )
                        }
                        // What the v2 shell draws in its bottom slot: the override, else the plate.
                        when (val active = chrome.active) {
                            is BottomChrome.Replace -> active.content()
                            is BottomChrome.Extend -> Column(Modifier.background(AppSurface.bottomChrome(), AppShapeTokens.SheetTop)) {
                                active.content()
                                FakePlate()
                            }
                            BottomChrome.Hidden -> Unit
                            null -> if (frame.plate) FakePlate()
                        }
                    }
                }
            }
        }
    }

    private fun deskState(name: String, density: DeskDensity): Triple<DeskScreenState, DeskLocalUi, String?> {
        val f = DeskFixtures
        val none = DeskLocalUi()
        return when (name) {
            "active" -> Triple(f.active(density), none, null)
            "new" -> Triple(f.newUser(density), none, f.OwnItem.item.id)
            "menuWeek" -> Triple(f.active(density), none.copy(menuTileId = f.WeekId), null)
            "menuToday" -> Triple(f.active(density), none.copy(menuTileId = f.TodayId), null)
            "editNone" -> Triple(f.editing(null, voice = false), none, null)
            "editSelected" -> Triple(f.editing(f.CaptureId, voice = false), none, null)
            "editSelectedVoice" -> Triple(f.editing(f.CaptureId, voice = true), none, null)
            "editDrag" -> Triple(f.editing(null, voice = false), none.copy(draggingTileId = f.ProjectsId), null)
            "partial" -> Triple(f.partial(), none, null)
            "loading" -> Triple(DeskScreenState.Loading(showSkeleton = true), none, null)
            "loadingFast" -> Triple(DeskScreenState.Loading(showSkeleton = false), none, null)
            "error" -> Triple(DeskScreenState.Error(), none, null)
            "empty" -> Triple(f.empty(), none, null)
            "allDone" -> Triple(f.allDone(), none, null)
            "nothing" -> Triple(f.nothingPlanned(), none, null)
            "overdue" -> Triple(f.overdue(), none, null)
            "evening" -> Triple(f.evening(), none, null)
            "edge" -> Triple(f.edge(density), none, null)
            "tagged" -> Triple(f.tagged(), none, null)
            "materializing" -> Triple(f.materializing(), none, null)
            "pinOffer" -> Triple(f.pinOffer(), none, null)
            "live" -> Triple(f.live(density), none, null)
            "liveFree" -> Triple(f.live(density, freeDay = true), none, null)
            "liveAdded" -> Triple(if (added.value) f.liveAdded(density) else f.live(density, withGrocery = false), none, null)
            "liveEditAdded" -> Triple(
                (if (added.value) f.liveAdded(density) else f.live(density, withGrocery = false))
                    .copy(editMode = com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskEditMode(com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskEditEntry.Overflow)),
                none,
                null,
            )
            "editSnack" -> Triple(f.editing(f.CaptureId, voice = false).copy(snackbar = com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskSnackbar(opId = 4, kind = com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskOpKind.Resize, subject = "New checklist from")), none, null)
            "liveEdit" -> Triple(f.live(density).copy(editMode = com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskEditMode(com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskEditEntry.Overflow)), none, null)
            "snackRemove" -> Triple(f.moved(), none, null)
            "catalog" -> Triple(f.catalog(density), none, null)
            "device" -> Triple(f.device(density), none, null)
            "deviceAdded" -> Triple(f.device(density, added = true), none, null)
            "deviceEditDrag" -> Triple(f.deviceEditing(density), none.copy(draggingTileId = f.ProjectsId), null)
            "deviceEdit" -> Triple(f.deviceEditing(density), none, null)
            "deviceEditWeek" -> Triple(f.deviceEditing(density).let { s -> s.copy(editMode = s.editMode?.copy(selectedTileId = f.WeekId)) }, none, null)
            else -> error("unknown state $name")
        }
    }

    private fun env(density: DeskDensity = DeskDensity.Regular) = DeskTileEnv(
        nowMillis = DeskFixtures.NowMorning,
        timeZone = DeskFixtures.Tz,
        density = density,
        onIntent = {},
        actions = DeskItemActions.Preview,
        skeletonDelayMillis = 0L,
    )

    /** A modal-sheet stand-in: Robolectric does not capture the sheet's window reliably. */
    @Composable
    private fun SheetFrame(content: @Composable () -> Unit) {
        Box(Modifier.fillMaxSize().background(androidx.compose.material3.MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f))) {
            Column(
                Modifier
                    .padding(top = 48.dp)
                    .fillMaxSize()
                    .background(AppSurface.modal(), AppShapeTokens.SheetTop)
                    .verticalScroll(rememberScrollState())
                    .padding(top = 24.dp),
            ) { content() }
        }
    }

    /** The shell's Ask-Gisti plate, approximated: 132dp of bottom chrome with the 28dp shoulders. */
    @Composable
    private fun FakePlate() {
        Box(
            Modifier
                .fillMaxWidth()
                .height(132.dp)
                .background(AppSurface.bottomChrome(), AppShapeTokens.SheetTop),
        )
    }

    companion object {
        private const val REPORT_DIR = "build/ux-report/desk"
        private const val SCROLL_SWIPES = 6
        private const val STATUS_BAR_DP = 24f
        private const val NAV_BAR_DP = 48f

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun frames(): List<Frame> {
            var n = 0
            fun f(state: String, w: Int, h: Int, fs: Float, lang: String = "en", dark: Boolean = false, plate: Boolean = false, end: Boolean = false) =
                Frame(++n, state, w, h, fs, lang, dark, plate, end)
            return listOf(
                // desk-active — sizes × font scales (§12)
                f("active", 360, 800, 1.0f, plate = true),
                f("active", 412, 915, 1.0f, plate = true),
                f("active", 600, 960, 1.0f),
                f("active", 412, 915, 1.3f, plate = true),
                f("active", 360, 800, 1.5f, plate = true),
                f("active", 360, 800, 2.0f, plate = true),
                f("active", 412, 915, 1.0f, plate = true, end = true),
                f("active", 360, 800, 1.5f, plate = true, end = true),
                f("active", 360, 800, 2.0f, plate = true, end = true),
                f("active", 412, 915, 1.0f, dark = true, plate = true),
                // desk-new
                f("new", 360, 800, 1.0f, plate = true),
                f("new", 412, 915, 1.3f, plate = true),
                // tile menu (above, flipped below)
                f("menuWeek", 412, 915, 1.0f, plate = true),
                f("menuToday", 360, 800, 1.0f, plate = true),
                // edit mode — voice hidden / shown
                f("editNone", 412, 915, 1.0f),
                f("editSelected", 412, 915, 1.0f),
                f("editSelectedVoice", 412, 915, 1.0f),
                f("editSelected", 600, 960, 1.0f),
                f("editDrag", 412, 915, 1.0f),
                // §8 states
                f("partial", 412, 915, 1.0f, plate = true),
                f("loading", 412, 915, 1.0f, plate = true),
                f("loadingFast", 360, 800, 1.0f, plate = true),
                f("error", 412, 915, 1.0f, plate = true),
                f("empty", 360, 800, 1.0f, plate = true),
                f("allDone", 412, 915, 1.0f, plate = true),
                f("nothing", 360, 800, 1.0f, plate = true),
                f("overdue", 360, 800, 1.0f, plate = true),
                f("evening", 412, 915, 1.0f, plate = true),
                f("tagged", 412, 915, 1.0f, plate = true),
                f("materializing", 360, 800, 1.0f, plate = true),
                f("pinOffer", 412, 915, 1.0f, plate = true),
                f("snackRemove", 360, 800, 1.0f, plate = true),
                // edge data
                f("edge", 360, 800, 1.0f, plate = true),
                f("edge", 360, 800, 1.5f, plate = true),
                f("edge", 412, 915, 2.0f, plate = true),
                // catalog: every kind at its other sizes
                f("catalog", 412, 915, 1.0f, end = false),
                f("catalog", 412, 915, 1.0f, end = true),
                f("catalog", 360, 800, 1.3f, end = true),
                // locales
                f("active", 360, 800, 1.0f, lang = "ru", plate = true),
                f("active", 412, 915, 1.0f, lang = "hi", plate = true),
                f("new", 360, 800, 1.3f, lang = "ru", plate = true),
                f("editSelectedVoice", 360, 800, 1.0f, lang = "ru"),
                // live emulator data at the emulator's 2.625 density (step 4 milestone A device check)
                Frame(++n, "live", 412, 915, 1.0f, plate = true, dpi = "420dpi", insets = true),
                Frame(++n, "live", 412, 915, 1.0f, plate = true, scrollEnd = true, dpi = "420dpi", insets = true),
                Frame(++n, "live", 412, 915, 1.3f, plate = true, scrollEnd = true, dpi = "420dpi", insets = true),
                Frame(++n, "liveFree", 412, 915, 1.0f, plate = true, dpi = "420dpi", insets = true),
                Frame(++n, "liveAdded", 412, 915, 1.0f, dpi = "420dpi", insets = true),
                Frame(++n, "liveEdit", 412, 915, 1.0f, dpi = "420dpi", insets = true),
                Frame(++n, "live", 360, 800, 2.0f, plate = true, scrollEnd = true),
                Frame(++n, "liveEditAdded", 412, 915, 1.0f, dpi = "420dpi", insets = true),
                Frame(++n, "liveEdit", 412, 915, 1.0f, scrollEnd = true, dpi = "420dpi", insets = true),
                Frame(++n, "catalog", 412, 915, 1.0f, scrollEnd = true, dpi = "420dpi", insets = true),
                Frame(++n, "editSnack", 600, 960, 1.0f, scrollEnd = true, insets = true, navBar = true),
                Frame(++n, "editSnack", 840, 1000, 1.0f, scrollEnd = true, insets = true, navBar = true),
                Frame(++n, "live", 412, 915, 1.3f, plate = true, dpi = "420dpi", insets = true),
                // sheets
                f("gallery", 412, 915, 1.0f),
                f("galleryReminder", 360, 800, 1.5f),
                f("gallery", 360, 800, 1.0f, lang = "ru"),
                f("export", 412, 915, 1.0f),
                f("exportManual", 360, 800, 1.0f),
                // The owner's Pixel 9: 1080×2424 px at a 460dpi override (≈375×843dp), fontScale 1.3.
                Frame(++n, "device", 375, 843, 1.3f, plate = true, dpi = "460dpi", insets = true),
                Frame(++n, "device", 375, 843, 1.3f, plate = true, scrollEnd = true, dpi = "460dpi", insets = true),
                Frame(++n, "deviceAdded", 375, 843, 1.3f, plate = true, scrollEnd = true, dpi = "460dpi", insets = true),
                Frame(++n, "deviceEditDrag", 375, 843, 1.3f, dpi = "460dpi", insets = true),
                Frame(++n, "gallery", 375, 843, 1.3f, dpi = "460dpi"),
                Frame(++n, "galleryChecklist", 375, 843, 1.3f, dpi = "460dpi"),
                // The freshly added empty list lands in the hole beside the brief's Square (top of the desk).
                Frame(++n, "deviceAdded", 375, 843, 1.3f, plate = true, dpi = "460dpi", insets = true),
                // The Wide Today's header "+" beside its status at the narrow width: ru, and 2.0×.
                f("device", 360, 800, 1.0f, lang = "ru", plate = true),
                f("device", 360, 800, 2.0f, plate = true),
                f("catalog", 360, 800, 1.0f, lang = "ru", end = false),
                f("catalog", 360, 800, 2.0f, end = false),
                // The whole catalogue, presets included.
                f("gallery", 412, 2500, 1.0f),
                f("gallery", 360, 2700, 1.0f, lang = "ru"),
                // "Add to home screen": no size choice, the kind's own size (owner, 2026-12-21).
                f("exportProjects", 360, 800, 1.0f),
                f("exportProjects", 360, 800, 1.3f),
                f("exportProjects", 411, 915, 1.0f),
                f("exportProjects", 411, 915, 1.3f),
                f("exportToday", 360, 800, 1.0f),
                f("exportToday", 360, 800, 1.3f),
                f("exportToday", 411, 915, 1.0f),
                f("exportToday", 411, 915, 1.3f),
                f("exportProjects", 360, 800, 1.3f, lang = "ru"),
                // "Small" Next reminder in the gallery at 1.3×: previewed at the size it lands at.
                Frame(++n, "galleryReminderSmall", 375, 843, 1.3f, dpi = "460dpi"),
                // Past 1.15 every Small is full width: no half of a row stays empty beside a Square.
                f("active", 360, 800, 1.3f, plate = true),
                f("active", 412, 915, 1.5f, plate = true),
                f("active", 360, 800, 1.3f, lang = "ru", plate = true),
                // Edit Home at the owner's scale: every name whole beside the ⋮, and a tapped tile's handle.
                Frame(++n, "deviceEdit", 375, 843, 1.3f, dpi = "460dpi", insets = true),
                Frame(++n, "deviceEditWeek", 375, 843, 1.3f, lang = "ru", dpi = "460dpi", insets = true),
                f("deviceEditWeek", 360, 800, 1.3f),
                f("liveEdit", 412, 2200, 1.3f, lang = "ru"),
                f("exportProjects", 375, 843, 1.3f, lang = "ru"),
                f("exportProjects", 360, 800, 1.3f, lang = "hi"),
            )
        }
    }
}
