# FEATURE_SPEC — Home Deck v1 (standard widgets)

- **Mode:** SPEC (epic step 1). Behaviour only; pixels are `DESIGN_SPEC.md`, colours of the launcher are `GRAPHICS_SPEC.md` + `GistiGlanceColors`.
- **Date:** 2026-11-29. Branch `worktree-home-widgets-concepts`.
- **Scope v1:** the desk (Home), the seven standard tiles, edit mode, gallery + presets, onboarding Q1/Q2 seeding with virtual examples, export to the launcher (Glance), the list ⇄ Home switch, `completedAt`, **layout sync across devices and the web**.
- **Voice live edit** ("Change by voice") is outside the v1 core but ships before release, as epic **step 5** in this branch — after step 4, before the merge (owner answer 7). Until then every voice entry is hidden (`voiceEditAvailable = false`).
- **Out of v1:** AI widgets (§4 of the design), `core/genui`, the generator.
- **Revision 2 (2026-11-29):** owner answers 5–9 to the first OPEN_QUESTIONS are built in (`docs/active/home-deck-implementation-2026-11-29.md`).
- **Contract files** (`feature/home/src/commonMain/.../presentation/desk/`):
  - `DeskLayoutModel.kt` — sizes, kinds, placements, density, packing I/O, `DeskPacker`;
  - `DeskScreenContract.kt` — `HomeView`, `DeskScreenState`, tile data, `DeskIntent`, `DeskSideEffect`;
  - `DeskExportContract.kt` — Glance export data, pin outcome, the `track` rule;
  - `DeskTodaySummary.kt` (Step 0) — unchanged in this step; its required changes are in §4.1.
  - `feature/checklist/.../data/sync/DeskSyncData.kt` — the synced desk document (§5.4), the contract for the Android and wasmJs data sources.

## 0. Owner decisions applied (not reopened)

| # | Decision | Where it lands |
|---|---|---|
| 1 | `completedAt` on the item, set on check, cleared on uncheck; struck row for 1 h; legacy = done long ago | §11, §4.1 |
| 2 | Evening = **20:00**, only when nothing is left today and tomorrow has ≥ 1 undone; one constant for headline, hero, onboarding Q2 chip | §4.1 |
| 3 | Overdue in Today, first, `error`, meta = original date; outside `done`/`total`, inside the headline count | §4.1 |
| 4 | Medium/Expanded: edit bar pinned to the bottom of the 560dp content column, over the scroll | §8 (edit mode), step 2 |
| — | "%d more tomorrow" own string; desk bottom padding = own 16dp only | §4.1, step 2 |
| 5 | "Done today" = every item whose `completedAt` is today, in any list; checking keeps clearing the reminder | §4.1 |
| 6 | Onboarding examples stay virtual until first touch (open or add an item); never use a Free slot while virtual | §9.1 |
| 7 | Voice out of the v1 core, ships before release as step 5; button hidden until then; approach decided at step 5 | §14 step 5 |
| 8 | **The desk layout syncs across devices and the web through the Google account, in v1** | §5.4 |
| 9 | One shared "add a widget" offer per install: the existing promo and the desk offer share one flag; "Add to home screen" stays in the menu | §10.1 |

## 1. Findings that change the plan

1. **`completedAt` needs no Room schema migration and no new Firestore key.** `ChecklistFillItem` lives in the fill's `itemsJson` TEXT column, and every sync path carries `itemsJson` as one opaque string: Android `FillSyncData.toMap()` / `Map.toChecklistSyncData()` (`AndroidFirestoreSyncDataSource.kt:213-265`), wasmJs through `ChecklistSyncData.serializer()` (`WasmFirestoreSyncDataSource.kt:156,176`), the MCP server through `parseFillItems` / `encodeFillItems`. The decision's intent (persisted, synced on every platform) is met by a model field plus an encoder update on the TS side. Both Android map paths still get a regression test (§11.4) — the trap from project memory applies to row fields, and this test proves the field is not one.
2. **Ticking an item clears its due date today.** Inbox (`InboxViewModel.kt:1249-1252`) and detail (`ChecklistDetailViewModel.kt:1040-1042`) both call `withReminderCleared()` on check. So a checked item is never "due today", and Step 0's `done`/`total` (counted from the today bucket) read 0 done in production; its tests use checked items that still carry a date, which the app never produces. `completedAt` is what makes "3 of 7 done" computable; the counting rule is owner answer 5 (§4.1).
3. **The persona contradicts the literal de-dup sentence.** §3.1 says "if Today lists it, Next reminder shows the next other reminder", but `desk-active` shows the 10:30 dentist reminder in Next reminder and omits it from Today's rows, while `desk-new` keeps the own item in the hero and collapses Next reminder. The rule in §4.2 reproduces both frames.
4. **A widget promo already exists**, and it fires after the user's **second** checklist, not the first (`App.kt:3097-3110`, `WIDGET_PROMO_MIN_CHECKLISTS = 2`). It is gated by the device-global DataStore boolean `widget_promo_shown` (`WIDGET_PROMO_SHOWN_KEY`, `App.kt:3239`, written through `AppDatastore`). Owner answer 9: the desk offer shares that flag (§10.1).
5. **Onboarding cannot see `feature/home`** (`feature/onboarding/build.gradle.kts` has no such dependency). The evening constant and the seed hand-off therefore sit below both modules (§4.1, §9).
6. **Example tiles as real checklists would spend Free slots** before the user creates anything. Owner answer 6 keeps them virtual until first touch (§9.1).
7. **Synced bindings must use cloud ids.** Room ids differ per device; a tile bound to a list travels with the list's `cloudId` and resolves to a local id on each device (§5.4).

## 2. Layout model

Types: `DeskLayoutModel.kt`.

- **Grid:** 4 columns at every window class; Medium/Expanded cap the content at 560dp. Width never changes packing.
- **Sizes:** Small 2×1 · Square 2×2 · Wide 4×1 · Large 4×2.
- **Legal sizes per kind:** `DeskTileKind.sizes`. An illegal stored size is coerced to `defaultSize` with a warning log.
- **Placement:** `id`, `kind`, `size` (stored), `order`, `binding`, `briefSlot` (0..2 or null).
- **Density** (`DeskDensity.of(fontScale)`, the only place the §1.2 thresholds live):

  | Density | fontScale | Render rule |
  |---|---|---|
  | Regular | ≤ 1.15 | as stored |
  | Large | ≤ 1.30 | Small → Wide, then the orphan rule |
  | Huge | > 1.30 | Small → Wide, then the orphan rule; no hint slots |

- **Cap:** `DESK_MAX_TILES = 24`, a rendering cap of the non-lazy column. `AddTile` / `AddPreset` past it → `ShowMessage(HomeFull)`, nothing added.

## 3. Packing — one pure function

`DeskPacker.pack(DeskPackInput): DeskPackResult`. Hand edits, onboarding seeding and v1b voice ops all go through it; nothing else positions a tile.

