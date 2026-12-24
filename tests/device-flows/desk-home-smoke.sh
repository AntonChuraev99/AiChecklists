#!/usr/bin/env bash
# flow:       desk-home-smoke
# checks:     Home desk (Inbox "Home" toggle): the desk opens and survives a cold start; "once on Home"
#             (FEATURE_SPEC §4.2): the sole task due today is a Today ROW with a circle ("1 thing left
#             today", "0 of 1 done"), Next reminder does not show it and no "N more today"; ticking the
#             Today row strikes it ("1 of 1 done", "All done today", checked in the Inbox list);
#             unticking it unchecks it in the Inbox list; Back in Edit Home: tile menu open -> Back closes
#             only the menu -> Back leaves Edit Home, app still in the foreground; Edit Home: resize
#             Projects -> "Widget resized", remove Week ahead -> Undo brings it back, Add widget >
#             Checklist > Grocery List adds a tile with that list's rows; edits survive force-stop + cold
#             start; scrolled to the end, nothing of the app is laid out under the status bar
# start:      any user past onboarding, v2 layout, Inbox has NO task rows, nothing else due today, a list named "Grocery List"
#             with unchecked rows, desk Projects tile at its default size (Small) and Week ahead present,
#             no "Grocery List" tile on the desk, free-plan reminder slot available; clock < 23:00
# requires:   debug build (testTagsAsResourceId: desk_* ids); Inbox item rows still have no text in the tree
# restores:   deletes its task, removes the Grocery List tile, Projects back to Small, view back to List
# last-green: see tests/device-flows/README.md
#
# Run from the repo root: DEVICE=<serial> APP=com.antonchuraev.aichecklists bash tests/device-flows/desk-home-smoke.sh

source "$(dirname "$0")/_analyze-common.sh"

ROW_BODY='class=android.view.View,longclickable=true,checkable=false'
TS="$(date +%H%M%S)"
TASK="dk $TS"

tap_first() { android input tap "$1" --match=first --wait="$WAIT_MS" --device="$DEVICE" >&2; }
expect_id() { expect "\"resource-id\":\"$1\"" "${2:-10}"; }
checked_id() { printf '"resource-id":"%s"[^{}]*"state":\\["CHECKED"\\]' "$1"; }

# Edit Home: open a tile's menu by its options tag. Since iteration 17 the tag is per instance,
# `desk_tile_<kind>_<tileId>_options`; `id=` matches a substring, so the `desk_tile_<kind>_` prefix
# selects the tile of that kind (no kind name is a prefix of another). The "<Tile> widget options"
# content-desc sits on a child node, not on the tagged clickable one, so it cannot be combined into the
# selector; each kind used here has exactly one tile on the desk (precondition: no other Checklist tile).
tile_options_re() { printf '"resource-id":"desk_tile_%s_[0-9]+_options"' "$1"; }
tap_tile_options() {
  tap "id=desk_tile_$1_"
  expect_text "Remove from Home"
}

show_home() { tap 'id=desk_view_toggle_home'; expect_text "Today"; expect_id desk_more_options; }
show_list() { tap 'id=desk_view_toggle_list'; expect '"text":"[0-9]+ tasks?"'; }
# The desk header (More options) and the Edit Home header (Done) scroll with the tiles, and a newly added
# tile scrolls itself into view: a half-hidden header button has its tree centre under the status bar,
# where a tap never reaches the app. Fling back to the top before tapping either of them.
scroll_to_top() { for _ in 1 2 3; do adb -s "$DEVICE" shell input swipe 540 700 540 1900 200; done; sleep 1; }
enter_edit() {
  scroll_to_top
  tap 'id=desk_more_options'; tap 'text=/^Edit Home$/'; expect_text "Rearranges each morning"; }
leave_edit() { scroll_to_top; tap 'id=desk_edit_done'; expect_gone '"text":"Rearranges each morning"'; }

