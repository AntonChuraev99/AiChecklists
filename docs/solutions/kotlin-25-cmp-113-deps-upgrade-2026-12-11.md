---
title: "Kotlin 2.5 / CMP 1.13 / AGP 9.5 dependency upgrade — traps"
summary: "Bump to Kotlin 2.5.0 + CMP 1.13.0 needs compileSdk 37.1 in every module, binaryenArguments instead of binaryenArgs, a yarn.lock refresh; Robolectric 4.18 breaks locale screenshots."
date: 2026-12-11
type: pattern
modules: [gradle, composeApp, androidApp, feature/paywall]
keywords: [migration, upgrade, compileSdk, minorApiLevel, binaryenArguments, Kotlin 2.5, Compose Multiplatform 1.13, Robolectric, RevenueCat 4, billing 9, yarn.lock, wasmJs]
project: Checklists
---

# Kotlin 2.5 / CMP 1.13 / AGP 9.5 dependency upgrade — traps

**Суть:** CMP 1.13 / androidx Compose 1.13 / coil 3.7 требуют compileSdk **37.1** — целым числом его не задать, нужен блочный DSL во всех модулях. Kotlin 2.5.0 удалил `binaryenArgs` — `binaryenArguments.set(...)` и три новых флага по умолчанию. Robolectric держать на 4.17, пока ru/hi скриншот-тесты задают локаль через `Locale.setDefault`.

## Проблема / Контекст

Плановое обновление всех Gradle-зависимостей до свежих stable (Kotlin 2.4.21 → 2.5.0, CMP 1.12.2 → 1.13.0, AGP 9.3.1 → 9.5.3, Gradle 9.7.1 → 9.9.4, RevenueCat KMP 3.15.0 → 4.4.0). Сборка упала дважды, один бамп пришлось откатить.

## Решение

1. **compileSdk 37.1.** Задача AGP `checkDebugAarMetadata` (источник: лог сборки специалиста) требует «compileSdk of at least 37.1». В `libs.versions.toml` новая версия `android-compileSdkMinor = "1"`, в каждом модуле:
   ```kotlin
   compileSdk { version = release(libs.versions.android.compileSdk.get().toInt()) { minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt() } }
   ```
   `targetSdk` остаётся 36.
2. **Binaryen.** В `composeApp/build.gradle.kts` `binaryenArgs = mutableListOf(...)` → `binaryenArguments.set(listOf(...))`; в собственный список флагов добавлены `--enable-stack-switching`, `--enable-multivalue`, `--enable-tail-call` (2.5.0 включил их в дефолт). Одиночный `-O2` сохранён.
3. **yarn.lock.** После бампа Kotlin wasm-lock устаревает — обновить `kotlin-js-store/wasm/yarn.lock` (задача upgrade-lock Kotlin Gradle plugin; имя задачи — не проверено, запускал специалист).
4. **Robolectric — оставлен 4.17.** На 4.18.1 скриншот-тесты ru/hi рисуют английский: тесты зовут `Locale.setDefault(locale)`, затем `RuntimeEnvironment.setQualifiers(...)` без локали. Задеты `ChatDockOutOfCreditsScreenshotTest`, `AnalyzeJobStatesScreenshotTest`, DueRail, QuickCaptureComposer, SourceRow (комментарий в `libs.versions.toml`). Обновлять вместе с переносом локали в строку qualifiers.
5. **billing = транзитив RevenueCat.** RevenueCat 4.4.0 → purchases-android 11.7.0 → billing 9.1.0; сверено `:androidApp:dependencies --configuration releaseRuntimeClasspath` (billing без `->`). <!-- docs-leak-scan: reviewed — library version numbers, not metrics -->

## Почему именно так

- Откат CMP ради целого compileSdk отрезал бы и coil 3.7; правка в модулях механическая и одинаковая.
- `androidx.compose.ui:ui-tooling` / `ui-test-*` выставлены ровно в 1.13.0 — версию, в которую маппится CMP 1.13.0, а не в последнюю Google (правило `.claude/rules/gradle-compose-tooling-deps.md`).
- Firebase BOM 35.3.0 — нижняя граница 35.2.0 из `firebase-ai` голосового звонка сохранена (в release classpath `firebase-ai -> 18.3.0`).

## Открытое после бампа

- RevenueCat 4.0: при заблокированном Play Store приходит `PurchaseNotAllowedError` вместо `StoreProblemError` (не проверено — со слов migration guide purchases-kmp 4.0.0); в `PaywallRepositoryImpl.toPaywallException` он уходит в `else -> PaywallErrorCode.UNKNOWN`. UI не меняется, меняется метка в аналитике.
- Compose 1.13 пометил deprecated value-based `BasicTextField` и `VisualTransformation`/`OffsetMapping` (`AppTextField.kt`, `ChecklistDetailScreen.kt`, `WriteBlocks.kt`) — переход на `TextFieldState` (источник: deprecation-сообщения Compose 1.13 в логе сборки) меняет поведение полей, отдельная задача.
- Haze 2.x и play-services-auth 22.x — сознательные holds, причины в комментариях TOML.

## Связанные файлы

- `gradle/libs.versions.toml`
- `composeApp/build.gradle.kts`
- `feature/paywall/src/mobileMain/kotlin/com/antonchuraev/homesearchchecklist/feature/paywall/data/repository/PaywallRepositoryImpl.kt`
- `.claude/rules/gradle-compose-tooling-deps.md`
