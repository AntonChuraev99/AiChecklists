"""Pure helpers of the two chat layers (unit-testable without firebase_admin).

- The user's own clock for the prompts.
- Which Layer 2 verdicts the shipped app can really execute. The app turns a verdict into ONE
  fixed action, so a verdict that needs more than that must be served as "free_form": the app then
  runs the Layer 3 agent, which can read lists and take steps.
- The names of the user's lists, which newer apps send as `checklist_names`. None stands for an app
  that sends none: its hints stay as they are, and nothing is judged by names.
"""

import re
import unicodedata
from datetime import datetime, timedelta, timezone

_DAYS_AHEAD = 7

# What joins two things or two actions in one phrase. "2,5" is a number.
_JOIN = re.compile(r"(?:\s*(?:,(?!\d)|[;\n])\s*|\s+)(?:и|and|और)\s+|(?<!\d),|,(?!\d)|[;\n]", re.IGNORECASE)
_PLEASE = re.compile(r"[\s,]*\b(?:пожалуйста|please)\b[\s,]*", re.IGNORECASE)
# The commands the app acts on. Only for spotting a SECOND one in a phrase the model has already read.
_ACTION_WORDS = frozenset(
    "добавь добавьте запиши запишите закинь внеси удали удалите убери уберите сотри вычеркни отметь отметьте пометь "
    "напомни напомните создай создайте перенеси перенесите переименуй найди покажи "
    "add delete remove create remind rename mark move find clear".split()
)
_HINDI_ACTION_STEMS = ("जोड़", "हटा", "दिला")

# Mirrors ChatSessionController.extractQuery: the app drops one of these prefixes from the RAW
# message and searches for the rest, ignoring the query the classifier extracted.
# An app that sends list names also drops the signs at the end; an older one searches for "milk?".
_FIND_END_SIGNS = " ?.!"
_FIND_PREFIXES = ("search for ", "look for ", "show me ", "найди ", "найти ", "поищи ", "find ")

# The app sends no more than this; a name beyond the caps counts as unknown.
_MAX_LIST_NAMES = 200
_MAX_LIST_NAME_LEN = 200

_GENERIC_LIST_WORD = r"(?:check-?list|to-?do list|list|чек-?лист\w{0,2}|спис(?:ок|ка|ке|ку)|चेकलिस्ट|लिस्ट|सूची)"
_GENERIC_PREFIX = re.compile(rf"^(?:the |my )?(?:{_GENERIC_LIST_WORD}(?:\s+|$))?", re.IGNORECASE)
_GENERIC_SUFFIX = re.compile(rf"\s+{_GENERIC_LIST_WORD}$", re.IGNORECASE)


def user_now(now_utc: datetime, tz_offset_minutes: int) -> datetime:
    return now_utc.astimezone(timezone(timedelta(minutes=tz_offset_minutes)))


def local_time_block(template: str, now_local: datetime) -> str:
    """[template] filled with the user's date, weekday, time and the next days by name."""
    def day(offset):
        return (now_local + timedelta(days=offset)).strftime("%A %Y-%m-%d")

    return template.format(
        today=day(0), time=f"{now_local:%H:%M}", utc_offset=f"{now_local:%z}", tomorrow=day(1),
        week=", ".join(day(i) for i in range(2, _DAYS_AHEAD + 1)))


def format_due(raw, now_local: datetime) -> str:
    """An ISO instant from the client as the user reads it: "today 17:00". Unparsable -> as is."""
    try:
        due = datetime.fromisoformat(str(raw).strip().replace("Z", "+00:00"))
    except ValueError:
        return str(raw)[:40]
    if due.tzinfo is not None:
        due = due.astimezone(now_local.tzinfo)
    prefix = "today" if due.date() == now_local.date() else due.strftime("%A %Y-%m-%d")
    return f"{prefix} {due:%H:%M}"


_SCRIPTS = (("Cyrillic", re.compile(r"[\u0400-\u04ff]")),
            ("Devanagari", re.compile(r"[\u0900-\u097f]")),
            ("Latin", re.compile(r"[A-Za-z\u00c0-\u024f]")))


def script_of(text) -> str | None:
    """The alphabet most letters of [text] belong to; None when it has none of the known ones."""
    counts = [(len(pattern.findall(text or "")), name) for name, pattern in _SCRIPTS]
    best, name = max(counts)
    return name if best else None


def list_names(raw) -> list[str] | None:
    """`checklist_names` of the request, capped. None when the app did not send them."""
    if not isinstance(raw, list):
        return None
    return [name[:_MAX_LIST_NAME_LEN] for name in raw[:_MAX_LIST_NAMES] if isinstance(name, str) and name.strip()]


def _fold(text: str) -> str:
    """Case folding of Kotlin's ignoreCase: letter by letter, so "ß" is not "ss"."""
    upper = (u if len(u := c.upper()) == 1 else c for c in text)
    return "".join(c.lower()[0] for c in upper)


