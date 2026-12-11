---
title: "Gemini Live voice call: what must exist outside the code"
summary: "Live connect silently fell back to the robot-voice cascade: the Android API key lacked App Check + AI Logic, and the AI Logic agent gets its role only on the first call."
date: 2026-12-11
type: feature
modules: [core/voice/impl, feature/voicecall, feature/aichat/impl, androidApp, firebase-functions]
keywords: [audio, gemini-live, voice-call, firebase-ai-logic, app-check, api-key-restrictions, aiplatform.endpoints.predict, firebasevertexai, gemini-3.8-live, android]
project: Checklists
---

# Gemini Live voice call: what must exist outside the code

**Суть:** a Live failure is invisible in the UI — the call falls back to on-device STT + system TTS (robot voice, slow answers). Before blaming code, check the four out-of-code prerequisites below; logcat tag `LiveAudioChannel` names the stage (`connect failed (<code>)`).

## Проблема / Контекст

`voice_session` `start` returns a `live` block only when Firestore `remote_config/current.voice_live_enabled` is true and the client sends `live_capable`. The client connects through `firebase-ai` (`FirebaseLiveAudioChannel`) to `gemini-3.8-live` in `us-central1`. On the first device test the call fell back twice for two different reasons, none of them in code.

## Решение

1. **Android API key** (Google Cloud → Credentials, key `Android `, the one in the app's gitignored Firebase config (не проверено в репозитории — файл не публикуется)): its API list must include `firebaseappcheck.googleapis.com` and `firebasevertexai.googleapis.com`. Without them App Check logs `Debug token was rejected by server` and Live gets 403 — in release too. Updating the list needs `--no-check-existing-usage` (rejected old-client traffic to `generativelanguage.googleapis.com` trips the guard; that API stays excluded).
2. **AI Logic service agent** `service-<PROJECT_NUMBER>@gcp-sa-firebasevertexai.iam.gserviceaccount.com` receives `roles/firebaseml.serviceAgent` only on the first Live call; that call fails with `Permission 'aiplatform.endpoints.predict' denied`. Call again after a few minutes.
3. **Debug builds:** register the token printed by `DebugAppCheckProvider` (`firebase appcheck:debugtokens:create <token> --project aichecklists-40230 --app <appId>`); delete it after testing.
4. **Server:** `voice_session` deployed with the Live code, flag on. Model/location override: `voice_live_model` / `voice_live_location` in the same Firestore doc.

## Почему именно так

The WebSocket close reason is capped at 123 bytes, so the logcat error is truncated; Data Access audit logs for `aiplatform` are off, so the role grant was found via the `SetIamPolicy` audit entry, not the denial. The same agent-role trap hit the sibling AiTeacher project (не проверено — another repository).

## Связанные файлы

- `core/voice/impl/src/androidMain/kotlin/com/antonchuraev/homesearchchecklist/core/voice/impl/live/FirebaseLiveAudioChannel.kt`
- `core/voice/impl/src/commonMain/kotlin/com/antonchuraev/homesearchchecklist/core/voice/impl/LiveCallMode.kt`
- `androidApp/src/debug/kotlin/com/antonchuraev/homesearchchecklist/appcheck/AppCheckProviders.kt`
- `firebase-functions/main.py` (`VOICE_LIVE_DEFAULT_MODEL`, `_voice_live_config`)
- Task: `docs/archive/voice-call-gemini-live-2026-11-24.md`
