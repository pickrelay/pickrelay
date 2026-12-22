"""The regular expressions of recipe rules (contracts/recipe/reading.md §5-1).

An engine of its own, so that nothing has to be installed with the parser and every text is read in time that grows
with its length only: all the ways a pattern can fit are walked side by side, never one after the other with going
back (a Pike machine). The app runs the same patterns with RE2/J. contracts/recipe/regex-vectors.json holds the patterns every
engine must take or refuse, and the texts every engine must read the same way.
"""

from __future__ import annotations

import re
from typing import List, Optional, Tuple

MAX_PATTERN = 500
"""A pattern is never longer than this. Counted in UTF-16 units, as the app counts."""

MAX_COST = 2000
"""Limit on the size of a pattern with its repeats written out (see cost)."""

MAX_REPEAT = 1000
"""The biggest number a repeat such as {3,40} may hold."""

MAX_DEPTH = 50
"""Groups inside groups, at most this deep."""

_MAX_CODE_POINT = 0x10FFFF


class PatternError(ValueError):
    """A pattern outside the part of RE2 that recipes may use. A recipe with such a rule is skipped as a whole."""


# What a pattern is made of, after reading. Each piece is a tuple that starts with one of these.
_CHAR = 0  # (_CHAR, code point)
_ANY = 1  # (_ANY,)
_SET = 2  # (_SET, ranges)
_BOL = 3  # (_BOL,)
_EOL = 4  # (_EOL,)
_CAT = 5  # (_CAT, pieces)
_ALT = 6  # (_ALT, alternatives)
_GROUP = 7  # (_GROUP, number or 0, piece)
_REPEAT = 8  # (_REPEAT, piece, min, max or -1, lazy)

# The signs a backslash may stand in front of, to mean the sign itself.
_SIGNS = frozenset(ord(c) for c in "!\"#$%&'()*+,-./:;<=>?@[\\]^_`{|}~")

# \d \s \w as RE2 has them: the ASCII ones only.
_DIGITS = (0x30, 0x39)
_BLANKS = (0x09, 0x0A, 0x0C, 0x0D, 0x20, 0x20)
_WORDS = (0x30, 0x39, 0x41, 0x5A, 0x5F, 0x5F, 0x61, 0x7A)


def _tidy(pairs: List[Tuple[int, int]]) -> Tuple[int, ...]:
    """Ranges as pairs, put in order and joined where they touch: (lo, hi, lo, hi, …)."""
    out: List[int] = []
    for lo, hi in sorted(pairs):
        if out and lo <= out[-1] + 1:
            if hi > out[-1]:
                out[-1] = hi
        else:
            out.append(lo)
            out.append(hi)
    return tuple(out)


def _others(ranges: Tuple[int, ...]) -> Tuple[int, ...]:
    """Every character that is not in the ranges."""
    out: List[int] = []
    nxt = 0
    for i in range(0, len(ranges), 2):
        if ranges[i] > nxt:
            out.append(nxt)
            out.append(ranges[i] - 1)
        nxt = ranges[i + 1] + 1
    if nxt <= _MAX_CODE_POINT:
        out.append(nxt)
        out.append(_MAX_CODE_POINT)
    return tuple(out)


def _can_be_empty(node: tuple) -> bool:
    """Whether the piece can fit without taking a single character."""
    kind = node[0]
    if kind in (_CHAR, _ANY, _SET):
        return False
    if kind in (_BOL, _EOL):
        return True
    if kind == _CAT:
        return all(_can_be_empty(part) for part in node[1])
    if kind == _ALT:
        return any(_can_be_empty(part) for part in node[1])
    if kind == _GROUP:
        return _can_be_empty(node[2])
    return node[2] == 0 or _can_be_empty(node[1])


