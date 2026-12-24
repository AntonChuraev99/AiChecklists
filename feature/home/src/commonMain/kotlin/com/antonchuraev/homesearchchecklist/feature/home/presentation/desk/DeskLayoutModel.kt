package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk

import androidx.compose.runtime.Immutable
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiRecipe

// Home Deck layout contract — FEATURE_SPEC §2 (docs/designs/home-desk-2026-11-27/FEATURE_SPEC.md).
// Types only: the packer, the Room entity and the repository land in the IMPLEMENT step.

/**
 * A tile's footprint on the 4-column desk grid (DESIGN_SPEC §1.1). [cols] × [rows] in grid cells.
 *
 * The STORED size is what the user picked; the RENDERED size can differ at large font scales
 * ([DeskDensity]) without the stored one changing, so turning the font back down restores the layout.
 */
enum class DeskTileSize(val cols: Int, val rows: Int) {
    Small(cols = 2, rows = 1),
    Square(cols = 2, rows = 2),
    Wide(cols = 4, rows = 1),
    Large(cols = 4, rows = 2),
}

/** Columns of the desk grid at every window class (Medium/Expanded cap the content at 560dp). */
const val DESK_GRID_COLUMNS: Int = 4

/**
 * The kinds of desk widgets: the standard (free) ones of DESIGN_SPEC §3 ([catalog]) and [AiWidget].
 *
 * Persisted by [name] — renaming a constant orphans stored rows (they are skipped with a warning,
 * FEATURE_SPEC §5.3), so rename only with a migration.
 *
 * @property sizes the legal sizes in the order the gallery and the resize handle offer them.
 * @property defaultSize the size a fresh tile gets, and the size an illegal stored size is coerced to.
 */
enum class DeskTileKind(val sizes: List<DeskTileSize>, val defaultSize: DeskTileSize) {
    Today(listOf(DeskTileSize.Large, DeskTileSize.Wide, DeskTileSize.Square), DeskTileSize.Large),
    /** Wide retired 2026-12-10 (owner: it showed Small's content, only wider) — see [legalSize]. */
    NextReminder(listOf(DeskTileSize.Square, DeskTileSize.Small), DeskTileSize.Square),
    Checklist(listOf(DeskTileSize.Square, DeskTileSize.Large), DeskTileSize.Square),
    Progress(listOf(DeskTileSize.Small, DeskTileSize.Square), DeskTileSize.Small),
    WeekAhead(listOf(DeskTileSize.Wide, DeskTileSize.Large), DeskTileSize.Wide),
    QuickCapture(listOf(DeskTileSize.Wide, DeskTileSize.Square), DeskTileSize.Wide),
    Projects(listOf(DeskTileSize.Small, DeskTileSize.Square, DeskTileSize.Large), DeskTileSize.Small),

    /** Built from the user's words; what it shows is in [DeskPlacement.recipe] (ai-widget FEATURE_SPEC §3). */
    AiWidget(listOf(DeskTileSize.Square, DeskTileSize.Large), DeskTileSize.Square),
    ;

    companion object {
        /** The ready-made widgets of the gallery. An AI widget has no sample to show and is made elsewhere. */
        val catalog: List<DeskTileKind> = entries.filterNot { it == AiWidget }
    }
}

/**
 * The size a stored or requested [size] becomes for this kind: itself when legal; a RETIRED size maps
 * to its nearest successor (Next reminder Wide → Small: the same one-row height, the content it
 * already showed); anything else illegal → [DeskTileKind.defaultSize].
 *
 * Map-on-read: the stored row keeps its old value until the next layout save writes the mapped size
 * back, so an older client reading the synced doc in between still sees a size it knows.
 */
fun DeskTileKind.legalSize(size: DeskTileSize): DeskTileSize =
    if (size in sizes) size else retiredSizeSuccessor(size) ?: defaultSize

/** The size a once-legal, now retired [size] of this kind became; `null` = never legal / not retired. */
fun DeskTileKind.retiredSizeSuccessor(size: DeskTileSize): DeskTileSize? = when {
    this == DeskTileKind.NextReminder && size == DeskTileSize.Wide -> DeskTileSize.Small
    else -> null
}

/**
 * What a tile shows data FROM. Most kinds read global data (Today reads every list); the per-list
 * kinds ([DeskTileKind.Checklist], [DeskTileKind.Progress]) are bound to one list.
 */
sealed interface DeskTileBinding {
    /** Global data: Today, Next reminder, Week ahead, Quick capture, Projects. */
    data object None : DeskTileBinding

    /**
     * One real list. [fillId] `null` = the list's default fill (the common case); a non-null fill is
     * what makes "Shopping Saturday" appear under the progress bar.
     */
    data class Checklist(val checklistId: Long, val fillId: Long? = null) : DeskTileBinding

