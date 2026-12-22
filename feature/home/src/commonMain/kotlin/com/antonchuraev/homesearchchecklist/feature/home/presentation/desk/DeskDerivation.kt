package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk

import androidx.compose.runtime.Immutable
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.desk.StarterTemplate
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.desk.exampleItemKey
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.CompletedFillItem
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.epochDayOf
import com.antonchuraev.homesearchchecklist.feature.home.presentation.projects.ProjectRow
import com.antonchuraev.homesearchchecklist.feature.home.presentation.projects.toProjectRow
import kotlinx.datetime.TimeZone

// Pure derivation of the desk from its data (FEATURE_SPEC §4). No clock, no I/O: the ViewModel feeds
// the inputs and renders the result, the tests pin it.

/** One live checklist and its default fill (the Inbox pager's source). */
@Immutable
data class DeskListData(val checklist: Checklist, val defaultFill: ChecklistFill?)

/**
 * Everything [buildDeskView] reads.
 *
 * @property completed items done today in ANY list and fill ([completedTasks]).
 * @property boundFills non-default fills a Checklist/Progress tile is bound to, by fill id.
 * @property templates bundled templates behind Example tiles, by template id.
 * @property inboxTitle the system Inbox's localized name (its stored title is frozen in one language).
 */
@Immutable
data class DeskViewInput(
    val placements: List<DeskPlacement>,
    val briefEnabled: Boolean,
    val pullSettled: Boolean,
    val density: DeskDensity,
    val lists: List<DeskListData>,
    val completed: List<DeskTask>,
    val boundFills: Map<Long, ChecklistFill>,
    val templates: Map<String, StarterTemplate>,
    val nowMillis: Long,
    val timeZone: TimeZone,
    val firstTickDone: Boolean,
    val inboxTitle: String,
    val ghost: DeskGhost? = null,
    val materializing: Set<Long> = emptySet(),
    val packer: DeskPacker = FirstFitDeskPacker,
    /** Edit Home: the brief collapses into one locked row, so the user's tiles pack on their own. */
    val editing: Boolean = false,
)

@Immutable
data class DeskView(
    val todayEpochDay: Long,
    val headline: DeskHeadline,
    val pack: DeskPackResult,
    val tiles: Map<Long, DeskTileContent>,
    val isEmpty: Boolean,
)

/** Leaf rows of a fill: folder-mirror rows are not tasks (the Inbox's `toPage` rule). */
fun ChecklistFill.leafItems(checklist: Checklist): List<ChecklistFillItem> {
    val folderIds = checklist.items.filter { it.isFolder }.mapTo(HashSet()) { it.id }
    return items.filterNot { item -> item.templateItemId?.let { it in folderIds } == true }
}

/** Display title of a list: the system Inbox gets its localized name. */
fun Checklist.deskTitle(inboxTitle: String): String = if (isInbox && inboxTitle.isNotBlank()) inboxTitle else name

/** The pending stream (§4.1): pending leaf items of every live list's DEFAULT fill. */
fun pendingTasks(lists: List<DeskListData>, inboxTitle: String): List<DeskTask> = lists.flatMap { data ->
    val fill = data.defaultFill ?: return@flatMap emptyList()
    fill.leafItems(data.checklist).filterNot { it.checked }.map { item ->
        DeskTask(item = item, checklistId = data.checklist.id, listTitle = data.checklist.deskTitle(inboxTitle), fillId = fill.id)
    }
}

/**
 * The items done since [sinceMillis] in any list and fill. [stream] (the completed stream, §4.1) covers every fill,
 * but it is a query of its own: after a tick it lands before or after [lists], and the task was for a moment both
 * open and done, or neither. So a default fill, where [pendingTasks] come from, answers for its done items too; the
 * stream is read only for the other fills. One item, one source.
 */
