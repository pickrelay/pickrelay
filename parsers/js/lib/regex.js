"use strict";

/**
 * The regular expressions of recipe rules (contracts/recipe/reading.md §5-1).
 *
 * An engine of its own, so that nothing has to be installed with the parser and every text is read in time that
 * grows with its length only: all the ways a pattern can fit are walked side by side, never one after the other with
 * going back (a Pike machine). The app runs the same patterns with RE2/J. contracts/recipe/regex-vectors.json holds the patterns
 * every engine must take or refuse, and the texts every engine must read the same way.
 */

/** A pattern is never longer than this. Counted in UTF-16 units, as the app counts. */
const MAX_PATTERN = 500;

/** Limit on the size of a pattern with its repeats written out ({@link cost}). */
const MAX_COST = 2000;

/** The biggest number a repeat such as {3,40} may hold. */
const MAX_REPEAT = 1000;

/** Groups inside groups, at most this deep. */
const MAX_DEPTH = 50;

const MAX_CODE_POINT = 0x10ffff;

/** A pattern outside the part of RE2 that recipes may use. A recipe with such a rule is skipped as a whole. */
class PatternError extends Error {
  constructor(message) {
    super(message);
    this.name = "PatternError";
  }
}

// What a pattern is made of, after reading.
const CHAR = 0; // one character
const ANY = 1; // .
const SET = 2; // [...] and \d \s \w
const BOL = 3; // ^
const EOL = 4; // $
const CAT = 5; // one thing after another
const ALT = 6; // a|b
const GROUP = 7; // (...) and (?:...)
const REPEAT = 8; // * + ? {n,m}

// The signs a backslash may stand in front of, to mean the sign itself.
const SIGNS = new Set(Array.from("!\"#$%&'()*+,-./:;<=>?@[\\]^_`{|}~", (c) => c.codePointAt(0)));

// \d \s \w as RE2 has them: the ASCII ones only.
const DIGITS = [0x30, 0x39];
const BLANKS = [0x09, 0x0a, 0x0c, 0x0d, 0x20, 0x20];
const WORDS = [0x30, 0x39, 0x41, 0x5a, 0x5f, 0x5f, 0x61, 0x7a];

/** Ranges as pairs, put in order and joined where they touch: [lo, hi, lo, hi, …]. */
function tidy(pairs) {
  pairs.sort((a, b) => a[0] - b[0] || a[1] - b[1]);
  const out = [];
  for (const [lo, hi] of pairs) {
    if (out.length > 0 && lo <= out[out.length - 1] + 1) {
      if (hi > out[out.length - 1]) out[out.length - 1] = hi;
    } else {
      out.push(lo, hi);
    }
  }
  return out;
}

/** Every character that is not in the ranges. */
function others(ranges) {
  const out = [];
  let next = 0;
  for (let i = 0; i < ranges.length; i += 2) {
    if (ranges[i] > next) out.push(next, ranges[i] - 1);
    next = ranges[i + 1] + 1;
  }
  if (next <= MAX_CODE_POINT) out.push(next, MAX_CODE_POINT);
  return out;
}

function pairsOf(ranges) {
  const out = [];
  for (let i = 0; i < ranges.length; i += 2) out.push([ranges[i], ranges[i + 1]]);
  return out;
}

/** Whether the piece can fit without taking a single character. */
function canBeEmpty(node) {
  switch (node.t) {
    case CHAR:
    case ANY:
    case SET:
      return false;
    case BOL:
    case EOL:
      return true;
    case CAT:
      return node.a.every(canBeEmpty);
    case ALT:
      return node.a.some(canBeEmpty);
    case GROUP:
      return canBeEmpty(node.x);
    default:
      return node.min === 0 || canBeEmpty(node.x);
  }
}

/**
 * Reads a pattern. Throws a PatternError for anything outside the part of RE2 that recipes may use, so that a
 * pattern never means one thing here and another in the app.
 */