class _Reader:
    """Reads a pattern. Raises a PatternError for anything outside the part of RE2 that recipes may use, so that a
    pattern never means one thing here and another in the app."""

    def __init__(self, pattern: str) -> None:
        # By character, not by UTF-16 unit: an emoji in a pattern is one character.
        self.cps = [ord(c) for c in pattern]
        self.i = 0
        self.groups = 0
        self.depth = 0

    def fail(self, why: str) -> "PatternError":
        return PatternError("%s (at character %d)" % (why, self.i + 1))

    def peek(self) -> int:
        return self.cps[self.i] if self.i < len(self.cps) else -1

    def after(self) -> int:
        return self.cps[self.i + 1] if self.i + 1 < len(self.cps) else -1

    def read(self) -> tuple:
        node = self.alternatives()
        if self.i < len(self.cps):
            raise self.fail("a ) without its (")
        return node

    def alternatives(self) -> tuple:
        found = [self.sequence()]
        while self.peek() == 0x7C:  # |
            self.i += 1
            found.append(self.sequence())
        return found[0] if len(found) == 1 else (_ALT, found)

    def sequence(self) -> tuple:
        pieces = []
        while True:
            c = self.peek()
            if c == -1 or c == 0x7C or c == 0x29:  # end, | or )
                break
            pieces.append(self.piece())
        return pieces[0] if len(pieces) == 1 else (_CAT, pieces)

    def piece(self) -> tuple:
        x = self.single()
        c = self.peek()
        if c == 0x2A:  # *
            self.i += 1
            low, high = 0, -1
        elif c == 0x2B:  # +
            self.i += 1
            low, high = 1, -1
        elif c == 0x3F:  # ?
            self.i += 1
            low, high = 0, 1
        elif c == 0x7B:  # {
            self.i += 1
            low = self.count()
            high = low
            if self.peek() == 0x2C:  # ,
                self.i += 1
                high = -1 if self.peek() == 0x7D else self.count()
            if self.peek() != 0x7D:  # }
                raise self.fail("a repeat is written {n}, {n,} or {n,m}")
            self.i += 1
            if high != -1 and high < low:
                raise self.fail("{n,m} needs m to be n or more")
            # A piece that is never taken: engines disagree on whether a group inside it took part.
            if high == 0:
                raise self.fail("a repeat allows its piece at least once")
        else:
            return x
        lazy = False
        if self.peek() == 0x3F:  # ?
            self.i += 1
            lazy = True
        if self.peek() in (0x2A, 0x2B, 0x3F, 0x7B):
            raise self.fail("a repeat cannot follow a repeat")
        if x[0] in (_BOL, _EOL):
            raise self.fail("^ and $ cannot be repeated")
        # Engines disagree on what a repeated empty piece took, so such a pattern is not allowed at all.
        if (high == -1 or high > 1) and _can_be_empty(x):
            raise self.fail("what is repeated must take at least one character")
        return (_REPEAT, x, low, high, lazy)

    def count(self) -> int:
        start = self.i
        while 0x30 <= self.peek() <= 0x39:
            self.i += 1
        digits = self.i - start
        if digits == 0 or digits > 4 or (digits > 1 and self.cps[start] == 0x30):
            raise self.fail("a repeat count is a number from 0 to %d, without zeros in front" % MAX_REPEAT)
        n = 0
        for k in range(start, self.i):
            n = n * 10 + (self.cps[k] - 0x30)
        if n > MAX_REPEAT:
            raise self.fail("a repeat count is a number from 0 to %d" % MAX_REPEAT)
        return n

    def single(self) -> tuple:
        c = self.peek()
        if c == 0x28:  # (
            self.i += 1
            index = 0
            if self.peek() == 0x3F:  # ?
                if self.after() != 0x3A:  # :
                    raise self.fail("groups are written (…) or (?:…) only")
                self.i += 2
            else:
                self.groups += 1
                index = self.groups
            self.depth += 1
            if self.depth > MAX_DEPTH:
                raise self.fail("groups are nested too deep")
            x = self.alternatives()
            self.depth -= 1
            if self.peek() != 0x29:  # )
                raise self.fail("a group is not closed")
            self.i += 1
            return (_GROUP, index, x)
        if c == 0x5B:  # [
            return self.set()
        if c == 0x2E:  # .
            self.i += 1
            return (_ANY,)
        if c == 0x5E:  # ^
            self.i += 1
            return (_BOL,)
        if c == 0x24:  # $
            self.i += 1
            return (_EOL,)
        if c == 0x5C:  # \
            ranges, char = self.escape()
            return (_SET, ranges) if ranges is not None else (_CHAR, char)
        if c in (0x2A, 0x2B, 0x3F, 0x7B):
            raise self.fail("a repeat has nothing in front of it")
        if c in (0x7D, 0x5D):
            raise self.fail("} and ] are written \\} and \\] when they are meant as themselves")
        self.i += 1
        return (_CHAR, c)

    def escape(self) -> Tuple[Optional[Tuple[int, ...]], int]:
        """What follows a backslash: a sign that stands for itself, or one of \\d \\D \\s \\S \\w \\W."""
        self.i += 1
        c = self.peek()
        if c == -1:
            raise self.fail("a backslash at the end")
        self.i += 1
        if c == 0x64:
            return _DIGITS, 0
        if c == 0x44:
            return _others(_DIGITS), 0
        if c == 0x73:
            return _BLANKS, 0
        if c == 0x53:
            return _others(_BLANKS), 0
        if c == 0x77:
            return _WORDS, 0
        if c == 0x57:
            return _others(_WORDS), 0
        if c not in _SIGNS:
            raise self.fail("after a backslash only d D s S w W or a sign")
        return None, c

    def set(self) -> tuple:
        self.i += 1
        negated = False
        if self.peek() == 0x5E:  # ^
            negated = True
            self.i += 1
        pairs: List[Tuple[int, int]] = []
        first = True
        while True:
            c = self.peek()
            if c == -1:
                raise self.fail("a class is not closed")
            if c == 0x5D:  # ]
                self.i += 1
                break
            if c == 0x5B:  # [
                raise self.fail("[ inside a class is written \\[")
            if c == 0x5C:  # \
                ranges, char = self.escape()
                if ranges is not None:
                    for k in range(0, len(ranges), 2):
                        pairs.append((ranges[k], ranges[k + 1]))
                    first = False
                    continue
                low = char
            elif c == 0x2D:  # -
                if not first and self.after() != 0x5D:
                    raise self.fail("- inside a class is first, last, or written \\-")
                self.i += 1
                low = c
            else:
                self.i += 1
                low = c
            first = False
            high = low
            if self.peek() == 0x2D and self.i + 1 < len(self.cps) and self.cps[self.i + 1] != 0x5D:
                self.i += 1
                d = self.peek()
                if d == 0x5C:
                    ranges, char = self.escape()
                    if ranges is not None:
                        raise self.fail("a range cannot end with \\d, \\s or \\w")
                    high = char
                elif d == 0x5B:
                    raise self.fail("[ inside a class is written \\[")
                else:
                    self.i += 1
                    high = d
                if high < low:
                    raise self.fail("a range runs backwards")
            pairs.append((low, high))
        if not pairs:
            raise self.fail("a class is empty")
        ranges = _tidy(pairs)
        return (_SET, _others(ranges) if negated else ranges)