internal fun completedTasks(lists: List<DeskListData>, stream: List<CompletedFillItem>, sinceMillis: Long, inboxTitle: String): List<DeskTask> {
    val defaultFills = lists.mapNotNullTo(HashSet()) { it.defaultFill?.id }
    val titles = lists.associate { it.checklist.id to it.checklist.deskTitle(inboxTitle) }
    val own = lists.flatMap { data ->
        val fill = data.defaultFill ?: return@flatMap emptyList()
        fill.items.filter { item -> item.checked && item.completedAt.let { it != null && it >= sinceMillis } }
            .map { DeskTask(item = it, checklistId = data.checklist.id, listTitle = titles.getValue(data.checklist.id), fillId = fill.id) }
    }
    val others = stream.filterNot { it.fillId in defaultFills }.mapNotNull { c ->
        titles[c.checklistId]?.let { DeskTask(item = c.item, checklistId = c.checklistId, listTitle = it, fillId = c.fillId) }
    }
    return own + others
}

/**
 * How many Today rows a tile of [renderSize] is sure to draw, excluding the overflow row (§4.1). Never
 * more than it draws: a row counted here is kept off the Next-reminder tile (§4.2). Large draws by its
 * measured height, so it may show more than this; an item handed to the reminder tile is taken out of its rows.
 */
fun todayRowCapacity(renderSize: DeskTileSize): Int = when (renderSize) {
    DeskTileSize.Large -> 2
    DeskTileSize.Square, DeskTileSize.Wide, DeskTileSize.Small -> 1
}

// ─── Next reminder (§4.2) ────────────────────────────────────────────────────

/**
 * Candidate R: a pending item due earlier TODAY and not ticked leads (`missed`, the latest such);
 * otherwise the pending item due earliest at or after now. Earlier days are the Today tile's overdue,
 * not a "next" anything.
 */
fun nextReminderCandidates(pending: List<DeskTask>, nowMillis: Long, timeZone: TimeZone): List<DeskReminder> {
    val today = epochDayOf(nowMillis, timeZone)
    val dated = pending.mapNotNull { t -> t.dueAtMillis?.let { t to it } }
    val missed = dated.filter { (_, due) -> due < nowMillis && epochDayOf(due, timeZone) == today }
        .maxByOrNull { it.second }
    val upcoming = dated.filter { (_, due) -> due >= nowMillis }.sortedBy { it.second }
    return buildList {
        missed?.let { (t, due) -> add(t.toReminder(due, today, timeZone, missed = true)) }
        upcoming.forEach { (t, due) -> add(t.toReminder(due, today, timeZone, missed = false)) }
    }
}

private fun DeskTask.toReminder(due: Long, today: Long, timeZone: TimeZone, missed: Boolean) = DeskReminder(
    task = this,
    dueAtMillis = due,
    repeatRule = item.repeatRule,
    dueToday = epochDayOf(due, timeZone) == today,
    missed = missed,
)

// ─── Morning brief (§4.3) ────────────────────────────────────────────────────

/** One brief tile the ladder picked: kind + binding, at slot index = list position. */
@Immutable
data class DeskBriefPick(val kind: DeskTileKind, val binding: DeskTileBinding = DeskTileBinding.None)

/** A local "brief day": the day starts at 04:00, so a 01:00 open still belongs to yesterday's brief. */
fun deskBriefDay(nowMillis: Long, timeZone: TimeZone): Long =
    epochDayOf(nowMillis - BRIEF_DAY_START_HOUR * 3_600_000L, timeZone)

const val BRIEF_DAY_START_HOUR: Int = 4

/**
 * Slot 0 is Today; slots 1–2 take the first two rungs that hit, without duplicates:
 * 1. a reminder within 24 h → Next reminder;
 * 2. carry-over — skipped (overdue already leads the Today tile, owner decision 3);
 * 3. a fill in progress (0 < done < total, latest `updatedAt`, not the Inbox) → Progress bound to it;
 * 4. onboarding picks → Example tiles (seeded as user tiles in this build, so not repeated here);
 * 5. the Next-reminder empty state, at most once.
 */
