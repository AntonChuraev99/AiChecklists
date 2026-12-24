#!/usr/bin/env bash
# flow:       step0-regression
# checks:     v2 bottom plate on every tab (content ends above it, hidden on a pushed route, back after
#             capture dock / back), ItemDetailsSheet rows open and close (Inbox host), left-30% checkbox
#             toggle, checklist-header progress ring 0 / partial / complete updates on toggle
# start:      any signed-in-or-anonymous user past onboarding, v2 layout, Inbox has NO task rows
#             (the flow adds two tasks of its own and deletes them at the end); device clock < 23:00
#             (the "In 1 hour" reminder must land in Calendar > Today)
# requires:   debug build; Inbox rows have no tags — selectors are text / content-desc / class; only the
#             Inbox view toggle is used by id (desk_view_toggle_list) when the Inbox opens on the Home desk
# last-green: see tests/device-flows/README.md
#
# Run from the repo root: DEVICE=<serial> APP=com.antonchuraev.aichecklists bash tests/device-flows/step0-regression.sh
# Ring COLOUR is not in the a11y tree: the complete-state frame is saved to $OUT/step0-regression-ring-complete.png
# for a visual check (expected: tertiary teal stroke + check).

source "$(dirname "$0")/_analyze-common.sh"

# Item rows in Inbox / checklist detail carry no text in the tree: the left 30% is a CheckBox node, the
# right 70% a long-clickable View. With only this flow's two tasks on screen, --match=first is stable
# (rows render in insertion order; precondition below guarantees nothing else matches).
tap_first() { android input tap "$1" --match=first --wait="$WAIT_MS" --device="$DEVICE" >&2; }
ROW_BODY='class=android.view.View,longclickable=true,checkable=false'
PLATE='"text":"Ask Gisti or add a task"'
TS="$(date +%H%M%S)"
TASK_A="s0 a $TS"
TASK_B="s0 b $TS"

# Content must end at or above the plate's top edge (the shell consumes plateHeight as an inset).
assert_content_above_plate() {
  local tree sb="" pt=""
  tree="$(_layout)"
  # Lowest bottom edge of any scroll container: "interactions":["SCROLLABLE"],"bounds":"[L,T][R,B]" -> B
  sb="$(grep -oE '"interactions":\["SCROLLABLE"\],"bounds":"\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]"' <<<"$tree" \
        | sed -E 's/.*,([0-9]+)\]"$/\1/' | sort -n | tail -1)"
  # Plate top = top edge of the "Attach a file" button inside the plate.
  pt="$(grep -oE '"content-desc":"Attach a file","bounds":"\[[0-9]+,[0-9]+\]' <<<"$tree" \
        | sed -E 's/.*,([0-9]+)\]$/\1/' | head -1)"
  echo "scroll bottom=$sb plate top=$pt" >&2
  [[ -n $sb && -n $pt && $sb -le $pt ]]
}

step "Precondition: device clock before 23:00"
[[ $(adb -s "$DEVICE" shell date +%H | tr -d '\r') -lt 23 ]]

step "Open app -> Inbox with the v2 plate"
open_inbox_list   # Home may be the desk: switch to the Inbox list first
expect "$PLATE" 10
expect_desc "Voice input"
expect_desc "Voice call with Gisti"
expect_desc "Attach a file"

step "Precondition: Inbox has no task rows"
expect_gone '"class":"android.widget.CheckBox"' 3

step "Tab Calendar: plate stays"
tap 'text=/^Calendar$/'
expect_text "Today"
expect "$PLATE"

step "Tab Projects: plate stays, list ends above the plate"
tap 'text=/^Projects$/'
expect '"text":"[0-9]+ projects?"'
expect "$PLATE"
for _ in 1 2 3; do adb -s "$DEVICE" shell input swipe 540 1700 540 500 300; done
assert_content_above_plate

step "Tab Overview: plate stays, list ends above the plate"
tap 'text=/^Overview$/'
expect_text "Settings"
for _ in 1 2; do adb -s "$DEVICE" shell input swipe 540 1700 540 500 300; done
expect '"text":"Version [0-9.]+"'
assert_content_above_plate

