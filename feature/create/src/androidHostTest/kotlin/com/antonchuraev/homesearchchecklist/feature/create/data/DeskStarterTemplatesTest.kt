package com.antonchuraev.homesearchchecklist.feature.create.data

import com.antonchuraev.homesearchchecklist.feature.checklist.domain.desk.DeskStarterCategory
import com.antonchuraev.homesearchchecklist.feature.create.domain.model.TemplatesConfig
import kotlinx.serialization.json.Json
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Every onboarding Q1 category must seed an Example from a template that is really bundled
 * (FEATURE_SPEC §9.1). Reads the same `templates.json` `TemplatesRepositoryImpl` serves, straight from
 * the module's resources on disk (host tests run with the module directory as working directory).
 */
class DeskStarterTemplatesTest {

    private val bundled: TemplatesConfig = Json { ignoreUnknownKeys = true; isLenient = true }
        .decodeFromString(File("src/commonMain/composeResources/files/templates.json").readText())

    @Test
    fun everyCategoryResolvesToABundledTemplateWithItems() {
        val byId = bundled.templates.associateBy { it.id }
        DeskStarterCategory.entries.forEach { category ->
            val template = byId[category.templateId]
            assertTrue(template != null, "${category.name} -> '${category.templateId}' is not in templates.json")
            assertTrue(template.items.isNotEmpty(), "${category.templateId} has no items")
        }
    }

    @Test
    fun keysAreUniqueAndRoundTrip() {
        val keys = DeskStarterCategory.entries.map { it.key }
        assertEquals(keys.size, keys.toSet().size, "duplicate category key")
        DeskStarterCategory.entries.forEach { assertEquals(it, DeskStarterCategory.fromKey(it.key)) }
        assertEquals(null, DeskStarterCategory.fromKey("from_a_newer_build"))
    }

    @Test
    fun sixCategoriesAsTheQ1Grid() {
        // DESIGN_SPEC §5.7: Q1 is a 2×3 grid of cards.
        assertEquals(6, DeskStarterCategory.entries.size)
    }
}
