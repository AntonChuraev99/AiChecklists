package com.antonchuraev.homesearchchecklist.feature.checklist.domain.model

/**
 * The lists a typed or spoken list name means. An exact name (ignoring case and outer spaces) wins
 * over names that only contain it, so "Groceries" never asks about "Groceries for the cottage".
 * Several lists with that exact name all come back, and so do several partial matches: the caller
 * has to ask which one. Empty when no list matches.
 *
 * The one name-matching rule of the chat: every lookup of a list by name goes through here.
 */
fun List<Checklist>.matchingName(hint: String): List<Checklist> {
    val wanted = hint.trim()
    return filter { it.name.trim().equals(wanted, ignoreCase = true) }
        .ifEmpty { filter { it.name.contains(wanted, ignoreCase = true) } }
}