function read(pattern) {
  // By character, not by UTF-16 unit: an emoji in a pattern is one character.
  const cps = Array.from(pattern, (c) => c.codePointAt(0));
  let i = 0;
  let groups = 0;
  let depth = 0;

  const fail = (why) => {
    throw new PatternError(why + " (at character " + (i + 1) + ")");
  };
  const peek = () => (i < cps.length ? cps[i] : -1);

  function alternatives() {
    const all = [sequence()];
    while (peek() === 0x7c /* | */) {
      i++;
      all.push(sequence());
    }
    return all.length === 1 ? all[0] : { t: ALT, a: all };
  }

  function sequence() {
    const pieces = [];
    for (;;) {
      const c = peek();
      if (c === -1 || c === 0x7c /* | */ || c === 0x29 /* ) */) break;
      pieces.push(piece());
    }
    return pieces.length === 1 ? pieces[0] : { t: CAT, a: pieces };
  }

  function piece() {
    const x = single();
    const c = peek();
    let min;
    let max;
    if (c === 0x2a /* * */) {
      i++;
      min = 0;
      max = -1;
    } else if (c === 0x2b /* + */) {
      i++;
      min = 1;
      max = -1;
    } else if (c === 0x3f /* ? */) {
      i++;
      min = 0;
      max = 1;
    } else if (c === 0x7b /* { */) {
      i++;
      min = count();
      max = min;
      if (peek() === 0x2c /* , */) {
        i++;
        max = peek() === 0x7d ? -1 : count();
      }
      if (peek() !== 0x7d /* } */) fail("a repeat is written {n}, {n,} or {n,m}");
      i++;
      if (max !== -1 && max < min) fail("{n,m} needs m to be n or more");
      // A piece that is never taken: engines disagree on whether a group inside it took part.
      if (max === 0) fail("a repeat allows its piece at least once");
    } else {
      return x;
    }
    let lazy = false;
    if (peek() === 0x3f /* ? */) {
      i++;
      lazy = true;
    }
    const next = peek();
    if (next === 0x2a || next === 0x2b || next === 0x3f || next === 0x7b) fail("a repeat cannot follow a repeat");
    if (x.t === BOL || x.t === EOL) fail("^ and $ cannot be repeated");
    // Engines disagree on what a repeated empty piece took, so such a pattern is not allowed at all.
    if ((max === -1 || max > 1) && canBeEmpty(x)) fail("what is repeated must take at least one character");
    return { t: REPEAT, x, min, max, lazy };
  }

  function count() {
    const start = i;
    while (peek() >= 0x30 && peek() <= 0x39) i++;
    const digits = i - start;
    if (digits === 0 || digits > 4 || (digits > 1 && cps[start] === 0x30)) {
      fail("a repeat count is a number from 0 to " + MAX_REPEAT + ", without zeros in front");
    }
    let n = 0;
    for (let k = start; k < i; k++) n = n * 10 + (cps[k] - 0x30);
    if (n > MAX_REPEAT) fail("a repeat count is a number from 0 to " + MAX_REPEAT);
    return n;
  }

  function single() {
    const c = peek();
    switch (c) {
      case 0x28 /* ( */: {
        i++;
        let index = 0;
        if (peek() === 0x3f /* ? */) {
          if (cps[i + 1] !== 0x3a /* : */) fail("groups are written (…) or (?:…) only");
          i += 2;
        } else {
          index = ++groups;
        }
        if (++depth > MAX_DEPTH) fail("groups are nested too deep");
        const x = alternatives();
        depth--;
        if (peek() !== 0x29 /* ) */) fail("a group is not closed");
        i++;
        return { t: GROUP, n: index, x };
      }
      case 0x5b /* [ */:
        return set();
      case 0x2e /* . */:
        i++;
        return { t: ANY };
      case 0x5e /* ^ */:
        i++;
        return { t: BOL };
      case 0x24 /* $ */:
        i++;
        return { t: EOL };
      case 0x5c /* \ */: {
        const e = escape();
        return e.set ? { t: SET, r: e.set } : { t: CHAR, c: e.c };
      }
      case 0x2a:
      case 0x2b:
      case 0x3f:
      case 0x7b:
        return fail("a repeat has nothing in front of it");
      case 0x7d:
      case 0x5d:
        return fail("} and ] are written \\} and \\] when they are meant as themselves");
      default:
        i++;
        return { t: CHAR, c };
    }
  }

  /** What follows a backslash: a sign that stands for itself, or one of \d \D \s \S \w \W. */
  function escape() {
    i++;
    const c = peek();
    if (c === -1) fail("a backslash at the end");
    i++;
    switch (c) {
      case 0x64:
        return { set: DIGITS };
      case 0x44:
        return { set: others(DIGITS) };
      case 0x73:
        return { set: BLANKS };
      case 0x53:
        return { set: others(BLANKS) };
      case 0x77:
        return { set: WORDS };
      case 0x57:
        return { set: others(WORDS) };
      default:
        if (!SIGNS.has(c)) fail("after a backslash only d D s S w W or a sign");
        return { c };
    }
  }

  function set() {
    i++;
    let negated = false;
    if (peek() === 0x5e /* ^ */) {
      negated = true;
      i++;
    }
    const pairs = [];
    let first = true;
    for (;;) {
      const c = peek();
      if (c === -1) fail("a class is not closed");
      if (c === 0x5d /* ] */) {
        i++;
        break;
      }
      if (c === 0x5b /* [ */) fail("[ inside a class is written \\[");
      let lo;
      if (c === 0x5c /* \ */) {
        const e = escape();
        if (e.set) {
          for (const pair of pairsOf(e.set)) pairs.push(pair);
          first = false;
          continue;
        }
        lo = e.c;
      } else if (c === 0x2d /* - */) {
        if (!first && cps[i + 1] !== 0x5d) fail("- inside a class is first, last, or written \\-");
        i++;
        lo = c;
      } else {
        i++;
        lo = c;
      }
      first = false;
      let hi = lo;
      if (peek() === 0x2d /* - */ && i + 1 < cps.length && cps[i + 1] !== 0x5d) {
        i++;
        const d = peek();
        if (d === 0x5c) {
          const e = escape();
          if (e.set) fail("a range cannot end with \\d, \\s or \\w");
          hi = e.c;
        } else if (d === 0x5b) {
          fail("[ inside a class is written \\[");
        } else {
          i++;
          hi = d;
        }
        if (hi < lo) fail("a range runs backwards");
      }
      pairs.push([lo, hi]);
    }
    if (pairs.length === 0) fail("a class is empty");
    const ranges = tidy(pairs);
    return { t: SET, r: negated ? others(ranges) : ranges };
  }

  const node = alternatives();
  if (i < cps.length) fail("a ) without its (");
  return { node, groups };
}

