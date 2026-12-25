package com.antonchuraev.homesearchchecklist.feature.create.data.repository

import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.desk.StarterTemplate
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.desk.StarterTemplateCatalog
import com.antonchuraev.homesearchchecklist.feature.create.domain.model.ChecklistTemplate
import com.antonchuraev.homesearchchecklist.feature.create.domain.model.TemplateCategory
import com.antonchuraev.homesearchchecklist.feature.create.domain.model.TemplatesConfig
import com.antonchuraev.homesearchchecklist.feature.create.domain.repository.TemplatesRepository
import kotlinx.serialization.json.Json

/**
 * Byte source of the bundled templates catalog (`files/templates.json`).
 *
 * A port so this Compose-free module never touches Compose Resources: the Compose module
 * `:feature:create` implements it with `Res.readBytes` and binds it in Koin.
 */
fun interface TemplatesJsonSource {
    /** Raw bytes of `files/templates.json`; throws when the resource cannot be read. */
    suspend fun readTemplatesJson(): ByteArray
}

class TemplatesRepositoryImpl(
    private val logger: AppLogger,
    private val templatesJsonSource: TemplatesJsonSource,
) : TemplatesRepository, StarterTemplateCatalog {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val categoryNames = mapOf(
        "real_estate" to "Real Estate",
        "travel" to "Travel",
        "shopping" to "Shopping",
        "health" to "Health & Wellness",
        "work" to "Work & Productivity",
        "home" to "Home & Garden",
        "events" to "Events & Planning",
        "education" to "Education",
        "fitness" to "Fitness",
        "cooking" to "Cooking",
        "finance" to "Finance",
        // Gallery-origin categories (unified templates library — see data/checklists/*.json)
        "baby" to "Baby & Parenting",
        "business" to "Business & Launch",
        "cleaning" to "Cleaning & Chores",
        "groceries" to "Grocery & Shopping",
        "moving" to "Moving & Home",
        "study" to "Study & Exam",
        "wedding" to "Wedding & Events",
        "other" to "Other"
    )

    private var cachedTemplates: List<ChecklistTemplate>? = null

    override suspend fun getTemplates(): List<ChecklistTemplate> {
        cachedTemplates?.let { return it }

        val bytes = try {
            templatesJsonSource.readTemplatesJson()
        } catch (e: Exception) {
            logger.error(
                "TemplatesRepository",
                "Resource read failed for files/templates.json: ${e::class.simpleName}: ${e.message}"
            )
            return emptyList()
        }

        val templatesJson = bytes.decodeToString()
        logger.debug(
            "TemplatesRepository",
            "Read templates.json: ${bytes.size} bytes, first16='${templatesJson.take(16)}'"
        )

        return try {
            val config = json.decodeFromString<TemplatesConfig>(templatesJson)
            logger.debug("TemplatesRepository", "Loaded ${config.templates.size} templates from bundled JSON")
            config.templates.also { cachedTemplates = it }
        } catch (e: Exception) {
            logger.error(
                "TemplatesRepository",
                "JSON parse failed (${bytes.size} bytes): ${e::class.simpleName}: ${e.message}"
            )
            emptyList()
        }
    }

    override suspend fun getTemplatesByCategory(): List<TemplateCategory> {
        val templates = getTemplates()

        return templates
            .groupBy { it.category }
            .map { (categoryId, categoryTemplates) ->
                TemplateCategory(
                    id = categoryId,
                    name = categoryNames[categoryId] ?: categoryId.replaceFirstChar { it.uppercase() },
                    templates = categoryTemplates
                )
            }
            .sortedBy { it.name }
    }

    override suspend fun getTemplateById(id: String): ChecklistTemplate? {
        return getTemplates().find { it.id == id }
    }

    /** The Home desk's view of the same cached catalog (virtual Example tiles, FEATURE_SPEC §9.1). */
    override suspend fun getStarterTemplate(id: String): StarterTemplate? =
        getTemplateById(id)?.let { template ->
            StarterTemplate(
                id = template.id,
                name = template.name,
                icon = template.icon,
                category = template.category,
                items = template.items,
            )
        }
}