1. **Input order:** visible placements by `order`. Brief placements (`briefSlot` 0..2, only while the brief is on) come first, in slot order. A collapsed Next reminder (§4.2) is dropped before packing.
2. **Render size:** apply the density rule. Orphan rule at `Large` and `Huge`: after Small → Wide, the only 2-wide kind left is Square. Squares pair in list order (1st with 2nd, 3rd with 4th, …); an unpaired Square renders Large.
3. **First-fit, row-major:** for each tile in order, scan rows top-down and columns left-right, and place it at the first origin where its `cols × rows` cells are free. A later tile may fill an earlier hole; an earlier tile never moves.
4. **Ghost:** cells in `DeskGhost.cells` count as occupied. The ViewModel sets the ghost to the freed cells on a resize that shrinks a tile, and clears it `DESK_GHOST_HOLD_MILLIS` (2 s) later, then repacks. A second resize within 2 s replaces the ghost. `Stopped` drops it. Growing a tile frees nothing, so there is no ghost.
   Origins are columns 0 and 2: every width is 2 or 4 and every tile starts on an even column, so this equals a scan of every cell and a Small never lands right of a free left cell.
   In **edit mode** the brief collapses into one locked row, so the user's tiles are packed on their own under the brief's rows (otherwise a Small that fills the hole beside a brief tile shows in the right column with an empty cell on its left). Only the positions are packed separately. Every tile keeps the render size the density rules give it over the whole visible list, brief included and a collapsed Next reminder excluded. A user's Square paired with a brief Square therefore stays a Square, and the free half of its row is a normal hole. Exception: the brief's own Today keeps its stored size in edit mode (no Large → Wide content fit).
5. **Holes:** after placing, every free 2-wide, 1-tall run in a row above the last occupied row is a `DeskHole`. The UI shows a hint slot over it only while a drag is in progress in edit mode (R3.1 QA-5), never at `Huge`.
6. **Determinism:** same input → same output, no clock, no randomness.

Worked example (desk-active, Regular): Today Large → rows 0-1; Next reminder Square → col 0, rows 2-3; brief B = Groceries Progress Small → col 2, row 2; Projects Small (user) → col 2, row 3, filling the hole beside the brief; Quick capture Wide → row 4.

## 4. Derived desk state

### 4.1 Headline and the Today tile

Inputs, recomputed on every data emission and every minute tick:
- **Pending stream:** pending items of every live checklist's **default** fill (system Inbox included, folder-mirroring items excluded) — the rows' source, the same scope as the Inbox pager.
- **Completed stream:** checked items with a non-null `completedAt` from **all** fills of every live checklist — default and additional fills, so a tick made in `FillDetailViewModel` counts. It feeds only `completedToday` and `recentlyDone`. Source: one Room flow over the fill table filtered by live parent (`isDeleted = 0`), decoding `itemsJson` and keeping checked items whose `completedAt` falls in [start of today, now]. It is a new DAO query in `feature/checklist` (`@core-expert`), not the default-fill flow, which would miss additional fills.
- `nowMillis` and the current `TimeZone`.

- **Buckets** (`deskDayBuckets`, extended in IMPLEMENT):
  - `overdue` — pending, due on an earlier local day (owner decision 3);
  - `today` — pending, due on today's local day, including a time already passed today (Step 0 rule kept);
  - `tomorrow` — pending, due tomorrow;
  - `completedToday` — from the completed stream: checked items in **any** list and any fill whose `completedAt` falls on today's local day (owner answer 5). A `completedAt` later than now is read as now; a legacy checked item without one is not in it. Ticking groceries therefore raises "done today" too — that is the intended reading ("things done today").
- **Counts:** `done = completedToday.size`; `total = done + today.size`. Only **undone** overdue items stay out of both (owner decision 3). A ticked item is in `done` by its `completedAt`, whether or not it was overdue — the tick cleared its date, so the two cannot be told apart, and owner answer 5 does not ask to.
  - Example: 2 overdue, 0 due today, both ticked today → done 2, total 2, headline `AllDone`, tile "All clear · 2 of 2 done".
- **Headline**, first match wins:
  1. `overdue + today > 0` → `ItemsLeft(overdue + today)`, hero = Today;
  2. local hour ≥ **20** and `tomorrow > 0` → `Tomorrow(tomorrow)`, hero = Tomorrow, status "Today is clear";
  3. `done > 0` → `AllDone`;
  4. otherwise → `NothingPlanned`.

  Overdue blocks the evening switch, because overdue counts as "left today".
- **Rows:** overdue first (oldest first, `overdue = true`), then the hero day's pending by due time, untimed last; ties keep input order. `visibleRows` comes from a pure table `todayRowCapacity(renderSize)` (Large 2 · Square 1 · Wide 1: never more than the tile draws, or §4.2 hides an item from Home).
- **Overflow:** every row candidate not shown as a row: `rows.size + overflowCount = overdue.size + heroDayPending.size`. `recentlyDone` is outside the formula.
  - An item the Next-reminder tile owns (§4.2) is skipped as a row and so counts in `overflowCount`.
  - On a Tomorrow hero, overdue = 0 by definition, because overdue blocks the evening switch; "%d more tomorrow" therefore counts tomorrow's items only. "%d more today" is used for the Today hero.
  - Example: 3 overdue + 1 today, capacity 2 → rows = the 2 oldest overdue, overflow = 2 ("2 more today").
- **Recently done:** the single item with the latest `completedAt` inside the last hour. It takes a free row after the pending rows, never displaces one, and does not change any count. It expires on the minute tick.
- **Empty:** `done > 0` with nothing left → "All clear" + "N of N done"; nothing at all → "Free day".
- **First-run hint:** "Tick the circle when it's done." stays until the first tick from any surface (DataStore `desk_first_tick_done`).

**Mandatory Step 0 changes in IMPLEMENT** (they change a pinned contract, so they ride as their own commit with the reason in the message):

- `DESK_EVENING_START_HOUR` 18 → **20**, moved to `core/common/api` so onboarding Q2 reads the same constant; `DeskTodaySummary.kt` re-exports or imports it.
- `DeskDayBuckets` gains `overdue` and `completedToday`; `deskTodaySummary` takes them.
- `DeskTodaySummaryTest` cases that rely on 18:00 or on checked items still carrying a due date are rewritten to the new contract. Rewriting them is the owner's contract change (decisions 2 and 3), not a weakening; the IMPLEMENT report lists each rewritten case.

### 4.2 Next reminder and the "once on Home" rule