/**
 * The size of a pattern with its repeats written out, estimated from its letters the same way in every engine:
 * a character, a class ([…]) or a backslash with what follows counts 1, a group counts what is inside + 1,
 * {m,n} multiplies what stands in front of it by the larger number and {m,} by m + 1.
 */
function cost(pattern) {
  const LIMIT = 1000000;
  const REPEAT_AT = /\{([0-9]{1,9})(,([0-9]{0,9}))?\}/y;
  const stack = [];
  const n = pattern.length;
  let sum = 0;
  let last = 0;
  let i = 0;
  const one = (c) => {
    sum = Math.min(sum + c, LIMIT);
    last = c;
  };
  while (i < n) {
    const c = pattern[i];
    if (c === "\\") {
      one(1);
      i += 2;
      continue;
    }
    if (c === "[") {
      i++;
      if (i < n && pattern[i] === "^") i++;
      if (i < n && pattern[i] === "]") i++;
      while (i < n && pattern[i] !== "]") i += pattern[i] === "\\" ? 2 : 1;
      one(1);
    } else if (c === "(") {
      stack.push(sum);
      sum = 0;
      last = 0;
    } else if (c === ")") {
      const inner = sum + 1;
      sum = stack.length > 0 ? stack.pop() : 0;
      one(inner);
    } else if (c === "{") {
      REPEAT_AT.lastIndex = i;
      const m = REPEAT_AT.exec(pattern);
      if (m === null) {
        one(1);
      } else {
        const lo = Number(m[1]);
        const times = m[2] === undefined ? lo : m[3] === "" ? lo + 1 : Math.max(lo, Number(m[3]));
        const grown = Math.min(last * Math.max(1, Math.min(times, LIMIT)), LIMIT);
        sum = Math.min(sum - last + grown, LIMIT);
        last = grown;
        i += m[0].length - 1;
      }
    } else {
      one(1);
    }
    i++;
  }
  while (stack.length > 0) sum = Math.min(sum + stack.pop(), LIMIT);
  return sum;
}

