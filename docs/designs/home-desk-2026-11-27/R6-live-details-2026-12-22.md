# R6 live details (2026-12-22)

**Status: built** (2026-12-22, the owner asked to find such details and build them). Details 1 and 4 are built in full; 2 is built for the rows of Today and Checklist, not for Progress and the round button of Next reminder; 3 moves in the app only, the widget shows its final picture; 5 is put off. Five details for the Home tiles and the launcher widgets. In each one the drawing answers the real time or the person's own tap. The R6 look stays: one flat ground, one phrase, one object, cream paper.

Platform: Android (Compose tiles, Glance and `RemoteViews` widgets), minSdk 24. Surface mode: Operate, so motion is short and never loops. One story ties them together: **the day lives on the tile**. You tick, the ring fills, the last tick draws the day to its end, the night shows what waits tomorrow.

Being built separately, not specified here: live clock hands with a mark on the rim where the hour hand will stand; the sun always at the current hour, redrawn every 15 minutes without waking the phone. That work replaces the R6 "setting sun" of a closed day, and this spec follows it.

| # | Detail | Widget | Tile | Size | Platform risk |
|---|---|---|---|---|---|
| 1 | The sky keeps the hour | yes | yes | M | none: a bitmap at each redraw |
| 2 | The tick lands under the finger | yes, animated from API 31 | no | M | needs a device probe |
| 3 | The day closes: the line runs home | yes, simpler | yes | S tile, M widget | needs a device probe |
| 4 | The last hour counts down | yes | yes | S | low |
| 5 | The bead slides over | yes, API 31+ | already there | M | needs a device probe |

## Colours to add

Three steps of Today's own blue. They belong in `AppTilePalette` as `BlueEvening` and `BlueNight`; only the Today kind uses them, a list with a blue accent never does.

