"""Model providers of the `desk_widget` function behind one call: generate(system, payload, schema).

Validation, credits and tests do not know which provider ran. FEATURE_SPEC §6.4 / §6.5:
  * the model comes from a server Remote Config parameter and is checked against ALLOWED_MODELS,
    an allowlist of this function only. MODEL_OVERRIDE_ALLOWLIST in main.py stays separate: a
    Claude id there would reach the Gemini client of the chat;
  * one generate() is one HTTP attempt. SDK retries are off, or they would multiply the budget of
    two calls per request that desk_widget_logic.run_model keeps.

Errors never carry provider message text: it can quote the request, and the wish and the list
names must not reach the logs. ModelError.kind is a code, safe to log.

SDK facts checked 2026-12-23: python-genai types.py (response_json_schema, ThinkingLevel, "attempts
0 or 1 = no retries"), platform.claude.com structured outputs / effort / Claude on Google Cloud
pages, anthropic 2.25.0 source of AnthropicVertex.
"""

import os
from dataclasses import dataclass
from typing import Any, Protocol

from google.genai import errors as genai_errors
from google.genai import types

DEFAULT_MODEL = "gemini-3.5-flash-lite"
ALLOWED_MODELS = {
    "gemini-3.5-flash-lite": "gemini",
    "claude-haiku-5-5": "claude",
}

# Thinking tokens count towards both caps; the answer itself is far below 1K.
GEMINI_MAX_OUTPUT_TOKENS = 2048
CLAUDE_MAX_TOKENS = 4096
# Haiku 5.5 thinks by default; "low" lets it skip thinking on a request this simple.
CLAUDE_EFFORT = "low"
# Haiku 5.5 is served from "global" or a multi-region ("us" / "eu"), never from a single region.
CLAUDE_DEFAULT_REGION = "global"
_CONNECT_TIMEOUT_SECONDS = 5.0

# Statuses worth the second call. The rest (400, 401, 402, 403, 404) fail the same way again.
_RETRYABLE_STATUS = frozenset({408, 409, 429, 500, 502, 503, 504, 529})


class ModelError(Exception):
    """A provider call without a usable text. [kind] is a code, [retryable] allows the second call."""

    def __init__(self, kind: str, retryable: bool = True):
        super().__init__(kind)
        self.kind = kind
        self.retryable = retryable


@dataclass(frozen=True)
class ModelReply:
    text: str
    input_tokens: int | None = None
    output_tokens: int | None = None


class ModelExecutor(Protocol):
    def generate(self, system: str, payload: list[str], schema: dict, *, timeout: float) -> ModelReply:
        """One attempt. [payload] is the list of user-message blocks, [timeout] is in seconds."""


def resolve_model(value: Any) -> str:
    """The served model id when this function allows it, else the in-code default."""
    return value if isinstance(value, str) and value in ALLOWED_MODELS else DEFAULT_MODEL


def executor_for(model_id: str, gemini_client: Any) -> ModelExecutor:
    if ALLOWED_MODELS[model_id] == "claude":
        return ClaudeExecutor(model_id)
    return GeminiExecutor(model_id, gemini_client)


def _status_error(status: Any) -> ModelError:
    return ModelError(f"http_{status}", retryable=status in _RETRYABLE_STATUS)