def _utf16(text: str) -> List[int]:
    """The text as the UTF-16 units the app counts in."""
    units: List[int] = []
    for ch in text:
        c = ord(ch)
        if c > 0xFFFF:
            c -= 0x10000
            units.append(0xD800 + (c >> 10))
            units.append(0xDC00 + (c & 0x3FF))
        else:
            units.append(c)
    return units


_REPEAT_AT = re.compile(r"\{([0-9]{1,9})(,([0-9]{0,9}))?\}")
_COST_LIMIT = 1000000


def cost(pattern: str) -> int:
    """The size of a pattern with its repeats written out, estimated from its letters the same way in every engine:
    a character, a class ([…]) or a backslash with what follows counts 1, a group counts what is inside + 1,
    {m,n} multiplies what stands in front of it by the larger number and {m,} by m + 1."""
    # Counted over UTF-16 units; every sign looked at here is one unit, so the text can be walked unit by unit.
    units = _utf16(pattern)
    text = "".join(chr(u) if u < 0xD800 or u > 0xDFFF else "\ufffd" for u in units)
    stack: List[int] = []
    n = len(text)
    total = 0
    last = 0
    i = 0
    while i < n:
        c = text[i]
        if c == "\\":
            total = min(total + 1, _COST_LIMIT)
            last = 1
            i += 2
            continue
        if c == "[":
            i += 1
            if i < n and text[i] == "^":
                i += 1
            if i < n and text[i] == "]":
                i += 1
            while i < n and text[i] != "]":
                i += 2 if text[i] == "\\" else 1
            total = min(total + 1, _COST_LIMIT)
            last = 1
        elif c == "(":
            stack.append(total)
            total = 0
            last = 0
        elif c == ")":
            inner = total + 1
            total = stack.pop() if stack else 0
            total = min(total + inner, _COST_LIMIT)
            last = inner
        elif c == "{":
            m = _REPEAT_AT.match(text, i)
            if m is None:
                total = min(total + 1, _COST_LIMIT)
                last = 1
            else:
                low = int(m.group(1))
                if m.group(2) is None:
                    times = low
                elif m.group(3) == "":
                    times = low + 1
                else:
                    times = max(low, int(m.group(3)))
                grown = min(last * max(1, min(times, _COST_LIMIT)), _COST_LIMIT)
                total = min(total - last + grown, _COST_LIMIT)
                last = grown
                i = m.end() - 1
        else:
            total = min(total + 1, _COST_LIMIT)
            last = 1
        i += 1
    while stack:
        total = min(total + stack.pop(), _COST_LIMIT)
    return total


