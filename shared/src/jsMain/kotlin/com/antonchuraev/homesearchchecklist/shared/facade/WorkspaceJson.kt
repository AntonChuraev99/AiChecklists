package com.antonchuraev.homesearchchecklist.shared.facade

import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Attachment
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistNodeType
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatEndCondition
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlin.time.Instant

// ─────────────────────────────────────────────────────────────────────────────────────────────────
// The workspace snapshot the React adapter derives every list view from (sidebar, project, Inbox,
// Today, Calendar, search, details panel). Field names follow web/src/data/contract.ts, so the
// TypeScript side only regroups — it never renames.
//
// Leaf rule: a fill mirrors EVERY template node, folders included (AnalyzeRepositoryImpl /
// addChecklist), so a fill row linked to a FOLDER template node is a folder, not a task, and is left
// out of `items`. A task's folder is its template node's `parentId`.
// ─────────────────────────────────────────────────────────────────────────────────────────────────

/**
 * The snapshot of every checklist with all its fills:
 * `{ "checklists": [...], "activeReminderCount": n }`. [activeReminderCount] is
 * `ChecklistRepository.countRemindersUnderFreeLimit()` — the number the free-tier gate decides by
 * (one-off dates and repeats of lists plus tasks of all fills).
 */
internal fun workspaceJson(
    checklists: List<Pair<Checklist, List<ChecklistFill>>>,
    activeReminderCount: Int,
): JsonObject = buildJsonObject {
    put("activeReminderCount", activeReminderCount)
    put(
        "checklists",
        buildJsonArray {
            checklists
                .sortedWith(compareByDescending<Pair<Checklist, List<ChecklistFill>>> { it.first.isInbox }.thenBy { it.first.position })
                .forEach { (checklist, fills) -> add(checklistJson(checklist, fills)) }
        },
    )
}

internal fun checklistJson(checklist: Checklist, fills: List<ChecklistFill>): JsonObject = buildJsonObject {
    put("id", checklist.id)
    put("name", checklist.name)
    put("isInbox", checklist.isInbox)
    put("position", checklist.position)
    put("viewMode", checklist.viewMode.name)
    put("foldersEnabled", checklist.foldersEnabled)
    put("separateCompleted", checklist.separateCompleted)
    put("autoDeleteCompleted", checklist.autoDeleteCompleted)
    put("reminderAt", checklist.reminderAt)
    put("repeatRule", checklist.repeatRule?.let(::repeatRuleJson) ?: JsonNull)
    put("repeatNextAt", checklist.repeatNextAt)
    put("updatedAt", checklist.updatedAt)
    put(
        "folders",
        buildJsonArray {
            checklist.items.filter { it.type == ChecklistNodeType.FOLDER }.forEach { folder ->
                add(buildJsonObject { put("id", folder.id); put("text", folder.text) })
            }
        },
    )
    val templateById = checklist.items.associateBy { it.id }
    // The default fill first: the adapter treats the first fill as the default when none is flagged.
    val orderedFills = fills.sortedWith(compareByDescending<ChecklistFill> { it.isDefault }.thenBy { it.createdAt }.thenBy { it.id })
    put(
        "fills",
        buildJsonArray {
            orderedFills.forEach { fill ->
                add(
                    buildJsonObject {
                        put("id", fill.id)
                        put("name", fill.name)
                        put("isDefault", fill.isDefault)
                        put("createdAt", fill.createdAt)
                        put(
                            "items",
                            buildJsonArray {
                                fill.items.forEach { item ->
                                    val node = item.templateItemId?.let(templateById::get)
                                    if (node?.type != ChecklistNodeType.FOLDER) add(taskItemJson(item, folderId = node?.parentId))
                                }
                            },
                        )
                    },
                )
            }
        },
    )
}

internal fun taskItemJson(item: ChecklistFillItem, folderId: String?): JsonObject = buildJsonObject {
    put("id", item.id)
    put("text", item.text)
    put("checked", item.checked)
    put("note", item.note)
    put("priority", item.priority)
    put("weekday", item.weekday)
    put("reminderAt", item.reminderAt)
    put("repeatRule", item.repeatRule?.let(::repeatRuleJson) ?: JsonNull)
    put("repeatNextAt", item.repeatNextAt)
    put("attachments", buildJsonArray { item.attachments.forEach { add(attachmentJson(it)) } })
    put("templateItemId", item.templateItemId)
    put("folderId", folderId)
}

internal fun attachmentJson(attachment: Attachment): JsonObject = buildJsonObject {
    put("id", attachment.id)
    put("fileName", attachment.fileName)
    put("mimeType", attachment.mimeType)
    put("sizeBytes", attachment.sizeBytes)
    put("createdAt", attachment.createdAt)
    put("width", attachment.width)
    put("height", attachment.height)
    // The web app keeps no local attachment copies (AttachmentStorage is a stub on js): no preview.
    put("previewUrl", JsonNull)
    put("isImage", attachment.isImage)
}

