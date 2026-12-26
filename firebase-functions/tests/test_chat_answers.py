"""Bad chat answers found by chat_quality_eval.py on 2026-12-25, reproduced without the network.

Every test goes through the real handler (chat_agent / classify_chat_intent) with a fake Gemini and
fake credits, and checks either what the model is told or what the app receives.

Run:  python -m pytest firebase-functions/tests/test_chat_answers.py -q
"""

import json
import sys
from datetime import datetime, timezone
from pathlib import Path
from types import SimpleNamespace
from unittest import mock

import flask
import pytest

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

# main.py opens Firebase and Firestore at import time; neither is available in a unit test.
with mock.patch("firebase_admin.initialize_app"), \
     mock.patch("firebase_admin.firestore.client"):
    import main

from google.genai import types  # noqa: E402

# Friday 25 December 2026, 20:30 UTC.
NOW = datetime(2026, 12, 25, 20, 30, tzinfo=timezone.utc)
INDIA = 330    # already Saturday 02:00
MOSCOW = 180   # Friday 23:30


class FrozenDatetime(datetime):
    @classmethod
    def now(cls, tz=None):
        return NOW.astimezone(tz) if tz else NOW.replace(tzinfo=None)


class FakeGemini:
    """Answers with [parts] and keeps the arguments of the last call."""

    def __init__(self, parts):
        self.parts = parts
        self.models = self
        self.call = None

    def generate_content(self, **kwargs):
        self.call = kwargs
        content = types.Content(role="model", parts=self.parts)
        return types.GenerateContentResponse(candidates=[types.Candidate(content=content)])


@pytest.fixture
def server(monkeypatch):
    monkeypatch.setattr(main, "datetime", FrozenDatetime)
    monkeypatch.setattr(main, "assign_model_arm", lambda user, flow, default: (default, "control"))
    monkeypatch.setattr(main, "reserve_chat_completion_credits", lambda user: ("reserve", 97))
    monkeypatch.setattr(main, "reserve_chat_credit", lambda user: ("reserve", 99))
    monkeypatch.setattr(main, "get_user_credits", lambda user: 97)
    monkeypatch.setattr(main, "increment_usage", lambda *a: {})
    if "{context_block}" not in main.CHAT_AGENT_SYSTEM_TEMPLATE:  # the public stub drops the screen
        monkeypatch.setattr(main, "CHAT_AGENT_SYSTEM_TEMPLATE", "{context_block}")
    app = flask.Flask(__name__)

    def call(handler, body, *texts):
        gemini = FakeGemini([types.Part.from_text(text=t) for t in texts])
        monkeypatch.setattr(main, "gemini_client", gemini)
        with app.test_request_context(json={"user_id": "u", **body}, method="POST"):
            response = handler(flask.request)
        assert response.status_code == 200, response.get_data(as_text=True)
        return response.get_json(), gemini.call

    return SimpleNamespace(
        agent=lambda body, *texts: call(main.chat_agent, body, *(texts or ("ok",))),
        classify=lambda body, verdict: call(main.classify_chat_intent, body, json.dumps(verdict)),
    )


def _agent_prompt(server, **body):
    transcript = body.pop("transcript", [{"role": "user", "text": "hi"}])
    _, call = server.agent({"transcript": transcript, **body})
    return call["config"].system_instruction


# INDIA at NOW: the local date is a day ahead of the UTC one.
INDIA_CLOCK = main.CHAT_CLOCK_NOTE.format(
    today="Saturday 2026-12-26", time="02:00", utc_offset="+0530", tomorrow="Sunday 2026-12-27",
    week="Monday 2026-12-28, Tuesday 2026-12-29, Wednesday 2026-12-30, Thursday 2026-12-31, "
         "Friday 2027-01-01, Saturday 2027-01-02")


# ─── the clock ──────────────────────────────────────────────────────────────────

