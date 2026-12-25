---
title: "SEO gallery: optional `guide` field against «Crawled – currently not indexed»"
summary: "GSC dropped gallery pages to Crawled-not-indexed with no technical defect; fix is unique long-form content via an en-only `guide` field, with per-locale dateModified."
date: 2026-12-10
type: feature
modules: [landing-src, landing, data/checklists]
keywords: [seo, indexing, crawled-not-indexed, search-console, gallery, generate.mjs, guide, dateModified, sitemap, hindi, localization]
project: Checklists
---

# SEO gallery: `guide` field against «Crawled – currently not indexed»

> Объём: 545 слов — две волны одной проблемы (12-10 и 12-25) в одном документе

**Суть:** когда GSC переводит страницы галереи в «Crawled – currently not indexed», а страницы отдают 200, canonical и sitemap в порядке — технического фикса нет, это оценка качества. Рычаг — уникальный текст на странице: необязательное поле `guide` в `data/checklists/*.json`, рендер `buildGuide()` в `landing-src/checklists/generate.mjs`, только на en-странице. Дата `dateModified`/`lastmod` считается по локали.

## Проблема / Контекст

В декабре 2026 GSC перевёл часть страниц галереи (en, hi, хабы) в «Crawled – currently not indexed». Страницы отдают 200, sitemap читается без ошибок. Related-блоки, JSON-LD и честный lastmod на месте; «хинди-дубли» опровергнуты ещё в августе.

⚠️ `sc-domain:gisti-ai.com` включает чужие поддомены (`aiteacher.`, `bangkok.`) — замеры Gisti брать по URL-prefix `https://gisti-ai.com/`.

## Решение

- **`guide`** — массив `{ heading, paragraphs[], bullets?[] }` рядом с `faq`; `validateGuide()` валит сборку на кривой структуре.
- **`buildGuide()`** без поля возвращает `""`; `{{guide}}` стоит вплотную к `{{listClose}}` в `detail.html` — страницы без гайда байт-в-байт прежние.
- **Только en:** hi рендерит `cl.hi?.guide`.
- **Даты по локали:** `checklistDates(cl, loc)` — `cl.updated` для en, `cl.hi?.updated` для hi; hi-индекс — свой `hiSiteModified`. Иначе нетронутые hi-страницы получали ложный «Updated».
- **Маркеры списка — inline style:** в закоммиченном `landing/tailwind.css` нет `list-disc`/`pl-6`.
- **`items` не трогать:** из них собираются шаблоны приложения (`writeAppTemplates`) и seed (`writeSeed`).

Первая волна — 15 страниц с показами, гайд около 500–630 слов (источник: node-подсчёт по `data/checklists/*.json`), без пересказа списка/FAQ и выдуманной статистики.

## Почему именно так

Google по «Crawled – currently not indexed» оценивает ценность страницы относительно остального интернета. Структурная разметка и даты этого не меняют. Шаблонная галерея из 81 похожих страниц без собственного текста — классический кандидат. Второй рычаг — внешние ссылки (план — в gitignored `docs/marketing/`).

`guide` сделан необязательным полем, а не отдельной страницей: страница уже ранжируется по своему запросу, а новый URL начал бы индексацию с нуля.

## Вторая волна — 2026-12-25

Через две недели доля «Crawled – currently not indexed» не упала, в том числе у страниц с гайдом. Аудит нашёл причины вне текста, и вторая волна закрыла их вместе с контентом:

- **Гайд у всех 81 EN-шаблона** (дописаны 66), `related` расширен до 5–6 с межкатегорийными ссылками, `updated` выставлен.
- **Ни одной ссылки на галерею не было с главной и с `/mcp/`** — галерея находилась только через sitemap. Теперь: пункт в меню и футере, секция на главной (все хабы + 12 шаблонов, генератор пишет её между маркерами `gallery:start/end`), блок Popular на `/checklists/`.
- **HI без вычитки — не в индексе.** Позиция Google: автоматический перевод массово — признак scaled content, слабая языковая версия тянет и сильную. В индексе остаются только hi-страницы, у которых были показы (`landing-src/checklists/hi-indexable.json`); остальные — `noindex, follow`, вне sitemap и без hreflang-пары в обе стороны. Возврат — после вычитки носителем (`docs/todos/2026-07-14-hindi-native-review.md`); несуществующий путь в списке роняет сборку.
- **Переключатель EN/HI** на парных страницах и хабах — до этого hi-кластер был достижим только через hreflang и sitemap.
- **Честный lastmod**: главная и `/mcp/` — дата git-коммита файла вместо захардкоженной; хабы — максимум их шаблонов.
- **Внутренние ссылки в гайде** — `[text](/checklists/...)`, только относительные пути галереи, остальное экранируется (`landing-src/checklists/inline-links.mjs`, тест рядом).

Сокращение сайта само качество не поднимает (Mueller, ноябрь 2026) — поэтому noindex hi шёл вместе с усилением EN, а не вместо. Эффект ждать неделями–месяцами; сравнивать долю проиндексированных среди переделанных страниц против остальных, а не общий счётчик. Ссылки и авторитет домена остаются вторым рычагом.

## Связанные файлы

- `landing-src/checklists/generate.mjs` — `buildGuide`, `validateGuide`, `checklistDates`, `hiSiteModified`
- `landing-src/checklists/templates/detail.html` — плейсхолдер `{{guide}}`
- `data/checklists/*.json` — поля `guide`, `updated`, `related`
- `landing-src/checklists/hi-indexable.json` — hi-страницы, которые остаются в индексе
- `landing-src/checklists/inline-links.mjs` — безопасные ссылки внутри гайда
- `landing/index.html`, `landing/mcp/index.html` — ссылки на галерею