// The steps of the machine.
const OP_CHAR = 0; // this character, then the next step
const OP_ANY = 1; // any character but a line break
const OP_SET = 2; // a character of a class
const OP_SPLIT = 3; // try x first, y second
const OP_JUMP = 4;
const OP_SAVE = 5; // note where a group starts or ends
const OP_BOL = 6;
const OP_EOL = 7;
const OP_MATCH = 8;

/** A pattern made ready to read texts with. */
class Pattern {
  /** @param {string} pattern */
  constructor(pattern) {
    if (typeof pattern !== "string") throw new PatternError("a pattern is a text");
    if (pattern.length > MAX_PATTERN) throw new PatternError("a pattern is at most " + MAX_PATTERN + " characters");
    const { node, groups } = read(pattern);
    if (cost(pattern) > MAX_COST) throw new PatternError("the pattern is too big when its repeats are written out");
    /** How many groups the pattern has, not counting the whole. */
    this.groupCount = groups;
    this.op = [];
    this.x = [];
    this.y = [];
    this.sets = [];
    this.build(node);
    this.emit(OP_MATCH, 0, 0);
  }

  emit(op, x, y) {
    this.op.push(op);
    this.x.push(x);
    this.y.push(y);
    return this.op.length - 1;
  }

  build(node) {
    switch (node.t) {
      case CHAR:
        this.emit(OP_CHAR, node.c, 0);
        break;
      case ANY:
        this.emit(OP_ANY, 0, 0);
        break;
      case SET:
        this.sets.push(node.r);
        this.emit(OP_SET, this.sets.length - 1, 0);
        break;
      case BOL:
        this.emit(OP_BOL, 0, 0);
        break;
      case EOL:
        this.emit(OP_EOL, 0, 0);
        break;
      case CAT:
        for (const part of node.a) this.build(part);
        break;
      case ALT: {
        // Earlier alternatives come first: each split tries its own alternative before the rest.
        const exits = [];
        for (let k = 0; k < node.a.length; k++) {
          if (k < node.a.length - 1) {
            const split = this.emit(OP_SPLIT, 0, 0);
            this.x[split] = this.op.length;
            this.build(node.a[k]);
            exits.push(this.emit(OP_JUMP, 0, 0));
            this.y[split] = this.op.length;
          } else {
            this.build(node.a[k]);
          }
        }
        for (const jump of exits) this.x[jump] = this.op.length;
        break;
      }
      case GROUP:
        if (node.n > 0) this.emit(OP_SAVE, 2 * node.n, 0);
        this.build(node.x);
        if (node.n > 0) this.emit(OP_SAVE, 2 * node.n + 1, 0);
        break;
      default:
        this.repeat(node);
    }
  }

  /** A split that goes into the piece first, or past it first when the repeat is lazy. Returns its place. */
  choice(lazy) {
    return this.emit(OP_SPLIT, lazy ? 1 : 0, 0);
  }

  /** Fills in a split made by {@link choice}: where the piece is, and where the way past it goes. */
  aim(split, into, past) {
    const lazy = this.x[split] === 1;
    this.x[split] = lazy ? past : into;
    this.y[split] = lazy ? into : past;
  }

  star(node) {
    const split = this.choice(node.lazy);
    const into = this.op.length;
    this.build(node.x);
    this.emit(OP_JUMP, split, 0);
    this.aim(split, into, this.op.length);
  }

  plus(node) {
    const into = this.op.length;
    this.build(node.x);
    const split = this.choice(node.lazy);
    this.aim(split, into, this.op.length);
  }

  /**
   * Repeats are written out the way RE2 does it, so that the same way of fitting wins here and there:
   * x{2,} is x x+, and x{2,5} is x x (x (x (x)?)?)? with the optional copies inside one another.
   */
  repeat(node) {
    const { x, min, max } = node;
    if (max === -1) {
      if (min === 0) {
        this.star(node);
      } else {
        for (let k = 0; k < min - 1; k++) this.build(x);
        this.plus(node);
      }
      return;
    }
    for (let k = 0; k < min; k++) this.build(x);
    const splits = [];
    for (let k = min; k < max; k++) {
      const split = this.choice(node.lazy);
      splits.push([split, this.op.length]);
      this.build(x);
    }
    for (const [split, into] of splits) this.aim(split, into, this.op.length);
  }

