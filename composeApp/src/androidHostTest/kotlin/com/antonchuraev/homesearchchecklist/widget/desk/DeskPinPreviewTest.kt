package com.antonchuraev.homesearchchecklist.widget.desk

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.RemoteViews
import android.widget.TextView
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.DpSize
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import androidx.test.core.app.ApplicationProvider
import com.antonchuraev.aichecklists.R
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppLanguage
import com.antonchuraev.homesearchchecklist.core.datastore.api.LanguageRepository
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTilePalette
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistDao
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistEntity
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistFillDao
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistFillEntity
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskExportOutcome
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskExportSpec
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileBinding
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.widget.data.WidgetRepository
import com.antonchuraev.homesearchchecklist.widget.data.WidgetStateManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowAppWidgetManager
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.lang.reflect.Proxy
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/**
 * The picture in the system's "Add to home screen" dialog, taken from the request the launcher receives:
 * it is the widget as it will stand after the tap, in the cells its provider asks for.
 */
@OptIn(ExperimentalGlanceRemoteViewsApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-rUS-w411dp-h891dp-xhdpi", shadows = [DeskPinPreviewTest.PinRequests::class])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DeskPinPreviewTest {

    /** Keeps the request's extras and refuses it, so the pinner does not wait for a dialog. */
    @Implements(AppWidgetManager::class)
    class PinRequests : ShadowAppWidgetManager() {
        @Implementation
        override fun requestPinAppWidget(provider: ComponentName?, extras: Bundle?, successCallback: PendingIntent?): Boolean {
            requests += extras
            return false
        }
    }

    private val context: Context = ApplicationProvider.getApplicationContext()
    /** One moment for both pictures: the sun of a free day follows the clock. */
    private val now = System.currentTimeMillis()
    private val repository = WidgetRepository(checklistDao, fillDao, noReminders)

    @Before
    fun setUp() {
        requests.clear()
        startKoin {
            modules(
                module {
                    single { repository }
                    single<AppLogger> { Logger }
                    single<LanguageRepository> { English }
                },
            )
        }
        val shadow = Shadows.shadowOf(AppWidgetManager.getInstance(context))
        shadow.setRequestPinAppWidgetSupported(true)
        PROVIDERS.forEach { (kind, xml) ->
            val attributes = providerAttributes(xml)
            shadow.addInstalledProvider(
                AppWidgetProviderInfo().apply {
                    provider = ComponentName(context.packageName, DeskWidgetKinds.receiverFor(kind).name)
                    minWidth = attributes.minWidthDp * DENSITY
                    minHeight = attributes.minHeightDp * DENSITY
                },
            )
        }
    }

    @After
    fun tearDown() = stopKoin()

    @Test
    fun theDialogShowsTheWidgetAsItWillStand() = runBlocking {
        val pinner = AndroidDeskWidgetPinner(context, WidgetStateManager(context), Logger, clock = { now })
        val problems = mutableListOf<String>()
        DeskTileKind.catalog.forEach { kind ->
            val attributes = providerAttributes(PROVIDERS.getValue(kind))
            val w = if (attributes.cols == 4) 270 else 126
            val h = if (attributes.rows == 2) 180 else 81
            // What a launcher picks for a placed widget of these cells.
            val step = DESK_WIDGET_SIZES.filter { it.width.value <= w && it.height.value <= h }.maxBy { it.width.value * it.height.value }
            val binding = if (kind in PER_LIST) DeskTileBinding.Checklist(LIST) else DeskTileBinding.None
            val placed = placedWidget(kind, binding, step).inflate(w, h)
            kind.sizes.forEach { size ->
                requests.clear()
                val outcome = pinner.requestPin(DeskExportSpec(kind, size, binding, sourceTileId = null))
                assertEquals(DeskExportOutcome.Unsupported, outcome)
                val preview = assertNotNull(requests.single()?.preview(), "$kind/$size: no preview in the request")
                val shown = preview.inflate(w, h)
                System.getenv("DESK_WIDGET_SHOTS")?.let { preview.inflate(BOX_W * attributes.cols / 2, BOX_H * attributes.rows).draw(File(it, "pin_${kind}_$size.png")) }
                if (!shown.picture().sameAs(placed.picture())) {
                    problems += "$kind/$size: the dialog shows ${shown.texts()}, the placed ${attributes.cols}x${attributes.rows} widget ${placed.texts()}"
                }
            }
        }
        assertEquals("", problems.joinToString("\n"))
    }

    /** The dialog's picture has the sky of its hour, too. */
    @Test
    fun theDialogsSkyFollowsTheHour() = runBlocking {
        var at = now
        val pinner = AndroidDeskWidgetPinner(context, WidgetStateManager(context), Logger, clock = { at })
        val shown = listOf(12, 19, 23).map { hour ->
            requests.clear()
            at = java.time.LocalDate.of(2026, 12, 22).atTime(hour, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
            pinner.requestPin(DeskExportSpec(DeskTileKind.Today, DeskTileKind.Today.defaultSize, DeskTileBinding.None, sourceTileId = null))
            assertNotNull(requests.single()?.preview()).inflate(270, 180).picture().getPixel(270, 6)
        }
        assertEquals(listOf(AppTilePalette.Blue, AppTilePalette.BlueEvening, AppTilePalette.BlueNight).map { it.ground.toArgb() }, shown)
    }

    private suspend fun placedWidget(kind: DeskTileKind, binding: DeskTileBinding, step: DpSize): RemoteViews {
        val target = resolveDeskWidgetTarget(DeskExportSpec(kind, kind.defaultSize, binding, sourceTileId = null), repository)
        val data = repository.observeDeskWidgetData(kind, target).first()
        return GlanceRemoteViews().compose(context, step) { DeskWidgetContent(kind = kind, target = target, data = data, nowMillis = now) }.remoteViews
    }

    @Suppress("DEPRECATION")
    private fun Bundle.preview(): RemoteViews? = getParcelable(AppWidgetManager.EXTRA_APPWIDGET_PREVIEW)

    private fun RemoteViews.inflate(w: Int, h: Int): View {
        val parent = FrameLayout(context)
        parent.addView(apply(context, parent), ViewGroup.LayoutParams(-1, -1))
        val exact = { dp: Int -> View.MeasureSpec.makeMeasureSpec(dp * DENSITY, View.MeasureSpec.EXACTLY) }
        parent.measure(exact(w), exact(h))
        parent.layout(0, 0, w * DENSITY, h * DENSITY)
        return parent
    }

    private fun View.picture(): Bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { draw(Canvas(it)) }

    private fun View.draw(file: File) {
        file.parentFile?.mkdirs()
        file.outputStream().use { picture().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun View.texts(): List<String> = when (this) {
        is ViewGroup -> (0 until childCount).flatMap { getChildAt(it).texts() }
        is TextView -> listOf(text.toString())
        else -> emptyList()
    }

    private class ProviderAttributes(val cols: Int, val rows: Int, val minWidthDp: Int, val minHeightDp: Int)

    private fun providerAttributes(xml: Int): ProviderAttributes {
        val parser = context.resources.getXml(xml)
        while (parser.eventType != XmlPullParser.START_TAG) parser.next()
        fun dp(name: String) = parser.getAttributeValue(ANDROID, name).takeWhile { it.isDigit() }.toInt()
        return ProviderAttributes(
            cols = parser.getAttributeIntValue(ANDROID, "targetCellWidth", 0),
            rows = parser.getAttributeIntValue(ANDROID, "targetCellHeight", 0),
            minWidthDp = dp("minWidth"),
            minHeightDp = dp("minHeight"),
        )
    }

    private object English : LanguageRepository {
        override val language: Flow<AppLanguage> = flowOf(AppLanguage.System)
        override suspend fun setLanguage(language: AppLanguage) = Unit
    }

    private object Logger : AppLogger {
        override fun debug(tag: String, message: String) = Unit
        override fun info(tag: String, message: String) = Unit
        override fun warning(tag: String, message: String) = Unit
        override fun error(tag: String, message: String, throwable: Throwable?): Unit = throw AssertionError("$tag: $message", throwable)
    }

    private companion object {
        const val ANDROID = "http://schemas.android.com/apk/res/android"
        const val DENSITY = 2
        const val LIST = 1L

        /** The Pixel Launcher dialog's box for two columns by one row. */
        const val BOX_W = 180
        const val BOX_H = 100

        val requests = mutableListOf<Bundle?>()
        val PER_LIST = setOf(DeskTileKind.Checklist, DeskTileKind.Progress)
        val PROVIDERS = mapOf(
            DeskTileKind.Today to R.xml.desk_widget_today_info,
            DeskTileKind.NextReminder to R.xml.desk_widget_next_reminder_info,
            DeskTileKind.Checklist to R.xml.desk_widget_checklist_info,
            DeskTileKind.Progress to R.xml.desk_widget_progress_info,
            DeskTileKind.WeekAhead to R.xml.desk_widget_week_ahead_info,
            DeskTileKind.QuickCapture to R.xml.desk_widget_quick_capture_info,
            DeskTileKind.Projects to R.xml.desk_widget_projects_info,
        )

        val lists = listOf("Shopping", "Trip", "Home").mapIndexed { i, name -> ChecklistEntity(id = LIST + i, name = name, items = emptyList()) }
        val fills = lists.map { list ->
            ChecklistFillEntity(
                id = 10 + list.id,
                checklistId = list.id,
                name = list.name,
                coverImagePath = null,
                items = List(7) { ChecklistFillItem(text = "Item $it", checked = it < list.id) },
                createdAt = 0L,
                isDefault = true,
            )
        }

        val checklistDao = dao<ChecklistDao> { method, id ->
            when (method) {
                "observeProjects", "observeChecklists" -> flowOf(lists)
                "observeChecklistById" -> flowOf(lists.firstOrNull { it.id == id })
                "getById" -> lists.firstOrNull { it.id == id }
                else -> error("ChecklistDao.$method")
            }
        }
        val fillDao = dao<ChecklistFillDao> { method, id ->
            when (method) {
                "observeAllDefaultFills" -> flowOf(fills)
                "observeDefaultFillByChecklistId" -> flowOf(fills.firstOrNull { it.checklistId == id })
                else -> error("ChecklistFillDao.$method")
            }
        }

        /** No widget of the dialog ticks anything. */
        val noReminders = dao<ChecklistReminderScheduler> { method, _ -> error("ChecklistReminderScheduler.$method") }

        /** A read-only DAO: [answer] gets the method's name and its first argument. */
        inline fun <reified T : Any> dao(crossinline answer: (String, Any?) -> Any?): T =
            Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, args ->
                answer(method.name, args?.firstOrNull())
            } as T
    }
}
