"""desk_widget end to end over HTTP — OFFLINE (no deploy, no model, no Firebase).

Same harness as tests/test_voice_session.py: the REAL main.py handler with an in-memory Firestore,
a test clock and a scripted model provider. Run from firebase-functions/:
    python -m pytest tests/test_desk_widget_handler.py -q
"""

import itertools
import json
import logging
import os
import sys
from unittest.mock import MagicMock

import pytest
from flask import Flask

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, ROOT)

import desk_widget_logic as logic  # noqa: E402
import desk_widget_models as models  # noqa: E402

app = Flask(__name__)

START_BALANCE = 100
BUILD_COST, EDIT_COST = 23, 7  # served prices, different from every default in the code
WISH, LIST_NAME, TASK, TITLE = "zebra wish", "Quagga list", "Okapi task", "Tapir title"


class _Snapshot:
    def __init__(self, data):
        self._data = data
        self.exists = data is not None

    def get(self, field):
        return self._data.get(field)

    def to_dict(self):
        return json.loads(json.dumps(self._data, default=str)) if self.exists else None


class _DocRef:
    def __init__(self, store, key):
        self._store, self.key = store, key

    def get(self, transaction=None):
        if transaction is not None:
            assert not transaction.wrote, "Firestore refuses a read after a write in a transaction"
        return _Snapshot(self._store.get(self.key))


class _Collection:
    _auto = itertools.count()

    def __init__(self, store, name):
        self._store, self._name = store, name

    def document(self, doc_id=None):
        return _DocRef(self._store, f"{self._name}/{doc_id or f'auto{next(self._auto)}'}")


class _Transaction:
    def __init__(self, store):
        self._store, self.wrote = store, False

    def set(self, ref, data):
        self.wrote = True
        self._store[ref.key] = dict(data)

    def update(self, ref, data):
        self.wrote = True
        self._store[ref.key].update(data)


class FakeDb:
    def __init__(self):
        self.store = {}

    def collection(self, name):
        return _Collection(self.store, name)

    def transaction(self):
        return _Transaction(self.store)


class FakeModel:
    """Answers with [script] in order; the last entry repeats. An entry may be a callable."""

    def __init__(self, *script):
        self.script, self.calls = list(script), []

    def generate(self, system, payload, schema, *, timeout):
        self.calls.append({"system": system, "payload": payload, "schema": schema, "timeout": timeout})
        step = self.script[min(len(self.calls), len(self.script)) - 1]
        if callable(step):
            step = step()
        if isinstance(step, Exception):
            raise step
        text = step if isinstance(step, str) else json.dumps(step)
        return models.ModelReply(text=text, input_tokens=900, output_tokens=80)


def answer(**changes):
    recipe = {
        "title": TITLE, "measure": "done", "period": "week", "goal": 4, "target": None, "accent": "pink",
        "object": "barbell", "sheet": "week", "source": "list",
    }
    return {"outcome": "widget", "reason": None, "recipe": recipe, "list": "l1", "new_list": None, **changes}


INVALID = answer(list="l9")
CANNOT = answer(outcome="cannot", reason="outside_data", recipe=None, list=None)


@pytest.fixture(scope="module")
def main_module():
    """main.py imported once, with Firebase stubbed before its import-time client is created."""
    with pytest.MonkeyPatch.context() as patch:
        patch.setattr("firebase_admin._apps", {"[DEFAULT]": True})
        patch.setattr("firebase_admin.initialize_app", MagicMock())
        patch.setattr("firebase_admin.firestore.client", lambda: MagicMock())
        patch.setenv("GEMINI_API_KEY", "fake-key")
        patch.setenv("REVENUECAT_API_KEY", "sk_fake_key")

        import importlib
        import main as main_mod
        yield importlib.reload(main_mod)


@pytest.fixture
def main(main_module, monkeypatch):
    main_mod = main_module
    monkeypatch.setattr(main_mod, "db", FakeDb())
    monkeypatch.setattr("firebase_admin.firestore.transactional", lambda f: f)
    monkeypatch.setattr(main_mod, "_get_rc_server_template", lambda: None)
    monkeypatch.setattr(main_mod, "DESK_WIDGET_SYSTEM_PROMPT", "test instructions")
    main_mod.clock = [1_800_000_000.0]
    monkeypatch.setattr(main_mod, "_desk_widget_now", lambda: main_mod.clock[0])
    main_mod.db.store["users/u1"] = {"ai_credits": START_BALANCE}
    main_mod.db.store["remote_config/current"] = {
        "ai_action_cost": BUILD_COST, "ai_widget_edit_cost": EDIT_COST}
    return main_mod


