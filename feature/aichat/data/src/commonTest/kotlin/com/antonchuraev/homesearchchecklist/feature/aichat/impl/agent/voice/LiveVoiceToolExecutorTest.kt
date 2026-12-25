package com.antonchuraev.homesearchchecklist.feature.aichat.impl.agent.voice

import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.voice.api.VoiceAgentAction
import com.antonchuraev.homesearchchecklist.feature.aichat.api.dispatcher.ToolCallDispatcher
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.DispatchOutcome
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ToolCall
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.UndoHandle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LiveVoiceToolExecutorTest {

    private class FakeDispatcher(private val outcome: (ToolCall) -> DispatchOutcome) : ToolCallDispatcher {
        val dispatched = mutableListOf<ToolCall>()
        override suspend fun dispatch(toolCall: ToolCall): DispatchOutcome {
            dispatched += toolCall
            return outcome(toolCall)
        }

        override suspend fun undo(handle: UndoHandle): DispatchOutcome = error("not used")
        override suspend fun moveAddedItem(handle: UndoHandle.AddedItem, targetChecklistName: String): DispatchOutcome =
            error("not used")
    }

    private class RecordingLog : AppLogger {
        val errors = mutableListOf<String>()
        override fun debug(tag: String, message: String) = Unit
        override fun info(tag: String, message: String) = Unit
        override fun warning(tag: String, message: String) = Unit
        override fun error(tag: String, message: String, throwable: Throwable?) {
            errors += message
        }
    }

    private val log = RecordingLog()

    private fun executor(dispatcher: ToolCallDispatcher) =
        LiveVoiceToolExecutor(runner = VoiceToolCallRunner(dispatcher), logger = log)

    private fun errorOf(responseJson: String): String? =
        Json.parseToJsonElement(responseJson).jsonObject["error"]?.jsonPrimitive?.content

    @Test
    fun knownTool_dispatchesOnce_andReturnsTheActionAndTheSameResultAsTheCascade() = runTest {
        val dispatcher = FakeDispatcher {
            DispatchOutcome.Success("chat_dispatch_added_many_to", listOf("3", "Trip"), linkedChecklistId = 7)
        }

        val result = executor(dispatcher).execute(
            callId = "call-1",
            name = "add_items",
            argsJson = """{"checklist_hint":"Trip","item_texts":["a","b","c"]}""",
        )

        assertEquals(listOf<ToolCall>(ToolCall.AddItems(checklistHint = "Trip", itemTexts = listOf("a", "b", "c"))), dispatcher.dispatched)
        assertEquals(
            listOf(VoiceAgentAction(title = "Trip", kind = VoiceActionMapper.KIND_ITEMS_ADDED, targetId = "7", count = 3)),
            result.actions,
        )
        val response = Json.parseToJsonElement(result.responseJson).jsonObject
        assertEquals("success", response["status"]?.jsonPrimitive?.content)
        assertEquals("7", response["checklist_id"]?.jsonPrimitive?.content)
        assertTrue(log.errors.isEmpty())
    }

    @Test
    fun readOnlyTool_returnsNoAction() = runTest {
        val dispatcher = FakeDispatcher { DispatchOutcome.NotFound("chat_dispatch_find_no_match") }
        val result = executor(dispatcher).execute("call-2", "find_items", """{"query":"milk"}""")
        assertEquals(1, dispatcher.dispatched.size)
        assertTrue(result.actions.isEmpty())
        assertEquals("not_found", Json.parseToJsonElement(result.responseJson).jsonObject["status"]?.jsonPrimitive?.content)
    }

    @Test
    fun unknownTool_isAnErrorJson_withoutDispatch() = runTest {
        val dispatcher = FakeDispatcher { error("must not dispatch") }
        val result = executor(dispatcher).execute("call-3", "launch_rockets", """{}""")
        assertEquals(LiveVoiceToolExecutor.ERROR_UNKNOWN_TOOL, errorOf(result.responseJson))
        assertTrue(dispatcher.dispatched.isEmpty())
        assertTrue(result.actions.isEmpty())
        assertEquals(1, log.errors.size)
    }

    @Test
    fun missingRequiredArgument_isAnErrorJson_withoutDispatch() = runTest {
        val dispatcher = FakeDispatcher { error("must not dispatch") }
        val result = executor(dispatcher).execute("call-4", "add_item", """{"checklist_hint":"Trip"}""")
        assertEquals(LiveVoiceToolExecutor.ERROR_UNKNOWN_TOOL, errorOf(result.responseJson))
        assertTrue(dispatcher.dispatched.isEmpty())
    }

    @Test
    fun badArgsJson_isAnErrorJson_withoutDispatch() = runTest {
        val dispatcher = FakeDispatcher { error("must not dispatch") }
        listOf("{not json", "[1,2]", "\"text\"").forEach { args ->
            val result = executor(dispatcher).execute("call-5", "add_item", args)
            assertEquals(LiveVoiceToolExecutor.ERROR_INVALID_ARGUMENTS, errorOf(result.responseJson), "args=$args")
        }
        assertTrue(dispatcher.dispatched.isEmpty())
        assertEquals(3, log.errors.size)
    }

    @Test
    fun argsOfTheWrongShape_areAnErrorJson_neverAThrow() = runTest {
        // item_texts must be an array: the mapper throws, the executor answers instead.
        val dispatcher = FakeDispatcher { error("must not dispatch") }
        val result = executor(dispatcher).execute("call-6", "add_items", """{"item_texts":"a"}""")
        assertEquals(LiveVoiceToolExecutor.ERROR_TOOL_FAILED, errorOf(result.responseJson))
        assertTrue(dispatcher.dispatched.isEmpty())
    }

    @Test
    fun dispatcherCrash_isAnErrorJson_neverAThrow() = runTest {
        val dispatcher = FakeDispatcher { throw IllegalStateException("db closed") }
        val result = executor(dispatcher).execute("call-7", "add_item", """{"item_text":"milk"}""")
        assertEquals(LiveVoiceToolExecutor.ERROR_TOOL_FAILED, errorOf(result.responseJson))
        assertTrue(result.actions.isEmpty())
        assertEquals(1, log.errors.size)
    }
}