# Cold start: the app opens on whichever view was last chosen.
cold_start() {
  launch
  for _ in $(seq 1 15); do
    sleep 1
    dismiss_sheets
    if _layout | grep -qE '"content-desc":"(More options|[0-9]+ credits)"'; then return 0; fi
  done
  echo "app did not reach Inbox / desk" >&2; return 1
}

app_in_foreground() {
  adb -s "$DEVICE" shell dumpsys window | tr -d '\r' | grep -E 'mCurrentFocus=' | grep -q "$APP/"
}

# Status bar bottom = bottom edge of the SYSTEM window. The desk's scroll container (which clips the tiles)
# must start at or below it. Individual tile nodes are NOT checked: a half-scrolled tile reports its
# unclipped bounds (top above the viewport) even though nothing is drawn there — the frame is the visual proof.
assert_nothing_under_status_bar() {
  local tree sb top
  tree="$(_layout)"
  sb="$(grep -oE '"type":"SYSTEM","layer":[0-9]+,"bounds":"\[0,0\]\[[0-9]+,[0-9]+\]"' <<<"$tree" | head -1 | sed -E 's/.*\]\[[0-9]+,([0-9]+)\]"$/\1/')"
  top="$(sed 's/.*"type":"APPLICATION"//' <<<"$tree" | grep -oE '"interactions":\["SCROLLABLE"\],"bounds":"\[[0-9]+,[0-9]+\]' \
          | sed -E 's/.*"bounds":"\[[0-9]+,([0-9]+)\]$/\1/' | sort -n | head -1)"
  echo "status bar bottom=$sb desk scroll container top=$top" >&2
  [[ -n $sb && -n $top && $top -ge $sb ]]
}

step "Precondition: clock before 23:00"
[[ $(adb -s "$DEVICE" shell date +%H | tr -d '\r') -lt 23 ]]

step "Open app -> Inbox list"
cold_start
if _layout | grep -qE "$(checked_id desk_view_toggle_home)"; then show_list; fi
expect_text "Ask Gisti or add a task"
expect '"text":"[0-9]+ tasks?"'

step "Precondition: Inbox has no task rows"
expect_gone '"class":"android.widget.CheckBox"' 3

step "Add a task with a reminder in 1 hour"
tap 'text=/^Add task$/'
expect_text "Or create a checklist from:"
type_into 'class=android.widget.EditText' "$TASK"
tap 'desc=/^Add item$/'
expect_text "1 task"
key back
_layout | grep -q '"text":"Or create a checklist from:"' && key back
expect_gone '"text":"Or create a checklist from:"'
tap_first "$ROW_BODY"
expect_text "$TASK"
tap 'text=/^Reminder$/'
tap 'text=/^Once$/'
tap 'text=/^In 1 hour$/'
expect '"text":"[A-Z][a-z]{2} [0-9]{1,2}, [0-9]{2}:[0-9]{2}"'
key back
expect_gone '"content-desc":"Close sheet"'

