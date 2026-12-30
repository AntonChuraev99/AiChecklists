#!/usr/bin/env bash
# flow:       desk-widget-picker
# checks:     the launcher widget sheet for Gisti lists the classic "Checklist" widget and all 7 Home Deck
#             widgets; adding "Checklist · Gisti" from it opens the list picker (WidgetConfigActivity),
#             the chosen list renders on the home screen (title + "0/N" or progress), then the flow
#             removes the widget it added
# start:      any user past onboarding with at least one checklist named $LIST (default "Grocery List");
#             the script does not need the app to be open
# requires:   debug build; Pixel launcher (com.google.android.apps.nexuslauncher, AVD Pixel_9 image) —
#             the all-apps long-press popup, "Widgets" sheet, "Add <name> widget" button and the
#             "Remove" drop target are Pixel-launcher UI, other launchers will fail at step 2;
#             a free slot for a 2x2 widget on the current home page or the launcher makes a new page
# last-green: see tests/device-flows/README.md
#
# Run from the repo root: DEVICE=<serial> APP=com.antonchuraev.aichecklists bash tests/device-flows/desk-widget-picker.sh
# Optional: LIST="<checklist name>" — the list to bind.

source "$(dirname "$0")/_analyze-common.sh"

LIST="${LIST:-Grocery List}"
LAUNCHER=com.google.android.apps.nexuslauncher

# Centre "x y" of the first tree node whose JSON object matches ERE $1 (from the tree, not a screenshot).
node_center() {
  _layout | grep -oE '\{[^{}]*\}' | grep -E "$1" | head -1 \
    | grep -oE '"center":"\[[0-9]+,[0-9]+\]"' | grep -oE '[0-9]+' | tr '\n' ' '
}
long_press() {
  local c
  c="$(node_center "$1")"
  [[ -n $c ]] || { echo "node not in tree: $1" >&2; return 1; }
  set -- $c
  adb -s "$DEVICE" shell input swipe "$1" "$2" "$1" "$2" 1000
}
desk_ids() {
  # "Widgets:" section: "[n] id=X" / host=... / provider=... — remember the last id, print it on a match.
  adb -s "$DEVICE" shell dumpsys appwidget | tr -d '\r' \
    | awk '/^ *\[[0-9]+\] id=/ { id=$2 } /provider=ProviderId.*DeskChecklistWidgetReceiver/ { print id }' \
    | sort -u | tr '\n' ' '
}

step "Precondition: Pixel launcher is the home app"
adb -s "$DEVICE" shell cmd package resolve-activity --brief -c android.intent.category.HOME -a android.intent.action.MAIN \
  | tr -d '\r' | grep -q "^$LAUNCHER/"

BEFORE="$(desk_ids)"

step "Home -> all apps -> long-press Gisti -> Widgets"
key home
key home
adb -s "$DEVICE" shell input swipe 540 2100 540 900 300
expect '"content-desc":"Gisti - AI Checklists"'
long_press '"content-desc":"Gisti - AI Checklists"'
tap 'text=/^Widgets$/'
expect_text "Gisti - AI Checklists"

step "Sheet lists the classic widget and all 7 desk widgets"
SHEET="$(_layout)"
# The sheet scrolls; collect labels from both ends.
adb -s "$DEVICE" shell input swipe 540 2000 540 800 300
SHEET="$SHEET$(_layout)"
for w in "Checklist" "Today" "Next reminder" "Checklist · Gisti" "Progress" "Projects" "Week ahead" "Quick capture"; do
  grep -qF "\"content-desc\":\"$(_json_str "$w") widget, " <<<"$SHEET" \
    || { echo "widget sheet has no entry: $w" >&2; false; }
done

step "Select 'Checklist · Gisti' -> Add -> list picker opens"
tap 'desc=/^Checklist · Gisti widget, /'
tap 'desc=/^Add Checklist · Gisti widget$/'
expect_text "Choose a checklist" 15

step "Pick '$LIST' -> widget shows the list"
tap "text=/^${LIST}\$/"
expect_gone '"text":"Choose a checklist"' 15
AFTER="$(desk_ids)"
NEW_ID=""
for id in $AFTER; do [[ " $BEFORE " == *" $id "* ]] || NEW_ID=$id; done
[[ -n $NEW_ID ]] || { echo "no new DeskChecklistWidgetReceiver id (before: $BEFORE after: $AFTER)" >&2; false; }
# The launcher returns to the page with the new widget, still in resize mode.
expect '"content-desc":"Widget Resize Frame' 10
expect_text "$LIST" 15
expect '"text":"[0-9]+/[0-9]+"'

step "Cleanup: remove the widget this flow added"
long_press '"content-desc":"Widget Resize Frame'
tap 'text=/^Remove$/'
for _ in 1 2 3 4 5 6 7 8 9 10; do
  [[ " $(desk_ids) " == *" $NEW_ID "* ]] || break
  sleep 1
done
[[ " $(desk_ids) " != *" $NEW_ID "* ]] || { echo "widget $NEW_ID still bound after Remove" >&2; false; }
key home

echo "PASS $FLOW" >&2
