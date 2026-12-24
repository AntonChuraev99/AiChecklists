package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk

import androidx.compose.runtime.Immutable
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiRecipe

// Desk → phone home screen (Glance) data contract — FEATURE_SPEC §10. The receivers, pin flow,
// configure activity and colours are step 3 (android-platform-expert, composeApp/androidMain).

/**
 * Everything a Glance receiver needs to render one exported desk widget. Stored per
 * `appWidgetId` in the widget's own Glance state (not in `desk_tile`): removing the tile from the
 * desk must NOT kill a widget already on the launcher — the export is a copy of the recipe, not a link
 * to the tile.
 *
 * @property kind / [size] what to draw; [size] is the kind's default, the size its
 *   provider declares and the launcher places it at; the receiver still picks rows
 *   from `LocalSize` (DESIGN_SPEC §5.4 breakpoints).
 * @property binding the list for per-list kinds; a deleted list renders "Removed from Gisti ·
 *   Choose another" and logs a warning.
 * @property sourceTileId the desk tile it was exported from, for analytics only; may point at a
 *   tile that no longer exists.
 * @property recipe what an AI widget shows; the phone widget keeps its own copy.
 */
@Immutable
data class DeskExportSpec(
    val kind: DeskTileKind,
    val size: DeskTileSize,
    val binding: DeskTileBinding,
    val sourceTileId: Long?,
    val recipe: DeskAiRecipe? = null,
)

/** What came back from the platform pin request. */
enum class DeskExportOutcome {
    /** The launcher confirmed (`requestPinAppWidget` success callback) → "On your home screen". */
    Pinned,

    /** The user backed out of the system dialog; no message, no error. */
    Cancelled,

    /** `isRequestPinAppWidgetSupported() == false` → the `export-manual` sheet. */
    Unsupported,

    /** The request threw; logged with `AppLogger.error`, snackbar "Couldn't add it". */
    Failed,
}

/**
 * Which colour role draws a progress TRACK on the launcher. Glance `ColorProviders` has no track role
 * (Step 0 iteration 1), so the rule lives here, once:
 * - dynamic colour (API 31+ and "Match wallpaper" on) → `surfaceVariant` of the dynamic scheme;
 * - static warm fallback → `GistiGlanceColors.track` (`surfaceContainer`, `#EFE9DF`).
 */
enum class DeskGlanceTrackRole { DynamicSurfaceVariant, StaticTrack }
