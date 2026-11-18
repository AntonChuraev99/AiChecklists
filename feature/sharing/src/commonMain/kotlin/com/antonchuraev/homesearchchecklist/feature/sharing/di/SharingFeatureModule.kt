package com.antonchuraev.homesearchchecklist.feature.sharing.di

import com.antonchuraev.homesearchchecklist.feature.sharing.presentation.ShareViewModel
import com.antonchuraev.homesearchchecklist.feature.sharing.presentation.pdf.PdfGenerator
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

// ChecklistFormatter (the text export) lives in :feature:checklist:data and is bound in
// checklistFeatureModule, so the shared data library can format a checklist without this UI module.
val sharingFeatureModule = module {
    // PDF Generator
    single { PdfGenerator() }

    // ViewModel with checklistId parameter
    viewModel { (checklistId: Long) ->
        ShareViewModel(
            checklistId = checklistId,
            repository = get(),
            navigator = get(),
            formatter = get(),
            pdfGenerator = get(),
            analyticsTracker = get()
        )
    }
}
