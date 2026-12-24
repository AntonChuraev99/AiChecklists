"""Pure logic of the `desk_widget` function: a wish in words -> a widget recipe.

No Firestore, no HTTP, no model SDK here (same pattern as credits_logic.py / voice_logic.py), so
every money and validation branch is unit-testable. main.py owns the transaction and the response
objects, desk_widget_models.py owns the model calls.

Contract: docs/designs/ai-widget-2026-12-23/FEATURE_SPEC.md §3 (recipe) and §6 (function). The
validation rules are shared with the Kotlin client through contracts/desk_ai_recipe_v1.cases.json:
change a rule here and the case file has to change with it.

Never log a wish, a list name, a task title or a widget title. Violations and repairs carry rule
codes and field names from this file only, never text that came from the request or the model.
"""

import json
import re
from dataclasses import dataclass
from datetime import date, datetime, timedelta, timezone
from typing import Any, Callable

from credits_logic import reservation_decision

# ---------------------------------------------------------------------------
# Recipe v1: closed lists
# ---------------------------------------------------------------------------

RECIPE_VERSION = 1

MEASURES = ("countdown", "done", "progress", "left", "active_days")
PERIODS = ("any", "today", "week", "month", "year")
ACCENTS = ("blue", "green", "peach", "lilac", "pink", "amber", "graphite")
OBJECTS = ("calendar", "shelf", "barbell", "basket", "roller", "plant", "jar")
SHEETS = ("rows", "week", "month")
SOURCES = ("list", "all_lists")
TARGET_TYPES = ("item", "date", "next_due")

DEFAULT_OBJECTS = {
    "countdown": "calendar",
    "done": "jar",
    "progress": "roller",
    "left": "basket",
    "active_days": "plant",
}
# Measures whose number does not depend on a period.
PERIODLESS_MEASURES = ("countdown", "progress")
# Sheets that need a measure counting completed days; every other measure falls back to rows.
SHEET_MEASURES = {"week": ("done", "active_days"), "month": ("active_days",)}

OUTCOMES = ("widget", "needs_date", "cannot")
CANNOT_REASONS = ("outside_data", "not_supported", "unclear")

TITLE_MAX_CHARS = 28
GOAL_MIN, GOAL_MAX = 1, 999
TARGET_MAX_YEARS = 10
RECIPE_MAX_BYTES = 2048

_RECIPE_FIELDS = (
    "v", "title", "measure", "period", "goal", "target", "accent", "object", "sheet", "source",
)
_TARGET_FIELDS = {"item": ("type", "itemId"), "date": ("type", "isoDate"), "next_due": ("type",)}

# ---------------------------------------------------------------------------
# Request limits
# ---------------------------------------------------------------------------

ACTIONS = ("build", "edit", "discard")
PROMPT_MAX_CHARS = 300
MAX_LISTS = 40
MAX_DATED_ITEMS = 20
NAME_MAX_CHARS = 60
MAX_COUNT = 9999
DEFAULT_LOCALE = "en"

_ALIAS_RE = re.compile(r"[A-Za-z][A-Za-z0-9]{0,11}")
# No underscore: "{user_id}__{request_id}" must split back in exactly one way.
_REQUEST_ID_RE = re.compile(r"[A-Za-z0-9-]{8,64}")
_USER_ID_RE = re.compile(r"[^/\s]{1,128}")
_LOCALE_RE = re.compile(r"[A-Za-z]{2,3}(?:[-_][A-Za-z0-9]{2,8}){0,2}")
_DAY_RE = re.compile(r"([0-9]{4})-([0-9]{2})-([0-9]{2})")

# ---------------------------------------------------------------------------
# Money and lifecycle (FEATURE_SPEC §6.3)
# ---------------------------------------------------------------------------

DEFAULT_EDIT_COST = 3
# Longer than the 60 s function timeout: an expired lease means the instance is dead, not slow.
LEASE_SECONDS = 90
MAX_TAKEOVERS = 2  # the third one refunds and fails
RETENTION = timedelta(days=7)
RETRY_AFTER_MS = 2500
# Pauses between attempts of one transaction under contention, each spread by +-50%. No attempt
# starts later than COMMIT_RETRY_SECONDS after the first: storing the answer comes after
# MODEL_DEADLINE_SECONDS and still has to fit the 60 s function timeout.
COMMIT_RETRY_PAUSES = (0.1, 0.2, 0.4, 0.8)
COMMIT_RETRY_SECONDS = 3.0

STATUS_RUNNING = "running"
STATUS_DONE = "done"
STATUS_FAILED = "failed"
STATUS_DISCARDED = "discarded"

ERROR_MODEL_FAILED = "model_failed"
ERROR_INVALID_OUTPUT = "invalid_output"

# ---------------------------------------------------------------------------
# Model budget (FEATURE_SPEC §6.4)
# ---------------------------------------------------------------------------

MAX_MODEL_CALLS = 2
MODEL_CALL_TIMEOUT_SECONDS = 20.0
# Counted from handler entry; the rest of the 60 s is kept for the refund and the response.
MODEL_DEADLINE_SECONDS = 52.0
# A call with less time than this would most likely time out and still cost money.
MODEL_CALL_MIN_SECONDS = 5.0


