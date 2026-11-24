package com.antonchuraev.homesearchchecklist.core.voice.impl.live

import com.antonchuraev.homesearchchecklist.core.voice.api.LiveToolDeclaration
import com.google.firebase.ai.type.FunctionDeclaration
import com.google.firebase.ai.type.Schema
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

/**
 * The server's tool declarations (`live.tools` of `voice_session` `start`: OpenAPI-style JSON schema objects, the same
 * set as `chat_agent`) as firebase-ai [FunctionDeclaration]s for the Live session.
 *
 * firebase-ai 18.2.0 takes the parameters of a function as a map of [Schema]s plus the names that are optional (not the
 * `required` list of JSON schema), so `required` is turned around per object. Supported: `object` (`properties`,
 * `required`), `string` (`enum` makes it an enumeration, `format` is not passed), `integer`, `number`, `boolean`,
 * `array` (`items`), plus `description` and `nullable` on any of them. Anything else — an unknown or missing `type`, an
 * array without `items`, a non-object root — is [UnsupportedToolSchemaException]: the caller skips that one tool.
 */
internal object LiveToolSchemas {

    /** The top-level parameters of one function: what [FunctionDeclaration] takes. */
    data class Parameters(val properties: Map<String, Schema>, val optional: List<String>)

    /** [tool] as a declaration; throws [UnsupportedToolSchemaException] (or a JSON parse error) when it cannot be. */
    fun declaration(tool: LiveToolDeclaration): FunctionDeclaration {
        if (tool.name.isBlank()) throw UnsupportedToolSchemaException("blank tool name")
        val parameters = parameters(tool.parametersJson)
        return FunctionDeclaration(
            name = tool.name,
            description = tool.description,
            parameters = parameters.properties,
            optionalParameters = parameters.optional,
        )
    }

    /** The root `object` schema [json] as function parameters. A blank [json] is a function without parameters. */
    fun parameters(json: String): Parameters {
        if (json.isBlank()) return Parameters(emptyMap(), emptyList())
        val root = Json.parseToJsonElement(json) as? JsonObject
            ?: throw UnsupportedToolSchemaException("parameters are not a JSON object")
        val type = root.typeName()
        if (type != null && type != TYPE_OBJECT) throw UnsupportedToolSchemaException("root type '$type' is not object")
        val properties = root.properties("parameters")
        return Parameters(properties, optional = (properties.keys - root.required()).toList())
    }

    /** One property schema [node] at [path] (for the error message). */
    fun schema(node: JsonElement, path: String): Schema {
        val obj = node as? JsonObject ?: throw UnsupportedToolSchemaException("$path is not a schema object")
        val description = obj.string("description")
        val nullable = (obj["nullable"] as? JsonPrimitive)?.booleanOrNull ?: false
        return when (val type = obj.typeName()) {
            TYPE_OBJECT -> {
                val properties = obj.properties(path)
                Schema.obj(
                    properties = properties,
                    optionalProperties = (properties.keys - obj.required()).toList(),
                    description = description,
                    nullable = nullable,
                )
            }
            TYPE_STRING -> {
                val values = obj.enumValues(path)
                if (values != null) {
                    Schema.enumeration(values = values, description = description, nullable = nullable)
                } else {
                    Schema.string(description = description, nullable = nullable)
                }
            }
            TYPE_INTEGER -> Schema.integer(description = description, nullable = nullable)
            TYPE_NUMBER -> Schema.double(description = description, nullable = nullable)
            TYPE_BOOLEAN -> Schema.boolean(description = description, nullable = nullable)
            TYPE_ARRAY -> {
                val items = obj["items"] ?: throw UnsupportedToolSchemaException("$path: array without items")
                Schema.array(items = schema(items, "$path[]"), description = description, nullable = nullable)
            }
            null -> throw UnsupportedToolSchemaException("$path: no type")
            else -> throw UnsupportedToolSchemaException("$path: unsupported type '$type'")
        }
    }

    /** `type` lowercased (the server lowercases it, the Python SDK's enum dump does not). */
    private fun JsonObject.typeName(): String? = string("type")?.lowercase()

    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun JsonObject.properties(path: String): Map<String, Schema> {
        val node = this["properties"]
        if (node == null || node is JsonNull) return emptyMap()
        val properties = node as? JsonObject ?: throw UnsupportedToolSchemaException("$path.properties is not an object")
        // LinkedHashMap: the server's property order reaches the model unchanged.
        return properties.entries.associateTo(LinkedHashMap()) { (name, value) -> name to schema(value, "$path.$name") }
    }

    /** Names of `required`; ones that name no property are ignored (they would make firebase-ai reject the object). */
    private fun JsonObject.required(): Set<String> {
        val node = this["required"] as? JsonArray ?: return emptySet()
        return node.mapNotNullTo(LinkedHashSet()) { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }
    }

    private fun JsonObject.enumValues(path: String): List<String>? {
        val node = this["enum"] ?: return null
        if (node is JsonNull) return null
        val values = (node as? JsonArray)?.map { value ->
            (value as? JsonPrimitive)?.takeIf { it.isString }?.content
                ?: throw UnsupportedToolSchemaException("$path.enum holds a non-string value")
        } ?: throw UnsupportedToolSchemaException("$path.enum is not an array")
        if (values.isEmpty()) throw UnsupportedToolSchemaException("$path.enum is empty")
        return values
    }

    private const val TYPE_OBJECT = "object"
    private const val TYPE_STRING = "string"
    private const val TYPE_INTEGER = "integer"
    private const val TYPE_NUMBER = "number"
    private const val TYPE_BOOLEAN = "boolean"
    private const val TYPE_ARRAY = "array"
}

/** A tool's parameter schema uses something [LiveToolSchemas] does not map; the tool is left out of the session. */
internal class UnsupportedToolSchemaException(reason: String) : IllegalArgumentException(reason)