    /**
     * Arrived through layout sync (FEATURE_SPEC §5.4) bound to a list this device has not pulled
     * yet. Renders as loading; becomes [Checklist] once the cloudId resolves locally, or
     * `SourceGone` when a complete pull still has no such list.
     */
    data class PendingChecklist(val checklistCloudId: String, val fillCloudId: String? = null) : DeskTileBinding

    /**
     * A starter list from an onboarding pick that is NOT a real checklist yet (owner answer 6,
     * FEATURE_SPEC §9.1). Rendered from the bundled template; [templateId] is the
     * `TemplatesRepositoryImpl` id. The first open / tick / add-item turns it into [Checklist].
     * It never counts toward the Free checklist limit while virtual.
     */
    data class Example(val templateId: String) : DeskTileBinding
}

/**
 * One tile on the desk, as stored (Room table `desk_tile`, FEATURE_SPEC §5).
 *
 * @property id stable row id; the key for every edit op, tag and undo.
 * @property order position in the user's list; packing is first-fit in this order.
 * @property briefSlot 0..2 for the Morning brief tiles (they occupy list positions 0–2 and cannot be
 *   moved, only resized), `null` for the user's own tiles.
 * @property recipe only on [DeskTileKind.AiWidget], where `null` = stored by a newer build and not readable here.
 *   Saving a `null` leaves the stored recipe as it is.
 */
@Immutable
data class DeskPlacement(
    val id: Long,
    val kind: DeskTileKind,
    val size: DeskTileSize,
    val order: Int,
    val binding: DeskTileBinding = DeskTileBinding.None,
    val briefSlot: Int? = null,
    val recipe: DeskAiRecipe? = null,
)

/**
 * Font-scale class that changes packing (DESIGN_SPEC §1.2). Window WIDTH never changes packing — the
 * grid is 4 columns at every width — which is what the 2 widths × 2 font scales tests pin.
 */
enum class DeskDensity {
    /** fontScale ≤ 1.15: row unit 88dp, sizes as stored. */
    Regular,

    /** fontScale ≤ 1.30: row unit 104dp, Small → Wide, orphan Square → Large. */
    Large,

    /** fontScale > 1.30: row unit 120dp, Small → Wide, orphan Square → Large, no hint slots. */
    Huge,
    ;

    companion object {
        /** The only place the §1.2 thresholds live. */
        fun of(fontScale: Float): DeskDensity = when {
            fontScale <= 1.15f -> Regular
            fontScale <= 1.30f -> Large
            else -> Huge
        }
    }
}

/** A rectangle of grid cells. [col] 0..3, [row] 0-based from the top of the grid. */
@Immutable
data class DeskCellRect(val col: Int, val row: Int, val cols: Int, val rows: Int)

/**
 * Freed space held after a resize (DESIGN_SPEC §1.3): the packer treats [cells] as occupied until the
 * ViewModel drops the ghost [DESK_GHOST_HOLD_MILLIS] later, then the pack closes up. One at a time —
 * a second resize replaces the ghost (FEATURE_SPEC §3.4).
 */
@Immutable
data class DeskGhost(val tileId: Long, val cells: DeskCellRect)

/** How long freed space stays reserved after a resize before the pack closes up. */
const val DESK_GHOST_HOLD_MILLIS: Long = 2_000L

/** Input of [DeskPacker]. Everything the result depends on, so the function stays pure. */
@Immutable
data class DeskPackInput(
    val placements: List<DeskPlacement>,
    val density: DeskDensity,
    val ghost: DeskGhost? = null,
)

/** One placed tile. [renderSize] differs from the stored size only through [DeskDensity] rules. */
@Immutable
data class DeskPackedTile(
    val placement: DeskPlacement,
    val renderSize: DeskTileSize,
    val cells: DeskCellRect,
)

/**
 * A 2-wide hole no later tile could fill. The UI shows a hint slot over it only while a drag is in
 * progress in edit mode (DESIGN_SPEC R3.1 QA-5) and never at [DeskDensity.Huge].
 */
@Immutable
data class DeskHole(val cells: DeskCellRect)

/** Output of [DeskPacker]. [tiles] are in input order; [rowCount] includes ghost rows. */
@Immutable
data class DeskPackResult(
    val tiles: List<DeskPackedTile>,
    val holes: List<DeskHole>,
    val rowCount: Int,
)

/**
 * THE packing function — one implementation for hand edits, voice ops (v1b) and onboarding seeding
 * (DESIGN_SPEC §1.3, FEATURE_SPEC §3). Pure and deterministic; covered in `commonTest`.
 */
fun interface DeskPacker {
    fun pack(input: DeskPackInput): DeskPackResult
}