# ===========================================================================
# Text
# ===========================================================================

# Becomes a space: C0/C1 controls (line breaks included) and the Unicode line separators.
_CONTROL_RE = re.compile("[\u0000-\u001f\u007f-\u009f\u2028\u2029]")
# Removed: zero-width space, BOM, bidi marks and overrides, lone surrogates. U+200C / U+200D stay:
# Hindi conjuncts and emoji sequences need them.
_INVISIBLE_RE = re.compile("[\u200b\u200e\u200f\u202a-\u202e\u2066-\u2069\ufeff\ud800-\udfff]")
_SPACES_RE = re.compile("[ \u00a0\u1680\u2000-\u200a\u202f\u205f\u3000]+")
_LINK_RE = re.compile(r"[A-Za-z][A-Za-z0-9+.\-]*://[^ ]*|[Ww]{3}\.[^ ]+")


def clean_text(text: str, strip_links: bool = False) -> str:
    """One line without control or invisible characters, single spaces, trimmed."""
    text = _INVISIBLE_RE.sub("", _CONTROL_RE.sub(" ", text))
    text = _SPACES_RE.sub(" ", text)
    if strip_links:
        text = _SPACES_RE.sub(" ", _LINK_RE.sub("", text))
    return text.strip(" ")


def cut_at_word(text: str, limit: int) -> str:
    """At most [limit] code points; cut at the last space that fits, mid-word when there is none."""
    if len(text) <= limit:
        return text
    if text[limit] == " ":
        return text[:limit].rstrip(" ")
    space = text.rfind(" ", 0, limit)
    return text[:space].rstrip(" ") if space > 0 else text[:limit]


def parse_day(value: Any) -> date | None:
    """A real calendar day written as yyyy-MM-dd, else None."""
    match = _DAY_RE.fullmatch(value) if isinstance(value, str) else None
    if not match:
        return None
    try:
        return date(*(int(part) for part in match.groups()))
    except ValueError:
        return None


def _is_int(value: Any) -> bool:
    return isinstance(value, int) and not isinstance(value, bool)


def compact_json(value: Any) -> str:
    return json.dumps(value, ensure_ascii=False, separators=(",", ":"))


# ===========================================================================
# Request
# ===========================================================================

@dataclass(frozen=True)
class WidgetRequest:
    """A cleaned `build` / `edit` / `discard` request. Only discard leaves the content empty."""
    action: str
    user_id: str
    request_id: str
    prompt: str = ""
    locale: str = DEFAULT_LOCALE
    today: date | None = None
    version: int = RECIPE_VERSION
    objects: tuple[str, ...] = OBJECTS
    lists: tuple[dict, ...] = ()
    dated_items: tuple[dict, ...] = ()
    current: dict | None = None  # edit only: {"recipe": ..., "list" | "new_list": ...}

    def context(self) -> "AnswerContext":
        return AnswerContext(
            today=self.today,
            version=self.version,
            objects=self.objects,
            lists=frozenset(entry["id"] for entry in self.lists),
            dated_items=frozenset(entry["id"] for entry in self.dated_items),
        )


class InvalidRequest(ValueError):
    """The request is refused with 400 before any credit moves. [field] is safe to log."""

    def __init__(self, field_name: str):
        super().__init__(field_name)
        self.field = field_name


def parse_request(data: Any) -> WidgetRequest:
    """Clean and cap the body. Raises InvalidRequest on a malformed one.

    Too much content is cut (the client has the same limits); a wrong shape is refused, because it
    means a client defect and guessing would charge credits for a widget nobody asked for.
    """
    if not isinstance(data, dict):
        raise InvalidRequest("body")
    action = data.get("action")
    if action not in ACTIONS:
        raise InvalidRequest("action")
    user_id = data.get("user_id")
    if not isinstance(user_id, str) or not _USER_ID_RE.fullmatch(user_id):
        raise InvalidRequest("user_id")
    request_id = data.get("request_id")
    if not isinstance(request_id, str) or not _REQUEST_ID_RE.fullmatch(request_id):
        raise InvalidRequest("request_id")
    if action == "discard":
        return WidgetRequest(action=action, user_id=user_id, request_id=request_id)

    prompt = data.get("prompt")
    prompt = clean_text(prompt)[:PROMPT_MAX_CHARS].strip(" ") if isinstance(prompt, str) else ""
    if not prompt:
        raise InvalidRequest("prompt")
    today = parse_day(data.get("today"))
    if today is None:
        raise InvalidRequest("today")
    # A version this server cannot write is refused, not downgraded: the client would reject the
    # answer after paying for it.
    if not _is_int(data.get("recipe_version")) or data["recipe_version"] != RECIPE_VERSION:
        raise InvalidRequest("recipe_version")
    objects = data.get("objects")
    if not isinstance(objects, list):
        raise InvalidRequest("objects")
    known_objects = tuple(name for name in OBJECTS if name in objects)
    # A repair falls back to these, so a client that cannot draw one is not a v1 client.
    if any(name not in known_objects for name in DEFAULT_OBJECTS.values()):
        raise InvalidRequest("objects")

    locale = data.get("locale")
    if not isinstance(locale, str) or not _LOCALE_RE.fullmatch(locale):
        locale = DEFAULT_LOCALE
    lists = _parse_lists(data.get("lists"))
    list_ids = {entry["id"] for entry in lists}
    items = _parse_dated_items(data.get("dated_items"), list_ids, today)
    current = None
    if action == "edit":
        current = _parse_current(data, list_ids, {entry["id"] for entry in items})
    return WidgetRequest(
        action=action, user_id=user_id, request_id=request_id, prompt=prompt, locale=locale,
        today=today, objects=known_objects, lists=lists, dated_items=items, current=current,
    )


