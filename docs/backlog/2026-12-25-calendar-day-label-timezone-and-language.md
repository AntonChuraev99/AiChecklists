---
title: "Classic calendar: the day header is a day off west of UTC and always English"
date: 2026-12-25
type: backlog
status: idea
severity: medium
effort: S
why_not_now: older than the design refresh; the new week view does not use this label, only the classic layout does
modules: [feature/home]
keywords: [calendar, formatDayLabel, timezone, utc, localization, classic-layout]
project: gisti-ai-checklists
---

# Classic calendar: the day header is a day off west of UTC and always English

`CalendarViewModel.formatDayLabel` takes the UTC midnight of a day and formats it in the device's zone. West of UTC the header
names the day before. The month and weekday names are also English in every language.

## To do

1. Red test: a zone west of UTC, a known day, the label must name that day.
2. Format from `LocalDate`, without a zone, with the localized names the new week view already uses.
