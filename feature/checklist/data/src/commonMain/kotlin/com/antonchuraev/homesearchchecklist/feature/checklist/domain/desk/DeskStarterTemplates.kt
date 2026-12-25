package com.antonchuraev.homesearchchecklist.feature.checklist.domain.desk

/**
 * A bundled template as the Home desk needs it for a virtual Example tile (FEATURE_SPEC §9.1).
 *
 * Bundled templates carry no item ids (`templates.json` items are plain strings), so the desk keys a
 * virtual row by [exampleItemKey] — the template id plus the row index. After materialisation the real
 * list's items are created in the same order by the gallery's "Use" path, so the same index finds the
 * fill item to tick.
 */
data class StarterTemplate(
    val id: String,
    val name: String,
    val icon: String,
    val category: String,
    val items: List<String>,
)

/** Stable key of row [index] of an Example built from template [templateId]. */
fun exampleItemKey(templateId: String, index: Int): String = "$templateId#$index"

/**
 * Read access to the 81 bundled templates for modules that cannot depend on `feature/create`
 * (`feature/home`). Implemented by `TemplatesRepositoryImpl` in `feature/create` over the SAME cached
 * source — there is one template catalog, not a copy.
 */
interface StarterTemplateCatalog {
    /** The template, or null when [id] is not bundled (logged by the caller as a skipped Example). */
    suspend fun getStarterTemplate(id: String): StarterTemplate?
}

/**
 * Creates a real checklist from a bundled template through the SAME path as the template gallery's
 * "Use" (FEATURE_SPEC §9.1): default fill, `NEW_CHECKLIST_SEPARATE_COMPLETED`, `checklist_created` /
 * `template_used`, the activation hand-off and sync. Implemented in `feature/create`; the desk reaches
 * it through this interface because `feature/home` does not depend on `feature/create`.
 *
 * It does NOT check the Free limit — the caller does, through the `UserLimits` gate, BEFORE calling.
 */
interface StarterChecklistCreator {
    /**
     * @return the new checklist id, or null when [templateId] is not bundled (logged by the caller).
     * @throws Exception when the write fails (the caller logs and tells the user).
     */
    suspend fun createFromTemplate(templateId: String): Long?
}

/**
 * The onboarding Q1 categories ("What do you want to keep on top of?", DESIGN_SPEC §5.7, 2×3 cards).
 *
 * [key] is what onboarding writes to `desk_onboarding_picks` and what the desk reads back — persisted,
 * so never rename it. [templateId] is the ONE starter template seeded as a virtual Example for that
 * pick; `DeskStarterTemplatesTest` (feature/create) proves every id exists in `templates.json`.
 */
enum class DeskStarterCategory(val key: String, val templateId: String) {
    StudyExams("study", "exam-prep-checklist"),
    WorkProjects("work", "project-kickoff-checklist"),
    HomeGroceries("home", "weekly-grocery-list"),
    Fitness("fitness", "home-workout-checklist"),
    TravelPacking("travel", "weekend-trip-packing-list"),
    DailyRoutines("routines", "morning-routine-checklist"),
    ;

    companion object {
        /** The category for a stored pick, or null for a key this build does not know (skip it). */
        fun fromKey(key: String): DeskStarterCategory? = entries.firstOrNull { it.key == key }
    }
}