def _entries(value: Any, field_name: str, limit: int) -> list[dict]:
    if value is None:
        return []
    if not isinstance(value, list):
        raise InvalidRequest(field_name)
    entries = value[:limit]
    seen = set()
    for entry in entries:
        alias = entry.get("id") if isinstance(entry, dict) else None
        if not isinstance(alias, str) or not _ALIAS_RE.fullmatch(alias) or alias in seen:
            raise InvalidRequest(field_name)
        seen.add(alias)
    return entries


def _name(value: Any) -> str:
    return cut_at_word(clean_text(value), NAME_MAX_CHARS) if isinstance(value, str) else ""


def _count(value: Any) -> int:
    return max(0, min(value, MAX_COUNT)) if _is_int(value) else 0


def _parse_lists(value: Any) -> tuple[dict, ...]:
    return tuple(
        {
            "id": entry["id"],
            "name": _name(entry.get("name")),
            "open": _count(entry.get("open")),
            "done": _count(entry.get("done")),
            "dated": _count(entry.get("dated")),
        }
        for entry in _entries(value, "lists", MAX_LISTS)
    )


def _parse_dated_items(value: Any, list_ids: set, today: date) -> tuple[dict, ...]:
    items = []
    for entry in _entries(value, "dated_items", MAX_DATED_ITEMS):
        day = parse_day(entry.get("date"))
        if day is None or day < today:
            continue  # the contract sends dates from today on; a past one cannot be a target
        parent = entry.get("list")
        items.append({
            "id": entry["id"],
            "list": parent if isinstance(parent, str) and parent in list_ids else None,
            "title": _name(entry.get("title")),
            "date": day.isoformat(),
        })
    return tuple(items)


def _parse_current(data: dict, list_ids: set, item_ids: set) -> dict:
    """The version being edited, reduced to known values.

    Deliberately not validate_answer: a kept widget may be legitimately stale (its date has
    passed, its task lost the date), and that must not block the edit that fixes it.
    """
    recipe = data.get("recipe")
    if not isinstance(recipe, dict) or _recipe_bytes(recipe) > RECIPE_MAX_BYTES:
        raise InvalidRequest("recipe")
    current: dict[str, Any] = {}
    if isinstance(recipe.get("title"), str):
        current["title"] = cut_at_word(clean_text(recipe["title"], strip_links=True), TITLE_MAX_CHARS)
    for key, allowed in _ENUM_FIELDS.items():
        if isinstance(recipe.get(key), str) and recipe[key] in allowed:
            current[key] = recipe[key]
    if _is_int(recipe.get("goal")) and GOAL_MIN <= recipe["goal"] <= GOAL_MAX:
        current["goal"] = recipe["goal"]
    target = recipe.get("target")
    if isinstance(target, dict):
        day = parse_day(target.get("isoDate"))
        if target.get("type") == "next_due":
            current["target"] = {"type": "next_due"}
        elif target.get("type") == "date" and day:
            current["target"] = {"type": "date", "isoDate": day.isoformat()}
        elif target.get("type") == "item" and target.get("itemId") in item_ids:
            current["target"] = {"type": "item", "itemId": target["itemId"]}
    if "measure" not in current:
        raise InvalidRequest("recipe")
    result: dict[str, Any] = {"recipe": current}
    # Optional: the recipe itself does not name its list (§3.1), so the client may send the alias
    # of the bound list, or the proposed name of a draft, next to it.
    if isinstance(data.get("list"), str) and data["list"] in list_ids:
        result["list"] = data["list"]
    elif _name(data.get("new_list")):
        result["new_list"] = _name(data.get("new_list"))
    return result


# ===========================================================================
# Answer validation (FEATURE_SPEC §3.3)
# ===========================================================================

_ENUM_FIELDS = {
    "measure": MEASURES, "period": PERIODS, "accent": ACCENTS,
    "object": OBJECTS, "sheet": SHEETS, "source": SOURCES,
}


@dataclass(frozen=True)
class AnswerContext:
    """What the request allowed: the validator judges an answer only against this."""
    today: date
    version: int = RECIPE_VERSION
    objects: tuple[str, ...] = OBJECTS
    lists: frozenset = frozenset()
    dated_items: frozenset = frozenset()


@dataclass(frozen=True)
class Violation:
    code: str
    field: str


