"""Opens a downloaded recipe list (contracts/list.md §3): the list wrapped together with the maintainer's signatures.

Whoever serves the file, or stands between the server and that place, cannot change what the parser reads without
the maintainer's private key. ECDSA P-256 with SHA-256, as in the app.

Python has no ECDSA of its own, and this parser installs nothing else, so checking a signature is written out here.
Checking uses public numbers only (no secret is ever handled), and contracts/list/signature-vectors.json holds this
code and the app to the same answers.
"""

from __future__ import annotations

import base64
import hashlib
import json
import re
from typing import Any, List, Optional, Sequence, Tuple, Union

from ._text import trim_blank

MAX_BYTES = 2 * 1024 * 1024
"""A downloaded file is never bigger than this."""

_SCHEMA = 1
"""The wrapping this parser opens."""

_PREFIX = b"pickyrelay-recipes/1\n"
"""In front of the signed bytes, so that something else signed with the same key cannot pass for a recipe list."""

MAX_SIGNATURES = 8
"""Only this many signatures are looked at, the first ones."""

_BASE64 = re.compile(r"(?:[A-Za-z0-9+/]{4})*(?:[A-Za-z0-9+/]{2}(?:==)?|[A-Za-z0-9+/]{3}=?)?")

# The curve P-256 (secp256r1): the points with y² = x³ − 3x + b, counted modulo _P. _N is how many points it has.
_P = 0xFFFFFFFF00000001000000000000000000000000FFFFFFFFFFFFFFFFFFFFFFFF
_N = 0xFFFFFFFF00000000FFFFFFFFFFFFFFFFBCE6FAADA7179E84F3B9CAC2FC632551
_B = 0x5AC635D8AA3A93E7B3EBBD55769886BC651D06B0CC53B0F63BCE3C3E27D2604B
_G = (
    0x6B17D1F2E12C4247F8BCE6E563A440F277037D812DEB33A0F4A13945D898C296,
    0x4FE342E2FE1A7F9B8EE7EB4A7C0F9E162BCE33576B315ECECBB6406837BF51F5,
)

# How a P-256 public key begins when written as X.509 SubjectPublicKeyInfo. After it come the mark 0x04 and the two
# numbers of the point, 32 bytes each.
_KEY_HEAD = bytes.fromhex("3059301306072a8648ce3d020106082a8648ce3d030107034200")

Point = Optional[Tuple[int, int]]


def _on_curve(x: int, y: int) -> bool:
    return 0 <= x < _P and 0 <= y < _P and (y * y - (x * x * x - 3 * x + _B)) % _P == 0


def _add(p: Point, q: Point) -> Point:
    """The sum of two points of the curve. None is the point at infinity."""
    if p is None:
        return q
    if q is None:
        return p
    x1, y1 = p
    x2, y2 = q
    if x1 == x2:
        if (y1 + y2) % _P == 0:
            return None
        slope = (3 * x1 * x1 - 3) * pow(2 * y1, -1, _P) % _P
    else:
        slope = (y2 - y1) * pow(x2 - x1, -1, _P) % _P
    x3 = (slope * slope - x1 - x2) % _P
    return x3, (slope * (x1 - x3) - y1) % _P


def _twice_sum(a: int, p: Point, b: int, q: Point) -> Point:
    """a·p + b·q, walking the bits of both numbers together."""
    both = _add(p, q)
    out: Point = None
    for i in range(255, -1, -1):
        out = _add(out, out)
        in_a = (a >> i) & 1
        in_b = (b >> i) & 1
        if in_a and in_b:
            out = _add(out, both)
        elif in_a:
            out = _add(out, p)
        elif in_b:
            out = _add(out, q)
    return out


def _decode(text: Any) -> Optional[bytes]:
    """The bytes a standard Base64 text stands for; None when it is not one."""
    if not isinstance(text, str) or not _BASE64.fullmatch(text):
        return None
    return base64.b64decode(text + "=" * (-len(text) % 4))


