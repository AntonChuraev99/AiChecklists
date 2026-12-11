# Обновление Gradle-зависимостей до свежих stable

**Статус:** Done
**Дата старта:** 2026-12-11
**Start SHA:** c5f65022
**Project:** Checklists
**Тип:** refactor
**Затронутые модули:** gradle, composeApp, androidApp, все core/* и feature/* (compileSdk)

## Цель (продуктовая)

Держать библиотеки приложения на актуальных stable, не меняя поведения. Объём (выбор пользователя): только Gradle/KMP, «все до свежих stable», сознательные holds не трогать.

## Технический план

Порядок бампа: wrapper → AGP → Kotlin + KSP → CMP → AndroidX → Firebase → третьи стороны → тесты, сборка после каждой группы; ломающее API — откат библиотеки и запись в отчёт.

## Лог итераций

### Итерация 1 — 2026-12-11 — android-platform-expert: бамп всех групп → зелёная сборка Android + wasmJs + testAndroidHostTest; Robolectric откатан на 4.17
### Итерация 2 — 2026-12-11 — главный: подтянут master (#96 firebase-ai, #97), конфликт firebaseBom разрешён в 35.3.0 с сохранением floor 35.2.0 → пересборка зелёная

## Выводы

- Обновлено 18 версий, включая Kotlin 2.5.0, CMP 1.13.0, AGP 9.5.3, Gradle 9.9.4, RevenueCat KMP 4.4.0 / billing 9.1.0. Таблица и ловушки — `docs/solutions/kotlin-25-cmp-113-deps-upgrade-2026-12-11.md`. <!-- docs-leak-scan: reviewed — library version numbers, not metrics -->
- Не обновлены: robolectric (локаль в скриншот-тестах), haze 2.x и play-services-auth 22.x (holds), lifecycle 2.11.1 (нет у JetBrains).
- Осталось: метка аналитики `PurchaseNotAllowedError` → `UNKNOWN` (источник: migration guide purchases-kmp 4.0.0, не проверено в коде) <!-- docs-leak-scan: reviewed — SDK version, not a metric -->; deprecated value-based `BasicTextField`; проверка веба на :9090 и покупки на устройстве; 21 устаревший эталон Roborazzi в Analyze-тестах (устарели до бампа).