@dataclass(frozen=True)
class Verdict:
    """Accepted when [violations] is empty; [result] is then the canonical answer."""
    result: dict | None
    violations: tuple[Violation, ...] = ()
    repairs: tuple[str, ...] = ()

    @property
    def accepted(self) -> bool:
        return not self.violations


def _recipe_bytes(recipe: dict) -> int:
    return len(compact_json(recipe).encode("utf-8", "surrogatepass"))


def validate_answer(answer: Any, context: AnswerContext) -> Verdict:
    """Check {outcome, reason, recipe, list, new_list} and repair what may be repaired.

    Null and an absent key mean the same. The canonical result keeps `period` and `sheet`
    explicit and leaves out an empty `goal`, `target`, `list` and `new_list`.
    """
    check = _Check(context)
    result = check.run(answer)
    if check.violations:
        return Verdict(None, tuple(check.violations), tuple(check.repairs))
    return Verdict(result, (), tuple(check.repairs))


class _Check:
    def __init__(self, context: AnswerContext):
        self.context = context
        self.violations: list[Violation] = []
        self.repairs: list[str] = []

    def reject(self, code: str, field_name: str) -> None:
        self.violations.append(Violation(code, field_name))

    def repair(self, code: str) -> None:
        if code not in self.repairs:
            self.repairs.append(code)

    def enum(self, source: dict, key: str, allowed, default: str | None = None) -> str | None:
        value = source.get(key)
        if value is None:
            if default is None:
                self.reject("missing_field", key)
            return default
        if not isinstance(value, str):
            self.reject("wrong_type", key)
            return None
        if value not in allowed:
            self.reject("unknown_value", key)
            return None
        return value

    def run(self, answer: Any) -> dict | None:
        if not isinstance(answer, dict):
            self.reject("wrong_type", "answer")
            return None
        outcome = self.enum(answer, "outcome", OUTCOMES)
        if outcome is None:
            return None
        if outcome == "cannot":
            reason = self.enum(answer, "reason", CANNOT_REASONS)
            return {"outcome": outcome, "reason": reason}
        raw = answer.get("recipe")
        if raw is None:
            self.reject("missing_field", "recipe")
            return None
        if not isinstance(raw, dict):
            self.reject("wrong_type", "recipe")
            return None
        if _recipe_bytes(raw) > RECIPE_MAX_BYTES:
            self.reject("too_large", "recipe")
            return None
        recipe = self.recipe(raw, outcome)
        return {"outcome": outcome, "recipe": recipe, **self.binding(answer, recipe["source"])}

    def recipe(self, raw: dict, outcome: str) -> dict:
        if any(key not in _RECIPE_FIELDS for key in raw):
            self.repair("unknown_key")
        self.version(raw)
        title = self.title(raw)
        measure = self.enum(raw, "measure", MEASURES)
        period = self.enum(raw, "period", PERIODS, default="any")
        accent = self.enum(raw, "accent", ACCENTS)
        tile_object = self.enum(raw, "object", self.context.objects)
        sheet = self.enum(raw, "sheet", SHEETS, default="rows")
        source = self.enum(raw, "source", SOURCES)
        goal = self.goal(raw, measure)
        target = self.target(raw)

        if measure is not None:
            if target is not None and (measure != "countdown" or outcome == "needs_date"):
                self.reject("target_not_allowed", "target")
            elif raw.get("target") is None and measure == "countdown" and outcome == "widget":
                self.reject("target_missing", "target")
            if outcome == "needs_date" and measure != "countdown":
                self.reject("needs_date_not_allowed", "outcome")
            if measure == "progress" and source == "all_lists":
                self.reject("progress_needs_list", "source")
            if period is not None and measure in PERIODLESS_MEASURES and period != "any":
                self.repair("period_reset")
                period = "any"
            if measure == "active_days" and period in ("any", "today"):
                self.reject("active_days_needs_period", "period")
            if tile_object is not None and (tile_object == "calendar") != (measure == "countdown"):
                self.repair("object_replaced")
                tile_object = DEFAULT_OBJECTS[measure]
            if sheet in SHEET_MEASURES and measure not in SHEET_MEASURES[sheet]:
                self.repair("sheet_reset")
                sheet = "rows"

        recipe = {"v": self.context.version, "title": title, "measure": measure, "period": period}
        if goal is not None:
            recipe["goal"] = goal
        if target is not None:
            recipe["target"] = target
        recipe.update({"accent": accent, "object": tile_object, "sheet": sheet, "source": source})
        return recipe

    def version(self, raw: dict) -> None:
        value = raw.get("v")
        if value is None:
            self.reject("missing_field", "v")
        elif not _is_int(value):
            self.reject("wrong_type", "v")
        elif value != self.context.version:
            self.reject("wrong_version", "v")

    def title(self, raw: dict) -> str | None:
        value = raw.get("title")
        if value is None:
            self.reject("missing_field", "title")
            return None
        if not isinstance(value, str):
            self.reject("wrong_type", "title")
            return None
        cleaned = clean_text(value, strip_links=True)
        if not cleaned:
            self.reject("empty_title", "title")
            return None
        if cleaned != value:
            self.repair("title_cleaned")
        title = cut_at_word(cleaned, TITLE_MAX_CHARS)
        if title != cleaned:
            self.repair("title_cut")
        return title

    def goal(self, raw: dict, measure: str | None) -> int | None:
        value = raw.get("goal")
        if value is None:
            return None
        if not _is_int(value):
            self.reject("wrong_type", "goal")
            return None
        if measure is not None and measure != "done":
            self.reject("goal_not_allowed", "goal")
        elif not GOAL_MIN <= value <= GOAL_MAX:
            self.reject("goal_out_of_range", "goal")
        return value

    def target(self, raw: dict) -> dict | None:
        value = raw.get("target")
        if value is None:
            return None
        if not isinstance(value, dict):
            self.reject("wrong_type", "target")
            return None
        kind = self.enum(value, "type", TARGET_TYPES)
        if kind is None:
            return None
        if any(key not in _TARGET_FIELDS[kind] and value[key] is not None for key in value):
            self.repair("unknown_key")
        if kind == "next_due":
            return {"type": kind}
        key = "itemId" if kind == "item" else "isoDate"
        content = value.get(key)
        if content is None:
            self.reject("missing_field", key)
            return None
        if not isinstance(content, str):
            self.reject("wrong_type", key)
            return None
        if kind == "item":
            if content not in self.context.dated_items:
                self.reject("unknown_alias", key)
        else:
            self.day(content)
        return {"type": kind, key: content}

    def day(self, value: str) -> None:
        day, today = parse_day(value), self.context.today
        if day is None:
            self.reject("date_invalid", "isoDate")
        elif day < today:
            self.reject("date_past", "isoDate")
        elif (day.year, day.month, day.day) > (today.year + TARGET_MAX_YEARS, today.month, today.day):
            self.reject("date_too_far", "isoDate")

    def binding(self, answer: dict, source: str | None) -> dict:
        alias, new_list = answer.get("list"), answer.get("new_list")
        if alias is not None and not isinstance(alias, str):
            self.reject("wrong_type", "list")
            return {}
        if new_list is not None and not isinstance(new_list, str):
            self.reject("wrong_type", "new_list")
            return {}
        if alias is not None and alias not in self.context.lists:
            self.reject("unknown_alias", "list")
            return {}
        name = _name(new_list) or None
        if source == "all_lists":
            if alias is not None or name is not None:
                self.repair("list_dropped")
            return {}
        if source is None:
            return {}
        if alias is not None:
            if name is not None:
                self.repair("new_list_dropped")
            return {"list": alias}
        if name is None:
            self.reject("list_missing", "list")
            return {}
        if name != new_list:
            self.repair("new_list_cleaned")
        return {"new_list": name}


