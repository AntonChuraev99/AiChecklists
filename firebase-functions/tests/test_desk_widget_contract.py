"""Desk widget recipe v1 — the case file shared with the Kotlin client, and the answer schema.

Pure: no network, no Firebase, no model. Run from firebase-functions/:
    python -m pytest tests/test_desk_widget_contract.py -q
"""

import json
import os
import sys

import pytest

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, ROOT)

import desk_widget_logic as logic  # noqa: E402


def _load(name):
    with open(os.path.join(ROOT, "contracts", name), encoding="utf-8") as f:
        return json.load(f)


CONTRACT = _load("desk_ai_recipe_v1.cases.json")
CASES = CONTRACT["cases"]


def _context(case):
    raw = case.get("context", CONTRACT["context"])
    return logic.AnswerContext(
        today=logic.parse_day(raw["today"]), version=raw["recipe_version"], objects=tuple(raw["objects"]),
        lists=frozenset(raw["lists"]), dated_items=frozenset(raw["dated_items"]),
    )


@pytest.mark.parametrize("case", CASES, ids=[c["name"] for c in CASES])
def test_shared_case(case):
    expect = case["expect"]
    if "input_text" in case:
        with pytest.raises(ValueError):
            logic.decode_model_answer(case["input_text"])
        assert expect == {"accepted": False, "violations": ["not_json"]}
        return
    verdict = logic.validate_answer(case["input"], _context(case))
    assert verdict.accepted is expect["accepted"], verdict
    if verdict.accepted:
        assert verdict.result == expect["answer"]
        assert set(verdict.repairs) == set(expect["repairs"])
        # A canonical answer is stable: the client re-validates it before storing.
        again = logic.validate_answer(verdict.result, _context(case))
        assert (again.result, again.repairs) == (verdict.result, ())
    else:
        assert {v.code for v in verdict.violations} == set(expect["violations"])


def test_the_case_file_covers_every_rule_of_the_spec():
    rejected = {c["rule"] for c in CASES if not c["expect"]["accepted"]}
    repaired = {c["rule"] for c in CASES if c["expect"].get("repairs")}
    assert {f"hard {n}" for n in range(1, 10)} | {"size"} <= rejected
    assert {f"soft {n}" for n in range(1, 6)} | {"binding"} <= repaired


def test_schema_file_matches_the_code():
    schema = _load("desk_ai_recipe_v1.schema.json")
    for key in ("$schema", "title"):
        schema.pop(key)
    assert schema == logic.answer_schema(contract=True)


def test_accepted_answers_fit_the_contract_schema():
    jsonschema = pytest.importorskip("jsonschema")
    validator = jsonschema.Draft202012Validator(_load("desk_ai_recipe_v1.schema.json"))
    for case in CASES:
        if case["expect"]["accepted"]:
            validator.validate(case["expect"]["answer"])


def _walk(node):
    yield node
    for child in node.values() if isinstance(node, dict) else node if isinstance(node, list) else ():
        if isinstance(child, (dict, list)):
            yield from _walk(child)


def test_model_schema_keeps_to_what_both_providers_accept():
    schema = logic.answer_schema()
    for node in _walk(schema):
        if not isinstance(node, dict):
            continue
        assert not {"oneOf", "allOf", "const", "minimum", "maximum", "minLength", "maxLength"} & set(node)
        if "anyOf" in node:
            assert "type" not in node
        if node.get("type") == "object" and "properties" in node:
            assert node["additionalProperties"] is False
            assert set(node["required"]) == set(node["properties"])


def test_model_schema_offers_only_what_the_client_can_draw():
    objects = ("calendar", "basket", "roller", "plant", "jar")
    recipe = logic.answer_schema(objects)["properties"]["recipe"]["anyOf"][0]
    assert recipe["properties"]["object"]["enum"] == list(objects)


def test_model_answer_gets_the_version_and_lower_case_enums():
    answer = logic.decode_model_answer(json.dumps({
        "outcome": "Widget", "reason": None, "list": "l1", "new_list": None,
        "recipe": {
            "title": "Trip Starts In", "measure": "Countdown", "period": "Any", "goal": None,
            "target": {"type": "Next_Due"}, "accent": "BLUE", "object": "Calendar", "sheet": "Rows",
            "source": "List",
        },
    }))
    verdict = logic.validate_answer(answer, _context({}))
    assert verdict.accepted, verdict
    assert verdict.result["recipe"]["v"] == logic.RECIPE_VERSION
    assert verdict.result["recipe"]["title"] == "Trip Starts In"  # text keeps its case
