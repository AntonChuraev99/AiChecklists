package com.antonchuraev.homesearchchecklist.core.voice.impl.live

import com.antonchuraev.homesearchchecklist.core.voice.api.LiveToolDeclaration
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The server's tool schemas (`_schema_to_json` of `firebase-functions/main.py`: lowercase OpenAPI types) as firebase-ai
 * Schemas. Type names of firebase-ai's Schema are its OpenAPI enum names (`OBJECT`, `STRING`, ...).
 */
class LiveToolSchemasTest {

    @Test
    fun `add_items maps item_texts to a string array and checklist_hint to an optional string`() {
        val json = """
            {"type": "object",
             "properties": {
               "checklist_hint": {"type": "string", "description": "Fuzzy name."},
               "item_texts": {"type": "array", "description": "Items to add.", "items": {"type": "string"}}
             },
             "required": ["item_texts"]}
        """

        val parameters = LiveToolSchemas.parameters(json)

        assertEquals(listOf("checklist_hint", "item_texts"), parameters.properties.keys.toList())
        assertEquals(listOf("checklist_hint"), parameters.optional)
        val hint = parameters.properties.getValue("checklist_hint")
        assertEquals("STRING", hint.type)
        assertEquals("Fuzzy name.", hint.description)
        val items = parameters.properties.getValue("item_texts")
        assertEquals("ARRAY", items.type)
        assertEquals("Items to add.", items.description)
        assertEquals("STRING", items.items?.type)
    }

    @Test
    fun `every property required leaves nothing optional, none required leaves all optional`() {
        val all = LiveToolSchemas.parameters(
            """{"type":"object","properties":{"a":{"type":"string"},"b":{"type":"string"}},"required":["a","b"]}""",
        )
        val none = LiveToolSchemas.parameters(
            """{"type":"object","properties":{"a":{"type":"string"},"b":{"type":"string"}},"required":[]}""",
        )

        assertEquals(emptyList<String>(), all.optional)
        assertEquals(listOf("a", "b"), none.optional)
    }

    @Test
    fun `a required name without a property is ignored`() {
        val parameters = LiveToolSchemas.parameters(
            """{"type":"object","properties":{"a":{"type":"string"}},"required":["a","ghost"]}""",
        )

        assertEquals(listOf("a"), parameters.properties.keys.toList())
        assertEquals(emptyList<String>(), parameters.optional)
    }

    @Test
    fun `scalar types map to their firebase-ai schemas`() {
        val parameters = LiveToolSchemas.parameters(
            """
            {"type":"object","properties":{
              "count":{"type":"integer"},
              "ratio":{"type":"number"},
              "done":{"type":"boolean","nullable":true}
            },"required":["count","ratio","done"]}
            """,
        )

        assertEquals("INTEGER", parameters.properties.getValue("count").type)
        assertEquals("NUMBER", parameters.properties.getValue("ratio").type)
        val done = parameters.properties.getValue("done")
        assertEquals("BOOLEAN", done.type)
        assertEquals(true, done.nullable)
    }

    @Test
    fun `a string with enum becomes an enumeration`() {
        val schema = LiveToolSchemas.schema(
            Json.parseToJsonElement("""{"type":"string","enum":["low","high"],"description":"Priority."}"""),
            "priority",
        )

        assertEquals("STRING", schema.type)
        assertEquals("enum", schema.format)
        assertEquals(listOf("low", "high"), schema.enum)
        assertEquals("Priority.", schema.description)
    }

    @Test
    fun `nested objects keep their own required split`() {
        val parameters = LiveToolSchemas.parameters(
            """
            {"type":"object","properties":{
              "item":{"type":"object","properties":{
                "text":{"type":"string"},"note":{"type":"string"}
              },"required":["text"]}
            },"required":["item"]}
            """,
        )

        val item = parameters.properties.getValue("item")
        assertEquals("OBJECT", item.type)
        assertEquals(listOf("text", "note"), item.properties?.keys?.toList())
        assertEquals(listOf("text"), item.required)
    }

    @Test
    fun `upper-case type names of the Python SDK dump are accepted`() {
        val parameters = LiveToolSchemas.parameters(
            """{"type":"OBJECT","properties":{"q":{"type":"STRING"}},"required":["q"]}""",
        )

        assertEquals("STRING", parameters.properties.getValue("q").type)
    }

    @Test
    fun `blank or property-less parameters are a function without parameters`() {
        val blank = LiveToolSchemas.parameters("")
        val empty = LiveToolSchemas.parameters("""{"type":"object","properties":{}}""")
        val noProperties = LiveToolSchemas.parameters("""{"type":"object"}""")

        listOf(blank, empty, noProperties).forEach {
            assertTrue(it.properties.isEmpty())
            assertTrue(it.optional.isEmpty())
        }
    }