def decode_model_answer(text: Any, version: int = RECIPE_VERSION) -> Any:
    """Model text -> the wire answer validate_answer takes. Raises ValueError when it is not JSON.

    The model is not asked for `v`: it is a constant of the request, and an integer enum is the one
    schema feature the providers' docs disagree on. Enum case is folded because structured outputs
    on Claude 5.5 models do not guarantee the capitalisation of an enum value.
    """
    try:
        answer = json.loads(text)
    except (TypeError, RecursionError) as exc:
        raise ValueError("not JSON") from exc
    if not isinstance(answer, dict):
        return answer
    _fold(answer, ("outcome", "reason"))
    recipe = answer.get("recipe")
    if isinstance(recipe, dict):
        recipe.setdefault("v", version)
        _fold(recipe, _ENUM_FIELDS)
        if isinstance(recipe.get("target"), dict):
            _fold(recipe["target"], ("type",))
    return answer


def _fold(source: dict, keys) -> None:
    for key in keys:
        if isinstance(source.get(key), str):
            source[key] = source[key].lower()


# ===========================================================================
# Answer schema
# ===========================================================================

def _object_schema(properties: dict, required=None) -> dict:
    return {
        "type": "object",
        "properties": properties,
        "required": list(properties if required is None else required),
        "additionalProperties": False,
    }


def _enum_schema(values) -> dict:
    return {"type": "string", "enum": list(values)}


def _nullable(schema: dict) -> dict:
    # `anyOf` never sits next to `type`: Gemini ignores it there and Claude answers 400.
    return {"anyOf": [schema, {"type": "null"}]}