  /**
   * How the whole of `text` fits the pattern, or null when it does not. Of several ways to fit, the one RE2 and
   * the backtracking engines find first: earlier alternatives first, greedy repeats long, lazy ones short.
   *
   * @param {string} text
   * @returns {null | Array<null | {text: string, start: number, end: number}>} the groups, [0] being the whole;
   *   null for a group that took no part. start and end count UTF-16 units.
   */
  match(text) {
    const cps = [];
    const at = [];
    for (let k = 0; k < text.length; ) {
      const c = text.codePointAt(k);
      cps.push(c);
      at.push(k);
      k += c > 0xffff ? 2 : 1;
    }
    at.push(text.length);
    const length = cps.length;
    const { op, x, y, sets } = this;
    const size = op.length;

    // The ways still open, best first: the step each stands at, and where its groups began and ended.
    let nowAt = new Int32Array(size);
    let nowCaps = new Array(size);
    let nowCount = 0;
    let nextAt = new Int32Array(size);
    let nextCaps = new Array(size);
    let nextCount = 0;
    const seen = new Int32Array(size).fill(-1);
    const todoAt = [];
    const todoCaps = [];

    // Follows the steps that take no character, the preferred way first. A step reached twice at the same place
    // keeps the first way that reached it.
    const add = (start, caps, pos) => {
      todoAt.push(start);
      todoCaps.push(caps);
      while (todoAt.length > 0) {
        const pc = todoAt.pop();
        const c = todoCaps.pop();
        if (seen[pc] === pos) continue;
        seen[pc] = pos;
        switch (op[pc]) {
          case OP_JUMP:
            todoAt.push(x[pc]);
            todoCaps.push(c);
            break;
          case OP_SPLIT:
            todoAt.push(y[pc], x[pc]);
            todoCaps.push(c, c);
            break;
          case OP_SAVE: {
            const noted = c.slice();
            noted[x[pc]] = pos;
            todoAt.push(pc + 1);
            todoCaps.push(noted);
            break;
          }
          case OP_BOL:
            if (pos === 0) {
              todoAt.push(pc + 1);
              todoCaps.push(c);
            }
            break;
          case OP_EOL:
            if (pos === length) {
              todoAt.push(pc + 1);
              todoCaps.push(c);
            }
            break;
          default:
            nextAt[nextCount] = pc;
            nextCaps[nextCount] = c;
            nextCount++;
        }
      }
    };

    const none = new Array(2 * (this.groupCount + 1)).fill(-1);
    add(0, none, 0);
    for (let pos = 0; ; pos++) {
      [nowAt, nextAt] = [nextAt, nowAt];
      [nowCaps, nextCaps] = [nextCaps, nowCaps];
      nowCount = nextCount;
      nextCount = 0;
      if (nowCount === 0) return null;
      if (pos === length) {
        for (let t = 0; t < nowCount; t++) {
          if (op[nowAt[t]] === OP_MATCH) return groupsOf(text, at, nowCaps[t], length);
        }
        return null;
      }
      const c = cps[pos];
      for (let t = 0; t < nowCount; t++) {
        const pc = nowAt[t];
        let fits;
        switch (op[pc]) {
          case OP_CHAR:
            fits = c === x[pc];
            break;
          case OP_ANY:
            fits = c !== 0x0a;
            break;
          case OP_SET:
            fits = inRanges(sets[x[pc]], c);
            break;
          default:
            // The end of the pattern before the end of the text: this way does not fit the whole text.
            fits = false;
        }
        if (fits) add(pc + 1, nowCaps[t], pos + 1);
      }
    }
  }
}

function inRanges(ranges, c) {
  for (let i = 0; i < ranges.length; i += 2) {
    if (c < ranges[i]) return false;
    if (c <= ranges[i + 1]) return true;
  }
  return false;
}

function groupsOf(text, at, caps, length) {
  const groups = [{ text, start: 0, end: at[length] }];
  for (let g = 1; 2 * g < caps.length; g++) {
    const from = caps[2 * g];
    const to = caps[2 * g + 1];
    if (from < 0 || to < 0) {
      groups.push(null);
    } else {
      groups.push({ text: text.slice(at[from], at[to]), start: at[from], end: at[to] });
    }
  }
  return groups;
}

module.exports = { Pattern, PatternError, cost, MAX_PATTERN, MAX_COST, MAX_REPEAT, MAX_DEPTH };
