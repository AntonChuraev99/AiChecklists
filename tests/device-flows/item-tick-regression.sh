#!/usr/bin/env bash
# flow:       item-tick-regression
# checks:     item check / uncheck (withChecked + completedAt) persists: Inbox tick and untick survive
#             leaving the tab; ticking an Inbox task with a reminder clears the reminder (sheet shows
#             "Tap to set", Calendar > Today drops it); checklist detail: tick 2, untick 1, progress ring
#             follows, state survives back + re-open; all of it survives am force-stop + cold start
# start:      any user past onboarding, v2 layout, Inbox has NO task rows (the flow adds three tasks of
#             its own and deletes them at the end); device clock < 23:00 ("In 1 hour" lands in Today)
# requires:   debug build; Inbox rows have no tags — selectors are text / content-desc / class; only the
#             Inbox view toggle is used by id (desk_view_toggle_list) when the Inbox opens on the Home desk
# last-green: see tests/device-flows/README.md
#
# Run from the repo root: DEVICE=<serial> APP=com.antonchuraev.aichecklists bash tests/device-flows/item-tick-regression.sh

source "$(dirname "$0")/_analyze-common.sh"

# Cold start through the LAUNCHER intent (am start), not monkey.
launch() {
  local act
  adb -s "$DEVICE" shell am force-stop "$APP"
  act="$(adb -s "$DEVICE" shell cmd package resolve-activity --brief -c android.intent.category.LAUNCHER "$APP" | tr -d '\r' | tail -1)"
  adb -s "$DEVICE" shell am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n "$act" >/dev/null
}

# Item rows carry no text in the tree: left 30% is a CheckBox node, right 70% a long-clickable View.
# Only this flow's rows are on screen (precondition), so --match=first / Nth-by-tree-order is stable.
tap_first() { android input tap "$1" --match=first --wait="$WAIT_MS" --device="$DEVICE" >&2; }
ROW_BODY='class=android.view.View,longclickable=true,checkable=false'
CB='\{"class":"android.widget.CheckBox"[^{}]*'

# N-th CheckBox in tree order (1-based); centre comes from the tree node, not from a screenshot.
tap_checkbox() {
  local c
  c="$(_layout | grep -oE "$CB" | sed -n "${1}p" | grep -oE '"center":"\[[0-9]+,[0-9]+\]"' | grep -oE '[0-9]+' | tr '\n' ' ')"
  [[ -n $c ]] || { echo "checkbox #$1 not in tree" >&2; return 1; }
  adb -s "$DEVICE" shell input tap $c
}
# "1:checked 2:- 3:-" for the CheckBox nodes in tree order.
checkbox_states() {
  _layout | grep -oE "$CB" | awk '{ printf "%d:%s ", NR, (index($0, "\"CHECKED\"") ? "checked" : "-") }'
}
expect_states() {
  local want=$1 deadline=$((SECONDS + ${2:-10})) got
  while :; do
    got="$(checkbox_states)"; got="${got% }"
    [[ $got == "$want" ]] && return 0
    if (( SECONDS >= deadline )); then echo "checkbox states: want [$want] got [$got]" >&2; return 1; fi
    sleep 1
  done
}

TS="$(date +%H%M%S)"
TASK_A="tk a $TS"
TASK_B="tk b $TS"
TASK_C="tk c $TS"
CAL_A="desc=/$TASK_A in Inbox\$/"

leave_and_return_inbox() {
  tap 'text=/^Calendar$/'
  expect_text "Today"
  key back   # Inbox is the start tab; Calendar shows an "Inbox" label too
  expect '"text":"[0-9]+ tasks?"'
}

set_reminder_on_first_row() {
  tap_first "$ROW_BODY"
  expect_text "$TASK_A"
  tap 'text=/^Reminder$/'
  tap 'text=/^Once$/'
  tap 'text=/^In 1 hour$/'
  expect '"text":"[A-Z][a-z]{2} [0-9]{1,2}, [0-9]{2}:[0-9]{2}"'
  key back
  expect_gone '"content-desc":"Close sheet"'
}

step "Precondition: device clock before 23:00"
[[ $(adb -s "$DEVICE" shell date +%H | tr -d '\r') -lt 23 ]]