# The steps of the machine.
_OP_CHAR = 0  # this character, then the next step
_OP_ANY = 1  # any character but a line break
_OP_SET = 2  # a character of a class
_OP_SPLIT = 3  # try x first, y second
_OP_JUMP = 4
_OP_SAVE = 5  # note where a group starts or ends
_OP_BOL = 6
_OP_EOL = 7
_OP_MATCH = 8

Group = Optional[Tuple[str, int, int]]


class Pattern:
    """A pattern made ready to read texts with."""

    def __init__(self, pattern: str) -> None:
        if not isinstance(pattern, str):
            raise PatternError("a pattern is a text")
        if len(_utf16(pattern)) > MAX_PATTERN:
            raise PatternError("a pattern is at most %d characters" % MAX_PATTERN)
        reader = _Reader(pattern)
        node = reader.read()
        if cost(pattern) > MAX_COST:
            raise PatternError("the pattern is too big when its repeats are written out")
        self.group_count = reader.groups
        """How many groups the pattern has, not counting the whole."""
        self._op: List[int] = []
        self._x: List[int] = []
        self._y: List[int] = []
        self._sets: List[Tuple[int, ...]] = []
        self._build(node)
        self._emit(_OP_MATCH, 0, 0)

    def _emit(self, op: int, x: int, y: int) -> int:
        self._op.append(op)
        self._x.append(x)
        self._y.append(y)
        return len(self._op) - 1

    def _build(self, node: tuple) -> None:
        kind = node[0]
        if kind == _CHAR:
            self._emit(_OP_CHAR, node[1], 0)
        elif kind == _ANY:
            self._emit(_OP_ANY, 0, 0)
        elif kind == _SET:
            self._sets.append(node[1])
            self._emit(_OP_SET, len(self._sets) - 1, 0)
        elif kind == _BOL:
            self._emit(_OP_BOL, 0, 0)
        elif kind == _EOL:
            self._emit(_OP_EOL, 0, 0)
        elif kind == _CAT:
            for part in node[1]:
                self._build(part)
        elif kind == _ALT:
            # Earlier alternatives come first: each split tries its own alternative before the rest.
            exits = []
            parts = node[1]
            for k, part in enumerate(parts):
                if k < len(parts) - 1:
                    split = self._emit(_OP_SPLIT, 0, 0)
                    self._x[split] = len(self._op)
                    self._build(part)
                    exits.append(self._emit(_OP_JUMP, 0, 0))
                    self._y[split] = len(self._op)
                else:
                    self._build(part)
            for jump in exits:
                self._x[jump] = len(self._op)
        elif kind == _GROUP:
            if node[1] > 0:
                self._emit(_OP_SAVE, 2 * node[1], 0)
            self._build(node[2])
            if node[1] > 0:
                self._emit(_OP_SAVE, 2 * node[1] + 1, 0)
        else:
            self._repeat(node)

    def _aim(self, split: int, into: int, past: int, lazy: bool) -> None:
        """Fills in a split: into the piece first, or past it first when the repeat is lazy."""
        self._x[split] = past if lazy else into
        self._y[split] = into if lazy else past

    def _repeat(self, node: tuple) -> None:
        """Repeats are written out the way RE2 does it, so that the same way of fitting wins here and there:
        x{2,} is x x+, and x{2,5} is x x (x (x (x)?)?)? with the optional copies inside one another."""
        _, x, low, high, lazy = node
        if high == -1:
            if low == 0:
                split = self._emit(_OP_SPLIT, 0, 0)
                into = len(self._op)
                self._build(x)
                self._emit(_OP_JUMP, split, 0)
                self._aim(split, into, len(self._op), lazy)
            else:
                for _ in range(low - 1):
                    self._build(x)
                into = len(self._op)
                self._build(x)
                split = self._emit(_OP_SPLIT, 0, 0)
                self._aim(split, into, len(self._op), lazy)
            return
        for _ in range(low):
            self._build(x)
        splits = []
        for _ in range(low, high):
            split = self._emit(_OP_SPLIT, 0, 0)
            splits.append((split, len(self._op)))
            self._build(x)
        for split, into in splits:
            self._aim(split, into, len(self._op), lazy)

    def match(self, text: str) -> Optional[List[Group]]:
        """How the whole of `text` fits the pattern, or None when it does not. Of several ways to fit, the one RE2
        and the backtracking engines find first: earlier alternatives first, greedy repeats long, lazy ones short.

        Returns the groups, [0] being the whole: (text, start, end) each, or None for a group that took no part.
        start and end count characters.
        """
        op, xs, ys, sets = self._op, self._x, self._y, self._sets
        length = len(text)
        seen = [-1] * len(op)
        # The ways still open, best first: the step each stands at, and where its groups began and ended.
        next_at: List[int] = []
        next_caps: List[tuple] = []
        todo_at: List[int] = []
        todo_caps: List[tuple] = []

        def add(start: int, caps: tuple, pos: int) -> None:
            # Follows the steps that take no character, the preferred way first. A step reached twice at the same
            # place keeps the first way that reached it.
            todo_at.append(start)
            todo_caps.append(caps)
            while todo_at:
                pc = todo_at.pop()
                c = todo_caps.pop()
                if seen[pc] == pos:
                    continue
                seen[pc] = pos
                o = op[pc]
                if o == _OP_JUMP:
                    todo_at.append(xs[pc])
                    todo_caps.append(c)
                elif o == _OP_SPLIT:
                    todo_at.append(ys[pc])
                    todo_caps.append(c)
                    todo_at.append(xs[pc])
                    todo_caps.append(c)
                elif o == _OP_SAVE:
                    k = xs[pc]
                    todo_at.append(pc + 1)
                    todo_caps.append(c[:k] + (pos,) + c[k + 1 :])
                elif o == _OP_BOL:
                    if pos == 0:
                        todo_at.append(pc + 1)
                        todo_caps.append(c)
                elif o == _OP_EOL:
                    if pos == length:
                        todo_at.append(pc + 1)
                        todo_caps.append(c)
                else:
                    next_at.append(pc)
                    next_caps.append(c)

        add(0, (-1,) * (2 * (self.group_count + 1)), 0)
        pos = 0
        while True:
            now_at, now_caps = next_at, next_caps
            next_at, next_caps = [], []
            if not now_at:
                return None
            if pos == length:
                for t, pc in enumerate(now_at):
                    if op[pc] == _OP_MATCH:
                        return _groups_of(text, now_caps[t])
                return None
            c = ord(text[pos])
            for t, pc in enumerate(now_at):
                o = op[pc]
                if o == _OP_CHAR:
                    fits = c == xs[pc]
                elif o == _OP_ANY:
                    fits = c != 0x0A
                elif o == _OP_SET:
                    fits = False
                    ranges = sets[xs[pc]]
                    for k in range(0, len(ranges), 2):
                        if c < ranges[k]:
                            break
                        if c <= ranges[k + 1]:
                            fits = True
                            break
                else:
                    # The end of the pattern before the end of the text: this way does not fit the whole text.
                    fits = False
                if fits:
                    add(pc + 1, now_caps[t], pos + 1)
            pos += 1


def _groups_of(text: str, caps: tuple) -> List[Group]:
    groups: List[Group] = [(text, 0, len(text))]
    for g in range(1, len(caps) // 2):
        start, end = caps[2 * g], caps[2 * g + 1]
        groups.append(None if start < 0 or end < 0 else (text[start:end], start, end))
    return groups