def answer_schema(objects=OBJECTS, contract: bool = False) -> dict:
    """JSON schema of the answer.

    The model variant requires every key and allows null, which both providers follow better than
    optional keys. It holds no aliases: a schema per request would be compiled anew on every call,
    and compilation is slow and rate-limited; an unknown alias is caught by validate_answer.
    The contract variant (contracts/desk_ai_recipe_v1.schema.json) adds `v` and marks as optional
    what has a default.
    """
    target = {"anyOf": [
        _object_schema({"type": _enum_schema(["item"]), "itemId": {"type": "string"}}),
        _object_schema({"type": _enum_schema(["date"]), "isoDate": {"type": "string"}}),
        _object_schema({"type": _enum_schema(["next_due"])}),
        {"type": "null"},
    ]}
    properties = {
        "title": {"type": "string"},
        "measure": _enum_schema(MEASURES),
        "period": _enum_schema(PERIODS),
        "goal": {"type": ["integer", "null"]},
        "target": target,
        "accent": _enum_schema(ACCENTS),
        "object": _enum_schema(objects),
        "sheet": _enum_schema(SHEETS),
        "source": _enum_schema(SOURCES),
    }
    if contract:
        properties = {"v": {"type": "integer", "enum": [RECIPE_VERSION]}, **properties}
        required = ("v", "title", "measure", "accent", "object", "source")
    else:
        required = None
    return _object_schema(
        {
            "outcome": _enum_schema(OUTCOMES),
            "reason": _nullable(_enum_schema(CANNOT_REASONS)),
            "recipe": _nullable(_object_schema(properties, required)),
            "list": {"type": ["string", "null"]},
            "new_list": {"type": ["string", "null"]},
        },
        ("outcome",) if contract else None,
    )


# ===========================================================================
# Model run: at most two calls, whatever the reason
# ===========================================================================

def build_payload(request: WidgetRequest) -> list[str]:
    """User-message blocks. Each is one JSON object, so text inside it cannot close the block.

    Names and titles from the person's lists travel apart from the wish, under aliases: they can
    come from a shared link or a web page and are data, never instructions.
    """
    app_data: dict[str, Any] = {
        "lists": list(request.lists), "dated_items": list(request.dated_items),
    }
    if request.current is not None:
        app_data["current_widget"] = request.current
    return [
        compact_json({"request": {
            "action": request.action,
            "wish": request.prompt,
            "locale": request.locale,
            "today": request.today.isoformat(),
        }}),
        compact_json({"app_data": app_data}),
    ]


@dataclass(frozen=True)
class CallLog:
    """What may be logged about one model call: codes and counts, no text."""
    status: str
    violations: tuple[str, ...] = ()
    repairs: tuple[str, ...] = ()
    input_tokens: int | None = None
    output_tokens: int | None = None


@dataclass(frozen=True)
class ModelRun:
    result: dict | None  # canonical answer, None on failure
    error: str | None
    calls: tuple[CallLog, ...]


def run_model(
    request: WidgetRequest,
    system: str,
    generate: Callable[..., Any],
    deadline: float,
    clock: Callable[[], float],
) -> ModelRun:
    """Ask the model and validate; one more call when the first failed or broke a rule.

    [generate] is ModelExecutor.generate. [deadline] and [clock] share one monotonic scale.
    """
    context = request.context()
    schema = answer_schema(request.objects)
    payload = build_payload(request)
    calls: list[CallLog] = []
    error = ERROR_MODEL_FAILED
    for _ in range(MAX_MODEL_CALLS):
        left = deadline - clock()
        if left < MODEL_CALL_MIN_SECONDS:
            break
        try:
            reply = generate(
                system, list(payload), schema, timeout=min(MODEL_CALL_TIMEOUT_SECONDS, left),
            )
        except Exception as exc:  # noqa: BLE001 — any provider failure costs one call, not the refund
            error = ERROR_MODEL_FAILED
            calls.append(CallLog(status=getattr(exc, "kind", None) or type(exc).__name__))
            if getattr(exc, "retryable", True):
                continue
            break
        try:
            verdict = validate_answer(decode_model_answer(reply.text, request.version), context)
        except ValueError:
            verdict = Verdict(None, (Violation("not_json", "answer"),))
        calls.append(CallLog(
            status="ok" if verdict.accepted else "invalid",
            violations=tuple(f"{v.code}:{v.field}" for v in verdict.violations),
            repairs=verdict.repairs,
            input_tokens=reply.input_tokens,
            output_tokens=reply.output_tokens,
        ))
        if verdict.accepted:
            return ModelRun(verdict.result, None, tuple(calls))
        error = ERROR_INVALID_OUTPUT
        payload = build_payload(request) + [compact_json({
            "rejected_answer": str(reply.text)[:RECIPE_MAX_BYTES],
            "violations": [{"rule": v.code, "field": v.field} for v in verdict.violations],
        })]
    return ModelRun(None, error, tuple(calls))


# ===========================================================================
# Request lifecycle: every branch of FEATURE_SPEC §6.3 as a pure plan
#
# A plan is computed from one transactional read and applied in the same transaction, so the
# status and the wallet can only change together. Two invariants carry the money:
#   * `charged` is what this request holds right now. A refund returns exactly `charged` and sets
#     it to 0, so no path can return it twice.
#   * only the call whose `lease_id` is still current may finish a running request.
# ===========================================================================

@dataclass(frozen=True)
class State:
    """One consistent read: the wallet, this request, the wallet's lock and the request it names."""
    user_exists: bool
    balance: int
    request: dict | None = None
    lock: dict | None = None
    other: dict | None = None  # the request of the lock when it is not this one


@dataclass(frozen=True)
class Refund:
    amount: int
    reason: str
    request_id: str


