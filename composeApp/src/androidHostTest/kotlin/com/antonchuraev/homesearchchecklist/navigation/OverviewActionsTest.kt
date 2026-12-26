package com.antonchuraev.homesearchchecklist.navigation

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.AppResult
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.SyncRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.SyncState
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.CreditsBadge
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.premium.CreditsBadgeProvider
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.premium.PremiumEntryPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.After
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import java.lang.reflect.Proxy
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals

/**
 * Nothing the Overview tab offered may get lost behind its short list: every [OverviewAction] has a control
 * on the page or in a sheet, and the sheets are one tap away.
 *
 * Run: ./gradlew :composeApp:testAndroidHostTest --tests "*OverviewActionsTest*"
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class OverviewActionsTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val calls = mutableListOf<String>()
    private val syncState = MutableStateFlow<SyncState>(SyncState.Idle)
    private var syncAnswer: AppResult<Unit> = AppResult.Success(Unit)

    @After
    fun tearDown() = stopKoin()

    @Test
    fun everyActionHasAControl() {
        val seen = mutableListOf<OverviewAction>()
        var guest by mutableStateOf(false)
        val state = OverviewState(
            sync = OverviewSync.Failed,
            account = OverviewAccount("anna@example.com", "Anna"),
            plan = OverviewPlan.Free(null, null, credits = 0),
            morning = OverviewMorning(480, 480),
            widgets = true,
            telegramConnected = false,
            versionName = "1.28.0",
        )
        var part by mutableStateOf(0)
        compose.setContent {
            AppTheme(darkTheme = false) {
                if (part == 0) {
                    OverviewContent(if (guest) state.copy(account = null) else state, bottomPadding = 0.dp, onAction = { seen += it })
                } else {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        AccountSheetContent(state.account!!, state.sync) { seen += it }
                        AppsSheetContent { seen += it }
                        HelpSheetContent("1.28.0") { seen += it }
                    }
                }
            }
        }
        fun tapAll() = OverviewAction.entries.forEach { action ->
            if (compose.onAllNodesWithTag(action.tag).fetchSemanticsNodes().isEmpty()) return@forEach
            val before = seen.size
            compose.onNodeWithTag(action.tag).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
            assertEquals(listOf(action), seen.drop(before))
        }
        tapAll()
        guest = true
        compose.waitForIdle()
        tapAll()
        part = 1
        compose.waitForIdle()
        tapAll()
        assertEquals(emptySet(), OverviewAction.entries.toSet() - seen.toSet())
    }

    @Test
    fun theSheetsOpenFromThePageAndCloseWithAChoice() {
        show()
        listOf(
            OverviewAction.Account to OverviewAction.SignOut,
            OverviewAction.Account to OverviewAction.SwitchAccount,
            OverviewAction.Apps to OverviewAction.Mcp,
            OverviewAction.Help to OverviewAction.Rate,
            OverviewAction.Help to OverviewAction.Feedback,
        ).forEach { (door, choice) ->
            compose.onNodeWithTag(door.tag).performScrollToIfPossible().performClick()
            compose.waitForIdle()
            compose.onNodeWithTag(choice.tag).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
            compose.waitForIdle()
            compose.onNodeWithTag(choice.tag).assertDoesNotExist()
        }
        assertEquals(listOf("signOut", "signIn", "nav:mcp", "rate", "feedback"), calls)
    }

    @Test
    fun aFailedSyncCanBeAskedAgainAndTheRowGoesWhenItWorked() {
        syncState.value = SyncState.Error("offline")
        show()
        compose.onNodeWithText("Couldn't sync").assertIsDisplayed()

        syncAnswer = AppResult.Error(Exception("offline"))
        compose.onNodeWithTag(OverviewAction.RetrySync.tag).performClick()
        compose.waitForIdle()
        assertEquals(listOf("push", "pull"), calls)
        // On the row and in the answer to the tap.
        compose.onAllNodesWithText("Couldn't sync").assertCountEquals(2)

        syncAnswer = AppResult.Success(Unit)
        compose.onNodeWithTag(OverviewAction.RetrySync.tag).performClick()
        compose.waitForIdle()
        assertEquals(listOf("push", "pull", "push", "pull"), calls)
        compose.onNodeWithTag(OverviewAction.RetrySync.tag).assertDoesNotExist()
        compose.onNodeWithText("Synced with Google").assertIsDisplayed()
    }

    // ── Harness ──────────────────────────────────────────────────────────────

    private fun SemanticsNodeInteraction.performScrollToIfPossible() = apply { runCatching { performScrollTo() } }

    private fun show() {
        stopKoin()
        startKoin {
            modules(
                module {
                    single<AnalyticsTracker> { noop() }
                    single<AppLogger> { noop() }
                    single<PremiumEntryPoint> { PremiumEntryPoint { _, _ -> } }
                    single<CreditsBadgeProvider> {
                        object : CreditsBadgeProvider {
                            override fun badge() = flowOf(currentBadge())
                            override fun currentBadge() = CreditsBadge(credits = 5, isPremium = false)
                        }
                    }
                    single<SyncRepository> { FakeSync(noop()) }
                },
            )
        }
        compose.setContent {
            AppTheme(darkTheme = false) {
                OverviewScreen(
                    contentBottomPadding = 0.dp,
                    onNavigate = { calls += "nav:$it" },
                    onRateApp = { calls += "rate" },
                    onLeaveFeedback = { calls += "feedback" },
                    versionName = "1.28.0",
                    isGoogleLinked = true,
                    googleEmail = "anna@example.com",
                    googleDisplayName = "Anna",
                    onSignInClick = { calls += "signIn" },
                    onSignOutClick = { calls += "signOut" },
                )
            }
        }
        compose.waitForIdle()
    }

    private inner class FakeSync(rest: SyncRepository) : SyncRepository by rest {
        override val syncState get() = this@OverviewActionsTest.syncState
        override suspend fun pushPendingChanges() = answer("push")
        override suspend fun pullAndMerge() = answer("pull")

        private fun answer(call: String): AppResult<Unit> {
            calls += call
            if (syncAnswer is AppResult.Success) syncState.value = SyncState.Idle
            return syncAnswer
        }
    }

    /** An implementation that does nothing, for the calls that carry no meaning here. */
    private inline fun <reified T : Any> noop(): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, _, _ -> Unit.takeIf { false } } as T
}
