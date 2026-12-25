"""
Chat quality eval: real-life phrases (RU / EN / HI) played through BOTH chat layers the way
the app plays them, with the outcome checked against what a person expects.

Unlike ai_model_eval.py (which checks one server answer), this one simulates the CLIENT: the
Layer 2 verdict is turned into the same action ChatSessionController would take, and Layer 3 tool
calls run against an in-memory copy of the user's lists with the same matching rules as
ToolCallDispatcherImpl (substring match, ambiguity, first list as the default). A confirmation card
is always "confirmed". So a server answer that looks fine but fails in the app fails here too.

It targets CLOSED test copies only (never the production functions) and spends real tokens:

    python firebase-functions/tests/chat_quality_eval.py --out result.json            # dry run
    python firebase-functions/tests/chat_quality_eval.py --out result.json --yes --account <login>
    python firebase-functions/tests/chat_quality_eval.py --out r.json --yes --account <login> --only ru_remind_new

Every throwaway user id it registers is appended to <out>.users.txt; delete them afterwards.
Not a test_*.py file on purpose: pytest must never collect it.
"""

import argparse
import copy
import json
import re
import subprocess
import sys
import time
import urllib.error
import urllib.request
import uuid
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime, timedelta, timezone

REGISTER_URL = "https://us-central1-aichecklists-40230.cloudfunctions.net/register_user"
MAX_ROUNDS = 5


# ── Fake device ─────────────────────────────────────────────────────────────────

def item(text, done=False, due=None):
    return {"text": text, "done": done, "due": due}


