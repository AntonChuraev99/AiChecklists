package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.desingsystem.adaptive.AppWindowSizeClass
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskFixtures
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskItemActions
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskLocalUi
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.HomeViewMotion
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxPage
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxScreen
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxScreenState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxTask
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.CreditsBadge
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.premium.CreditsBadgeProvider
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.premium.PremiumEntryPoint
import com.antonchuraev.homesearchchecklist.feature.paywall.presentation.components.CreditsChipSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module

/**
 * The Home tab as `HomeTabRoute` puts it together — the real switcher, shared header, list and desk —
 * without the ViewModels: a tap on the switch moves [pane] the way a stored choice does.
 */
class HomeHeaderScene {
    internal var pane by mutableStateOf(LIST)
    var widthDp by mutableStateOf(412)
    var fontScale by mutableStateOf(1f)
    var dark by mutableStateOf(false)
    var reducedMotion by mutableStateOf(false)
    var dockOpen by mutableStateOf(false)
    var inbox by mutableStateOf<InboxScreenState>(inboxContent())
    var desk by mutableStateOf<DeskScreenState>(deskContent())
    val deskLocal: MutableState<DeskLocalUi> = mutableStateOf(DeskLocalUi())
    val credits = MutableStateFlow(CreditsBadge(credits = 80, isPremium = false))
    val opened = mutableListOf<String>()
    var swipes = 0
    val screenViews = mutableListOf<String>()
    val deskIntents = mutableListOf<DeskIntent>()
    internal val host = HomeHeaderHost()

    /** A choice of the view, by the switch or by a swipe: stored at once. */
    internal var onChoose: (HomeView) -> Unit = { pane = if (it == HomeView.Desk) DESK else LIST }

    /** null until composed; [HomeViewMotion.holdAt] gives a still frame. */
    internal var motion: HomeViewMotion? = null

    /** Both pages composed and nothing moving by itself, for frames at a fixed progress. */
    internal var held: HomeViewMotion? = null

    fun startKoinStubs() {
        stopKoin()
        startKoin {
            modules(
                module {
                    single<AnalyticsTracker> { ScreenViews(screenViews) }
                    single<AppLogger> { NoLogger }
                    single<PremiumEntryPoint> { PremiumEntryPoint { _, source -> opened += source } }
                    single<CreditsBadgeProvider> {
                        object : CreditsBadgeProvider {
                            override fun badge(): Flow<CreditsBadge> = credits
                            override fun currentBadge(): CreditsBadge = credits.value
                        }
                    }
                },
            )
        }
    }