fun composeBrief(lists: List<DeskListData>, pending: List<DeskTask>, nowMillis: Long): List<DeskBriefPick> {
    val picks = mutableListOf(DeskBriefPick(DeskTileKind.Today))
    val within24h = pending.any { t -> t.dueAtMillis?.let { it >= nowMillis && it - nowMillis <= DAY_MILLIS } == true }
    if (within24h) picks += DeskBriefPick(DeskTileKind.NextReminder)
    val inProgress = lists.asSequence()
        .filterNot { it.checklist.isInbox }
        .mapNotNull { data -> data.defaultFill?.let { fill -> data to fill } }
        .filter { (data, fill) ->
            val leaves = fill.leafItems(data.checklist)
            val done = leaves.count { it.checked }
            done in 1 until leaves.size
        }
        .maxByOrNull { (_, fill) -> fill.updatedAt }
    if (inProgress != null && picks.size < BRIEF_SLOTS) {
        picks += DeskBriefPick(DeskTileKind.Progress, DeskTileBinding.Checklist(inProgress.first.checklist.id))
    }
    if (picks.size < BRIEF_SLOTS && picks.none { it.kind == DeskTileKind.NextReminder }) {
        picks += DeskBriefPick(DeskTileKind.NextReminder)
    }
    return picks.take(BRIEF_SLOTS)
}

/**
 * Rewrites the brief slot rows in place (§4.3): slot i takes pick i, keeping its row id and — when the
 * kind is unchanged — its stored size; extra slot rows go, missing ones are added with id 0.
 */
fun applyBrief(placements: List<DeskPlacement>, picks: List<DeskBriefPick>): List<DeskPlacement> {
    val oldBySlot = placements.filter { it.briefSlot != null }.associateBy { it.briefSlot!! }
    val brief = picks.mapIndexed { slot, pick ->
        val old = oldBySlot[slot]
        DeskPlacement(
            id = old?.id ?: 0L,
            kind = pick.kind,
            size = if (old != null && old.kind == pick.kind) old.size else pick.kind.defaultSize,
            order = slot,
            binding = pick.binding,
            briefSlot = slot,
        )
    }
    return normalizeOrder(brief + placements.filter { it.briefSlot == null })
}

// ─── Seed (§9) ───────────────────────────────────────────────────────────────

/**
 * The first layout of a device with no desk: the brief, then (no onboarding picks) Quick capture Wide
 * + Projects Small + Week ahead Wide; with picks, one Example per pick before Quick capture.
 */
fun seedLayout(brief: List<DeskBriefPick>, exampleTemplateIds: List<String> = emptyList()): List<DeskPlacement> {
    val briefTiles = applyBrief(emptyList(), brief)
    val own = buildList {
        exampleTemplateIds.forEach { add(DeskTileKind.Checklist to DeskTileBinding.Example(it)) }
        add(DeskTileKind.QuickCapture to DeskTileBinding.None)
        if (exampleTemplateIds.isEmpty()) {
            add(DeskTileKind.Projects to DeskTileBinding.None)
            add(DeskTileKind.WeekAhead to DeskTileBinding.None)
        }
    }.mapIndexed { i, (kind, binding) ->
        DeskPlacement(id = 0L, kind = kind, size = kind.defaultSize, order = BRIEF_SLOTS + i, binding = binding)
    }
    return normalizeOrder(briefTiles + own)
}

// ─── Edit ops (§7) ───────────────────────────────────────────────────────────

/** Brief rows first (by slot), then the user's tiles (by order); `order` rewritten to the list index. */
fun normalizeOrder(placements: List<DeskPlacement>): List<DeskPlacement> =
    placements.sortedWith(compareBy({ if (it.briefSlot != null) 0 else 1 }, { it.briefSlot ?: 0 }, { it.order }))
        .mapIndexed { i, p -> p.copy(order = i) }

fun addTile(placements: List<DeskPlacement>, kind: DeskTileKind, size: DeskTileSize, binding: DeskTileBinding): List<DeskPlacement> {
    val legal = kind.legalSize(size)
    val next = (placements.maxOfOrNull { it.order } ?: -1) + 1
    return normalizeOrder(placements + DeskPlacement(id = 0L, kind = kind, size = legal, order = next, binding = binding))
}

fun removeTile(placements: List<DeskPlacement>, tileId: Long): List<DeskPlacement> =
    normalizeOrder(placements.filterNot { it.id == tileId })

fun resizeTile(placements: List<DeskPlacement>, tileId: Long, size: DeskTileSize): List<DeskPlacement> =
    placements.map { if (it.id == tileId && size in it.kind.sizes) it.copy(size = size) else it }

/**
 * Moves a user tile to the position the tile with `order == toOrder` holds now; brief tiles never
 * move and are never a target (§4.3).
 */