internal fun repeatRuleJson(rule: ReminderRepeatRule): JsonObject = buildJsonObject {
    put("type", rule.type.name)
    put("interval", rule.interval)
    put("weekDays", rule.weekDays?.sorted()?.let { days -> JsonArray(days.map(::JsonPrimitive)) } ?: JsonNull)
    put(
        "endCondition",
        when (val end = rule.endCondition) {
            RepeatEndCondition.Never -> buildJsonObject { put("kind", "never") }
            is RepeatEndCondition.UntilDate -> buildJsonObject { put("kind", "until_date"); put("dateMillis", end.dateMillis) }
            is RepeatEndCondition.AfterCount -> buildJsonObject { put("kind", "after_count"); put("maxCount", end.maxCount) }
        },
    )
    put("resetChecks", rule.resetChecks)
}

/**
 * `ReminderRepeatRuleDto` → [ReminderRepeatRule]; null for JSON null. Throws [IllegalArgumentException]
 * on a malformed rule — a contract violation of the caller, reported as an error result.
 */
internal fun parseRepeatRule(element: JsonElement?): ReminderRepeatRule? {
    if (element == null || element is JsonNull) return null
    val obj = element.jsonObject
    val type = RepeatType.valueOf(requireNotNull(obj["type"]?.jsonPrimitive?.contentOrNull) { "repeatRule.type missing" })
    val weekDays = (obj["weekDays"] as? JsonArray)?.map { requireNotNull(it.jsonPrimitive.intOrNull) { "weekDays: not a number" } }?.toSet()
    val end = obj["endCondition"] as? JsonObject
    val endCondition = when (end?.get("kind")?.jsonPrimitive?.contentOrNull) {
        null, "never" -> RepeatEndCondition.Never
        "until_date" -> RepeatEndCondition.UntilDate(requireNotNull(end["dateMillis"]?.jsonPrimitive?.longOrNull) { "until_date without dateMillis" })
        "after_count" -> RepeatEndCondition.AfterCount(requireNotNull(end["maxCount"]?.jsonPrimitive?.intOrNull) { "after_count without maxCount" })
        else -> throw IllegalArgumentException("unknown endCondition ${end["kind"]}")
    }
    return ReminderRepeatRule(
        type = type,
        interval = obj["interval"]?.jsonPrimitive?.intOrNull ?: 1,
        weekDays = weekDays,
        endCondition = endCondition,
        resetChecks = obj["resetChecks"]?.jsonPrimitive?.booleanOrNull ?: false,
    )
}

/** What a task patch does to the reminder. Only [Set] passes the free limit and reopens a done task. */
internal sealed interface ReminderPatch {
    /** The patch brings a new time or rule; the half it leaves out keeps its current value. */
    data class Set(val rule: ReminderRepeatRule?, val reminderAt: Long?) : ReminderPatch
    /** The patch only takes away, even when the other half stays. */
    data class Remove(val oneShot: Boolean, val repeat: Boolean) : ReminderPatch
}

internal fun reminderPatchOf(patch: JsonObject, currentRule: ReminderRepeatRule?, currentReminderAt: Long?): ReminderPatch? {
    if ("repeatRule" !in patch && "reminderAt" !in patch) return null
    val newRule = if ("repeatRule" in patch) parseRepeatRule(patch["repeatRule"]) else null
    val newReminderAt = patch["reminderAt"]?.jsonPrimitive?.longOrNull
    if (newRule == null && newReminderAt == null) {
        return ReminderPatch.Remove(oneShot = "reminderAt" in patch, repeat = "repeatRule" in patch)
    }
    return ReminderPatch.Set(
        rule = if ("repeatRule" in patch) newRule else currentRule,
        // A new rule takes the place of the date, as on Android: with both the task would remind twice.
        reminderAt = when {
            "reminderAt" in patch -> newReminderAt
            newRule != null -> null
            else -> currentReminderAt
        },
    )
}

/**
 * Where a repeat put on a dated task begins: on its date, when that is later than the first occurrence the
 * coordinator found from today. Null = the occurrence [after] the write is right as it is.
 */
internal fun repeatStartOf(before: ChecklistFillItem, after: ChecklistFillItem, timeZone: TimeZone = TimeZone.currentSystemDefault()): Long? {
    val date = before.reminderAt?.takeIf { before.repeatRule == null } ?: return null
    val rule = after.repeatRule?.takeIf { after.reminderAt == null } ?: return null
    if (date <= (after.repeatNextAt ?: return null)) return null
    val day = Instant.fromEpochMilliseconds(date).toLocalDateTime(timeZone).dayOfWeek.isoDayNumber
    return date.takeIf { rule.weekDays.isNullOrEmpty() || day in rule.weekDays.orEmpty() }
}
