package com.antonchuraev.homesearchchecklist.widget.desk

import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskExportSpec
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileBinding
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileSize
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiRecipeCodec
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * [DeskExportSpec] ⇄ one string, the form in which the recipe travels: the widget's own Glance state
 * (per `appWidgetId`), the pin success-callback intent and the pending-pin slot.
 *
 * Format `v1|kind|size|binding|a|b|sourceTileId`. Enums are stored by `name` (they are already
 * persisted by name in `desk_tile`, FEATURE_SPEC §5.3); free-text fields (cloud ids, template ids) are
 * URL-encoded so a `|` inside them cannot shift the columns.
 *
 * An AI widget's recipe is an eighth column, and such a line is `v2`: a build that does not know the column must not
 * read the rest of it as a widget without one. Everything else is still written as `v1`. A recipe newer than this
 * build decodes to `recipe = null` ("Update Gisti"), and nothing writes such a spec back.
 *
 * [decode] never throws: anything it cannot read — an unknown version, a renamed enum constant, a
 * truncated string — is `null`, and the caller logs a warning and shows the "Choose another" state.
 */
object DeskWidgetSpecCodec {

    private const val VERSION = "v1"
    private const val VERSION_RECIPE = "v2"
    private const val SEP = "|"
    private const val FIELDS = 7

    private const val BINDING_NONE = "none"
    private const val BINDING_LIST = "list"
    private const val BINDING_PENDING = "pending"
    private const val BINDING_EXAMPLE = "example"

    fun encode(spec: DeskExportSpec): String {
        val (type, a, b) = when (val binding = spec.binding) {
            DeskTileBinding.None -> Triple(BINDING_NONE, "", "")
            is DeskTileBinding.Checklist ->
                Triple(BINDING_LIST, binding.checklistId.toString(), binding.fillId?.toString().orEmpty())
            is DeskTileBinding.PendingChecklist ->
                Triple(BINDING_PENDING, esc(binding.checklistCloudId), binding.fillCloudId?.let(::esc).orEmpty())
            is DeskTileBinding.Example -> Triple(BINDING_EXAMPLE, esc(binding.templateId), "")
        }
        val recipe = spec.recipe?.let { esc(DeskAiRecipeCodec.write("{}", it)) }
        return listOfNotNull(
            if (recipe == null) VERSION else VERSION_RECIPE,
            spec.kind.name,
            spec.size.name,
            type,
            a,
            b,
            spec.sourceTileId?.toString().orEmpty(),
            recipe,
        ).joinToString(SEP)
    }

    fun decode(raw: String?): DeskExportSpec? {
        if (raw.isNullOrBlank()) return null
        val parts = raw.split(SEP)
        val hasRecipe = parts[0] == VERSION_RECIPE
        if (!hasRecipe && parts[0] != VERSION) return null
        if (parts.size != if (hasRecipe) FIELDS + 1 else FIELDS) return null
        val kind = DeskTileKind.entries.firstOrNull { it.name == parts[1] } ?: return null
        val size = DeskTileSize.entries.firstOrNull { it.name == parts[2] } ?: return null
        val a = parts[4]
        val b = parts[5]
        val binding: DeskTileBinding = when (parts[3]) {
            BINDING_NONE -> DeskTileBinding.None
            BINDING_LIST -> DeskTileBinding.Checklist(
                checklistId = a.toLongOrNull() ?: return null,
                fillId = if (b.isEmpty()) null else b.toLongOrNull() ?: return null,
            )
            BINDING_PENDING -> DeskTileBinding.PendingChecklist(
                checklistCloudId = unesc(a)?.takeIf { it.isNotEmpty() } ?: return null,
                fillCloudId = if (b.isEmpty()) null else unesc(b) ?: return null,
            )
            BINDING_EXAMPLE -> DeskTileBinding.Example(unesc(a)?.takeIf { it.isNotEmpty() } ?: return null)
            else -> return null
        }
        val sourceTileId = parts[6].let { if (it.isEmpty()) null else it.toLongOrNull() ?: return null }
        val recipe = parts.getOrNull(FIELDS)?.let { DeskAiRecipeCodec.read(unesc(it) ?: return null).recipe }
        return DeskExportSpec(kind = kind, size = size, binding = binding, sourceTileId = sourceTileId, recipe = recipe)
    }

    private fun esc(value: String): String = URLEncoder.encode(value, Charsets.UTF_8.name())

    private fun unesc(value: String): String? =
        runCatching { URLDecoder.decode(value, Charsets.UTF_8.name()) }.getOrNull()
}