fun moveTile(placements: List<DeskPlacement>, tileId: Long, toOrder: Int): List<DeskPlacement> {
    val ordered = normalizeOrder(placements)
    val moving = ordered.firstOrNull { it.id == tileId && it.briefSlot == null } ?: return ordered
    val users = ordered.filter { it.briefSlot == null }.toMutableList()
    val targetIndex = users.indexOfFirst { it.order == toOrder }.let { if (it < 0) users.lastIndex else it }
    users.remove(moving)
    users.add(targetIndex.coerceIn(0, users.size), moving)
    return normalizeOrder(ordered.filter { it.briefSlot != null } + users.mapIndexed { i, p -> p.copy(order = BRIEF_SLOTS + i) })
}

/**
 * The cells a shrinking resize frees, held as the ghost for [DESK_GHOST_HOLD_MILLIS] (§3.4). Growing
 * frees nothing → null. When both dimensions shrink the freed area is an L; the ghost holds its
 * bottom strip (the larger part), and the pack may close the small corner at once.
 */
fun freedCells(old: DeskCellRect, newSize: DeskTileSize): DeskCellRect? = when {
    newSize.rows < old.rows -> DeskCellRect(old.col, old.row + newSize.rows, old.cols, old.rows - newSize.rows)
    newSize.cols < old.cols -> DeskCellRect(old.col + newSize.cols, old.row, old.cols - newSize.cols, old.rows)
    else -> null
}

// ─── The whole desk ──────────────────────────────────────────────────────────

/**
 * Builds the headline, the pack and every tile's content (FEATURE_SPEC §4, §8 partial states).
 *
 * Next reminder de-dup (§4.2), applied only when a Next-reminder tile is visible. Rule: an item is
 * shown ONCE on Home, and Today never goes empty while it has work (emulator pass 2026-11-29):
 * - R (the next reminder) is not one of the hero's rows → the tile shows R;
 * - R is a hero row, due today, and Today has another candidate → the tile owns R; Today skips it;
 * - otherwise (R is the hero's only candidate, or R is a Tomorrow-hero row) → Today keeps R and the
 *   tile shows the next reminder that is not a hero row, or collapses.
 * Whatever the tile shows is never counted again in Today's "N more".
 *
 * The brief's own Today is sized by its content at rest: stored Large with exactly one row to show
 * renders Wide (see [briefTodayFitsWide]). User tiles and edit mode are never resized.
 */
fun buildDeskView(input: DeskViewInput): DeskView {
    val view = buildDeskViewAsStored(input)
    if (input.editing) return view
    val stored = input.placements.firstOrNull {
        it.briefSlot != null && it.kind == DeskTileKind.Today && it.size == DeskTileSize.Large
    } ?: return view
    val today = (view.tiles[stored.id] as? DeskTileContent.Ready)?.data as? DeskTileData.Today ?: return view
    if (!briefTodayFitsWide(today)) return view
    val fitted = buildDeskViewAsStored(
        input.copy(placements = input.placements.map { if (it === stored) it.copy(size = DeskTileSize.Wide) else it }),
    )
    return fitted.copy(pack = fitted.pack.withStoredPlacement(stored))
}

/**
 * The brief's Today, stored Large, renders Wide when it has exactly ONE row and nothing else to fill
 * the second grid row (owner's device, 375dp × 1.3: ~83dp empty band between the row and "Add for
 * today" — the §3 fill rule allows ≤ 24dp). The brief already rearranges itself; this resizes it by
 * what it holds, live: a second task or the first-run hint (which Wide's 88dp would drop) bring Large
 * back. No rows keeps Large — its empty body is drawn to fill the tile.
 *
 * The recently-done row does NOT size the tile: both renders treat it as optional (Large only puts it
 * in a free row, Wide has none for it), and it appears on a tick in ANY list and expires an hour later.
 * Sizing by it reflowed the whole desk one grid row on a tick in a Checklist tile (emulator QA
 * 2026-12-10) and back again an hour later.
 */
fun briefTodayFitsWide(today: DeskTileData.Today): Boolean =
    today.candidateRows.size == 1 &&
        today.overflowCount == 0 &&
        !today.showFirstRunHint

/**
 * The pack keeps the STORED placement on the content-sized tile: the tile menu, a11y resize and the
 * ViewModel's resize guard compare against the stored size, only [DeskPackedTile.renderSize] is Wide.
 */