    @Composable
    fun Content() {
        val base = LocalDensity.current
        CompositionLocalProvider(
            LocalDensity provides Density(base.density, fontScale),
            LocalReducedMotion provides reducedMotion,
        ) {
            AppTheme(darkTheme = dark) {
                CompositionLocalProvider(LocalReducedMotion provides reducedMotion) {
                    Box(Modifier.requiredWidth(widthDp.dp).fillMaxHeight().background(MaterialTheme.colorScheme.background).testTag(TAG), Alignment.TopStart) {
                        val motion = held ?: remember { HomeViewMotion(pane) }
                        this@HomeHeaderScene.motion = motion
                        HomePaneSwitcher(
                            pane = pane,
                            desk = { DeskPage() },
                            list = { shown -> ListPage(host.takeIf { !shown.transient }) },
                            motion = motion,
                            header = { pane, m ->
                                HomeSharedHeader(
                                    host = host,
                                    selected = if (pane.desk || pane.transient) HomeView.Desk else HomeView.Inbox,
                                    motion = m,
                                    onSelect = { onChoose(it) },
                                )
                            },
                            pageCoversHeader = { if (it.desk) deskLocal.value.menuTileId != null else dockOpen },
                            canSwipeToList = { !pane.transient && host.desk?.busy != true },
                            onSwipeToList = { swipes++; onChoose(HomeView.Inbox) },
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun DeskPage() {
        val scroll = rememberScrollState()
        val state = rememberUpdatedState(desk)
        // One lambda for the header and the page, as DeskScreen wires both to one ViewModel.
        val onIntent: (DeskIntent) -> Unit = {
            deskIntents += it
            if (it is DeskIntent.EnterEdit) enterEdit()
        }
        DisposableEffect(Unit) {
            host.openList = { onChoose(HomeView.Inbox) }
            host.desk = HomeDeskHeader(state, deskLocal, scroll, onIntent)
            onDispose { host.desk = null }
        }
        DeskContent(
            state = desk,
            onIntent = onIntent,
            actions = DeskItemActions.Preview,
            nowMillis = NOW,
            local = deskLocal.value,
            onLocalChange = { deskLocal.value = it },
            windowSizeClass = AppWindowSizeClass.Compact,
            timeZone = DeskFixtures.Tz,
            skeletonDelayMillis = 0L,
            scroll = scroll,
            header = host,
            creditsSource = CreditsChipSource.V2_DESK,
        )
    }

    private fun enterEdit() {
        desk = (desk as DeskScreenState.Content).copy(editMode = DeskEditMode(DeskEditEntry.Overflow))
    }

    @Composable
    private fun ListPage(shared: HomeHeaderHost?) = InboxScreen(
        state = inbox,
        contentBottomPadding = 0.dp,
        onIntent = {},
        snackbarHostState = remember { SnackbarHostState() },
        swallowRootBack = false,
        createDockOpen = dockOpen,
        onCreateDockDismiss = { dockOpen = false },
        sharedHeader = shared,
        creditsSource = CreditsChipSource.V2_INBOX,
    )

    private object NoLogger : AppLogger {
        override fun debug(tag: String, message: String) {}
        override fun info(tag: String, message: String) {}
        override fun warning(tag: String, message: String) {}
        override fun error(tag: String, message: String, throwable: Throwable?) {}
    }

    private class ScreenViews(private val seen: MutableList<String>) : AnalyticsTracker {
        override fun setUserId(userId: String) {}
        override fun setUserProperties(properties: Map<String, Any>) {}
        override fun screenView(name: String) {
            seen += name
        }
        override fun event(name: String, params: Map<String, Any>) {}
    }

    companion object {
        const val TAG = "home_scene"
        internal val LIST = HomePane(desk = false, transient = false, resolved = true)
        internal val DESK = HomePane(desk = true, transient = false, resolved = true)
        internal val BORROWED = HomePane(desk = false, transient = true, resolved = true)

        /** Wednesday, Dec 23 2026, 09:41 UTC — the reference frames' moment. */
        const val NOW = 1_798_018_860_000L

        private val Tasks = listOf(
            "Купить молоко и хлеб", "Позвонить в мастерскую", "Оплатить интернет", "Забрать посылку", "Полить цветы", "Записаться на стрижку",
        )

        fun inboxContent(selected: Int = 0, projectTitle: String = "Дача", menuOpen: Boolean = false) = InboxScreenState.Content(
            pages = listOf(
                page(1L, "Входящие", isInbox = true),
                page(2L, projectTitle),
                page(3L, "Ремонт квартиры"),
            ),
            selectedPage = selected,
            nowMillis = NOW,
            listMenuOpen = menuOpen,
        )

        private fun page(id: Long, title: String, isInbox: Boolean = false) =
            InboxPage(id, title, isInbox, Tasks.map { InboxTask(ChecklistFillItem(text = it, checked = false)) })

        fun deskContent(): DeskScreenState.Content =
            DeskFixtures.active().copy(todayEpochDay = NOW / 86_400_000L, headline = DeskHeadline.ItemsLeft(6))

        /** [deskContent] with Russian words on the tiles, for frames the owner reads. */
        fun deskContentRu(): DeskScreenState.Content {
            val base = deskContent()
            fun DeskTask.ru(text: String): DeskTask {
                val fresh = ChecklistFillItem(text = text, checked = item.checked, priority = item.priority)
                return copy(item = item.reminderAt?.let { fresh.withReminderAt(it) } ?: fresh, listTitle = "Дача")
            }
            val tiles = base.tiles.mapValues { (_, tile) ->
                val data = (tile as? DeskTileContent.Ready)?.data
                when (data) {
                    is DeskTileData.Today -> {
                        val rows = data.candidateRows.mapIndexed { i, r -> r.copy(task = r.task.ru(Tasks[i])) }
                        DeskTileContent.Ready(data.copy(rows = rows.take(data.rows.size), candidateRows = rows))
                    }
                    is DeskTileData.NextReminder -> DeskTileContent.Ready(data.copy(reminder = data.reminder?.let { it.copy(task = it.task.ru(Tasks[4])) }))
                    is DeskTileData.Progress -> DeskTileContent.Ready(data.copy(title = "Дача", fillName = null, done = 4, total = 7))
                    is DeskTileData.Projects -> DeskTileContent.Ready(
                        data.copy(top = data.top.zip(listOf("Ремонт квартиры", "Сад", "Отпуск")) { p, name -> p.copy(name = name) }),
                    )
                    else -> tile
                }
            }
            return base.copy(tiles = tiles)
        }
    }
}