@pytest.fixture
def model(main, monkeypatch):
    fake = FakeModel(answer())
    monkeypatch.setattr(main.desk_widget_models, "executor_for", lambda model_id, client: fake)
    return fake


def call(main, action="build", request_id="request-1", method="POST", raw=None, **fields):
    data = {"action": action, "user_id": "u1", "request_id": request_id}
    if action != "discard":
        data.update({
            "prompt": WISH, "locale": "en", "today": "2026-12-23", "recipe_version": 1,
            "objects": list(logic.OBJECTS), "lists": [{"id": "l1", "name": LIST_NAME, "open": 4, "done": 9, "dated": 1}],
            "dated_items": [{"id": "i1", "list": "l1", "title": TASK, "date": "2026-12-26"}],
        })
    if action == "edit":
        data["recipe"] = {"v": 1, "title": TITLE, "measure": "done", "accent": "pink"}
    data.update(fields)
    request = MagicMock(method=method)
    request.get_json.return_value = data if raw is None else raw
    with app.test_request_context():
        response = main.desk_widget(request)
        return response.status_code, response.get_json(silent=True)


def balance(main):
    return main.db.store["users/u1"]["ai_credits"]


def refund_log(main):
    return [doc for key, doc in main.db.store.items() if key.startswith("credits_refund_log/")]


def test_build_charges_the_served_price_and_returns_the_recipe(main, model):
    status, body = call(main)
    assert status == 200
    assert (body["outcome"], body["list"], body["recipe"]["v"]) == ("widget", "l1", 1)
    assert (body["credits_charged"], body["ai_credits"], balance(main)) == (BUILD_COST, 77, 77)
    assert (body["model_id"], body["attempts"]) == ("gemini-3.5-flash-lite", 1)


def test_edit_charges_its_own_served_price(main, model):
    status, body = call(main, "edit")
    assert (status, body["credits_charged"], body["ai_credits"]) == (200, EDIT_COST, START_BALANCE - EDIT_COST)
    assert "current_widget" in model.calls[0]["payload"][1]


def test_credits_info_shows_the_price_that_is_charged(main):
    request = MagicMock(method="POST")
    request.get_json.return_value = {"user_id": "u1"}
    with app.test_request_context():
        config = main.get_credits_info(request).get_json()["config"]
    assert (config["action_cost"], config["ai_widget_edit_cost"]) == (BUILD_COST, EDIT_COST)


def test_prices_fall_back_when_the_console_has_none(main, model):
    main.db.store["remote_config/current"] = {}
    assert call(main, "edit")[1]["credits_charged"] == logic.DEFAULT_EDIT_COST
    assert call(main, "build", "request-2")[1]["credits_charged"] == main.DEFAULT_AI_ACTION_COST


def test_a_repeat_gets_the_same_answer_without_a_model_call_or_a_charge(main, model):
    first = call(main)
    assert call(main) == first
    assert (len(model.calls), balance(main)) == (1, 77)


def test_an_invalid_answer_gets_one_more_call_with_the_violations(main, model):
    model.script = [INVALID, answer()]
    status, body = call(main)
    assert (status, body["attempts"], balance(main)) == (200, 2, 77)
    retry = json.loads(model.calls[1]["payload"][-1])
    assert retry["violations"] == [{"rule": "unknown_alias", "field": "list"}]
    assert model.calls[1]["payload"][:-1] == model.calls[0]["payload"]


@pytest.mark.parametrize("script,error", [
    ([INVALID], "invalid_output"),
    (["not json"], "invalid_output"),
    ([models.ModelError("timeout")], "model_failed"),
    ([models.ModelError("http_503"), INVALID], "invalid_output"),
    ([INVALID, models.ModelError("stop_refusal")], "model_failed"),
    ([RuntimeError("unexpected")], "model_failed"),
])
def test_two_failures_make_two_calls_and_exactly_one_refund(main, model, script, error):
    model.script = script
    status, body = call(main)
    assert (status, body["error"], body["error_code"]) == (502, error, error)
    assert (body["refunded"], body["credits_charged"], body["ai_credits"]) == (True, 0, START_BALANCE)
    assert len(model.calls) == logic.MAX_MODEL_CALLS == 2
    assert [entry["amount"] for entry in refund_log(main)] == [BUILD_COST]
    # Neither a repeat nor a discard moves the money again.
    assert call(main)[0] == 502
    assert call(main, "discard")[1]["refunded"] is False
    assert (balance(main), len(refund_log(main)), len(model.calls)) == (START_BALANCE, 1, 2)


