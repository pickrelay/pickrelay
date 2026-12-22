"""The recipes a server reads with: those of one recipe list (contracts/list.md §2) that this parser can read, in
the order of the list."""

from __future__ import annotations

import re
import time
from datetime import date, datetime, timedelta, timezone
from importlib import resources
from typing import Any, Dict, List, Mapping, NamedTuple, Optional, Sequence, Tuple, Union

from . import _reader, _recipes, _signed
from ._time import parse_iso

_LIST_SCHEMA = 1
"""The list shape this parser reads."""

_DAY = re.compile(r"[0-9]{4}-[0-9]{2}-[0-9]{2}")
_EPOCH = datetime(1970, 1, 1, tzinfo=timezone.utc)

_bundled: Optional["RecipeBook"] = None


class Parsed(NamedTuple):
    """What parse() makes of a text."""

    recipe: Optional[Dict[str, Any]]
    """{"id": …, "version": …} of the recipe that knows the sender or the app; None when none does."""
    parsed: Dict[str, Any]
    """parsed["type"] is "transaction.v1" when a rule read the text, and "unparsed" (with a "reason") when none
    did."""


def _is_day(text: Any) -> bool:
    if not isinstance(text, str) or not _DAY.fullmatch(text):
        return False
    try:
        date(int(text[0:4]), int(text[5:7]), int(text[8:10]))
    except ValueError:
        return False
    return True


class RecipeBook:
    """The recipes of one recipe list, ready to read texts with."""

    def __init__(self, version: int, published: str, loaded: List[_recipes.LoadedRecipe]) -> None:
        self.version = version
        """The number of the list; a list is only ever replaced by one with a higher number."""
        self.published = published
        """The day the maintainer checked the list (2026-12-22)."""
        self._loaded = loaded
        self._by_id = {recipe.id: recipe for recipe in loaded}

    @staticmethod
    def bundled() -> "RecipeBook":
        """The list that came with this package: the recipes as they were when the package was made."""
        global _bundled
        if _bundled is None:
            _bundled = RecipeBook.from_list(resources.files(__package__).joinpath("recipe-list.json").read_bytes())
        return _bundled

    @staticmethod
    def from_list(listed: Union[str, bytes, bytearray, memoryview, Mapping[str, Any]]) -> "RecipeBook":
        """The recipes of a list file: the file as text or bytes, or what json.loads made of it. A recipe this
        parser cannot read is left out; the others are used.

        Raises ValueError when it is not a recipe list.
        """
        root: Any = listed
        if isinstance(listed, (bytes, bytearray, memoryview)):
            listed = bytes(listed).decode("utf-8", errors="replace")
        if isinstance(listed, str):
            try:
                root = _signed.loads(listed)
            except (ValueError, RecursionError):
                raise ValueError("not a recipe list: it is not JSON") from None
        if not isinstance(root, Mapping) or not _recipes.is_whole(root.get("schema")) or root["schema"] != _LIST_SCHEMA:
            raise ValueError("not a recipe list of schema %d" % _LIST_SCHEMA)
        version = root.get("version")
        entries = root.get("recipes")
        if not _recipes.is_version(version) or not _is_day(root.get("published")) or not isinstance(entries, list):
            raise ValueError("not a recipe list: version, published and recipes are needed")
        # Of several copies of one id (one for each recipe shape) the one with the highest shape number that can be read.
        order: List[str] = []
        copies: Dict[str, List[Dict[str, Any]]] = {}
        for entry in entries:
            if not isinstance(entry, dict) or not isinstance(entry.get("id"), str):
                continue
            if not _recipes.ID.fullmatch(entry["id"]) or not _recipes.is_whole(entry.get("schema")):
                continue
            if entry["id"] not in copies:
                copies[entry["id"]] = []
                order.append(entry["id"])
            copies[entry["id"]].append(entry)
        loaded = []
        for recipe_id in order:
            for copy in sorted(copies[recipe_id], key=lambda entry: -entry["schema"]):
                recipe = _recipes.load(copy)
                if recipe is not None:
                    loaded.append(recipe)
                    break
        return RecipeBook(version, root["published"], loaded)

    @staticmethod
    def from_signed_list(file: Union[bytes, bytearray, memoryview, str], public_keys: Sequence[str]) -> "RecipeBook":
        """The recipes of a downloaded list (contracts/list.md §3), taken only when one of its signatures is by one
        of `public_keys`: the maintainer's public keys, as brand.json holds them (recipes.publicKeys). Nothing of a
        file that is not taken is used.

        Raises ValueError when no signature fits, or the file is not such a list.
        """
        listed = _signed.open_signed(file, public_keys)
        if listed is None:
            raise ValueError("not taken: this file is not a recipe list signed with one of the keys")
        return RecipeBook.from_list(listed)

    @property
    def recipes(self) -> List[Dict[str, Any]]:
        """The recipes in use: [{"id": …, "version": …}], in the order of the list."""
        return [{"id": recipe.id, "version": recipe.version} for recipe in self._loaded]

    def read(self, recipe_id: str, message: Mapping[str, Any]) -> _reader.Reading:
        """What one recipe makes of a text, in the words of the test texts (contracts/recipe-tests):
        none, filtered, original or details."""
        recipe = self._by_id.get(recipe_id)
        if recipe is None:
            raise KeyError("no such recipe in this list: " + recipe_id)
        incoming = _incoming_of(message)[0]
        if incoming is None:
            raise TypeError("this event carries no original text: there is nothing to read")
        return _reader.read(recipe, incoming)

    def parse(self, message: Mapping[str, Any]) -> Parsed:
        """Reads a text or a notification the way the app would: finds the recipe by the sender or the app, and
        takes the details out with its rules.

        `message` is an event as the app sends it ({"schema", "eventId", "recipe", "raw", …}), its "raw" alone, or
        {"via", "from", "app", "title", "text", "receivedAt"}.
        """
        incoming, hint, readable = _incoming_of(message)
        hinted = None if hint is None else self._by_id.get(hint)

        def name(recipe: _recipes.LoadedRecipe) -> Dict[str, Any]:
            return {"id": recipe.id, "version": recipe.version}

        if not readable or incoming is None:
            return Parsed(None if hinted is None else name(hinted), {"type": "unparsed", "reason": "no-text"})
        candidates = self._loaded if hinted is None else [hinted] + [r for r in self._loaded if r is not hinted]
        best: Optional[Tuple[int, _recipes.LoadedRecipe, str]] = None
        for recipe in candidates:
            got = _reader.read(recipe, incoming)
            if got.read == "details" and got.parsed is not None:
                return Parsed(name(recipe), got.parsed)
            rank = 2 if got.read == "original" else 1 if got.read == "filtered" else 0
            if rank > 0 and (best is None or rank > best[0]):
                if got.read == "filtered":
                    reason = "filtered"
                else:
                    reason = "no-rule" if _reader.has_rules(recipe, incoming) else "raw-only"
                best = (rank, recipe, reason)
        if best is None:
            return Parsed(None, {"type": "unparsed", "reason": "unknown-source"})
        return Parsed(name(best[1]), {"type": "unparsed", "reason": best[2]})