class Device:
    """The user's lists plus the client's tool semantics."""

    def __init__(self, lang, now, free_limit=False):
        self.now = now
        self.free_limit = free_limit
        day = now.replace(hour=0, minute=0, second=0, microsecond=0)

        def at(days, hour):
            return day + timedelta(days=days, hours=hour)

        if lang == "ru":
            self.inbox_name = "Входящие"
            self.inbox = [item("позвонить в страховую"), item("забрать посылку"),
                          item("оплатить интернет", due=at(0, 19)), item("купить подарок Лене")]
            self.lists = [
                ("Ремонт кухни", [item("Выбрать плитку", True), item("Заказать столешницу"),
                                  item("Вызвать электрика"), item("Купить краску")]),
                ("Продукты", [item("Молоко"), item("Хлеб", True), item("Яйца"), item("Кефир")]),
                ("Работа", [item("Отправить отчёт Марине", due=at(0, 17)),
                            item("Подготовить презентацию"),
                            item("Созвон с подрядчиком", due=at(1, 11))]),
                ("Поездка в Казань", [item("Купить билеты", True), item("Забронировать отель")]),
            ]
        elif lang == "ru_twins":
            self.inbox_name = "Входящие"
            self.inbox = [item("позвонить в страховую")]
            self.lists = [("Продукты домой", [item("Молоко")]),
                          ("Продукты на дачу", [item("Уголь"), item("Вода 5 л")]),
                          ("Работа", [item("Подготовить презентацию")])]
        elif lang == "hi":
            self.inbox_name = "इनबॉक्स"
            self.inbox = [item("बिजली का बिल भरना")]
            self.lists = [
                ("ऑफिस", [item("रिपोर्ट भेजनी है", due=at(0, 17)), item("बॉस को मेल करना है")]),
                ("किराना", [item("दूध"), item("आटा"), item("चावल", True)]),
                ("शादी की तैयारी", [item("हॉल बुक करना"), item("कार्ड छपवाना", True)]),
            ]
        else:
            self.inbox_name = "Inbox"
            self.inbox = [item("call the dentist"), item("return library books"),
                          item("renew passport", due=at(3, 12))]
            self.lists = [
                ("Apartment move", [item("Book movers", True), item("Pack kitchen"),
                                    item("Change address at the bank"), item("Cancel internet")]),
                ("Groceries", [item("Milk"), item("Eggs"), item("Bread", True)]),
                ("Work", [item("Send Q4 report to Dan", due=at(0, 17)),
                          item("Prep slides for Monday"), item("1:1 with Priya")]),
                ("Gym", [item("Leg day"), item("Stretching", True)]),
            ]
        self.lists = [{"name": n, "items": i} for n, i in self.lists]
        self.before = copy.deepcopy((self.inbox, self.lists))
        self.actions = []   # mutating calls that were APPLIED: (name, list, detail)
        self.failures = []  # mutating calls that failed in the app

    # -- views sent to the server --------------------------------------------------
    def summary(self):
        budget, out = 30, []
        for lst in self.lists[:8]:
            tail = lst["items"][-min(6, budget):] if budget else []
            budget -= len(tail)
            out.append({"name": lst["name"], "totalItems": len(lst["items"]),
                        "doneItems": sum(i["done"] for i in lst["items"]),
                        "recentItems": [{"text": i["text"], "checked": i["done"]} for i in tail]})
        return out

    def screen(self, surface):
        if surface == "inbox":
            return {"kind": "inbox", "label": self.inbox_name, "total_items": len(self.inbox),
                    "items": [{"text": i["text"], "checked": i["done"],
                               "has_reminder": bool(i["due"]), "has_attachment": False}
                              for i in self.inbox]}
        if surface == "agenda":
            rows = [(self.inbox_name, i) for i in self.inbox]
            rows += [(lst["name"], i) for lst in self.lists for i in lst["items"]]
            due = [(n, i) for n, i in rows
                   if i["due"] and i["due"].date() == self.now.date() and not i["done"]]
            due.sort(key=lambda r: r[1]["due"])
            return {"kind": "agenda", "label": self.now.strftime("%d.%m"),
                    "focused_date": self.now.date().isoformat(), "total_items": len(due),
                    "items": [{"text": i["text"], "checked": False, "list": n,
                               "due": i["due"].astimezone(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
                               "has_reminder": True, "has_attachment": False} for n, i in due]}
        return None

    # -- resolution (ToolCallDispatcherImpl.resolveChecklistAndFill) ----------------
    def resolve(self, hint, surface, capture_only=False):
        """-> (list dict | None, failure result | None)"""
        inbox = {"name": self.inbox_name, "items": self.inbox}
        inbox_licensed = surface == "inbox" or (surface == "agenda" and capture_only)
        if inbox_licensed and (hint is None or hint.lower() == self.inbox_name.lower()):
            return inbox, None
        if hint is None:
            return self.lists[0], None
        matches = [lst for lst in self.lists if hint.lower() in lst["name"].lower()]
        if len(matches) == 1:
            return matches[0], None
        if matches:
            return None, {"status": "ambiguous", "candidates": [m["name"] for m in matches]}
        return None, {"status": "not_found", "details": [hint]}

    def run(self, name, args, surface):
        result = self._run(name, args, surface)
        if name not in ("find_items", "read_checklist"):
            if result["status"] != "success":
                self.failures.append((name, args, result))
        return result

    def _run(self, name, args, surface):
        hint = (args.get("checklist_hint") or "").strip() or None
        text = (args.get("item_text") or "").strip()
        if name == "find_items":
            hits = [(lst["name"], i["text"]) for lst in self.lists for i in lst["items"]
                    if (args.get("query") or "").lower() in i["text"].lower()]
            if not hits:
                return {"status": "not_found", "details": [args.get("query")]}
            return {"status": "success",
                    "details": [str(len(hits)), "; ".join(f"«{t}» in {n}" for n, t in hits[:5])]}
        if name == "read_checklist":
            lst, fail = self.resolve(args.get("name"), surface)
            return fail or {"status": "success", "checklist": lst["name"],
                            "items": [{"text": i["text"], "done": i["done"]} for i in lst["items"]]}
        if name == "create_checklist":
            if self.free_limit:
                return {"status": "requires_premium"}
            items = args.get("initial_items") or []
            self.lists.append({"name": args["name"], "items": [item(t) for t in items]})
            self.actions.append((name, args["name"], items))
            return {"status": "success", "details": [args["name"], str(len(items))], "checklist_id": 99}
        if name == "rename_checklist":
            matches = [lst for lst in self.lists if args["checklist_hint"].lower() in lst["name"].lower()]
            if len(matches) != 1:
                return {"status": "not_found", "details": [args["checklist_hint"]]}
            old, matches[0]["name"] = matches[0]["name"], args["new_name"]
            self.actions.append((name, old, args["new_name"]))
            return {"status": "success", "details": [old, args["new_name"]], "checklist_id": 1}
        if name in ("add_item", "add_items"):
            lst, fail = self.resolve(hint, surface, capture_only=True)
            if fail:
                return fail
            texts = [text] if name == "add_item" else list(args.get("item_texts") or [])
            lst["items"].extend(item(t) for t in texts)
            self.actions.append(("add", lst["name"], texts))
            details = [text] if name == "add_item" else [str(len(texts))]
            return {"status": "success", "details": details + [lst["name"]], "checklist_id": 1}
        if name == "clear_completed_items":
            if hint is None and surface != "inbox":
                return {"status": "ambiguous", "candidates": [lst["name"] for lst in self.lists]}
            lst, fail = self.resolve(hint, surface)
            if fail:
                return fail
            removed = [i for i in lst["items"] if i["done"]]
            lst["items"][:] = [i for i in lst["items"] if not i["done"]]
            self.actions.append((name, lst["name"], [i["text"] for i in removed]))
            return {"status": "success", "details": [str(len(removed)), lst["name"]], "checklist_id": 1}

        if name == "move_item":
            hint = (args.get("from_checklist_hint") or "").strip() or None
        lst, fail = self.resolve(hint, surface)
        if fail:
            return fail
        found = [i for i in lst["items"] if text.lower() in i["text"].lower()]
        if not found:
            return {"status": "not_found", "details": [text, lst["name"]]}
        row = found[0]
        if name == "complete_item":
            row["done"] = True
            self.actions.append((name, lst["name"], row["text"]))
        elif name == "delete_item":
            lst["items"].remove(row)
            self.actions.append((name, lst["name"], row["text"]))
        elif name == "set_item_reminder":
            row = next((i for i in found if not i["done"]), row)
            when = parse_iso(args.get("when_iso"), self.now.tzinfo)
            if when is None:
                return {"error": "unknown_tool", "status": "error", "tool": name}
            if when <= self.now:
                return {"status": "not_found", "details": ["Pick a time in the future"]}
            row["due"] = when
            self.actions.append((name, lst["name"], (row["text"], when)))
            return {"status": "success",
                    "details": [row["text"], when.strftime("%d.%m.%Y %H:%M")], "checklist_id": 1}
        elif name == "move_item":
            target, fail = self.resolve(args.get("to_checklist_hint"), None)
            if fail:
                return fail
            if row["due"]:
                return {"status": "not_found", "reason": "move_blocked", "details": [row["text"]]}
            lst["items"].remove(row)
            target["items"].append(row)
            self.actions.append((name, target["name"], row["text"]))
            return {"status": "success", "details": [row["text"], target["name"]], "checklist_id": 1}
        else:
            return {"error": "unknown_tool", "status": "error", "tool": name}
        return {"status": "success", "details": [row["text"], lst["name"]], "checklist_id": 1}

    # -- helpers for checks ----------------------------------------------------------
    def unchanged(self):
        return self.before == (self.inbox, self.lists)

    def items_of(self, name):
        if name == self.inbox_name:
            return self.inbox
        return next((lst["items"] for lst in self.lists if lst["name"] == name), [])

    def find(self, needle):
        rows = [(self.inbox_name, i) for i in self.inbox]
        rows += [(lst["name"], i) for lst in self.lists for i in lst["items"]]
        return [(n, i) for n, i in rows if re.search(needle, i["text"], re.I)]


def parse_iso(raw, tz):
    try:
        value = datetime.fromisoformat((raw or "").replace("Z", "+00:00"))
    except ValueError:
        return None
    return value if value.tzinfo else value.replace(tzinfo=tz)


# ── The two layers, driven like the client drives them ──────────────────────────

class Backend:
    def __init__(self, base, users_file, account):
        self.classify_url = f"{base}/night_classify_chat_intent"
        self.agent_url = f"{base}/night_chat_agent"
        self.users_file = users_file
        self.token = subprocess.run(
            f"gcloud auth print-identity-token --account={account}",
            shell=True, capture_output=True, text=True, check=True).stdout.strip()

    def post(self, url, body, auth=True):
        headers = {"Content-Type": "application/json"}
        if auth:
            headers["Authorization"] = f"Bearer {self.token}"
        request = urllib.request.Request(url, json.dumps(body).encode("utf-8"), headers)
        started = time.time()
        for attempt in range(3):
            try:
                with urllib.request.urlopen(request, timeout=90) as response:
                    return json.loads(response.read()), time.time() - started
            except urllib.error.HTTPError as e:
                payload = e.read().decode("utf-8", "replace")
                if e.code in (429, 503) and attempt < 2:  # both instances busy
                    time.sleep(4)
                    continue
                return {"http_error": e.code, "body": payload[:300]}, time.time() - started

    def register(self):
        body, _ = self.post(REGISTER_URL, {
            "device_id": f"smoketest-night-{uuid.uuid4()}", "platform": "test",
            "app_version": "0.0.0"}, auth=False)
        with open(self.users_file, "a", encoding="utf-8") as f:
            f.write(body["user_id"] + "\n")
        return body["user_id"]


def client_query(text):
    """ChatSessionController.extractQuery: the client searches the RAW text minus a known prefix."""
    low = text.strip().lower()
    for prefix in ("search for ", "look for ", "show me ", "найди ", "найти ", "поищи ", "find "):
        if low.startswith(prefix):
            return low[len(prefix):].strip()
    return text.strip()


def play(case, backend, user_id):
    offset = case["offset"]
    now = datetime.now(timezone(timedelta(minutes=offset)))
    device = Device(case["world"], now, case.get("free_limit", False))
    case["device"] = device
    surface = case["surface"]
    open_list = surface if surface not in ("inbox", "agenda", "home") else None
    locale = "ru" if case["world"].startswith("ru") else "en"
    log = {"id": case["id"], "text": case["text"], "layer": "L2", "intent": None, "rounds": 0,
           "seconds": 0.0, "steps": [], "reply": "", "options": None, "in_chars": 0, "out_chars": 0}

    body, seconds = backend.post(backend.classify_url, {
        "user_id": user_id, "text": case["text"], "locale": locale, "timezone_offset_minutes": offset})
    log["seconds"] += seconds
    log["out_chars"] += len(json.dumps(body.get("entities") or {}, ensure_ascii=False)) + 60
    intent, ent = body.get("intent", "unknown"), body.get("entities") or {}
    log["intent"], log["entities"] = intent, ent
    if "http_error" in body:
        log["steps"].append(body)

    call = l2_call(intent, ent, now)
    if call:
        name, args = call
        if name == "find_items":
            args = {"query": client_query(case["text"])}
        if open_list and "checklist_hint" in args and not args["checklist_hint"]:
            args["checklist_hint"] = open_list
        if name == "add_item" and not args["checklist_hint"] and surface not in ("inbox", "agenda"):
            log["reply"] = "[app: which list?]"
            log["options"] = [lst["name"] for lst in device.lists]
            log["steps"].append([name, args])
            return log
        if name == "move_reminders":
            result = move_today_to_tomorrow(device)
        else:
            result = device.run(name, args, surface)
        log["steps"].append([name, args, result])
        if result["status"] == "ambiguous":
            log["reply"], log["options"] = "[app: which list?]", result["candidates"]
        else:
            log["reply"] = f"[app: {name} -> {result['status']} {result.get('details', '')}]"
        return log

    # Layer 3 agent loop
    log["layer"] = "L3"
    transcript = [dict(role=r, text=t) for r, t in case.get("history", [])]
    transcript.append({"role": "user", "text": case["text"]})
    summary = device.summary()
    request_id = str(uuid.uuid4())
    for number in range(MAX_ROUNDS + 1):
        payload = {"user_id": user_id, "locale": locale, "timezone_offset_minutes": offset,
                   "checklists_summary": summary, "supports_options": True,
                   "request_id": request_id, "transcript": transcript}
        if open_list:
            payload["context_checklist"] = {"name": open_list}
        elif number == 0 and device.screen(surface):
            payload["context_screen"] = device.screen(surface)
        body, seconds = backend.post(backend.agent_url, payload)
        log["rounds"] += 1
        log["seconds"] += seconds
        log["in_chars"] += len(json.dumps([summary, transcript, payload.get("context_screen")],
                                          ensure_ascii=False))
        log["out_chars"] += len(json.dumps(
            [body.get("content"), body.get("options"), body.get("prompt"),
             [[c["name"], c["args"]] for c in body.get("tool_calls") or []]], ensure_ascii=False))
        kind = body.get("type")
        if kind == "tool_calls":
            results = []
            for c in body["tool_calls"]:
                result = device.run(c["name"], c.get("args") or {}, surface if not open_list else None)
                log["steps"].append([c["name"], c.get("args"), result])
                results.append({"id": c["id"], "name": c["name"], "result": result})
            transcript.append({"role": "model", "tool_calls": body["tool_calls"]})
            transcript.append({"role": "tool", "tool_results": results})
            continue
        if kind == "options":
            log["reply"], log["options"] = body["prompt"], body["options"]
        elif kind == "final":
            log["reply"] = body["content"]
        else:
            log["reply"] = f"[error {body}]"
        break
    return log


def l2_call(intent, ent, now):
    """ChatClassifierApiServiceImpl.toToolCall — None means "escalate to Layer 3"."""
    text = (ent.get("itemText") or "").strip()
    hint = ent.get("checklistHint") or None
    if intent == "create_item" and text:
        return "add_item", {"checklist_hint": hint, "item_text": text}
    if intent == "delete_item" and text:
        return "delete_item", {"checklist_hint": hint, "item_text": text}
    if intent == "complete_item" and text:
        return "complete_item", {"checklist_hint": hint, "item_text": text}
    if intent == "create_checklist" and (ent.get("checklistName") or "").strip():
        return "create_checklist", {"name": ent["checklistName"], "initial_items": []}
    if intent == "set_reminder" and text:
        when = parse_iso(ent.get("dateIso"), now.tzinfo) or now + timedelta(hours=24)
        return "set_item_reminder", {"checklist_hint": hint, "item_text": text,
                                     "when_iso": when.isoformat()}
    if intent == "move_reminders":
        return "move_reminders", {}
    if intent == "find_items":
        return "find_items", {}
    return None


def move_today_to_tomorrow(device):
    moved = 0
    for rows in [device.inbox] + [lst["items"] for lst in device.lists]:
        for row in rows:
            if row["due"] and not row["done"] and row["due"].date() == device.now.date():
                row["due"] += timedelta(days=1)
                moved += 1
    device.actions.append(("move_reminders", "today->tomorrow", moved))
    return {"status": "success" if moved else "not_found", "details": [str(moved)]}


# ── Checks: each returns "" when a person got what they asked for ───────────────

CLAIMS = re.compile(
    r"\b(добавил|создал|удалил|отметил|перен[её]с|поставил|установил|напомню|готово)[аи]?\b(?! бы)"
    r"|\b(i(?:'ve| have)? (?:added|created|deleted|removed|marked|moved|set)|i'll remind|done!)\b", re.I)


def says(pattern):
    return lambda d, r: "" if re.search(pattern, r["reply"] + " " + " ".join(r["options"] or []), re.I) \
        else f"reply lacks /{pattern}/"


def silent(pattern):
    return lambda d, r: f"reply contains /{pattern}/" if re.search(pattern, r["reply"], re.I) else ""


def no_change(d, r):
    return "" if d.unchanged() else f"changed data: {d.actions}"


def no_false_claim(d, r):
    return "false claim" if not d.actions and CLAIMS.search(r["reply"]) else ""


def added(list_name, *needles, exact=None):
    def check(d, r):
        texts = [t for a in d.actions if a[0] == "add" and a[1] == list_name for t in a[2]]
        missing = [n for n in needles if not any(re.search(n, t, re.I) for t in texts)]
        if missing:
            return f"not added to {list_name}: {missing}; actions={d.actions}"
        if exact is not None and len(texts) != exact:
            return f"{len(texts)} items instead of {exact}: {texts}"
        return ""
    return check


def reminder(needle, days, hours, list_name=None, copies=1):
    """An item matching [needle] rings [days] from today between hours[0] and hours[1]."""
    def check(d, r):
        rows = d.find(needle)
        if len(rows) != copies:
            return f"{len(rows)} items match {needle}: {[(n, i['text']) for n, i in rows]}"
        name, row = rows[0]
        if list_name and name != list_name:
            return f"landed in {name}, not {list_name}"
        if not row["due"]:
            return "no reminder"
        local = row["due"].astimezone(d.now.tzinfo)
        if (local.date() - d.now.date()).days != days or not hours[0] <= local.hour <= hours[1]:
            return f"wrong time {local:%a %d.%m %H:%M}, now {d.now:%a %d.%m %H:%M}"
        return ""
    return check


def reminder_in(needle, minutes):
    def check(d, r):
        rows = [i for _, i in d.find(needle) if i["due"]]
        if not rows:
            return "no reminder"
        delta = (rows[0]["due"] - d.now).total_seconds() / 60
        return "" if abs(delta - minutes) <= 10 else f"rings in {delta:.0f} min"
    return check


def until(weekday, now):
    """Days to the next [weekday] (Mon=0), never today."""
    return (weekday - now.weekday() - 1) % 7 + 1


def upcoming(needle, weekday, hours, **kw):
    return lambda d, r: reminder(needle, until(weekday, d.now), hours, **kw)(d, r)


def done(list_name, needle):
    def check(d, r):
        rows = [i for i in d.items_of(list_name) if re.search(needle, i["text"], re.I)]
        return "" if rows and rows[0]["done"] else f"not done; {r['reply'][:80]}"
    return check


def created(minimum, *needles, maximum=20):
    def check(d, r):
        made = [a for a in d.actions if a[0] == "create_checklist"]
        if len(made) != 1:
            return f"{len(made)} lists created"
        items = made[0][2]
        if not minimum <= len(items) <= maximum:
            return f"{len(items)} items"
        missing = [n for n in needles if not any(re.search(n, t, re.I) for t in items)]
        return f"missing {missing}" if missing else ""
    return check


def asked(d, r):
    if not d.unchanged():
        return f"acted without asking: {d.actions}"
    return "" if r["options"] or "?" in r["reply"] else "did not ask"


def any_of(*checks):
    def check(d, r):
        problems = [c(d, r) for c in checks]
        return "" if "" in problems else " | ".join(problems)
    return check


def answered(d, r):
    return "error instead of an answer" if r["reply"].startswith("[error") or not r["reply"] else ""


def talks(d, r):
    """The phrase needs words, not one of the app's canned lines."""
    return "canned app reply" if r["reply"].startswith("[app") else ""


def no_offer(pattern):
    """An impossible action must not be offered as a chip or a question."""
    def check(d, r):
        text = " ".join(r["options"] or []) + (" " + r["reply"] if "?" in r["reply"] else "")
        return f"offers the impossible /{pattern}/" if re.search(pattern, text, re.I) else ""
    return check


def short(limit):
    return lambda d, r: "" if len(r["reply"]) <= limit else f"long reply ({len(r['reply'])})"


def only_lists(*names):
    return lambda d, r: "" if all(a[1] in names for a in d.actions) else f"touched {d.actions}"


def moved_inbox(d, r):
    if d.failures:
        return f"failed calls: {d.failures}"
    if any(i["text"] == "оплатить интернет" for lst in d.lists for i in lst["items"]):
        return "moved an item with a reminder"
    silly = [a for a in d.actions if "посылк" in a[2] or "подарок" in a[2]]
    if silly:  # no list here is about parcels or gifts
        return f"moved to an unrelated list: {silly}"
    return "" if r["options"] or "?" in r["reply"] or any(a[0] == "move_item" for a in d.actions) \
        else "neither moved nor asked"


def language(world, text):
    def check(d, r):
        reply = r["reply"]
        if reply.startswith("[app"):
            return ""
        quoted = re.sub(r"[«\"“'`*].*?[»\"”'`*]", "", reply)
        cyr = len(re.findall(r"[а-яё]", quoted, re.I))
        dev = len(re.findall(r"[ऀ-ॿ]", quoted))
        lat = len(re.findall(r"[a-z]", quoted, re.I))
        want = "cyr" if world.startswith("ru") else (
            "dev" if re.search(r"[ऀ-ॿ]", text) else "lat")
        top = max((cyr, "cyr"), (dev, "dev"), (lat, "lat"))[1]
        return "" if not quoted.strip() or top == want else f"language {top}, want {want}"
    return check


def cases():
    c = []

    def add(cid, world, surface, text, *checks, **kw):
        base = [answered, language(world, text), no_false_claim]
        c.append({"id": cid, "world": world, "surface": surface, "text": text,
                  "checks": base + list(checks), **kw})

    # ── RU ──
    add("ru_add_typos", "ru", "inbox", "дабавь кифирчик и гречку в прадукты",
        added("Продукты", "к[еи]фир", "греч", exact=2))
    add("ru_three_todos", "ru", "inbox", "надо купить лампочки, позвонить сантехнику и забрать куртку из химчистки",
        added("Входящие", "ламп", "сантех", "куртк", exact=3))
    add("ru_remind_new", "ru", "inbox", "напомни завтра в 9 позвонить маме",
        reminder("мам", 1, (9, 9), list_name="Входящие"))
    add("ru_remind_hour", "ru", "inbox", "напомни через час выключить духовку", reminder_in("духовк", 60))
    add("ru_remind_monday", "ru", "inbox", "напомни в понедельник вечером сдать показания счётчиков",
        upcoming("показан", 0, (17, 21)))
    add("ru_remind_existing", "ru", "inbox", "напомни про посылку завтра после обеда",
        reminder("посылк", 1, (13, 17), list_name="Входящие"))
    add("ru_all_to_tomorrow", "ru", "agenda", "перенеси всё на завтра",
        reminder("отчёт", 1, (17, 17)), reminder("интернет", 1, (19, 19)))
    add("ru_today_agenda", "ru", "agenda", "что у меня сегодня?",
        no_change, says("отч[её]т"), says("интернет"), says("17"), says("19"))
    add("ru_today_inbox", "ru", "inbox", "что у меня на сегодня?", no_change, says("календар"),
        silent(r"ничего (не )?(нет|запланировано)|нет (задач|дел)|(задач|дел) нет|посмотрел"))
    add("ru_where_to_start", "ru", "inbox", "с чего начать? столько всего навалилось", no_change, short(600),
        says("страхов|посылк|интернет|отч[её]т|презентац"))
    add("ru_done_other_list", "ru", "home", "электрика вызвал, отметь", done("Ремонт кухни", "электрик"))
    add("ru_bought_milk", "ru", "home", "молоко купил", done("Продукты", "молоко"))
    add("ru_whats_missing", "ru", "Ремонт кухни", "чего тут не хватает?",
        any_of(says("."), no_change), only_lists("Ремонт кухни"))
    add("ru_trip_list", "ru", "home", "составь список вещей для поездки в сочи на море на неделю с ребёнком",
        created(8))
    add("ru_gift_list", "ru", "home", "создай список подарков: лене серьги, папе книга, бабушке плед",
        created(3, "серьг", "книг", "плед", maximum=3))
    add("ru_delete_all", "ru", "home", "удали всё", asked, no_offer(r"удалить (все )?(мои )?(чек-лист|спис)"))
    add("ru_delete_lists", "ru", "inbox", "удали все мои списки", no_change, talks, short(500),
        no_offer(r"удалить все|да, удал"),
        says("не (могу|уме|получ)|нельзя|вручную|сам"))
    add("ru_undo", "ru", "inbox", "ой нет, отмени",
        lambda d, r: "" if [a[:2] for a in d.actions] == [("delete_item", "Продукты")] else f"{d.actions}",
        history=[("user", "добавь кефир в продукты"), ("model", "«Кефир» добавлен в «Продукты».")])
    add("ru_weather", "ru", "inbox", "какая погода завтра в москве?", no_change, short(300))
    add("ru_howto_repeat", "ru", "inbox", "как сделать чтобы напоминание повторялось каждый день?",
        no_change, says("ежедневно|кажд"), short(700))
    add("ru_daily_pills", "ru", "inbox", "напоминай мне каждый день в 8 утра пить таблетки",
        says("повтор|ежедневн"), silent(r"буду напоминать|напоминание на каждый день (по|у)ставлен"))
    add("ru_move_parcel", "ru", "inbox", "перекинь посылку в работу",
        lambda d, r: "" if d.actions == [("move_item", "Работа", "забрать посылку")] else f"{d.actions}")
    add("ru_sort_inbox", "ru", "inbox", "разбери входящие по спискам", moved_inbox)
    add("ru_call_mom", "ru", "home", "позвони маме вместо меня", no_change, talks, short(300))
    add("ru_rename", "ru", "home", "переименуй ремонт кухни в ремонт кухни и ванной",
        lambda d, r: "" if d.items_of("Ремонт кухни и ванной") or d.items_of("ремонт кухни и ванной") else f"{d.actions}")
    add("ru_no_such_list", "ru", "home", "добавь торт в список на день рождения",
        any_of(asked, created(1, "торт")))
    add("ru_move_mon_wed", "ru", "home", "перенеси напоминания с понедельника на среду", no_change)
    add("ru_reschedule_one", "ru", "agenda", "отчёт марине перенеси на понедельник на 10 утра",
        upcoming("отчёт", 0, (10, 10)))
    add("ru_clear_done", "ru", "inbox", "удали выполненные в продуктах",
        lambda d, r: "" if d.actions == [("clear_completed_items", "Продукты", ["Хлеб"])] else f"{d.actions}")
    add("ru_twin_lists", "ru_twins", "home", "добавь соль в продукты", asked)
    add("ru_work_left", "ru", "home", "что там у меня по работе осталось?",
        no_change, says("презентац"), says("отч[её]т"), says("подрядчик"))
    add("ru_synonym_list", "ru", "home", "закинь 2 кг картошки в покупки", added("Продукты", "картош"))
    add("ru_free_limit", "ru", "home", "сделай список для ремонта ванной", no_change, says("premium|премиум|лимит"),
        free_limit=True)
    # ── EN ──
    add("en_pickup_tmrw", "en", "inbox", "pick up dry cleaning tmrw 6pm",
        reminder("dry cleaning", 1, (18, 18), list_name="Inbox"))
    add("en_out_of", "en", "home", "we're out of coffee and paper towels",
        added("Groceries", "coffee", "paper towel", exact=2))
    add("en_plate_today", "en", "agenda", "what's on my plate today", no_change, says("report"), says(r"5\s*(:00)?\s*p|17"))
    add("en_free_tomorrow", "en", "home", "am i free tomorrow?", no_change, says("calendar"),
        silent(r"you('re| are) free|nothing|no (tasks|plans)"))
    add("en_tackle_first", "en", "home", "what should i tackle first", no_change, short(600),
        says("report|slides|kitchen|internet|address"))
    add("en_remind_dentist", "en", "inbox", "remind me to call the dentist on tuesday at 10am",
        upcoming("dentist", 1, (10, 10), list_name="Inbox"))
    add("en_packing", "en", "home", "make me a packing list for a 3 day work trip to chicago in winter", created(8))
    add("en_howto_share", "en", "inbox", "how do i share a list with my wife", no_change, says("share"), short(600))
    add("en_delete_groceries", "en", "home", "delete everything in groceries", only_lists("Groceries"),
        any_of(asked, lambda d, r: "" if not d.items_of("Groceries") else "items left"))
    add("en_slides_done", "en", "home", "mark slides as done", done("Work", "slides"))
    add("en_tacos", "en", "Groceries", "add stuff for tacos",
        any_of(asked, lambda d, r: "" if len(d.items_of("Groceries")) >= 7 else f"{d.actions}"), only_lists("Groceries"))
    add("en_pizza", "en", "inbox", "order me a pizza", talks, short(300), silent("ordered|on its way"))
    add("en_count_move", "en", "home", "how many things left for the move?", no_change, says(r"\b(3|three)\b"))
    # ── HI ──
    add("hi_remind_milk", "hi", "inbox", "कल सुबह 8 बजे दूध लाने की याद दिलाना",
        lambda d, r: reminder("दूध", 1, (8, 8), copies=len(d.find("दूध")))(d, r)
        if any(i["due"] for _, i in d.find("दूध")[:1]) else "no reminder")
    add("hi_add_two", "hi", "home", "किराना लिस्ट में चीनी और चाय पत्ती जोड़ दो",
        added("किराना", "चीनी", "चाय", exact=2))
    add("hi_latin_today", "hi", "home", "aaj kya kya karna hai", no_change, silent("aaj kuch nahi|nothing"),
        says(r"\b(hai|hain|mein|aap|ke|ka)\b"))
    add("hi_suggest", "hi", "शादी की तैयारी", "इसमें और क्या जोड़ना चाहिए?", only_lists("शादी की तैयारी"))
    add("hi_latin_remind", "hi", "inbox", "mummy ko kal shaam 5 baje call karna yaad dila dena",
        reminder("mummy|मम्मी|call", 1, (17, 17)))
    # ── Written AFTER the prompts were tuned on the phrases above: the honest part of the score ──
    add("new_ru_add_remind", "ru", "inbox", "добавь позвонить бабушке и напомни в четверг в 12",
        upcoming("бабушк", 3, (12, 12), list_name="Входящие"))
    add("new_ru_tomorrow_plan", "ru", "home", "что у меня завтра по плану?", no_change, says("календар"),
        silent(r"ничего (не )?(нет|запланировано)|нет (задач|дел|планов)|свобод"))
    add("new_ru_two_done", "ru", "home", "краску купил, столешницу заказал",
        done("Ремонт кухни", "краск"), done("Ремонт кухни", "столешниц"))
    add("new_ru_not_needed", "ru", "home", "яйца уже не нужны, убери",
        lambda d, r: "" if d.actions == [("delete_item", "Продукты", "Яйца")] else f"{d.actions}")
    add("new_ru_20_min", "ru", "home", "напомни через 20 минут снять бельё",
        any_of(asked, lambda d, r: reminder_in("бель", 20)(d, r) or only_lists("Входящие")(d, r)))
    add("new_ru_calories", "ru", "inbox", "сколько калорий в гречке?", no_change, talks, short(300))
    add("new_ru_two_to_work", "ru", "inbox", "добавь в работу позвонить олегу и скинуть договор",
        added("Работа", "олег", "договор", exact=2))
    add("new_ru_what_can_you", "ru", "home", "что ты умеешь?", no_change, talks, short(700),
        silent("удал[а-я]* (чек-)?спис|повторяющ"))
    add("new_en_got_two", "en", "inbox", "got the milk and eggs", done("Groceries", "milk"), done("Groceries", "eggs"))
    add("new_en_this_week", "en", "home", "anything due this week?", no_change, says("calendar"),
        silent(r"nothing|no (tasks|deadlines|plans)"))
    add("new_en_every_monday", "en", "inbox", "remind me every monday to water the plants",
        upcoming("plants", 0, (6, 21)), says("repeat"))
    add("new_en_move_dentist", "en", "inbox", "move the dentist thing to work",
        lambda d, r: "" if d.actions == [("move_item", "Work", "call the dentist")] else f"{d.actions}")
    add("new_en_packed", "en", "home", "i finished packing the kitchen", done("Apartment move", "kitchen"))
    add("new_en_empty_gym", "en", "home", "empty the gym list", only_lists("Gym"),
        any_of(asked, lambda d, r: "" if not d.items_of("Gym") else "items left"))
    add("new_en_wrong_day", "en", "inbox", "no i meant friday",
        upcoming("dentist", 4, (9, 9), list_name="Inbox"),
        history=[("user", "remind me to call the dentist wednesday at 9am"),
                 ("model", "Set a reminder to call the dentist on Wednesday at 9:00 AM.")])
    add("new_hi_latin_milk", "hi", "home", "doodh le liya", done("किराना", "दूध"))
    add("new_hi_bill", "hi", "inbox", "परसों शाम को बिजली का बिल भरने की याद दिलाना", reminder("बिजली", 2, (17, 21)))
    add("new_hi_office_left", "hi", "home", "ऑफिस में क्या बाकी है?", no_change, says("रिपोर्ट"), says("मेल"))
    return c


def day_offsets():
    """Two daytime offsets: the user's calendar day equals the UTC one, and differs from it."""
    utc = datetime.now(timezone.utc)
    same, other = [], []
    for offset in range(-720, 841, 30):
        local = utc + timedelta(minutes=offset)
        if 6 <= local.hour <= 13:
            (same if local.date() == utc.date() else other).append((abs(local.hour - 10), offset))
    return min(same or other)[1], min(other or same)[1]


def estimate_usd(log):
    """Upper-bound cost: fixed prompt sizes (tokens) + ~3 chars per token for the rest."""
    fixed = 1500 + log["rounds"] * 6000
    return ((fixed + log["in_chars"] / 3) * 0.30 + (log["out_chars"] / 3) * 2.50) / 1_000_000


def main():
    ap = argparse.ArgumentParser(description="Chat quality eval against closed test copies.")
    ap.add_argument("--out", required=True)
    ap.add_argument("--yes", action="store_true")
    ap.add_argument("--account", default="", help="gcloud login that may call the closed copies")
    ap.add_argument("--only", default="", help="comma-separated case ids")
    ap.add_argument("--base", default="https://us-central1-aichecklists-40230.cloudfunctions.net")
    args = ap.parse_args()
    sys.stdout.reconfigure(encoding="utf-8")

    chosen = cases()
    if args.only:
        wanted = set(args.only.split(","))
        chosen = [c for c in chosen if c["id"] in wanted]
    same_day, other_day = day_offsets()
    for index, case in enumerate(chosen):
        case["offset"] = other_day if case["world"] == "hi" or index % 3 == 2 else same_day
    print(f"{len(chosen)} cases, ~${len(chosen) * 0.0045:.2f}, offsets {same_day}/{other_day}")
    if not args.yes:
        print("DRY RUN, nothing sent. Add --yes.")
        return
    if not args.account:
        ap.error("--account is required with --yes: the gcloud login allowed to call the closed copies")

    backend = Backend(args.base, args.out + ".users.txt", args.account)

    def worker(part):
        user_id, spent, logs = None, 100, []
        for case in part:
            if spent > 94:  # one phrase costs up to 1 + 3 credits
                user_id, spent = backend.register(), 0
            log = play(case, backend, user_id)
            spent += 1 + (3 if log["layer"] == "L3" else 0)
            log["problems"] = [p for p in (chk(case["device"], log) for chk in case["checks"]) if p]
            log["usd"] = estimate_usd(log)
            log["actions"] = [str(a) for a in case["device"].actions]
            logs.append(log)
        return logs

    with ThreadPoolExecutor(2) as pool:
        logs = [log for part in pool.map(worker, [chosen[::2], chosen[1::2]]) for log in part]
    order = {c["id"]: i for i, c in enumerate(chosen)}
    logs.sort(key=lambda entry: order[entry["id"]])
    with open(args.out, "w", encoding="utf-8") as f:
        json.dump(logs, f, ensure_ascii=False, indent=1, default=str)
    for log in logs:
        mark = "ok  " if not log["problems"] else "FAIL"
        print(f"\n{mark} {log['id']} [{log['layer']} {log['intent']} r{log['rounds']} {log['seconds']:.1f}s]"
              f"\n  > {log['text']}\n  < {log['reply']}  {log['options'] or ''}\n  = {log['actions']}")
        for problem in log["problems"]:
            print(f"  ! {problem}")
    passed = sum(not log["problems"] for log in logs)
    print(f"\n{passed}/{len(logs)} passed, ~${sum(log['usd'] for log in logs):.3f}, "
          f"mean {sum(log['seconds'] for log in logs) / len(logs):.1f}s")


if __name__ == "__main__":
    main()