step "Open app -> Inbox"
open_inbox_list   # Home may be the desk: switch to the Inbox list first
expect_text "Ask Gisti or add a task"

step "Precondition: Inbox has no task rows"
expect_gone '"class":"android.widget.CheckBox"' 3

step "Add three tasks"
tap 'text=/^Add task$/'
expect_text "Or create a checklist from:"
for t in "$TASK_A" "$TASK_B" "$TASK_C"; do
  type_into 'class=android.widget.EditText' "$t"
  tap 'desc=/^Add item$/'
done
expect_text "3 tasks"
key back
_layout | grep -q '"text":"Or create a checklist from:"' && key back
expect_gone '"text":"Or create a checklist from:"'
expect_states "1:- 2:- 3:-"

step "Inbox: tick -> checked, survives leaving the tab"
tap_checkbox 1
expect_text "2 tasks"
expect_states "1:checked 2:- 3:-"
leave_and_return_inbox
expect_text "2 tasks"
expect_states "1:checked 2:- 3:-"

step "Inbox: untick -> unchecked, survives leaving the tab"
tap_checkbox 1
expect_text "3 tasks"
expect_states "1:- 2:- 3:-"
leave_and_return_inbox
expect_text "3 tasks"
expect_states "1:- 2:- 3:-"

step "Inbox: reminder on task A shows in Calendar > Today"
set_reminder_on_first_row
expect_text "Today"          # Inbox groups by date once a row has a date: Today (A) / Anytime (B, C)
tap 'text=/^Calendar$/'
expect_desc_re() { expect "\"content-desc\":\"[^\"]*$1\""; }
expect_desc_re "$TASK_A in Inbox"
key back

step "Inbox: ticking the reminder task clears its reminder"
tap_checkbox 1               # Today group renders first -> A
expect_text "2 tasks"
expect_states "1:checked 2:- 3:-"
tap_first "$ROW_BODY"
expect_text "$TASK_A"
expect_text "Tap to set"     # Reminder row back to its empty state
key back
expect_gone '"content-desc":"Close sheet"'
tap 'text=/^Calendar$/'
expect_text "Today"
expect_gone "\"content-desc\":\"[^\"]*$TASK_A in Inbox\"" 5
key back
tap_checkbox 1
expect_text "3 tasks"
expect_states "1:- 2:- 3:-"

step "Detail: open Inbox checklist (reminder on A -> Calendar > Today)"
set_reminder_on_first_row
tap 'text=/^Calendar$/'
tap "$CAL_A"
expect_desc "Progress: 0 of 3 done"
expect_states "1:- 2:- 3:-"

step "Detail: tick 2, untick 1 -> ring 2 then 1 of 3"
tap_checkbox 2
expect_desc "Progress: 1 of 3 done"
tap_checkbox 3
expect_desc "Progress: 2 of 3 done"
expect_states "1:- 2:checked 3:checked"
tap_checkbox 3
expect_desc "Progress: 1 of 3 done"
expect_states "1:- 2:checked 3:-"

step "Detail: back and re-open -> state kept"
tap 'desc=/^Back$/'
expect_text "Today"
tap "$CAL_A"
expect_desc "Progress: 1 of 3 done"
expect_states "1:- 2:checked 3:-"
tap 'desc=/^Back$/'
key back
expect_text "2 tasks"

step "Process restart: force-stop + cold start keeps the ticks"
open_inbox_list
expect_text "2 tasks"
expect_text "Today"          # A keeps its reminder (it was never ticked)
tap 'text=/^Calendar$/'
tap "$CAL_A"
expect_desc "Progress: 1 of 3 done"
expect_states "1:- 2:checked 3:-"
mkdir -p "$OUT"
android screen capture --device="$DEVICE" --output="$OUT/$FLOW-after-restart.png" >/dev/null
tap 'desc=/^Back$/'
key back

step "Cleanup: delete the three tasks via the sheet"
expect_text "2 tasks"
for n in 3 2 1; do
  tap_first "$ROW_BODY"
  tap 'text=/^Delete item$/'
  expect_gone '"content-desc":"Close sheet"'
done
expect_text "0 tasks"

echo "PASS $FLOW" >&2
