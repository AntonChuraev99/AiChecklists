---
title: "Hindi date words are not read in a typed task"
date: 2026-12-30
type: backlog
status: idea
severity: medium
effort: M
why_not_now: needs a native reader for the word list, and the parser has English and Russian lexicons only
modules: [feature/checklist/data]
keywords: [hindi, SmartDateParser, lexicon, date words, onboarding]
project: gisti-ai-checklists
---

# Hindi date words are not read in a typed task

`SmartDateParserImpl` knows `RuDateLexicon` and `EnDateLexicon`. A task typed in Hindi with a day or an hour in words is saved
without a reminder, while the interface itself is translated. Found during the night polish (2026-12-27).

What it takes: a `HiDateLexicon` with days, weekdays, months, parts of the day and repeats, the same tests as for the other two
languages, and the words the title drops together with the date (`TitleWithoutDate.kt`). The web uses the same code.
