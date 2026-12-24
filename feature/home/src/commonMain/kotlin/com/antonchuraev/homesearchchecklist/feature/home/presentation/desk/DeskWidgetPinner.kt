package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk

/**
 * Platform port behind `DeskSideEffect.RequestPinWidget(spec)` (FEATURE_SPEC §10): asks the launcher to
 * pin one exported desk widget and reports what happened, so the desk ViewModel can send
 * `DeskIntent.ExportResult(tileId, outcome)`.
 *
 * Bound in Koin as `DeskWidgetPinner`:
 * - common default ([UnsupportedDeskWidgetPinner]) in `appModule` — web and iOS have no launcher widgets;
 * - Android override (`AndroidDeskWidgetPinner`, composeApp androidMain) in `androidAppModule`, which
 *   loads after `appModule`, so the override wins.
 */
interface DeskWidgetPinner {

    /**
     * Whether a pin request can be made at all. `false` → the UI shows the `export-manual` sheet
     * straight away (and hides "Add to home screen" where the spec says so) instead of waiting for
     * [requestPin] to answer [DeskExportOutcome.Unsupported].
     */
    fun isPinSupported(): Boolean

    /**
     * Suspends until the launcher answers:
     * - [DeskExportOutcome.Pinned] — the success callback arrived (the widget is on the home screen and
     *   already carries [spec]);
     * - [DeskExportOutcome.Cancelled] — the system dialog closed without a pin (no message, no error);
     * - [DeskExportOutcome.Unsupported] — this launcher cannot pin from an app;
     * - [DeskExportOutcome.Failed] — the request threw; already logged with `AppLogger.error`.
     *
     * Never throws except for `CancellationException`.
     */
    suspend fun requestPin(spec: DeskExportSpec): DeskExportOutcome

    /** Any widget of ours is on the home screen already, however it got there. */
    suspend fun hasPlacedWidget(): Boolean = false
}

/** Platforms without launcher widgets (web, iOS): every request is [DeskExportOutcome.Unsupported]. */
object UnsupportedDeskWidgetPinner : DeskWidgetPinner {
    override fun isPinSupported(): Boolean = false
    override suspend fun requestPin(spec: DeskExportSpec): DeskExportOutcome = DeskExportOutcome.Unsupported
}