- **Candidate R:** the pending item-level reminder (`dueAtMillis()` of a fill item) due earliest at or after now. When something was missed today (due < now, same day, still pending), the missed one leads with `missed = true`. Checklist-level reminders are not candidates in v1.
- **De-dup**, applied only when the Next-reminder tile is on the desk. An item shows **once** on Home, and Today never goes empty while it has work (revised after the step-4 emulator pass, 2026-11-29):
  - R is not one of the hero's rows → the tile shows R;
  - R is a hero row, due **today**, and Today has another candidate → the tile owns R; Today rows skip it;
  - otherwise (R is Today's only candidate, or R is a Tomorrow-hero row — `desk-new`) → Today keeps R, and the tile shows the next reminder that is not a hero row; with none left it **collapses**: the placement leaves the pack input and takes no cells.
  - Whatever the tile shows is never counted in Today's `overflowCount` ("N more" points only at items not on Home); it still counts in the headline. `desk-active` therefore reads 2 rows + "1 more today" (the earlier "2 more", which counted the dentist, is superseded).
- **First-run hint** shows only while a tickable Today row is visible.
- **Done:** shown only when `dueToday`. `MarkReminderDone` is the same write as a Today tick.

### 4.3 Morning brief (positions 0–2)

- **Slot 0** is always Today, at the user's chosen size.
- **Slots 1 and 2** take the first two hits of the ladder, without duplicates:
  1. a reminder within 24 h → Next reminder;
  2. carry-over — **skipped**: after owner decision 3, overdue items already lead the Today tile, so this rung would show them twice;
  3. a fill in progress (0 < done < total, latest `updatedAt`) → Progress bound to that fill;
  4. onboarding picks not removed, in pick order → Checklist bound `Example(templateId)` (virtual, §9.1), or the real list once it has materialised;
  5. the Next-reminder empty state ("Set one and it shows here"), at most once.

  With no hit left, the brief has fewer tiles.
- **Recompose** on `Started(ColdStart)`, or on the first `Started` after 04:00 of a new day (DataStore `desk_brief_day`). Never while visible, and the minute tick does not recompose. Slot rows are rewritten in place; a slot keeps its stored size when its kind is unchanged.
- **Editing:** brief tiles resize but do not move. "Remove from Home" on a brief tile reads "Turn off morning brief" and is `SetBriefEnabled(false)`. Turning the brief off hides the slot rows; turning it on recomposes. The switch lives in `desk_state.brief_enabled` and syncs with the layout (§5.4).

### 4.4 Other tiles

- **Checklist:** unchecked rows, "done/total", fill name. "Start a new round" resets the fill (every item unchecked, `completedAt` cleared).
- **Progress:** the same counts.
- **Week ahead:** 7 days from today. Dots are pending dated items per day, capped at 3 at the source.
- **Projects:** non-Inbox checklists; open count = pending items.
- **Bound list deleted** → `DeskTileContent.SourceGone` with Remove / Choose list. Never auto-removed, never silent.

## 5. Persistence

### 5.1 Room — `desk_tile` + `desk_state` (DB `ChecklistDatabase` 19 → 20)

- **Why Room:** placements are per-entity rows (the domain rule in `checklist-domain.md`), and `ChecklistDatabase` already hosts a non-checklist table (`ChatHistoryEntry`).
- **`desk_tile` columns:**
  - `id` INTEGER PK autoincrement (local; `DeskPlacement.id`);
  - `tile_key` TEXT UNIQUE — the synced `DeskTileSyncData.id`, client-generated at creation;
  - `kind` TEXT, `size` TEXT — raw strings, so an unknown kind from a newer build survives a round trip;
  - `raw_json` TEXT NOT NULL DEFAULT `'{}'` — the tile's JSON object exactly as last received from the cloud (or as first written locally). It is what lets an older client keep a newer client's tile intact: unknown kinds **and** unknown fields of a known kind live here. The typed columns are a decoded view for queries and rendering; on push, `raw_json` is the base object (§5.4);
  - `position` INTEGER · `brief_slot` INTEGER NULL;
  - `binding_type` TEXT (`none` | `checklist` | `example`) · `checklist_id` INTEGER NULL · `fill_id` INTEGER NULL (local ids) · `checklist_cloud_id` TEXT NULL · `fill_cloud_id` TEXT NULL · `template_id` TEXT NULL;
  - `created_at` INTEGER.
- **`desk_state` (one row, `id = 1`) carries the sync columns.** It follows the checklist pattern (`user_id`, `updated_at`, `sync_status` with `SyncStatus` SYNCED / PENDING_UPLOAD), at the level of the synced unit:
  - `user_id` TEXT NULL — the Firebase uid the layout was last synced for; null = guest;
  - `updated_at` INTEGER — the LWW key, bumped by every local edit;
  - `sync_status` INTEGER;
  - `brief_enabled` INTEGER — moved here from DataStore because it travels with the layout;
  - `edited_since_seed` INTEGER — false while the layout is the untouched default/onboarding seed (§5.4 first sign-in);
  - `last_remote_updated_at` INTEGER — diagnostics, and the echo filter for the snapshot listener.
- **Why not per-tile `syncStatus` / `isDeleted`, as checklists have:** the synced unit is the whole desk (§5.4). A tile missing from a newer document is deleted by that document, so per-tile tombstones would add a second, contradicting source of truth. Row existence of `desk_state` replaces the DataStore `desk_seeded` flag.
- **Migration:** an explicit `MIGRATION_19_20` (two CREATE TABLEs; `desk_tile` includes `raw_json`), schema `20.json` exported, and a migration test seeded from the exported `19.json`.
- **No foreign key to `checklists`:** a deleted list must surface as `SourceGone`, not cascade a tile away silently.
- **Writes:** each edit op is one transaction. It rewrites `position` for the affected rows and sets `desk_state.updated_at = now`, `sync_status = PENDING_UPLOAD`, `edited_since_seed = true`. Writes run in `viewModelScope`. A failure → `AppLogger.error` + `ShowMessage(SaveFailed)`, and the in-memory layout rolls back to the last persisted one.

### 5.2 DataStore (global flags only, `core/datastore`)

| Key | Type / default | Meaning |
|---|---|---|
| `home_view` | `"inbox"` / `"desk"`; absent = unresolved | list ⇄ Home choice (§6) |
| `desk_brief_day` | 0 | brief-day key (04:00 boundary) of the last composition — per device: the composition is derived from synced data, not synced itself |
| `desk_first_tick_done` | false | first-run hint (per device) |
| `widget_promo_shown` (**existing**, `App.kt:3239`) | false | the one "add a widget" offer per install, shared with the existing promo (§10.1) |
| `desk_initial_sync_done:<uid>` | false | per uid: the first-sign-in reconcile of §5.4 has completed (mirrors `initialUploadGate` for checklists) |
| `desk_onboarding_picks` | empty | Q1 picks handed from onboarding to the first desk seed, cleared after seeding (§9) |
| `glance_match_wallpaper` | true | Glance: dynamic colour on API 31+; ignored below 31; hidden on web |

### 5.3 Robustness

- A row with an unknown `kind` (a newer build's row, locally or from another device) is not rendered, logged with `AppLogger.warning`, kept in the table and **re-emitted unchanged on upload** from its `raw_json` — an older client must never delete or truncate a newer client's tile.
- Illegal size → coerced to `defaultSize` + warning.
- The table read throws → `DeskScreenState.Error` + Retry.
- Rows exist but none is valid → default layout + `snackbar(ResetToDefault)` with Undo, which restores the previous raw rows.

### 5.4 Layout sync across devices and the web (owner answer 8)

**Where.** `users/{firebaseUid}/desk/main` — one document, under the same parent the checklists use (`users/{uid}/checklists`, see `checklistsRef` in `AndroidFirestoreSyncDataSource.kt`).
- `firebaseUid` is `authRepository.currentUser.firebaseUid`, exactly what `SyncRepositoryImpl.currentUserId` uses. It equals `google_uid` and the Google-primary doc id of the two-doc identity model. That is the doc that holds the checklists and the one `firestore.rules` lets the owner write. The device-registration (credit) doc is never a desk parent.
- The UNION resolve (email-matched doc ∪ its `google_uid`) is a server-side concern for MCP-style lookups. The client always knows its Firebase uid and writes directly under it, so no union is needed on the client — same as checklist sync.

**Format: one document per desk, not per tile.** Contract: `DeskSyncData` (`schemaVersion`, `tilesJson`, `briefEnabled`, `updatedAt`, `updatedByPlatform`) + `DeskTileSyncData` per tile.
- **Atomicity:** a move rewrites the order of many tiles, and packing depends on the whole order. Per-tile documents would need multi-document batches, and listeners would see half-applied reorders — the race checklist reorder already hit (project memory "Reorder atomic").
- **Size and rate:** ≤ 24 tiles × ~200 bytes ≪ the 1 MiB document limit (приблизительно). Pushes are debounced (1 s after the last op, coalesced), so a drag session stays far below the sustained write rate Firestore allows on one document.
- **Encoding:** `tilesJson` is one string, following the fills' `itemsJson`. It means no nested-map decoding on three platforms, and only five top-level keys for the manual Android map to carry.

**Conflict resolution — last write wins on the whole document, keyed by `updatedAt`** (client epoch millis, as for checklists):
- remote `updatedAt` > local `updated_at` and local `sync_status == SYNCED` → replace the local layout;
- local `PENDING_UPLOAD` → skip the remote snapshot; the next push overwrites it. This is the guard `mergeRemoteChecklist` uses, for the same echo race;
- otherwise skip.

Simultaneous edits on two devices: the later push wins entirely, and the loser's ops are gone on every device. That is accepted for a layout. It is never silent: a replace that lands while the desk is visible shows `ShowMessage(UpdatedFromAnotherDevice)`, and edit mode on that device is kept with the selection cleared if the tile vanished. A replace never lands under a finger: while a drag is in progress, the remote snapshot is held and applied when the drag ends.

**Push / pull pipeline** (a `DeskSyncRepository` beside `SyncRepositoryImpl`, same auth listener):
- **Auth authenticated** → first-sign-in reconcile (below) → push pending → one-shot pull → snapshot listener on `desk/main`.
- **Not authenticated** → sync disabled; the layout is purely local (guest).
- **Push:** `ensureCloudId` for every bound checklist first, so a binding is never uploaded without a cloud id. Then build each tile by **merging the known fields over its stored `raw_json`**: parse `raw_json` as a JSON object, overwrite only the keys this build models (`id`, `kind`, `size`, `briefSlot`, `bindingType`, `checklistCloudId`, `fillCloudId`, `templateId`), and keep every other key. A tile of an unknown kind is emitted as its `raw_json` untouched, and a tile created locally starts from `{}`. Write `tilesJson` in desk order. It is one field that always carries the full tile set, so a tile absent from it is deleted. Write the document with a merge-set (Android `SetOptions.merge()`, web `setDoc(..., {merge: true})`, as `uploadChecklist` does): the known top-level keys are overwritten, and a top-level key added by a newer build survives untouched on the server. On success, `sync_status = SYNCED`. Failure → `AppLogger.error`, the status stays PENDING_UPLOAD, and the next trigger retries. The desk shows nothing: the layout is already saved locally.
- **Pull / listener:** decode, apply the LWW rule, then map bindings by cloud id (next point). An accepted remote document rewrites `desk_tile`: each tile's JSON object goes verbatim into `raw_json`, and the typed columns are decoded from it.

**Bindings across devices:**
- On upload, a tile's local `checklist_id` / `fill_id` become `checklistCloudId` / `fillCloudId`.
- On download, each cloud id resolves through `checklistDao.getByCloudId`:
  - found → `DeskTileBinding.Checklist(localId)`;
  - not found → `PendingChecklist(cloudId)` (tile `Loading`), until the next complete checklist pull. Still absent after it → `SourceGone`.

**The guest who signs in** (the layout was local; the account may already have one). Run once per uid, gated by `desk_initial_sync_done:<uid>`:
- no remote document → upload the local layout;
- remote exists and the local layout is the untouched seed (`edited_since_seed = false`) → adopt the remote one silently. This is the normal new-device case: the seed was only a placeholder;
- remote exists and the local layout was edited by hand → adopt the remote one and show the snackbar `RestoredFromAccount` with **Undo**. Undo restores the local layout as a new edit, so it becomes PENDING_UPLOAD and wins over the account's.

Rules for the seed itself:
- A device never uploads an untouched seed before the reconcile has run for its uid, so a fresh device cannot overwrite the account's layout with a default one.
- A signed-in device whose pull finds no document seeds locally and uploads after the pull completes.
- Sign-out leaves the layout local, as checklists stay local. A different account goes through the same reconcile.

**Deleted checklist a tile points to:** the tile shows `SourceGone` on every device. The tile is removed only by the user (Remove, synced) or re-bound (Choose list). Sync never removes a tile on its own.

**Virtual examples sync as tiles** (`bindingType = example`, `templateId`). There is no checklist behind them, so nothing touches the Free limit on any device. Materialisation on one device rewrites the binding to `checklist` + cloud id and pushes. Another device resolves it after its checklist pull. If two devices materialise the same example concurrently, two real lists appear: last-write-wins keeps one binding, and the other list stays an ordinary checklist. That is accepted, because it needs two first touches on two devices in the same seconds; it is logged as a warning.

**What stays per device:** `home_view` (§6), brief composition day, first-tick hint, the widget offer flag, onboarding picks, and exported launcher widgets (their spec lives in Glance state, §10).

**Platforms:**

| Platform | What | Who |
|---|---|---|
| Android | `FirestoreSyncDataSource` gains `observeDesk(uid)`, `fetchDesk(uid)`, `uploadDesk(uid, data)`; manual `DeskSyncData.toMap()` **and** `Map<String, Any?>.toDeskSyncData()`, carrying all five top-level keys both ways, plus a mapping test per key and per direction | `@android-platform-expert` |
| wasmJs | the same three methods through the Firebase JS bridge (`init.js.template`: get / onSnapshot / merge-set on `users/{uid}/desk/main`), with `DeskSyncData.serializer()` like `WasmFirestoreSyncDataSource.kt:156,176` | `@wasmjs-expert` |
| iOS | interface defaults return an "unsupported" error and sync stays off. Same pattern as `mergeUserDocFields` | — |

**`firestore.rules`** — add inside `match /users/{userId}`:

```
match /desk/{deskId} {
  allow read: if request.auth != null && request.auth.uid == userId;
  allow write: if request.auth != null && request.auth.uid == userId
               && deskId == 'main'
               && request.resource.data.tilesJson is string
               && request.resource.data.tilesJson.size() < 65536;
}
```

Without it the default deny rejects every desk read and write. Rules deploy (`firebase deploy --only firestore:rules`) **before** any client build that syncs reaches users. Validate with the emulator or `firebase_validate_security_rules` first.

## 6. Home default and the switch

- **Resolve once per install, on the first launch of a build that contains the desk**, before onboarding can write anything. The store is `home_view` in DataStore.
  - stored value → use it;
  - absent and `is_onboarding_passed == true` (the existing `UserDataRepositoryImpl` key) → **existing user** → write `inbox`;
  - absent and not passed → **new install** → write `desk`. This also covers RC `onboarding = none`, because the resolve runs before that path marks onboarding passed.
- **Reinstall + Google sign-in restore:** DataStore is gone, so the install resolves as new and lands on the desk with the restored lists. The switch is one tap away, and sync never rewrites `home_view`. If Android Auto Backup restores DataStore, both keys come back together and the old choice holds.
- **The switch:**
  - the tonal segment (list ⇄ Home) in the desk header and in `InboxHeader` actions;
  - `SetHomeView` persists, then emits `SwitchHomeView`.
  - Failure contract as in `NavExperimentResolver.setVariant`: a write that does not land does not switch the view, logs, and shows `SaveFailed`.
- **Transient list view:** "N more today" opens the Inbox list **without** persisting `home_view`. Back returns to the desk.
- **Shell scope:** V2 only. The CONTROL shell keeps its home and shows no switch.
- **Web:** the same rule and the same commonMain code. The export menu item is hidden (`exportSupported = false`), and so is the "Match wallpaper" setting.
- **Anti-regression:** existing users' Inbox, its header actions and every v1 entry point stay as they are. The desk adds one segment to the header.

## 7. Undo (per op)

- **Ops:** Add · AddPreset (one op for all its tiles) · Remove · Resize · Move · ResetToDefault · ItemAdded (the Q2 item / "Add for today"; its undo deletes the item) · RestoredFromAccount (§5.4; undo keeps the local layout and pushes it). Ticks are not desk ops: they undo by unticking. Materialising an example is not undoable — the created list is an ordinary checklist from then on.
- **Undo is a new edit:** it bumps `updated_at` and marks PENDING_UPLOAD, so it syncs like any other op.
- **Remote replace:** when a remote layout replaces the local one, the snapshot behind the current undo no longer describes what is on screen. The snackbar is dropped and its `opId` retired.
- **Mechanics:** every op stores the persisted layout snapshot taken before it, in memory, under a monotonically increasing `opId`. The snackbar shows only the latest op; a new op replaces it. `Undo(opId)` applies only when `opId` is still the latest — otherwise it is ignored with a log line, never restored over newer edits. Depth is therefore 1 by construction.
- **Lifetime:** the snackbar lives in the reserved bottom space (`Content.snackbar` grows the bottom padding by the snackbar height + 8). It times out at the platform default; `SnackbarDismissed(opId)` drops the snapshot. Undo state is not saved across process death — the op is already persisted.
- **Edit mode:** ops apply immediately and persist; "Done" only exits edit mode.

## 8. States × events

States: **L** Loading · **E** Error · **C** Content (success / partial: some tiles `Loading`/`Error`/`SourceGone`) · **∅** Content with `isEmpty` · **Ed** edit mode · **S** item sheet open.

| Event | L | E | C / ∅ | Ed | S |
|---|---|---|---|---|---|
| `Started` | start read; skeleton after 150 ms | retry read | recompute; brief recompose by §4.3; `desk_viewed` | stays | stays |
| Data emission (Room / sync restore) | → C or ∅ | → C | recompute tiles; layout untouched | recompute | sheet item refreshes; item deleted → sheet closes + message |
| Read failure | → E | stays, `retrying = false` | the tile → `Error` (others keep data) | same | — |
| `Retry` / `RetryTile` | — | → L | re-subscribe the tile | same | — |
| Toggle a row | impossible: no rows | impossible | optimistic; write; failure → spring back + `ItemUpdateFailed`. Repeat with the same `checked` value = no-op (double tap safe) | rows are inert (tap selects the tile) | via the sheet |
| Tap row right 70% | — | — | → S | inert | — |
| Overflow row | — | — | `OpenInbox(Today)`, transient list view | inert | — |
| Long-press tile | — | — | menu (UI-local); drag > 8dp → Ed(`LongPressDrag`) + move | drag moves | — |
| Edit op | — | — | → Ed via menu ops | apply, persist, snackbar + undo; failure → rollback + `SaveFailed`; resize → ghost 2 s | — |
| Add past 24 tiles | — | — | `HomeFull` | `HomeFull` | — |
| Back | system default | system default | system default (tab root) | exit Ed | close sheet |
| Rotation | VM survives | VM survives | VM survives | VM survives | VM survives |
| Process death | reload | reload | reload; snackbar/undo/ghost/tags lost | Ed + selection restored from SavedStateHandle | sheet target restored from SavedStateHandle |
| Minute tick (Started only) | — | — | recompute headline/rows/countdown/recently-done; crossing 20:00 switches the hero live | same | same |
| Midnight while visible | — | — | `todayEpochDay` advances, recompute; brief NOT recomposed | same | same |
| fontScale / width change | stored | stored | `EnvironmentChanged` → repack; stored sizes untouched; hint slots off at Huge | same | — |
| Time zone change | — | — | applied at the next tick | same | same |
| Offline | n/a | n/a | n/a — every desk read is local Room. Capture Link/Photo/PDF hands off to Analyze, which owns its offline message | n/a | n/a |
| Permission denied (`POST_NOTIFICATIONS`, onboarding Q2) | — | — | the item is still added and the reminder still saved; the existing reminder-permission explainer applies | — | — |
| Deep link out (overflow, tiles) | — | — | side effect; back returns to the desk | — | — |
| Incoming deep link (gallery / widget) | handled by the shell over the tab; the desk keeps its state | | | | |
| Pin result | — | — | `Pinned` → message; `Cancelled` → nothing; `Unsupported` → `ShowExportManual`; `Failed` → log + `ExportFailed` | same | — |
| Leaving with unfinished work | — | — | ghost dropped, pack closes; snackbar dropped (op stays applied); a pending push still runs (repository scope, not the VM's) | Ed kept (SavedStateHandle) | sheet kept |
| Remote layout newer (sync) | applied before first frame | applied | replace + `UpdatedFromAnotherDevice`; undo retired | replace; a vanished selection clears; held while dragging | sheet stays (items are not layout) |
| Remote layout while local PENDING_UPLOAD | skip | skip | skip; the push overwrites remote | same | same |
| Sign-in (guest → account) | reconcile §5.4 | same | untouched seed → adopt silently; hand-edited → adopt + `RestoredFromAccount` Undo | Ed exits first (layout swaps under it) | stays |
| Sync push fails | — | — | logged; stays PENDING_UPLOAD; no UI (the layout is saved locally) | same | — |
| Synced binding not resolved yet | — | — | tile `Loading` (`PendingChecklist`) → `Checklist` or `SourceGone` after a full pull | same | — |
| First touch on an Example (open / tick / add) | — | — | materialise (tile `materializing`), then apply the touch; Free limit → `OpenChecklistLimit`, stays virtual; other failure → `ExampleCreateFailed`; repeat touches wait for the in-flight one | ⋮ / Remove only (rows inert) | — |
| "Change by voice" | — | — | not rendered while `voiceEditAvailable = false` (menu, edit bar, a11y action) | same | — |

**Exits:** E → Retry. ∅ → "Add widget" (gallery) or a preset. Error tile → "Try again". `SourceGone` → Remove / Choose list. Every user action has a visible outcome (rows, snackbar, sheet or message); there is no silent early return.

## 9. Onboarding seed (Q1 → Q2 → Home)

- **Q1** writes `desk_onboarding_picks` (category keys, up to 3).
- **Q2** creates the own item in the system Inbox through `feature/checklist`, as onboarding does today. The default day chip is Tomorrow when the local hour ≥ the shared evening constant (20).
- **First desk open:** when there is no `desk_state` row, the desk writes the layout and the row (`edited_since_seed = false`) in one transaction. A signed-in device first waits for its §5.4 pull, so an existing account layout wins over a fresh seed.
  - brief: Today, then the ladder;
  - one Example per pick (template from `TemplatesRepositoryImpl`), placed after the brief;
  - Quick capture Wide.

  The hand-off key avoids a `feature/onboarding → feature/home` dependency.
- **No picks** (Skip / RC `none` / an existing user's first switch) → default layout: brief + Quick capture Wide + Projects Small + Week ahead Wide.
- **Landing:** snackbar "Added · reminder tomorrow 9:00 AM" + Undo (`ItemAdded`); the stagger entry animation is UI.
- **Sync:** with no picks the seed is the same on every device, so an untouched seed is never worth uploading over an account's layout (§5.4).

### 9.1 Virtual example tiles (owner answer 6)

**Model.** A placement with `DeskTileBinding.Example(templateId)`.
- **Rendering:** `DeskTileData.Checklist(isExample = true, checklistId = null)`. Rows are built from the bundled template (`TemplatesRepositoryImpl`, the source of the 81 templates), each row's `templateItemId` = the template item id; done = 0, total = the template's leaf count. Footer "Example · Remove".
- **Persistence:** nothing exists in `checklists` / fills — no Room row, no Firestore checklist, no Free slot used on any device. The tile itself lives in `desk_tile` and syncs as a tile.
- **Mapping:** one template per Q1 category (Study & exams → Exam prep, Home & groceries → Groceries, …). It is a constant table next to the seed, unit-tested so every key resolves to an existing template id.

**Materialisation = the first touch.** Touches:
- `OpenExample` — tap the tile or its header;
- `ToggleExampleItem` — the left 30% of a row;
- `AddItemToExample` — the add row.

A tick counts as a touch too: the owner's "open or add an item" is the rule, and a tick that did nothing would be a silent no-op. "Remove" is **not** a touch — it removes the tile and creates nothing. Steps:
1. The tile shows `materializing = true` (in-flight latch per tile). Further touches on it wait; a second touch of the same kind is dropped as a duplicate.
2. The real checklist is created through the **same creation path as the template gallery's "Use"**, so the limit check, the default fill, `NEW_CHECKLIST_SEPARATE_COMPLETED`, analytics and sync behave exactly as for any template list. No desk-specific creation code.
3. On success, one transaction rebinds the tile: `binding = Checklist(newId)`, marks the desk PENDING_UPLOAD, then applies the pending touch:
   - open → `OpenChecklist`;
   - tick → tick the fill item whose `templateItemId` matches, with `completedAt`;
   - add → `OpenAddItem` for that list.
4. **Free limit reached at that moment** (`maxChecklists` from Remote Config through the existing `UserLimits` gate, never a local number) → nothing is created. The tile stays virtual, the touch is not applied, `materializing` resets, and `OpenChecklistLimit` opens the existing limit / Premium surface with paywall source `desk_example`. The user can still remove the example.
5. Any other failure → `AppLogger.error` + `ShowMessage(ExampleCreateFailed)`, and the tile stays virtual.

**Dependency note:** `TemplatesRepositoryImpl` lives in `feature/create`, and `feature/home` does not depend on it (`feature/home/build.gradle.kts`). IMPLEMENT either adds that edge or reads templates through an interface in `feature/checklist` — `@core-expert` checks for a cycle and picks.

## 10. Export to the launcher — data contract (step 3 implements)

- **`DeskExportSpec`** (kind, size, binding, sourceTileId) is stored per `appWidgetId` in the widget's own Glance state. It is a copy of the recipe, not a link to the tile: removing the tile does not break a pinned widget. A deleted bound list → "Removed from Gisti · Choose another" + warning log.
- **Size:** always the kind's default size, not the tile's: it is the size the launcher will place.
- **Flow:** `RequestExport` → `RequestPinWidget(spec)` → platform `requestPinAppWidget(..., EXTRA_APPWIDGET_PREVIEW)` → `ExportResult(outcome)`. The launcher picker path reaches the same spec through the configure activity.
- **Colour:** "Match wallpaper" (`glance_match_wallpaper`) on and API 31+ → dynamic colour; otherwise static `GistiGlanceColors`. A change triggers `updateAll`.
- **`track` rule (`DeskGlanceTrackRole`):** dynamic → `surfaceVariant`; static → `GistiGlanceColors.track`. Defined once, used by every bar on the launcher.
### 10.1 The one widget offer per install (owner answer 9)

- **Shared flag:** the existing device-global DataStore boolean `widget_promo_shown`. Today it is `private const val WIDGET_PROMO_SHOWN_KEY` in `App.kt:3239`, read and written through `AppDatastore`. IMPLEMENT moves the key to one shared accessor in `core/datastore` (for example `WidgetOfferGate.isShown()` / `markShown()`), and both callers use it — two copies of a key string is the drift pattern this repo keeps hitting.
- **Two triggers, first one wins:**
  - the existing promo, after the second checklist (`App.kt:3097-3110`, unchanged otherwise);
  - the desk offer, after the first tick in Today (`Content.pinOffer = true` → `PinOfferShown`).

  Each checks the flag, marks it **before** showing, and then shows. The other trigger never fires afterwards.
- **Analytics:** the existing `widget_promo_shown` / `_accepted` / `_dismissed` events, with `variant = second_checklist | desk_first_tick` added. The existing call sites get `variant = second_checklist`, so the funnel stays one series.
- **Always available:** the tile menu's "Add to home screen" and the export sheet do not read the flag.
- **Not supported** (`isWidgetSupported() == false`, web): neither trigger fires and the menu item is hidden.

### 10.2 Ticks on the launcher

- They go through `ToggleItemActivity` / `WidgetRepository` with `completedAt` (§11). Measurement: logging a tick from a background process does not reach Amplitude (`docs/todos/2026-07-29-amplitude-no-init-in-background-processes.md`), so step 3 must log it server-side or defer it to the next app start.

## 11. `completedAt`

### 11.1 Model

- **Field:** `val completedAt: Long? = null` on `ChecklistFillItem`, appended **last** in the primary constructor, after `alarmEnabled` — the byte order of `itemsJson` follows constructor order.
- **Templates:** `ChecklistItem` (template) does not get the field; per-session state lives on the fill.
- **`withChecked(checked, atMillis)`:**
  - `false → true` sets `completedAt = atMillis`;
  - `true → true` keeps the existing value (double tap, re-sync);
  - `→ false` clears it.

  `atMillis` is an explicit parameter; call sites pass `currentTimeMillis()`.
- **Other copies:** every other `with*` copies `completedAt` unchanged. `withReminderCleared()` must not touch it, because it runs right after `withChecked(true)`.
- **Encoding:** `encodeDefaults = false` omits `null`, so `ItemsJsonEncodingContractTest` goldens stay byte-identical. Legacy rows decode to `null` = "done long ago".
- **AI-prefilled checks** (`AnalyzeResultPreviewViewModel.kt:322`, the MCP fill-apply path) keep `completedAt = null`: the item was done before the user arrived, not today.

### 11.2 Every place that checks or unchecks

| Path | File | Action |
|---|---|---|
| Checklist detail | `feature/home/.../detail/ChecklistDetailViewModel.kt:1040` | pass now |
| Inbox (incl. its `ItemDetailsSheet`) | `feature/home/.../inbox/InboxViewModel.kt:1249` | pass now |
| Fill detail | `feature/home/.../fill/FillDetailViewModel.kt:121` | pass now |
| AI chat tools | `composeApp/commonMain/.../aichat/ToolCallDispatcherImpl.kt:188` (uncheck/undo) and `:322` (check) | pass now |
| Glance widget tick | `composeApp/androidMain/.../widget/data/WidgetRepository.kt:106` | pass now |
| Reset fill / new round | `feature/checklist/.../ChecklistRepositoryImpl.kt:371` | clears (`withChecked(false)`) |
| Fill ↔ template reconcile (`updateChecklist` regenerates fill items) | `ChecklistRepositoryImpl` | carry `completedAt` wherever `checked` is carried; IMPLEMENT audits it |
| MCP + Telegram bot | `mcp-server/src/mutate.ts:266` `toggleItem` (the bot calls it, `telegram-bot/src/agentTools.ts:633`) | set `now` on false→true, delete on →false |
| Desk | new | the same write as Inbox |

The `ItemDetailsSheet` has no tick of its own; it raises callbacks to its host. The reminder notification "Done" action, if it ticks, goes through the detail or repository path — IMPLEMENT greps `checked` writes once more before closing.

### 11.3 MCP / TS mirror

- **`mcp-server/src/model.ts`:**
  - add `"completedAt"` to `FILL_ITEM_KEYS` after `"alarmEnabled"`;
  - add `completedAt: number | null` to `ChecklistFillItem`;
  - decode with `numOrNull`.
- **`encode.ts`:** omit when null. Without this change the key would survive in `extra` (read-modify-write is safe today), but toggles from MCP or Telegram would never set or clear it.
- **Goldens:** `encode.test.ts` and `ItemsJsonEncodingContractTest` stay identical for the null case. Each side adds one case with a set `completedAt`, in lockstep.
- **Web:** no mapper — the field rides `ChecklistSyncData.itemsJson`.

### 11.4 Sync conflicts

- **Resolution:** `itemsJson` is one blob per fill, resolved last-writer-wins by `updatedAt`, exactly as `checked` is today, so `checked` and `completedAt` can never disagree after a merge.
- **Clock skew:** a future `completedAt` is clamped to now at read time (§4.1).
- **Regression tests:**
  - Android `AndroidFirestoreSyncDataSourceMappingTest`: a fill whose `itemsJson` carries `completedAt` round-trips byte-identical through `FillSyncData.toMap()` and through `toChecklistSyncData()`;
  - commonTest: `SyncRepositoryImpl` keeps it across upload/download.

## 12. Analytics

Names follow `AnalyticsEvents` conventions; new desk events go in a new `AnalyticsEvents.Desk`. Item ticks reuse the existing events with an added dimension (the funnel stays one series).

| Event | Properties | Emitted |
|---|---|---|
| `desk_viewed` | `source` (cold_start/resume/tab/view_toggle/onboarding), `tile_count`, `brief_enabled`, `hero_day` | DeskViewModel on `Started` (once per visit) |
| `home_view_resolved` | `view`, `reason` (new_install/existing) + user property `home_view` | the resolver, once per install |
| `home_view_switched` | `from`, `to`, `entry` (desk_header/inbox_header/settings) | after the write lands |
| `desk_tile_added` | `kind`, `size`, `source`, `preset_id?` | after persist |
| `desk_tile_removed` | `kind`, `size`, `source`, `was_example` | after persist |
| `desk_tile_resized` | `kind`, `from_size`, `to_size`, `source` | after persist |
| `desk_tile_moved` | `kind`, `from_index`, `to_index`, `source` | after persist |
| `desk_op_undone` | `op` | after the restore persists |
| `desk_edit_entered` / `desk_edit_exited` | `entry` / `op_count` | VM |
| `desk_layout_reset` | `reason` (corrupt) | VM |
| `desk_brief_toggled` | `enabled` | VM |
| `desk_overflow_opened` | `hero_day`, `count` | VM |
| `desk_capture_tapped` | `kind` | VM |
| `desk_export_opened` / `desk_export_requested` / `desk_export_result` | `kind`, `size` / + `outcome` | VM (+ platform callback) |
| `item_checked` / `item_unchecked` (existing) | + `surface` = `desk_today` / `desk_checklist` / `desk_reminder` | the shared item write |
| `widget_added` (existing) | + `source` = `desk_export` / `launcher_picker`, `kind`, `size` | Glance receiver (step 3) |
| `widget_promo_*` (existing) | + `variant` = `second_checklist` / `desk_first_tick` | both triggers of the shared offer (§10.1) |
| `desk_example_materialized` | `template_id`, `trigger` (open/tick/add_item) | after the list is created and rebound |
| `desk_example_blocked` | `template_id`, `trigger`, `reason` (free_limit/error) | when materialisation does not happen |
| `desk_sync_conflict` | `outcome` (remote_applied/local_kept/restored_from_account/restore_undone) | DeskSyncRepository, on a replace or reconcile that discards one side |

Rules: an event fires after the write lands, never on intent. Every edit event's test pins the whole parameter map (project memory: tests pin the full map).

## 13. Test plan (`commonTest`, all green before IMPLEMENT reports)

- **`DeskPackerTest`:**
  - widths 360 and 412 × fontScale 1.0 and 1.5. Identical output across widths at the same density; different output across densities;
  - the desk-active worked example;
  - a hole filled by a later Small;
  - an earlier tile never moves;
  - orphan Square → Large at Huge, and paired Squares stay;
  - the ghost blocks cells, and the pack closes once it is removed;
  - brief order;
  - the collapsed reminder drops out;
  - 24 tiles.
- **`DeskTodaySummaryTest` (rewritten per §4.1):**
  - 19:59 vs 20:00;
  - overdue first, outside done/total, inside the headline;
  - overdue blocks the evening switch;
  - done counted from `completedAt` today (legacy null excluded, future clamped), including ticks in a non-default fill;
  - 2 overdue ticked today, 0 due today → done 2, total 2, `AllDone`;
  - overflow invariant `rows.size + overflowCount = overdue + heroDayPending`, with 3 overdue + 1 today at capacity 2 → 2 overdue rows, overflow 2; a Next-reminder-owned item counts in overflow;
  - recently done within 59 vs 61 min;
  - "more tomorrow" counts.
- **`DeskNextReminderTest`:**
  - R today → owned by the tile, skipped in rows, counted in overflow;
  - R tomorrow in the hero → collapse / next other;
  - missed today leads.
- **`DeskBriefLadderTest`:** the persona hits; the carry-over rung skipped; no duplicates; the 04:00 boundary; no recompose while visible.
- **`HomeViewResolverTest`:** stored / passed / not passed / write failure keeps the view.
- **`ChecklistFillItemCompletedAtTest`:**
  - false→true sets, true→true keeps, →false clears;
  - every `with*` preserves it;
  - `withReminderCleared` preserves it;
  - null is omitted from JSON (goldens unchanged).
- **`DeskUndoTest`:** a stale `opId` is ignored; restore after Remove/Resize/Move/AddPreset.
- **Room:** `MIGRATION_19_20` from the exported `19.json`.
- **`DeskSyncMergeTest`** (commonTest, a fake data source like `SyncRepositoryImplTest.FakeFirestore`):
  - LWW newer / older / equal;
  - PENDING_UPLOAD skips a remote snapshot;
  - first sign-in: no remote → upload; untouched seed → adopt silently; hand-edited → adopt + undo restores and marks pending;
  - an untouched seed is never uploaded before the reconcile;
  - unknown kind survives a round trip;
  - bindings: cloud id → local id, unresolved → `PendingChecklist` → `SourceGone` after a full pull;
  - a remote replace retires the undo `opId`.
- **`DeskTileSyncCodecTest`:**
  - `tilesJson` round trip; absent keys decode to defaults;
  - **a tile with an unknown field** (e.g. `"accent":"blue"` on a known `Today` tile) survives pull → local resize → push. The pushed object keeps `accent` and carries the new `size`;
  - a tile of an unknown kind survives pull → an unrelated local edit → push, byte-identical.
- **Android `AndroidFirestoreSyncDataSourceMappingTest`:** each `DeskSyncData` top-level key through `toMap()` and through `toDeskSyncData()`, plus absent-key defaults.
- **`DeskExampleTest`:**
  - each Q1 category resolves to an existing template;
  - first touch → one create call, then the touch applied (tick hits the `templateItemId` match);
  - Free limit → no create, tile still `Example`, `OpenChecklistLimit`;
  - Remove creates nothing;
  - a second touch during materialisation does not create twice.
- **`WidgetOfferGateTest`:** a shown flag blocks the other trigger; it is marked before showing.
- **`firestore.rules`:** owner read/write on `desk/main`; another uid denied; `deskId != 'main'` denied; oversized `tilesJson` denied (emulator or `firebase_validate_security_rules`).
- **TS:** `encode.test.ts` / `mutate.test.ts` — `toggleItem` sets/clears; a null `completedAt` is omitted.

ViewModel wiring, navigation and Composables are tested by the step 2 screenshot matrix and the emulator pass, not by unit tests (testing policy).

## 14. Work breakdown

| Step | Owner | Files (boundary) |
|---|---|---|
| 2 | `@compose-expert` | `presentation/desk/ui/**` (DeskScreen/Content, DeskGrid `Layout` + overlay tags, tiles × sizes, tile menu overlay, edit bar via `BottomChromeOverrideEffect` on Compact and inline at the 560dp column bottom on Medium/Expanded, gallery, export sheet UI, hint slots), the onboarding Q1/Q2 UI and the mini-Home component in `feature/onboarding/presentation/**`, strings in `core/designsystem` `strings.xml`, previews + the §12 matrix. While `voiceEditAvailable = false`: no "Change by voice" in the tile menu, the edit bar or the tile's a11y custom actions, and the edit bar with a tile selected shows Remove alone (resize stays on the handle and the menu); previews cover both values of the flag. Consumes the contract as is; a missing state or action goes back to feature-expert |
| 3 | `@android-platform-expert` | `composeApp/src/androidMain/.../widget/**` (receivers per kind, `SizeMode.Responsive` breakpoints, pin flow, configure activity, image checkboxes, the `DeskGlanceTrackRole` mapping, `WidgetRepository` with `completedAt`, server-side or deferred tick logging) |
| core | `@core-expert` | `core/datastore` keys from §5.2 + `home_view` resolver API; `core/common/api` evening constant + `AnalyticsEvents.Desk`; `feature/checklist`: `completedAt` field, `withChecked(checked, atMillis)`, `desk_tile` entity/DAO + `MIGRATION_19_20` |
| 4 | `@feature-expert` IMPLEMENT | `presentation/desk/**` (DeskViewModel, DeskRoute, DeskPacker impl, ladder, de-dup, Today rules, undo, `DeskRepository`), the `deskDayBuckets`/`deskTodaySummary` changes, tick call sites in §11.2, the shell wiring of `HomeView` (V2 first tab + `InboxHeader` segment), the Koin module. The `ItemDetailsSheet` on the desk needs the Inbox's item-action handling (reminder, note, attachments, move, delete): extract it from `InboxViewModel` into a shared holder used by both hosts — no third copy. Then REVIEW with fresh context |
| MCP | the main agent or a general-purpose agent with a brief | `mcp-server/src/{model,encode,mutate}.ts` + tests (§11.3); deploy the worker before or with the client release |
| sync: data | `@core-expert` | `feature/checklist`: `desk_state` / `desk_tile` entities + DAO, `FirestoreSyncDataSource` desk methods (iOS default = unsupported), `DeskSyncRepository` (push / pull / LWW / first-sign-in reconcile / binding resolution, auth listener as in `SyncRepositoryImpl`), `DeskSyncMergeTest`, `DeskTileSyncCodecTest`; the shared `widget_promo_shown` accessor in `core/datastore` |
| sync: Android | `@android-platform-expert` | `AndroidFirestoreSyncDataSource` desk methods + `DeskSyncData.toMap()` / `toDeskSyncData()` — both directions, every key — + mapping tests |
| sync: web | — (moved out) | **Not in this branch** (owner decision 13, 2026-11-29): the web is being rebuilt as a React SPA, and desk sync for the web is done there. Here `WasmFirestoreSyncDataSource` keeps the interface default "unsupported", like iOS |
| rules | the main agent (deploy) | `firestore.rules` block from §5.4. Validate, then `firebase deploy --only firestore:rules` **before** the first client build with desk sync reaches anyone (internal track and web preview included). Deploy account check per the project credentials config |
| 5 | voice — owner picks the approach at this step | after step 4, before the merge (owner answer 7). **Recommendation (not a decision):** desk tools on the existing `chat_agent` (L3), with tool calls such as `desk_move` / `desk_resize` / `desk_remove` / `desk_add`. The request carries a compact desk snapshot (tile ids, kinds, titles, sizes, order); the client applies each tool call through `DeskPacker` and the same edit ops, so undo, tags and sync come for free. Inputs the decision must settle: credits (a `chat_agent` turn costs credits, while the design says moving, resizing and removing are always free), speech-to-text path, the op log / transcript UI (`DeskVoiceUi`), and flipping `voiceEditAvailable` to true. Owners then: CF tools — main agent / general-purpose; VM + contract — `@feature-expert`; sheet UI — `@compose-expert` |

Order: core + sync data → (2 ∥ 3 ∥ sync Android) → 4 → rules deploy before any build with sync goes out → 5 → merge (owner's word). The MCP change can ship any time before the client release.

## OPEN_QUESTIONS (owner)

None open. The first five were answered on 2026-11-29 (owner answers 5–9, §0). The voice approach is decided at step 5, by the owner's own plan.

## Risks

- **`withChecked` signature change** touches every call site in §11.2 and their tests. A missed site leaves `completedAt` null, so the item never shows as done today. The final grep of `checked` writes is part of IMPLEMENT acceptance.
- **Step 0 tests are rewritten** under the owner's changed rules (evening 20, overdue in Today). The IMPLEMENT report must list each case and its reason so the change does not read as weakening.
- **`ItemDetailsSheet` as a third host** — extracting the item actions out of `InboxViewModel` is the largest refactor in v1 and touches a production screen; Inbox regression goes through the emulator flow `tests/device-flows/step0-regression.sh`.
- **Today reads every list's default fill.** The cost grows with lists × items. One combined Room flow, mapped off the main thread; no per-tile queries.
- **MCP and client lockstep:** a client that sets `completedAt` while MCP does not model it is safe (`extra` keeps it). An MCP toggle without the update leaves a stale `completedAt` on uncheck. Deploy the MCP worker first.
- **Layout sync:**
  - Whole-document last-write-wins drops the losing device's concurrent edits by design. The `UpdatedFromAnotherDevice` message is the only signal.
  - Client clocks drive `updatedAt`, as for checklists, so a device with a skewed clock can win or lose unfairly. Accepted, consistent with the existing sync.
  - The rules deploy must precede any synced build, or every desk read and write fails with permission-denied.
- **The Android manual map** is the known trap: a top-level `DeskSyncData` key added to one direction only is dropped silently. The per-key, per-direction mapping test is the gate.
- **Example materialisation** depends on reading templates from `feature/home` (the dependency note in §9.1) and on reusing the gallery's creation path. A desk-local creation shortcut would bypass the Free limit check.
- **Home default resolve order:** if any code path marks onboarding passed before the resolve runs, a new install lands on Inbox. The resolve must sit in the splash gate, ahead of onboarding.
