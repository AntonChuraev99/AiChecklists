"""The two model providers of desk_widget: the exact request each one sends and how failures map.

OFFLINE: both clients are fakes. The Claude tests need the `anthropic` package (requirements.txt)
and are skipped without it. Run from firebase-functions/:
    python -m pytest tests/test_desk_widget_models.py -q
"""

import json
import os
import sys
from types import SimpleNamespace

import pytest
from google import genai
from google.genai import types

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))

import desk_widget_logic as logic  # noqa: E402
import desk_widget_models as models  # noqa: E402

SCHEMA = logic.answer_schema()
BLOCKS = ['{"request":{}}', '{"app_data":{}}']
SECRET = "wish text echoed by the provider"


def test_only_the_two_allowed_models_and_a_safe_default():
    assert models.resolve_model("claude-haiku-5-5") == "claude-haiku-5-5"
    for value in ("gemini-3.5-flash", "claude-opus-5-6", "", None, 5):
        assert models.resolve_model(value) == models.DEFAULT_MODEL == "gemini-3.5-flash-lite"
    assert isinstance(models.executor_for("gemini-3.5-flash-lite", object()), models.GeminiExecutor)
    assert isinstance(models.executor_for("claude-haiku-5-5", object()), models.ClaudeExecutor)


# --- Gemini: the real SDK over a fake transport, so retries and the wire body are real -------------

def _gemini(handler):
    httpx = pytest.importorskip("httpx")
    seen = []

    def transport(request):
        seen.append(request)
        reply = handler(httpx)
        if isinstance(reply, Exception):
            raise reply
        return reply

    client = genai.Client(api_key="fake", http_options=types.HttpOptions(
        httpx_client=httpx.Client(transport=httpx.MockTransport(transport))))
    return models.GeminiExecutor("gemini-3.5-flash-lite", client), seen


def _gemini_reply(text='{"outcome":"cannot"}', finish="STOP"):
    return lambda httpx: httpx.Response(200, json={
        "candidates": [{"content": {"role": "model", "parts": [{"text": text}]}, "finishReason": finish}],
        "usageMetadata": {"promptTokenCount": 900, "candidatesTokenCount": 40},
    })


def test_gemini_request_and_reply():
    executor, seen = _gemini(_gemini_reply())
    reply = executor.generate("rules", BLOCKS, SCHEMA, timeout=20.0)
    assert reply == models.ModelReply('{"outcome":"cannot"}', 900, 40)
    assert seen[0].url.path.endswith("/models/gemini-3.5-flash-lite:generateContent")
    body = json.loads(seen[0].content)
    config = body["generationConfig"]
    assert config["responseMimeType"] == "application/json"
    assert config["responseJsonSchema"] == SCHEMA
    assert config["thinkingConfig"] == {"thinking_level": "MINIMAL"}  # and no budget: a 400 here
    assert "temperature" not in config
    assert [part["text"] for part in body["contents"][0]["parts"]] == BLOCKS
    assert body["systemInstruction"]["parts"][0]["text"] == "rules"
    assert seen[0].extensions["timeout"]["read"] == 20.0


@pytest.mark.parametrize("status,retryable", [(503, True), (429, True), (400, False), (403, False)])
def test_gemini_http_errors_are_one_attempt_without_provider_text(status, retryable):
    executor, seen = _gemini(lambda httpx: httpx.Response(status, json={"error": {"code": status, "message": SECRET}}))
    with pytest.raises(models.ModelError) as error:
        executor.generate("rules", BLOCKS, SCHEMA, timeout=20.0)
    assert (error.value.kind, error.value.retryable, len(seen)) == (f"http_{status}", retryable, 1)
    assert SECRET not in str(error.value)


def test_gemini_timeout_is_one_attempt():
    executor, seen = _gemini(lambda httpx: httpx.ReadTimeout(SECRET))
    with pytest.raises(models.ModelError) as error:
        executor.generate("rules", BLOCKS, SCHEMA, timeout=20.0)
    assert (error.value.kind, len(seen)) == ("timeout", 1)


@pytest.mark.parametrize("text,finish,kind", [("{", "MAX_TOKENS", "finish_max_tokens"), ("", "STOP", "empty")])
def test_gemini_answers_without_a_whole_text(text, finish, kind):
    executor, _ = _gemini(_gemini_reply(text, finish))
    with pytest.raises(models.ModelError) as error:
        executor.generate("rules", BLOCKS, SCHEMA, timeout=20.0)
    assert error.value.kind == kind


def test_gemini_without_a_key_is_not_retried():
    with pytest.raises(models.ModelError) as error:
        models.GeminiExecutor("gemini-3.5-flash-lite", None).generate("rules", BLOCKS, SCHEMA, timeout=20.0)
    assert error.value.retryable is False