def test_an_error_that_cannot_pass_is_not_tried_twice(main, model):
    model.script = [models.ModelError("http_403", retryable=False)]
    assert (call(main)[0], len(model.calls), balance(main)) == (502, 1, START_BALANCE)


def test_no_second_call_without_time_for_it(main, model, monkeypatch):
    seconds = [0.0]
    monkeypatch.setattr(main.time, "monotonic", lambda: seconds[0])

    def slow():
        seconds[0] += logic.MODEL_DEADLINE_SECONDS - logic.MODEL_CALL_MIN_SECONDS + 1
        return models.ModelError("timeout")

    model.script = [slow]
    assert (call(main)[0], len(model.calls), balance(main)) == (502, 1, START_BALANCE)


def test_impossible_wish_returns_the_credits(main, model):
    model.script = [CANNOT]
    status, body = call(main)
    assert (status, body["outcome"], body["reason"]) == (200, "cannot", "outside_data")
    assert (body["refunded"], body["credits_charged"], body["ai_credits"]) == (True, 0, START_BALANCE)
    assert len(model.calls) == 1


def test_needs_date_survives_a_late_cancel(main, model):
    recipe = {**answer()["recipe"], "measure": "countdown", "period": "any", "goal": None,
              "object": "calendar", "sheet": "rows"}
    model.script = [answer(outcome="needs_date", recipe=recipe)]
    status, body = call(main)
    assert (body["outcome"], "target" in body["recipe"], body["credits_charged"]) == ("needs_date", False, BUILD_COST)
    assert call(main, "discard") == (status, {**body, "already_done": True})


def test_a_late_cancel_returns_the_ready_widget_and_moves_no_money(main, model):
    status, body = call(main)
    stored = dict(main.db.store["ai_widget_requests/u1__request-1"])
    for _ in range(2):
        assert call(main, "discard") == (status, {**body, "already_done": True})
    assert (body["refunded"], body["credits_charged"], body["ai_credits"]) == (False, BUILD_COST, 77)
    assert main.db.store["ai_widget_requests/u1__request-1"] == stored
    assert (balance(main), refund_log(main), len(model.calls)) == (77, [], 1)
    assert call(main) == (status, body)


def test_a_cancel_in_time_says_so(main, model):
    seen = []
    model.script = [lambda: seen.append(call(main, "discard")) or answer()]
    assert call(main)[0] == 410
    assert seen == [(200, {"success": True, "refunded": True, "credits_charged": 0,
                           "ai_credits": START_BALANCE, "already_done": False})]


def test_a_cancel_during_the_model_call_wins(main, model):
    model.script = [lambda: call(main, "discard") and answer()]
    status, body = call(main)
    assert (status, body["error"], body["credits_charged"]) == (410, "discarded", 0)
    assert (balance(main), len(refund_log(main))) == (START_BALANCE, 1)


def test_a_takeover_during_a_slow_call_leaves_one_charge(main, model):
    inner = []

    def slow():
        main.clock[0] += logic.LEASE_SECONDS + 1
        inner.append(call(main))
        return models.ModelError("timeout")

    model.script = [slow, answer()]
    outer = call(main)
    assert inner[0][0] == 200
    # The late call failed, yet it answers with what the takeover stored and refunds nothing.
    assert outer == inner[0]
    assert (balance(main), refund_log(main)) == (77, [])


def test_repeats_and_other_requests_wait_for_the_running_one(main, model):
    seen = []
    model.script = [lambda: seen.extend([call(main), call(main, request_id="request-2")]) or answer()]
    assert call(main)[0] == 200
    (repeat_status, repeat), (busy_status, busy) = seen
    assert (repeat_status, repeat["error"], repeat["credits_charged"]) == (409, "in_progress", BUILD_COST)
    assert (busy_status, busy["error"], busy["credits_charged"]) == (409, "busy", 0)
    assert repeat["retry_after_ms"] > 0 and busy["retry_after_ms"] > 0
    assert balance(main) == 77