@dataclass(frozen=True)
class Plan:
    """What to write (None = unchanged) and how to answer."""
    kind: str
    balance: int
    request: dict | None = None
    other: dict | None = None
    lock: dict | None = None
    refunds: tuple[Refund, ...] = ()
    current: dict | None = None  # this request as it stands after the plan


def price(value: Any, default: int) -> int:
    """A served price as a non-negative int; a broken console value must not mint credits."""
    if isinstance(value, float) and value.is_integer():
        value = int(value)
    return value if _is_int(value) and value >= 0 else default


def is_enabled(value: Any) -> bool:
    """The kill switch: only an explicit "off" turns building off."""
    if isinstance(value, str):
        return value.strip().lower() not in ("false", "0", "no", "off")
    return bool(value)


def _expires_at(now: float) -> datetime:
    return datetime.fromtimestamp(now, timezone.utc) + RETENTION


def _lock(request_id: str | None, lease_until: float = 0) -> dict:
    return {"request_id": request_id, "lease_until": lease_until}


def _release(state: State, request_id: str) -> dict | None:
    held = state.lock is not None and state.lock.get("request_id") == request_id
    return _lock(None) if held else None


def _running(doc: dict | None) -> bool:
    return doc is not None and doc.get("status") == STATUS_RUNNING


def _lease_alive(doc: dict, now: float) -> bool:
    return (doc.get("lease_until") or 0) > now


def _close(
    doc: dict, status: str, now: float, *, refund: bool, user_exists: bool, reason: str, **fields,
) -> tuple[dict, tuple[Refund, ...]]:
    """End a request. The lease goes with it, so a call that is still running can write nothing."""
    held = doc.get("charged") or 0
    refunds: tuple[Refund, ...] = ()
    closed = {**doc, "status": status, "lease_id": None, "lease_until": 0, "updated_at": now, **fields}
    if refund and held > 0 and user_exists:
        refunds = (Refund(held, reason, doc["request_id"]),)
        closed["charged"] = 0
        closed["refunded"] = True
    elif refund and held > 0:
        closed["refund_missed"] = True  # no wallet to return to; main.py logs it as an error
    return closed, refunds


def _settle_other(state: State, now: float) -> tuple[dict | None, tuple[Refund, ...]]:
    """Fail and refund the wallet's abandoned request: its instance died and nobody came back."""
    if not _running(state.other) or _lease_alive(state.other, now):
        return None, ()
    return _close(
        state.other, STATUS_FAILED, now, refund=True, user_exists=state.user_exists,
        reason="desk_widget_abandoned", error=ERROR_MODEL_FAILED,
    )


def plan_arrival(
    state: State, *, request: WidgetRequest, cost: int, lease_id: str, now: float, enabled: bool,
) -> Plan:
    """A build / edit has arrived. kind:

    start, takeover   -> run the model under [lease_id]
    stored            -> answer from Plan.current (done, failed or discarded), no model, no charge
    in_progress, busy -> 409; insufficient, no_user -> 402; disabled -> 503; mismatch -> 400
    """
    doc = state.request
    if doc is None:
        return _plan_new(state, request=request, cost=cost, lease_id=lease_id, now=now, enabled=enabled)
    if doc["status"] == STATUS_DISCARDED:
        return Plan("stored", state.balance, current=doc)
    if doc.get("action") != request.action:
        # The id was paid at another price: never let an edit id buy a build.
        return Plan("mismatch", state.balance, current=doc)
    if not _running(doc):
        return Plan("stored", state.balance, current=doc)
    if _lease_alive(doc, now):
        return Plan("in_progress", state.balance, current=doc)

    if doc["attempts"] > MAX_TAKEOVERS or not enabled:
        failed, refunds = _close(
            doc, STATUS_FAILED, now, refund=True, user_exists=state.user_exists,
            reason="desk_widget_abandoned", error=ERROR_MODEL_FAILED,
        )
        return Plan(
            "stored", state.balance + sum(r.amount for r in refunds), request=failed,
            lock=_release(state, request.request_id), refunds=refunds, current=failed,
        )
    if _running(state.other) and _lease_alive(state.other, now):
        return Plan("busy", state.balance, current=doc)
    settled, refunds = _settle_other(state, now)
    lease_until = now + LEASE_SECONDS
    taken = {
        **doc, "lease_id": lease_id, "lease_until": lease_until,
        "attempts": doc["attempts"] + 1, "updated_at": now,
    }
    return Plan(
        "takeover", state.balance + sum(r.amount for r in refunds), request=taken, other=settled,
        lock=_lock(request.request_id, lease_until), refunds=refunds, current=taken,
    )