class GeminiExecutor:
    """Gemini Developer API through the client main.py already holds."""

    def __init__(self, model_id: str, client: Any):
        self._model_id = model_id
        self._client = client

    def generate(self, system: str, payload: list[str], schema: dict, *, timeout: float) -> ModelReply:
        if self._client is None:
            raise ModelError("not_configured", retryable=False)
        config = types.GenerateContentConfig(
            system_instruction=system,
            response_mime_type="application/json",
            response_json_schema=schema,
            max_output_tokens=GEMINI_MAX_OUTPUT_TOKENS,
            # thinking_budget is a 400 on 3.5 Flash-Lite, and so is sending both.
            thinking_config=types.ThinkingConfig(thinking_level=types.ThinkingLevel.MINIMAL),
            http_options=types.HttpOptions(
                timeout=int(timeout * 1000),
                retry_options=types.HttpRetryOptions(attempts=1),
            ),
        )
        contents = [types.Content(role="user", parts=[types.Part(text=block) for block in payload])]
        try:
            response = self._client.models.generate_content(
                model=self._model_id, contents=contents, config=config,
            )
        except genai_errors.APIError as exc:
            raise _status_error(exc.code) from None
        except Exception as exc:  # noqa: BLE001 — transport errors of httpx or httpx2
            # Told apart by name: python-genai picks httpx or httpx2 at run time, and importing
            # either here would tie every function of this codebase to that choice.
            name = type(exc).__name__
            raise ModelError("timeout" if "Timeout" in name else f"transport_{name}") from None

        candidates = response.candidates or []
        finish = candidates[0].finish_reason if candidates else None
        if finish is not None and finish != types.FinishReason.STOP:
            raise ModelError(f"finish_{finish.name.lower()}")
        text = response.text
        if not text:
            raise ModelError("empty")
        usage = response.usage_metadata
        return ModelReply(
            text=text,
            input_tokens=getattr(usage, "prompt_token_count", None),
            output_tokens=getattr(usage, "candidates_token_count", None),
        )


class ClaudeExecutor:
    """Claude on Vertex AI (Google managed) with the function's own service account."""

    _client = None  # one per warm container

    def __init__(self, model_id: str, client: Any = None):
        self._model_id = model_id
        self._injected = client

    @classmethod
    def _shared_client(cls):
        if cls._client is None:
            # Imported here, not at the top: every function of this codebase loads this module,
            # and only this path needs the SDK (memory note in deploy.sh).
            from anthropic import AnthropicVertex

            project = os.environ.get("DESK_WIDGET_VERTEX_PROJECT") or os.environ.get("GOOGLE_CLOUD_PROJECT")
            if not project:
                import google.auth

                _, project = google.auth.default()
            if not project:
                raise ModelError("not_configured", retryable=False)
            cls._client = AnthropicVertex(
                project_id=project,
                region=os.environ.get("DESK_WIDGET_VERTEX_REGION") or CLAUDE_DEFAULT_REGION,
                max_retries=0,
            )
        return cls._client

    def generate(self, system: str, payload: list[str], schema: dict, *, timeout: float) -> ModelReply:
        try:
            import anthropic

            client = self._injected or self._shared_client()
        except ModelError:
            raise
        except Exception as exc:  # noqa: BLE001 — missing package or credentials: a retry cannot help
            raise ModelError(f"not_configured_{type(exc).__name__}", retryable=False) from None

        try:
            message = client.messages.create(
                model=self._model_id,
                max_tokens=CLAUDE_MAX_TOKENS,
                system=system,
                messages=[{
                    "role": "user",
                    "content": [{"type": "text", "text": block} for block in payload],
                }],
                # No temperature / top_p / top_k: a 400 on this model.
                output_config={
                    "effort": CLAUDE_EFFORT,
                    "format": {"type": "json_schema", "schema": schema},
                },
                timeout=anthropic.Timeout(timeout, connect=min(timeout, _CONNECT_TIMEOUT_SECONDS)),
            )
        except anthropic.APITimeoutError:
            raise ModelError("timeout") from None
        except anthropic.APIConnectionError:
            raise ModelError("connection") from None
        except anthropic.APIStatusError as exc:
            raise _status_error(exc.status_code) from None

        # Schema-valid JSON is guaranteed only for end_turn (not for refusal or max_tokens).
        if message.stop_reason != "end_turn":
            raise ModelError(f"stop_{message.stop_reason}")
        # A reply may begin with thinking blocks, so read by type and not by position.
        text = "".join(block.text for block in message.content if block.type == "text")
        if not text:
            raise ModelError("empty")
        return ModelReply(
            text=text,
            input_tokens=message.usage.input_tokens,
            output_tokens=message.usage.output_tokens,
        )
