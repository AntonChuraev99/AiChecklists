"""What a classified chat phrase costs (main.classify_chat_intent).

The classifier takes 1 credit before the model call. When it passes the phrase on, the assistant bills
its own turn, so keeping that credit made one answer cost 4 while the app promises "0 to 3".

Run from firebase-functions/:
    python -m pytest tests/test_classifier_credit.py -q
"""

import json
import os
import sys
from unittest.mock import MagicMock

import pytest
from flask import Flask, request

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))

app = Flask(__name__)


@pytest.fixture
def classify(monkeypatch):
    """Calls the function with the wallet and the model stubbed; returns (body, refund reasons).

    `status`, `refunds` and `sent_to_model` of the last call stay on the fixture.
    """
    monkeypatch.setattr("firebase_admin._apps", {"[DEFAULT]": True})
    monkeypatch.setattr("firebase_admin.initialize_app", MagicMock())
    monkeypatch.setattr("firebase_admin.firestore.client", lambda: MagicMock())
    monkeypatch.setenv("GEMINI_API_KEY", "fake-key")
    monkeypatch.setenv("REVENUECAT_API_KEY", "sk_fake_key")
    import main

    def call(intent, entities=None, text="hello there", refund_works=True, **request_fields):
        refunds = call.refunds = []
        call.sent_to_model = []

        def refund(_user_id, reason):
            refunds.append(reason)
            return refund_works

        answer = MagicMock(text=json.dumps({"intent": intent, "entities": entities or {}, "confidence": 0.9}))
        monkeypatch.setattr(main, "validate_request", lambda r: (r.get_json(), None))
        monkeypatch.setattr(main, "resolve_experiment_model", lambda *a: ("model", "arm"))
        monkeypatch.setattr(main, "reserve_chat_credit", lambda _u: ("reserve", 41))
        monkeypatch.setattr(main, "refund_chat_credit", refund)
        monkeypatch.setattr(main, "increment_usage", lambda *a: None)
        monkeypatch.setattr(main, "call_gemini", lambda *a, **k: call.sent_to_model.append((a, k)) or answer)
        payload = {"user_id": "uid-1", "text": text, "locale": "en", **request_fields}
        with app.test_request_context(method="POST", json=payload):
            response = main.classify_chat_intent(request)
        call.status = response.status_code
        return json.loads(response.get_data(as_text=True)), refunds

    return call


@pytest.mark.parametrize("intent", ["free_form", "unknown"])
def test_a_phrase_the_classifier_does_not_serve_is_free(classify, intent):
    body, refunds = classify(intent)
    assert body["intent"] == intent
    assert (body["credits_charged"], body["credits_remaining"]) == (0, 42)
    assert len(refunds) == 1


def test_a_served_phrase_costs_one_credit(classify):
    body, refunds = classify("find_items", {"query": "milk"}, text="find milk")
    assert body["intent"] == "find_items"
    assert (body["credits_charged"], body["credits_remaining"]) == (1, 41)
    assert refunds == []


def test_a_refund_that_did_not_land_is_not_reported_as_free(classify):
    body, _ = classify("free_form", refund_works=False)
    assert (body["credits_charged"], body["credits_remaining"]) == (1, 41)


# ─── the lists the app sent ─────────────────────────────────────────────────────

ADD_MILK = {"itemText": "молоко", "checklistHint": "продуктах"}


def test_a_list_nobody_has_goes_to_the_assistant_for_free(classify):
    """The app hands such a phrase to the assistant (3 credits), so this one made the reply cost 4."""
    body, refunds = classify("create_item", ADD_MILK, text="добавь молоко в продуктах", checklist_names=["Продукты"])
    assert body["intent"] == "free_form"
    assert (body["credits_charged"], body["credits_remaining"]) == (0, 42)
    assert len(refunds) == 1


