# Device flows

Deterministic UI replays over the accessibility tree (Android CLI), no LLM. Run from the repo root:
`DEVICE=<serial> APP=com.antonchuraev.aichecklists bash tests/device-flows/<flow>.sh`

| flow | key path | checks | requires | last-green |
|---|---|---|---|---|
| [step0-regression](step0-regression.sh) | v2 shell, item sheet, checklist detail | v2 bottom plate on every tab (content above it, hidden on pushed route, back after dock), ItemDetailsSheet rows open/close, checkbox toggle zone, progress ring 0 / partial / complete | debug build, v2 layout, Inbox without task rows, device clock before 23:00 | 2026-11-29 · 1.26.0 · emulator-5554 |
| [item-tick-regression](item-tick-regression.sh) | item check / uncheck | Inbox tick / untick persists across tab switch; ticking a task with a reminder clears it (sheet "Tap to set", gone from Calendar > Today); checklist detail tick 2 / untick 1 updates the progress ring and survives back + re-open; all ticks survive force-stop + cold start | debug build, v2 layout, Inbox without task rows, device clock before 23:00 | 2026-11-29 · 1.26.0 · emulator-5554 |