@pytest.mark.parametrize("user,reason", [({"ai_credits": BUILD_COST - 1}, "insufficient_credits"), (None, "no_user")])
def test_402_keeps_the_existing_body(main, model, user, reason):
    main.db.store.pop("users/u1")
    if user:
        main.db.store["users/u1"] = user
    status, body = call(main)
    assert (status, body["error"], body["reason"]) == (402, "insufficient credits", reason)
    assert (body["credits_charged"], body["ai_credits"]) == (0, (user or {}).get("ai_credits", 0))
    assert model.calls == []


@pytest.mark.parametrize("raw", [[], "x", {"user_id": "u1"}])
def test_400_never_charges(main, model, raw):
    status, body = call(main, raw=raw)
    assert (status, body["error"], body["credits_charged"], balance(main)) == (400, "invalid_request", 0, START_BALANCE)


def test_only_post_and_the_cors_preflight(main, model):
    assert call(main, method="GET")[0] == 400
    assert call(main, method="OPTIONS")[0] in (200, 204)
    assert model.calls == []


def test_the_switch_and_a_missing_prompt_answer_disabled(main, model, monkeypatch):
    main.db.store["remote_config/current"]["ai_widget_enabled"] = False
    assert call(main)[:1] + (call(main)[1]["error"],) == (503, "disabled")
    main.db.store["remote_config/current"]["ai_widget_enabled"] = True
    import prompts_private_example
    monkeypatch.setattr(main, "DESK_WIDGET_SYSTEM_PROMPT", prompts_private_example.DESK_WIDGET_SYSTEM_PROMPT)
    assert call(main)[0] == 503
    assert (model.calls, balance(main)) == ([], START_BALANCE)


def test_a_storage_failure_claims_nothing_and_the_same_id_recovers(main, model, monkeypatch):
    real, seen = main._desk_widget_commit, []

    def fails_on_finish(*args):
        seen.append(args)
        if len(seen) == 2:
            raise RuntimeError("firestore is down")
        return real(*args)

    monkeypatch.setattr(main, "_desk_widget_commit", fails_on_finish)
    status, body = call(main)
    assert (status, body["error"], body["credits_charged"], "ai_credits" in body) == (500, "internal", None, False)
    main.clock[0] += logic.LEASE_SECONDS + 1
    status, body = call(main)
    assert (status, body["credits_charged"], balance(main)) == (200, BUILD_COST, 77)


@pytest.mark.parametrize("served,expected", [
    ("claude-haiku-5-5", "claude-haiku-5-5"), ("", "gemini-3.5-flash-lite"),
    ("gemini-3.5-flash", "gemini-3.5-flash-lite"),  # allowed in the chat, not here
])
def test_the_model_comes_from_its_own_parameter(main, model, monkeypatch, served, expected):
    template = MagicMock()
    template.evaluate.return_value.get_string.side_effect = {"ai_model_desk_widget": served}.__getitem__
    monkeypatch.setattr(main, "_get_rc_server_template", lambda: template)
    assert call(main)[1]["model_id"] == expected
    assert "claude-haiku-5-5" not in main.MODEL_OVERRIDE_ALLOWLIST


def test_logs_and_documents_hold_no_text_of_the_person(main, model, caplog):
    caplog.set_level(logging.DEBUG)
    model.script = [f"{WISH} {LIST_NAME}", RuntimeError(f"bad request: {WISH} {TASK}")]
    call(main)
    model.script, model.calls = [INVALID, answer()], []
    call(main, "edit", "request-2")
    call(main, request_id="request-3", raw={"action": "build", "user_id": "u1", "request_id": "request-3", "prompt": [WISH]})
    call(main, "discard", "request-2")
    logged = "\n".join(record.getMessage() + str(record.exc_info or "") for record in caplog.records)
    assert "violations=['not_json:answer']" in logged
    stored = json.dumps(main.db.store, default=str)
    for text in (WISH, LIST_NAME, TASK):
        assert text not in logged and text not in stored
    assert TITLE not in logged


def test_the_deploy_timeout_fits_the_model_budget():
    with open(os.path.join(ROOT, "deploy.sh"), encoding="utf-8") as f:
        block = f.read().split("--entry-point=desk_widget ")[1].split("echo")[0]
    timeout = int(block.split("--timeout=")[1].split("s")[0])
    assert logic.MODEL_DEADLINE_SECONDS < timeout < logic.LEASE_SECONDS
    assert logic.MAX_MODEL_CALLS * logic.MODEL_CALL_TIMEOUT_SECONDS < logic.MODEL_DEADLINE_SECONDS
