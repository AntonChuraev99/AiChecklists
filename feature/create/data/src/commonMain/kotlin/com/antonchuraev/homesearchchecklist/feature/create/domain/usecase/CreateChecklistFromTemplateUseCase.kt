package com.antonchuraev.homesearchchecklist.feature.create.domain.usecase

import com.antonchuraev.homesearchchecklist.core.common.api.ActivationCoordinator
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsParams
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.ChecklistSource
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.desk.StarterChecklistCreator
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.NEW_CHECKLIST_SEPARATE_COMPLETED
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.create.domain.model.ChecklistTemplate
import com.antonchuraev.homesearchchecklist.feature.create.domain.repository.TemplatesRepository

/**
 * The template gallery's "Use" — one implementation for the preview screen and the Home desk's virtual
 * Examples (FEATURE_SPEC §9.1), so a desk-created list is indistinguishable from a gallery one: same
 * default fill, same `separateCompleted`, same `checklist_created` / `template_used`, same activation
 * hand-off. Lifted out of `TemplatePreviewViewModel.createChecklist` unchanged.
 *
 * The Free limit is NOT checked here (the preview screen never did); callers gate before calling.
 */
class CreateChecklistFromTemplateUseCase(
    private val templatesRepository: TemplatesRepository,
    private val checklistRepository: ChecklistRepository,
    private val analyticsTracker: AnalyticsTracker,
    private val activationCoordinator: ActivationCoordinator = ActivationCoordinator.NoOp,
) : StarterChecklistCreator {

    /** Creates [items] (the template's, possibly edited) under [template]'s name. Returns the new id. */
    suspend operator fun invoke(template: ChecklistTemplate, items: List<String>): Long {
        val checklist = Checklist(
            name = template.name,
            items = items.map { ChecklistItem(text = it, checked = false) },
            separateCompleted = NEW_CHECKLIST_SEPARATE_COMPLETED,
        )
        val checklistId = checklistRepository.addChecklist(checklist)

        analyticsTracker.event(
            AnalyticsEvents.Checklist.CREATED,
            mapOf(
                AnalyticsParams.SOURCE to ChecklistSource.TEMPLATE.wire,
                AnalyticsParams.ITEM_COUNT to checklist.items.size,
            ),
        )
        // Alongside CREATED, never instead of it (see the original note in TemplatePreviewViewModel).
        // review-rules:allow-observed-event — `template_used` is NOT observed by CsatManager.
        analyticsTracker.event(
            AnalyticsEvents.Template.USED,
            mapOf(
                AnalyticsParams.BUNDLED_TEMPLATE_ID to template.id,
                AnalyticsParams.TEMPLATE_CATEGORY to template.category,
                AnalyticsParams.ITEM_COUNT to checklist.items.size,
                AnalyticsParams.WAS_EDITED to (items != template.items),
            ),
        )
        activationCoordinator.onUserChecklistCreated(checklistId)
        return checklistId
    }

    override suspend fun createFromTemplate(templateId: String): Long? {
        val template = templatesRepository.getTemplateById(templateId) ?: return null
        return invoke(template, template.items)
    }
}
