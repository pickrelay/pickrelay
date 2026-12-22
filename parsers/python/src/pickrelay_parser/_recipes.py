"""A recipe as its file describes it (contracts/recipe, schema 1), made ready to read texts with.

It is a description, never code. A field this parser does not know is skipped; a value it does not know makes the
whole recipe unreadable, and such a recipe is left out: nothing of it is used.
"""

from __future__ import annotations

import re
from typing import Any, Dict, List, NamedTuple, Optional

from ._regex import Pattern, PatternError
from ._text import is_all_blank, well_formed
from ._time import Zone

SCHEMA = 1
"""The recipe shape this parser reads. A recipe with another number is skipped."""

TRANSACTION = "transaction.v1"
RAW = "raw.v1"

# Fields a rule can never set: the engine fills them in, and the institution comes from the rows of the recipe.
_RESERVED = frozenset(["type", "rule", "ruleVersion", "confidence", "dedupeKey", "extra", "institution"])
_TIME = ("year", "month", "day", "hour", "minute", "second")
_TIME_NEEDED = ("month", "day", "hour", "minute")

# Fields that are read from the text, so `set` cannot hold them.
_FROM_TEXT = frozenset(("amount", "balance", "counterparty", "accountMask") + _TIME)

# Fields that are the same for every text of a rule, so `fields` cannot hold them.
_FIXED = frozenset(["direction", "currency"])
_DIRECTIONS = frozenset(["in", "out", "payment"])
_READINESS = frozenset(["raw", "draft", "parsed"])
_CHANNELS = frozenset(["sms", "push"])
_SENDER_MATCH = frozenset(["exact", "dltHeader", "prefixTag"])
_CURRENCY = re.compile(r"[A-Z]{3}")
ID = re.compile(r"[a-z]{2,10}(\.[a-z0-9]+){1,4}")
_ROW = re.compile(r"[a-z][a-z0-9-]{0,39}")
_FIELD = re.compile(r"[a-z][A-Za-z0-9]*")
_PACKAGE = re.compile(r"[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z0-9_]+)+")
_COUNTRY = re.compile(r"[A-Z]{2}")


class _Unreadable(Exception):
    pass


def _need(condition: Any) -> None:
    if not condition:
        raise _Unreadable()


def _is_text(v: Any) -> bool:
    return isinstance(v, str)


def is_whole(v: Any) -> bool:
    """A whole number. True and False are not numbers here, though Python counts with them."""
    return type(v) is int


MAX_VERSION = 2147483647


def is_version(v: Any) -> bool:
    """A version number: a whole number from 1, no bigger than the app can hold."""
    return is_whole(v) and 1 <= v <= MAX_VERSION


def _is_texts(v: Any) -> bool:
    return isinstance(v, list) and all(isinstance(item, str) for item in v)


def _is_localized(v: Any) -> bool:
    """A text for every language: {"en": "…", "ko": "…"}."""
    return isinstance(v, dict) and all(isinstance(item, str) for item in v.values())


def _field_name(name: str) -> bool:
    return bool(_FIELD.fullmatch(name)) and name not in _RESERVED


def _check_filter(wanted: Any) -> None:
    if wanted is None:
        return
    _need(isinstance(wanted, dict))
    for key in ("include", "exclude"):
        _need(wanted.get(key) is None or _is_texts(wanted[key]))


def _units(text: str) -> int:
    return len(text) + sum(1 for ch in text if ord(ch) > 0xFFFF)


class LoadedRule(NamedTuple):
    rule: Dict[str, Any]
    pattern: Pattern
    institution: Optional[str]
    """The id events carry for the rule's institution; None when the source's is used."""


