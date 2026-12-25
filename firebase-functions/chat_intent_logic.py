"""Pure helpers of the two chat layers (unit-testable without firebase_admin).

- The user's own clock for the prompts.
- Which Layer 2 verdicts the shipped app can really execute. The app turns a verdict into ONE
  fixed action without looking at the lists first, so a verdict that needs more than that must be
  served as "free_form": the app then runs the Layer 3 agent, which can read lists and take steps.
"""

import re
from datetime import datetime, timedelta, timezone

_DAYS_AHEAD = 7

# Mirrors ChatSessionController.extractQuery: the app drops one of these prefixes from the RAW
# message and searches for the rest, ignoring the query the classifier extracted.
_FIND_PREFIXES = ("search for ", "look for ", "show me ", "найди ", "найти ", "поищи ", "find ")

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


def bare_list_name(hint) -> str | None:
    """The list name without "list" around it, None when nothing is left.

    The app looks for the hint INSIDE the list names, so a shorter hint can only match more:
    "किराना लिस्ट" never matched the list "किराना".
    """
    if not isinstance(hint, str):
        return None
    name = _GENERIC_SUFFIX.sub("", _GENERIC_PREFIX.sub("", hint.strip())).strip()
    return name or None


def _is_future(raw, now_local: datetime) -> bool:
    try:
        when = datetime.fromisoformat(str(raw or "").strip().replace("Z", "+00:00"))
    except ValueError:
        return False
    # The app parses this field as an instant: without an offset it falls back to "in 24 hours".
    return when.tzinfo is not None and when > now_local


def servable_intent(intent: str, entities: dict, text: str, now_local: datetime) -> str:
    """[intent] when the app can execute it as is, else "free_form" (the Layer 3 agent)."""
    hint = entities.get("checklistHint")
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
        query = str(entities.get("query") or "").strip().lower()
        return intent if prefix and phrase[len(prefix):].strip(" ?.!") == query else "free_form"
    return intent
