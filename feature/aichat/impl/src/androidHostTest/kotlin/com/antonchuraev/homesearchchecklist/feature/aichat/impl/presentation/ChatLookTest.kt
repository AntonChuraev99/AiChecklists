package com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.antonchuraev.homesearchchecklist.desingsystem.components.credits.OutOfCreditsBannerState
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChatChoice
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChatMessage
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChatRole
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChoiceAction
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChoiceKind
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChoiceObjectRow
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChoiceOption
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChoiceRole
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.RowEmphasis
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.RowKind
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ToolCall
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.components.singleThingInQuestion
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.preview.ToolCallPreviewRendererImpl
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/**
 * The lighter chat (2026-12-26): one button and three rows to start, a plan in plain sentences, "Which
 * list?" as one group, settings and credits as rows. Rules first, then frames of the real [ChatScreen].
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ChatLookTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val defaultLocale: Locale = Locale.getDefault()
    private val ru = Locale("ru", "RU")
    private val hi = Locale("hi", "IN")

    @After
    fun restoreLocale() = Locale.setDefault(defaultLocale)

    // ── Rules ────────────────────────────────────────────────────────────────

    @Test
    fun balance_isNeverAnInventedZero() {
        assertNull("nothing loaded yet", ChatScreenState().knownCredits)
        assertEquals("a loaded empty wallet is a zero", 0, ChatScreenState(isBalanceKnown = true).knownCredits)
        assertEquals("the server said the wallet is empty", 0, ChatScreenState(outOfCredits = OutOfCreditsBannerState.Guest).knownCredits)
        assertEquals(80, ChatScreenState(creditBalance = 80).knownCredits)
    }

    @Test
    fun question_namesOnlyASingleShortThing() {
        val plain = "Which list?"
        fun thing(rows: List<ChoiceObjectRow>, prompt: String = plain, memory: Boolean = true) =
            singleThingInQuestion(listChoice(rows, prompt, memory), plain)
        assertEquals("eggs", thing(listOf(item("eggs"))))
        assertNull("two things keep their rows", thing(listOf(item("eggs"), item("milk"))))
        assertNull("the question says more than the plain one", thing(listOf(item("eggs")), prompt = "Which list? Showing 6 of 9."))
        assertNull("not an add: the verb is not \"which list for\"", thing(listOf(item("eggs")), memory = false))
        assertNull("a long name keeps its row", thing(listOf(item("x".repeat(61)))))
        assertNull("a file is not a name", thing(listOf(ChoiceObjectRow("a.pdf", RowKind.File, RowEmphasis.Primary, "a.pdf"))))
    }

    @Test
    fun plan_everyLineStartsWithItsVerb_ru() = runTest {
        Locale.setDefault(ru)
        RuntimeEnvironment.setQualifiers("ru-rRU")
        val renderer = ToolCallPreviewRendererImpl(com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.preview.ChatDateFormatterImpl())
        assertEquals("Добавлю «Свечи» в «Продукты»", renderer.render(ToolCall.AddItem(checklistHint = "Продукты", itemText = "Свечи")))
        assertEquals("Добавлю «Свечи»", renderer.render(ToolCall.AddItem(checklistHint = null, itemText = "Свечи")))
        assertEquals(
            "Добавлю «Свечи», «Соль» в «Продукты»",
            renderer.render(ToolCall.AddItems(checklistHint = "Продукты", itemTexts = listOf("Свечи", "Соль"))),
        )
        assertEquals("Удалю «Старый йогурт»", renderer.render(ToolCall.DeleteItem(checklistHint = null, itemText = "Старый йогурт")))
        assertEquals(
            "Удалю «Старый йогурт» из списка «Продукты»",
            renderer.render(ToolCall.DeleteItem(checklistHint = "Продукты", itemText = "Старый йогурт")),
        )
        assertEquals(
            "Создам список «Рим»: Паспорт, Билеты",
            renderer.render(ToolCall.CreateChecklist(name = "Рим", initialItems = listOf("Паспорт", "Билеты"))),
        )
        assertTrue(
            renderer.render(ToolCall.SetItemReminder(checklistHint = null, itemText = "Сантехник", at = 1_800_000_000_000L))
                .startsWith("Напомню про «Сантехник»\n"),
        )
    }

    /** A long press shows the actions of an older reply; the same action is in TalkBack's menu. */
    @Test
    fun olderReply_longPressShowsItsActions() {
        setUp("w360dp-h900dp", Locale.ENGLISH, 1f)
        rule.setContent {
            AppTheme(darkTheme = false) {
                ChatScreen(
                    state = ChatScreenState(
                        messages = listOf(reply("a1", "Older reply"), user("u1", "Thanks"), reply("a2", "Newest reply")),
                    ),
                    onIntent = {},
                )
            }
        }
        val copies = { rule.onAllNodesWithTag("chat_message_copy").fetchSemanticsNodes().size }
        assertEquals("only under the newest", 1, copies())
        val older = hasText("Older reply") and hasClickAction() and SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick)
        rule.onNode(older).performTouchInput { longClick(Offset(6f, 6f)) }
        rule.waitForIdle()
        assertEquals(2, copies())
    }

    @Test
    fun price_isShownByATapOnTheMessage() {
        setUp("w360dp-h900dp", Locale.ENGLISH, 1f)
        rule.setContent {
            AppTheme(darkTheme = false) {
                ChatScreen(state = ChatScreenState(messages = listOf(user("u1", "Plan my evening", cost = 3))), onIntent = {})
            }
        }
        val price = hasText("3", substring = true)
        assertEquals(0, rule.onAllNodes(price).fetchSemanticsNodes().size)
        rule.onNode(hasText("Plan my evening") and hasClickAction()).performTouchInput { click(Offset(6f, 6f)) }
        rule.waitForIdle()
        assertEquals(1, rule.onAllNodes(price).fetchSemanticsNodes().size)
    }

    /** Every setting is reachable from the balance, on the smallest phone at a large font. */
    @Test
    fun settings_everyRowReachesItsAction() {
        setUp("w320dp-h640dp", Locale.ENGLISH, 1.3f)
        val sent = mutableListOf<ChatScreenIntent>()
        var paywall = 0
        rule.setContent {
            AppTheme(darkTheme = false) {
                ChatInfoSheets(settings(defaultList = "Shopping"), onIntent = { sent += it }, onNavigateToPaywall = { paywall++ })
            }
        }
        listOf(
            "chat_settings_deep_thinking" to ChatScreenIntent.OnDeepThinkingToggle(true),
            "chat_settings_language" to ChatScreenIntent.OnResponseLanguageClick,
            "chat_settings_default_list_reset" to ChatScreenIntent.OnResetDefaultChecklist,
            "chat_settings_features" to ChatScreenIntent.OnFeaturesHelpClick,
            "chat_settings_clear" to ChatScreenIntent.OnClearChat,
            "chat_settings_balance" to ChatScreenIntent.OnHelpClick,
        ).forEach { (tag, intent) ->
            sent.clear()
            rule.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performTouchInput { click(Offset(20f, height / 3f)) }
            rule.waitForIdle()
            assertEquals(tag, listOf<ChatScreenIntent>(intent), sent.toList())
        }
        rule.onNodeWithTag("chat_settings_get_more").performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals(1, paywall)
    }

    // ── Frames: start ────────────────────────────────────────────────────────

    private val busy = ChatScreenState(creditBalance = 80, start = ChatStartSummary(leftToday = 5, undated = 3))

    @Test fun start_tasks_360_ru() = shoot("ru-rRU-w360dp-h780dp", busy, locale = ru)
    @Test fun start_tasks_360_en() = shoot("w360dp-h780dp", busy)
    @Test fun start_tasks_412_hi() = shoot("hi-rIN-w412dp-h900dp", busy, locale = hi)
    @Test fun start_tasks_360_ru_dark() = shoot("ru-rRU-w360dp-h780dp", busy, locale = ru, dark = true)
    @Test fun start_tasks_320_ru_font13() = shoot("ru-rRU-w320dp-h640dp", busy, locale = ru, fontScale = 1.3f)
    @Test fun start_tasks_320_ru_font20() = shoot("ru-rRU-w320dp-h640dp", busy, locale = ru, fontScale = 2f)
    @Test fun start_tasks_720() = shoot("w720dp-h900dp", busy)
    @Test fun start_keyboard_360_ru() = shoot("ru-rRU-w360dp-h440dp", busy, locale = ru)
    @Test fun start_empty_360_ru() = shoot("ru-rRU-w360dp-h780dp", busy.copy(start = ChatStartSummary(0, 0)), locale = ru)
    @Test fun start_unknown_360_ru() = shoot("ru-rRU-w360dp-h780dp", ChatScreenState(), locale = ru)
    @Test fun start_guest_360_ru() =
        shoot("ru-rRU-w360dp-h780dp", busy.copy(creditBalance = 0, outOfCredits = OutOfCreditsBannerState.Guest), locale = ru)
    @Test fun start_out_360_ru() = shoot(
        "ru-rRU-w360dp-h780dp",
        busy.copy(creditBalance = 0, isBalanceKnown = true, outOfCredits = OutOfCreditsBannerState.Free(premiumDailyCredits = 300)),
        locale = ru,
    )

    // ── Frames: start card matrix, 360x808 ru ───────────────────────────────

    private val tall = "ru-rRU-w360dp-h808dp"
    private val wallet = busy.copy(creditBalance = 0, isBalanceKnown = true, outOfCredits = OutOfCreditsBannerState.Free(premiumDailyCredits = 300))

    private fun startCard(state: ChatScreenState, fontScale: Float, qualifiers: String = tall) =
        shoot(qualifiers, state, locale = ru, fontScale = fontScale)

    @Test fun startCard_unknown_font10() = startCard(ChatScreenState(creditBalance = 100), 1f)
    @Test fun startCard_unknown_font13() = startCard(ChatScreenState(creditBalance = 100), 1.3f)
    @Test fun startCard_unknown_font15() = startCard(ChatScreenState(creditBalance = 100), 1.5f)
    @Test fun startCard_unknown_font20() = startCard(ChatScreenState(creditBalance = 100), 2f)
    @Test fun startCard_tasks_font10() = startCard(busy, 1f)
    @Test fun startCard_tasks_font13() = startCard(busy, 1.3f)
    @Test fun startCard_tasks_font15() = startCard(busy, 1.5f)
    @Test fun startCard_tasks_font20() = startCard(busy, 2f)
    @Test fun startCard_clear_font10() = startCard(busy.copy(start = ChatStartSummary(0, 0)), 1f)
    @Test fun startCard_clear_font13() = startCard(busy.copy(start = ChatStartSummary(0, 0)), 1.3f)
    @Test fun startCard_clear_font15() = startCard(busy.copy(start = ChatStartSummary(0, 0)), 1.5f)
    @Test fun startCard_clear_font20() = startCard(busy.copy(start = ChatStartSummary(0, 0)), 2f)
    @Test fun startCard_out_font10() = startCard(wallet, 1f)
    @Test fun startCard_out_font13() = startCard(wallet, 1.3f)
    @Test fun startCard_out_font15() = startCard(wallet, 1.5f)
    @Test fun startCard_out_font20() = startCard(wallet, 2f)
    /** The page left above a raised keyboard: no mascot, the rows scroll. */
    @Test fun startCard_keyboard_font10() = startCard(busy, 1f, "ru-rRU-w360dp-h500dp")
    @Test fun startCard_keyboard_font13() = startCard(busy, 1.3f, "ru-rRU-w360dp-h500dp")
    @Test fun startCard_keyboard_font15() = startCard(busy, 1.5f, "ru-rRU-w360dp-h500dp")
    @Test fun startCard_keyboard_font20() = startCard(busy, 2f, "ru-rRU-w360dp-h500dp")

    /** Above the keyboard the card runs past the composer: it scrolls to its end, the last row whole. */
    @Test fun startCard_keyboard_scrolled_font10() = keyboardScrolledToEnd(1f)
    @Test fun startCard_keyboard_scrolled_font13() = keyboardScrolledToEnd(1.3f)

    private fun keyboardScrolledToEnd(fontScale: Float) {
        setUp("ru-rRU-w360dp-h500dp", ru, fontScale)
        rule.setContent { AppTheme(darkTheme = false) { ChatScreen(state = busy, onIntent = {}, onNavigateToPaywall = {}) } }
        rule.onNodeWithTag("chat_start_plan").performTouchInput { swipeUp(startY = bottom, endY = -2_000f) }
        rule.waitForIdle()
        val last = rule.onNodeWithTag("chat_start_remind").assertIsDisplayed().fetchSemanticsNode()
        assertEquals(last.size.height.toFloat(), last.boundsInRoot.height, 0.5f)
        rule.onRoot().captureRoboImage()
    }

    /** The page over the Inbox: all five asks, and "New list" alone with an empty wallet. */
    @Test fun startHost_allAsks_font13() = shootHost(fontScale = 1.3f, canAskAi = true)
    @Test fun startHost_emptyWallet_font13() = shootHost(fontScale = 1.3f, canAskAi = false)

    /** At the largest font the card runs past the fold: its last row is one scroll away. */
    @Test
    fun startHost_lastRowIsReachable_font20() {
        setUp(tall, ru, 2f)
        rule.setContent { AppTheme(darkTheme = false) { ChatScreen(state = busy, onIntent = {}, onNavigateToPaywall = {}) } }
        rule.onNodeWithTag("chat_start_remind").performScrollTo().assertIsDisplayed()
        rule.onRoot().captureRoboImage()
    }

    private fun shootHost(fontScale: Float, canAskAi: Boolean) {
        setUp(tall, ru, fontScale)
        rule.mainClock.autoAdvance = false
        rule.setContent { HostStart(canAskAi) }
        rule.mainClock.advanceTimeBy(700L)
        rule.onRoot().captureRoboImage()
    }

    @Composable
    private fun HostStart(canAskAi: Boolean) {
        AppTheme(darkTheme = false) {
            Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) {
                ChatStart(
                    summary = busy.start,
                    onPrefill = { _, _ -> },
                    actions = ChatStartActions(onNewList = {}, onTriageInbox = {}),
                    canAskAi = canAskAi,
                )
            }
        }
    }

    // ── Frames: answer and plan ──────────────────────────────────────────────

    private val planRu = plan(
        "Разбери мои списки к выходным", "Вот что сделаю", "Выполнить всё", "Отмена",
        AgentPlanItem("Перенесу «Полить цветы» в «Дача»"),
        AgentPlanItem("Напомню про «Сантехник»\nСуббота, 9 января в 10:00"),
        AgentPlanItem("Добавлю «Свечи» в «Продукты»"),
        AgentPlanItem("Удалю «Старый йогурт» из списка «Продукты»", isDestructive = true),
    )

    @Test fun plan_360_ru() = shoot("ru-rRU-w360dp-h780dp", planRu, locale = ru)
    @Test fun plan_360_ru_dark() = shoot("ru-rRU-w360dp-h780dp", planRu, locale = ru, dark = true)
    @Test fun plan_320_ru_font20() = shoot("ru-rRU-w320dp-h640dp", planRu, locale = ru, fontScale = 2f)
    @Test fun plan_720() = shoot("w720dp-h900dp", planOne)
    @Test fun plan_one_360_en() = shoot("w360dp-h660dp", planOne)
    @Test fun plan_running_360_ru() =
        shoot("ru-rRU-w360dp-h780dp", planRu.copy(pendingChoice = planRu.pendingChoice!!.copy(executingId = "all", executingLabel = "Выполняю…")), locale = ru)

    private val planOne = plan("Add candles", "Here's what I'll do", "Do it", "Cancel", AgentPlanItem("Add “Candles” to “Groceries”"))

    @Test fun answer_long_360_ru() = shoot(
        "ru-rRU-w360dp-h780dp",
        ChatScreenState(
            messages = listOf(
                user("u0", "Добавь в продукты молоко и яйца", cost = 1), reply("a0", "Добавил молоко и яйца в «Продукты»."),
                user("u1", "Что мне сделать на неделе?", cost = 3),
                reply(
                    "a1",
                    "Вот как я бы разложил неделю:\n\n**Понедельник**\n- Записаться к стоматологу\n- Оплатить интернет\n\n" +
                        "**Среда**\n- Забрать посылку\n- Купить подарок Маше\n\n**Пятница**\n- Собрать вещи на дачу\n\nПеренести остальное на следующую неделю?",
                ),
            ),
            creditBalance = 77,
        ),
        locale = ru,
    )

    /** The answers a person sees after "Undo", and when Gisti could not reply. */
    @Test fun answer_undoneThenError_360_ru() = shoot(
        "ru-rRU-w360dp-h780dp",
        ChatScreenState(
            messages = listOf(
                user("u0", "Добавь яйца в продукты", cost = 1), reply("a0", "Убрал «яйца» из списка."),
                user("u1", "Разложи неделю"), reply("a1", "Gisti не смог ответить. Попробуйте ещё раз.").copy(retryText = "Разложи неделю"),
            ),
            creditBalance = 79,
        ),
        locale = ru,
    )

    // ── Frames: which list ───────────────────────────────────────────────────

    private val lists = listOf(
        list(0, "Shopping", 12, emoji = "\uD83D\uDED2", color = 1),
        list(1, "Groceries", 8, color = 2),
        list(2, "Weekend", 1),
    )

    private fun listState(vararg rows: String, options: List<ChoiceOption> = lists, prompt: String = "Which list?", executing: String? = null, cancel: String = "Cancel") = ChatScreenState(
        messages = listOf(user("u1", rows.joinToString())),
        pendingChoice = listChoice(rows.map { item(it) }, prompt, memory = true, options = options, cancel = cancel)
            .copy(executingId = executing, executingLabel = executing?.let { "Adding…" }),
        creditBalance = 80,
    )

    @Test fun list_one_360_en() = shoot("w360dp-h660dp", listState("eggs"))
    @Test fun list_one_360_dark() = shoot("w360dp-h660dp", listState("eggs"), dark = true)
    @Test fun list_several_360_en() = shoot("w360dp-h660dp", listState("eggs", "milk", "bread"))
    @Test fun list_running_360_en() = shoot("w360dp-h660dp", listState("eggs", executing = "c1"))
    @Test fun list_sameNames_360_en() = shoot(
        "w360dp-h660dp",
        listState("eggs", options = listOf(list(0, "Shopping", 12, detail = "3 July"), list(1, "Shopping", 12, detail = "28 June"), list(2, "Weekend", 3))),
    )
    @Test fun list_many_360_en() = shoot(
        "w360dp-h780dp",
        listState("eggs", prompt = "Which list? Showing 6 of 12.", options = (0..5).map { list(it, listOf("Shopping", "Trip to Rome with parents and both kids in January", "Work", "Home", "Dacha", "Gifts")[it], it * 7) }),
    )
    @Test fun list_320_ru_font20() = shoot(
        "ru-rRU-w320dp-h800dp",
        listState("яйца", prompt = "В какой список?", options = listOf(list(0, "Покупки", 12), list(1, "Продукты на неделю для всей семьи", 21), list(2, "Дача", 3)), cancel = "Отмена"),
        locale = ru, fontScale = 2f,
    )

    // ── Frames: sheets ───────────────────────────────────────────────────────

    private fun settings(premium: Boolean = false, credits: Int = 80, defaultList: String? = null, language: String? = null) = ChatScreenState(
        messages = listOf(reply("a1", "Added 3 items to Groceries.")), creditBalance = credits, isBalanceKnown = credits > 0,
        isPremium = premium, showSettingsSheet = true, defaultChecklistName = defaultList, responseLanguage = language,
    )

    @Test fun settings_free_360_en() = shoot("w360dp-h780dp", settings(defaultList = "Shopping"), sheet = true)
    @Test fun settings_free_360_ru() = shoot("ru-rRU-w360dp-h780dp", settings(defaultList = "Покупки"), sheet = true, locale = ru)
    @Test fun settings_premium_360_ru_dark() =
        shoot("ru-rRU-w360dp-h780dp", settings(premium = true, credits = 300, language = "en"), sheet = true, locale = ru, dark = true)
    @Test fun settings_unknown_412_hi() = shoot("hi-rIN-w412dp-h900dp", settings(credits = 0), sheet = true, locale = hi)
    @Test fun settings_360_ru_font15() = shoot("ru-rRU-w360dp-h780dp", settings(), sheet = true, locale = ru, fontScale = 1.5f)
    @Test fun settings_320_ru_font20() = shoot("ru-rRU-w320dp-h640dp", settings(), sheet = true, locale = ru, fontScale = 2f)
    @Test fun credits_free_360_en() = shoot("w360dp-h780dp", settings().copy(showSettingsSheet = false, showPricingSheet = true), sheet = true)
    @Test fun credits_overSettings_360_ru() = shoot("ru-rRU-w360dp-h780dp", settings().copy(showPricingSheet = true), sheet = true, locale = ru)
    @Test fun credits_premium_412_hi() =
        shoot("hi-rIN-w412dp-h900dp", settings(premium = true, credits = 300).copy(showPricingSheet = true), sheet = true, locale = hi)
    @Test fun credits_320_ru_font13_dark() =
        shoot("ru-rRU-w320dp-h640dp", settings().copy(showPricingSheet = true), sheet = true, locale = ru, fontScale = 1.3f, dark = true)

    // ── Harness ──────────────────────────────────────────────────────────────

    private fun user(id: String, text: String, cost: Int = 0) =
        ChatMessage(id = id, role = ChatRole.User, content = text, timestamp = 0L, costCredits = cost)

    private fun reply(id: String, text: String) = ChatMessage(id = id, role = ChatRole.Assistant, content = text, timestamp = 0L)

    private fun item(text: String) = ChoiceObjectRow(text, RowKind.Item, RowEmphasis.Primary, text)

    private fun list(index: Int, name: String, count: Int, detail: String? = null, emoji: String? = null, color: Int? = null) = ChoiceOption(
        id = "c$index", label = name, meta = "$count", role = ChoiceRole.Default, action = ChoiceAction.Dismiss,
        seedId = index + 1L, colorIndex = color, emoji = emoji, itemCount = count, detail = detail,
    )

    private fun listChoice(rows: List<ChoiceObjectRow>, prompt: String, memory: Boolean, options: List<ChoiceOption> = listOf(list(0, "Shopping", 12)), cancel: String = "Cancel") =
        PendingChoice(
            choice = ChatChoice(
                prompt = prompt, objectRows = rows, options = options, kind = ChoiceKind.PickList,
                escape = ChoiceOption("escape", cancel, role = ChoiceRole.Escape, action = ChoiceAction.Dismiss),
            ),
            showMemoryToggle = memory,
        )

    private fun plan(ask: String, title: String, go: String, cancel: String, vararg items: AgentPlanItem) = ChatScreenState(
        messages = listOf(user("u1", ask, cost = 3)),
        pendingChoice = PendingChoice(
            choice = ChatChoice(
                prompt = title,
                options = listOf(ChoiceOption("all", go, role = ChoiceRole.Primary, action = ChoiceAction.ExecuteAll)),
                escape = ChoiceOption("escape", cancel, role = ChoiceRole.Escape, action = ChoiceAction.Dismiss),
                kind = ChoiceKind.Batch,
            ),
            batchItems = items.toList(),
        ),
        creditBalance = 80,
    )

    private fun setUp(qualifiers: String, locale: Locale, fontScale: Float) {
        Locale.setDefault(locale)
        RuntimeEnvironment.setQualifiers(qualifiers)
        RuntimeEnvironment.setFontScale(fontScale)
    }

    private fun shoot(
        qualifiers: String, state: ChatScreenState, dark: Boolean = false, fontScale: Float = 1f, locale: Locale = Locale.ENGLISH, sheet: Boolean = false,
    ) {
        setUp(qualifiers, locale, fontScale)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            AppTheme(darkTheme = dark) { ChatScreen(state = state, onIntent = {}, onNavigateToPaywall = {}) }
        }
        rule.mainClock.advanceTimeBy(if (sheet) 3_000L else 700L)
        if (sheet) captureScreenRoboImage() else rule.onRoot().captureRoboImage()
    }
}
