package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai

import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskListData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTask
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileBinding
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.deskTitle
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.leafItems
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.pendingTasks
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.epochDayOf
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Most recent first; the server has the same limits. */
internal const val DESK_AI_LISTS_MAX: Int = 40
internal const val DESK_AI_DATED_ITEMS_MAX: Int = 20

internal data class DeskAiRequest(val job: DeskAiJob, val keys: DeskAiAnswerKeys)

/** The user's lists as they are when the request is made. */
internal data class DeskAiRequestData(
    val lists: List<DeskListData>,
    val inboxTitle: String,
    val nowMillis: Long,
    val timeZone: TimeZone,
)

/** The wish as it is sent: cleaned, and cut to the limit of the contract. Empty = there is nothing to send. */
internal fun deskAiPrompt(text: String): String = cutDeskAiText(cleanDeskAiText(text), DESK_AI_PROMPT_MAX)

/**
 * The body of a build, or of an edit of [current]. What leaves the device is listed in FEATURE_SPEC §6.6: list names
 * with counts, and the titles of open tasks with a date from today on. Real ids never do, only aliases.
 *
 * @param prompt from [deskAiPrompt].
 */
internal fun deskAiRequest(
    requestId: String,
    userId: String,
    prompt: String,
    locale: String,
    data: DeskAiRequestData,
    current: DeskAiDraftWidget?,
): DeskAiRequest {
    val kind = if (current == null) DeskAiJobKind.Build else DeskAiJobKind.Edit
    val today = epochDayOf(data.nowMillis, data.timeZone)
    val boundList = (current?.binding as? DeskTileBinding.Checklist)?.checklistId
    val targetItem = (current?.recipe?.target as? DeskAiTarget.Item)?.itemId

    // What the current version reads must be in the request, or the answer cannot keep it.
    val lists = data.lists
        .sortedWith(compareByDescending<DeskListData> { it.checklist.id == boundList }.thenByDescending { it.checklist.updatedAt })
        .take(DESK_AI_LISTS_MAX)
    val listAliases = lists.mapIndexed { index, list -> "l${index + 1}" to list.checklist.id }
    val aliasOfList = listAliases.associate { (alias, id) -> id to alias }
    val pending = pendingTasks(lists, data.inboxTitle)
    val dated = pending
        .mapNotNull { task -> task.dueAtMillis?.let { Dated(task, epochDayOf(it, data.timeZone), it) } }
        .filter { it.day >= today }
        .sortedWith(compareByDescending<Dated> { it.task.item.id == targetItem }.thenBy { it.dueAtMillis })
        .take(DESK_AI_DATED_ITEMS_MAX)
    val itemAliases = dated.mapIndexed { index, entry -> "i${index + 1}" to entry.task.item.id }
    val openByList = pending.groupBy { it.checklistId }
    val isoToday = LocalDate.fromEpochDays(today).toString()

    val body = buildMap<String, JsonElement> {
        put("action", JsonPrimitive(kind.wire))
        put(USER_ID, JsonPrimitive(userId))
        put("request_id", JsonPrimitive(requestId))
        put(PROMPT, JsonPrimitive(prompt))
        put("locale", JsonPrimitive(locale))
        put("today", JsonPrimitive(isoToday))
        put("recipe_version", JsonPrimitive(DESK_AI_RECIPE_VERSION))
        put("objects", JsonArray(DeskAiObject.entries.map { JsonPrimitive(it.wire) }))
        put(
            "lists",
            JsonArray(
                lists.map { list ->
                    val open = openByList[list.checklist.id].orEmpty()
                    val done = list.defaultFill?.leafItems(list.checklist).orEmpty().count { it.checked }
                    JsonObject(
                        mapOf(
                            "id" to JsonPrimitive(aliasOfList.getValue(list.checklist.id)),
                            "name" to JsonPrimitive(cutDeskAiText(cleanDeskAiText(list.checklist.deskTitle(data.inboxTitle)), DESK_AI_LIST_NAME_MAX)),
                            "open" to JsonPrimitive(open.size),
                            "done" to JsonPrimitive(done),
                            "dated" to JsonPrimitive(open.count { it.dueAtMillis != null }),
                        ),
                    )
                },
            ),
        )
        put(
            "dated_items",
            JsonArray(
                dated.mapIndexed { index, entry ->
                    JsonObject(
                        mapOf(
                            "id" to JsonPrimitive(itemAliases[index].first),
                            "list" to JsonPrimitive(aliasOfList.getValue(entry.task.checklistId)),
                            "title" to JsonPrimitive(cutDeskAiText(cleanDeskAiText(entry.task.item.text), DESK_AI_LIST_NAME_MAX)),
                            "date" to JsonPrimitive(LocalDate.fromEpochDays(entry.day).toString()),
                        ),
                    )
                },
            ),
        )
        if (current != null) {
            put(DeskAiAnswerFields.RECIPE, current.recipe.toWire(itemAliases.associate { (alias, id) -> id to alias }))
            when {
                current.recipe.source == DeskAiSource.AllLists -> Unit
                current.newListName != null -> put(DeskAiAnswerFields.NEW_LIST, JsonPrimitive(current.newListName))
                else -> aliasOfList[boundList]?.let { put(DeskAiAnswerFields.LIST, JsonPrimitive(it)) }
            }
        }
    }
    return DeskAiRequest(
        job = DeskAiJob(requestId = requestId, kind = kind, userId = userId, body = JsonObject(body).toString()),
        keys = DeskAiAnswerKeys(today = isoToday, lists = listAliases.toMap(), items = itemAliases.toMap()),
    )
}

/** The wish inside a saved body, to tell a repeat of the same edit from a new one. */
internal fun DeskAiJob.prompt(): String? = bodyObject()?.get(PROMPT).stringOrNull()

/**
 * The same request for another wallet. Only after `no_user`: the server has stored nothing for the id then, so the
 * body may still change.
 */
internal fun DeskAiJob.forWallet(newUserId: String): DeskAiJob {
    if (newUserId == userId) return this
    val body = bodyObject() ?: return this
    return copy(userId = newUserId, body = JsonObject(LinkedHashMap(body).apply { put(USER_ID, JsonPrimitive(newUserId)) }).toString())
}

private fun DeskAiJob.bodyObject(): JsonObject? = try {
    Json.parseToJsonElement(body) as? JsonObject
} catch (_: IllegalArgumentException) {
    null
}

/** A target task that is not in the request is left out: the server takes only aliases it was given. */
private fun DeskAiRecipe.toWire(aliasOfItem: Map<String, String>): JsonObject {
    val item = target as? DeskAiTarget.Item
    val alias = item?.let { aliasOfItem[it.itemId] }
    val wire = DeskAiRecipeCodec.encode(if (item == null) this else copy(target = alias?.let { DeskAiTarget.Item(it) }))
    // The id belongs to this device (FEATURE_SPEC §3.1).
    return JsonObject(wire.filterKeys { it != "id" })
}

private class Dated(val task: DeskTask, val day: Long, val dueAtMillis: Long)

private const val USER_ID = "user_id"
private const val PROMPT = "prompt"

internal object DeskAiAnswerFields {
    const val RECIPE = "recipe"
    const val LIST = "list"
    const val NEW_LIST = "new_list"
}
