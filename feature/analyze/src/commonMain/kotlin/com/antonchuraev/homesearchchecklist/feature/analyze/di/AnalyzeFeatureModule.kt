package com.antonchuraev.homesearchchecklist.feature.analyze.di

import com.antonchuraev.homesearchchecklist.core.common.api.AnalyzeEntryArgs
import com.antonchuraev.homesearchchecklist.feature.analyze.presentation.AnalyzeViewModel
import com.antonchuraev.homesearchchecklist.feature.analyze.presentation.preview.AnalyzeResultPreviewViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/**
 * UI bindings of the analyze feature. The data bindings live in [analyzeDataModule]
 * (`:feature:analyze:data`); it is included here so this module stays self-contained, and Koin
 * loads a module included from several places once.
 */
val analyzeFeatureModule = module {
    includes(analyzeDataModule)

    // ViewModel with optional checklistId, fillDefault, initialText, autoAnalyze parameters, plus
    // the v2 entry-point pair (which material the door chose, and which door it was).
    //
    // Koin's destructured `parametersOf` is POSITIONAL and untyped at the call site — the two new
    // values go LAST so every existing 4-arg call keeps its meaning. Adding them anywhere else
    // would silently shift `initialText` into `autoAnalyze` at runtime, with no compiler warning.
    viewModel { (
        checklistId: Long?,
        fillDefault: Boolean,
        initialText: String?,
        autoAnalyze: Boolean,
        entryArgs: AnalyzeEntryArgs,
    ) ->
        AnalyzeViewModel(
            checklistId = checklistId,
            fillDefault = fillDefault,
            initialText = initialText,
            autoAnalyze = autoAnalyze,
            initialInputKind = entryArgs.inputKind,
            entrySource = entryArgs.source,
            analyzeRepository = get(),
            checklistRepository = get(),
            appNavigator = get(),
            userDataRepository = get(),
            getSubscriptionStatusUseCase = get(),
            analyticsTracker = get(),
            activationCoordinator = get(),
            aiModelExperimentTracker = get(),
        )
    }

    // AnalyzeResultPreviewViewModel
    viewModel {
        AnalyzeResultPreviewViewModel(
            appNavigator = get(),
            checklistRepository = get(),
            analyticsTracker = get(),
            activationCoordinator = get()
        )
    }
}