def _plan_new(state: State, *, request, cost, lease_id, now, enabled) -> Plan:
    if not enabled:
        return Plan("disabled", state.balance)
    if _running(state.other) and _lease_alive(state.other, now):
        return Plan("busy", state.balance)
    settled, refunds = _settle_other(state, now)
    balance = state.balance + sum(r.amount for r in refunds)
    action, remaining = reservation_decision(state.user_exists, balance, cost, None)
    if action != "reserve":
        # The abandoned request is settled even when this one cannot be paid for.
        lock = _lock(None) if settled is not None else None
        return Plan(action, balance, other=settled, lock=lock, refunds=refunds)
    lease_until = now + LEASE_SECONDS
    doc = {
        "user_id": request.user_id,
        "request_id": request.request_id,
        "action": request.action,
        "status": STATUS_RUNNING,
        "cost": cost,
        "charged": cost,
        "refunded": False,
        "lease_id": lease_id,
        "lease_until": lease_until,
        "attempts": 1,
        "result": None,
        "error": None,
        "created_at": now,
        "updated_at": now,
        "expires_at": _expires_at(now),
    }
    return Plan(
        "start", remaining, request=doc, other=settled,
        lock=_lock(request.request_id, lease_until), refunds=refunds, current=doc,
    )


def plan_finish(state: State, *, lease_id: str, run: ModelRun, model_id: str, now: float) -> Plan:
    """The model run is over. kind: finished, or stale — the lease is gone and nothing is written."""
    doc = state.request
    if not _running(doc) or doc.get("lease_id") != lease_id:
        return Plan("stale", state.balance, current=doc)
    impossible = run.result is not None and run.result["outcome"] == "cannot"
    closed, refunds = _close(
        doc, STATUS_DONE if run.result is not None else STATUS_FAILED, now,
        refund=run.result is None or impossible, user_exists=state.user_exists,
        reason="desk_widget_cannot" if impossible else f"desk_widget_{run.error}",
        result=run.result, error=run.error, model_id=model_id, model_calls=len(run.calls),
    )
    return Plan(
        "finished", state.balance + sum(r.amount for r in refunds), request=closed,
        lock=_release(state, doc["request_id"]), refunds=refunds, current=closed,
    )


def plan_discard(state: State, *, request: WidgetRequest, now: float) -> Plan:
    """The person cancelled a request. kind: discarded (Plan.refunds says whether money moved).

    Only a build that is still running gives its credits back: the person got nothing. A finished
    one is paid, kept or not (owner, 2026-12-23), so a cancel that came too late changes nothing
    and discard_response hands the ready answer over. An edit keeps its fee (§2.3). An id never
    seen leaves a marker, so a build that arrives after its own discard cannot charge.
    """
    doc = state.request
    if doc is None and not state.user_exists:
        return Plan("discarded", state.balance)  # no wallet, so a late build cannot charge anyway
    if doc is None:
        marker = {
            "user_id": request.user_id, "request_id": request.request_id, "action": None,
            "status": STATUS_DISCARDED, "cost": 0, "charged": 0, "refunded": False,
            "lease_id": None, "lease_until": 0, "attempts": 0, "result": None, "error": None,
            "created_at": now, "updated_at": now, "expires_at": _expires_at(now),
        }
        return Plan("discarded", state.balance, request=marker, current=marker)
    if not _running(doc):
        return Plan("discarded", state.balance, current=doc)
    closed, refunds = _close(
        doc, STATUS_DISCARDED, now, refund=doc.get("action") == "build",
        user_exists=state.user_exists, reason="desk_widget_discard", result=None,
    )
    return Plan(
        "discarded", state.balance + sum(r.amount for r in refunds), request=closed,
        lock=_release(state, request.request_id), refunds=refunds, current=closed,
    )


# ===========================================================================
# Responses
# ===========================================================================

def _error(code: str, status: int, **extra) -> tuple[int, dict]:
    return status, {"success": False, "error": code, "error_code": code, **extra}


def refusal(kind: str) -> tuple[int, dict]:
    """(HTTP status, body) of a request that charged nothing. 402 stays with main.py's helper."""
    if kind in ("in_progress", "busy"):
        return _error(kind, 409, retry_after_ms=RETRY_AFTER_MS)
    if kind == "disabled":
        return _error(kind, 503)
    if kind == "discarded":
        return _error(kind, 410)
    return _error("invalid_request", 400)


def stored_response(doc: dict) -> tuple[int, dict]:
    """(HTTP status, body) for a request document: first answer and replay are the same."""
    held = {"credits_charged": doc.get("charged") or 0}
    if doc["status"] == STATUS_DISCARDED:
        return _error("discarded", 410, **held)
    if doc["status"] == STATUS_RUNNING:
        return _error("in_progress", 409, retry_after_ms=RETRY_AFTER_MS, **held)
    meta = {
        **held, "refunded": bool(doc.get("refunded")),
        "model_id": doc.get("model_id"), "attempts": doc.get("model_calls") or 0,
    }
    if doc["status"] == STATUS_FAILED:
        return _error(doc.get("error") or ERROR_MODEL_FAILED, 502, **meta)
    return 200, {"success": True, **doc["result"], **meta}


def discard_response(plan: Plan) -> tuple[int, dict]:
    """`already_done` tells the two answers apart: true carries the stored answer of the request,
    the same body its repeat gets, so the client can show the draft without another call."""
    doc = plan.current or {}
    if doc.get("status") == STATUS_DONE:
        status, body = stored_response(doc)
        return status, {**body, "already_done": True}
    return 200, {
        "success": True,
        "refunded": bool(plan.refunds),
        "credits_charged": doc.get("charged") or 0,
        "already_done": False,
    }
