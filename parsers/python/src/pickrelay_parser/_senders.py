"""Telling whether two senders of texts are the same one (contracts/recipe/reading.md §3).

Phones write the same number in different ways: 010-1234-5678, 01012345678, +82 10-1234-5678. Senders with letters
(EXAMPLESHOP, VM-EXBANK-S) are names.
"""

from __future__ import annotations

import re
import unicodedata
from typing import NamedTuple

from ._text import trim_blank

_MIN_DIGITS = 7
"""At least this many digits must match when a number is written once with and once without its country code."""

# India's sender names (DLT headers): two letters, a dash, the sender's own part, maybe a dash and a letter.
_DLT_HEADER = re.compile(r"[A-Za-z]{2}-([A-Za-z0-9]{3,9})(?:-[STPGstpg])?")

# The country codes with two digits (ITU-T E.164).
_TWO_DIGIT_CODES = frozenset(
    (
        "20 27 30 31 32 33 34 36 39 40 41 43 44 45 46 47 48 49 51 52 53 54 55 56 57 58 60 61 62 63 64 65 66 81 82 84 "
        "86 90 91 92 93 94 95 98"
    ).split(" ")
)


class _Sender(NamedTuple):
    """A sender as compared. `international`: a number written with + or 00 in front; `key` is what follows."""

    key: str
    number: bool
    international: bool


def _read(address: str) -> _Sender:
    t = trim_blank(address)
    if any(ch.isalpha() for ch in t):
        header = _DLT_HEADER.fullmatch(t)
        return _Sender((header.group(1) if header else t).lower(), False, False)
    # Digits of any script count. Spaces, dashes, dots, brackets and other marks do not.
    digits = []
    plus = False
    for ch in t:
        d = unicodedata.decimal(ch, None)
        if d is not None:
            digits.append(str(d))
        elif ch == "+" and not digits:
            plus = True
    key = "".join(digits)
    if not plus and key.startswith("00"):
        return _Sender(key[2:], True, True)
    return _Sender(key, True, plus)


def _country_code_length(abroad: str) -> int:
    """How many digits in front of `abroad` are its country code; 0 when it cannot start with one. No country code
    is the start of another: 1 and 7 have one digit, those of the list two, all others three."""
    if not abroad or abroad[0] == "0":
        return 0
    if abroad[0] in "17":
        return 1
    return 2 if abroad[:2] in _TWO_DIGIT_CODES else 3


def _same_across_border(abroad: str, home: str) -> bool:
    """Whether the international number `abroad` (the digits after +) is its country code followed by the national
    number `home`, with or without the trunk 0 in front of `home`."""
    code = _country_code_length(abroad)
    if code == 0 or len(abroad) - code < _MIN_DIGITS:
        return False
    rest = abroad[code:]
    return rest == home or "0" + rest == home


def same(a: str, b: str) -> bool:
    """Whether `a` and `b` are the same sender."""
    x, y = _read(a), _read(b)
    if not x.key or not y.key:
        return False
    if x.key == y.key:
        return True
    if not x.number or not y.number or x.international == y.international:
        return False
    return _same_across_border(x.key, y.key) if x.international else _same_across_border(y.key, x.key)


def is_international(address: str) -> bool:
    """Whether `address` is a number written the international way, with + or 00 in front. A bank's own short
    number that arrives so may have been sent from abroad in the bank's name."""
    s = _read(address)
    return s.number and s.international and s.key != ""