class LoadedRecipe:
    """A recipe this parser can read, ready to read with."""

    def __init__(self, recipe: Dict[str, Any], zone: Optional[Zone]) -> None:
        self.recipe = recipe
        """The recipe as its file holds it."""
        self.rules: List[LoadedRule] = []
        """Its rules with their patterns made ready."""
        self.zone = zone
        """The time zone its texts tell time in; None when it names none."""

    @property
    def id(self) -> str:
        return self.recipe["id"]

    @property
    def version(self) -> int:
        return self.recipe["version"]

    def institution_code(self, row: Optional[str]) -> Optional[str]:
        """The id events carry for the row `row`: the row it is the same as, or itself."""
        if row is None:
            return None
        for it in self.recipe.get("institutions") or []:
            if it["id"] == row:
                return it.get("sameAs") or row
        return row


def _well_formed_texts(recipe: Any) -> bool:
    """Whether no name and no text anywhere in the recipe holds half of a UTF-16 pair without its other half
    (contracts/recipe/reading.md §1). Such a recipe is not read."""
    left = [recipe]
    # What json.loads makes never holds itself; a recipe built by hand could, and is looked at once all the same.
    seen = set()
    while left:
        value = left.pop()
        if isinstance(value, str):
            if well_formed(value) != value:
                return False
        elif isinstance(value, (list, dict)) and id(value) not in seen:
            seen.add(id(value))
            if isinstance(value, list):
                left.extend(value)
            else:
                for name, inner in value.items():
                    if isinstance(name, str) and well_formed(name) != name:
                        return False
                    left.append(inner)
    return True


