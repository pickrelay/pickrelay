"""Reads a text with a recipe, exactly as contracts/recipe/reading.md says.

The app (Kotlin) and the JavaScript parser follow the same document, and the test texts next to every recipe hold
all of them to the same results.
"""

from __future__ import annotations

import hashlib
import re
from typing import Any, Dict, List, NamedTuple, Optional

from . import _senders
from ._text import MAX_LENGTH, flatten, trim_spaces, utf16_length, well_formed
from ._time import Moment, Zone, moment_at

TRANSACTION = "transaction.v1"

# The fields with a place of their own in transaction.v1; what else a rule reads or sets goes into `extra`.
_STANDARD = frozenset(
    ["amount", "balance", "counterparty", "accountMask", "direction", "currency"]
    + ["year", "month", "day", "hour", "minute", "second"]
)
_DECIMAL = re.compile(r"[0-9]+(\.[0-9]+)?")
_DIGITS = re.compile(r"[0-9]{1,4}")
_MAX_NUMBER = 30
_KEY_LENGTH = 32

# A text without a year is never read as further from its receipt than this (a 29 February of another year).
_MAX_YEAR_GAP_MS = 183 * 24 * 60 * 60 * 1000

_NO_FIT = object()
_REJECTED = object()


class Message(NamedTuple):
    """A text or an app notification as a recipe looks at it."""

    via: str
    """sms or push"""
    sender: Optional[str]
    """`from`: the sender of a text, as the phone wrote it"""
    app: Optional[str]
    title: Optional[str]
    text: Optional[str]
    received_at: int
    """milliseconds since 1970"""


def _is_zero(decimal: str) -> bool:
    return all(ch in "0." for ch in decimal)


def number(text: str, fmt: Optional[Dict[str, Any]], signed: bool) -> Optional[str]:
    """A number as texts write it, made a decimal written as text: the thousands sign taken out, the decimal sign
    made a dot, zeros in front of the whole part dropped. None when what is left is not a number."""
    t = trim_spaces(text)
    negative = False
    if signed and t.startswith("-"):
        negative = True
        t = t[1:]
    if fmt and fmt.get("group"):
        t = t.replace(fmt["group"], "")
    if fmt and fmt.get("decimal"):
        t = t.replace(fmt["decimal"], ".")
    if utf16_length(t) > _MAX_NUMBER or not _DECIMAL.fullmatch(t):
        return None
    dot = t.find(".")
    whole = (t if dot < 0 else t[:dot]).lstrip("0") or "0"
    result = whole if dot < 0 else whole + t[dot:]
    return "-" + result if negative and not _is_zero(result) else result


def _digits(value: Optional[str]) -> Optional[int]:
    """The whole number a group holds: one to four digits. None for anything else."""
    return int(value) if isinstance(value, str) and _DIGITS.fullmatch(value) else None


