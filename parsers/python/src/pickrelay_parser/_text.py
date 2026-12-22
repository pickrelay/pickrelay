"""Making a text one line before a rule or a filter looks at it (contracts/recipe/reading.md §2).

Which characters are blank is written out here, so that every engine agrees: a language's own idea of "whitespace"
is not used.
"""

from __future__ import annotations

import re

MAX_LENGTH = 1000
"""A text longer than this after flatten() gets no details. Counted in UTF-16 units."""

_ZERO_WIDTH = frozenset("\u200b\u200c\u200d\ufeff")

_BLANK = frozenset(
    [chr(c) for c in range(0x09, 0x0E)]
    + [chr(c) for c in range(0x1C, 0x21)]
    + ["\u00a0", "\u1680"]
    + [chr(c) for c in range(0x2000, 0x200B)]
    + ["\u2028", "\u2029", "\u202f", "\u205f", "\u3000"]
)


def flatten(raw: str) -> str:
    """`raw` with its zero-width characters taken out, every run of blank characters made one space, and no blank
    at either end. Nothing else is touched, not even tags such as [Web발신]."""
    out = []
    pending = False
    for ch in raw:
        if ch in _ZERO_WIDTH:
            continue
        if ch in _BLANK:
            pending = bool(out)
            continue
        if pending:
            out.append(" ")
        pending = False
        out.append(ch)
    return "".join(out)


_PAIR = re.compile("[\ud800-\udbff][\udc00-\udfff]")
_HALF = re.compile("[\ud800-\udfff]")


def _joined(pair: "re.Match[str]") -> str:
    high, low = pair.group(0)
    return chr(0x10000 + ((ord(high) - 0xD800) << 10) + (ord(low) - 0xDC00))


def well_formed(text: str) -> str:
    """`text` with every half of a UTF-16 pair that has no other half made a `?` (contracts/recipe/reading.md §1).
    That is how such a text leaves the phone, so a text is read the same before and after it was sent. Two halves
    that stand next to each other as a pair are the one character they spell."""
    if text.isascii() or _HALF.search(text) is None:
        return text
    return _HALF.sub("?", _PAIR.sub(_joined, text))


def trim_blank(text: str) -> str:
    """`text` without the blank characters at its ends."""
    start = 0
    end = len(text)
    while start < end and text[start] in _BLANK:
        start += 1
    while end > start and text[end - 1] in _BLANK:
        end -= 1
    return text[start:end]


def is_all_blank(text: str) -> bool:
    """Whether `text` is empty or holds blank characters only."""
    return trim_blank(text) == ""


def trim_spaces(text: str) -> str:
    """`text` without the spaces (U+0020) at its ends."""
    return text.strip(" ")


def utf16_length(text: str) -> int:
    """How long the text is in UTF-16 units, the way the app counts."""
    return len(text) + sum(1 for ch in text if ord(ch) > 0xFFFF)