def _incoming_of(message: Any) -> Tuple[Optional[_reader.Message], Optional[str], bool]:
    """What is to be read, taken out of an event or of plain fields: the message, the recipe the event names, and
    whether there is a text to read at all."""
    if not isinstance(message, Mapping):
        raise TypeError("parse() takes an event, or {via, from, app, title, text, receivedAt}")
    raw = message.get("raw") if "raw" in message or "eventId" in message else message
    hint = None
    named = message.get("recipe")
    if isinstance(named, Mapping) and isinstance(named.get("id"), str):
        hint = named["id"]
    elif isinstance(named, str):
        hint = named
    if raw is None:
        # An event that carries the details only: the phone was told not to send the original text.
        return None, hint, False
    if not isinstance(raw, Mapping):
        raise TypeError("the raw part of an event is an object")
    via = raw.get("via")
    if via is None:
        via = raw.get("source")
    if via is None:
        via = "push" if isinstance(raw.get("app"), str) and not isinstance(raw.get("from"), str) else "sms"
    if via != "sms" and via != "push":
        raise TypeError('via is "sms" or "push"')
    for key in ("from", "app", "title", "text"):
        if raw.get(key) is not None and not isinstance(raw[key], str):
            raise TypeError(key + " is a text")
    incoming = _reader.Message(via, raw.get("from"), raw.get("app"), raw.get("title"), raw.get("text"), _moment_of(raw.get("receivedAt")))
    # Android hid what the notification says: there is nothing to read.
    readable = raw.get("redacted") is not True and isinstance(incoming.text, str)
    return incoming, hint, readable


def _moment_of(received_at: Any) -> int:
    """When it was received, in milliseconds since 1970. Without one, now."""
    if received_at is None:
        return int(time.time() * 1000)
    if isinstance(received_at, bool):
        pass
    elif isinstance(received_at, int):
        return received_at
    elif isinstance(received_at, float) and received_at == received_at and abs(received_at) != float("inf"):
        return int(received_at // 1)
    elif isinstance(received_at, datetime) and received_at.tzinfo is not None and received_at.utcoffset() is not None:
        return (received_at - _EPOCH) // timedelta(milliseconds=1)
    elif isinstance(received_at, str):
        ms = parse_iso(received_at)
        if ms is not None:
            return ms
    raise TypeError(
        "receivedAt is a time with its offset (2026-12-19T09:14:07+09:00), a datetime with a time zone, "
        "or milliseconds since 1970"
    )