def moment(got: Dict[str, str], zone: Zone, received_at: int) -> Optional[Moment]:
    """When the text says it happened, in the zone of the recipe. A text without a year gets the year, among the
    one it was received in and the ones before and after, that brings the moment closest to the receipt. None when
    the numbers are no date, or no such year is within half a year."""
    month = _digits(got.get("month"))
    day = _digits(got.get("day"))
    hour = _digits(got.get("hour"))
    minute = _digits(got.get("minute"))
    if month is None or day is None or hour is None or minute is None:
        return None
    second: Optional[int] = 0
    if "second" in got:
        second = _digits(got["second"])
        if second is None:
            return None
    if month < 1 or month > 12 or day < 1 or day > 31 or hour > 23 or minute > 59 or second > 59:
        return None
    if "year" in got:
        year = _digits(got["year"])
        if year is None:
            return None
        return moment_at(zone, year + 2000 if year < 100 else year, month, day, hour, minute, second)
    # The receipt is counted to the second, as events carry it.
    received = (received_at // 1000) * 1000
    now = zone.year_at(received)
    if now is None:
        return None
    best: Optional[Moment] = None
    for year in (now - 1, now, now + 1):
        candidate = moment_at(zone, year, month, day, hour, minute, second)
        if candidate is not None and (best is None or abs(candidate.ms - received) < abs(best.ms - received)):
            best = candidate
    if best is None or abs(best.ms - received) > _MAX_YEAR_GAP_MS:
        return None
    return best


def _sources_of(recipe: Dict[str, Any], m: Message) -> List[Dict[str, Any]]:
    """The sources of the recipe that the text or notification comes from. A text fits a source with the same
    sender; a notification one with the same app and, when the source names a title, the same title."""
    sources = recipe["sources"]
    if m.via == "sms":
        if not isinstance(m.sender, str):
            return []
        return [s for s in sources.get("sms", []) if _senders.same(m.sender, s["from"])]
    return [s for s in sources.get("push", []) if s["app"] == m.app and (s["title"] is None or s["title"] == m.title)]


def _wants(source: Dict[str, Any], m: Message) -> bool:
    """Whether the filter of the source wants it: its words are looked for in the title and the text made one
    line."""
    wanted = source.get("filter")
    if wanted is None:
        return True
    head = m.title + "\n" if m.via == "push" and isinstance(m.title, str) and m.title != "" else ""
    hay = flatten(head + (m.text or ""))
    include = wanted.get("include")
    exclude = wanted.get("exclude")
    if include is not None and not any(word in hay for word in include):
        return False
    if exclude is not None and any(word in hay for word in exclude):
        return False
    return True


def _try_rule(loaded: Any, loaded_rule: Any, m: Message, flat: str, source_code: Optional[str]) -> Any:
    rule = loaded_rule.rule
    # A text with U+0085 fits no rule: engines disagree on whether "." takes that character.
    if "\u0085" in flat:
        return _NO_FIT
    groups = loaded_rule.pattern.match(flat)
    if groups is None:
        return _NO_FIT
    fields: Dict[str, int] = rule["fields"]
    got: Dict[str, str] = {}
    counterparty_at = None
    for name, group in fields.items():
        taken = groups[group]
        if taken is None:
            continue
        got[name] = taken[0]
        if name == "counterparty":
            counterparty_at = taken
    for name, words in (rule.get("rejectIn") or {}).items():
        value = got.get(name)
        if value is not None and any(word in value for word in words):
            return _NO_FIT

    fmt = loaded.recipe.get("numberFormat")
    if "amount" not in got:
        return _NO_FIT
    amount = number(got["amount"], fmt, False)
    if amount is None or _is_zero(amount):
        return _NO_FIT
    balance = None
    balance_masked = False
    if "balance" in got:
        text = got["balance"]
        # A balance the bank hides behind stars is no number: it stays empty, and the event says why.
        if "*" in text:
            balance_masked = True
        else:
            balance = number(text, fmt, True)
            if balance is None:
                return _NO_FIT
    counterparty = None
    if "counterparty" in fields:
        counterparty = trim_spaces(got.get("counterparty", ""))
        if counterparty == "":
            return _NO_FIT
    account_mask = None
    if "accountMask" in fields:
        account_mask = trim_spaces(got.get("accountMask", ""))
        if account_mask == "":
            return _NO_FIT
    occurred = None
    if "month" in fields:
        if loaded.zone is None:
            return _NO_FIT
        occurred = moment(got, loaded.zone, m.received_at)
        if occurred is None:
            return _NO_FIT
    institution = loaded_rule.institution if loaded_rule.institution is not None else source_code
    if institution is None:
        return _NO_FIT
    fixed: Dict[str, str] = rule.get("set") or {}
    direction = fixed.get("direction")
    currency = fixed.get("currency")
    if not isinstance(direction, str) or not isinstance(currency, str):
        return _NO_FIT

    # The rule fits. Now the words it must not take, anywhere but in the part read as the counterparty.
    rest = flat if counterparty_at is None else flat[: counterparty_at[1]] + flat[counterparty_at[2] :]
    if any(word in rest for word in rule["reject"]):
        return _REJECTED

    dedupe_key = None
    if occurred is not None:
        account = "".join(ch for ch in (account_mask or "") if ch in "0123456789*")
        lines = [TRANSACTION, institution, account, direction, amount, currency, occurred.utc_minute, balance or ""]
        dedupe_key = hashlib.sha256("\n".join(lines).encode("utf-8")).hexdigest()[:_KEY_LENGTH]
    extra: Dict[str, Any] = {}
    if balance_masked:
        extra["balanceMasked"] = True
    for name, value in got.items():
        if name not in _STANDARD:
            extra[name] = value
    for name, value in fixed.items():
        if name not in _STANDARD:
            extra[name] = value
    if m.via == "sms" and isinstance(m.sender, str) and _senders.is_international(m.sender):
        extra["foreignSender"] = True
    return {
        "type": TRANSACTION,
        "institution": institution,
        "direction": direction,
        "amount": amount,
        "currency": currency,
        "counterparty": counterparty,
        "balance": balance,
        "accountMask": account_mask,
        "occurredAt": None if occurred is None else occurred.text,
        "rule": rule["id"],
        "ruleVersion": rule["version"],
        "confidence": "high" if rule.get("readiness") == "parsed" else "low",
        "dedupeKey": dedupe_key,
        "extra": extra,
    }


def _details(loaded: Any, m: Message, sources: List[Dict[str, Any]]) -> Optional[Dict[str, Any]]:
    """The details a rule of the recipe reads from the text as a text of one of `sources`; None when none does."""
    recipe = loaded.recipe
    if recipe["output"] != TRANSACTION:
        return None
    flat = flatten(m.text or "")
    if flat == "" or utf16_length(flat) > MAX_LENGTH:
        return None
    for source in sources:
        if (source.get("readiness") or recipe["readiness"]) == "raw":
            continue
        code = loaded.institution_code(source.get("institution"))
        for loaded_rule in loaded.rules:
            rule = loaded_rule.rule
            if m.via not in rule["via"]:
                continue
            if rule.get("institution") is not None and loaded_rule.institution != code:
                continue
            tried = _try_rule(loaded, loaded_rule, m, flat, code)
            if tried is _NO_FIT:
                continue
            # A word the rule must not take: no details, and no later rule is asked.
            if tried is _REJECTED:
                return None
            return tried
    return None


class Reading(NamedTuple):
    """What a recipe makes of a text or a notification (the `read` of contracts/recipe-tests)."""

    read: str
    """none: no source of the recipe fits. filtered: a source fits, but its filter does not want this text.
    original: the recipe passes the text on as it is. details: a rule read it."""
    parsed: Optional[Dict[str, Any]]
    """The transaction.v1 of a `details` reading; else None."""


def _well_formed(m: Message) -> Message:
    """The message as it is read: a half of a UTF-16 pair without its other half, in the sender, the title or the
    text, is read as `?` (contracts/recipe/reading.md §1)."""

    def fix(text: Optional[str]) -> Optional[str]:
        return well_formed(text) if isinstance(text, str) else text

    return m._replace(sender=fix(m.sender), title=fix(m.title), text=fix(m.text))


def read(loaded: Any, m: Message) -> Reading:
    m = _well_formed(m)
    fitting = _sources_of(loaded.recipe, m)
    if not fitting:
        return Reading("none", None)
    wanted = [source for source in fitting if _wants(source, m)]
    if not wanted:
        return Reading("filtered", None)
    parsed = _details(loaded, m, wanted)
    return Reading("original", None) if parsed is None else Reading("details", parsed)


def has_rules(loaded: Any, m: Message) -> bool:
    """Whether some source that fits is one whose texts get rules at all (it is not passed on as it is)."""
    recipe = loaded.recipe
    if recipe["output"] != TRANSACTION:
        return False
    m = _well_formed(m)
    return any((source.get("readiness") or recipe["readiness"]) != "raw" for source in _sources_of(recipe, m))
