# Voice call → Gemini Live engine

**Статус:** In Progress
**Дата старта:** 2026-11-24
**Start SHA:** 085aac3aada5def67184d928519552ad67452178
**Project:** Checklists
**Тип:** feature
**Затронутые модули:** core/voice/api, core/voice/impl, feature/voicecall, feature/aichat, firebase-functions

## Цель (продуктовая)

The voice call sounds like a robot (system TTS) and answers through a request chain. Owner asked to move the call to
Gemini Live: the model hears the user and answers in its own voice, the user can talk over it, and it still operates
checklists through the same tools as the chat. Shipped as its own MR into `master` (separate from the never-merged
canvas experiment branch).

## Технический план

- Port the Live engine proven in the sibling AiTeacher project (Firebase AI Logic `firebase-ai`, backend
  `agentPlatform(location)`, App Check, own AudioRecord/AudioTrack) — no API key on client or server env.
- Server `voice_session` `start` returns an optional `live` block (model, location, voice, system instruction, tool
  declarations derived from the `chat_agent` tool builder minus `present_options`) behind a server flag
  `voice_live_enabled`, default off.
- Client engine (`DefaultVoiceCallEngine`, commonMain) gets a Live mode; tool calls run through a `VoiceToolExecutor`
  port implemented in feature/aichat over the existing `ToolCallDispatcher`; any Live failure → existing cascade
  (on-device STT → `chat_agent` → TTS) in the same server session.
- Minutes accounting (heartbeat/end) unchanged. Android only; iOS/wasmJs keep the cascade.
- Out-of-code prerequisites (from AiTeacher incident): Play signing SHA in Firebase, `firebasevertexai.googleapis.com`
  enabled, Play Integrity linked; first call after enabling may fall back while the AI Logic service agent role propagates.

## Лог итераций

### Итерация 1 — 2026-11-24 — general-purpose (server): `voice_session` start returns optional `live` block (flag `voice_live_enabled` in Firestore `remote_config/current`, default off; 11 tools derived from `_build_chat_agent_tools`, no `present_options`; system instruction via extracted `_build_chat_agent_system_instruction`; session field `live_offered`) → `test_voice_session.py` 67 passed.
- Incident: the full `pytest firebase-functions/tests` run also executed three unmarked tests that call the DEPLOYED functions (`test_chat_agent.py`, `test_chat_agent_read_checklist.py`, `test_chat_completion_honesty.py`) — created throwaway accounts on prod via `register_user`; several of those tests failed (HTTP 402 seen). Run only the offline subset; these files need a `live` marker.
### Итерация 2 — 2026-11-24 — core-expert: contract in `core/voice/api/.../LiveContracts.kt`, `LiveCallMode.kt` port + tool worker (ordered, dedupe by callId, cancelled calls skipped), fallback to cascade (connect fail/8 s, drop <10 s without a finished turn, restart without `live`), `CallEngineKind` on state/`Started` → `LiveCallModeTest` 13/13, `DefaultVoiceCallEngineTest` 52/52 (frozen copy; live worktree blocked by androidMain WIP). Logging via `VoiceEngineLog` port (commonMain has no `core:common:api`). Follow-up sent: action cards parity (`VoiceToolResult`) + chat-history parity check.
### Итерация 3 — 2026-11-24 — core-expert: `VoiceToolExecutor` returns `VoiceToolResult(responseJson, actions)` so Live shows the same action cards as the cascade; cascade stores no voice turns in chat history (gateway keeps them in memory only) → no transcript port needed → `LiveCallModeTest` 15/15, `DefaultVoiceCallEngineTest` 52/52 in the live worktree.
### Итерация 4 — 2026-11-24 — android-platform-expert: `FirebaseLiveAudioChannel` port (firebase-ai 18.2.0, Firebase BoM 35.0.2 → 35.2.0), JSON-schema → `FunctionDeclaration` mapper (`required` inverted to `optionalParameters`), tool call/cancel events, `sendFunctionResponse`, Koin wiring → `:androidApp:assembleDebug` OK, `:core:voice:impl` host tests green.
- Finding: Gisti had NO App Check at all — no provider installed in code, `firebaseappcheck.googleapis.com` not enabled (source: `gcloud services list --enabled`). AI Logic requires App Check → every Live connect would fail with `app_check` and fall back. Decision (main, owner away 15 min, recommended option): install App Check providers in this MR; enforcement stays off for other services.
### Итерация 5 — 2026-11-24 — feature-expert: `VoiceSessionGatewayImpl` sends `live_capable` + agent context only when Live-capable, parses `live` (malformed → cascade + warning); shared `VoiceToolCallRunner` for cascade and `LiveVoiceToolExecutor`; `AgentContextWire` extracted from `ChatAgentApiServiceImpl` → voicecall + aichat:impl host tests 784/784 (source: JUnit XML count reported by agent).
- Gap: `start` now accepts optional `locale`, `timezone_offset_minutes`, `response_language`, `checklists_summary` (same as `chat_agent`) — client must send them, otherwise Live gets defaults.

### Итерация 6 — 2026-12-10 — main: Live model `gemini-live-2.5-flash-native-audio` → `gemini-3.8-live`, location `europe-west1` → `us-central1` (server defaults `VOICE_LIVE_DEFAULT_MODEL` / `_LOCATION`; Firestore `remote_config/current` holds no `voice_live_*` override) → `test_voice_session.py` 67 passed.
- Why: Vertex AI retires `gemini-live-2.5-flash-native-audio` on 2026-12-13, replacement `gemini-3.8-live` (GA, retirement ≥ 2027-09-25). 3.8 Live is not served in `europe-west1` or `global` — only `us`/`eu` multi-regions, `us-central1`, `asia-south1`. Sources: cloud.google.com Vertex AI model-versions table, 3.8 Live model page, migration guide 2.5 → 3.8; firebase.google.com/docs/ai-logic/live-api.
- Already compatible: `FunctionResponsePart` carries the call `id` (required by 3.8); no `thinking` config is sent (3.8 does not support it).
- UNVERIFIED on a device: (a) 3.8 makes function calls blocking only when the declaration says `behavior=BLOCKING` — whether the firebase-ai 18.2.0 `FunctionDeclaration` exposes it, and whether the model now speaks before a tool result, needs a real call; (b) 3.8 waits for the user to finish instead of interrupting (`scheduling` interrupt → when_idle); affective dialog and proactive audio are always on; (c) `eu` multi-region as a firebase-ai `agentPlatform(location)` value is untested — `us-central1` chosen as the listed single region. Kotlin test fixtures (`LiveCallModeTest`, `VoiceSessionGatewayImplTest`) keep the 2.5 strings: they test parsing, not the default.

## Выводы