@pytest.mark.parametrize("intent", ["create_item", "complete_item", "delete_item", "set_reminder"])
def test_every_command_that_names_a_list_is_checked(classify, intent):
    entities = {"itemText": "milk", "checklistHint": "Groseries", "dateIso": "2099-01-01T10:00:00Z"}
    body, refunds = classify(intent, entities, checklist_names=["Groceries"])
    assert (body["intent"], body["credits_charged"], len(refunds)) == ("free_form", 0, 1)
    body, refunds = classify(intent, {**entities, "checklistHint": "groceries"}, checklist_names=["Groceries"])
    assert (body["intent"], body["credits_charged"], len(refunds)) == (intent, 1, 0)


# The same rows as ToolCallDispatcherImplTest.namesUnknownList_followsTheRuleTheServerCopies.
@pytest.mark.parametrize("name, hint, known", [
    ("Продукты", "продукт", True),
    ("Продукты", " ПРОДУКТЫ ", True),
    ("Продукты", "продуктах", False),
    ("Shopping list", "shopping", True),
    ("Straße", "STRASSE", False),
    ("ΟΔΟΣ", "οδος", True),
    ("İstanbul", "istanbul", True),
    ("किराना", "किराना", True),
])
def test_names_match_as_in_the_app(classify, name, hint, known):
    body, _ = classify("create_item", {"itemText": "milk", "checklistHint": hint}, checklist_names=[name])
    assert (body["intent"] == "create_item") == known


def test_an_account_without_lists_knows_no_list(classify):
    body, refunds = classify("create_item", ADD_MILK, checklist_names=[])
    assert (body["intent"], body["credits_charged"], len(refunds)) == ("free_form", 0, 1)


@pytest.mark.parametrize("item", [None, "", "  ", ["milk"]])
def test_a_command_without_its_item_goes_to_the_assistant_for_free(classify, item):
    """The app cannot build the action and asks the assistant, which bills its own turn."""
    body, refunds = classify("create_item", {"itemText": item}, text="добавь", checklist_names=["Продукты"])
    assert (body["intent"], body["credits_charged"], len(refunds)) == ("free_form", 0, 1)


@pytest.mark.parametrize("no_names", [{}, {"checklist_names": None}, {"checklist_names": "Продукты"}])
def test_an_app_that_sends_no_names_is_served_as_before(classify, no_names):
    body, refunds = classify("create_item", ADD_MILK, **no_names)
    assert (body["intent"], body["entities"]) == ("create_item", ADD_MILK)
    assert (body["credits_charged"], refunds) == (1, [])
    body, refunds = classify("create_item", {}, text="добавь молоко", **no_names)
    assert (body["intent"], refunds) == ("create_item", [])


def test_a_flood_of_names_is_cut_and_junk_is_ignored(classify):
    milk = {"itemText": "milk", "checklistHint": "Last"}
    body, _ = classify("create_item", milk, checklist_names=[None, 7, {}, "", "Last"])
    assert body["intent"] == "create_item"
    body, _ = classify("create_item", milk, checklist_names=["x"] * 5000 + ["Last"])
    assert body["intent"] == "free_form"
    body, _ = classify("create_item", milk, checklist_names=["x" * 5000 + "Last"])
    assert body["intent"] == "free_form"


def test_list_names_reach_neither_the_model_nor_the_log(classify, caplog):
    caplog.set_level("DEBUG")
    classify("create_item", {"itemText": "milk", "checklistHint": "Work"}, checklist_names=["Zebra secret"])
    assert len(classify.sent_to_model) == 1
    assert "Zebra" not in repr(classify.sent_to_model)
    assert "Zebra" not in caplog.text


# ─── the credit comes back once, whatever fails ─────────────────────────────────

def test_an_error_after_the_refund_does_not_refund_again(classify, monkeypatch):
    import main
    monkeypatch.setattr(main, "create_success_response", MagicMock(side_effect=RuntimeError("boom")))
    try:
        classify("free_form")
    except RuntimeError:
        pass
    assert len(classify.refunds) == 1