fun DeskPackResult.withStoredPlacement(stored: DeskPlacement): DeskPackResult = copy(
    tiles = tiles.map { if (it.placement.id == stored.id && it.placement.briefSlot == stored.briefSlot) it.copy(placement = stored) else it },
)

private fun buildDeskViewAsStored(input: DeskViewInput): DeskView {
    val tz = input.timeZone
    val now = input.nowMillis
    val todayEpochDay = epochDayOf(now, tz)
    val visible = input.placements.filter { input.briefEnabled || it.briefSlot == null }
    val pending = pendingTasks(input.lists, input.inboxTitle)
    val buckets = deskDayBuckets(pending, now, tz)
    val candidates = nextReminderCandidates(pending, now, tz)
    val hasReminderTile = visible.any { it.kind == DeskTileKind.NextReminder }

    fun summary(capacity: Int, owned: DeskTaskKey?) = deskTodaySummary(
        today = buckets.today,
        tomorrow = buckets.tomorrow,
        nowMillis = now,
        timeZone = tz,
        visibleRows = capacity,
        overdue = buckets.overdue,
        completedToday = input.completed,
        ownedByReminder = owned,
    )

    // First pass: render sizes (the Today capacity depends on them, not on positions).
    val firstPack = packDesk(visible, input)
    val renderById = firstPack.tiles.associate { it.placement.id to it.renderSize }
    val firstToday = visible.firstOrNull { it.kind == DeskTileKind.Today }
    val capacity = firstToday?.let { todayRowCapacity(renderById[it.id] ?: it.size) } ?: 0
    val probe = summary(capacity, owned = null)

    val heroCandidates: Set<DeskTaskKey> = if (probe.heroDay == DeskHeroDay.Today) {
        (buckets.overdue + buckets.today).filterNot { it.item.checked }.mapTo(HashSet()) { it.key }
    } else {
        buckets.tomorrow.filterNot { it.item.checked }.mapTo(HashSet()) { it.key }
    }
    val shownKeys = probe.rows.mapTo(HashSet()) { it.key }
    val first = candidates.firstOrNull()
    val reminder: DeskReminder? = when {
        first == null -> null
        !hasReminderTile -> first
        first.task.key !in shownKeys -> first
        first.dueToday && heroCandidates.any { it != first.task.key } -> first
        else -> candidates.firstOrNull { it.task.key !in shownKeys }
    }
    val owned = reminder?.task?.key?.takeIf { hasReminderTile && it in heroCandidates }
    val todayFor: (Int) -> DeskTodaySummary = { cap -> summary(cap, owned) }
    val headlineSummary = todayFor(capacity)

    val collapse = hasReminderTile && first != null && reminder == null
    val pack = if (collapse) packDesk(visible.filterNot { it.kind == DeskTileKind.NextReminder }, input) else firstPack

    // The R5 "Tomorrow" row skips what the Next-reminder tile shows (one item on Home once); with no
    // such tile, or a collapsed one (`reminder == null`), nothing is shown elsewhere.
    val onReminderTile = reminder?.task?.key?.takeIf { hasReminderTile }
    val ladder = TodayLadder(
        doneToday = doneTodayRows(input.completed, now),
        tomorrowNext = { heroDay -> tomorrowNextTask(heroDay, buckets.tomorrow, onReminderTile) },
    )

    val listsById = input.lists.associateBy { it.checklist.id }
    val tiles = pack.tiles.associate { packed ->
        val p = packed.placement
        p.id to tileContent(p, packed.renderSize, input, listsById, pending, reminder, todayFor, ladder)
    }
    return DeskView(
        todayEpochDay = todayEpochDay,
        headline = headlineSummary.headline,
        pack = pack,
        tiles = tiles,
        isEmpty = pack.tiles.isEmpty(),
    )
}

/**
 * At rest: one pack, brief first. In edit mode the brief collapses into one locked row above the
 * grid (DESIGN_SPEC §5.2), so the user's tiles are packed ON THEIR OWN and placed under the brief's
 * rows — packed together, a Small would fill the hole beside a brief tile and show up in the right
 * column with an empty cell on its left (emulator frame 04a). The ghost belongs to the user grid.
 *
 * Only the POSITIONS are separate: every tile keeps the size the resting desk renders it at. The density
 * rules read the whole visible list, so a user's Square paired with the brief's Square stays a Square
 * here too (emulator QA 2026-12-21); its free half of the row is a hole, as at Regular.
 */
