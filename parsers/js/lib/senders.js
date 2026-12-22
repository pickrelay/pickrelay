"use strict";

/**
 * Telling whether two senders of texts are the same one (contracts/recipe/reading.md §3). Phones write the same
 * number in different ways: 010-1234-5678, 01012345678, +82 10-1234-5678. Senders with letters (EXAMPLESHOP,
 * VM-EXBANK-S) are names.
 */

const { trimBlank } = require("./text.js");

/** At least this many digits must match when a number is written once with and once without its country code. */
const MIN_DIGITS = 7;

/** India's sender names (DLT headers): two letters, a dash, the sender's own part, maybe a dash and a letter. */
const DLT_HEADER = /^[A-Za-z]{2}-([A-Za-z0-9]{3,9})(?:-[STPGstpg])?$/;

/** The country codes with two digits (ITU-T E.164). */
const TWO_DIGIT_CODES = new Set(
  (
    "20 27 30 31 32 33 34 36 39 40 41 43 44 45 46 47 48 49 51 52 53 54 55 56 57 58 60 61 62 63 64 65 66 81 82 84 " +
    "86 90 91 92 93 94 95 98"
  ).split(" "),
);

const LETTER = /\p{L}/u;
const DIGIT = /^\p{Nd}$/u;

/**
 * The value of a digit of any script, or -1 for anything else. The digits of a script stand in a row from zero to
 * nine (and rows of them stand next to one another), so the value is the place in the row.
 */
function digitValue(c) {
  if (c >= 0x30 && c <= 0x39) return c - 0x30;
  if (c < 0x80 || !DIGIT.test(String.fromCodePoint(c))) return -1;
  let below = 0;
  while (below < 60 && c - below - 1 >= 0 && DIGIT.test(String.fromCodePoint(c - below - 1))) below++;
  return below % 10;
}

/** A sender as compared. `international`: a number written with + or 00 in front; `key` is what follows. */
function read(address) {
  const t = trimBlank(address);
  if (LETTER.test(t)) {
    const header = DLT_HEADER.exec(t);
    return { key: (header ? header[1] : t).toLowerCase(), number: false, international: false };
  }
  // Digits of any script count. Spaces, dashes, dots, brackets and other marks do not.
  let digits = "";
  let plus = false;
  for (const ch of t) {
    const d = digitValue(ch.codePointAt(0));
    if (d >= 0) digits += String(d);
    else if (ch === "+" && digits === "") plus = true;
  }
  if (!plus && digits.startsWith("00")) return { key: digits.slice(2), number: true, international: true };
  return { key: digits, number: true, international: plus };
}

/**
 * How many digits in front of `abroad` are its country code; 0 when it cannot start with one. No country code is
 * the start of another: 1 and 7 have one digit, those of the list two, all others three.
 */
function countryCodeLength(abroad) {
  if (abroad === "" || abroad[0] === "0") return 0;
  if (abroad[0] === "1" || abroad[0] === "7") return 1;
  return TWO_DIGIT_CODES.has(abroad.slice(0, 2)) ? 2 : 3;
}

/**
 * Whether the international number `abroad` (the digits after +) is its country code followed by the national
 * number `home`, with or without the trunk 0 in front of `home`.
 */
function sameAcrossBorder(abroad, home) {
  const code = countryCodeLength(abroad);
  if (code === 0 || abroad.length - code < MIN_DIGITS) return false;
  const rest = abroad.slice(code);
  return rest === home || "0" + rest === home;
}

function sameRead(a, b) {
  if (a.key === "" || b.key === "") return false;
  if (a.key === b.key) return true;
  if (!a.number || !b.number || a.international === b.international) return false;
  return a.international ? sameAcrossBorder(a.key, b.key) : sameAcrossBorder(b.key, a.key);
}

/**
 * Whether `a` and `b` are the same sender.
 *
 * @param {string} a
 * @param {string} b
 * @returns {boolean}
 */
function same(a, b) {
  return sameRead(read(a), read(b));
}

/**
 * Whether `address` is a number written the international way, with + or 00 in front. A bank's own short number
 * that arrives so may have been sent from abroad in the bank's name.
 *
 * @param {string} address
 * @returns {boolean}
 */
function isInternational(address) {
  const s = read(address);
  return s.number && s.international && s.key !== "";
}

module.exports = { same, isInternational };