def test_a_broken_prompt_template_returns_the_credit(classify, monkeypatch):
    import main
    monkeypatch.setattr(main, "CLASSIFY_CHAT_INTENT_PROMPT", "{no_such_field}")
    _, refunds = classify("find_items", {"query": "milk"}, text="find milk")
    assert classify.status == 500
    assert len(refunds) == 1


# ─── one verdict is one action on one task ──────────────────────────────────────

IN_HOME = {"checklistHint": "Дом", "dateIso": "2099-01-01T10:00:00Z"}


@pytest.mark.parametrize("names", [{}, {"checklist_names": ["Дом", "Дом и сад", "Home"]}])
@pytest.mark.parametrize("intent, item, text", [
    # Seen live: the app asked "Delete?" about one task of that name, found none, and the bread was lost.
    ("delete_item", "Полить кактус и Второе дело", "удали задачи Полить кактус и Второе дело из Дома, добавь хлеб"),
    ("delete_item", "Полить кактус", "удали задачи Полить кактус и Второе дело из Дома"),
    ("complete_item", "молоко, хлеб", "отметь молоко, хлеб в списке Дом"),
    ("complete_item", "milk and bread", "mark milk and bread as done in Home"),
    ("delete_item", "दूध और ब्रेड", "Дом से दूध और ब्रेड हटाओ"),
    ("set_reminder", "молоко", "напомни про молоко и хлеб из Дома завтра в 10"),
    ("delete_item", "молоко", "удали молоко из Дома добавь хлеб"),
    ("delete_item", "milk", "remove milk from Home\nbread too"),
    # The second action or thing is nowhere in the verdict.
    ("create_item", "хлеб", "добавь хлеб и удали молоко"),
    ("create_item", "хлеб", "добавь хлеб удали молоко"),
    ("create_item", "bread", "add bread, then remove milk"),
    ("create_item", "молоко", "добавь молоко и хлеб в Дом"),
    # The second action went into the name of the task.
    ("create_item", "хлеб и удали молоко", "добавь хлеб и удали молоко"),
    ("move_reminders", None, "перенеси напоминания на завтра и добавь хлеб"),
])
def test_a_phrase_with_two_actions_or_tasks_goes_whole_to_the_assistant(classify, names, intent, item, text):
    entities = {**IN_HOME, "itemText": item, "moveFrom": "today", "moveTo": "tomorrow"}
    body, refunds = classify(intent, entities, text=text, **names)
    assert (body["intent"], body["credits_charged"], len(refunds)) == ("free_form", 0, 1)


@pytest.mark.parametrize("intent, item, hint, text", [
    ("create_item", "молоко и хлеб", None, "добавь молоко и хлеб"),
    ("create_item", "молоко, хлеб, яйца", None, "добавь молоко, хлеб и яйца"),
    ("create_item", "milk", None, "please, add milk"),
    ("create_item", "молоко", None, "добавь молоко, пожалуйста"),
    ("create_item", "молоко", "Дом и сад", "добавь молоко в Дом и сад"),
    ("create_item", "молоко 2,5%", None, "добавь молоко 2,5%"),
    ("create_item", "remove old wallpaper", None, "add remove old wallpaper"),
    ("create_item", "Hand sanitizer", None, "add Hand sanitizer"),
    ("create_item", "индейку", None, "добавь индейку"),
    ("delete_item", "молоко", "Дом и сад", "удали молоко из списка Дом и сад"),
    ("delete_item", "Полить кактус", "Дом", "удали Полить кактус из Дома, пожалуйста"),
    ("complete_item", "milk", "Home", "mark milk as complete in Home"),
])
def test_a_phrase_with_one_action_is_served(classify, intent, item, hint, text):
    names = ["Дом", "Дом и сад", "Home"]
    body, refunds = classify(intent, {"itemText": item, "checklistHint": hint}, text=text, checklist_names=names)
    assert (body["intent"], body["credits_charged"], refunds) == (intent, 1, [])
