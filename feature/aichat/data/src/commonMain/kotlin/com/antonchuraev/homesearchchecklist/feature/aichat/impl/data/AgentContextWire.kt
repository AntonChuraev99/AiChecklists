package com.antonchuraev.homesearchchecklist.feature.aichat.impl.data

import com.antonchuraev.homesearchchecklist.feature.aichat.api.parser.ChatLocale
import com.antonchuraev.homesearchchecklist.feature.aichat.api.repository.ChecklistContext
import kotlinx.datetime.TimeZone
import kotlinx.datetime.offsetIn
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.time.Clock

/**
 * The context fields of a `chat_agent` request on the wire, shared by [ChatAgentApiServiceImpl] (every
 * chat and cascade voice turn) and [AgentRequestContextProviderImpl] (the voice call's Live session
 * start), so both send byte-identical `locale` / `timezone_offset_minutes` / `checklists_summary`.
 */
internal object AgentContextWire {

    fun locale(locale: ChatLocale): String = when (locale) {
        ChatLocale.Ru -> "ru"
        ChatLocale.En -> "en"
    }

    /** Current device's timezone offset from UTC, in minutes. */
    fun timezoneOffsetMinutes(): Int =
        Clock.System.now().offsetIn(TimeZone.currentSystemDefault()).totalSeconds / 60

    fun checklistsSummary(summary: List<ChecklistContext>): List<ChecklistSummaryDto> = summary.map { ctx ->
        ChecklistSummaryDto(
            name = ctx.name,
            totalItems = ctx.totalItems,
            doneItems = ctx.doneItems,
            recentItems = ctx.recentItems.map {
                ChecklistItemSummaryDto(text = it.text, checked = it.checked, position = it.position)
            },
        )
    }
}

@Serializable
internal data class ChecklistSummaryDto(
    val name: String,
    @SerialName("totalItems") val totalItems: Int,
    @SerialName("doneItems") val doneItems: Int,
    // Bounded tail-of-list slice of recent item text — lets Layer 3 answer
    // "what did I add recently / find the task about X". Omitted when empty
    // (explicitNulls=false drops it; the server treats absent as no recent items).
    @SerialName("recentItems") val recentItems: List<ChecklistItemSummaryDto> = emptyList(),
)

@Serializable
internal data class ChecklistItemSummaryDto(
    val text: String,
    val checked: Boolean,
    // 0-based list index — recency proxy (no per-item timestamp in the domain model).
    val position: Int,
)