def _is_known(hint: str, names: list[str]) -> bool:
    """Whether the app finds a list by [hint]: the rule of List<Checklist>.matchingName."""
    wanted = _fold(hint.strip())
    return any(wanted in _fold(name) for name in names)


def bare_list_name(hint: str) -> str | None:
    """The list name without "list" around it, None when nothing is left."""
    name = _GENERIC_SUFFIX.sub("", _GENERIC_PREFIX.sub("", hint.strip())).strip()
    return name or None


def list_hint(hint, names: list[str] | None):
    """The name the app should look a list up by.

    The full name wins; the bare one is for a list called "किराना" and the hint "किराना लिस्ट".
    A bare name can fit more lists than the full one, so without [names] the hint stays as it is.
    """
    if names is None or not isinstance(hint, str):
        return hint
    full, bare = hint.strip(), bare_list_name(hint)
    if bare is None:
        # "The list" alone names none, unless a list is called exactly that.
        return full if _fold(full) in [_fold(name.strip()) for name in names] else None
    return full if _is_known(full, names) else bare


def _actions(text: str) -> int:
    words = re.split(r"[^\w\u0900-\u097F]+", unicodedata.normalize("NFC", text).lower())
    stems = tuple(unicodedata.normalize("NFC", stem) for stem in _HINDI_ACTION_STEMS)
    return sum(word in _ACTION_WORDS or word.startswith(stems) for word in words)


def _says_more(intent: str, entities: dict, text: str) -> bool:
    """Whether [text] asks for more than the one action on one task that the app makes of a verdict.

    The rest of the phrase would be dropped without a word, or two tasks looked up as a single name.
    """
    item, hint = (value if isinstance(value, str) else "" for value in (entities.get("itemText"), entities.get("checklistHint")))
    phrase = text.strip()
    if hint.strip():
        # "Дом и сад" is one list.
        phrase = re.sub(re.escape(hint.strip()), " ", phrase, flags=re.IGNORECASE)
    phrase = _PLEASE.sub(" ", phrase).strip()
    # A command inside the name of the task is a part of it ("add remove old wallpaper"), unless it follows a join.
    if _actions(phrase) - _actions(item) > 1 or any(_actions(part) for part in _JOIN.split(item)[1:]):
        return True
    if intent in ("complete_item", "delete_item", "set_reminder"):
        return bool(_JOIN.search(item) or _JOIN.search(phrase))
    # The app adds "milk and bread" as it was said; a verdict that has only the milk has lost the bread.
    return intent == "create_item" and len(_JOIN.findall(phrase)) > len(_JOIN.findall(item))


def _is_future(raw, now_local: datetime) -> bool:
    try:
        when = datetime.fromisoformat(str(raw or "").strip().replace("Z", "+00:00"))
    except ValueError:
        return False
    # The app parses this field as an instant: without an offset it falls back to "in 24 hours".
    return when.tzinfo is not None and when > now_local


def servable_intent(intent: str, entities: dict, text: str, now_local: datetime, names: list[str] | None) -> str:
    """[intent] when the app can execute it as is, else "free_form" (the Layer 3 agent)."""
    hint = entities.get("checklistHint")
    if _says_more(intent, entities, text):
        return "free_form"
    if names is not None and intent in ("create_item", "complete_item", "delete_item", "set_reminder"):
        # Without an item or a list to act on, the app would ask the agent itself, on top of a paid verdict.
        item = entities.get("itemText")
        if not isinstance(item, str) or not item.strip():
            return "free_form"
        if hint and not (isinstance(hint, str) and _is_known(hint, names)):
            return "free_form"
    if intent == "create_checklist":
        # The app creates the list with no items, whatever the user dictated.
        return "free_form"
    if intent == "move_reminders":
        # The app has a single move, of today's reminders to tomorrow.
        is_today_to_tomorrow = (entities.get("moveFrom"), entities.get("moveTo")) == ("today", "tomorrow")
        return intent if is_today_to_tomorrow else "free_form"
    if intent == "set_reminder":
        # The app attaches the reminder to an EXISTING task and never creates one; a request that
        # names no list is nearly always about something new. No date -> the app makes one up.
        return intent if hint and _is_future(entities.get("dateIso"), now_local) else "free_form"
    if intent in ("complete_item", "delete_item"):
        # Without a list the app looks in one list only and answers "not found" for the rest.
        return intent if hint else "free_form"
    if intent == "find_items":
        phrase = text.strip().lower()
        prefix = next((p for p in _FIND_PREFIXES if phrase.startswith(p)), None)
        if not prefix:
            return "free_form"
        wanted = phrase[len(prefix):].strip()
        query = str(entities.get("query") or "").strip().lower()
        if names is not None:
            wanted, query = wanted.rstrip(_FIND_END_SIGNS), query.rstrip(_FIND_END_SIGNS)
        found = wanted and wanted == query and wanted[-1] not in _FIND_END_SIGNS
        return intent if found else "free_form"
    return intent
