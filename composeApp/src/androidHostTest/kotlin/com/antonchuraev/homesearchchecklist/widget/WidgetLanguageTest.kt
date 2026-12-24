package com.antonchuraev.homesearchchecklist.widget

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import androidx.test.core.app.ApplicationProvider
import com.antonchuraev.aichecklists.R
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppLanguage
import com.antonchuraev.homesearchchecklist.widget.desk.DeskWidgetContent
import com.antonchuraev.homesearchchecklist.widget.desk.DeskWidgetRenderTest
import com.antonchuraev.homesearchchecklist.widget.desk.shortDateLabel
import com.antonchuraev.homesearchchecklist.widget.desk.timeLabel
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertContains
import kotlin.test.assertEquals

/** A widget speaks the language chosen in the app, not the phone's. */
@OptIn(ExperimentalGlanceRemoteViewsApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-rUS-w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetLanguageTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun russianOnAnEnglishPhone() {
        val russian = context.inLanguage(AppLanguage.Russian)
        assertEquals("Ещё 5", russian.getString(R.string.desk_widget_phrase_left, 5))
        assertEquals("3 проекта", russian.resources.getQuantityString(R.plurals.desk_widget_projects_count, 3, 3))
        assertContains(shortDateLabel(russian, DeskWidgetRenderTest.NOW), "дек")
        assertEquals(false, timeLabel(russian, DeskWidgetRenderTest.NOW).contains("M"), "24 hours, as on the app's own tiles")
    }

    @Test
    fun systemIsThePhonesLanguageAgain() {
        val back = context.inLanguage(AppLanguage.Russian).inLanguage(AppLanguage.System)
        assertEquals("5 left", back.getString(R.string.desk_widget_phrase_left, 5))
    }

    @Test
    fun theWholeWidgetIsInIt() = runBlocking {
        val case = DeskWidgetRenderTest.Case.Projects
        val views = GlanceRemoteViews().compose(context, DpSize(250.dp, 72.dp)) {
            InLanguage(AppLanguage.Russian) { DeskWidgetContent(case.kind, case.target, case.data, DeskWidgetRenderTest.NOW) }
        }.remoteViews
        assertContains(views.apply(context, FrameLayout(context)).texts(), "3 проекта")
    }

    private fun View.texts(): List<String> = when (this) {
        is ViewGroup -> (0 until childCount).flatMap { getChildAt(it).texts() }
        is TextView -> listOf(text.toString())
        else -> emptyList()
    }
}
