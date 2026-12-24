package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskFixtures
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.HomeViewMotion
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxScreenState
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.CreditsBadge
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.Locale

/**
 * Contact sheets of the Home header in both views, on the real pages (not goldens: written into
 * `build/ux-report/home-header/` for a human).
 *   ./gradlew :feature:home:testAndroidHostTest --tests "*HomeHeaderVisualReportTest*"
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h700dp-port-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeHeaderVisualReportTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val scene = HomeHeaderScene()
    private val defaultLocale = Locale.getDefault()

    @Before
    fun setUp() = scene.startKoinStubs()

    @After
    fun tearDown() {
        Locale.setDefault(defaultLocale)
        stopKoin()
    }

    private fun show(lang: String = "ru-RU") {
        Locale.setDefault(Locale.forLanguageTag(lang))
        rule.setContent { scene.Content() }
        rule.waitForIdle()
    }

    private fun frame(cropDp: Int): Bitmap {
        rule.waitForIdle()
        val full = rule.onNodeWithTag(HomeHeaderScene.TAG).captureToImage().asAndroidBitmap()
        val soft = full.copy(Bitmap.Config.ARGB_8888, false)
        return Bitmap.createBitmap(soft, 0, 0, soft.width, minOf(soft.height, cropDp * 2))
    }

    private fun credits(n: Int, pro: Boolean = false) {
        scene.credits.value = CreditsBadge(credits = n, isPremium = pro)
    }

    /** Rows of (label, frame), written as one sheet. */
    private fun sheet(name: String, columns: Int, frames: List<Pair<String, Bitmap>>) {
        val gap = 24
        val label = 40
        val rows = frames.chunked(columns)
        val sheet = Bitmap.createBitmap(
            rows.maxOf { r -> r.sumOf { it.second.width + gap } } + gap,
            rows.sumOf { r -> r.maxOf { it.second.height } + label + gap },
            Bitmap.Config.ARGB_8888,
        )
        val canvas = Canvas(sheet).apply { drawColor(android.graphics.Color.WHITE) }
        val ink = Paint().apply { textSize = 26f; isAntiAlias = true }
        var y = 0f
        for (row in rows) {
            var x = gap.toFloat()
            for ((text, bitmap) in row) {
                canvas.drawText(text, x, y + 30f, ink)
                canvas.drawBitmap(bitmap, x, y + label, null)
                x += bitmap.width + gap
            }
            y += row.maxOf { it.second.height } + label + gap
        }
        val file = File("build/ux-report/home-header/$name.png").apply { parentFile!!.mkdirs() }
        file.outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun states_owner() {
        scene.desk = HomeHeaderScene.deskContentRu()
        show()
        scene.fontScale = 1.3f
        sheet(
            "states",
            4,
            listOf(80, 0).flatMap { n ->
                listOf(HomeHeaderScene.LIST to "Список", HomeHeaderScene.DESK to "Виджеты").map { (pane, name) ->
                    credits(n)
                    scene.pane = pane
                    "$name, 1.3, кредиты $n" to frame(680)
                }
            },
        )
    }

    @Test
    fun matrix_ru_zeroCredits() {
        show()
        credits(0)
        for (width in listOf(320, 360, 375, 412)) {
            sheet(
                "matrix_$width",
                2,
                listOf(1f, 1.3f, 1.5f, 2f).flatMap { scale ->
                    listOf(HomeHeaderScene.LIST, HomeHeaderScene.DESK).map { pane ->
                        scene.widthDp = width
                        scene.fontScale = scale
                        scene.pane = pane
                        "$width × $scale" to frame(200)
                    }
                },
            )
        }
    }

    @Test
    fun languages_en() = language("en-US")

    @Test
    fun languages_hi() = language("hi-IN")

    private fun language(tag: String) {
        show(tag)
        scene.fontScale = 1.3f
        sheet(
            "lang_$tag",
            2,
            listOf(80 to false, 0 to false, 0 to true).flatMap { (n, pro) ->
                listOf(HomeHeaderScene.LIST, HomeHeaderScene.DESK).map { pane ->
                    credits(n, pro)
                    scene.pane = pane
                    "$tag $n pro=$pro" to frame(200)
                }
            },
        )
    }

    @Test
    fun specialStates() {
        show()
        scene.fontScale = 1.3f
        val frames = mutableListOf<Pair<String, Bitmap>>()
        scene.inbox = InboxScreenState.Loading
        frames += "загрузка, список" to frame(330)
        scene.inbox = InboxScreenState.Error(message = "Не удалось загрузить", canRetry = true)
        frames += "ошибка, список" to frame(330)
        scene.inbox = HomeHeaderScene.inboxContent()
        scene.dockOpen = true
        frames += "док открыт" to frame(330)
        scene.dockOpen = false
        scene.pane = HomeHeaderScene.BORROWED
        frames += "временный список" to frame(330)
        scene.pane = HomeHeaderScene.DESK
        scene.deskLocal.value = scene.deskLocal.value.copy(menuTileId = DeskFixtures.TodayId)
        frames += "меню плитки" to frame(330)
        scene.deskLocal.value = scene.deskLocal.value.copy(menuTileId = null)
        scene.desk = DeskScreenState.Loading(showSkeleton = true)
        frames += "загрузка, виджеты" to frame(330)
        scene.desk = DeskScreenState.Error()
        frames += "ошибка, виджеты" to frame(330)
        scene.desk = HomeHeaderScene.deskContent()
        rule.waitForIdle()
        runBlocking { scene.host.desk!!.scroll.scrollTo(60) }
        frames += "прокрутка 30dp" to frame(330)
        runBlocking { scene.host.desk!!.scroll.scrollTo(0) }
        scene.dark = true
        frames += "тёмная, виджеты" to frame(330)
        scene.pane = HomeHeaderScene.LIST
        frames += "тёмная, список" to frame(330)
        sheet("special", 4, frames)
    }

    @Test
    fun projectPage_withItsMenu() {
        scene.inbox = HomeHeaderScene.inboxContent(selected = 1, projectTitle = "Ремонт квартиры на Садовой улице")
        scene.fontScale = 1.3f
        show()
        val page = frame(330)
        scene.inbox = HomeHeaderScene.inboxContent(selected = 1, projectTitle = "Ремонт квартиры на Садовой улице", menuOpen = true)
        rule.waitForIdle()
        val menu = rule.onNode(isPopup()).captureToImage().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
        sheet("project", 2, listOf("длинное имя" to page, "меню" to menu))
    }

    /** The switch alone decides these frames: every spring stands at the same progress. */
    @Test
    fun progress_still() {
        val motion = HomeViewMotion(HomeHeaderScene.LIST)
        scene.held = motion
        scene.desk = HomeHeaderScene.deskContentRu()
        show()
        scene.fontScale = 1.3f
        rule.mainClock.autoAdvance = false
        scene.pane = HomeHeaderScene.DESK // composes both pages; the springs are put back by hand below
        androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        rule.mainClock.advanceTimeBy(48)
        val frames = listOf(0f, 0.25f, 0.5f, 0.75f, 1f).map { p ->
            runBlocking { motion.holdAt(p) }
            androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
            rule.mainClock.advanceTimeByFrame()
            "p = $p" to still()
        }
        sheet("progress", 5, frames)
    }

    @Test
    fun motion_thereAndBack() {
        scene.desk = HomeHeaderScene.deskContentRu()
        show()
        scene.fontScale = 1.3f
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        for ((name, pane) in listOf("there" to HomeHeaderScene.DESK, "back" to HomeHeaderScene.LIST)) {
            scene.pane = pane
            androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
            var at = 0L
            val frames = listOf(48L, 96L, 128L, 176L, 240L, 400L).map { ms ->
                rule.mainClock.advanceTimeBy(ms - at)
                at = ms
                "$ms мс, p = ${"%.2f".format(scene.motion!!.progress)}" to still()
            }
            sheet("motion_$name", 6, frames)
            rule.mainClock.advanceTimeBy(1_500)
        }
    }

    /** With the clock stopped: no waitForIdle, it would run the motion out. */
    private fun still(): Bitmap {
        val full = rule.onNodeWithTag(HomeHeaderScene.TAG).captureToImage().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
        return Bitmap.createBitmap(full, 0, 0, full.width, minOf(full.height, 330 * 2))
    }
}
