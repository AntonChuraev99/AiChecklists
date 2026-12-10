#!/usr/bin/env bash
# flow:       desk-reverify
# checks:     owner-reported Home Deck defects of 2026-12-10 stay fixed:
#             (1) a Projects tile lists at least one project row ("N open"), not only "N more projects";
#             (4) Today "+ Add for today" really opens the capture dock (field "Add a task" + "Or create a
#                 checklist from:"), Back closes it and lands on the DESK with the List/Home toggle (Home
#                 checked); the same for "Add reminder" of an empty Next reminder when it is on screen;
#                 force-stop + cold start keeps the desk;
#             Back order: tile menu (long-press on an empty part of a tile) -> Back closes only the menu;
#             Edit Home: tile menu -> Back closes the menu -> Back leaves Edit Home, app stays in front;
#             (5) More options > Add widget > Checklist > Square > a list adds a tile whose header shows
#                 "<done>/<total>" and at least one row (no "N more" without rows); the flow removes it.
#             Frames for visual review (truncation, bands, drop zones): build/device-flows/desk-reverify-*.png
# start:      any user past onboarding, v2 layout, Home desk supported (debug build), a Projects tile, a Quick capture tile and a
#             Today tile on the desk, a checklist named $LIST (default "Grocery List") with unchecked rows
#             (other tiles for the same list are fine: the flow removes the one with the highest tile id)
# requires:   debug build (testTagsAsResourceId: desk_* ids); emulator or phone with the Pixel-style IME
# restores:   removes the Checklist tile it added; Home stays the desk
# last-green: see tests/device-flows/README.md
#
# Run from the repo root: DEVICE=<serial> APP=com.antonchuraev.aichecklists bash tests/device-flows/desk-reverify.sh
# Optional: LIST="<checklist name>"

source "$(dirname "$0")/_analyze-common.sh"

LIST="${LIST:-Grocery List}"