    @Test
    fun `unsupported schemas are rejected, not mapped to something else`() {
        val unsupported = listOf(
            """{"type":"object","properties":{"x":{"type":"null"}}}""", // unknown type
            """{"type":"object","properties":{"x":{"description":"no type"}}}""", // missing type
            """{"type":"object","properties":{"x":{"type":"array"}}}""", // array without items
            """{"type":"object","properties":{"x":{"type":"string","enum":[1,2]}}}""", // non-string enum
            """{"type":"object","properties":{"x":{"type":"string","enum":[]}}}""", // empty enum
            """{"type":"string"}""", // root is not an object
            """["not", "an", "object"]""", // root is not a JSON object
        )

        unsupported.forEach { json ->
            assertThrows(json, UnsupportedToolSchemaException::class.java) { LiveToolSchemas.parameters(json) }
        }
    }

    @Test
    fun `a blank tool name is rejected`() {
        assertThrows(UnsupportedToolSchemaException::class.java) {
            LiveToolSchemas.declaration(LiveToolDeclaration(name = " ", description = "d", parametersJson = ""))
        }
    }

    @Test
    fun `the full chat_agent catalog shape maps without a rejected tool`() {
        // Shapes of every declaration in _build_chat_agent_tools (main.py), as _schema_to_json emits them.
        val hint = """{"type":"string","description":"Fuzzy name of the target checklist."}"""
        val str = """{"type":"string","description":"text"}"""
        val arr = """{"type":"array","description":"items","items":{"type":"string"}}"""
        val tools = mapOf(
            "add_item" to """{"type":"object","properties":{"checklist_hint":$hint,"item_text":$str},"required":["item_text"]}""",
            "add_items" to """{"type":"object","properties":{"checklist_hint":$hint,"item_texts":$arr},"required":["item_texts"]}""",
            "create_checklist" to """{"type":"object","properties":{"name":$str,"initial_items":$arr},"required":["name"]}""",
            "clear_completed_items" to """{"type":"object","properties":{"checklist_hint":$hint},"required":[]}""",
            "set_item_reminder" to """{"type":"object","properties":{"checklist_hint":$hint,"item_text":$str,"when_iso":$str},"required":["item_text","when_iso"]}""",
            "move_item" to """{"type":"object","properties":{"item_text":$str,"to_checklist_hint":$str,"from_checklist_hint":$hint},"required":["item_text","to_checklist_hint"]}""",
            "find_items" to """{"type":"object","properties":{"query":$str},"required":["query"]}""",
        )

        tools.forEach { (name, json) ->
            LiveToolSchemas.declaration(LiveToolDeclaration(name = name, description = "d", parametersJson = json))
        }
        val move = LiveToolSchemas.parameters(tools.getValue("move_item"))
        assertEquals(listOf("from_checklist_hint"), move.optional)
    }

    @Test
    fun `tool call args become a JSON object string`() {
        val args = mapOf("item_texts" to JsonArray(listOf(JsonPrimitive("milk"))), "checklist_hint" to JsonPrimitive("Shop"))

        val parsed = Json.parseToJsonElement(LiveToolPayloads.argsJson(args)).jsonObject

        assertEquals("Shop", parsed.getValue("checklist_hint").jsonPrimitive.content)
        assertEquals(JsonArray(listOf(JsonPrimitive("milk"))), parsed.getValue("item_texts"))
        assertEquals("{}", LiveToolPayloads.argsJson(emptyMap()))
    }

    @Test
    fun `a JSON object response is sent as is`() {
        val payload = LiveToolPayloads.response("""{"status":"ok","added":2}""")

        assertFalse(payload.wrapped)
        assertEquals(JsonPrimitive("ok"), payload.response["status"])
        assertEquals(JsonPrimitive(2), payload.response["added"])
    }

    @Test
    fun `a response that is not a JSON object still answers the call, wrapped as result`() {
        val array = LiveToolPayloads.response("""[1,2]""")
        val text = LiveToolPayloads.response("not json")

        assertTrue(array.wrapped)
        assertEquals(JsonObject(mapOf("result" to JsonArray(listOf(JsonPrimitive(1), JsonPrimitive(2))))), array.response)
        assertTrue(text.wrapped)
        assertEquals(JsonObject(mapOf("result" to JsonPrimitive("not json"))), text.response)
        assertNull(text.response["error"])
    }
}