private fun packDesk(placements: List<DeskPlacement>, input: DeskViewInput): DeskPackResult {
    if (!input.editing) return input.packer.pack(DeskPackInput(placements, input.density, input.ghost))
    val sizeOf = input.packer.pack(DeskPackInput(placements, input.density)).tiles.associate { it.placement to it.renderSize }
    // Regular draws sizes as given, so the ones already settled above are not promoted a second time.
    fun packSettled(part: List<DeskPlacement>, ghost: DeskGhost? = null): DeskPackResult {
        val stored = part.associateBy { it.copy(size = sizeOf.getValue(it)) }
        val packed = input.packer.pack(DeskPackInput(stored.keys.toList(), DeskDensity.Regular, ghost))
        return packed.copy(tiles = packed.tiles.map { it.copy(placement = stored.getValue(it.placement)) })
    }
    val brief = packSettled(placements.filter { it.briefSlot != null })
    val offset = brief.rowCount
    val ghost = input.ghost?.let { g -> g.copy(cells = g.cells.copy(row = g.cells.row - offset)) }?.takeIf { it.cells.row >= 0 }
    val users = packSettled(placements.filter { it.briefSlot == null }, ghost)
    fun DeskCellRect.down() = copy(row = row + offset)
    return DeskPackResult(
        tiles = brief.tiles + users.tiles.map { it.copy(cells = it.cells.down()) },
        // The user grid's holes only: the brief is drawn as one locked row in edit mode, so the free
        // cells beside its tiles do not exist on screen — offered as drop slots, they were drawn over
        // the brief row (owner's device).
        holes = users.holes.map { DeskHole(it.cells.down()) },
        rowCount = offset + users.rowCount,
    )
}

private fun tileContent(
    p: DeskPlacement,
    renderSize: DeskTileSize,
    input: DeskViewInput,
    listsById: Map<Long, DeskListData>,
    pending: List<DeskTask>,
    reminder: DeskReminder?,
    summary: (Int) -> DeskTodaySummary,
    ladder: TodayLadder,
): DeskTileContent = when (p.kind) {
    DeskTileKind.Today -> {
        val s = summary(todayRowCapacity(renderSize))
        // The same candidates without a capacity: the UI fills the measured height from these.
        val all = summary(Int.MAX_VALUE)
        DeskTileContent.Ready(
            DeskTileData.Today(
                heroDay = s.heroDay,
                done = s.done,
                total = s.total,
                rows = s.rows.mapIndexed { i, task -> DeskTodayRow(task, overdue = i < s.overdueRowCount) },
                overflowCount = s.overflowCount,
                recentlyDone = s.recentlyDone,
                // "Tick the circle" only when there IS a circle to tick (emulator frame 03).
                showFirstRunHint = !input.firstTickDone && s.rows.isNotEmpty(),
                overdueCount = s.overdueCount,
                candidateRows = all.rows.mapIndexed { i, task -> DeskTodayRow(task, overdue = i < all.overdueRowCount) },
                doneToday = ladder.doneToday,
                tomorrowNext = ladder.tomorrowNext(s.heroDay),
                dayMarks = s.dayMarks,
                leftCount = s.leftCount,
                tomorrowMarks = s.tomorrowMarks,
            ),
        )
    }
    DeskTileKind.NextReminder -> DeskTileContent.Ready(DeskTileData.NextReminder(reminder))
    DeskTileKind.Checklist, DeskTileKind.Progress -> listTileContent(p, input, listsById)
    DeskTileKind.WeekAhead -> DeskTileContent.Ready(weekAheadTile(pending, input.nowMillis, input.timeZone))
    DeskTileKind.QuickCapture -> DeskTileContent.Ready(DeskTileData.QuickCapture)
    DeskTileKind.Projects -> {
        val projects = input.lists.filterNot { it.checklist.isInbox }
        val ranked = rankProjects(projects)
        DeskTileContent.Ready(
            DeskTileData.Projects(
                projectCount = projects.size,
                top = ranked.take(PROJECTS_TOP),
                openTotal = ranked.sumOf { it.openCount },
                completedCount = ranked.count { it.isComplete },
            ),
        )
    }
}

