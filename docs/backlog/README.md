# Backlog — «сделаем когда-нибудь»

_Заведён 2026-08-03. До этого каталога не существовало, и идеи «на потом» оседали в
`docs/todos/`, раздувая его до 39 записей при лимите 20._

## Что сюда кладём

Работу, которую **никто не блокирует извне**: полировку, техдолг, идеи фич, конкурентные пробелы.
Её можно взять в любой момент — не хватает только приоритета.

## Чем отличается от соседей

| Каталог | Критерий | Признак |
|---|---|---|
| **`docs/backlog/`** (здесь) | «Сделаем когда-нибудь» | Ничто не мешает начать прямо сейчас, кроме приоритета |
| `docs/todos/` | Заблокировано **внешним событием** | Есть проверяемый resume-триггер: релиз upstream, ответ стора, данные, устройство, бэкенд. `blocking_reason: user-deferred` здесь **запрещён** |
| `docs/active/` | В работе прямо сейчас | Есть `**Статус:**` и незакрытый scope |
| `docs/PRODUCT.md` §10 | **Развилка, требующая решения владельца** | Не «сделать», а «выбрать»: пока не выбрано, задачи нет |

Практическое следствие: если запись не может назвать внешнее событие, которое её разблокирует —
её место здесь, а не в `todos/`.

## Формат записи

Тот же frontmatter, что в `docs/todos/`, но без `blocking_reason` и `resume_trigger` — вместо них
`effort` и `why_not_now`:

```markdown
---
title: "Короткое описание"
date: YYYY-MM-DD
type: backlog
status: idea | ready
severity: low | medium | high
effort: S | M | L
why_not_now: почему не делаем сейчас
modules: [...]
keywords: [...]
project: gisti-ai-checklists
---
```

## Текущие записи

| Запись | Что | Severity |
|---|---|---|
| [alarm-writes-mark-rows-dirty](2026-11-20-alarm-writes-mark-rows-dirty.md) | «Сбросить отметки» повтора из будильника помечает строку к выгрузке и может затереть свежую правку из веба, бота или MCP; плюс два соседних пробела будильника | medium |
| [competitive-feature-gaps](2026-08-03-competitive-feature-gaps.md) | 7 фич, которые есть у конкурентов и нет у нас | medium |
| [duplicated-limit-constants](2026-08-03-duplicated-limit-constants.md) | Одна величина живёт в 3-4 местах и расходится | medium |
| [feature-catalog-coverage-gaps](2026-08-03-feature-catalog-coverage-gaps.md) | Чат не знает про 5 своих же зарелиженных фич | medium |
| [done-today-misses-auto-deleted](2026-12-24-done-today-misses-auto-deleted.md) | «Сделано сегодня» не видит дела из списков с автоудалением выполненного | low |
| [file-into-existing-project](2026-12-24-file-into-existing-project.md) | Добавить пункты из фото или файла в уже существующий проект | medium |
| [hindi-date-words-not-parsed](2026-12-30-hindi-date-words-not-parsed.md) | День и время словами на хинди не распознаются: задача сохраняется без напоминания | medium |
| [monthly-repeat-loses-the-31st](2026-12-30-monthly-repeat-loses-the-31st.md) | Ежемесячный повтор 31-го числа после февраля навсегда становится 28-м | medium |
| [play-services-auth-22-legacy-signin](2026-10-23-play-services-auth-22-legacy-signin.md) | play-services-auth 22 удаляет `GoogleSignIn`, поэтому legacy-fallback входа держит библиотеку на 21.x | low |
| [python-handler-tests-expect-tuple-return](2026-08-03-python-handler-tests-expect-tuple-return.md) | 5 тестов Cloud Functions падают на чистом `master` | low |
| [reminder-list-key-collisions-followups](2026-11-19-reminder-list-key-collisions-followups.md) | Три находки ревью vc92 того же класса, что FATAL дубля ключа: `interval = 0`, дубли `itemId`, ключ Calendar без `fillId` | medium |
| [failed-cloud-delete-brings-list-back](2026-12-30-failed-cloud-delete-brings-list-back.md) | Список, удалённый при сбое сети, возвращается при следующей загрузке из облака | high |
| [widget-tick-waits-for-the-next-edit-to-sync](2026-12-30-widget-tick-waits-for-the-next-edit-to-sync.md) | Галочка с виджета не уходит в облако, пока в том же списке не изменится что-то ещё | medium |
| [some-writes-of-a-list-skip-the-shared-queue](2026-12-30-some-writes-of-a-list-skip-the-shared-queue.md) | Две записи одного списка в один миг: одна из правок может потеряться, нужен атомарный `editFill` | medium |
| [typed-repeat-skips-free-limit](2026-12-30-typed-repeat-skips-free-limit.md) | Повтор, набранный словами в проекте, ставится в обход лимита Free, а на «Входящих» не ставится вовсе | medium |
| [telegram-mcp-free-checklist-limit](2026-11-20-telegram-mcp-free-checklist-limit.md) | Бот и MCP создают чек-листы сверх Free-лимита в 5 штук — лимит живёт в клиентском Remote Config, воркеры его не читают | medium |
| [telegram-bot-reminders](2026-08-03-telegram-bot-reminders.md) | Напоминания сообщением от ТГ-бота (ориентир Toki). Упирается в отсутствие СЕРВЕРНОГО планировщика: сейчас напоминания на AlarmManager устройства | medium |

⚠️ **Таблица выше — ручной индекс, а значит кандидат на тот же дрейф, из-за которого этот каталог
и появился.** Прецедент уже есть: `docs/todos/INDEX.md` отстал на ~15 записей. Перед тем как
считать список полным — `ls docs/backlog/`, а не чтение этой таблицы.

> **Про формат:** записи, заведённые разными сессиями, пока используют две формы frontmatter —
> `date`/`modules`/`type: backlog` и `opened`/`area`/`type: tech-debt`. Обе читаемы; при следующей
> уборке свести к одной. Шаблон выше — предлагаемая целевая форма, а не задним числом
> обязательная для существующих записей.
