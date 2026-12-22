"use strict";

/**
 * Making a text one line before a rule or a filter looks at it (contracts/recipe/reading.md §2).
 * Which characters are blank is written out here, so that every engine agrees: a language's own idea of
 * "whitespace" is not used.
 */

/** A text longer than this after {@link flatten} gets no details. Counted in UTF-16 units. */
const MAX_LENGTH = 1000;

function isZeroWidth(c) {
  return c === 0x200b || c === 0x200c || c === 0x200d || c === 0xfeff;
}

/** @param {number} c a UTF-16 unit */
function isBlank(c) {
  return (
    (c >= 0x09 && c <= 0x0d) ||
    (c >= 0x1c && c <= 0x20) ||
    c === 0xa0 ||
    c === 0x1680 ||
    (c >= 0x2000 && c <= 0x200a) ||
    c === 0x2028 ||
    c === 0x2029 ||
    c === 0x202f ||
    c === 0x205f ||
    c === 0x3000
  );
}

/**
 * `raw` with its zero-width characters taken out, every run of blank characters made one space, and no blank at
 * either end. Nothing else is touched, not even tags such as [Web발신].
 *
 * @param {string} raw
 * @returns {string}
 */
function flatten(raw) {
  let out = "";
  let pending = false;
  for (let i = 0; i < raw.length; i++) {
    const c = raw.charCodeAt(i);
    if (isZeroWidth(c)) continue;
    if (isBlank(c)) {
      pending = out.length > 0;
      continue;
    }
    if (pending) out += " ";
    pending = false;
    out += raw[i];
  }
  return out;
}

const HALF = /[\uD800-\uDBFF](?![\uDC00-\uDFFF])|(?<![\uD800-\uDBFF])[\uDC00-\uDFFF]/g;

/**
 * `text` with every half of a UTF-16 pair that has no other half made a `?` (contracts/recipe/reading.md §1).
 * That is how such a text leaves the phone, so a text is read the same before and after it was sent.
 *
 * @param {string} text
 * @returns {string}
 */
function wellFormed(text) {
  return text.replace(HALF, "?");
}

/** `text` without the blank characters at its ends. */
function trimBlank(text) {
  let start = 0;
  let end = text.length;
  while (start < end && isBlank(text.charCodeAt(start))) start++;
  while (end > start && isBlank(text.charCodeAt(end - 1))) end--;
  return text.slice(start, end);
}

/** Whether `text` is empty or holds blank characters only. */
function isAllBlank(text) {
  return trimBlank(text) === "";
}

/** `text` without the spaces (U+0020) at its ends. */
function trimSpaces(text) {
  let start = 0;
  let end = text.length;
  while (start < end && text.charCodeAt(start) === 0x20) start++;
  while (end > start && text.charCodeAt(end - 1) === 0x20) end--;
  return text.slice(start, end);
}

module.exports = { MAX_LENGTH, flatten, wellFormed, isBlank, trimBlank, isAllBlank, trimSpaces };