def _public_key(line: Any) -> Point:
    """The key of a line (X.509 SubjectPublicKeyInfo in Base64), or None when the line is no P-256 key."""
    if not isinstance(line, str):
        return None
    der = _decode(trim_blank(line))
    if der is None or len(der) != len(_KEY_HEAD) + 65 or not der.startswith(_KEY_HEAD) or der[len(_KEY_HEAD)] != 0x04:
        return None
    x = int.from_bytes(der[-64:-32], "big")
    y = int.from_bytes(der[-32:], "big")
    return (x, y) if _on_curve(x, y) else None


def _numbers(signature: bytes) -> Optional[List[int]]:
    """The two numbers of a signature written in DER: SEQUENCE { INTEGER r, INTEGER s }, the one way DER allows."""
    if len(signature) < 8 or signature[0] != 0x30 or signature[1] >= 0x80 or signature[1] != len(signature) - 2:
        return None
    pos = 2
    numbers = []
    for _ in range(2):
        if pos + 2 > len(signature) or signature[pos] != 0x02:
            return None
        size = signature[pos + 1]
        pos += 2
        if size == 0 or size > 33 or pos + size > len(signature):
            return None
        body = signature[pos : pos + size]
        if body[0] & 0x80:
            return None
        if size > 1 and body[0] == 0 and not body[1] & 0x80:
            return None
        numbers.append(int.from_bytes(body, "big"))
        pos += size
    return numbers if pos == len(signature) else None


def _signs(key: Tuple[int, int], data: bytes, signature: bytes) -> bool:
    """Whether `signature` is the signature of `data` by the owner of `key` (ECDSA with SHA-256)."""
    numbers = _numbers(signature)
    if numbers is None:
        return False
    r, s = numbers
    if not (1 <= r < _N and 1 <= s < _N):
        return False
    e = int.from_bytes(hashlib.sha256(data).digest(), "big")
    w = pow(s, -1, _N)
    point = _twice_sum(e * w % _N, _G, r * w % _N, key)
    return point is not None and point[0] % _N == r


def _refuse_constant(name: str) -> Any:
    raise ValueError("not JSON: " + name)


def loads(text: str) -> Any:
    """JSON as the standard has it: NaN and Infinity, which Python would take, are refused."""
    return json.loads(text, parse_constant=_refuse_constant)


def open_signed(file: Union[bytes, bytearray, memoryview, str], public_keys: Sequence[str]) -> Optional[bytes]:
    """The bytes of the list inside `file`, when one of its signatures is by one of `public_keys`; else None.

    Nothing of a file that is not taken is used. A file, a key or a signature that is broken gives None, never an
    exception. `public_keys` are X.509 SubjectPublicKeyInfo in Base64, one line each, as brand.json holds them.
    With none, no downloaded list is ever taken.
    """
    if not isinstance(file, (str, bytes, bytearray, memoryview)):
        return None
    data = file.encode("utf-8", errors="replace") if isinstance(file, str) else bytes(file)
    if len(data) > MAX_BYTES or isinstance(public_keys, (str, bytes)) or not public_keys:
        return None
    keys = [key for key in (_public_key(line) for line in public_keys) if key is not None]
    if not keys:
        return None
    try:
        wrapping = loads(data.decode("utf-8", errors="replace"))
    except (ValueError, RecursionError):
        return None
    if not isinstance(wrapping, dict):
        return None
    schema = wrapping.get("schema")
    signatures = wrapping.get("signatures")
    if type(schema) is not int or schema != _SCHEMA or not isinstance(wrapping.get("list"), str) or not isinstance(signatures, list):
        return None
    listed = _decode(wrapping["list"])
    if listed is None:
        return None
    for entry in signatures[:MAX_SIGNATURES]:
        signature = _decode(entry)
        if signature is None:
            continue
        if any(_signs(key, _PREFIX + listed, signature) for key in keys):
            return listed
    return None