def test_agenda_times_are_shown_in_the_users_time_zone(server):
    """'What's on my plate today' answered 'due at 3:30 AM' for a 17:00 reminder."""
    prompt = _agent_prompt(
        server, timezone_offset_minutes=MOSCOW,
        context_screen={"kind": "agenda", "label": "25 Dec", "total_items": 1, "items": [
            {"text": "Send report", "list": "Work", "due": "2026-12-25T14:00:00Z", "has_reminder": True}]})
    row = next(line for line in prompt.splitlines() if line.startswith("- Send report"))
    assert "17:00" in row
    assert "14:00" not in row


def test_agent_is_told_the_local_day_not_only_the_utc_one(server):
    """After local midnight 'tomorrow' was set for today: the model counted from the UTC date."""
    prompt = _agent_prompt(server, timezone_offset_minutes=INDIA)
    assert INDIA_CLOCK in prompt


def test_classifier_is_told_the_local_day(server):
    _, call = server.classify({"text": "remind me tomorrow", "timezone_offset_minutes": INDIA},
                              {"intent": "unknown"})
    assert INDIA_CLOCK in call["contents"]


def test_later_rounds_do_not_tell_the_model_the_user_went_home(server):
    """The app sends the screen on round 1 only; round 2 used to claim 'on the home screen'."""
    prompt = _agent_prompt(server, transcript=[
        {"role": "user", "text": "remind me to call mom"},
        {"role": "model", "tool_calls": [{"id": "1", "name": "add_item", "args": {"item_text": "call mom"}}]},
        {"role": "tool", "tool_results": [{"id": "1", "name": "add_item", "result": {"status": "success"}}]},
    ])
    assert "The user is on the home screen" not in prompt
    assert main.CHAT_LATER_ROUND_NOTE in prompt


# ─── the classifier verdict, as the shipped app will execute it ─────────────────

FUTURE = "2026-12-28T10:00:00+03:00"
PAST = "2026-12-25T09:00:00+03:00"


@pytest.mark.parametrize("text, verdict, expected", [
    # The app has one move: today -> tomorrow. Any other pair of days moved the wrong reminders.
    ("перенеси напоминания с понедельника на среду",
     {"intent": "move_reminders", "entities": {"moveFrom": "2026-12-28", "moveTo": "2026-12-30"}}, "free_form"),
    ("перенеси напоминания", {"intent": "move_reminders", "entities": {}}, "free_form"),
    ("перенеси всё на завтра",
     {"intent": "move_reminders", "entities": {"moveFrom": "today", "moveTo": "tomorrow"}}, "move_reminders"),
    # The app looks for an existing task: a new one answered "not found".
    ("напомни завтра позвонить маме",
     {"intent": "set_reminder", "entities": {"itemText": "позвонить маме", "dateIso": FUTURE}}, "free_form"),
    ("remind me about milk in Groceries on Monday",
     {"intent": "set_reminder", "entities": {"itemText": "milk", "checklistHint": "Groceries", "dateIso": FUTURE}},
     "set_reminder"),
    # No date: the app silently invented "in 24 hours". A past one is refused by the app.
    ("remind me about milk in Groceries",
     {"intent": "set_reminder", "entities": {"itemText": "milk", "checklistHint": "Groceries", "dateIso": None}},
     "free_form"),
    ("remind me about milk in Groceries this morning",
     {"intent": "set_reminder", "entities": {"itemText": "milk", "checklistHint": "Groceries", "dateIso": PAST}},
     "free_form"),
    # The app creates the list EMPTY: the items the user dictated were lost.
    ("создай список подарков: лене серьги, папе книга",
     {"intent": "create_checklist", "entities": {"checklistName": "подарки"}}, "free_form"),
    # The app searches for the raw phrase, so only "find X" can match anything.
    ("что у меня сегодня?", {"intent": "find_items", "entities": {"query": "сегодня"}}, "free_form"),
    ("найди молоко", {"intent": "find_items", "entities": {"query": "молоко"}}, "find_items"),
    ("Find milk", {"intent": "find_items", "entities": {"query": "milk"}}, "find_items"),
    # Without a list the app looks in one list only.
    ("молоко купил", {"intent": "complete_item", "entities": {"itemText": "молоко"}}, "free_form"),
    ("удали молоко", {"intent": "delete_item", "entities": {"itemText": "молоко"}}, "free_form"),
    ("mark milk in Groceries",
     {"intent": "complete_item", "entities": {"itemText": "milk", "checklistHint": "Groceries"}}, "complete_item"),
    ("добавь молоко", {"intent": "create_item", "entities": {"itemText": "молоко"}}, "create_item"),
])
def test_only_verdicts_the_app_can_execute_reach_it(server, text, verdict, expected):
    body, _ = server.classify({"text": text, "timezone_offset_minutes": MOSCOW}, verdict)
    assert body["intent"] == expected