# --- Claude on Vertex: the real SDK over a fake transport -------------------------------------------

def _claude(handler):
    anthropic = pytest.importorskip("anthropic")
    httpx2 = pytest.importorskip("httpx2")
    seen = []

    def transport(request):
        seen.append(request)
        reply = handler(httpx2)
        if isinstance(reply, Exception):
            raise reply
        return reply

    client = anthropic.AnthropicVertex(
        project_id="demo-project", region="global", access_token="fake", max_retries=0,
        http_client=httpx2.Client(transport=httpx2.MockTransport(transport)))
    return models.ClaudeExecutor("claude-haiku-5-5", client), seen


def _claude_reply(content, stop="end_turn"):
    return lambda httpx2: httpx2.Response(200, json={
        "id": "msg_1", "type": "message", "role": "assistant", "model": "claude-haiku-5-5", "content": content,
        "stop_reason": stop, "stop_sequence": None, "usage": {"input_tokens": 900, "output_tokens": 60},
    })


def test_claude_request_and_reply():
    executor, seen = _claude(_claude_reply([
        {"type": "thinking", "thinking": "", "signature": "s"}, {"type": "text", "text": '{"outcome":"cannot"}'},
    ]))
    reply = executor.generate("rules", BLOCKS, SCHEMA, timeout=20.0)
    assert reply == models.ModelReply('{"outcome":"cannot"}', 900, 60)
    assert str(seen[0].url) == (
        "https://aiplatform.googleapis.com/v1/projects/demo-project/locations/global"
        "/publishers/anthropic/models/claude-haiku-5-5:rawPredict")
    body = json.loads(seen[0].content)
    assert body["output_config"] == {"effort": "low", "format": {"type": "json_schema", "schema": SCHEMA}}
    assert not {"temperature", "top_p", "top_k", "thinking", "fallbacks"} & set(body)
    assert body["system"] == "rules"
    assert [block["text"] for block in body["messages"][0]["content"]] == BLOCKS
    assert [message["role"] for message in body["messages"]] == ["user"]  # no prefill
    assert seen[0].extensions["timeout"]["read"] == 20.0


@pytest.mark.parametrize("status,retryable", [(529, True), (429, True), (400, False), (403, False), (404, False)])
def test_claude_http_errors_are_one_attempt_without_provider_text(status, retryable):
    executor, seen = _claude(lambda httpx2: httpx2.Response(
        status, json={"type": "error", "error": {"type": "api_error", "message": SECRET}}))
    with pytest.raises(models.ModelError) as error:
        executor.generate("rules", BLOCKS, SCHEMA, timeout=20.0)
    assert (error.value.kind, error.value.retryable, len(seen)) == (f"http_{status}", retryable, 1)
    assert SECRET not in str(error.value)


def test_claude_timeout_is_one_attempt():
    executor, seen = _claude(lambda httpx2: httpx2.ReadTimeout(SECRET))
    with pytest.raises(models.ModelError) as error:
        executor.generate("rules", BLOCKS, SCHEMA, timeout=20.0)
    assert (error.value.kind, len(seen)) == ("timeout", 1)


@pytest.mark.parametrize("stop", ["refusal", "max_tokens"])
def test_claude_text_counts_only_after_a_normal_end(stop):
    executor, _ = _claude(_claude_reply([{"type": "text", "text": "{}"}], stop))
    with pytest.raises(models.ModelError) as error:
        executor.generate("rules", BLOCKS, SCHEMA, timeout=20.0)
    assert error.value.kind == f"stop_{stop}"


def test_claude_client_has_no_sdk_retries(monkeypatch):
    pytest.importorskip("anthropic")
    monkeypatch.setattr(models.ClaudeExecutor, "_client", None)
    monkeypatch.setenv("DESK_WIDGET_VERTEX_PROJECT", "demo-project")
    monkeypatch.delenv("DESK_WIDGET_VERTEX_REGION", raising=False)
    client = models.ClaudeExecutor._shared_client()
    assert (client.max_retries, client.region, client.project_id) == (0, "global", "demo-project")
    assert models.ClaudeExecutor._shared_client() is client


def test_claude_without_the_package_is_a_code_and_not_a_crash(monkeypatch):
    monkeypatch.setitem(sys.modules, "anthropic", None)
    with pytest.raises(models.ModelError) as error:
        models.ClaudeExecutor("claude-haiku-5-5", SimpleNamespace()).generate("rules", BLOCKS, SCHEMA, timeout=20.0)
    assert (error.value.kind, error.value.retryable) == ("not_configured_ModuleNotFoundError", False)
