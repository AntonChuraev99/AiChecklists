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
    """Calls the function with the wallet and the model stubbed; returns (body, refund reasons)."""
    monkeypatch.setattr("firebase_admin._apps", {"[DEFAULT]": True})
    monkeypatch.setattr("firebase_admin.initialize_app", MagicMock())
    monkeypatch.setattr("firebase_admin.firestore.client", lambda: MagicMock())
    monkeypatch.setenv("GEMINI_API_KEY", "fake-key")
    monkeypatch.setenv("REVENUECAT_API_KEY", "sk_fake_key")
    import main

    def call(intent, entities=None, text="hello there", refund_works=True):
        refunds = []

        def refund(_user_id, reason):
            refunds.append(reason)
            return refund_works

        answer = MagicMock(text=json.dumps({"intent": intent, "entities": entities or {}, "confidence": 0.9}))
        monkeypatch.setattr(main, "validate_request", lambda r: (r.get_json(), None))
        monkeypatch.setattr(main, "resolve_experiment_model", lambda *a: ("model", "arm"))
        monkeypatch.setattr(main, "reserve_chat_credit", lambda _u: ("reserve", 41))
        monkeypatch.setattr(main, "refund_chat_credit", refund)
        monkeypatch.setattr(main, "increment_usage", lambda *a: None)
        monkeypatch.setattr(main, "call_gemini", lambda *a, **k: answer)
        with app.test_request_context(method="POST", json={"user_id": "uid-1", "text": text, "locale": "en"}):
            response = main.classify_chat_intent(request)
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