@pytest.mark.parametrize("text, query, sends_names, expected", [
    # The app of the store searches for «молоко?» and finds nothing; the new one drops the sign.
    ("Найди молоко?", "молоко", False, "free_form"),
    ("Найди молоко?", "молоко?", False, "free_form"),
    ("find milk!", "milk", False, "free_form"),
    ("Найди молоко?", "молоко", True, "find_items"),
    ("Найди молоко ?!", "молоко?", True, "find_items"),
    ("find ?", None, True, "free_form"),
])
def test_a_search_is_served_only_if_the_app_looks_for_the_same_words(server, text, query, sends_names, expected):
    names = {"checklist_names": ["Продукты"]} if sends_names else {}
    body, _ = server.classify({"text": text, **names}, {"intent": "find_items", "entities": {"query": query}})
    assert body["intent"] == expected


def _hint_for_the_app(server, hint, **names):
    body, _ = server.classify(
        {"text": "add tea", **names}, {"intent": "create_item", "entities": {"itemText": "tea", "checklistHint": hint}})
    assert body["intent"] == "create_item"
    return body["entities"]["checklistHint"]


@pytest.mark.parametrize("hint, names, expected", [
    # The app looks for the hint inside the names: «किराना लिस्ट» never matched the list «किराना».
    ("किराना लिस्ट", ["किराना"], "किराना"),
    ("список продуктов", ["Магазин продуктов"], "продуктов"),
    ("shopping list", ["Shopping"], "shopping"),
    ("the Work checklist", ["Work"], "Work"),
    ("Listings", ["Listings"], "Listings"),
    ("Чистка", ["Чистка"], "Чистка"),
    # The full name wins: the bare one fits both lists, and the app asked which.
    ("Список покупок", ["Список покупок", "План покупок"], "Список покупок"),
    ("список покупок", ["Мой список покупок", "План покупок"], "список покупок"),
    # Only the word "list" names no list, unless one is called exactly that.
    ("list", ["Shopping list", "Work"], None),
    ("список", ["Список", "Список покупок"], "список"),
])
def test_list_hint_is_the_name_the_app_will_find(server, hint, names, expected):
    assert _hint_for_the_app(server, hint, checklist_names=names) == expected


@pytest.mark.parametrize("hint", ["Список покупок", "shopping list", "список", "Work"])
def test_an_app_that_sends_no_names_gets_the_hint_untouched(server, hint):
    """Without the names nobody knows whether the shorter hint fits more lists than the full one."""
    assert _hint_for_the_app(server, hint) == hint


# ─── the reply ──────────────────────────────────────────────────────────────────

def test_reply_split_into_parts_has_no_line_break_inside_a_sentence(server):
    """Shown to the user as 'You', a new line, then ' have one item scheduled'."""
    body, _ = server.agent({"transcript": [{"role": "user", "text": "hi"}]}, "You", " have one item.")
    assert body["content"] == "You have one item."


def test_agent_survives_a_short_gemini_overload(server):
    """One 503 'high demand' became an error bubble; Analyze has retried since 2026-11-20."""
    _, call = server.agent({"transcript": [{"role": "user", "text": "hi"}]})
    options = call["config"].http_options
    assert options is not None and options.retry_options.attempts >= 2