| Step | ground | box | dim | mark | soft | sun or moon |
|---|---|---|---|---|---|---|
| Day (today's `Blue`) | `#004C9A` | `#003A78` | `#5CA0F8` | `#9DC7FE` | `#CCE0FA` | `#FFC24B` |
| Evening | `#33408F` | `#27327A` | `#8E9BEA` | `#BCC6FF` | `#DCE1FC` | `#FFA45C` |
| Night | `#10244F` | `#0A1939` | `#5F7FC4` | `#9DB8EE` | `#C9D6F2` | lit `#FFF4E1`, dark side `#31508F` |

Contrast on the ground, white / soft / dim: day 8.4 / 6.2 / 3.1, evening 9.3 / 7.1 / 3.5, night 15.1 / 10.4 / 3.8. `onPaper` and `tick` stay those of `Blue`.

## 1. The sky keeps the hour

**Where:** Today, widget and tile, every size. In 2×1 and in the one-line strip there is no arc: only the ground follows the hour.
**What the person sees:** at 18:00 the tile turns indigo and the sun orange. At 22:00 it is night: a moon in tonight's real phase travels the same path, with a star for each thing that waits in the coming day.
**Why it delights and what it tells:** today the sun lies on the horizon from 22:00 to 07:00 and says nothing. Now the night answers "how full is tomorrow" before the app is opened. A clear sky means a free day.

**Behaviour**
- The step follows the real hour: day 07:00–18:00, evening 18:00–22:00, night 22:00–07:00. A closed day changes nothing in it.
- From 20:00 with today done and things tomorrow (`DeskHeroDay.Tomorrow`): the night scene at once, with the moon at the start of its path until 22:00. It replaces the rising sun of the state "Tomorrow" (`deskSunRestAt` and its test).
- At night an empty day shows the moon and no stars.
- Moon path: the arc's own geometry with 22:00 → 07:00 as its ends, dotted in `dim` at 0.8 alpha, stroke 2dp, no walked part, no done dots. Moon radius = the sun's (7dp small, 8.5dp large) with a 2dp halo of the ground.
- An open item due before 07:00 is a ring on the moon's path; the nearest one is sun-coloured, as by day. Overdue rings stay coral at the path's start.
- **Stars:** one per open item of the coming day: tomorrow's before midnight, today's after it, items without a time included. An item is a ring or a star, never both. The first star is `#FFC24B`, the rest `#FFF4E1`. Plain dots, never four-pointed.
- At most 7 stars. Radius 2.75 / 2dp in the header arc, ×1.3 in the full arc.
- Star slots, x of the width and y of the height above the horizon, filled in this order: (.09,.30) (.91,.24) (.40,.70) (.70,.66) (.27,.12) (.55,.55) (.78,.08) (.16,.55) (.84,.52) (.52,.84) (.60,.05). Skip a slot nearer than `radius + 6dp` to the moon, 7dp to a ring or 4dp to the path. In the 72dp arc show 4 stars at most.
- **Phase:** a pure function of the date from a known new moon and the synodic month of 29.53059 days. The lit side is on the right while the moon grows; mirrored for time zones of the southern hemisphere. A new moon is the dark disc.

**Motion, tile:** the ground and the arc cross-fade between steps with `effectsSlow` (400 ms); moon and sun are never on screen together. **Widget:** none, the next redraw shows the new step (at most 15 minutes late).
**Static fallback:** the same picture on every API level. **Reduced motion:** 120 ms fade.
**TalkBack:** the phrase already says "3 things, tomorrow". While today is still open, add "N things tomorrow" to the tile's description.
**Technique:** `drawDeskNightArc` beside `drawDeskDayArc` in `DeskObjectDrawing.kt`, plus `deskSkyStep(hour)` and `deskMoonPhase(date)`, both pure and testable. The data needs the count of the coming day. **Min API 24. Size M**, no new platform behaviour.
**Known limit:** the steps are the person's day, not the astronomical one. In winter it is dark outside before the tile turns. Real sunset needs a location, and we do not ask for one.

## 2. The tick lands under the finger

**Where:** rows of Today, Checklist and Progress and the round button of Next reminder, launcher widgets.
**What the person sees:** the ring fills and the check draws itself at the moment of the tap. The row stays a moment, then leaves.
**Why:** now a tap shows nothing until the app has woken, saved and redrawn everything; then the row is simply gone. The most frequent action gets its own answer.

**Behaviour**
- 0–160 ms: a disc grows from the ring's centre, ring colour → disc colour. 90–260 ms: the check draws from its short end. Curve `cubic-bezier(.2, 0, 0, 1)` (`SpatialEasing`).
- Ring box 22dp and the tap zone stay as built. Disc / check: on paper `tick` / `#FFF4E1`; on `box` `mark` / `onPaper`; the nearest item `#FFC24B` / `onPaper`. The 48dp round button turns `#FFF4E1` → `#FFC24B` and draws its check again.
- **Hold:** save at once, redraw 900 ms after the *last* tap, but not later than 3 s after the first. Several rows can be ticked in a row without moving under the finger.
- A second tap within the hold takes the tick back. Save the state that arrives in `EXTRA_CHECKED` instead of flipping the stored one, so a repeated delivery changes nothing.
- Failure: the redraw returns the ring to empty and the existing toast says why.

**Technique:** `CheckBox` in a small layout through `AndroidRemoteViews`; `setCompoundButtonChecked` and `setOnCheckedChangeResponse`. Disc = an animated state-list background, check = the button drawable, so that each takes its own tint. Rows are plain columns: the response with a `PendingIntent` is refused only inside collections. The intent must be explicit and mutable, or the checked state does not arrive, and unique per item. **Min API 31. Size M.**
**API 24–30:** redraw the row at once with the filled ring, then the same hold.
**Reduced motion:** the state changes at once, the hold stays. **TalkBack:** a real checkbox, its label is the item's title; drop "Mark done" from the label, the role says it.

## 3. The day closes: the line runs home

**Where:** Today, tile and widget. Only when the last open item of today is ticked and nothing is overdue.
**What the person sees:** the dots of everything done today answer one after another, then the dotted rest of the day is drawn as a solid line down to the horizon. The phrase becomes "All clear". The sun does not move: it is the clock.
**Why:** a celebration made of the person's own day. No confetti, no badge. The full line stays, so a closed day looks different from an open one until the evening.

**Tile, ms from the tick:** 0-120 ring to dot · from 120, each done dot grows 3.75 to 4.75dp, turns white and returns in 200 ms, 60 ms apart, 8 dots at most (the latest) · 300-420 the old phrase fades out · 340-540 "All clear" fades in · 420-1020 the line runs from the sun to 22:00, stroke 3dp in `mark`, `SpatialEasing`. Input is never blocked; an undo brings the dots of the path back with `effectsDefault`. Once a day: a later re-closing goes to the final picture with `effectsDefault`. The day is kept in the saved state of the screen, so after a restart of the app it can play once more; accepted (2026-12-22). No second haptic.
**Widget:** after the hold of detail 2 the "All clear" picture appears and the solid rest of the line fades in over the dotted one in 400 ms. A line under the phrase: "5 done today".
**After dark:** no line at night. The night scene follows from 20:00 (things tomorrow) or 22:00, once the celebration is over.
**Technique, widget:** the arc bitmap as it is; over it a `ViewFlipper` with an empty child and a bitmap of the line, moved by `showNext` in the same update with an alpha in-animation. A second update without the flipper, the line in the arc's own bitmap, follows after 1.5 s, or a launcher restart plays it again. Never `autoStart`.
**Min API 24. Size S tile, M widget.** **Fallback:** the final picture at once; it already tells a closed day. **Reduced motion:** the same; in the app a 120 ms fade. View animations ignore the system's animator scale, so the widget reads that setting itself and leaves the flipper out.

## 4. The last hour counts down

**Where:** Next reminder, wherever the line "today" stands: heights Short and up, and the tile. Not in 2×1 and 4×1: there the title and the time need the room.
**What the person sees:** from 60 minutes before, "today" becomes "in 24:59" and runs, beside the hour hand that comes to its mark.
**Why:** the widget is visibly alive at the one time when minutes matter. The large time never moves, so a glance still reads "6:17 PM".

**Behaviour**
- Same size as the line it replaces (13sp in 2×2, 15.5sp in 4×2), bold, `#FFF4E1`, tabular digits. Fit it by the widest value "in 59:59" and never re-fit while it runs. It obeys the same give-way order as "today".
- Starts at the first redraw inside the last hour, so up to 15 minutes late. At the due time the chip "Missed" replaces it.
- The rim mark keeps one meaning, the hour hand's place; the countdown does not move it.
- Tile: the same text; it ticks each second only while the tile is on screen.

**Technique:** `Chronometer` with `setChronometerCountDown` (API 24) in a small layout; its base is `elapsedRealtime + (due − now)`, so redraw after a clock change and after boot. It ticks only while shown and wakes nothing. Past zero it prints a negative time, and `DeskWidgetAlarm` may come 15 minutes later: so the alarm that rings the reminder must redraw this widget itself. It counts only to an alarm that is set as an exact one; otherwise the line stays "today".
**Min API 24. Size S.** **Fallback:** "today". **Reduced motion:** unchanged in the widget; the tile shows whole minutes. **TalkBack:** fixed description "Due at 6:17 PM", not the seconds.
**Copy:** EN "in %s" · RU "через %s" · HI "%s में" (HI to be read by a native speaker).

## 5. The bead slides over

**Where:** Progress widget, 2×2 and larger, up to 12 items, after a tick made on this widget. The tile already does it.
**What the person sees:** the bead just earned travels along the rod to the left post; the rest stand still. "4 of 9" is already "5 of 9".
**Why:** progress looks like something moved by hand. It tells which part of the count is new.

**Behaviour:** 320 ms, `SpatialEasing`, no bounce. Colour `mark` for the whole trip. Exactly one bead; after two or more ticks in one hold there is no trip, only the new picture. 2×2 has no row to tick, so it moves there only when the last tick came from the 4×2 of the same list. A long list keeps its bar, still.
**Technique:** as in detail 3: the abacus bitmap without that bead, over it a flipper exactly as wide as the trip (`setViewLayoutWidth`, API 31), so the animation file can say "from its full width". Then the settling update. **Min API 31. Size M.** **Fallback, reduced motion:** the new picture at once.

## What a launcher can do (checked 2026-12-22)

- `RemoteViews` reference: `CheckBox`, `RadioButton`, `Switch` from API 31; `Chronometer`, `ViewFlipper`, `AnalogClock`, `TextClock`, `ProgressBar` earlier. `setOnCheckedChangeResponse` and `EXTRA_CHECKED`: API 31. `setChronometerCountDown`: API 24.
- Platform sources, API 36: a `Chronometer` runs only while visible, started and shown, and prints a negative time past the base. `ViewFlipper.showNext` is callable from `RemoteViews` and plays its in-animation.
- Widget guide: do not replace bitmaps with `partiallyUpdateAppWidget`; on API 37 it can exceed the widget's memory limit. Use full updates.
- **Not verified on a device:** an animated state-list drawable with two tints inside a launcher; `showNext` in the same update as a new layout (`Anew` makes fresh views each time); whether the translucent tick activity cuts the animation (try an explicit foreground broadcast); launchers other than Pixel's.

## Considered and dropped

- Confetti or sparks on a tick: decoration, and tiring by the third one.
- Real sunrise and sunset: needs a location permission for a detail.
- A sky that changes with every hour: a gradient by instalments; three steps are read, fifteen are noise.
- Week brick that fills on a tick: that widget has nothing to tick, the person would not see the cause.
- A sun that sets when the day is closed: at 14:00 it would lie about the hour, and the owner asked for a sun that tells it.
- A second mark on the clock for the minute hand: two marks, two meanings.
- Folder that opens or fills with motion: its share changes by a hair per tick, the motion would show nothing.
- Cross-fade of the whole widget on each redraw: doubles views and bitmaps, and blinks every 15 minutes for no reason.
- The count rolling like an odometer: competes with the bead and the arc for the same moment.
- Looping `ProgressBar` or auto-flipping `ViewFlipper`: runs without an end and spends battery.
- A press effect of our own: the ripple exists, and detail 2 answers the only press that matters.
- A large countdown in place of the time: "24:59" reads as a clock time.

## Order and acceptance

1. **Detail 1**: no platform risk, seen by everyone every evening. 2. **Detail 4**, on top of the clock work. 3. **Probe** on a Pixel launcher and one more: one checkbox row, one flipper. 4. **Detail 2**, then 3, then 5 on the same hold and settling update. If the flipper fails the probe, ship 3 in the app only and drop 5.

- Screenshots: Today at 14:00, 15:30 closed, 18:05, 21:00 closed, 22:35 with an open item, 01:00 empty, 04:00 with 7 stars; sizes 126×81, 126×180, 180×170, 270×180, font 1.0 and 1.3, EN / RU / HI. Next reminder at 59:59 and 0:41.
- A star, a ring, the moon and the path never touch. The arc never reaches the paper.
- Dark wallpaper: the night ground stays distinct from black. One item is a ring or a star, not both.
- Handoff: drawing and tiles → `@compose-expert`; checkbox, flipper, chronometer, hold, alarm redraw → `@android-platform-expert`.

Mock-up checked by eye and by a script (text and drawing boxes do not overlap; contrast as above). It draws Roboto in a browser, not the launcher.