step "Toggle -> Home desk; the sole today task is a Today row, not Next reminder"
show_home
expect '"text":"1 thing left today"'
expect_text "0 of 1 done"
expect '"resource-id":"desk_today_row_[^"]+_check"'
ROW_ID="$(_layout | grep -oE '"resource-id":"desk_today_row_[^"]+_check"' | sed -E 's/.*:"(.*)"$/\1/' | sort -u)"
[[ $(wc -l <<<"$ROW_ID") -eq 1 ]] || { echo "want exactly one Today row, got: $ROW_ID" >&2; false; }
echo "today row: $ROW_ID" >&2
expect_gone "$(checked_id "$ROW_ID")" 2                     # a circle, not ticked
expect_gone "\"content-desc\":\"Mark $TASK done\"" 2       # Next reminder does not repeat the Today row
expect_gone '"text":"[0-9]+ more today"' 2                  # nothing hidden behind "N more today"
mkdir -p "$OUT"
android screen capture --device="$DEVICE" --output="$OUT/$FLOW-desk.png" >/dev/null

step "Cold start keeps the desk"
cold_start
expect_id "$ROW_ID"
expect_text "0 of 1 done"

step "Tick the Today row -> struck CHECKED row, 1 of 1 done, All done today"
tap "id=$ROW_ID"
expect "$(checked_id "$ROW_ID")"
expect_text "1 of 1 done"
expect_text "All done today"   # the only today task is done (precondition: no other today tasks)
android screen capture --device="$DEVICE" --output="$OUT/$FLOW-today-tick.png" >/dev/null
# The struck row's title is not a separate node in the tree (CheckBox + clickable View only).

step "Inbox list shows the task checked"
show_list
expect_text "0 tasks"
expect '"class":"android.widget.CheckBox","interactions":\[[^]]*\],"state":\["CHECKED"\]'

step "Desk: untick the struck Today row -> unchecked in Inbox"
show_home
tap "id=$ROW_ID,checked=true"
expect_gone "$(checked_id "$ROW_ID")"
show_list
expect_text "1 task"
expect_gone '"class":"android.widget.CheckBox","interactions":\[[^]]*\],"state":\["CHECKED"\]' 3

step "Back in Edit Home: menu -> Back closes only the menu -> Back leaves edit, app stays"
show_home
enter_edit
tap_tile_options projects
key back
expect_gone '"text":"Remove from Home"'
expect_text "Rearranges each morning"
expect_id desk_edit_done
key back
expect_gone '"text":"Rearranges each morning"'
expect_id desk_more_options
expect_id desk_view_toggle_home
app_in_foreground

step "Edit Home: resize Projects to Large"
enter_edit
tap_tile_options projects
tap 'text=/^Resize$/'
tap 'text=/^Large$/'
expect '"text":"[^"]+ resized"'

step "Edit Home: remove Week ahead, Undo brings it back"
tap_tile_options week_ahead
tap 'text=/^Remove from Home$/'
expect '"text":"[^"]+ removed"'
expect_gone "$(tile_options_re week_ahead)"
tap 'text=/^Undo$/'
expect "$(tile_options_re week_ahead)" 10

step "Edit Home: Add widget > Checklist > Grocery List"
tap 'id=desk_add_widget'
expect_text "Add a widget"
tap 'text=/^Checklist$/'
expect_text "One list, ticked right here."
tap 'text=/^Large$/'
tap 'text=/^Add$/'
tap 'text=/^Grocery List$/'
expect_text "Grocery List added"
expect_text "Milk"
expect_desc "Grocery List widget options"
leave_edit

step "Cold start keeps the edits"
cold_start
expect_id desk_more_options
android input scroll 'scrollable=true' --until='text=/^Grocery List$/' --dir=down --device="$DEVICE" >&2
expect_text "Grocery List"
expect '"text":"[0-9]+ open"'          # Large Projects lists projects with "N open"
expect '"content-desc":"Open [A-Z][a-z]{2} [0-9]+, '
android screen capture --device="$DEVICE" --output="$OUT/$FLOW-after-restart.png" >/dev/null

step "Scroll the desk to the end: nothing under the status bar"
for _ in 1 2 3 4; do adb -s "$DEVICE" shell input swipe 540 1700 540 500 300; done
sleep 1
expect_gone '"resource-id":"desk_more_options"' 3   # header scrolled away -> we really are scrolled
assert_nothing_under_status_bar
android screen capture --device="$DEVICE" --output="$OUT/$FLOW-desk-scrolled.png" >/dev/null

step "Restore: remove the Grocery List tile, Projects back to Small"
enter_edit
expect_desc "Grocery List widget options"
tap_tile_options checklist
tap 'text=/^Remove from Home$/'
expect '"text":"[^"]+ removed"'
expect_gone '"content-desc":"Grocery List widget options"'
tap_tile_options projects
tap 'text=/^Resize$/'
tap 'text=/^Small$/'
expect '"text":"[^"]+ resized"'
leave_edit

step "Restore: delete the task, view back to List"
show_list
tap_first "$ROW_BODY"
tap 'text=/^Delete item$/'
expect_gone '"content-desc":"Close sheet"'
expect_text "0 tasks"

echo "PASS $FLOW" >&2
