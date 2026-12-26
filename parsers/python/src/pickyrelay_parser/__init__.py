"""PickyRelay parser: reads the texts and app notifications the PickyRelay app passes on, with the same recipes and
the same results as the app (contracts/recipe/reading.md).

    from pickyrelay_parser import parse

    recipe, parsed = parse(event)
    if parsed["type"] == "transaction.v1":
        ...  # amount, counterparty, balance, occurredAt, …
    else:
        ...  # "unparsed", with parsed["reason"]
"""

from __future__ import annotations

from typing import Any, Mapping

from ._book import Parsed, RecipeBook

__all__ = ["parse", "Parsed", "RecipeBook"]


def parse(message: Mapping[str, Any]) -> Parsed:
    """Reads a text or a notification with the recipes that came with this package.

    `message` is an event as the app sends it, its "raw" alone, or
    {"via", "from", "app", "title", "text", "receivedAt"}.
    """
    return RecipeBook.bundled().parse(message)