def test_auto_language_keeps_the_script(server):
    prompt = _agent_prompt(server)
    assert main.CHAT_SAME_SCRIPT_NOTE in prompt


@pytest.mark.parametrize("text, letters", [
    ("mark slides as done", "Latin"),
    ("aaj kya kya karna hai", "Latin"),
    ("что у меня сегодня?", "Cyrillic"),
    ("добавь iPhone в покупки", "Cyrillic"),
    ("आज क्या करना है", "Devanagari"),
])
def test_agent_is_told_the_alphabet_of_the_last_message(server, text, letters):
    """'mark slides as done' was answered «Готово»: short messages lost to the prompt's examples."""
    prompt = _agent_prompt(server, transcript=[
        {"role": "user", "text": "привет" if letters != "Cyrillic" else "hello"},
        {"role": "model", "text": "ok"}, {"role": "user", "text": text}])
    assert main.CHAT_REPLY_SCRIPT_NOTE.format(script=letters) in prompt


def test_explicit_reply_language_wins_over_the_alphabet(server):
    prompt = _agent_prompt(server, response_language="hi")
    assert "in Hindi" in prompt
    assert main.CHAT_REPLY_SCRIPT_NOTE.format(script="Latin") not in prompt


@pytest.mark.parametrize("screen, knows_dates", [
    ({"context_screen": {"kind": "inbox", "label": "Inbox", "items": [{"text": "pay", "has_reminder": True}]}}, False),
    ({"context_checklist": {"name": "Work"}}, False),
    ({}, False),
    ({"context_screen": {"kind": "agenda", "label": "25 Dec", "items": []}}, True),
])
def test_agent_knows_when_it_cannot_see_dates(server, screen, knows_dates):
    """«Посмотрел календарь, задач нет» was said from the inbox, with a reminder set for that day."""
    prompt = _agent_prompt(server, **screen)
    assert (main.CHAT_NO_DATES_NOTE not in prompt) == knows_dates


# ─── an empty answer and the time of the function ───────────────────────────────

class SlowEmptyGemini:
    """Says nothing, after [seconds] on the fake clock; keeps the time budget of every call."""

    def __init__(self, clock, seconds):
        self.clock, self.seconds, self.budgets, self.models = clock, seconds, [], self

    def generate_content(self, **kwargs):
        options = kwargs["config"].http_options
        self.budgets.append(options.retry_options.attempts * options.timeout / 1000)
        self.clock.now += self.seconds
        return types.GenerateContentResponse(candidates=[types.Candidate(content=types.Content(role="model", parts=[]))])


@pytest.mark.parametrize("first_call_took, calls", [(1, 2), (45, 2), (51, 1)])
def test_an_empty_answer_is_refunded_before_the_platform_kills_the_function(server, monkeypatch, first_call_took, calls):
    """Two calls of up to 50 s each outlive the 60 s of chat_agent, and a killed request refunds nothing."""
    clock = SimpleNamespace(now=1000.0)
    monkeypatch.setattr(main.time, "monotonic", lambda: clock.now)
    refunds = []
    monkeypatch.setattr(main, "refund_chat_completion_credits", lambda user, reason: refunds.append(reason) or True)
    gemini = SlowEmptyGemini(clock, first_call_took)
    monkeypatch.setattr(main, "gemini_client", gemini)
    with flask.Flask(__name__).test_request_context(
            json={"user_id": "u", "transcript": [{"role": "user", "text": "hi"}]}, method="POST"):
        body = main.chat_agent(flask.request).get_json()
    assert (body["type"], body["credits_remaining"], len(refunds)) == ("final", 100, 1)
    assert len(gemini.budgets) == calls
    if calls == 2:
        assert first_call_took + gemini.budgets[1] <= main.ANALYZE_DEADLINE_SECONDS