/**
 * The Projects tile's order: the project with the most open items leads (DESIGN_SPEC §3.7 "top
 * project … 7 open"), ties go to the most recently touched (default fill, else the checklist), and
 * projects with nothing open come last. Repository order put two empty projects in front and hid the
 * one with 5 open behind "2 more projects" (QA 2026-12-10 frame 60). Stable for full ties.
 */
private fun rankProjects(projects: List<DeskListData>): List<DeskProjectSummary> = projects
    .map { data ->
        // The Projects screen's counting rule, so the tile and that screen agree on every project.
        val row = toProjectRow(data.checklist, data.defaultFill)
        val touched = maxOf(data.defaultFill?.updatedAt ?: 0L, data.checklist.updatedAt)
        Triple(data, row, touched)
    }
    .sortedWith(compareByDescending<Triple<DeskListData, ProjectRow, Long>> { it.second.openCount }.thenByDescending { it.third })
    .map { (data, row, _) ->
        DeskProjectSummary(checklistId = data.checklist.id, name = data.checklist.name, openCount = row.openCount, total = row.totalCount)
    }

/** The R5 Today ladder fillers under the pending rows (DESIGN_SPEC R5 rule 2, steps 2–3). */
private class TodayLadder(val doneToday: List<DeskTask>, val tomorrowNext: (DeskHeroDay) -> DeskTask?)

private fun listTileContent(
    p: DeskPlacement,
    input: DeskViewInput,
    listsById: Map<Long, DeskListData>,
): DeskTileContent = when (val b = p.binding) {
    is DeskTileBinding.PendingChecklist ->
        if (input.pullSettled) DeskTileContent.SourceGone(null) else DeskTileContent.Loading
    is DeskTileBinding.Example -> {
        val template = input.templates[b.templateId]
        when {
            template == null -> DeskTileContent.Loading
            // A Progress tile has nothing to show for a list that does not exist yet ("Choose list").
            p.kind == DeskTileKind.Progress -> DeskTileContent.SourceGone(template.name)
            else -> DeskTileContent.Ready(
                DeskTileData.Checklist(
                    checklistId = null,
                    title = template.name,
                    fillName = null,
                    done = 0,
                    total = template.items.size,
                    uncheckedRows = template.items.mapIndexed { i, text ->
                        ChecklistFillItem(text = text, checked = false, templateItemId = exampleItemKey(template.id, i))
                    },
                    isExample = true,
                    materializing = p.id in input.materializing,
                ),
            )
        }
    }
    is DeskTileBinding.Checklist -> {
        val data = listsById[b.checklistId]
        val fill = when {
            data == null -> null
            b.fillId == null -> data.defaultFill
            else -> input.boundFills[b.fillId] ?: data.defaultFill?.takeIf { it.id == b.fillId }
        }
        if (data == null || fill == null) {
            DeskTileContent.SourceGone(data?.checklist?.deskTitle(input.inboxTitle))
        } else {
            val leaves = fill.leafItems(data.checklist)
            val title = data.checklist.deskTitle(input.inboxTitle)
            val fillName = fill.name.takeIf { !fill.isDefault }
            val done = leaves.count { it.checked }
            val today = epochDayOf(input.nowMillis, input.timeZone)
            val unchecked = overdueFirst(leaves.filterNot { it.checked }, today, input.timeZone)
            if (p.kind == DeskTileKind.Progress) {
                DeskTileContent.Ready(
                    DeskTileData.Progress(data.checklist.id, title, fillName, done, leaves.size, nextItem = unchecked.firstOrNull(), fillId = fill.id),
                )
            } else {
                DeskTileContent.Ready(
                    DeskTileData.Checklist(
                        checklistId = data.checklist.id,
                        title = title,
                        fillName = fillName,
                        done = done,
                        total = leaves.size,
                        uncheckedRows = unchecked,
                        isExample = false,
                        fillId = fill.id,
                        overdueCount = unchecked.count { it.isDeskOverdue(today, input.timeZone) },
                        doneRows = doneLeafRows(leaves),
                    ),
                )
            }
        }
    }
    DeskTileBinding.None -> DeskTileContent.SourceGone(null)
}