def _check(r: Any) -> LoadedRecipe:
    _need(isinstance(r, dict) and is_whole(r.get("schema")) and r["schema"] == SCHEMA)
    _need(_well_formed_texts(r))
    _need(_is_text(r.get("id")) and ID.fullmatch(r["id"]) and is_version(r.get("version")))
    name = r.get("name")
    _need(_is_localized(name) and _is_text(name.get("en")) and not is_all_blank(name["en"]))
    for key in ("description", "descriptionApps"):
        _need(r.get(key) is None or _is_localized(r[key]))
    _need(_is_texts(r.get("country")) and all(_COUNTRY.fullmatch(c) for c in r["country"]))
    _need(_is_text(r.get("category")) and _is_text(r.get("readiness")) and r["readiness"] in _READINESS)
    _need(_is_text(r.get("output")))
    sources = r.get("sources")
    parse = r.get("parse")
    _need(isinstance(sources, dict) and isinstance(parse, list))
    sms = sources["sms"] if "sms" in sources else []
    push = sources["push"] if "push" in sources else []
    _need(isinstance(sms, list) and isinstance(push, list) and (sms or push))
    # Only raw and transactions are read so far; how a message.v1 is made is not written down yet.
    if r["output"] == RAW:
        _need(r["readiness"] == "raw" and not parse)
    elif r["output"] == TRANSACTION:
        _need(r["readiness"] != "raw" and parse)
    else:
        _need(False)
    fmt = r.get("numberFormat")
    if fmt is not None:
        _need(isinstance(fmt, dict) and "group" in fmt and "decimal" in fmt)
        _need((fmt["group"] is None or _is_text(fmt["group"])) and (fmt["decimal"] is None or _is_text(fmt["decimal"])))
        group = fmt["group"] or ""
        decimal = fmt["decimal"] or ""
        _need(_units(group) <= 1 and _units(decimal) <= 1 and (group == "" or group != decimal))

    institutions = r["institutions"] if "institutions" in r else []
    _need(isinstance(institutions, list))
    rows: Dict[str, Dict[str, Any]] = {}
    for row in institutions:
        _need(isinstance(row, dict) and _is_text(row.get("id")) and _ROW.fullmatch(row["id"]) and row["id"] not in rows)
        row_name = row.get("name")
        _need(_is_localized(row_name) and _is_text(row_name.get("en")) and not is_all_blank(row_name["en"]))
        _need(row.get("howToTurnOn") is None or _is_localized(row["howToTurnOn"]))
        _need(row.get("sameAs") is None or _is_text(row["sameAs"]))
        rows[row["id"]] = row
    for row in institutions:
        if row.get("sameAs") is None:
            continue
        other = rows.get(row["sameAs"])
        _need(row["sameAs"] != row["id"] and other is not None and other.get("sameAs") is None)

    def row_ok(row: Any) -> bool:
        if row is not None and not _is_text(row):
            return False
        if not rows:
            return row is None or bool(_ROW.fullmatch(row))
        return row is not None and row in rows

    def optional_readiness(v: Any) -> None:
        _need(v is None or (_is_text(v) and v in _READINESS))

    for s in sms:
        _need(isinstance(s, dict) and _is_text(s.get("from")) and _is_text(s.get("label")) and _is_text(s.get("basis")))
        _need(_is_text(s.get("senderMatch")) and s["senderMatch"] in _SENDER_MATCH)
        # How a signature in front of the text names its sender (prefixTag) is not written down yet.
        _need(not is_all_blank(s["from"]) and not is_all_blank(s["label"]) and s["senderMatch"] != "prefixTag")
        _need(row_ok(s.get("institution")))
        optional_readiness(s.get("readiness"))
        _check_filter(s.get("filter"))
    for s in push:
        _need(isinstance(s, dict) and _is_text(s.get("app")) and _is_text(s.get("label")) and _is_text(s.get("basis")))
        for key in ("title", "signingCertSha256", "until", "replacedBy"):
            _need(key in s and (s[key] is None or _is_text(s[key])))
        _need(_PACKAGE.fullmatch(s["app"]) and not is_all_blank(s["label"]) and row_ok(s.get("institution")))
        optional_readiness(s.get("readiness"))
        _check_filter(s.get("filter"))

    zone = None
    if r.get("timeZone") is not None:
        try:
            zone = Zone(r["timeZone"])
        except ValueError:
            _need(False)
    loaded = LoadedRecipe(r, zone)
    ids = set()
    for rule in parse:
        _need(isinstance(rule, dict) and _is_text(rule.get("id")) and rule["id"] not in ids)
        _need(is_version(rule.get("version")))
        ids.add(rule["id"])
        via = rule.get("via")
        _need(isinstance(via, list) and via and all(_is_text(v) and v in _CHANNELS for v in via))
        _need(rule.get("readiness") is None or rule["readiness"] == "draft" or rule["readiness"] == "parsed")
        institution = rule.get("institution")
        _need(institution is None or _is_text(institution))
        _need(institution is None or (institution in rows if rows else bool(_ROW.fullmatch(institution))))
        fields = rule.get("fields")
        _need(_is_text(rule.get("pattern")) and isinstance(fields, dict) and _is_texts(rule.get("reject")))
        fixed = rule["set"] if "set" in rule else {}
        reject_in = rule["rejectIn"] if "rejectIn" in rule else {}
        _need(isinstance(fixed, dict) and all(_is_text(v) for v in fixed.values()))
        _need(isinstance(reject_in, dict) and all(_is_texts(v) for v in reject_in.values()))
        try:
            pattern = Pattern(rule["pattern"])
        except PatternError:
            _need(False)
        _need(fields)
        for field, group in fields.items():
            _need(_field_name(field) and field not in _FIXED and is_whole(group) and 1 <= group <= pattern.group_count)
        for field in fixed:
            _need(_field_name(field) and field not in _FROM_TEXT and field not in fields)
        for field in reject_in:
            _need(field in fields)
        _need("amount" in fields)
        _need("direction" in fixed and fixed["direction"] in _DIRECTIONS)
        _need("currency" in fixed and _CURRENCY.fullmatch(fixed["currency"]))
        if any(field in _TIME for field in fields):
            # A rule reads the whole time or none of it, and the recipe says in which zone the texts tell time.
            _need(all(field in fields for field in _TIME_NEEDED) and zone is not None)
        loaded.rules.append(LoadedRule(rule, pattern, loaded.institution_code(institution)))
    return loaded


def load(recipe: Any) -> Optional[LoadedRecipe]:
    """The recipe, or None when this parser cannot read it: another schema, a value it does not know, a pattern
    outside what recipes may use, or something that does not hang together."""
    try:
        return _check(recipe)
    except _Unreadable:
        return None