step "Tab Inbox -> capture dock: add two tasks"
tap 'text=/^Inbox$/'   # Overview has no other "Inbox" text
expect '"text":"[0-9]+ tasks?"'
tap 'text=/^Add task$/'
expect_text "Or create a checklist from:"
expect_gone "$PLATE" 5
type_into 'class=android.widget.EditText' "$TASK_A"
tap 'desc=/^Add item$/'
expect_text "1 task"
type_into 'class=android.widget.EditText' "$TASK_B"
tap 'desc=/^Add item$/'
expect_text "2 tasks"

step "Close capture dock: plate returns"
key back
_layout | grep -q '"text":"Or create a checklist from:"' && key back
expect_gone '"text":"Or create a checklist from:"'
expect "$PLATE"

step "Inbox: left 30% toggles the checkbox"
tap_first 'class=android.widget.CheckBox,checked=false'
expect_text "1 task"
tap_first 'class=android.widget.CheckBox,checked=true'
expect_text "2 tasks"

step "Inbox: right 70% opens ItemDetailsSheet with all rows"
tap_first "$ROW_BODY"
expect_desc "Close sheet"
expect "\"text\":\"s0 [ab] $TS\""
for t in "Reminder" "Note" "Attachments" "Mark as important" "Move to project" "Delete item"; do expect_text "$t" 3; done
expect_desc "Add image" 3
expect_desc "Add file" 3

step "Sheet: Reminder picker (Once / Repeat) -> set In 1 hour"
tap 'text=/^Reminder$/'
expect_text "Once"
tap 'text=/^Repeat$/'
expect_text "Every day"
tap 'text=/^Once$/'
tap 'text=/^In 1 hour$/'
expect_text "Delete item"
expect '"text":"[A-Z][a-z]{2} [0-9]{1,2}, [0-9]{2}:[0-9]{2}"'

step "Sheet: Note dialog opens and cancels"
tap 'text=/^Note$/'
expect_text "Save"
tap 'text=/^Cancel$/'
expect_text "Delete item"

step "Sheet: priority toggles"
tap 'text=/^Mark as important$/'
expect_text "Remove importance"
tap 'text=/^Remove importance$/'
expect_text "Mark as important"

step "Sheet: Move picker opens and backs out"
tap 'text=/^Move to project$/'
expect_text "Move to"
key back
expect_text "Delete item"

step "Sheet closes by back"
key back
expect_gone '"content-desc":"Close sheet"'
expect "$PLATE"

step "Sheet closes by swipe down"
tap_first "$ROW_BODY"
expect_desc "Drag handle"
android input swipe 'desc=/^Drag handle$/' --dir=down --distance=0.8 --device="$DEVICE" >&2
expect_gone '"content-desc":"Close sheet"'

step "Calendar > Today -> Inbox checklist detail (pushed route hides the plate)"
tap 'text=/^Calendar$/'
tap "desc=/s0 [ab] $TS in Inbox\$/"
expect_desc "Progress: 0 of 2 done"
expect_gone "$PLATE" 5
expect_text "Add a task"

step "Progress ring: partial -> complete -> zero"
tap_first 'class=android.widget.CheckBox,checked=false'
expect_desc "Progress: 1 of 2 done"
tap_first 'class=android.widget.CheckBox,checked=false'
expect_desc "Progress: 2 of 2 done"
expect_text "All done!"
mkdir -p "$OUT"
android screen capture --device="$DEVICE" --output="$OUT/$FLOW-ring-complete.png" >/dev/null
tap_first 'class=android.widget.CheckBox,checked=true'
expect_desc "Progress: 1 of 2 done"
tap_first 'class=android.widget.CheckBox,checked=true'
expect_desc "Progress: 0 of 2 done"

step "Back from detail: plate returns"
tap 'desc=/^Back$/'
expect "$PLATE"

step "Cleanup: delete both tasks via the sheet"
# Calendar > Today also shows an "Inbox" label, so the tab is reached with Back (Inbox is the start tab).
key back
expect_text "2 tasks"
tap_first "$ROW_BODY"
tap 'text=/^Delete item$/'
expect_text "1 task"
tap_first "$ROW_BODY"
tap 'text=/^Delete item$/'
expect_text "0 tasks"

echo "PASS $FLOW" >&2