expect_id() { expect "\"resource-id\":\"$1\"" "${2:-10}"; }
desk_shown() { expect '"resource-id":"desk_view_toggle_home"[^{}]*"state":\["CHECKED"\]' "${1:-10}"; }
shot() { mkdir -p "$OUT"; android screen capture --device="$DEVICE" --output="$OUT/$FLOW-$1.png" >/dev/null; }
scroll_to_top() { for _ in 1 2 3 4 5; do adb -s "$DEVICE" shell input swipe 540 700 540 1900 150; done; sleep 1; }
app_in_foreground() {
  adb -s "$DEVICE" shell dumpsys window | tr -d '\r' | grep -E 'mCurrentFocus=' | grep -q "$APP/"
}
# Centre "x y" of the first node whose JSON object matches ERE $1.
node_center() {
  _layout | grep -oE '\{[^{}]*\}' | grep -E "$1" | head -1 \
    | grep -oE '"center":"\[[0-9]+,[0-9]+\]"' | grep -oE '[0-9]+' | tr '\n' ' '
}
# Back until the desk toggle shows (IME first, then the dock); at most 3 presses.
back_to_desk() {
  for _ in 1 2 3; do
    if _layout | grep -qE '"resource-id":"desk_view_toggle_home"[^{}]*"state":\["CHECKED"\]'; then return 0; fi
    key back; sleep 1
  done
  desk_shown 5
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

step "Cold start -> Home desk"
cold_start
if ! _layout | grep -qE '"resource-id":"desk_view_toggle_home"[^{}]*"state":\["CHECKED"\]'; then
  tap 'id=desk_view_toggle_home'
fi
desk_shown
scroll_to_top
shot desk-top

step "(1) Projects tile shows a project row"
android input scroll 'scrollable=true' --until='text=/^[0-9]+ open$/' --dir=down --device="$DEVICE" >&2 || true
expect '"text":"[0-9]+ open"'
shot projects
scroll_to_top

step "(4) Today '+ Add for today' opens the dock; Back -> desk with the toggle"
# A Wide Today with one task has no "+ Add for today" footer: the round "+" in its header (desk_today_add,
# desc "Add for today") takes over.
if _layout | grep -q '"resource-id":"desk_today_add"'; then
  tap 'id=desk_today_add'
else
  tap 'text=/^Add for today$/'
fi
expect_text "Or create a checklist from:"
expect_text "Add a task"
shot add-for-today-dock
back_to_desk
expect_id desk_more_options
expect_gone '"text":"Or create a checklist from:"' 3

step "(4) Empty Next reminder 'Add reminder' -> dock -> Back -> desk (when the empty state is on screen)"
android input scroll 'scrollable=true' --until='text=/^Add reminder$/' --dir=down --device="$DEVICE" >/dev/null 2>&1 || true
if _layout | grep -q '"text":"Add reminder"'; then
  shot next-reminder-empty
  tap 'text=/^Add reminder$/'
  expect_text "Or create a checklist from:"
  back_to_desk
else
  echo "no empty Next reminder on the desk — step skipped" >&2
fi

step "(4) Force-stop + cold start keeps the desk"
cold_start
desk_shown

step "Back order: tile menu by long-press -> Back closes only the menu"
scroll_to_top
android input scroll 'scrollable=true' --until='text=/^New checklist from$/' --dir=down --device="$DEVICE" >/dev/null 2>&1 || true
# Long-press on the Quick capture title: it has no click of its own. Headers of Checklist / Projects tiles
# DO have one, and a long-press there opens the list / the Projects tab (defect reported 2026-12-10).
# `scroll --until` returns while the list may still settle: the title can be under the dock (bottom > 1999) for a
# moment. Re-read up to 5 times; a short swipe up if it stays below the dock.
for _ in 1 2 3 4 5; do
  sleep 1
  set -- $(node_center '"text":"New checklist from","bounds":"\[[0-9]+,[0-9]+\]\[[0-9]+,(1[0-9]{3}|[2-9][0-9]{2})\]"')
  [[ -n ${1:-} ]] && break
  adb -s "$DEVICE" shell input swipe 540 1500 540 1100 400
done
[[ -n ${1:-} ]] || { echo "Quick capture tile title not on screen" >&2; false; }
adb -s "$DEVICE" shell input swipe "$1" "$2" "$1" "$2" 1200
expect_text "Remove from Home"
key back
expect_gone '"text":"Remove from Home"' 5
app_in_foreground
scroll_to_top
desk_shown

step "Back order in Edit Home: menu -> Back -> Back leaves edit, app stays"
scroll_to_top
tap 'id=desk_more_options'
tap 'text=/^Edit Home$/'
expect_id desk_edit_done
shot edit-home
# Any Projects tile will do (there may be several): the first in layout order.
# Its options button (desk_tile_projects_<id>_options): the tile container itself is desk_tile_projects_<id>
# since 2026-12-10, and a tap on it in edit mode opens no menu.
android input tap 'id=/^desk_tile_projects_[0-9]+_options$/' --match=first --wait="$WAIT_MS" --device="$DEVICE" >&2
expect_text "Remove from Home"
key back
expect_gone '"text":"Remove from Home"' 5
expect_id desk_edit_done
key back
# The Edit Home header scrolls away; its pinned "Add widget" bar does not — that is the edit-mode marker.
expect_gone '"resource-id":"desk_add_widget"' 5
app_in_foreground
scroll_to_top
desk_shown

step "(5) Add widget > Checklist > Square > $LIST -> sane tile"
scroll_to_top
tap 'id=desk_more_options'
tap 'text=/^Add widget$/'
expect_text "Add a widget"
# The gallery reopens with the last expanded kind: tapping an expanded title collapses it.
_layout | grep -q '"text":"One list, ticked right here."' || tap 'text=/^Checklist$/'
expect_text "One list, ticked right here."
tap 'text=/^Square$/'
tap 'text=/^Add$/'
tap "text=/^${LIST}\$/"
expect_text "$LIST added"
sleep 1
# The new tile scrolls itself into view. Its block in the tree: the "$LIST" title, "D/T", then row checkboxes
# (a Progress tile for the same list has a title and "D/T" but no rows).
BLOCK="$(_layout | grep -oE '\{[^{}]*\}' | awk -v t="\"text\":\"$(_json_str "$LIST")\"" '
  index($0, t) { on = 1; print; next }
  on && /"resource-id":"desk_checklist_row_/ { print; next }
  on && /"text":"[0-9]+\/[0-9]+"/ { print; next }
  on && /"text":"/ { print; on = 0 }')"
grep -qE '"text":"[0-9]+/[0-9]+"' <<<"$BLOCK" || { echo "no D/T count on the $LIST tile" >&2; false; }
grep -qE '"resource-id":"desk_checklist_row_[^"]+_check"' <<<"$BLOCK" || { echo "no rows on the $LIST tile" >&2; false; }
if grep -qE '"text":"[0-9]+ more"' <<<"$BLOCK" && ! grep -qE '"resource-id":"desk_checklist_row_' <<<"$BLOCK"; then
  echo "'N more' without rows" >&2; false
fi
shot checklist-added

step "Restore: remove the added Checklist tile"
scroll_to_top
tap 'id=desk_more_options'
tap 'text=/^Edit Home$/'
expect_id desk_edit_done
# Tile ids only grow: the tile just added has the highest id on the desk. Collect ids over the whole page.
IDS=""; PREV=""
for _ in $(seq 1 14); do
  CUR="$(_layout)"
  IDS="$IDS $(grep -oE '"resource-id":"desk_tile_[a-z_]+_[0-9]+_options"' <<<"$CUR" | grep -oE 'desk_tile_[a-z_]+_[0-9]+' | tr '\n' ' ')"
  [[ "$CUR" == "$PREV" ]] && break
  PREV="$CUR"
  adb -s "$DEVICE" shell input swipe 540 1700 540 900 300
  sleep 1
done
NEW_TAG="$(tr ' ' '\n' <<<"$IDS" | grep . | awk -F_ '{ print $NF " " $0 }' | sort -n | tail -1 | cut -d' ' -f2)"
echo "newest tile: $NEW_TAG" >&2
[[ $NEW_TAG == desk_tile_checklist_* ]] || { echo "the newest tile is not a Checklist tile: $NEW_TAG" >&2; false; }
scroll_to_top
android input scroll 'scrollable=true' --until="id=${NEW_TAG}_options" --dir=down --device="$DEVICE" >/dev/null 2>&1 || true
expect_desc "$LIST widget options"
tap "id=${NEW_TAG}_options"
tap 'text=/^Remove from Home$/'
expect '"text":"[^"]+ removed"'
scroll_to_top
tap 'id=desk_edit_done'
expect_gone '"resource-id":"desk_edit_done"' 5
desk_shown

echo "PASS $FLOW" >&2
