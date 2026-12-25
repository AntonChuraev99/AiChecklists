package com.antonchuraev.homesearchchecklist.feature.checklist.data.sync

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/**
 * `tilesJson` ⇄ tile objects, with the forward-compatibility rule of FEATURE_SPEC §5.4: a tile is
 * stored as its raw JSON object and pushed by OVERLAYING the modelled keys on that object, never by
 * re-serialising [DeskTileSyncData] alone. Pure, no I/O — `DeskTileSyncCodecTest`.
 */
internal object DeskTileSyncCodec {

    private val json = Json { ignoreUnknownKeys = true }

    /** The keys this build models — the only keys a push may write; every other key is carried. */
    private const val KEY_ID = "id"
    private const val KEY_KIND = "kind"
    private const val KEY_SIZE = "size"
    private const val KEY_BRIEF_SLOT = "briefSlot"
    private const val KEY_BINDING_TYPE = "bindingType"
    private const val KEY_CHECKLIST_CLOUD_ID = "checklistCloudId"
    private const val KEY_FILL_CLOUD_ID = "fillCloudId"
    private const val KEY_TEMPLATE_ID = "templateId"
    private val DEFAULT_BINDING_TYPE = DeskTileSyncData(id = "", kind = "", size = "").bindingType

    /**
     * Splits `tilesJson` into one compact JSON string per tile object, in document order. A non-object
     * element is dropped (the caller logs the count). Throws on JSON that is not an array — the caller
     * rejects the whole document then, rather than applying half of it.
     */
    fun splitTiles(tilesJson: String): List<String> {
        val root = json.parseToJsonElement(tilesJson)
        require(root is JsonArray) { "tilesJson is not a JSON array" }
        return root.filterIsInstance<JsonObject>().map { it.toString() }
    }

    /** Count of elements in `tilesJson` that are not objects (diagnostics only). */
    fun nonObjectCount(tilesJson: String): Int =
        (json.parseToJsonElement(tilesJson) as? JsonArray)?.count { it !is JsonObject } ?: 0

    /**
     * The modelled view of one raw tile object, or null when it lacks a usable `id` / `kind` / `size`
     * (such a tile is kept and re-emitted verbatim, never rendered).
     */
    fun view(rawTile: String): DeskTileSyncData? {
        val obj = runCatching { json.parseToJsonElement(rawTile) as? JsonObject }.getOrNull() ?: return null
        val id = obj.string(KEY_ID)?.takeIf { it.isNotBlank() } ?: return null
        val kind = obj.string(KEY_KIND)?.takeIf { it.isNotBlank() } ?: return null
        val size = obj.string(KEY_SIZE)?.takeIf { it.isNotBlank() } ?: return null
        return DeskTileSyncData(
            id = id,
            kind = kind,
            size = size,
            briefSlot = (obj[KEY_BRIEF_SLOT] as? JsonPrimitive)?.intOrNull,
            bindingType = obj.string(KEY_BINDING_TYPE) ?: DEFAULT_BINDING_TYPE,
            checklistCloudId = obj.string(KEY_CHECKLIST_CLOUD_ID),
            fillCloudId = obj.string(KEY_FILL_CLOUD_ID),
            templateId = obj.string(KEY_TEMPLATE_ID),
        )
    }

    /**
     * The object to push for one tile: [rawTile] with the modelled keys replaced by [known].
     *
     * - nothing modelled changed ([view] of [rawTile] equals [known]) → [rawTile] VERBATIM, byte for
     *   byte. This covers an unknown kind (never edited here) and every untouched tile;
     * - otherwise every key of [rawTile] is kept in place, the modelled ones are overwritten, and a
     *   modelled key whose value is null is removed (absent decodes to the same default);
     * - [rawTile] that is not an object (or the `{}` of a tile created here) starts from an empty
     *   object.
     */
    fun overlay(rawTile: String, known: DeskTileSyncData): String {
        if (view(rawTile) == known) return rawTile
        val base = runCatching { json.parseToJsonElement(rawTile) as? JsonObject }.getOrNull() ?: JsonObject(emptyMap())
        val modelled: Map<String, JsonElement?> = linkedMapOf(
            KEY_ID to JsonPrimitive(known.id),
            KEY_KIND to JsonPrimitive(known.kind),
            KEY_SIZE to JsonPrimitive(known.size),
            KEY_BRIEF_SLOT to known.briefSlot?.let(::JsonPrimitive),
            KEY_BINDING_TYPE to JsonPrimitive(known.bindingType),
            KEY_CHECKLIST_CLOUD_ID to known.checklistCloudId?.let(::JsonPrimitive),
            KEY_FILL_CLOUD_ID to known.fillCloudId?.let(::JsonPrimitive),
            KEY_TEMPLATE_ID to known.templateId?.let(::JsonPrimitive),
        )
        val merged = LinkedHashMap<String, JsonElement>()
        // Existing keys keep their position; a modelled key with a null value is dropped.
        base.forEach { (key, value) ->
            if (key in modelled) modelled[key]?.let { merged[key] = it } else merged[key] = value
        }
        // Modelled keys the raw object did not have yet are appended — except a default `bindingType`
        // ("none"), which is omitted like any default (absent decodes to it).
        modelled.forEach { (key, value) ->
            val isDefaultBinding = key == KEY_BINDING_TYPE && known.bindingType == DEFAULT_BINDING_TYPE
            if (key !in merged && value != null && !isDefaultBinding) merged[key] = value
        }
        return JsonObject(merged).toString()
    }

    /** Joins already-encoded tile objects into `tilesJson`, in desk order, without re-encoding them. */
    fun joinTiles(rawTiles: List<String>): String = rawTiles.joinToString(separator = ",", prefix = "[", postfix = "]")

    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.contentOrNull
}
