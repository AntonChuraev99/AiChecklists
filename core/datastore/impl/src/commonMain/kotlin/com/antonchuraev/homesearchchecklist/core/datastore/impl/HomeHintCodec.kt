package com.antonchuraev.homesearchchecklist.core.datastore.impl

import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeHintGroup
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeHintRecord
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeOffer
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeOfferDay

// One string per record, so that a record is written in one step and never half. `name=value` parts joined by `|`;
// a part that cannot be read is left out, the rest stays.

internal fun HomeHintRecord.encode(): String = listOfNotNull(
    group?.let { "group=${it.key}" },
    groupDay?.let { "group_day=$it" },
    shownDays.takeIf { it.isNotEmpty() }?.let { days ->
        "shown=" + days.entries.joinToString(";") { (hint, on) -> "$hint:${on.joinToString(",")}" }
    },
    closed.takeIf { it.isNotEmpty() }?.let { "closed=${it.joinToString(",")}" },
    done.takeIf { it.isNotEmpty() }?.let { "done=${it.joinToString(",")}" },
    dismissStreak.takeIf { it > 0 }?.let { "streak=$it" },
).joinToString("|")

internal fun decodeHomeHintRecord(text: String): HomeHintRecord {
    val parts = parts(text)
    return HomeHintRecord(
        group = HomeHintGroup.entries.firstOrNull { it.key == parts["group"] },
        groupDay = parts["group_day"]?.toLongOrNull(),
        shownDays = parts["shown"].orEmpty().split(";").filter { ":" in it }.associate { entry ->
            entry.substringBefore(":") to entry.substringAfter(":").split(",").mapNotNullTo(LinkedHashSet()) { it.toLongOrNull() }
        },
        closed = names(parts["closed"]),
        done = names(parts["done"]),
        dismissStreak = parts["streak"]?.toIntOrNull() ?: 0,
    )
}

internal fun HomeOfferDay.encode(): String = day?.let { "day=$it|offers=${offers.joinToString(",") { offer -> offer.key }}" }.orEmpty()

internal fun decodeHomeOfferDay(text: String): HomeOfferDay {
    val parts = parts(text)
    val keys = names(parts["offers"])
    return HomeOfferDay(parts["day"]?.toLongOrNull(), HomeOffer.entries.filterTo(LinkedHashSet()) { it.key in keys })
}

private fun parts(text: String): Map<String, String> =
    text.split("|").filter { "=" in it }.associate { it.substringBefore("=") to it.substringAfter("=") }

private fun names(text: String?): Set<String> = text.orEmpty().split(",").filterTo(LinkedHashSet()) { it.isNotEmpty() }