/**
 * The Checklist tile's struck rows: [leaves] (folder mirrors already excluded, the `done` count's set)
 * that are checked — latest `completedAt` first, then those without a stamp in list order — at most
 * [DESK_DONE_TODAY_CAP].
 */
fun doneLeafRows(leaves: List<ChecklistFillItem>): List<ChecklistFillItem> {
    val done = leaves.filter { it.checked }
    val (stamped, legacy) = done.partition { it.completedAt != null }
    return (stamped.sortedByDescending { it.completedAt } + legacy).take(DESK_DONE_TODAY_CAP)
}

/** A list tile's unchecked rows with the overdue ones first; otherwise the list's own order (stable). */
private fun overdueFirst(unchecked: List<ChecklistFillItem>, today: Long, timeZone: TimeZone): List<ChecklistFillItem> =
    unchecked.sortedBy { if (it.isDeskOverdue(today, timeZone)) 0 else 1 }

/** Seven days from today; dots = pending dated items per day, capped at 3 at the source (§4.4). */
fun weekAhead(pending: List<DeskTask>, nowMillis: Long, timeZone: TimeZone): List<DeskWeekDay> =
    weekAheadTile(pending, nowMillis, timeZone).days

/**
 * The Week ahead tile (§4.4 + owner decision 2026-12-10): the 7-day dot strip and, under it on Large,
 * the agenda — the week's pending dated items in due order.
 *
 * Dots and agenda come from ONE window list, so they cannot disagree: a day's dot count is
 * `min(WEEK_DOTS_CAP, that day's items in the window)`, and the agenda is the first
 * [WEEK_AGENDA_CAP] items of the same list. The window is local days `today .. today + 6`; an item due
 * earlier TODAY that has passed is still in (it is on today's dot too — the Today tile's rule), an
 * item from an earlier day is overdue and belongs to the Today tile, not here. Checked items never
 * appear: the input is the pending stream.
 *
 * Not de-duplicated against Today / Next reminder (§4.2 is a rule between those two tiles): the week
 * is a separate view of the same days, and its dots already count today's items.
 */
fun weekAheadTile(pending: List<DeskTask>, nowMillis: Long, timeZone: TimeZone): DeskTileData.WeekAhead {
    val today = epochDayOf(nowMillis, timeZone)
    val window = pending
        .mapNotNull { t ->
            val due = t.dueAtMillis ?: return@mapNotNull null
            val day = epochDayOf(due, timeZone)
            if (day in today until today + WEEK_DAYS && !t.item.checked) DeskWeekAgendaRow(t, day, due) else null
        }
        // Stable: equal instants keep the pending stream's order (list order, then item order).
        .sortedBy { it.dueAtMillis }
    // Each dot carries its item's list (R5 Week: dots in list colours), in due order, from the same window.
    val perDay = window.groupBy({ it.epochDay }, { it.task.checklistId })
    val days = (0 until WEEK_DAYS).map { offset ->
        val day = today + offset
        val all = perDay[day].orEmpty()
        val listIds = all.take(WEEK_DOTS_CAP)
        DeskWeekDay(epochDay = day, isToday = offset == 0, dots = listIds.size, dotListIds = listIds, count = all.size)
    }
    val agenda = window.take(WEEK_AGENDA_CAP)
    val beyond = pending
        .filterNot { it.item.checked }
        .mapNotNull { t -> t.dueAtMillis?.let { epochDayOf(it, timeZone) } }
        .filter { it >= today + WEEK_DAYS }
        .minOrNull()
    return DeskTileData.WeekAhead(
        days = days,
        agenda = agenda,
        agendaOverflowCount = window.size - agenda.size,
        nextBeyondWeekEpochDay = beyond,
    )
}

private const val BRIEF_SLOTS = 3
private const val PROJECTS_TOP = 6
private const val WEEK_DOTS_CAP = 3
private const val WEEK_DAYS = 7

/** Most agenda rows the data carries; the Large tile shows what fits (`DeskFitRows`) and counts the rest. */
const val WEEK_AGENDA_CAP: Int = 6
private const val DAY_MILLIS = 24L * 60L * 60L * 1000L
