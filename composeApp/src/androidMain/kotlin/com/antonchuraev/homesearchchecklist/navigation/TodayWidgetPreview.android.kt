package com.antonchuraev.homesearchchecklist.navigation

import android.content.Context
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppLanguage
import com.antonchuraev.homesearchchecklist.core.datastore.api.LanguageRepository
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.widget.InLanguage
import com.antonchuraev.homesearchchecklist.widget.data.WidgetRepository
import com.antonchuraev.homesearchchecklist.widget.desk.DeskWidgetContent
import com.antonchuraev.homesearchchecklist.widget.desk.DeskWidgetData
import com.antonchuraev.homesearchchecklist.widget.desk.DeskWidgetTarget
import com.antonchuraev.homesearchchecklist.widget.desk.DeskWidgetWidth
import com.antonchuraev.homesearchchecklist.widget.desk.deskTodayPictureDp
import com.antonchuraev.homesearchchecklist.widget.desk.deskTodayWidgetModel
import com.antonchuraev.homesearchchecklist.widget.desk.deskWidgetWidth
import com.antonchuraev.homesearchchecklist.widget.desk.observeDeskWidgetData
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.datetime.TimeZone
import org.koin.compose.currentKoinScope

/** Two launcher rows, the height the Today widget is designed for. */
private val PreviewHeight = 180.dp

@Composable
internal actual fun TodayWidgetPreview(modifier: Modifier) {
    val koin = currentKoinScope().getKoin()
    val logger = koin.getOrNull<AppLogger>()
    val repository = koin.getOrNull<WidgetRepository>()
    if (repository == null) {
        logger?.warning("AddWidget", "no widget data here, the sheet opens without its picture")
        return
    }
    TodayWidgetView(
        data = repository.observeDeskWidgetData(DeskTileKind.Today, DeskWidgetTarget.Global),
        language = koin.getOrNull<LanguageRepository>()?.language ?: flowOf(AppLanguage.System),
        logger = logger,
        modifier = modifier,
    )
}

/** The launcher widget composed as the launcher gets it, for the width it has here. */
@OptIn(ExperimentalGlanceRemoteViewsApi::class)
@Composable
internal fun TodayWidgetView(
    data: Flow<DeskWidgetData?>,
    language: Flow<AppLanguage>,
    logger: AppLogger?,
    modifier: Modifier = Modifier,
    clock: () -> Long = System::currentTimeMillis,
) {
    val context = LocalContext.current.applicationContext
    BoxWithConstraints(modifier) {
        val width = maxWidth
        val fontScale = LocalDensity.current.fontScale
        fun heightFor(rows: Int) =
            if (deskWidgetWidth(width.value) == DeskWidgetWidth.Narrow) PreviewHeight else deskTodayPictureDp(rows, fontScale, PreviewHeight.value).dp
        val picture by produceState<Pair<RemoteViews, Dp>?>(null, width, fontScale) {
            try {
                combine(data, language, ::Pair).collectLatest { (tasks, inLanguage) ->
                    if (tasks != null) {
                        val now = clock()
                        val rows = (tasks as? DeskWidgetData.Tasks)?.let { deskTodayWidgetModel(it.tasks, now, TimeZone.currentSystemDefault(), rowCapacity = Int.MAX_VALUE).pendingCount } ?: 0
                        val size = DpSize(width, heightFor(rows))
                        value = GlanceRemoteViews().compose(context, size) {
                            InLanguage(inLanguage) {
                                DeskWidgetContent(DeskTileKind.Today, DeskWidgetTarget.Global, tasks, nowMillis = now, cells = listOf(size))
                            }
                        }.remoteViews to size.height
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger?.error("AddWidget", "the widget preview failed: ${e.message}", e)
            }
        }
        AndroidView(
            factory = { PictureFrame(context) },
            update = { frame ->
                frame.removeAllViews()
                picture?.let { (views, _) -> frame.addView(views.apply(context, frame), ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)) }
            },
            modifier = Modifier.fillMaxWidth().height(picture?.second ?: heightFor(rows = 1)),
        )
    }
}

/** A widget in it is a picture: its buttons take no touch (the sheet scrolls under the finger) and are not read out. */
private class PictureFrame(context: Context) : FrameLayout(context) {
    init {
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean = false
}
