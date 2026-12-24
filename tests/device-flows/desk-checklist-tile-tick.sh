#!/usr/bin/env bash
# flow:       desk-checklist-tile-tick
# checks:     ticking a row on a desk Checklist tile when the tile keeps other unchecked rows: the app stays in
#             the foreground (no IndexOutOfBoundsException in ChecklistTile, found 2026-12-10), the tile header
#             count goes from "D/T" to "D+1/T", the ticked row leaves the tile; then the flow unticks the item
#             in the list detail (restore) and checks the desk count is back to "D/T"
# start:      any user past onboarding, v2 layout, Home desk, a Checklist tile on the desk for $LIST that shows
#             at least 2 unchecked rows (default list "QA Five", 5 items, none checked); no other CHECKED item
#             in $LIST (the restore unticks the first checked one)
# requires:   debug build (testTagsAsResourceId: desk_* ids)
# restores:   unticks the item in the list detail
# last-green: see tests/device-flows/README.md
#
# Run from the repo root: DEVICE=<serial> APP=com.antonchuraev.aichecklists bash tests/device-flows/desk-checklist-tile-tick.sh
# Optional: LIST="<checklist name>"

source "$(dirname "$0")/_analyze-common.sh"

LIST="${LIST:-QA Five}"

app_in_foreground() {
  adb -s "$DEVICE" shell dumpsys window | tr -d '\r' | grep -E 'mCurrentFocus=' | grep -q "$APP/"
}
on_fail_extra() {
  adb -s "$DEVICE" logcat -d -b crash > "$OUT/$FLOW-fail-crash.txt" 2>/dev/null || true
}
cold_start() {
  launch
  for _ in $(seq 1 15); do
    sleep 1
    dismiss_sheets
    if _layout | grep -qE '"resource-id":"desk_view_toggle_(home|list)"'; then return 0; fi
  done
  echo "app did not reach the Home tab" >&2; return 1
}
# The "D/T" count right of the tile title: first "n/m" text after the title node in the tree.
tile_count() {
  _layout | grep -oE '\{[^{}]*\}' | grep -A3 -F "\"text\":\"$(_json_str "$LIST")\"" \
    | grep -oE '"text":"[0-9]+/[0-9]+"' | head -1 | grep -oE '[0-9]+/[0-9]+'
}

step "Cold start -> Home desk, scroll to the $LIST Checklist tile"
adb -s "$DEVICE" logcat -b crash -c
cold_start
if ! _layout | grep -qE '"resource-id":"desk_view_toggle_home"[^{}]*"state":\["CHECKED"\]'; then
  tap 'id=desk_view_toggle_home'
fi
# Row checkboxes of the $LIST Checklist tile: they follow its title and "D/T" count in the tree, up to the
# next node with text (next tile). The same title can also head a Progress tile (e.g. in the Morning brief)
# whose block has no rows — that block yields nothing.
tile_rows() {
  _layout | grep -oE '\{[^{}]*\}' | awk -v t="\"text\":\"$(_json_str "$LIST")\"" '
    index($0, t) { on = 1; next }
    on && /"text":"[0-9]+\/[0-9]+"/ { next }
    on && /"resource-id":"desk_checklist_row_[^"]+_check"/ { print; next }
    on && /"text":"/ { on = 0 }' | grep -oE 'desk_checklist_row_[^"]+_check' || true
}
ROWS=""
for _ in 1 2 3 4 5 6 7 8; do
  ROWS="$(tile_rows)"
  N="$(grep -c . <<<"$ROWS" || true)"
  (( N >= 2 )) && break
  adb -s "$DEVICE" shell input swipe 540 1600 540 1000 400
  sleep 1
done
BEFORE="$(tile_count)"
[[ -n $BEFORE ]] || { echo "no D/T count next to $LIST" >&2; false; }
D=${BEFORE%/*}; T=${BEFORE#*/}
echo "tile count before: $BEFORE, rows on the tile: $N" >&2

step "Precondition: the tile shows at least 2 unchecked rows"
(( N >= 2 )) || { echo "need >= 2 unchecked rows on the $LIST tile" >&2; false; }
# Tick rows one by one until one is left: on a Square tile every tick drops a row line, on a Large tile
# (two rows per line) every second one does — the crash of 2026-12-10 came exactly when the line count
# shrank while the tile still had rows (IndexOutOfBounds at DeskTiles.kt ChecklistTile, lines[i]).
TICKED=0
while (( N - TICKED >= 2 )); do
  step "Tick the last row of the tile (#$((TICKED + 1))) -> app stays, count $((D + TICKED + 1))/$T, row leaves"
  LAST="$(tile_rows | tail -1)"
  [[ -n $LAST ]] || { echo "no row left on the tile" >&2; false; }
  tap "id=$LAST"
  sleep 2
  app_in_foreground || { echo "app left the foreground after the tick (crash?)" >&2; adb -s "$DEVICE" logcat -d -b crash | grep -E 'FATAL|Exception|DeskTiles' | head -5 >&2; false; }
  TICKED=$((TICKED + 1))
  expect "\"text\":\"$((D + TICKED))/$T\""
  expect_gone "\"resource-id\":\"$LAST\"" 5
done
mkdir -p "$OUT"; android screen capture --device="$DEVICE" --output="$OUT/$FLOW-ticked.png" >/dev/null

step "Restore: open $LIST, untick $TICKED item(s)"
# The title may show twice (Checklist tile + a Progress tile): both open the list.
android input tap "text=/^${LIST}\$/" --match=first --wait="$WAIT_MS" --device="$DEVICE" >&2
expect '"text":"[0-9]+ left · [0-9]+ of [0-9]+ done"'
for i in $(seq 1 "$TICKED"); do
  android input tap 'class=android.widget.CheckBox,checked=true' --match=first --wait="$WAIT_MS" --device="$DEVICE" >&2
  expect "\"text\":\"$((T - D - TICKED + i)) left · $((D + TICKED - i)) of $T done\""
done
key back
expect "\"text\":\"$D/$T\""

echo "PASS $FLOW" >&2
